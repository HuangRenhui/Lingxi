import request from '@/utils/adminRequest'

export function listAdminUsers({ page = 1, size = 100, keyword } = {}) {
  return request.get('/admin/users', { params: { page, size, keyword } })
}

export function getAdminUser(id) {
  return request.get(`/admin/users/${id}`)
}

/** 创建用户：{ username, password, nickname, role } */
export function createAdminUser(data) {
  return request.post('/admin/users', data)
}

/** 更新用户：{ password?, nickname, role, status } */
export function updateAdminUser(id, data) {
  return request.put(`/admin/users/${id}`, data)
}

export function deleteAdminUser(id) {
  return request.delete(`/admin/users/${id}`)
}

/** 强制下线用户全部会话 */
export function forceLogoutAdminUser(id) {
  return request.post(`/admin/users/${id}/force-logout`)
}

/** 用户的在线会话列表 */
export function listAdminUserSessions(id) {
  return request.get(`/admin/users/${id}/sessions`)
}
