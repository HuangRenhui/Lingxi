<template>
  <div class="admin-page report-page">
    <PageHeader title="报表分析" description="营收、用量与用户结构实时看板。" flush>
      <el-button round @click="exportCsv">
        <el-icon><Download /></el-icon>
        导出当前明细
      </el-button>
    </PageHeader>

    <section class="filters panel">
      <el-date-picker
        v-model="range"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        class="range-picker"
      />
      <el-radio-group v-model="granularity" size="small">
        <el-radio-button label="day">按日</el-radio-button>
        <el-radio-button label="week">按周</el-radio-button>
        <el-radio-button label="month">按月</el-radio-button>
      </el-radio-group>
      <span class="filter-hint">{{ rangeLabel }} · {{ granularityLabel }}</span>
    </section>

    <section class="report-tabs">
      <button
        v-for="item in tabs"
        :key="item.key"
        :class="{ active: tab === item.key }"
        @click="tab = item.key"
      >
        {{ item.label }}
      </button>
    </section>

    <section class="stat-grid">
      <StatCard v-for="card in activeCards" :key="card.label" v-bind="card" />
    </section>

    <section class="report-grid">
      <div class="panel trend-card">
        <div class="table-head">
          <h3>{{ activeTab.label }}趋势</h3>
          <span>{{ granularityLabel }} · {{ rangeLabel }}</span>
        </div>
        <UsageTrend :points="trendPoints" :unit="trendUnit" />
      </div>

      <div class="panel share-card">
        <div class="table-head">
          <h3>{{ shareTitle }}</h3>
          <span>按{{ shareDimensionLabel }}统计</span>
        </div>
        <ul v-if="shareItems.length" class="share-list">
          <li v-for="item in shareItems" :key="item.name">
            <span class="share-name">
              <i :style="{ background: item.color }" />
              {{ item.name }}
            </span>
            <div class="share-track">
              <span :style="{ width: `${item.value}%`, background: item.color }" />
            </div>
            <span class="share-value">{{ item.count }} {{ shareCountUnit }} · {{ item.value }}%</span>
          </li>
        </ul>
        <div v-else class="share-empty">暂无数据</div>
      </div>
    </section>

    <section class="report-grid bottom">
      <div class="panel table-card">
        <div class="table-head">
          <h3>Top 模型</h3>
          <span>按调用次数排序</span>
        </div>
        <el-table v-loading="loading" :data="pagedModels" size="small">
          <el-table-column prop="name" label="模型" min-width="150" show-overflow-tooltip />
          <el-table-column label="调用" width="90">
            <template #default="{ row }">{{ Number(row.requests).toLocaleString() }}</template>
          </el-table-column>
          <el-table-column label="积分" width="100">
            <template #default="{ row }">{{ Number(row.credits).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="成本" width="100">
            <template #default="{ row }">{{ Number(row.cost).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="占比" min-width="120">
            <template #default="{ row }">
              <div class="share-cell">
                <el-progress :percentage="Math.min(100, Number(row.share))" :stroke-width="6" :show-text="false" />
                <span>{{ row.share }}%</span>
              </div>
            </template>
          </el-table-column>
          <template #empty>
            <div class="table-empty">暂无模型调用数据</div>
          </template>
        </el-table>
        <TablePager v-model:page="modelPage" :total="topModels.length" />
      </div>

      <div class="panel table-card">
        <div class="table-head">
          <h3>Top 用户</h3>
          <span>按积分消耗排序</span>
        </div>
        <el-table v-loading="loading" :data="pagedUsers" size="small">
          <el-table-column label="用户" min-width="150">
            <template #default="{ row }">
              <div class="user-cell">
                <span class="avatar">{{ row.name.slice(0, 1) }}</span>
                <span class="user-cell-main">
                  <strong>{{ row.name }}</strong>
                  <span>{{ row.username || '—' }}</span>
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="plan" label="套餐" width="100" />
          <el-table-column label="调用" width="90">
            <template #default="{ row }">{{ Number(row.requests).toLocaleString() }}</template>
          </el-table-column>
          <el-table-column label="积分" width="100">
            <template #default="{ row }">{{ Number(row.credits).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="成本" width="100">
            <template #default="{ row }">{{ Number(row.cost).toFixed(2) }}</template>
          </el-table-column>
          <template #empty>
            <div class="table-empty">暂无用户调用数据</div>
          </template>
        </el-table>
        <TablePager v-model:page="userPage" :total="topUsers.length" />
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
import TablePager from '@/components/TablePager.vue'
import UsageTrend from '@/components/UsageTrend.vue'
import {
  getReportDistribution,
  getReportOverview,
  getReportTrend,
  getTopModels,
  getTopUsers
} from '@/api/adminReport'
import { downloadCsv } from '@/utils/csv'

