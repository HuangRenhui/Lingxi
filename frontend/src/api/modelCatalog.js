import request from '@/utils/request'

/** 用户端已上架模型目录；不传 appKey 时返回全部 */
export function listModelCatalog(params = {}) {
  return request.get('/model-catalog', { params })
}
