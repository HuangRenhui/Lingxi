<template>
  <div class="admin-page">
    <PageHeader
      title="平台接入"
      description="管理上游通道：接口地址、密钥、限速与超时；模型条目的名称、图标与定价在「模型管理」中维护。"
      flush
    >
      <el-button round @click="goModels">
        <el-icon><Cpu /></el-icon>
        模型管理
      </el-button>
      <el-button type="primary" round @click="openCreate">
        <el-icon><Plus /></el-icon>
        接入新平台
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="接入平台" :value="providers.length" icon="Connection" :hint="`${stats.enabled} 个已启用`" />
      <StatCard label="今日调用" :value="formatNumber(stats.todayCalls)" icon="DataLine" hint="今日 00:00 起按渠道聚合" />
      <StatCard label="平均延迟" :value="stats.avgLatency ?? '—'" :unit="stats.avgLatency == null ? '' : 'ms'" icon="Timer" hint="今日成功调用平均耗时" />
      <StatCard label="降速中" :value="stats.throttled" icon="Warning" hint="档位为降速的平台，配置暂不参与限流" />
    </section>

    <section class="filters panel">
      <el-input v-model="keyword" class="filter-search" placeholder="搜索平台、厂商或模型" clearable>
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="status" class="filter-item">
        <el-option label="全部状态" value="all" />
        <el-option label="已启用" value="enabled" />
        <el-option label="已停用" value="disabled" />
      </el-select>
      <el-select v-model="speedTier" class="filter-item">
        <el-option label="全部速率档位" value="all" />
        <el-option v-for="tier in providerSpeedTiers" :key="tier.value" :label="tier.label" :value="tier.value" />
      </el-select>
      <el-button round @click="resetFilters">重置筛选</el-button>
    </section>

    <section class="panel table-panel">
      <div class="table-head">
        <h3>模型接入平台</h3>
        <span>共 {{ filtered.length }} 个平台 · 调节档位立即生效</span>
      </div>
      <el-table :data="paged">
        <el-table-column label="平台" min-width="190">
          <template #default="{ row }">
            <div class="user-cell">
              <span
                class="platform-logo"
                :style="{ background: `${row.color}22`, borderColor: `${row.color}66`, color: row.color }"
              >
                {{ row.letter }}
              </span>
              <span class="user-cell-main">
                <strong>{{ row.name }}</strong>
                <span>{{ row.vendor }}</span>
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="接入模型" min-width="240">
          <template #default="{ row }">
            <div v-if="row.models.length" class="model-tags">
              <em v-for="model in row.models.slice(0, 2)" :key="model">{{ model }}</em>
              <em v-if="row.models.length > 2" class="more">+{{ row.models.length - 2 }}</em>
            </div>
            <span v-else class="cell-muted">待绑定模型</span>
          </template>
        </el-table-column>
        <el-table-column label="速率档位" width="272">
          <template #default="{ row }">
            <div class="speed-switch">
              <button
                v-for="tier in providerSpeedTiers"
                :key="tier.value"
                type="button"
                :class="[tier.value, { active: row.speedTier === tier.value }]"
                :title="`${tier.label}：${tier.rpm} RPM / ${tier.concurrency} 并发`"
                @click="changeTier(row, tier)"
              >
                {{ tier.label }}
              </button>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="限流参数" width="132">
          <template #default="{ row }">
            <span class="money">{{ row.rpm }} RPM</span>
            <span class="cell-sub">并发 {{ row.concurrency }}</span>
          </template>
        </el-table-column>
        <el-table-column label="今日调用" width="104">
          <template #default="{ row }"><span class="money">{{ formatNumber(row.todayCalls) }}</span></template>
        </el-table-column>
        <el-table-column label="平均延迟" width="100">
          <template #default="{ row }">
            <span :class="['latency', latencyLevel(row.latency)]">{{ row.latency ? `${row.latency} ms` : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成功率" width="92">
          <template #default="{ row }">{{ Number(row.successRate).toFixed(1) }}%</template>
        </el-table-column>
        <el-table-column label="状态" width="82">
          <template #default="{ row }">
            <el-switch v-model="row.enabled" @change="onToggle(row)" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openConfig(row)">配置</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">没有匹配的接入平台</div>
        </template>
      </el-table>
      <TablePager v-model:page="page" :total="filtered.length" />
    </section>

    <el-drawer v-model="drawerVisible" title="接入配置" size="480px" append-to-body>
      <template v-if="activeProvider">
        <div class="platform-head">
          <span
            class="platform-logo big"
            :style="{ background: `${activeProvider.color}22`, borderColor: `${activeProvider.color}66`, color: activeProvider.color }"
          >
            {{ activeProvider.letter }}
          </span>
          <div class="platform-head-main">
            <strong>{{ activeProvider.name }}</strong>
            <span>{{ activeProvider.vendor }} · 最近更新 {{ activeProvider.updatedAt }}</span>
          </div>
          <el-tag :type="activeProvider.enabled ? 'success' : 'info'" size="small" effect="plain">
            {{ activeProvider.enabled ? '启用中' : '已停用' }}
          </el-tag>
        </div>

        <el-form label-position="top" class="provider-form">
          <el-form-item label="接口地址">
            <el-input v-model="form.apiBase" placeholder="https://api.example.com/v1" />
          </el-form-item>
          <el-form-item label="API Key">
            <el-input v-model="form.apiKey" type="password" show-password placeholder="请输入平台密钥" />
            <div v-if="activeProvider?.apiKeyPreview" class="key-preview">
              当前密钥 {{ activeProvider.apiKeyPreview }}，留空表示不更换
            </div>
          </el-form-item>
          <el-form-item label="速率档位">
            <el-select v-model="form.speedTier" @change="onFormTierChange">
              <el-option
                v-for="tier in providerSpeedTiers"
                :key="tier.value"
                :label="`${tier.label} · ${tier.rpm} RPM / ${tier.concurrency} 并发`"
                :value="tier.value"
              />
            </el-select>
          </el-form-item>
          <div class="form-row">
            <el-form-item label="每分钟请求数（RPM）">
              <el-input-number v-model="form.rpm" :min="10" :max="10000" :step="10" controls-position="right" />
            </el-form-item>
            <el-form-item label="最大并发">
              <el-input-number v-model="form.concurrency" :min="1" :max="500" controls-position="right" />
            </el-form-item>
          </div>
          <div class="form-row">
            <el-form-item label="超时时间（秒）">
              <el-input-number v-model="form.timeout" :min="10" :max="300" :step="10" controls-position="right" />
            </el-form-item>
            <el-form-item label="失败重试次数">
              <el-input-number v-model="form.retries" :min="0" :max="5" controls-position="right" />
            </el-form-item>
          </div>
          <el-form-item label="接入模型">
            <el-select
              v-model="form.models"
              multiple
              filterable
              allow-create
              default-first-option
              placeholder="输入模型名称后回车添加"
            >
              <el-option v-for="model in activeProvider.models" :key="model" :label="model" :value="model" />
            </el-select>
          </el-form-item>
          <el-form-item label="平台状态">
            <el-switch v-model="form.enabled" active-text="启用" inactive-text="停用" />
          </el-form-item>
        </el-form>

        <div class="drawer-foot">
          <el-button round @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" round @click="saveConfig">保存配置</el-button>
        </div>
      </template>
    </el-drawer>

    <el-dialog v-model="createVisible" title="接入新平台" width="480px" append-to-body>
      <el-form label-position="top" class="provider-form">
        <el-form-item label="平台名称" required>
          <el-input v-model="createForm.name" placeholder="例如：Mistral AI" />
        </el-form-item>
        <el-form-item label="厂商">
          <el-input v-model="createForm.vendor" placeholder="例如：Mistral" />
        </el-form-item>
        <el-form-item label="接口地址">
          <el-input v-model="createForm.apiBase" placeholder="https://api.example.com/v1" />
        </el-form-item>
        <el-form-item label="API Key">
          <el-input v-model="createForm.apiKey" type="password" show-password placeholder="请输入平台密钥" />
        </el-form-item>
        <el-form-item label="上游模型标识" required>
          <el-input v-model="createForm.model" placeholder="例如：openai/gpt-4o-mini" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button round @click="createVisible = false">取消</el-button>
        <el-button type="primary" round @click="submitCreate">确认接入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import TablePager from '@/components/TablePager.vue'
import { loadAdminProviders, providerSpeedTiers, saveAdminProviders } from '@/mock/admin'
import { getAdminSession } from '@/utils/auth'
import { createModelChannel, getModelChannelStats, listModelChannels, updateModelChannel } from '@/api/modelChannel'
import { matchKeyword } from '@/utils/text'

const router = useRouter()

function goModels() {
  const base = `/${import.meta.env.VITE_ADMIN_PATH || 'lingxi-console-7c3f'}`
  router.push(`${base}/models`)
}

const providers = ref(loadAdminProviders())
// 管理员登录后从后端读取渠道；上游 Key 只在后端加密保存，页面不缓存明文
const backendMode = ref(Boolean(getAdminSession()))
const keyword = ref('')
const status = ref('all')
const speedTier = ref('all')
const drawerVisible = ref(false)
const activeProvider = ref(null)
const createVisible = ref(false)
const page = ref(1)
const pageSize = 10

const form = reactive({
  apiBase: '',
  apiKey: '',
  speedTier: 'standard',
  rpm: 300,
  concurrency: 20,
  timeout: 90,
  retries: 2,
  models: [],
  enabled: true
})

const createForm = reactive({
  name: '',
  vendor: '',
  apiBase: '',
  apiKey: '',
  model: ''
})

const TIER_WEIGHTS = { slow: 50, standard: 100, fast: 200, turbo: 400 }

function tierFromWeight(weight) {
  const value = Number(weight) || 100
  if (value <= 60) return 'slow'
  if (value <= 150) return 'standard'
  if (value <= 300) return 'fast'
  return 'turbo'
}

function mapChannel(item, stat) {
  const speedTier = tierFromWeight(item.weight)
  const tier = providerSpeedTiers.find(row => row.value === speedTier) || providerSpeedTiers[1]
  const metric = stat || {}
  return {
    id: item.id,
    name: item.name,
    vendor: item.provider || '自定义',
    letter: (item.name || '?').slice(0, 1),
    color: '#3b82f6',
    enabled: item.enabled === 1,
    speedTier: tier.value,
    rpm: Number(item.rpm ?? 300),
    concurrency: Number(item.concurrency ?? 20),
    latency: metric.avgLatencyMs == null ? null : Number(metric.avgLatencyMs),
    successRate: metric.successRate == null ? null : Number(metric.successRate),
    apiBase: item.baseUrl,
    apiKey: '',
    apiKeyPreview: item.apiKeyPreview || '',
    timeout: item.timeoutSeconds || 60,
    retries: Number(item.retries ?? 2),
    models: item.model ? [item.model] : [],
    todayCalls: Number(metric.todayCalls || 0),
    updatedAt: item.updatedAt || '',
    backend: true
  }
}

async function loadProviders() {
  if (!backendMode.value) {
    providers.value = loadAdminProviders()
    return
  }
  const [result, statResult] = await Promise.all([
    listModelChannels({ page: 1, size: 100 }),
    getModelChannelStats().catch(() => [])
  ])
  const list = Array.isArray(result?.list) ? result.list : []
  const statRows = Array.isArray(statResult) ? statResult : []
  const statsById = new Map(statRows.map(row => [Number(row.channelId), row]))
  providers.value = list.map(item => mapChannel(item, statsById.get(Number(item.id))))
}

const filtered = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return providers.value.filter(item => {
    // models 可能是 null 或含非字符串元素，交给 textOf 逐项归一后再匹配
    const hit = matchKeyword(text, item.name, item.vendor, ...(Array.isArray(item.models) ? item.models : []))
    const matchStatus =
      status.value === 'all' || (status.value === 'enabled' ? item.enabled : !item.enabled)
    const matchSpeed = speedTier.value === 'all' || item.speedTier === speedTier.value
    return hit && matchStatus && matchSpeed
  })
})