const tabs = [
  { key: 'revenue', label: '营收' },
  { key: 'usage', label: '用量' },
  { key: 'user', label: '用户' }
]

const SERVICE_LABEL = {
  CHAT: '对话',
  IMAGE: '图像生成',
  VIDEO: '视频生成',
  MUSIC: '音乐生成'
}

const SERVICE_COLOR = {
  CHAT: '#3b82f6',
  IMAGE: '#34d399',
  VIDEO: '#f59e0b',
  MUSIC: '#a78bfa'
}

const PALETTE = ['#3b82f6', '#34d399', '#f59e0b', '#a78bfa', '#f472b6', '#22d3ee']
const EMPTY_OVERVIEW = {
  revenue: 0,
  orderCount: 0,
  paidOrderCount: 0,
  averageOrderAmount: 0,
  newUsers: 0,
  totalUsers: 0,
  activeUsers: 0,
  usageRequests: 0,
  usageCredits: 0,
  usageCost: 0,
  grossMargin: 0,
  activeSubscriptions: 0
}

const overview = ref({ ...EMPTY_OVERVIEW })
const trend = ref([])
const serviceShare = ref([])
const planShare = ref([])
const topModels = ref([])
const topUsers = ref([])
const loading = ref(false)
const tab = ref('revenue')
const range = ref([])
const granularity = ref('day')
const modelPage = ref(1)
const userPage = ref(1)
const pageSize = 8

const activeTab = computed(() => tabs.find(item => item.key === tab.value) || tabs[0])

const rangeLabel = computed(() => {
  if (range.value?.length === 2) {
    return `${dayjs(range.value[0]).format('YYYY-MM-DD')} 至 ${dayjs(range.value[1]).format('YYYY-MM-DD')}`
  }
  return '近 30 天'
})

const granularityLabel = computed(() => ({
  day: '按日',
  week: '按周',
  month: '按月'
}[granularity.value] || '按日'))

function money(value) {
  return Number(value || 0).toFixed(2)
}

