import request from '@/utils/adminRequest'

export function listAdminOperationLogs(params = {}) {
  return request.get('/admin/operation-logs', { params })
}

export function getAdminOperationLogStats() {
  return request.get('/admin/operation-logs/stats')
}
