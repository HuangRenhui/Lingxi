<template>
  <div class="admin-page">
    <PageHeader title="订单管理" description="充值、订阅与兑换码订单明细。" flush>
      <el-button round @click="exportCsv">
        <el-icon><Download /></el-icon>
        导出 CSV
      </el-button>
    </PageHeader>

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      class="load-error"
      :closable="false"
    >
      <template #default>
        <el-button link type="primary" @click="loadData">重新加载</el-button>
      </template>
    </el-alert>

    <section class="stat-grid">
      <StatCard label="订单总数" :value="stats.total" icon="Tickets" hint="全部订单记录" />
      <StatCard label="交易总额" :value="`${formatMoney(stats.paidAmount)} 积分`" icon="Money" hint="仅统计已完成订单" />
      <StatCard label="待支付" :value="stats.pending" icon="Clock" hint="等待用户完成付款" />
      <StatCard label="已退款" :value="stats.refunded" icon="RefreshLeft" hint="退款订单金额不计入收入" />
    </section>

    <section class="filters panel">
      <el-input v-model="keyword" class="filter-search" placeholder="搜索订单号或用户" clearable>
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="type" class="filter-item">
        <el-option label="全部类型" value="all" />
        <el-option label="充值" value="充值" />
        <el-option label="订阅" value="订阅" />
        <el-option label="消费" value="消费" />
        <el-option label="兑换码" value="兑换码" />
      </el-select>
      <el-select v-model="status" class="filter-item">
        <el-option label="全部状态" value="all" />
        <el-option label="已完成" value="PAID" />
        <el-option label="待支付" value="PENDING" />
        <el-option label="退款中" value="REFUNDING" />
        <el-option label="已退款" value="REFUNDED" />
        <el-option label="已取消" value="CANCELLED" />
      </el-select>
      <el-select v-model="payMethod" class="filter-item">
        <el-option label="全部支付方式" value="all" />
        <el-option label="支付宝" value="支付宝" />
        <el-option label="微信支付" value="微信支付" />
        <el-option label="兑换码" value="兑换码" />
        <el-option label="积分" value="积分" />
      </el-select>
      <el-button round @click="resetFilters">重置筛选</el-button>
    </section>

    <section class="panel table-panel">
      <div class="table-head">
        <h3>订单列表</h3>
        <span>共 {{ total }} 笔订单</span>
      </div>
      <el-table :data="paged" v-loading="loading">
        <el-table-column label="订单号" min-width="190">
          <template #default="{ row }">
            <span class="mono order-no">{{ row.id }}</span>
          </template>
        </el-table-column>
        <el-table-column label="用户" min-width="150">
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
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="typeOf(row.type).type" size="small" effect="plain">{{ row.type }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="120">
          <template #default="{ row }">
            <span class="money">{{ formatMoney(row.amount) }} 积分</span>
          </template>
        </el-table-column>
        <el-table-column prop="payMethod" label="支付方式" width="120" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusOf(row.status).type" size="small" effect="plain">
              {{ statusOf(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="170" />
        <template #empty>
          <div class="table-empty">没有匹配的订单</div>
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
import { listAdminOrders } from '@/api/adminOrder'
import { listAdminOrders as listDemoOrders } from '@/mock/platform'
import { downloadCsv } from '@/utils/csv'
import { matchKeyword } from '@/utils/text'

const TYPE_CODES = { 充值: 'RECHARGE', 订阅: 'SUBSCRIPTION', 消费: 'CONSUME', 兑换码: 'REDEEM' }
const TYPE_LABELS = { RECHARGE: '充值', SUBSCRIPTION: '订阅', CONSUME: '消费', REDEEM: '兑换码' }
const PAY_CODES = { 支付宝: 'ALIPAY', 微信支付: 'WECHAT', 兑换码: 'REDEEM', 积分: 'CREDITS' }
const PAY_LABELS = { ALIPAY: '支付宝', WECHAT: '微信支付', REDEEM: '兑换码', CREDITS: '积分' }

const orders = ref([])
const total = ref(0)
const backendMode = ref(false)
const backendStats = ref(null)
const loading = ref(false)
const loadError = ref('')
let requestSeq = 0
let debounceTimer = null
const keyword = ref('')
const type = ref('all')
const status = ref('all')
const payMethod = ref('all')
const page = ref(1)
const pageSize = 10

// 后端已分页时直接渲染当前页；演示数据仍是全量数组，保持本地切片
const filtered = computed(() => {
  if (backendMode.value) return orders.value
  const text = keyword.value.trim().toLowerCase()
  return orders.value.filter(order => {
    const hit = matchKeyword(text, order.id, order.user)
    const matchType = type.value === 'all' || order.type === type.value
    const matchStatus = status.value === 'all' || order.status === status.value
    const matchPay = payMethod.value === 'all' || order.payMethod === payMethod.value
    return hit && matchType && matchStatus && matchPay
  })
})

const paged = computed(() =>
  backendMode.value
    ? orders.value
    : filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize)
)

const stats = computed(() => {
  if (backendMode.value && backendStats.value) {
    return {
      total: Number(backendStats.value.total || 0),
      paidAmount: Number(backendStats.value.paidAmount || 0),
      pending: Number(backendStats.value.pending || 0),
      refunded: Number(backendStats.value.refunded || 0)
    }
  }
  return {
    total: orders.value.length,
    paidAmount: orders.value
      .filter(order => order.status === 'PAID')
      .reduce((sum, order) => sum + order.amount, 0),
    pending: orders.value.filter(order => order.status === 'PENDING').length,
    refunded: orders.value.filter(order => order.status === 'REFUNDED').length
  }
})

function queryParams(targetPage = page.value) {
  const params = { page: targetPage, size: pageSize }
  if (status.value !== 'all') params.status = status.value
  if (type.value !== 'all') params.type = TYPE_CODES[type.value]
  if (payMethod.value !== 'all') params.payMethod = PAY_CODES[payMethod.value]
  const text = keyword.value.trim()
  if (text) params.keyword = text
  return params
}

function normalizeOrder(row) {
  return {
    id: row.orderNo || row.id,
    user: row.user || `用户 ${row.userId || ''}`,
    username: row.username || '',
    type: TYPE_LABELS[row.type] || row.type,
    amount: Number(row.amount) || 0,
    payMethod: PAY_LABELS[row.payMethod] || row.payMethod || '—',
    status: row.status,
    createdAt: row.createdAt ? String(row.createdAt).slice(0, 16).replace('T', ' ') : '—'
  }
}

async function loadData() {
  if (debounceTimer) {
    clearTimeout(debounceTimer)
    debounceTimer = null
  }
  const seq = ++requestSeq
  loading.value = true
  loadError.value = ''
  try {
    const result = await listAdminOrders(queryParams())
    if (seq !== requestSeq) return
    // Mock 适配器对被拦截的未知路径返回空 data，视为后端不可用
    if (!result || !Array.isArray(result.list)) throw new Error('订单接口不可用')
    backendMode.value = true
    orders.value = result.list.map(normalizeOrder)
    total.value = Number(result.total || 0)
    backendStats.value = result.stats || null
  } catch (error) {
    if (seq !== requestSeq) return
    const status = error?.response?.status
    // 鉴权失败交给请求拦截器统一处理，不能用演示数据掩盖
    if (status === 401 || status === 403) return
    if (!status) {
      // 后端不可达时才回退本地演示数据
      backendMode.value = false
      const demo = listDemoOrders()
      orders.value = demo
      total.value = demo.length
      backendStats.value = null
      return
    }
    backendMode.value = true
    orders.value = []
    total.value = 0
    backendStats.value = null
    loadError.value = `订单加载失败：${error?.message || '请稍后重试'}`
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function scheduleLoad(delay = 250) {
  if (debounceTimer) clearTimeout(debounceTimer)
  debounceTimer = setTimeout(loadData, delay)
}

onMounted(loadData)

watch([keyword, type, status, payMethod], () => {
  page.value = 1
  scheduleLoad()
})

watch(page, () => scheduleLoad(0))

function resetFilters() {
  keyword.value = ''
  type.value = 'all'
  status.value = 'all'
  payMethod.value = 'all'
}

function typeOf(value) {
  const map = {
    订阅: 'warning',
    充值: 'primary',
    消费: 'info',
    兑换码: 'info'
  }
  return { type: map[value] || 'info' }
}

function statusOf(value) {
  const map = {
    PAID: { label: '已完成', type: 'success' },
    PENDING: { label: '待支付', type: 'warning' },
    REFUNDING: { label: '退款中', type: 'warning' },
    REFUNDED: { label: '已退款', type: 'info' },
    CANCELLED: { label: '已取消', type: 'info' }
  }
  return map[value] || { label: value, type: 'info' }
}

function formatMoney(value) {
  return Number(value).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
}

async function exportCsv() {
  let rows = filtered.value
  if (backendMode.value) {
    try {
      // 后端模式下当前页只有 10 条，导出时另取最多 100 条筛选结果
      const result = await listAdminOrders({ ...queryParams(1), page: 1, size: 100 })
      if (Array.isArray(result?.list)) rows = result.list.map(normalizeOrder)
    } catch (error) {
      ElMessage.warning('导出接口不可用，已使用当前页数据')
    }
  }
  downloadCsv(
    `订单列表-${dayjs().format('YYYYMMDD')}.csv`,
    ['订单号', '用户', '类型', '金额', '支付方式', '状态', '创建时间'],
    rows.map(order => [
      order.id,
      order.user,
      order.type,
      order.amount,
      order.payMethod,
      statusOf(order.status).label,
      order.createdAt
    ])
  )
  const totalCount = backendMode.value ? Number(total.value || 0) : filtered.value.length
  if (totalCount > rows.length) {
    ElMessage.warning(`共 ${totalCount} 笔，仅导出前 ${rows.length} 笔`)
  } else {
    ElMessage.success(`已导出 ${rows.length} 笔订单`)
  }
}
</script>

<style scoped>
.load-error {
  margin-bottom: 16px;
}
.order-no {
  color: #9ecbff;
  font-size: 11.5px;
}
</style>
