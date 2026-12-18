<template>
  <div class="admin-page">
    <PageHeader title="仪表盘" description="平台运行概况、用户增长与收入趋势。" flush>
      <el-button round :loading="refreshing" @click="refresh">
        <el-icon><Refresh /></el-icon>
        刷新数据
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="用户总数" :value="stats.totalUsers" icon="User" :hint="`其中已封禁 ${stats.banned} 个账号`" />
      <StatCard label="今日活跃" :value="stats.activeToday" icon="Sunny" hint="今日有模型调用的用户" />
      <StatCard label="运行中任务" :value="stats.runningTasks" icon="Timer" :hint="`共 ${stats.taskTotal} 个定时任务`" />
      <StatCard
        label="本月收入"
        :value="`¥${formatMoney(stats.monthlyIncome)}`"
        icon="Money"
        :hint="`已完成 ${stats.paidCount} 笔订单`"
      />
    </section>

    <section class="dash-grid">
      <article class="panel panel-block">
        <div class="panel-head">
          <div>
            <h3>近 14 天调用趋势</h3>
            <span>全平台 API 调用次数与积分消耗</span>
          </div>
        </div>
        <UsageTrend :points="usageTrend" />
      </article>

      <article class="panel panel-block">
        <div class="panel-head">
          <div>
            <h3>服务调用占比</h3>
            <span>近 14 天按调用次数排序</span>
          </div>
        </div>
        <div class="rank-list">
          <div v-for="item in serviceShare" :key="item.name" class="rank-row">
            <span class="rank-name">
              <i :style="{ background: item.color }" />
              {{ item.name }}
            </span>
            <div class="rank-track">
              <span :style="{ width: rankWidth(item), background: item.color }" />
            </div>
            <span class="rank-value">{{ item.requests.toLocaleString() }}</span>
            <span class="rank-percent">{{ rankShare(item) }}</span>
          </div>
        </div>
      </article>
    </section>

    <section class="dash-grid-2">
      <article class="panel panel-block">
        <div class="panel-head">
          <div>
            <h3>最近注册用户</h3>
            <span>按注册时间倒序</span>
          </div>
          <router-link :to="adminPath('users')" class="panel-more">全部用户</router-link>
        </div>
        <ul class="recent-list">
          <li v-for="user in recentUsers" :key="user.id">
            <span class="avatar">{{ user.nickname.slice(0, 1) }}</span>
            <span class="recent-main">
              <strong>{{ user.nickname }}</strong>
              <span>@{{ user.username }} · {{ user.plan }}</span>
            </span>
            <span class="recent-time">{{ user.registeredAt.slice(5) }}</span>
          </li>
        </ul>
      </article>

      <article class="panel panel-block">
        <div class="panel-head">
          <div>
            <h3>最近订单</h3>
            <span>最新 5 笔交易记录</span>
          </div>
          <router-link :to="adminPath('orders')" class="panel-more">全部订单</router-link>
        </div>
        <ul class="recent-list">
          <li v-for="order in recentOrders" :key="order.id">
            <span class="order-icon">
              <el-icon><Tickets /></el-icon>
            </span>
            <span class="recent-main">
              <strong>{{ order.user }} · ¥{{ formatMoney(order.amount) }}</strong>
              <span>{{ order.type }} · {{ order.payMethod }}</span>
            </span>
            <el-tag :type="statusOf(order.status).type" size="small" effect="plain">
              {{ statusOf(order.status).label }}
            </el-tag>
          </li>
        </ul>
      </article>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, onBeforeUnmount, ref } from 'vue'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import UsageTrend from '@/components/UsageTrend.vue'
import { getReportDistribution, getReportOverview, getReportTrend } from '@/api/adminReport'
import { getAdminTaskStats } from '@/api/adminTask'
import { listAdminOrders } from '@/api/adminOrder'
import { listAdminUsers } from '@/api/adminUser'
import { serviceShare as demoServiceShare, usageTrend as demoUsageTrend } from '@/mock/admin'
import { listAdminOrders as listDemoOrders, listAdminUsers as listDemoUsers } from '@/mock/platform'
import { adminPath } from '@/config/admin'

const SERVICE_LABEL = { CHAT: '对话', IMAGE: '图像生成', VIDEO: '视频生成', MUSIC: '音乐生成' }
const SERVICE_COLOR = { CHAT: '#3b82f6', IMAGE: '#34d399', VIDEO: '#f59e0b', MUSIC: '#a78bfa' }
const PALETTE = ['#3b82f6', '#34d399', '#f59e0b', '#a78bfa', '#f472b6', '#22d3ee']

