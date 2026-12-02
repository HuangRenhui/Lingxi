import request from '@/utils/adminRequest'

/** 报表概览 */
export function getReportOverview({ startDate, endDate } = {}) {
  return request.get('/admin/reports/overview', { params: { startDate, endDate } })
}

/** 营收与用量趋势；granularity 支持 day / week / month */
export function getReportTrend({ startDate, endDate, granularity = 'day' } = {}) {
  return request.get('/admin/reports/trend', { params: { startDate, endDate, granularity } })
}

/** Top 模型 */
export function getTopModels({ startDate, endDate, limit = 10 } = {}) {
  return request.get('/admin/reports/top-models', { params: { startDate, endDate, limit } })
}

/** Top 用户 */
export function getTopUsers({ startDate, endDate, limit = 10 } = {}) {
  return request.get('/admin/reports/top-users', { params: { startDate, endDate, limit } })
}

/** 结构分布；dimension 支持 service / plan */
export function getReportDistribution({ startDate, endDate, dimension = 'service' } = {}) {
  return request.get('/admin/reports/distribution', { params: { startDate, endDate, dimension } })
}