const paged = computed(() =>
  filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize)
)

watch([keyword, status, speedTier], () => {
  page.value = 1
})

const stats = computed(() => {
  const enabled = providers.value.filter(item => item.enabled)
  const latencies = enabled
    .map(item => Number(item.latency))
    .filter(value => Number.isFinite(value))
  return {
    enabled: enabled.length,
    todayCalls: providers.value.reduce((sum, item) => sum + Number(item.todayCalls || 0), 0),
    avgLatency: latencies.length
      ? Math.round(latencies.reduce((sum, value) => sum + value, 0) / latencies.length)
      : null,
    throttled: providers.value.filter(item => item.speedTier === 'slow').length
  }
})

function formatNumber(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function latencyLevel(latency) {
  if (!latency) return ''
  if (latency <= 800) return 'good'
  if (latency <= 1400) return 'normal'
  return 'slow'
}

function resetFilters() {
  keyword.value = ''
  status.value = 'all'
  speedTier.value = 'all'
}

async function onToggle(row) {
  if (row.backend) {
    try {
      await updateModelChannel(row.id, { enabled: row.enabled ? 1 : 0 })
      ElMessage.success(`${row.name} 已${row.enabled ? '启用' : '停用'}`)
      await loadProviders()
    } catch (error) {
      row.enabled = !row.enabled
    }
    return
  }
  row.updatedAt = dayjs().format('YYYY-MM-DD HH:mm')
  saveAdminProviders(providers.value)
  ElMessage.success(`${row.name} 已${row.enabled ? '启用' : '停用'}`)
}

async function changeTier(row, tier) {
  if (row.speedTier === tier.value) return
  if (row.backend) {
    try {
      await updateModelChannel(row.id, {
        weight: TIER_WEIGHTS[tier.value] || 100,
        rpm: tier.rpm,
        concurrency: tier.concurrency,
        retries: row.retries ?? 2
      })
      row.speedTier = tier.value
      row.rpm = tier.rpm
      row.concurrency = tier.concurrency
      ElMessage.success(`${row.name} 已${tier.label}，档位配置已更新`)
      await loadProviders()
    } catch (error) {
      // 请求封装已统一提示错误，这里不重复弹窗
    }
    return
  }
  row.speedTier = tier.value
  row.rpm = tier.rpm
  row.concurrency = tier.concurrency
  row.updatedAt = dayjs().format('YYYY-MM-DD HH:mm')
  saveAdminProviders(providers.value)
  ElMessage.success(`${row.name} 已${tier.label}，档位配置已更新`)
}

function openConfig(row) {
  activeProvider.value = row
  Object.assign(form, {
    apiBase: row.apiBase,
    // 后端渠道不返回 Key 明文；留空表示不更换
    apiKey: row.backend ? '' : row.apiKey,
    speedTier: row.speedTier,
    rpm: row.rpm,
    concurrency: row.concurrency,
    timeout: row.timeout,
    retries: row.retries,
    models: [...row.models],
    enabled: row.enabled
  })
  drawerVisible.value = true
}

function onFormTierChange(value) {
  const tier = providerSpeedTiers.find(item => item.value === value)
  if (!tier) return
  form.rpm = tier.rpm
  form.concurrency = tier.concurrency
}

async function saveConfig() {
  if (!activeProvider.value) return
  if (!form.apiBase.trim()) {
    ElMessage.warning('请填写接口地址')
    return
  }
  const model = form.models.find(item => typeof item === 'string' && item.trim())

  if (activeProvider.value.backend) {
    if (!model) {
      ElMessage.warning('模型渠道需要绑定一个上游模型')
      return
    }
    if (!form.apiKey.trim() && !activeProvider.value.apiKeyPreview) {
      ElMessage.warning('请填写上游 API Key')
      return
    }
    const payload = {
      baseUrl: form.apiBase.trim(),
      model,
      provider: activeProvider.value.vendor,
      weight: TIER_WEIGHTS[form.speedTier] || 100,
      rpm: form.rpm,
      concurrency: form.concurrency,
      retries: form.retries,
      enabled: form.enabled ? 1 : 0,
      timeoutSeconds: form.timeout
    }
    if (form.apiKey.trim()) payload.apiKey = form.apiKey.trim()
    try {
      await updateModelChannel(activeProvider.value.id, payload)
      drawerVisible.value = false
      await loadProviders()
      ElMessage.success(`${activeProvider.value.name} 配置已保存`)
    } catch (error) {
      // 请求封装已统一提示错误
    }
    return
  }

  Object.assign(activeProvider.value, {
    apiBase: form.apiBase.trim(),
    apiKey: form.apiKey,
    speedTier: form.speedTier,
    rpm: form.rpm,
    concurrency: form.concurrency,
    timeout: form.timeout,
    retries: form.retries,
    models: [...form.models],
    enabled: form.enabled,
    updatedAt: dayjs().format('YYYY-MM-DD HH:mm')
  })
  saveAdminProviders(providers.value)
  drawerVisible.value = false
  ElMessage.success(`${activeProvider.value.name} 配置已保存`)
}

function openCreate() {
  Object.assign(createForm, { name: '', vendor: '', apiBase: '', apiKey: '', model: '' })
  createVisible.value = true
}

async function submitCreate() {
  const name = createForm.name.trim()
  if (!name) {
    ElMessage.warning('请填写平台名称')
    return
  }
  if (!createForm.apiBase.trim()) {
    ElMessage.warning('请填写接口地址')
    return
  }
  if (!createForm.apiKey.trim()) {
    ElMessage.warning('请填写上游 API Key')
    return
  }

  if (backendMode.value) {
    const model = createForm.model.trim()
    if (!model) {
      ElMessage.warning('请填写上游模型标识')
      return
    }
    try {
      await createModelChannel({
        name,
        provider: createForm.vendor.trim() || '自定义',
        baseUrl: createForm.apiBase.trim(),
        apiKey: createForm.apiKey.trim(),
        model,
        weight: 100,
        timeoutSeconds: 90,
        enabled: 0
      })
      createVisible.value = false
      await loadProviders()
      ElMessage.success(`${name} 已接入，请启用后对外提供服务`)
    } catch (error) {
      // 请求封装已统一提示错误
    }
    return
  }

  providers.value.unshift({
    id: `provider-${Date.now()}`,
    name,
    vendor: createForm.vendor.trim() || '自定义',
    letter: name.slice(0, 1),
    color: '#3b82f6',
    enabled: false,
    speedTier: 'standard',
    rpm: 300,
    concurrency: 20,
    latency: 0,
    successRate: 100,
    apiBase: createForm.apiBase.trim(),
    apiKey: createForm.apiKey,
    timeout: 90,
    retries: 2,
    models: createForm.model.trim() ? [createForm.model.trim()] : [],
    todayCalls: 0,
    updatedAt: dayjs().format('YYYY-MM-DD HH:mm')
  })
  saveAdminProviders(providers.value)
  createVisible.value = false
  ElMessage.success(`${name} 已接入，请补充配置后启用`)
}

onMounted(loadProviders)
</script>

<style scoped>
.platform-logo {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--app-border);
  border-radius: 9px;
  font-size: 13px;
  font-weight: 700;
}