const users = ref([])
const orders = ref([])
const trend = ref([])
const share = ref([])
const refreshing = ref(false)
const backendMode = ref(false)
const backendStats = ref(null)
let refreshSeq = 0
let refreshTimer = null

function formatTime(value) {
  if (!value) return '—'
  const parsed = dayjs(value)
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm') : String(value)
}

function normalizeUser(row) {
  return {
    ...row,
    nickname: row.nickname || row.username,
    plan: row.plan || (row.role === 'ADMIN' ? '管理员' : '普通用户'),
    registeredAt: row.registeredAt || formatTime(row.createdAt),
    lastActiveAt: row.lastActiveAt || ''
  }
}

function normalizeOrder(row) {
  const typeLabels = { RECHARGE: '充值', SUBSCRIPTION: '订阅', CONSUME: '消费', REDEEM: '兑换码' }
  const payLabels = { ALIPAY: '支付宝', WECHAT: '微信支付', REDEEM: '兑换码', CREDITS: '积分' }
  return {
    id: row.orderNo || row.id,
    user: row.user || `用户 ${row.userId || ''}`,
    amount: Number(row.amount) || 0,
    type: typeLabels[row.type] || row.type,
    payMethod: payLabels[row.payMethod] || row.payMethod || '—',
    status: row.status,
    createdAt: formatTime(row.createdAt)
  }
}

const stats = computed(() => {
  if (backendMode.value && backendStats.value) return backendStats.value
  const today = dayjs().format('YYYY-MM-DD')
  const month = dayjs().format('YYYY-MM')
  const paidThisMonth = orders.value.filter(order => order.status === 'PAID' && order.createdAt.startsWith(month))
  return {
    totalUsers: users.value.length,
    activeToday: users.value.filter(user => String(user.lastActiveAt).startsWith(today)).length,
    runningTasks: 0,
    taskTotal: 0,
    monthlyIncome: paidThisMonth.reduce((sum, order) => sum + order.amount, 0),
    paidCount: paidThisMonth.length,
    banned: users.value.filter(user => user.status === 0 || user.status === 'BANNED').length
  }
})

const recentUsers = computed(() =>
  [...users.value].sort((a, b) => b.registeredAt.localeCompare(a.registeredAt)).slice(0, 5)
)

const recentOrders = computed(() => orders.value.slice(0, 5))

const usageTrend = computed(() =>
  trend.value.length
    ? trend.value.map(point => ({
        date: dayjs(point.period).isValid() ? dayjs(point.period).format('MM-DD') : point.period,
        requests: Number(point.requests) || 0,
        credits: Number(point.credits) || 0
      }))
    : demoUsageTrend
)

const serviceShare = computed(() =>
  share.value.length
    ? share.value.map((item, index) => ({
        name: SERVICE_LABEL[item.name] || item.name,
        requests: Number(item.count) || 0,
        color: SERVICE_COLOR[item.name] || PALETTE[index % PALETTE.length]
      }))
    : demoServiceShare
)

const shareTotal = computed(() => serviceShare.value.reduce((sum, item) => sum + item.requests, 0))
const shareMax = computed(() => Math.max(1, ...serviceShare.value.map(item => item.requests)))

function rankWidth(item) {
  return `${Math.round((item.requests / shareMax.value) * 100)}%`
}

function rankShare(item) {
  return `${((item.requests / shareTotal.value) * 100).toFixed(1)}%`
}

function formatMoney(value) {
  return Number(value).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
}

function statusOf(status) {
  const map = {
    PAID: { label: '已完成', type: 'success' },
    PENDING: { label: '待支付', type: 'warning' },
    REFUNDED: { label: '已退款', type: 'info' }
  }
  return map[status] || { label: status, type: 'info' }
}

