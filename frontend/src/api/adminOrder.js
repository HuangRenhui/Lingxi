import request from '@/utils/adminRequest'

/** 管理端订单列表（分页、筛选与概览统计） */
export function listAdminOrders(params = {}) {
  return request.get('/admin/orders', { params })
}
