import { ref } from 'vue'

// 冻结后自动化流程开关持久化 key（与 tdm_theme 风格一致，走本地浏览器）
const STORAGE_KEY = 'tdm_auto_flow'

function readStored() {
  try {
    // 默认关闭，保持与旧有手动操作一致；仅当用户显式开启后才自动评级入库
    return localStorage.getItem(STORAGE_KEY) === '1'
  } catch (e) {
    return false
  }
}

// 模块级单例状态：所有组件共享同一份 autoFlowEnabled（App.vue 用了 keep-alive，
// 不能用一次性快照读值，必须靠共享 ref 让 Setting 的切换即时被 AutoMode 感知）
const autoFlowEnabled = ref(readStored())

function setAutoFlow(val) {
  const safe = !!val
  autoFlowEnabled.value = safe
  try {
    localStorage.setItem(STORAGE_KEY, safe ? '1' : '0')
  } catch (e) { /* 隐私模式忽略 */ }
}

function toggleAutoFlow() {
  setAutoFlow(!autoFlowEnabled.value)
}

export function useAutoFlow() {
  return { autoFlowEnabled, setAutoFlow, toggleAutoFlow }
}
