import request from '@/utils/request'

/** 用户端推荐收益概览（含第一页明细） */
export function getReferralOverview(params = {}) {
  return request.get('/referrals', { params })
}

/** 用户端推荐明细分页 */
export function listReferralRecords(params = {}) {
  return request.get('/referrals/records', { params })
}

/** 提现待提现奖励到钱包 */
export function withdrawReferral(data = {}) {
  return request.post('/referrals/withdraw', data)
}
