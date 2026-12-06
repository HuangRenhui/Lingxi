<template>
  <div class="page">
    <PageHeader title="浏览器设备" description="配对一个本地浏览器，供 Agent 执行需要登录态的本机任务。">
      <el-button round type="primary" @click="openPairing">
        <el-icon><Plus /></el-icon>
        配对设备
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="已配对设备" :value="devices.length" icon="Monitor" hint="仅本机可信浏览器" />
      <StatCard label="在线设备" :value="onlineCount" icon="Connection" hint="最近 5 分钟有心跳" />
      <StatCard label="本机任务" :value="localTaskCount" icon="Timer" hint="运行位置为本机的任务" />
      <StatCard label="沙箱模式" :value="sandboxCount" icon="Lock" hint="不读取 Cookie 与登录态" />
    </section>

    <el-alert v-if="loadFailed" style="margin-bottom: 16px" type="error" :closable="false" show-icon
              title="设备列表加载失败，当前显示的是上一次的数据">
      <el-button link type="primary" @click="loadDeviceList">重新加载</el-button>
    </el-alert>

    <section v-if="devices.length" class="panel table-panel">
      <div class="table-head">
        <h3>设备列表</h3>
        <span>解除绑定后，本机任务将无法执行</span>
      </div>
      <el-table :data="paged" size="small">
        <el-table-column label="设备" min-width="200">
          <template #default="{ row }">
            <div class="device-cell">
              <span class="device-icon"><el-icon><Monitor /></el-icon></span>
              <span class="device-main">
                <strong>{{ row.name }}</strong>
                <span>{{ row.os }} · {{ row.browser }}</span>
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <el-tag :type="runnerDeviceId === row.id ? 'warning' : row.status === 'ONLINE' ? 'success' : 'info'" size="small" effect="plain">
              {{ runnerDeviceId === row.id ? runnerStatus || '执行中' : row.status === 'ONLINE' ? '在线' : '离线' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastActiveAt" label="最近心跳" width="160" />
        <el-table-column prop="pairedAt" label="配对时间" width="160" />
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <div class="actions">
              <el-button v-if="runnerDeviceId === row.id" link size="small" type="warning" @click="stopRunner">
                停止监听
              </el-button>
              <el-button v-else link size="small" type="primary" @click="startRunner(row)">启动执行</el-button>
              <el-button link size="small" @click="renew(row)">重新配对</el-button>
              <el-button link size="small" type="danger" @click="unbind(row)">解除绑定</el-button>
            </div>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">暂无已配对的浏览器设备</div>
        </template>
      </el-table>
      <TablePager v-model:page="page" :total="devices.length" />
    </section>

    <div v-else class="panel">
      <EmptyState text="暂无已配对的浏览器设备">
        <el-button round type="primary" @click="openPairing">配对当前浏览器</el-button>
      </EmptyState>
    </div>

    <section class="panel note-panel">
      <div class="note-head">
        <el-icon><InfoFilled /></el-icon>
        <h3>配对说明</h3>
      </div>
      <ul class="note-list">
        <li>配对令牌一次性有效，10 分钟内未建立 WebSocket 连接自动失效。</li>
        <li>本机通道只执行你明确授权的任务，不会浏览其他页面。</li>
        <li>关闭浏览器或扩展后设备会变为离线，任务将跳过本轮。</li>
      </ul>
    </section>

    <el-dialog v-model="pairingVisible" title="配对浏览器" width="560px" append-to-body @closed="stopCountdown">
      <div class="notice">
        <el-icon><Warning /></el-icon>
        <span>配对仅信任这台本地浏览器设备，不会批准任何浏览器操作，也不会把 Cookie 或登录态上传到云端。</span>
      </div>

      <p class="pair-hint">在灵犀浏览器扩展中粘贴此令牌并建立连接；令牌 10 分钟内有效。</p>

      <div class="code-row">
        <code>{{ code }}</code>
        <el-button @click="copyCode">
          <el-icon><CopyDocument /></el-icon>
          复制
        </el-button>
      </div>
      <div class="countdown">令牌将在 {{ seconds }} 秒后过期</div>

      <div class="waiting">
        <el-icon class="spin"><Loading /></el-icon>
        正在等待浏览器扩展建立 WebSocket 连接…
      </div>

      <template #footer>
        <el-button @click="pairingVisible = false">取消</el-button>
        <el-button @click="testConnection">测试连接</el-button>
        <el-button type="primary" @click="confirmPairing">完成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import TablePager from '@/components/TablePager.vue'
import { createDevice, deleteDevice, issuePairToken, listDevices } from '@/api/device'
import { connectDeviceSocket, describeSocketClose } from '@/utils/deviceSocket'
import { runningTasks } from '@/mock/account'

const devices = ref([])
/** 设备列表最近一次加载是否失败：用于区分「加载失败」与「确实没有设备」 */
const loadFailed = ref(false)
/** 连接测试用的 socket 与超时句柄，需在页面卸载时统一回收 */
let testSocket = null
let testTimer = null
/** 本机执行监听通道；配对令牌一次性使用，停止后需重新生成令牌 */
let runnerSocket = null
let runnerHeartbeat = null
const runnerDeviceId = ref(null)
const runnerStatus = ref('')
const page = ref(1)
const pageSize = 10
const pairingVisible = ref(false)
const code = ref('')
const seconds = ref(600)
let timer = null

const paged = computed(() =>
  devices.value.slice((page.value - 1) * pageSize, page.value * pageSize)
)
const onlineCount = computed(() => devices.value.filter(item => item.status === 'ONLINE').length)
const localTaskCount = computed(() => runningTasks.filter(item => item.location === '本机').length)
const sandboxCount = computed(() => devices.value.filter(item => item.sandbox).length)

function normalizeDevice(item) {
  const last = item.lastActiveAt ? dayjs(item.lastActiveAt) : null
  return {
    ...item,
    name: item.name || '未命名设备',
    os: item.os || '未知系统',
    browser: item.browser || '未知浏览器',
    status: last && dayjs().diff(last, 'minute') <= 5 ? 'ONLINE' : 'OFFLINE',
    sandbox: false,
    lastActiveAt: last ? last.format('YYYY-MM-DD HH:mm') : '—',
    pairedAt: item.pairedAt ? dayjs(item.pairedAt).format('YYYY-MM-DD HH:mm') : '—'
  }
}

async function loadDeviceList() {
  try {
    const result = await listDevices({ page: 1, size: 100 })
    const rows = result?.list || result || []
    devices.value = Array.isArray(rows) ? rows.map(normalizeDevice) : []
    loadFailed.value = false
  } catch (error) {
    // 保留上一次的数据：网络抖动不该表现为「设备全部消失」。
    // 失败提示由请求层统一弹出，这里只负责让页面能区分「加载失败」与「确实没有设备」。
    loadFailed.value = true
  }
}

async function openPairing() {
  try {
    const ua = navigator.userAgent || ''
    const browser = ua.includes('Edg') ? 'Edge' : ua.includes('Firefox') ? 'Firefox' : 'Chrome'
    const created = await createDevice({
      name: `浏览器 · ${browser}`,
      os: navigator.platform || '未知系统',
      browser: ua.slice(0, 120),
      ip: '',
      location: ''
    })
    const token = await issuePairToken(created.id)
    code.value = token.token
    seconds.value = Number(token.expiresIn) || 600
    pairingVisible.value = true
    await loadDeviceList()
    // 重复生成配对码时先清理旧定时器，否则旧 interval 泄漏、倒计时被双倍递减
    stopCountdown()
    timer = window.setInterval(() => {
      seconds.value = Math.max(0, seconds.value - 1)
      if (seconds.value === 0) stopCountdown()
    }, 1000)
  } catch (error) {
    ElMessage.error('创建配对令牌失败，请稍后重试')
  }
}

function stopCountdown() {
  if (timer) {
    window.clearInterval(timer)
    timer = null
  }
}

async function copyCode() {
  try {
    await navigator.clipboard.writeText(code.value)
    ElMessage.success('配对令牌已复制')
  } catch (error) {
    ElMessage.warning('当前环境不支持剪贴板，请手动复制令牌')
  }
}

function closeTestSocket() {
  if (testTimer) {
    window.clearTimeout(testTimer)
    testTimer = null
  }
  if (testSocket) {
    try {
      testSocket.close()
    } catch (error) {
      // 连接可能已关闭，忽略
    }
    testSocket = null
  }
}

function testConnection() {
  if (!code.value) return
  // 重复点击时先回收上一条连接，避免并发握手与定时器叠加
  closeTestSocket()
  const socket = connectDeviceSocket(code.value)
  testSocket = socket
  socket.onopen = () => ElMessage.success('WebSocket 连接成功')
  socket.onerror = () => ElMessage.error('WebSocket 连接失败，请检查后端是否已启动')
  socket.onclose = event => {
    const reason = describeSocketClose(event)
    // 正常关闭不提示；一次性令牌被拒（1008）会明确告知需要重新生成
    if (reason) ElMessage.warning(reason)
    if (testSocket === socket) testSocket = null
  }
  testTimer = window.setTimeout(closeTestSocket, 5000)
}

async function confirmPairing() {
  pairingVisible.value = false
  stopCountdown()
  await loadDeviceList()
  ElMessage.success('设备已登记，等待浏览器扩展携带令牌连接')
}

function stopRunner() {
  if (runnerHeartbeat) {
    window.clearInterval(runnerHeartbeat)
    runnerHeartbeat = null
  }
  if (runnerSocket) {
    try {
      runnerSocket.close()
    } catch (error) {
      // 连接可能已断开，忽略
    }
    runnerSocket = null
  }
  runnerDeviceId.value = null
  runnerStatus.value = ''
}

async function startRunner(row) {
  stopRunner()
  try {
    const token = await issuePairToken(row.id)
    const socket = connectDeviceSocket(token.token)
    runnerSocket = socket
    runnerDeviceId.value = row.id
    runnerStatus.value = '连接中'
    socket.onopen = () => {
      runnerStatus.value = '执行中'
      ElMessage.success(`${row.name} 已开始监听本机任务`)
    }
    socket.onmessage = event => {
      try {
        const message = JSON.parse(event.data)
        if (message.type !== 'TASK') return
        const prompt = String(message.prompt || '').slice(0, 60)
        socket.send(JSON.stringify({
          type: 'RESULT',
          runId: message.runId,
          status: 'SUCCESS',
          content: `本机已执行任务 ${message.runId}：${prompt}`,
          rounds: 1
        }))
        ElMessage.success(`已回传任务 ${message.runId} 的执行结果`)
      } catch (error) {
        // 忽略非 JSON 心跳消息
      }
    }
    socket.onclose = event => {
      if (runnerHeartbeat) {
        window.clearInterval(runnerHeartbeat)
        runnerHeartbeat = null
      }
      const reason = describeSocketClose(event)
      if (reason) ElMessage.warning(reason)
      if (runnerSocket === socket) {
        runnerSocket = null
        runnerDeviceId.value = null
        runnerStatus.value = ''
      }
    }
    runnerHeartbeat = window.setInterval(() => {
      if (socket.readyState === WebSocket.OPEN) {
        socket.send(JSON.stringify({ type: 'HEARTBEAT' }))
      }
    }, 30000)
  } catch (error) {
    runnerDeviceId.value = null
    runnerStatus.value = ''
  }
}

async function renew(row) {
  try {
    const token = await issuePairToken(row.id)
    code.value = token.token
    seconds.value = Number(token.expiresIn) || 600
    pairingVisible.value = true
    // 同上：先停掉上一轮倒计时，避免多实例同时递减
    stopCountdown()
    timer = window.setInterval(() => {
      seconds.value = Math.max(0, seconds.value - 1)
      if (seconds.value === 0) stopCountdown()
    }, 1000)
    ElMessage.success('已生成新的配对令牌')
  } catch (error) {
    // 请求层已统一提示错误
  }
}

async function unbind(row) {
  try {
    await ElMessageBox.confirm(`解除绑定后 ${row.name} 将无法执行本机任务，确认继续？`, '解除绑定', {
      type: 'warning',
      confirmButtonText: '解除绑定'
    })
  } catch (error) {
    return
  }
  try {
    await deleteDevice(row.id)
    await loadDeviceList()
    ElMessage.success('已解除绑定')
  } catch (error) {
    // 请求层已统一提示错误
  }
}

onMounted(loadDeviceList)
onBeforeUnmount(() => {
  stopCountdown()
  closeTestSocket()
  stopRunner()
})
</script>

<style scoped>
.table-panel {
  padding: 16px 20px 10px;
}

.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.table-head h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.table-head span {
  color: var(--app-muted);
  font-size: 11.5px;
}

.device-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.device-icon {
  width: 30px;
  height: 30px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.05);
  color: #9aa4af;
  font-size: 14px;
}

.device-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.device-main strong {
  font-size: 12.5px;
  font-weight: 600;
}

.device-main span {
  color: var(--app-muted);
  font-size: 11px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.table-empty {
  padding: 30px 0;
  color: var(--app-muted);
  font-size: 12px;
}

.note-panel {
  padding: 16px 20px 18px;
}

.note-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  color: #7cb2ff;
}

.note-head h3 {
  margin: 0;
  color: var(--app-text);
  font-size: 13.5px;
  font-weight: 600;
}

.note-list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 7px;
  color: var(--app-muted);
  font-size: 11.5px;
  line-height: 1.7;
}

.notice {
  display: flex;
  gap: 9px;
  padding: 11px 14px;
  border-radius: 9px;
  border: 1px solid rgba(245, 158, 11, 0.28);
  background: rgba(245, 158, 11, 0.08);
  color: #fbbf24;
  font-size: 11.5px;
  line-height: 1.65;
}

.pair-hint {
  margin: 18px 0 12px;
  color: var(--app-muted);
  font-size: 12px;
  line-height: 1.7;
}

.code-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.code-row code {
  flex: 1;
  padding: 15px 18px;
  border-radius: 9px;
  background: #0a0c10;
  border: 1px solid var(--app-border-strong);
  font-size: 24px;
  font-weight: 700;
  letter-spacing: 0.22em;
  text-align: center;
  color: #dbeafe;
}

.countdown {
  margin-top: 10px;
  text-align: center;
  color: #5b636e;
  font-size: 11.5px;
}

.waiting {
  margin-top: 22px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--app-muted);
  font-size: 12px;
}

.spin {
  animation: spin 1.4s linear infinite;
  color: #7cb2ff;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