const activeCards = computed(() => {
  const data = overview.value
  if (tab.value === 'usage') {
    return [
      { label: '累计调用', value: Number(data.usageRequests || 0).toLocaleString(), unit: '次', icon: 'DataLine', hint: `活跃用户 ${data.activeUsers || 0}` },
      { label: '积分消耗', value: money(data.usageCredits), unit: '积分', icon: 'Coin', hint: '仅统计成功调用' },
      { label: '上游成本', value: money(data.usageCost), unit: '积分', icon: 'TrendCharts', hint: `毛利率 ${money(data.grossMargin)}%` },
      { label: '毛利率', value: money(data.grossMargin), unit: '%', icon: 'PieChart', hint: '收入减上游成本' }
    ]
  }
  if (tab.value === 'user') {
    return [
      { label: '用户总数', value: Number(data.totalUsers || 0).toLocaleString(), unit: '人', icon: 'User', hint: `本期新增 ${data.newUsers || 0}` },
      { label: '新增用户', value: Number(data.newUsers || 0).toLocaleString(), unit: '人', icon: 'Plus', hint: rangeLabel.value },
      { label: '活跃用户', value: Number(data.activeUsers || 0).toLocaleString(), unit: '人', icon: 'View', hint: '期间有调用行为' },
      { label: '生效订阅', value: Number(data.activeSubscriptions || 0).toLocaleString(), unit: '个', icon: 'CreditCard', hint: '当前有效套餐' }
    ]
  }
  return [
    { label: '累计营收', value: `¥${money(data.revenue)}`, icon: 'Money', hint: `支付订单 ${data.paidOrderCount || 0} 笔` },
    { label: '支付订单', value: Number(data.paidOrderCount || 0).toLocaleString(), unit: '笔', icon: 'Tickets', hint: `订单总数 ${data.orderCount || 0}` },
    { label: '客单价', value: `¥${money(data.averageOrderAmount)}`, icon: 'Wallet', hint: '按支付成功订单计算' },
    { label: '订单总数', value: Number(data.orderCount || 0).toLocaleString(), unit: '笔', icon: 'Document', hint: '含待支付与已取消' }
  ]
})

const trendPoints = computed(() => trend.value.map(point => ({
  date: point.period,
  requests: tab.value === 'revenue'
    ? Number((Number(point.revenue) || 0).toFixed(2))
    : tab.value === 'usage'
      ? Number(point.requests) || 0
      : Number(point.newUsers) || 0,
  credits: tab.value === 'usage' ? Number((Number(point.credits) || 0).toFixed(2)) : 0
})))

const trendUnit = computed(() => ({
  revenue: '元',
  usage: '次',
  user: '人'
}[tab.value] || '次'))

const shareItems = computed(() => (tab.value === 'user' ? planShare.value : serviceShare.value))

const shareTitle = computed(() => (tab.value === 'user' ? '套餐结构' : '服务结构'))

const shareDimensionLabel = computed(() => (tab.value === 'user' ? '套餐' : '服务'))

const shareCountUnit = computed(() => (tab.value === 'user' ? '个订阅' : '次调用'))

const pagedModels = computed(() => slice(topModels.value, modelPage.value))
const pagedUsers = computed(() => slice(topUsers.value, userPage.value))

function slice(list, page) {
  const start = (page - 1) * pageSize
  return list.slice(start, start + pageSize)
}

function normalizeShare(list, dimension) {
  return (list || []).map((item, index) => ({
    name: dimension === 'service'
      ? SERVICE_LABEL[item.name] || item.name || '未知服务'
      : item.name || '未订阅',
    count: Number(item.count) || 0,
    value: Number(item.percent) || 0,
    color: dimension === 'service'
      ? SERVICE_COLOR[item.name] || PALETTE[index % PALETTE.length]
      : PALETTE[index % PALETTE.length]
  }))
}

async function refresh() {
  loading.value = true
  const params = {
    startDate: range.value?.length === 2 ? dayjs(range.value[0]).format('YYYY-MM-DD') : undefined,
    endDate: range.value?.length === 2 ? dayjs(range.value[1]).format('YYYY-MM-DD') : undefined
  }
  try {
    const [overviewData, trendData, serviceData, planData, modelsData, usersData] = await Promise.all([
      getReportOverview(params),
      getReportTrend({ ...params, granularity: granularity.value }),
      getReportDistribution({ ...params, dimension: 'service' }),
      getReportDistribution({ ...params, dimension: 'plan' }),
      getTopModels({ ...params, limit: 50 }),
      getTopUsers({ ...params, limit: 50 })
    ])
    overview.value = { ...EMPTY_OVERVIEW, ...(overviewData || {}) }
    trend.value = trendData || []
    serviceShare.value = normalizeShare(serviceData, 'service')
    planShare.value = normalizeShare(planData, 'plan')
    topModels.value = (modelsData || []).map(item => ({
      name: item.model || '—',
      requests: Number(item.requests) || 0,
      credits: Number(item.credits) || 0,
      cost: Number(item.cost) || 0,
      share: Number(item.share) || 0
    }))
    topUsers.value = (usersData || []).map(item => ({
      name: item.nickname || item.username || `用户 ${item.userId}`,
      username: item.username,
      plan: item.planName || '—',
      requests: Number(item.requests) || 0,
      credits: Number(item.credits) || 0,
      cost: Number(item.cost) || 0
    }))
    modelPage.value = 1
    userPage.value = 1
  } catch (error) {
    overview.value = { ...EMPTY_OVERVIEW }
    trend.value = []
    serviceShare.value = []
    planShare.value = []
    topModels.value = []
    topUsers.value = []
  } finally {
    loading.value = false
  }
}

