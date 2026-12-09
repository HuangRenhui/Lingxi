import request from '@/utils/adminRequest'

/** 查询积分账户、流水与概览统计：{ page, size, keyword, type } */
export function fetchAdminCredits({ page = 1, size = 10, keyword, type } = {}) {
  return request.get('/admin/credits', { params: { page, size, keyword, type } })
}

/** 管理员调整积分：{ userId, direction, amount, remark, requestId } */
export function adjustAdminCredits(data) {
  return request.post('/admin/credits/adjust', data)
}
