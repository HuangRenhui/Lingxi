import request from '@/utils/adminRequest'

export function getReconciliation(params = {}) {
  return request.get('/admin/reconciliation', { params })
}