.platform-logo.big {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  font-size: 17px;
}

.model-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.model-tags em {
  font-style: normal;
  padding: 2px 7px;
  border-radius: 999px;
  border: 1px solid var(--app-border);
  background: rgba(255, 255, 255, 0.03);
  color: var(--app-muted);
  font-size: 10.5px;
  white-space: nowrap;
}

.model-tags em.more {
  color: #7cb2ff;
  border-color: rgba(59, 130, 246, 0.3);
  background: rgba(59, 130, 246, 0.1);
}

.cell-muted {
  color: var(--app-muted);
  font-size: 11.5px;
}

.speed-switch {
  display: inline-flex;
  gap: 2px;
  padding: 2px;
  border: 1px solid var(--app-border);
  border-radius: 9px;
  background: var(--app-surface-2);
}

.speed-switch button {
  height: 24px;
  padding: 0 9px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--app-muted);
  font-size: 11.5px;
  cursor: pointer;
  transition: all 0.16s ease;
}

.speed-switch button:hover {
  color: var(--app-text);
  background: rgba(255, 255, 255, 0.05);
}

.speed-switch button.active.slow {
  color: #fbbf24;
  background: rgba(245, 158, 11, 0.14);
  box-shadow: inset 0 0 0 1px rgba(245, 158, 11, 0.35);
}

