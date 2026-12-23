import { keepAliveToken } from '../api/index.js'

// ===== 登录令牌每日保活（滑动过期） =====
// 设计要点（不绑定任何业务请求，避免每个接口都写 Redis 把后端拖垮）：
// 1) 前端：页面处于登录态且可见时，用 3 分钟低频定时器 + visibilitychange/focus 检查
//    localStorage 里的“今日已保活”标记，每个自然日最多真正发一次 POST /api/auth/token/keepalive；
// 2) 服务端：用 Redis SETNX 做权威闸门（auth:keepalive:<jti>:<日期>），同一令牌同一自然日
//    只续期一次，多标签页/并发调用幂等返回；
// 3) 续期动作：把令牌 Redis TTL 与 HttpOnly Cookie 的 Max-Age 重置为令牌自身的有效 TTL（只延长、不缩短）。
const MARKER_KEY = 'tdm_token_keepalive_date'
const CHECK_INTERVAL_MS = 3 * 60 * 1000

let timer = null
let visibilityHandler = null
let focusHandler = null
let running = false
let inFlight = false

function localDateStr(d = new Date()) {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function readMarker() {
  try { return localStorage.getItem(MARKER_KEY) || '' } catch (e) { return '' }
}

function writeMarker(value) {
  try { localStorage.setItem(MARKER_KEY, value) } catch (e) { /* 隐私模式忽略 */ }
}

/** 登录成功/会话确认时调用：新签发的令牌当天无需再保活，直接写入当日标记 */
export function markTokenKeepAliveToday() {
  writeMarker(localDateStr())
}

/** 退出登录/令牌被清空时调用，清掉本地保活标记 */
export function resetTokenKeepAliveMarker() {
  try { localStorage.removeItem(MARKER_KEY) } catch (e) { /* ignore */ }
}

function isAuthErrorMessage(msg) {
  return typeof msg === 'string' && /未登录|失效|过期|重新登录/.test(msg)
}

function notifySessionExpired(message) {
  try {
    window.dispatchEvent(new CustomEvent('tdm-session-expired', {
      detail: { message: message || '登录状态已失效，请重新登录' }
    }))
  } catch (e) { /* ignore */ }
}

/**
 * 检查并在需要时触发一次每日保活。
 * 返回 Promise 便于调试/单测；正常运行时由定时器与事件静默调用。
 */
export async function checkTokenKeepAlive() {
  if (inFlight) return
  // 页面不可见（锁屏/后台标签页挂机）不算“当天使用”，等重新可见时再续期
  if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return
  const today = localDateStr()
  const marker = readMarker()
  if (marker && marker >= today) return
  inFlight = true
  try {
    const json = await keepAliveToken()
    if (json && json.success) {
      writeMarker(today)
    } else if (json && isAuthErrorMessage(json.message)) {
      // 令牌已被清空/被管理员踢下线/自然过期：通知 App 回到登录页
      notifySessionExpired(json.message)
    }
  } catch (e) {
    /* 保活失败保持静默，下个检查周期自动重试 */
  } finally {
    inFlight = false
  }
}

/** 进入登录态后启动：立即检查一次 + 低频定时器 + 页面重新可见/聚焦时检查 */
export function startTokenKeepAlive() {
  if (running) return
  running = true
  checkTokenKeepAlive()
  timer = setInterval(() => { checkTokenKeepAlive() }, CHECK_INTERVAL_MS)
  visibilityHandler = () => { if (document.visibilityState === 'visible') checkTokenKeepAlive() }
  focusHandler = () => { checkTokenKeepAlive() }
  document.addEventListener('visibilitychange', visibilityHandler)
  window.addEventListener('focus', focusHandler)
}

/** 退出登录 / 会话失效时停止 */
export function stopTokenKeepAlive() {
  running = false
  if (timer) {
    clearInterval(timer)
    timer = null
  }
  if (visibilityHandler) {
    document.removeEventListener('visibilitychange', visibilityHandler)
    visibilityHandler = null
  }
  if (focusHandler) {
    window.removeEventListener('focus', focusHandler)
    focusHandler = null
  }
}
