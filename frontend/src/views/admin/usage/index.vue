<template>
  <div class="admin-page">
    <PageHeader title="用量记录" description="全平台调用流水与积分消耗。" flush>
      <el-button round @click="exportCsv">
        <el-icon><Download /></el-icon>
        导出 CSV
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="筛选范围消耗" :value="summary.credits" unit="积分" icon="Coin" hint="按实际扣费统计" />
      <StatCard label="筛选范围调用" :value="summary.requests" unit="次" icon="DataLine" hint="全部服务合计" />
      <StatCard label="成功率" :value="`${summary.successRate}%`" icon="CircleCheck" :hint="`样本 ${summary.requests} 条调用`" />
      <StatCard label="平均耗时" :value="`${summary.avgDuration}s`" icon="Timer" hint="按成功调用计算" />
    </section>

    <section class="panel trend-panel">
      <div class="table-head">
        <h3>调用趋势</h3>
        <span>柱状高度按每日调用次数绘制</span>
      </div>
      <UsageTrend :points="points" />
    </section>

    <section class="filters panel">
      <el-input v-model="keyword" class="filter-search" placeholder="搜索用户、昵称或接口" clearable>
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="service" class="filter-item">
        <el-option label="全部服务" value="all" />
        <el-option label="对话" value="CHAT" />
        <el-option label="图像生成" value="IMAGE" />
        <el-option label="视频生成" value="VIDEO" />
        <el-option label="音乐生成" value="MUSIC" />
      </el-select>
      <el-select v-model="status" class="filter-item">
        <el-option label="全部状态码" value="all" />
        <el-option label="200" :value="200" />
        <el-option label="400" :value="400" />
        <el-option label="500" :value="500" />
      </el-select>
      <el-date-picker
        v-model="range"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        class="range-picker"
      />
      <el-button round @click="resetFilters">重置筛选</el-button>
    </section>

    <section class="panel table-panel">
      <div class="table-head">
        <h3>调用明细</h3>
        <span>共 {{ total }} 条记录</span>
      </div>
      <el-table v-loading="loading" :data="records">
        <el-table-column prop="createdAt" label="时间" width="160" />
        <el-table-column label="用户" width="130">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="avatar">{{ row.user.slice(0, 1) }}</span>
              <span class="user-cell-main">
                <strong>{{ row.user }}</strong>
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="service" label="服务" width="110" />
        <el-table-column prop="operation" label="接口操作" min-width="240" />
        <el-table-column label="状态码" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.statusCode)" size="small" effect="plain">{{ row.statusCode }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="duration" label="耗时" width="90" />
        <el-table-column label="扣除积分" width="110">
          <template #default="{ row }">
            <span class="money">{{ Number(row.credits).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">没有匹配的调用记录</div>
        </template>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          layout="prev, pager, next"
          :page-size="pageSize"
          :total="total"
          background
        />
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import UsageTrend from '@/components/UsageTrend.vue'
import { getAdminUsageStats, listAdminUsages } from '@/api/adminUsage'
import { fetchAllPages } from '@/utils/pagination'
import { downloadCsv } from '@/utils/csv'

const SERVICE_LABEL = {
  CHAT: '对话',
  IMAGE: '图像生成',
  VIDEO: '视频生成',
  MUSIC: '音乐生成'
}

const EMPTY_STATS = {
  totalRequests: 0,
  successRequests: 0,
  successRate: 0,
  totalCredits: 0,
  avgDurationMs: 0,
  trend: []
}

const records = ref([])
const total = ref(0)
const loading = ref(false)
const stats = ref({ ...EMPTY_STATS })
const keyword = ref('')
const service = ref('all')
const status = ref('all')
const range = ref([])
const page = ref(1)
const pageSize = 10
let filterTimer = null

function filterParams() {
  return {
    keyword: keyword.value.trim() || undefined,
    service: service.value === 'all' ? undefined : service.value,
    statusCode: status.value === 'all' ? undefined : status.value,
    startDate: range.value?.length === 2 ? dayjs(range.value[0]).format('YYYY-MM-DD') : undefined,
    endDate: range.value?.length === 2 ? dayjs(range.value[1]).format('YYYY-MM-DD') : undefined
  }
}

function formatTime(value) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '—'
}

function normalize(row) {
  return {
    id: row.id,
    createdAt: formatTime(row.createdAt),
    user: row.nickname || row.username || `用户 ${row.userId}`,
    username: row.username,
    service: SERVICE_LABEL[row.service] || row.service || '—',
    operation: row.operation || '—',
    statusCode: row.statusCode,
    duration: `${(Number(row.durationMs || 0) / 1000).toFixed(2)}s`,
    credits: Number(row.chargeCredits) || 0
  }
}

async function fetchRecords() {
  loading.value = true
  try {
    const result = await listAdminUsages({ page: page.value, size: pageSize, ...filterParams() })
    records.value = (result?.list || []).map(normalize)
    total.value = Number(result?.total || 0)
  } catch (error) {
    records.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function fetchStats() {
  try {
    stats.value = { ...EMPTY_STATS, ...(await getAdminUsageStats(filterParams())) }
  } catch (error) {
    stats.value = { ...EMPTY_STATS }
  }
}

async function refresh() {
  await Promise.all([fetchRecords(), fetchStats()])
}

onMounted(refresh)

const summary = computed(() => ({
  credits: Number(stats.value.totalCredits || 0).toFixed(2),
  requests: Number(stats.value.totalRequests || 0),
  successRate: Number(stats.value.successRate || 0).toFixed(1),
  avgDuration: (Number(stats.value.avgDurationMs || 0) / 1000).toFixed(2)
}))

const points = computed(() => stats.value.trend || [])

watch([keyword, service, status, range], () => {
  page.value = 1
  clearTimeout(filterTimer)
  filterTimer = setTimeout(refresh, 250)
})

watch(page, fetchRecords)

function resetFilters() {
  keyword.value = ''
  service.value = 'all'
  status.value = 'all'
  range.value = []
}

function statusTag(code) {
  if (code === 200) return 'success'
  if (code === 400) return 'warning'
  return 'danger'
}

async function exportCsv() {
  try {
    const result = await fetchAllPages(params => listAdminUsages({ ...params, ...filterParams() }))
    const list = (result?.list || []).map(normalize)
    if (!list.length) {
      ElMessage.info('当前筛选条件下没有可导出的调用记录')
      return
    }
    downloadCsv(
      `用量记录-${dayjs().format('YYYYMMDD')}.csv`,
      ['时间', '用户', '服务', '接口操作', '状态码', '耗时', '扣除积分'],
      list.map(record => [
        record.createdAt,
        record.user,
        record.service,
        record.operation,
        record.statusCode,
        record.duration,
        record.credits
      ])
    )
    ElMessage.success(`已导出 ${list.length} 条调用记录`)
  } catch (error) {
    ElMessage.error('导出失败，请稍后重试')
  }
}
</script>

<style scoped>
.trend-panel {
  padding: 4px 20px 18px;
}

.range-picker {
  width: 280px;
}

@media (max-width: 1000px) {
  .range-picker {
    width: 100%;
  }
}
</style>
