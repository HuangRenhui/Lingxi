import request from '@/utils/adminRequest'

/** 管理端退款申请列表（分页与概览统计） */
export function listAdminRefunds(params = {}) {
  return request.get('/admin/refunds', { params })
}

/** 退款申请详情 */
export function getAdminRefund(id) {
  return request.get(`/admin/refunds/${id}`)
}

/** 审核退款申请：{ status: APPROVED / REJECTED, note } */
export function reviewAdminRefund(id, data) {
  return request.post(`/admin/refunds/${id}/review`, data)
}