.speed-switch button.active.standard {
  color: #93c5fd;
  background: rgba(59, 130, 246, 0.14);
  box-shadow: inset 0 0 0 1px rgba(59, 130, 246, 0.35);
}

.speed-switch button.active.fast {
  color: #34d399;
  background: rgba(16, 185, 129, 0.14);
  box-shadow: inset 0 0 0 1px rgba(16, 185, 129, 0.35);
}

.speed-switch button.active.turbo {
  color: #c084fc;
  background: rgba(168, 85, 247, 0.16);
  box-shadow: inset 0 0 0 1px rgba(168, 85, 247, 0.38);
}

.latency.good {
  color: #34d399;
}

.latency.normal {
  color: #fbbf24;
}

.latency.slow {
  color: #f87171;
}

.platform-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 4px 0 18px;
  border-bottom: 1px solid var(--app-border);
}

.platform-head-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.platform-head-main strong {
  font-size: 15px;
}

.platform-head-main span {
  color: var(--app-muted);
  font-size: 11.5px;
}

.provider-form {
  margin-top: 18px;
}

.key-preview {
  margin-top: 6px;
  color: var(--app-muted);
  font-size: 11.5px;
}

.provider-form :deep(.el-select),
.provider-form :deep(.el-input-number) {
  width: 100%;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.drawer-foot {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 8px;
}
</style>
