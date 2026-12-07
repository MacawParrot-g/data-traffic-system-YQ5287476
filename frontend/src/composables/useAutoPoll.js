import { ref } from 'vue'

// 轮询自动入库配置：与 tdm_theme / tdm_auto_flow 风格一致，全部走 localStorage
const KEY_ENABLED = 'tdm_auto_poll_enabled'
const KEY_INTERVAL = 'tdm_auto_poll_interval'   // 秒
const KEY_MAX = 'tdm_auto_poll_max'             // 次

function readBool(k, def) {
  try { return localStorage.getItem(k) === '1' ? true : localStorage.getItem(k) === '0' ? false : def }
  catch (e) { return def }
}
function readNum(k, def, min, max) {
  try {
    const v = parseInt(localStorage.getItem(k), 10)
    if (Number.isFinite(v) && v >= min && v <= max) return v
    return def
  } catch (e) { return def }
}
function write(k, v) {
  try { localStorage.setItem(k, String(v)) } catch (e) { /* ignore */ }
}

// 默认：关闭 / 60 秒间隔 / 最多 5 次
const autoPollEnabled = ref(readBool(KEY_ENABLED, false))
const autoPollInterval = ref(readNum(KEY_INTERVAL, 60, 5, 3600))
const autoPollMaxCount = ref(readNum(KEY_MAX, 5, 1, 200))

function setAutoPollEnabled(v) {
  const safe = !!v
  autoPollEnabled.value = safe
  write(KEY_ENABLED, safe ? '1' : '0')
}
function setAutoPollInterval(v) {
  const n = parseInt(v, 10)
  if (!Number.isFinite(n) || n < 5 || n > 3600) return
  autoPollInterval.value = n
  write(KEY_INTERVAL, n)
}
function setAutoPollMaxCount(v) {
  const n = parseInt(v, 10)
  if (!Number.isFinite(n) || n < 1 || n > 200) return
  autoPollMaxCount.value = n
  write(KEY_MAX, n)
}

// 模块级单例：Setting 页改，AutoMode 页 watch 感知；keep-alive 下也不会失同步
export function useAutoPoll() {
  return {
    autoPollEnabled,
    autoPollInterval,
    autoPollMaxCount,
    setAutoPollEnabled,
    setAutoPollInterval,
    setAutoPollMaxCount
  }
}
