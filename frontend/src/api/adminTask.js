import request from '@/utils/adminRequest'

/** 管理端任务列表（分页、筛选与概览统计分离） */
export function listAdminTasks(params = {}) {
  return request.get('/admin/tasks', { params })
}

/** 管理端任务概览统计 */
export function getAdminTaskStats() {
  return request.get('/admin/tasks/stats')
}

/** 管理端启用 / 停用任务 */
export function updateAdminTaskStatus(id, status) {
  return request.patch(`/admin/tasks/${id}/status`, { status })
}
