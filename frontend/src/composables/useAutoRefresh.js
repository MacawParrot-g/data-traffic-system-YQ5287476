import { ref } from 'vue'

// 「入库后自动刷新下一条」的全局开关：
//   pauseAutoRefresh = false（默认）→ 入库成功 1 秒后自动 fetchData 拉下一条
//   pauseAutoRefresh = true          → 入库后只保留当前任务，等用户手动"刷新数据"
// 与 tdm_theme / tdm_auto_flow / tdm_auto_poll_* 保持同款 localStorage 存储风格。
const KEY_PAUSE = 'tdm_pause_auto_refresh'

function readBool(k, def) {
  try { return localStorage.getItem(k) === '1' ? true : localStorage.getItem(k) === '0' ? false : def }
  catch (e) { return def }
}
function write(k, v) {
  try { localStorage.setItem(k, String(v)) } catch (e) { /* ignore */ }
}

// 模块级单例：AutoMode 页面直接消费；未来若要 Setting 也控制这里，同一份 ref 会被自动同步。
const pauseAutoRefresh = ref(readBool(KEY_PAUSE, false))

function setPauseAutoRefresh(v) {
  const safe = !!v
  pauseAutoRefresh.value = safe
  write(KEY_PAUSE, safe ? '1' : '0')
}

export function useAutoRefresh() {
  return {
    pauseAutoRefresh,
    setPauseAutoRefresh
  }
}
