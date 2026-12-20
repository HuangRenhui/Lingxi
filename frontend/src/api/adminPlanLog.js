import request from '@/utils/adminRequest'

/** 套餐变更记录分页列表 */
export function listAdminPlanLogs({ page = 1, size = 10 } = {}) {
  return request.get('/admin/subscription-plan-logs', { params: { page, size } })
}
