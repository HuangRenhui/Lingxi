<template>
  <div class="admin-page">
    <PageHeader title="退款与对账" description="处理退款申请，核对各支付渠道的日终账单差异。" flush>
      <el-button round @click="exportCsv">
        <el-icon><Download /></el-icon>
        {{ tab === 'refund' ? '导出退款单' : '导出对账单' }}
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="待处理退款" :value="stats.pending" icon="Clock" hint="需在 24 小时内响应" />
      <StatCard label="本月退款额" :value="`¥${stats.refundedAmount.toFixed(2)}`" icon="RefreshLeft" hint="已通过的退款合计" />
      <StatCard label="退款率" :value="stats.rate" unit="%" icon="DataLine" hint="退款金额 / 交易总额" />
      <StatCard label="对账差异" :value="stats.diffCount" icon="Warning" hint="近 7 天渠道账单不一致" />
    </section>

    <div class="panel tab-panel">
      <TabStrip v-model="tab" :items="tabs" />
    </div>

    <section v-if="tab === 'refund'" class="panel table-panel">
      <div class="table-head">
        <h3>退款申请</h3>
        <span>共 {{ refundTotal }} 条，待处理 {{ stats.pending }} 条</span>
      </div>
      <el-table :data="refundPaged" v-loading="refundLoading" size="small">
        <el-table-column prop="appliedAt" label="申请时间" width="150" />
        <el-table-column label="订单号" min-width="170">
          <template #default="{ row }">
            <span class="mono order-no">{{ row.orderId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="用户" width="140">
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
        <el-table-column prop="type" label="类型" width="90" />
        <el-table-column label="金额" width="110">
          <template #default="{ row }">
            <span class="money">¥{{ row.amount.toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="退款原因" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusOf(row.status).type" size="small" effect="plain">
              {{ statusOf(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140">
          <template #default="{ row }">
            <div v-if="row.status === 'PENDING'" class="actions">
              <el-button link type="primary" size="small" @click="openHandle(row, 'APPROVED')">
                同意
              </el-button>
              <el-button link type="danger" size="small" @click="openHandle(row, 'REJECTED')">
                拒绝
              </el-button>
            </div>
            <el-button v-else link size="small" @click="showNote(row)">查看备注</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">没有退款申请</div>
        </template>
      </el-table>
      <TablePager v-model:page="refundPage" :total="refundTotal" />
    </section>

    <section v-else class="panel table-panel">
      <div class="table-head">
        <h3>用量对账</h3>
        <div class="reconcile-filters">
          <el-date-picker
            v-model="reconcileRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            size="small"
          />
          <el-select v-model="reconcileGroup" size="small" class="reconcile-group">
            <el-option label="按模型" value="MODEL" />
            <el-option label="按用户" value="USER" />
            <el-option label="按日期" value="DAY" />
          </el-select>
          <el-button round size="small" :loading="reconcileLoading" @click="loadReconciliation">查询</el-button>
          <span class="muted">
            合计收费 {{ reconcileTotal ? money(reconcileTotal.chargeCredits) : '0.00' }} ·
            已扣 {{ reconcileTotal ? money(reconcileTotal.walletConsume) : '0.00' }} ·
            差异 {{ reconcileTotal ? money(reconcileTotal.difference) : '0.00' }}
          </span>
        </div>
      </div>
      <el-table :data="reconciliationPaged" v-loading="reconcileLoading" size="small">
        <el-table-column prop="date" label="对账日期" width="130" />
        <el-table-column prop="channel" label="统计维度" min-width="160" />
        <el-table-column label="调用数" width="90">
          <template #default="{ row }">{{ row.usageCount ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="应收" width="130">
          <template #default="{ row }">
            <span class="money">{{ money(row.receivable) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="已扣" width="130">
          <template #default="{ row }">
            <span class="money">{{ money(row.received) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="差异" width="120">
          <template #default="{ row }">
            <span class="money" :class="row.diff === 0 ? 'muted' : row.diff > 0 ? 'income' : 'expense'">
              {{ row.diff === 0 ? '0.00' : `${row.diff > 0 ? '+' : ''}${row.diff.toFixed(2)}` }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="row.status === 'BALANCED' ? 'success' : 'warning'" size="small" effect="plain">
              {{ row.status === 'BALANCED' ? '已平账' : '有差异' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="说明" width="120">
          <template #default="{ row }">
            <span class="muted">{{ row.status === 'BALANCED' ? '一致' : '待核查' }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">没有对账记录</div>
        </template>
      </el-table>
      <TablePager v-model:page="reconciliationPage" :total="reconciliations.length" />
    </section>

    <el-dialog v-model="handleVisible" :title="handleStatus === 'APPROVED' ? '同意退款' : '拒绝退款'" width="460px">
      <div v-if="current" class="handle-summary">
        <span>订单 <b class="mono">{{ current.orderId }}</b></span>
        <span>金额 <b class="mono">¥{{ current.amount.toFixed(2) }}</b></span>
      </div>
      <el-form label-position="top">
        <el-form-item :label="handleStatus === 'APPROVED' ? '退款说明' : '拒绝原因'">
          <el-input
            v-model="note"
            type="textarea"
            :rows="3"
            maxlength="120"
            show-word-limit
            :placeholder="handleStatus === 'APPROVED' ? '填写退款说明，将记录在订单备注中' : '请说明拒绝原因，会同步给用户'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button round @click="handleVisible = false">取消</el-button>
        <el-button round :type="handleStatus === 'APPROVED' ? 'primary' : 'danger'" :loading="handleLoading" @click="confirmHandle">
          确认{{ handleStatus === 'APPROVED' ? '退款' : '拒绝' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import TabStrip from '@/components/TabStrip.vue'
import TablePager from '@/components/TablePager.vue'
import { getReconciliation } from '@/api/adminReconciliation'
import { listAdminRefunds, reviewAdminRefund } from '@/api/adminRefunds'
import { loadOrders } from '@/mock/account'
import { loadReconciliations } from '@/mock/admin-extra'
import { handleRefund, listRefunds } from '@/mock/platform'
import { downloadCsv } from '@/utils/csv'
import { fetchAllPages } from '@/utils/pagination'

const tabs = [
  { key: 'refund', label: '退款申请' },
  { key: 'reconcile', label: '日终对账' }
]

const tab = ref('refund')
const refunds = ref([])
const refundTotal = ref(0)
const refundStats = ref(null)
const backendMode = ref(false)
const refundLoading = ref(false)
const handleLoading = ref(false)
const reconciliations = ref(loadReconciliations())
const handleVisible = ref(false)
const handleStatus = ref('APPROVED')
const current = ref(null)
const note = ref('')
const refundPage = ref(1)
const reconciliationPage = ref(1)
const reconcileRange = ref([
  dayjs().subtract(6, 'day').format('YYYY-MM-DD'),
  dayjs().format('YYYY-MM-DD')
])
const reconcileGroup = ref('MODEL')
const reconcileLoading = ref(false)
const reconcileTotal = ref(null)
const pageSize = 10

// 后端已分页时直接渲染当前页；演示数据仍是全量数组，保持本地切片
const refundPaged = computed(() =>
  backendMode.value
    ? refunds.value
    : refunds.value.slice((refundPage.value - 1) * pageSize, refundPage.value * pageSize)
)

const reconciliationPaged = computed(() =>
  reconciliations.value.slice(
    (reconciliationPage.value - 1) * pageSize,
    reconciliationPage.value * pageSize
  )
)

const stats = computed(() => {
  const diffCount = reconciliations.value.filter(item => item.status !== 'BALANCED').length
  if (backendMode.value && refundStats.value) {
    const refundedAmount = Number(refundStats.value.approvedAmount || 0)
    const paidTotal = Number(refundStats.value.paidAmount || 0)
    const base = Math.max(paidTotal, refundedAmount)
    return {
      pending: Number(refundStats.value.pending || 0),
      refundedAmount,
      rate: base > 0 ? ((refundedAmount / base) * 100).toFixed(1) : '0.0',
      diffCount
    }
  }
  const pending = refunds.value.filter(item => item.status === 'PENDING').length
  const approved = refunds.value.filter(item => item.status === 'APPROVED')
  const refundedAmount = approved.reduce((sum, item) => sum + (Number(item.amount) || 0), 0)
  // 退款率分母取已支付订单总额，缺失时退回退款金额本身，避免硬编码与除零
  const paidTotal = loadOrders()
    .filter(order => order.status === 'paid')
    .reduce((sum, order) => sum + (Number(order.amount) || 0), 0)
  const base = Math.max(paidTotal, refundedAmount)
  return {
    pending,
    refundedAmount,
    rate: base > 0 ? ((refundedAmount / base) * 100).toFixed(1) : '0.0',
    diffCount
  }
})

function statusOf(status) {
  return {
    PENDING: { label: '待处理', type: 'warning' },
    APPROVED: { label: '已退款', type: 'success' },
    REJECTED: { label: '已拒绝', type: 'info' }
  }[status] || { label: status, type: 'info' }
}

function money(value) {
  return Number(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function openHandle(row, status) {
  current.value = row
  handleStatus.value = status
  note.value = ''
  handleVisible.value = true
}

function normalizeRefund(row) {
  return {
    id: row.id,
    orderId: row.orderNo,
    user: row.nickname || row.username || `用户 ${row.userId}`,
    username: row.username,
    amount: Number(row.amount) || 0,
    type: row.type,
    reason: row.reason,
    status: row.status,
    appliedAt: String(row.appliedAt || '—').slice(0, 16),
    handledAt: row.handledAt ? String(row.handledAt).slice(0, 16) : null,
    note: row.note
  }
}

async function loadRefundsData() {
  refundLoading.value = true
  try {
    const result = await listAdminRefunds({ page: refundPage.value, size: pageSize })
    // Mock 适配器对被拦截的未知路径返回空 data，视为后端不可用
    if (!result || !Array.isArray(result.list)) throw new Error('退款接口不可用')
    backendMode.value = true
    refunds.value = (result?.list || []).map(normalizeRefund)
    refundTotal.value = Number(result?.total || 0)
    refundStats.value = result || null
  } catch (error) {
    // 后端不可用时退回本地演示数据，与对账 Tab 的处理保持一致
    backendMode.value = false
    refunds.value = listRefunds()
    refundTotal.value = refunds.value.length
    refundStats.value = null
  } finally {
    refundLoading.value = false
  }
}

async function confirmHandle() {
  if (!current.value) return
  if (handleStatus.value === 'REJECTED' && !note.value.trim()) {
    ElMessage.warning('请填写拒绝原因')
    return
  }
  handleLoading.value = true
  try {
    if (backendMode.value) {
      await reviewAdminRefund(current.value.id, {
        status: handleStatus.value,
        note: note.value.trim()
      })
      handleVisible.value = false
      await loadRefundsData()
      ElMessage.success(handleStatus.value === 'APPROVED' ? '已同意退款' : '已拒绝退款')
    } else {
      handleRefund(current.value.id, handleStatus.value, note.value.trim())
      refunds.value = listRefunds()
      refundTotal.value = refunds.value.length
      handleVisible.value = false
      ElMessage.success('已按演示模式处理')
    }
  } catch (error) {
    ElMessage.error('审核失败，请稍后重试')
  } finally {
    handleLoading.value = false
  }
}

function showNote(row) {
  ElMessage.info(row.note || row.handledAt || '暂无备注')
}

async function loadReconciliation() {
  reconcileLoading.value = true
  try {
    const [start, end] = reconcileRange.value || []
    const result = await getReconciliation({ start, end, groupBy: reconcileGroup.value })
    reconcileTotal.value = result?.total || null
    reconciliations.value = (result?.items || []).map(item => {
      const diff = Number(item.difference || 0)
      return {
        date: item.keyName,
        channel: item.key,
        usageCount: item.usageCount || 0,
        receivable: Number(item.chargeCredits || 0),
        received: Number(item.walletConsume || 0),
        diff,
        status: Math.abs(diff) < 0.000001 ? 'BALANCED' : 'DIFF'
      }
    })
  } catch (error) {
    reconciliations.value = loadReconciliations()
    reconcileTotal.value = null
  } finally {
    reconcileLoading.value = false
  }
}

watch(tab, value => {
  if (value === 'reconcile') loadReconciliation()
})
watch(refundPage, loadRefundsData)

onMounted(() => {
  loadRefundsData()
  if (tab.value === 'reconcile') loadReconciliation()
})

async function exportCsv() {
  if (tab.value === 'refund') {
    let rows = refunds.value
    if (backendMode.value) {
      try {
        const result = await fetchAllPages(params => listAdminRefunds(params))
        rows = (result?.list || []).map(normalizeRefund)
      } catch (error) {
        ElMessage.error('导出失败，请稍后重试')
        return
      }
    }
    downloadCsv(
      `退款单-${dayjs().format('YYYYMMDD')}.csv`,
      ['申请时间', '订单号', '用户', '类型', '金额', '原因', '状态'],
      rows.map(item => [
        item.appliedAt,
        item.orderId,
        item.user,
        item.type,
        item.amount,
        item.reason,
        statusOf(item.status).label
      ])
    )
    ElMessage.success('退款单已导出')
    return
  }
  downloadCsv(
    `对账单-${dayjs().format('YYYYMMDD')}.csv`,
    ['对账日期', '统计维度', '调用数', '应收积分', '已扣积分', '差异', '状态'],
    reconciliations.value.map(item => [
      item.date,
      item.channel,
      item.usageCount ?? '',
      item.receivable,
      item.received,
      item.diff,
      item.status === 'BALANCED' ? '已平账' : '有差异'
    ])
  )
  ElMessage.success('对账单已导出')
}
</script>

<style scoped>
.tab-panel {
  padding: 6px 20px 0;
}

.reconcile-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: var(--app-muted);
  font-size: 12px;
}

.reconcile-group {
  width: 110px;
}

.order-no {
  color: #9ecbff;
  font-size: 11.5px;
}

.income {
  color: #34d399;
}

.expense {
  color: #f87171;
}

.handle-summary {
  display: flex;
  gap: 20px;
  margin-bottom: 14px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--app-surface-2);
  border: 1px solid var(--app-border);
  color: var(--app-muted);
  font-size: 12px;
}

.handle-summary b {
  color: var(--app-text);
  font-weight: 600;
}
</style>
