import request from '@/utils/adminRequest'

/** 管理端用量记录（分页） */
export function listAdminUsages({
  page = 1,
  size = 20,
  service,
  operation,
  model,
  statusCode,
  startDate,
  endDate,
  keyword
} = {}) {
  return request.get('/admin/usages', {
    params: { page, size, service, operation, model, statusCode, startDate, endDate, keyword }
  })
}

/** 管理端用量统计；参数同列表，忽略分页 */
export function getAdminUsageStats({
  service,
  operation,
  model,
  statusCode,
  startDate,
  endDate,
  keyword
} = {}) {
  return request.get('/admin/usages/stats', {
    params: { service, operation, model, statusCode, startDate, endDate, keyword }
  })
}

export function getAdminUsage(id) {
  return request.get(`/admin/usages/${id}`)
}

/** 补录用量记录 */
export function createAdminUsage(data) {
  return request.post('/admin/usages', data)
}

export function deleteAdminUsage(id) {
  return request.delete(`/admin/usages/${id}`)
}
