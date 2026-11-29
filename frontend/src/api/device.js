import request from '@/utils/request'

export function listDevices({ page = 1, size = 100 } = {}) {
  return request.get('/devices', { params: { page, size } })
}

/** 登记设备：{ name, os, browser, ip, location } */
export function createDevice(data) {
  return request.post('/devices', data)
}

/** 仅允许重命名：{ name } */
export function updateDevice(id, data) {
  return request.put(`/devices/${id}`, data)
}

/** 一次请求批量下线多台设备 */
export function deleteDevices(ids) {
  return request.delete('/devices/batch', { data: { ids } })
}

export function deleteDevice(id) {
  return request.delete(`/devices/${id}`)
}

/** 为设备签发 10 分钟有效的 WebSocket 配对令牌 */
export function issuePairToken(deviceId) {
  return request.post(`/device-pair/${deviceId}/token`)
}

/** 向在线设备下发文本任务 */
export function dispatchDeviceTask(deviceId, message) {
  return request.post(`/device-pair/${deviceId}/dispatch`, { message })
}
