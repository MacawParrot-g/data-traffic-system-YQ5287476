import { ref } from 'vue'

// 「抓取数据后先与测试历史比对去重」的全局开关（仅 AutoMode 生效）。
// 默认关闭，保持既有行为；用户在系统设置里开启后，AutoMode 每次拉到新任务都会先做重复检测。
const KEY = 'tdm_dedup_enabled'

function readBool(def) {
  try {
    const v = localStorage.getItem(KEY)
    return v === '1' ? true : v === '0' ? false : def
  } catch (e) {
    return def
  }
}

// 模块级单例：Setting 写、AutoMode 读，同一份 ref 即时同步（App.vue 用 keep-alive）
const dedupEnabled = ref(readBool(false))

function setDedupEnabled(v) {
  const safe = !!v
  dedupEnabled.value = safe
  try { localStorage.setItem(KEY, safe ? '1' : '0') } catch (e) { /* 隐私模式忽略 */ }
}

export function useDedup() {
  return { dedupEnabled, setDedupEnabled }
}
