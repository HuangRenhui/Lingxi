import request from '@/utils/adminRequest'

/** 读取系统设置 */
export function fetchAdminSettings() {
  return request.get('/admin/settings')
}

/** 保存系统设置 */
export function saveAdminSettings(data) {
  return request.put('/admin/settings', data)
}
