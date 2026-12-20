import request from '@/utils/adminRequest'

/** 应用开关列表：{ [appKey]: boolean } */
export function listApplicationSwitches() {
  return request.get('/admin/application-switches')
}

/** 更新单个应用开关：{ appKey, enabled } */
export function saveApplicationSwitch(data) {
  return request.put('/admin/application-switches', data)
}
