<template>
  <div class="admin-page">
    <PageHeader title="任务管理" description="集中查看与调度所有用户的定时任务。" flush>
      <el-button round @click="exportCsv">
        <el-icon><Download /></el-icon>
        导出 CSV
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="任务总数" :value="stats.total" icon="Timer" hint="全部用户创建" />
      <StatCard label="启用中" :value="stats.enabled" icon="CircleCheck" hint="按计划自动执行" />
      <StatCard label="累计运行" :value="stats.runs" icon="RefreshRight" hint="含所有历史执行" />
      <StatCard label="异常任务" :value="stats.failing" icon="Warning" hint="最近一次运行失败" />
    </section>

    <section class="filters panel">
      <el-input v-model="keyword" class="filter-search" placeholder="搜索任务名称、用户或模型" clearable>
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="status" class="filter-item">
        <el-option label="全部状态" value="all" />
        <el-option label="启用中" value="ENABLED" />
        <el-option label="已停用" value="DISABLED" />
      </el-select>
      <el-select v-model="location" class="filter-item">
        <el-option label="全部运行位置" value="all" />
        <el-option label="云端" value="云端" />
        <el-option label="本机" value="本机" />
      </el-select>
      <el-select v-model="model" class="filter-item" filterable>
        <el-option label="全部模型" value="all" />
        <el-option v-for="item in modelOptions" :key="item" :label="item" :value="item" />
      </el-select>
      <el-button round @click="resetFilters">重置筛选</el-button>
    </section>

    <section class="panel table-panel">
      <div class="table-head">
        <h3>任务列表</h3>
        <span>共 {{ backendMode ? total : filtered.length }} 个任务</span>
      </div>
      <el-table :data="paged" v-loading="loading">
        <el-table-column label="任务" min-width="230">
          <template #default="{ row }">
            <div class="task-cell">
              <strong>{{ row.name }}</strong>
              <span>{{ row.promptTemplate }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="所属用户" width="120">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="avatar">{{ row.user.slice(0, 1) }}</span>
              <span class="user-cell-main">
                <strong>{{ row.user }}</strong>
                <span>@{{ row.username }}</span>
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="model" label="模型" min-width="130" />
        <el-table-column prop="frequency" label="执行频率" width="130" />
        <el-table-column label="运行位置" width="100">
          <template #default="{ row }">
            <el-tag :type="row.location === '云端' ? 'primary' : 'info'" size="small" effect="plain">
              {{ row.location }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-switch
              v-model="row.status"
              active-value="ENABLED"
              inactive-value="DISABLED"
              @change="onStatusChange(row)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="runCount" label="运行次数" width="100" />
        <el-table-column prop="lastRunAt" label="最近运行" width="160" />
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">没有匹配的任务</div>
        </template>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          layout="prev, pager, next"
          :page-size="pageSize"
          :total="backendMode ? total : filtered.length"
          background
        />
      </div>
    </section>

    <el-drawer v-model="drawerVisible" title="任务详情" size="520px" append-to-body>
      <template v-if="activeTask">
        <div class="drawer-head">
          <div>
            <strong>{{ activeTask.name }}</strong>
            <span>@{{ activeTask.username }} · {{ activeTask.user }}</span>
          </div>
          <el-tag :type="activeTask.status === 'ENABLED' ? 'success' : 'info'" size="small" effect="plain">
            {{ activeTask.status === 'ENABLED' ? '启用中' : '已停用' }}
          </el-tag>
        </div>

        <div class="detail-section">任务配置</div>
        <div class="detail-list">
          <div class="detail-item">
            <span>模型</span>
            <strong>{{ activeTask.model }}</strong>
          </div>
          <div class="detail-item">
            <span>执行频率</span>
            <strong>{{ activeTask.frequency }}</strong>
          </div>
          <div class="detail-item">
            <span>运行位置</span>
            <strong>{{ activeTask.location }}</strong>
          </div>
          <div class="detail-item">
            <span>时区</span>
            <strong>{{ activeTask.timezone }}</strong>
          </div>
          <div class="detail-item">
            <span>最大轮次</span>
            <strong>{{ activeTask.maxRounds }}</strong>
          </div>
          <div class="detail-item">
            <span>最近状态</span>
            <strong>{{ activeTask.lastStatus }}</strong>
          </div>
          <div class="detail-item">
            <span>累计运行</span>
            <strong>{{ activeTask.runCount }} 次</strong>
          </div>
          <div class="detail-item">
            <span>最近运行</span>
            <strong>{{ activeTask.lastRunAt }}</strong>
          </div>
          <div class="detail-item full">
            <span>创建时间</span>
            <strong>{{ activeTask.createdAt }}</strong>
          </div>
        </div>

        <div class="detail-section">提示词</div>
        <pre class="prompt-block">{{ activeTask.promptTemplate }}</pre>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import { getAdminTaskStats, listAdminTasks as listBackendTasks, updateAdminTaskStatus } from '@/api/adminTask'
import { saveAdminTasks } from '@/mock/admin'
import { listAdminTasks as listDemoTasks } from '@/mock/platform'
import { downloadCsv } from '@/utils/csv'

const LAST_STATUS_LABEL = {
  SUCCESS: '成功',
  FAILED: '失败',
  RUNNING: '运行中',
  PENDING: '等待中',
  ROUND_LIMIT: '轮次上限',
  CANCELLED: '已取消'
}

const tasks = ref([])
const keyword = ref('')
const status = ref('all')
const location = ref('all')
const model = ref('all')
const page = ref(1)
const pageSize = 10
const total = ref(0)
const backendMode = ref(false)
const backendStats = ref(null)
const loading = ref(false)
const drawerVisible = ref(false)
const activeTask = ref(null)
let requestSeq = 0
let debounceTimer = null

const modelOptions = ref([])

// 后端模式直接渲染当前页；演示数据仍是全量数组，保持本地切片。
const filtered = computed(() => {
  if (backendMode.value) return tasks.value
  const text = keyword.value.trim().toLowerCase()
  return tasks.value.filter(task => {
    const matchKeyword =
      !text ||
      String(task.name || '').toLowerCase().includes(text) ||
      String(task.user || '').toLowerCase().includes(text) ||
      String(task.model || '').toLowerCase().includes(text)
    const matchStatus = status.value === 'all' || task.status === status.value
    const matchLocation = location.value === 'all' || task.location === location.value
    const matchModel = model.value === 'all' || task.model === model.value
    return matchKeyword && matchStatus && matchLocation && matchModel
  })
})

const paged = computed(() =>
  backendMode.value
    ? tasks.value
    : filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize)
)

const stats = computed(() => {
  if (backendMode.value && backendStats.value) {
    return {
      total: Number(backendStats.value.total || 0),
      enabled: Number(backendStats.value.enabled || 0),
      runs: Number(backendStats.value.runs || 0),
      failing: Number(backendStats.value.failing || 0)
    }
  }
  return {
    total: tasks.value.length,
    enabled: tasks.value.filter(task => task.status === 'ENABLED').length,
    runs: tasks.value.reduce((sum, task) => sum + (Number(task.runCount) || 0), 0),
    failing: tasks.value.filter(task => task.lastStatus === '失败').length
  }
})

function formatTime(value) {
  if (!value) return '—'
  const parsed = dayjs(value)
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm') : String(value)
}

function normalizeTask(row) {
  return {
    ...row,
    lastStatus: LAST_STATUS_LABEL[row.lastStatus] || row.lastStatus || '—',
    lastRunAt: formatTime(row.lastRunAt),
    createdAt: formatTime(row.createdAt)
  }
}

function queryParams(targetPage = page.value) {
  const params = { page: targetPage, size: pageSize }
  if (status.value !== 'all') params.status = status.value
  if (location.value !== 'all') params.location = location.value
  if (model.value !== 'all') params.model = model.value
  const text = keyword.value.trim()
  if (text) params.keyword = text
  return params
}

async function loadData() {
  if (debounceTimer) {
    clearTimeout(debounceTimer)
    debounceTimer = null
  }
  const seq = ++requestSeq
  loading.value = true
  try {
    const [result, summary] = await Promise.all([listBackendTasks(queryParams()), getAdminTaskStats()])
    if (seq !== requestSeq) return
    // Mock 适配器对被拦截的未知路径返回空 data，视为后端不可用
    if (!result || !Array.isArray(result.list)) throw new Error('任务接口不可用')
    backendMode.value = true
    tasks.value = result.list.map(normalizeTask)
    total.value = Number(result.total || 0)
    backendStats.value = summary || null
    modelOptions.value = [...new Set(tasks.value.map(task => task.model).filter(Boolean))]
  } catch (error) {
    if (seq !== requestSeq) return
    const httpStatus = error?.response?.status
    // 鉴权失败交给请求拦截器统一处理，不能用演示数据掩盖
    if (httpStatus === 401 || httpStatus === 403) return
    if (!httpStatus) {
      // 后端不可达时才回退本地演示数据
      backendMode.value = false
      const demo = listDemoTasks()
      tasks.value = demo
      total.value = demo.length
      backendStats.value = null
      modelOptions.value = [...new Set(demo.map(task => task.model).filter(Boolean))]
      return
    }
    backendMode.value = true
    tasks.value = []
    total.value = 0
    backendStats.value = null
    ElMessage.error(`任务加载失败：${error?.message || '请稍后重试'}`)
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function scheduleLoad(delay = 250) {
  if (debounceTimer) clearTimeout(debounceTimer)
  debounceTimer = setTimeout(loadData, delay)
}

onMounted(loadData)

watch([keyword, status, location, model], () => {
  page.value = 1
  scheduleLoad()
})

watch(page, () => {
  if (!backendMode.value) return
  scheduleLoad(0)
})

function resetFilters() {
  keyword.value = ''
  status.value = 'all'
  location.value = 'all'
  model.value = 'all'
}

async function onStatusChange(row) {
  const next = row.status
  if (backendMode.value) {
    try {
      await updateAdminTaskStatus(row.id, next)
      await loadData()
      ElMessage.success(`${row.name} 已${next === 'ENABLED' ? '启用' : '停用'}`)
    } catch (error) {
      const httpStatus = error?.response?.status
      if (httpStatus === 401 || httpStatus === 403) return
      row.status = next === 'ENABLED' ? 'DISABLED' : 'ENABLED'
      ElMessage.error(`状态更新失败：${error?.message || '请稍后重试'}`)
    }
    return
  }
  saveAdminTasks(tasks.value)
  ElMessage.success(`${row.name} 已${next === 'ENABLED' ? '启用' : '停用'}`)
}

function openDetail(row) {
  activeTask.value = row
  drawerVisible.value = true
}

async function exportCsv() {
  let rows = filtered.value
  if (backendMode.value) {
    try {
      const result = await listBackendTasks({ ...queryParams(1), page: 1, size: 100 })
      if (Array.isArray(result?.list)) rows = result.list.map(normalizeTask)
    } catch (error) {
      ElMessage.warning('导出接口不可用，已使用当前页数据')
    }
  }
  downloadCsv(
    `任务列表-${dayjs().format('YYYYMMDD')}.csv`,
    ['任务ID', '任务名称', '所属用户', '模型', '执行频率', '运行位置', '状态', '运行次数', '最近状态', '最近运行', '创建时间'],
    rows.map(task => [
      task.id,
      task.name,
      task.user,
      task.model,
      task.frequency,
      task.location,
      task.status === 'ENABLED' ? '启用中' : '已停用',
      task.runCount,
      task.lastStatus,
      task.lastRunAt,
      task.createdAt
    ])
  )
  ElMessage.success(`已导出 ${rows.length} 条任务数据`)
}
</script>

<style scoped>
.task-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.task-cell strong {
  font-size: 12.5px;
  font-weight: 600;
}

.task-cell span {
  max-width: 320px;
  color: var(--app-muted);
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.drawer-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 4px 0 18px;
  border-bottom: 1px solid var(--app-border);
}

.drawer-head strong {
  display: block;
  font-size: 15px;
  margin-bottom: 3px;
}

.drawer-head span {
  color: var(--app-muted);
  font-size: 11.5px;
}
</style>
