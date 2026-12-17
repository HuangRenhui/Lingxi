import { loadModelCatalog } from '@/mock/model-catalog'
import { listModelCatalog } from '@/api/modelCatalog'

/**
 * 用户端读取后台「模型管理」的模型目录。
 *
 * 规则：
 * - 后端目录异步拉取后缓存到内存，同步函数从缓存读取，保持原有调用签名不变
 * - 缓存未就绪或后端不可达时回退本地演示目录，避免页面空掉
 * - 只返回已上架的模型，按排序值升序
 * - 价格按「单价 × 倍率」折算，供创作页定价弹窗展示
 */

export const MODEL_FIELD_KEYS = ['model', 'version']

// 后端目录缓存：null 表示尚未加载成功，加载成功后为数组（可为空）
let backendCatalog = null

/** 拉取后端上架目录并写入缓存；失败时保持 null，由同步函数回退本地演示目录。 */
export async function loadBackendCatalog() {
  try {
    const list = await listModelCatalog()
    backendCatalog = Array.isArray(list) ? list : []
    return backendCatalog
  } catch (error) {
    // 后端不可达时保留本地演示目录；错误提示由请求拦截器统一处理
    return null
  }
}

/** 清空后端目录缓存（登出时调用，避免跨会话残留）。 */
export function clearBackendCatalog() {
  backendCatalog = null
}

function catalogSource() {
  if (Array.isArray(backendCatalog)) return backendCatalog
  return loadModelCatalog()
}

export function catalogModels(appKey) {
  if (!appKey) return []
  return catalogSource()
    .filter(item => item.enabled && item.appKey === appKey)
    .sort((a, b) => a.sort - b.sort)
}

export function resolveModelOptions(appKey, fallback = []) {
  const list = catalogModels(appKey)
  if (!list.length) return fallback
  return list.map(item => ({
    name: item.name,
    description: item.description,
    badge: item.recommended ? '推荐' : ''
  }))
}

export function optionNames(appKey, fallbackOptions = []) {
  const list = catalogModels(appKey)
  if (!list.length) return fallbackOptions
  return list.map(item => item.name)
}

export function actualPrice(item) {
  return Number((Number(item.price || 0) * Number(item.multiplier || 1)).toFixed(4))
}

export function unitPrice(appKey, modelName, fallbackPrice = 0) {
  const target = catalogModels(appKey).find(item => item.name === modelName)
  if (!target) return Number(fallbackPrice) || 0
  return actualPrice(target)
}

export function formatPrice(value) {
  const num = Number(value)
  if (!num) return '0.00'
  return num < 1 ? num.toFixed(2) : num.toFixed(2)
}
