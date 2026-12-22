// 全局 DOM 变化动画：当组件内部插入新元素时，给元素加一个非线性入场动画。
// - 排除 AdminPanel（由 App.vue 根据当前 mode 调用 setSkip(true)）
// - 排除视图根节点本身（交给 <Transition name="tdm-view"> 处理，避免重复动画）
// - 尊重 prefers-reduced-motion
const ANIM_CLASS = 'tdm-dom-in'

export function createAutoAnimator() {
  let observer = null
  let rootEl = null
  let enabled = true
  let skip = false
  let queued = new Set()
  let raf = 0

  const prefersReduce = () =>
    typeof window !== 'undefined' && window.matchMedia
      && window.matchMedia('(prefers-reduced-motion: reduce)').matches

  function flush() {
    raf = 0
    if (skip || !enabled || prefersReduce()) { queued.clear(); return }
    for (const node of queued) {
      if (node.nodeType !== 1) continue
      // 视图根节点（content-area 的直接子元素）不在此处动画
      if (node.parentElement === rootEl) continue
      if (node.dataset.tdmAnimated === '1') continue
      node.dataset.tdmAnimated = '1'
      node.classList.add(ANIM_CLASS)
      const cleanup = () => {
        node.classList.remove(ANIM_CLASS)
        delete node.dataset.tdmAnimated
      }
      node.addEventListener('animationend', cleanup, { once: true })
      // 兜底：某些节点不会触发 animationend（如被移除），定时清理标记
      setTimeout(cleanup, 900)
    }
    queued.clear()
  }

  function schedule() {
    if (!raf) raf = requestAnimationFrame(flush)
  }

  function start(el) {
    if (!el || typeof MutationObserver === 'undefined') return
    rootEl = el
    stop()
    observer = new MutationObserver((mutations) => {
      if (skip || !enabled || prefersReduce()) return
      for (const m of mutations) {
        for (let i = 0; i < m.addedNodes.length; i++) {
          queued.add(m.addedNodes[i])
        }
      }
      if (queued.size) schedule()
    })
    observer.observe(rootEl, { childList: true, subtree: true })
  }

  function stop() {
    if (observer) { observer.disconnect(); observer = null }
    if (raf) { cancelAnimationFrame(raf); raf = 0 }
    queued.clear()
  }

  function setEnabled(v) { enabled = !!v }
  function setSkip(v) { skip = !!v }

  return { start, stop, setEnabled, setSkip }
}
