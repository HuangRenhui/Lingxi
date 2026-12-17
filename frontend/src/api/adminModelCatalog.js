import request from '@/utils/adminRequest'

/** 模型目录分页列表 */
export function listAdminModelCatalogs(params = {}) {
  return request.get('/admin/model-catalogs', { params })
}

/** 模型目录汇总统计 */
export function getAdminModelCatalogStats() {
  return request.get('/admin/model-catalogs/stats')
}

/** 模型目录详情 */
export function getAdminModelCatalog(id) {
  return request.get(`/admin/model-catalogs/${id}`)
}

/** 新建模型 */
export function createAdminModelCatalog(data) {
  return request.post('/admin/model-catalogs', data)
}

/** 更新模型 */
export function updateAdminModelCatalog(id, data) {
  return request.put(`/admin/model-catalogs/${id}`, data)
}

/** 删除模型 */
export function deleteAdminModelCatalog(id) {
  return request.delete(`/admin/model-catalogs/${id}`)
}

/** 模型上下架 */
export function updateAdminModelCatalogEnabled(id, enabled) {
  return request.patch(`/admin/model-catalogs/${id}/enabled`, null, { params: { enabled } })
}
