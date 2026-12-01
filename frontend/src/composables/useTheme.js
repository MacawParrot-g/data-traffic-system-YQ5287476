import { ref } from 'vue'

// 主题持久化 key（与登录态 userName/accType 等区分开）
const STORAGE_KEY = 'tdm_theme'

// 三种主题：经典(默认) / 液态玻璃 / 暗黑
export const THEMES = ['classic', 'glass', 'dark']
const VALID = new Set(THEMES)

export const THEME_META = {
  classic: { name: '经典', desc: '暖调米白 · 登录后默认主题', swatch: ['#faf9f5', '#c96a45', '#2d2a24'] },
  glass: { name: '液态玻璃', desc: '半透明磨砂 · 柔和光感', swatch: ['#eef2f7', 'rgba(255,255,255,0.6)', '#334155'] },
  dark: { name: '暗黑', desc: '深灰低光 · 夜间友好', swatch: ['#16161a', '#c96a45', '#e6e2d8'] }
}

function readStored() {
  try {
    const t = localStorage.getItem(STORAGE_KEY)
    return VALID.has(t) ? t : 'classic'
  } catch (e) {
    return 'classic'
  }
}

function themeColor(theme) {
  if (theme === 'dark') return '#16161a'
  if (theme === 'glass') return '#e7ecf3'
  return '#faf9f5'
}

// 把主题写到 <html data-theme="...">，浏览器据此命中 :root[data-theme] 令牌块
function apply(theme) {
  const safe = VALID.has(theme) ? theme : 'classic'
  try {
    document.documentElement.setAttribute('data-theme', safe)
    const meta = document.querySelector('meta[name="theme-color"]')
    if (meta) meta.setAttribute('content', themeColor(safe))
  } catch (e) { /* SSR / 无 DOM 环境忽略 */ }
}

// 模块级单例状态：所有组件共享同一份 currentTheme
const currentTheme = ref(readStored())

function setTheme(theme) {
  const safe = VALID.has(theme) ? theme : 'classic'
  currentTheme.value = safe
  try { localStorage.setItem(STORAGE_KEY, safe) } catch (e) { /* 隐私模式忽略 */ }
  apply(safe)
}

// 在应用启动(挂载前)调用，读取已存主题并应用，避免首屏闪烁
function initTheme() {
  apply(currentTheme.value)
}

export function useTheme() {
  return { currentTheme, themes: THEMES, meta: THEME_META, setTheme, initTheme }
}
