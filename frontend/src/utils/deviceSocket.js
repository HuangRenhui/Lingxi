/**
 * 设备反向通道连接。
 *
 * <p><b>配对令牌是一次性凭证</b>：服务端在首次握手成功后立即从配对表中删除，
 * 因此这里<b>不做自动重连</b>——用同一个令牌重连必然被拒（1008）。
 * 需要长期在线的场景应改用网关签发的长期凭证，而不是在本函数里加退避重试。</p>
 */

/** 握手超时（毫秒）：超时后主动切断，避免连接一直停在 CONNECTING 让用户看不出结果。 */
const DEFAULT_HANDSHAKE_TIMEOUT = 10000

const CLOSE_REASONS = {
  1006: '连接被拒绝或网络中断，请检查后端是否已启动',
  1008: '配对令牌无效或已被使用（令牌仅可使用一次，请重新生成）',
  1011: '设备通道内部错误，请稍后重试'
}

/**
 * 把关闭事件翻译成可读原因；正常关闭（1000/1005）返回 null，调用方无需提示。
 */
export function describeSocketClose(event) {
  if (!event) return '设备通道已断开'
  if (event.code === 1000 || event.code === 1005) return null
  return CLOSE_REASONS[event.code] || event.reason || `设备通道已断开（code ${event.code}）`
}

/**
 * 建立设备通道连接。
 *
 * @param {string} token 配对令牌（一次性）
 * @param {{ handshakeTimeout?: number }} options
 * @returns {WebSocket} 原生 WebSocket，调用方可直接赋 onopen/onclose
 */
export function connectDeviceSocket(token, { handshakeTimeout = DEFAULT_HANDSHAKE_TIMEOUT } = {}) {
  const apiBase = import.meta.env.VITE_API_BASE_URL || '/api'
  const base = apiBase.startsWith('http')
    ? new URL(apiBase)
    : new URL(apiBase, window.location.origin)
  const protocol = base.protocol === 'https:' ? 'wss:' : 'ws:'
  const path = base.pathname.replace(/\/$/, '')
  const url = `${protocol}//${base.host}${path}/ws/device?token=${encodeURIComponent(token)}`
  const socket = new WebSocket(url)

  // 握手超时保护：只在 CONNECTING 阶段生效，避免误杀已建立的连接
  const timer = window.setTimeout(() => {
    if (socket.readyState === WebSocket.CONNECTING) {
      socket.close()
    }
  }, handshakeTimeout)
  const clear = () => window.clearTimeout(timer)
  socket.addEventListener('open', clear, { once: true })
  socket.addEventListener('close', clear, { once: true })
  socket.addEventListener('error', clear, { once: true })

  return socket
}
