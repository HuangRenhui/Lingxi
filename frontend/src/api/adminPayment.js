import request from '@/utils/adminRequest'

/** 查询支付渠道列表与统计：{ page, size, keyword, status, mode } */
export function fetchAdminPayments({ page = 1, size = 10, keyword, status, mode } = {}) {
  return request.get('/admin/payments', { params: { page, size, keyword, status, mode } })
}

/** 接入支付渠道 */
export function createAdminPayment(data) {
  return request.post('/admin/payments', data)
}

/** 更新支付渠道配置 */
export function updateAdminPayment(id, data) {
  return request.put(`/admin/payments/${id}`, data)
}

/** 校验支付渠道配置完整性 */
export function testAdminPayment(id) {
  return request.post(`/admin/payments/${id}/test`)
}
