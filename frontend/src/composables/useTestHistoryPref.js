import { ref } from 'vue'

// 测试历史每条记录的 TTL 偏好（秒）。默认 9 小时，允许 10 分钟 ~ 30 天。
// 写入测试历史时带上此值；TestHistory.vue 里可自定义。入库链路（AutoMode/DevMode）读取此单例作为默认 TTL。
const KEY = 'tdm_test_history_ttl'

export const MIN_TTL = 10 * 60            // 10 分钟
export const MAX_TTL = 30 * 24 * 60 * 60  // 30 天
export const DEFAULT_TTL = 9 * 60 * 60    // 9 小时

function readTtl() {
  try {
    const raw = parseInt(localStorage.getItem(KEY), 10)
    if (!isNaN(raw) && raw >= MIN_TTL && raw <= MAX_TTL) return raw
  } catch (e) { /* ignore */ }
  return DEFAULT_TTL
}

function clamp(v) {
  const n = Number(v)
  if (isNaN(n) || n <= 0) return DEFAULT_TTL
  return Math.max(MIN_TTL, Math.min(MAX_TTL, Math.round(n)))
}

const testHistoryTtl = ref(readTtl())

function setTestHistoryTtl(v) {
  const safe = clamp(v)
  testHistoryTtl.value = safe
  try { localStorage.setItem(KEY, String(safe)) } catch (e) { /* ignore */ }
}

export function useTestHistoryPref() {
  return { testHistoryTtl, setTestHistoryTtl, MIN_TTL, MAX_TTL, DEFAULT_TTL }
}