onMounted(refresh)

watch([range, granularity], refresh)

function exportCsv() {
  if (tab.value === 'user') {
    if (!topUsers.value.length) {
      ElMessage.info('当前筛选条件下没有可导出的用户数据')
      return
    }
    downloadCsv(
      `用户报表-${dayjs().format('YYYYMMDD')}.csv`,
      ['用户', '用户名', '套餐', '调用次数', '积分', '成本'],
      topUsers.value.map(item => [item.name, item.username || '', item.plan, item.requests, item.credits, item.cost])
    )
    ElMessage.success(`已导出 ${topUsers.value.length} 条用户数据`)
    return
  }
  if (!topModels.value.length) {
    ElMessage.info('当前筛选条件下没有可导出的模型数据')
    return
  }
  downloadCsv(
    `模型报表-${dayjs().format('YYYYMMDD')}.csv`,
    ['模型', '调用次数', '积分', '成本', '占比'],
    topModels.value.map(item => [item.name, item.requests, item.credits, item.cost, `${item.share}%`])
  )
  ElMessage.success(`已导出 ${topModels.value.length} 条模型数据`)
}
</script>

<style scoped>
.report-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.range-picker {
  width: 280px;
}

.filter-hint {
  margin-left: auto;
  color: var(--app-muted);
  font-size: 12px;
}

.report-tabs {
  display: flex;
  gap: 6px;
}

.report-tabs button {
  padding: 8px 18px;
  border: 1px solid var(--app-border);
  border-radius: 999px;
  background: transparent;
  color: var(--app-muted);
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.18s ease;
}

.report-tabs button.active {
  border-color: rgba(96, 165, 250, 0.5);
  background: var(--app-primary-soft);
  color: #9ecbff;
}

.report-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(300px, 0.9fr);
  gap: 16px;
}

.trend-card,
.share-card {
  padding: 4px 20px 18px;
}

.share-list {
  list-style: none;
  margin: 0;
  padding: 16px 0 0;
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.share-list li {
  display: flex;
  align-items: center;
  gap: 10px;
}

.share-name {
  display: flex;
  align-items: center;
  gap: 7px;
  width: 82px;
  flex-shrink: 0;
  font-size: 12px;
}

.share-name i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.share-track {
  flex: 1;
  height: 7px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  overflow: hidden;
}

.share-track span {
  display: block;
  height: 100%;
  border-radius: 4px;
}

.share-value {
  width: 108px;
  color: var(--app-muted);
  font-size: 11px;
  text-align: right;
}

.share-empty {
  padding: 56px 0;
  text-align: center;
  color: var(--app-muted);
  font-size: 12px;
}

.table-card {
  padding: 16px 20px 8px;
}

.share-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.share-cell :deep(.el-progress) {
  flex: 1;
}

.share-cell span {
  width: 38px;
  color: var(--app-muted);
  font-size: 11px;
  text-align: right;
}

@media (max-width: 1200px) {
  .report-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 720px) {
  .range-picker {
    width: 100%;
  }

  .filter-hint {
    width: 100%;
    margin-left: 0;
  }
}
</style>