async function loadData() {
  const seq = ++refreshSeq
  refreshing.value = true
  try {
    const today = dayjs()
    const startDate = today.subtract(13, 'day').format('YYYY-MM-DD')
    const endDate = today.format('YYYY-MM-DD')
    const monthStart = today.startOf('month').format('YYYY-MM-DD')
    const [userResult, orderResult, taskStats, todayOverview, monthOverview, trendResult, shareResult] =
      await Promise.all([
        listAdminUsers({ page: 1, size: 100 }),
        listAdminOrders({ page: 1, size: 5 }),
        getAdminTaskStats(),
        getReportOverview({ startDate: endDate, endDate }),
        getReportOverview({ startDate: monthStart, endDate }),
        getReportTrend({ startDate, endDate, granularity: 'day' }),
        getReportDistribution({ startDate, endDate, dimension: 'service' })
      ])
    if (seq !== refreshSeq) return
    if (!userResult || !Array.isArray(userResult.list) || !orderResult || !Array.isArray(orderResult.list)) {
      throw new Error('仪表盘接口不可用')
    }
    backendMode.value = true
    users.value = userResult.list.map(normalizeUser)
    orders.value = orderResult.list.map(normalizeOrder)
    trend.value = Array.isArray(trendResult) ? trendResult : []
    share.value = Array.isArray(shareResult) ? shareResult : []
    backendStats.value = {
      totalUsers: Number(todayOverview?.totalUsers ?? userResult.total ?? 0),
      activeToday: Number(todayOverview?.activeUsers || 0),
      runningTasks: Number(taskStats?.enabled || 0),
      taskTotal: Number(taskStats?.total || 0),
      monthlyIncome: Number(monthOverview?.revenue || 0),
      paidCount: Number(monthOverview?.paidOrderCount || 0),
      banned: users.value.filter(user => user.status === 0).length
    }
  } catch (error) {
    if (seq !== refreshSeq) return
    const httpStatus = error?.response?.status
    if (httpStatus === 401 || httpStatus === 403) return
    if (!httpStatus) {
      // 后端不可达时回退本地演示数据
      backendMode.value = false
      backendStats.value = null
      users.value = listDemoUsers().map(normalizeUser)
      orders.value = listDemoOrders().map(normalizeOrder)
      trend.value = []
      share.value = []
      return
    }
    backendMode.value = false
    backendStats.value = null
  } finally {
    if (seq === refreshSeq) refreshing.value = false
  }
}

function refresh() {
  if (refreshing.value) return
  refreshing.value = true
  refreshTimer = window.setTimeout(() => {
    refreshTimer = null
    loadData()
  }, 360)
}

onMounted(loadData)

onBeforeUnmount(() => {
  if (refreshTimer) window.clearTimeout(refreshTimer)
})
</script>

<style scoped>
.dash-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) minmax(0, 1fr);
  gap: 12px;
}

.dash-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.panel-block {
  padding: 18px 20px 16px;
}

.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.panel-head h3 {
  margin: 0 0 3px;
  font-size: 14px;
  font-weight: 600;
}

.panel-head span {
  color: var(--app-muted);
  font-size: 11.5px;
}

.panel-more {
  color: #7cb2ff;
  font-size: 12px;
  flex-shrink: 0;
}

.panel-more:hover {
  color: #bfdbfe;
}

.rank-list {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding-top: 4px;
}

.rank-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.rank-name {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  width: 76px;
  flex-shrink: 0;
  color: var(--app-text);
  font-size: 12px;
}

.rank-name i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.rank-track {
  flex: 1;
  height: 6px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.06);
  overflow: hidden;
}

.rank-track span {
  display: block;
  height: 100%;
  border-radius: 999px;
  opacity: 0.85;
}

.rank-value {
  width: 54px;
  flex-shrink: 0;
  text-align: right;
  font-size: 11.5px;
  font-family: "JetBrains Mono", Consolas, monospace;
}

.rank-percent {
  width: 46px;
  flex-shrink: 0;
  text-align: right;
  color: var(--app-muted);
  font-size: 11px;
}

.recent-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.recent-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 0;
  border-bottom: 1px dashed var(--app-border);
}

.recent-list li:last-child {
  border-bottom: 0;
  padding-bottom: 2px;
}

.recent-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
  line-height: 1.4;
}

.recent-main strong {
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.recent-main span {
  color: var(--app-muted);
  font-size: 11px;
}

.recent-time {
  flex-shrink: 0;
  color: var(--app-muted);
  font-size: 11px;
}

.order-icon {
  width: 30px;
  height: 30px;
  flex-shrink: 0;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--app-primary-soft);
  color: #7cb2ff;
  font-size: 14px;
}

@media (max-width: 1180px) {
  .dash-grid,
  .dash-grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
