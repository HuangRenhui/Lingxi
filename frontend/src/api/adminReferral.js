import request from '@/utils/adminRequest'

/** 查询推荐记录、统计与规则：{ page, size, status, keyword } */
export function fetchAdminReferrals({ page = 1, size = 10, status, keyword } = {}) {
  return request.get('/admin/referrals', { params: { page, size, status, keyword } })
}

/** 手动发放推荐奖励 */
export function grantAdminReferral(id) {
  return request.post(`/admin/referrals/${id}/grant`)
}

/** 作废待发放的推荐奖励 */
export function voidAdminReferral(id) {
  return request.post(`/admin/referrals/${id}/void`)
}

/** 保存推荐规则 */
export function saveAdminReferralRules(data) {
  return request.put('/admin/referrals/rules', data)
}
