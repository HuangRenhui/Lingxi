import request from '@/utils/adminRequest'

/** 管理端模型渠道列表，返回 PageResult。 */
export function listModelChannels(params = {}) {
  return request.get('/admin/model-channels', { params })
}

/** 管理端模型渠道今日运营指标。 */
export function getModelChannelStats() {
  return request.get('/admin/model-channels/stats')
}

export function getModelChannel(id) {
  return request.get(`/admin/model-channels/${id}`)
}

export function createModelChannel(data) {
  return request.post('/admin/model-channels', data)
}

export function updateModelChannel(id, data) {
  return request.put(`/admin/model-channels/${id}`, data)
}

export function deleteModelChannel(id) {
  return request.delete(`/admin/model-channels/${id}`)
}
