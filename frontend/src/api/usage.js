import request from '@/utils/request'

/** 我的用量记录（分页） */
export function listMyUsages({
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
  return request.get('/usages', {
    params: { page, size, service, operation, model, statusCode, startDate, endDate, keyword }
  })
}

/** 我的用量统计；参数同列表，忽略分页 */
export function getMyUsageStats({
  service,
  operation,
  model,
  statusCode,
  startDate,
  endDate,
  keyword
} = {}) {
  return request.get('/usages/stats', {
    params: { service, operation, model, statusCode, startDate, endDate, keyword }
  })
}

export function getMyUsage(id) {
  return request.get(`/usages/${id}`)
}
