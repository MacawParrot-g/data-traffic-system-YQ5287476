import { generateCurrentTimestamp } from './date.js'

const ONE_HOUR_MS = 60 * 60 * 1000

/**
 * 把各种时间写法归一化为可比较的毫秒时间戳。
 * 支持 Date 对象、'YYYY-MM-DDTHH:MM:SS'、'YYYY-MM-DD HH:MM:SS' 等；无法解析返回 null。
 */
function toMs(ts) {
  if (ts == null) return null
  if (ts instanceof Date) return isNaN(ts.getTime()) ? null : ts.getTime()
  let s = String(ts).trim()
  if (!s) return null
  if (!s.includes('T') && s.includes(' ')) s = s.replace(' ', 'T')
  const d = new Date(s)
  return isNaN(d.getTime()) ? null : d.getTime()
}

/**
 * 判定四个归因接口的 createTime 是否存在落在本机时间容差窗口内的记录。
 *
 * 背景：点击“刷新下载任务”时 currentTargetNum 会被缓存到隐藏表单。当新查到的
 * currentTargetNum 恰好等于缓存值时，前端本会判定为“无事件”。但若任一归因接口
 * data 数组里的 createTime 与本机时间（格式 YYYY-MM-DDTHH:MM:SS）误差在一小时以内，
 * 则说明其实是刚刚新增的事件，应改判为“有事件 / 正常”。
 *
 * @param {Array} attrResults fetchAllAttributions 的返回（[{ type, json }]），
 *        也兼容直接传入 json 结果数组。
 * @param {number} toleranceMs 容差毫秒，默认一小时。
 * @returns {boolean} 存在窗口内的 createTime 即返回 true。
 */
export function hasRecentAttributionEvent(attrResults, toleranceMs = ONE_HOUR_MS) {
  if (!Array.isArray(attrResults)) return false
  const nowMs = toMs(generateCurrentTimestamp())
  if (nowMs == null) return false
  for (const entry of attrResults) {
    const json = entry && typeof entry === 'object' && 'json' in entry ? entry.json : entry
    if (!json || !json.success || !json.data) continue
    const items = Array.isArray(json.data) ? json.data : [json.data]
    for (const item of items) {
      if (!item || item.createTime == null) continue
      const t = toMs(item.createTime)
      if (t != null && Math.abs(nowMs - t) <= toleranceMs) return true
    }
  }
  return false
}
