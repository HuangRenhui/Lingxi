import request from '@/utils/adminRequest'

/** 监控概览：在线用户、队列、延迟、错误率与 24 小时趋势 */
export function getMonitorOverview() {
  return request.get('/admin/monitor/overview')
}

/** 渠道健康度 */
export function listMonitorChannels() {
  return request.get('/admin/monitor/channels')
}

/** 任务运行队列分页列表 */
export function listAdminTaskRuns(params = {}) {
  return request.get('/admin/task-runs', { params })
}

/** 终止任务运行 */
export function cancelAdminTaskRun(id) {
  return request.post(`/admin/task-runs/${id}/cancel`)
}
