import request from '@/utils/request'
import { getToken } from '@/utils/auth'

/** 用户端可见的模型目录，来自已启用且健康的渠道。 */
export function listGatewayModels() {
  return request.get('/models')
}

/** 非流式对话，走统一请求封装以复用登录刷新与错误处理。 */
export function chatCompletion(data) {
  return request.post('/chat', data)
}

/**
 * 流式对话：直接使用 fetch 读取 SSE，避免 axios 响应拦截器把流当作普通 JSON。
 *
 * @param {object} data 对话请求体
 * @param {(delta: string) => void} onDelta 每次收到内容增量时回调
 * @param {AbortSignal} [signal] 中断信号；中断后仍由后端按已产生用量结算
 * @returns {Promise<object>} 最终 usage 事件
 */
export async function streamChatCompletion(data, onDelta, signal) {
  const base = import.meta.env.VITE_API_BASE_URL || '/api'
  const token = getToken()
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`

  const response = await fetch(`${base}/chat/stream`, {
    method: 'POST',
    headers,
    body: JSON.stringify(data),
    signal
  })

  if (!response.ok) {
    let message = `模型服务请求失败（${response.status}）`
    try {
      const body = await response.json()
      message = body?.message || message
    } catch (error) {
      // 非 JSON 错误响应保留 HTTP 状态提示
    }
    const error = new Error(message)
    error.status = response.status
    throw error
  }

  // 兼容不支持 ReadableStream 的测试环境
  if (!response.body?.getReader) {
    const body = await response.json()
    return body?.data || body
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let usage = null
  let completed = false

  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const blocks = buffer.split('\n\n')
      buffer = blocks.pop() || ''
      for (const block of blocks) {
        let eventName = 'message'
        let payload = ''
        for (const line of block.split('\n')) {
          if (line.startsWith('event:')) eventName = line.slice(6).trim()
          if (line.startsWith('data:')) payload += line.slice(5).trim()
        }
        if (!payload) continue
        if (eventName === 'done' || payload === '[DONE]' || payload === '"[DONE]"') {
          completed = true
        }
        try {
          const data = JSON.parse(payload)
          if ((eventName === 'delta' || data.delta) && typeof data.delta === 'string') {
            onDelta?.(data.delta)
          }
          if (eventName === 'usage' || data.usage) {
            usage = data.usage?.content ? data.usage : data
          }
        } catch (error) {
          // 忽略上游心跳或格式异常的单个事件，不中断整段回复
        }
      }
    }
  } catch (error) {
    // 服务端分块响应可能缺少终止块，但已收到 done 事件时视为正常结束
    if (!(completed && /terminated/i.test(error?.message || ''))) throw error
  }
  return usage || {}
}
