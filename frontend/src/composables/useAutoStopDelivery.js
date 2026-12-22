import { ref } from 'vue'

// 「遇到需要停止二次下发的应用时，自动点掉停止下发按钮」开关。默认开启。
// 开启后，AutoMode 自动化入库链在检测到版本不一致时，会先调用停止二次下发接口，
// 只有点成功才继续入库。仅作用于 AutoMode 的自动化链路，手动入库不受影响。
const KEY = 'tdm_auto_stop_delivery'

function readBool(def) {
  try {
    const v = localStorage.getItem(KEY)
    return v === '1' ? true : v === '0' ? false : def
  } catch (e) {
    return def
  }
}

const autoStopDelivery = ref(readBool(true))

function setAutoStopDelivery(v) {
  const safe = !!v
  autoStopDelivery.value = safe
  try { localStorage.setItem(KEY, safe ? '1' : '0') } catch (e) { /* ignore */ }
}

export function useAutoStopDelivery() {
  return { autoStopDelivery, setAutoStopDelivery }
}
