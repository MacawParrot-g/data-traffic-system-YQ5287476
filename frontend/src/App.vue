<template>
  <div class="app-layout" v-if="loggedIn">
    <aside class="sidebar" :class="{ 'sidebar-collapsed': sidebarCollapsed }">
      <div class="sidebar-header">
        <div class="sidebar-logo">
          <span class="brand-mark" aria-hidden="true">
            <svg viewBox="0 0 32 32" fill="none"><path d="M4 16s4.4-7 12-7 12 7 12 7-4.4 7-12 7S4 16 4 16Z" stroke="currentColor" stroke-width="1.8"/><circle cx="16" cy="16" r="4" stroke="currentColor" stroke-width="1.8"/><circle cx="16" cy="16" r="1.5" fill="currentColor"/></svg>
          </span>
          <span class="brand-copy">
            <span class="brand-name">DataEye</span>
            <span class="brand-product">TDM CONSOLE</span>
          </span>
        </div>
        <button class="sidebar-toggle" @click="sidebarCollapsed = !sidebarCollapsed" :aria-label="sidebarCollapsed ? '展开导航' : '收起导航'">
          <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M5 7h14M5 12h14M5 17h14" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
        </button>
      </div>

      <nav class="sidebar-nav">
        <span class="nav-eyebrow">WORKSPACE</span>
        <button
            v-for="tab in filteredTabs"
            :key="tab.key"
            class="nav-item"
            :class="{ active: mode === tab.key, 'nav-item-alert': tab.key === 'ncenter' && notifCount > 0 }"
            @click="switchMode(tab.key)"
        >
          <span class="nav-icon" :class="'nav-icon-' + tab.key" aria-hidden="true"></span>
          <span class="nav-label">{{ tab.label }}</span>
          <span class="nav-badge" v-if="tab.key === 'ncenter' && notifCount > 0">{{ notifCount }}</span>
        </button>
      </nav>


      <div class="sidebar-footer">
        <div class="sidebar-user">
          <div class="user-avatar">{{ displayName ? displayName.charAt(0) : 'U' }}</div>
          <div class="user-info">
            <div class="user-name">{{ displayName }}</div>
            <div class="user-role">{{ accType }}</div>
          </div>
          <span class="user-presence" title="当前在线"></span>
        </div>
        <div class="sidebar-actions">
          <button type="button" class="action-link" @click="showGuide = true">新人指南</button>
          <button type="button" class="action-link logout-link" @click="comfirmLogout()">{{ loggingOut ? '退出中...' : '退出登录' }}</button>
        </div>
      </div>
    </aside>

    <main class="main-content">
      <header class="main-header">
        <div class="header-left">
          <button class="mobile-menu-btn" @click="sidebarCollapsed = !sidebarCollapsed" aria-label="打开导航">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M5 7h14M5 12h14M5 17h14" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
          </button>
          <div class="header-heading">
            <span class="header-eyebrow">TEST DATA OPERATIONS</span>
            <h2 class="header-title">{{ currentTabLabel }}</h2>
          </div>
        </div>
        <div class="header-right">
          <span class="header-environment"><i></i>TEST ENVIRONMENT</span>
          <span class="header-badge" v-if="errorMsg">{{ errorMsg }}</span>
        </div>
      </header>

      <div class="content-area" ref="contentAreaRef">
        <Transition name="tdm-view" mode="out-in">
          <keep-alive>
            <component :is="currentComponent" @error="setError" @record-saved="fetchTodayCount" @session-cleared="handleSessionCleared" />
          </keep-alive>
        </Transition>
      </div>
    </main>
  </div>

  <NewbieGuide v-if="showGuide" @close="showGuide = false" />

  <div class="alert-forced-overlay" v-if="forcedAlerts.length > 0">
    <div class="alert-forced-modal" v-for="(alert, idx) in forcedAlerts" :key="'fa-' + idx">
      <div class="alert-forced-icon" aria-hidden="true">NOTICE</div>
      <span class="alert-forced-kicker">IMPORTANT MESSAGE</span>
      <h2 class="alert-forced-title">{{ alert.title }}</h2>
      <p class="alert-forced-content">{{ alert.content || '（无附加内容）' }}</p>
      <button class="alert-forced-btn" @click="ackForcedAlert(idx)">我已了解</button>
    </div>
  </div>

  <div class="gn-overlay" v-if="globalNotifs.length > 0">
    <div class="gn-modal" v-for="(notif, idx) in globalNotifs" :key="'gn-' + notif.id + '-' + idx" :class="getNotifTypeClass(notif.type)">
      <div class="gn-header">
        <span class="gn-type-label" :class="getNotifTypeClass(notif.type)">{{ getNotifTypeLabel(notif.type) }}</span>
        <button class="gn-close" @click="dismissGlobalNotif(idx)" aria-label="关闭通知">×</button>
      </div>
      <h3 class="gn-title">{{ notif.title }}</h3>
      <p class="gn-content" v-if="notif.content">{{ notif.content }}</p>
      <div class="gn-footer">
        <span class="gn-sender">发送者：{{ notif.sender }}</span>
        <span class="gn-time">{{ notif.createdAt }}</span>
      </div>
      <button class="gn-dismiss" @click="dismissGlobalNotif(idx)">关闭通知</button>
    </div>
  </div>

  <div class="login-overlay" v-if="!loggedIn">
    <div class="login-ambient login-ambient-one"></div>
    <div class="login-ambient login-ambient-two"></div>
    <div class="login-grid" aria-hidden="true"></div>
    <div class="login-card">
      <section class="login-brand">
        <div class="login-brand-lockup">
          <span class="login-brand-mark" aria-hidden="true">
            <svg viewBox="0 0 32 32" fill="none"><path d="M4 16s4.4-7 12-7 12 7 12 7-4.4 7-12 7S4 16 4 16Z" stroke="currentColor" stroke-width="1.8"/><circle cx="16" cy="16" r="4" stroke="currentColor" stroke-width="1.8"/><circle cx="16" cy="16" r="1.5" fill="currentColor"/></svg>
          </span>
          <span>DataEye / TDM</span>
        </div>
        <div class="login-brand-copy">
          <span class="login-brand-kicker">DATA, MADE TRACEABLE</span>
          <h2>让每一条测试数据<br>都有迹可循。</h2>
          <p>面向测试与研发的一站式数据工作台，让任务、事件、归因与入库保持清晰同步。</p>
        </div>
        <div class="login-brand-meta">
          <div><span>01</span><p>任务编排<br><small>Task orchestration</small></p></div>
          <div><span>02</span><p>事件洞察<br><small>Event intelligence</small></p></div>
          <div><span>03</span><p>数据治理<br><small>Data governance</small></p></div>
        </div>
      </section>
      <section class="login-panel">
        <img src="/icon.png" alt="公司 Logo" class="login-logo" />
        <div class="login-heading">
          <span class="login-kicker">SECURE ACCESS</span>
          <h1>广告事件归因 TDM 系统</h1>
          <div class="login-subtitle">测试服</div>
        </div>
        <div class="login-form">
          <div class="login-field">
            <label>账号</label>
            <input v-model="loginUid" placeholder="请输入账号" @keyup.enter="doLogin" class="login-input" autocomplete="username" />
          </div>
          <div class="login-field">
            <label>密码</label>
            <input v-model="loginPwd" type="password" placeholder="请输入密码" @keyup.enter="doLogin" class="login-input" autocomplete="current-password" />
          </div>
          <button class="login-btn" @click="doLogin" :disabled="!loginUid.trim() || !loginPwd.trim() || loginLoading">
            <span>{{ loginLoading ? '登录中...' : '进入系统' }}</span>
            <svg v-if="!loginLoading" viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M4 10h11m-4-4 4 4-4 4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>
          </button>
          <div v-if="loginError" class="login-error">{{ loginError }}</div>
        </div>
        <div class="login-footer">由深圳市慧动创想科技有限公司 · 蓝黄金刚鹦鹉开发</div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { authLogin, authLogout, authStatus, fetchCountByRecorder, ackAlert, pollGlobalNotifications,fetchMyNotifications } from './api/index.js'
import AutoMode from './components/AutoMode.vue'
import ManualMode from './components/ManualMode.vue'
import DataVisitable from "./components/DataVisitable.vue";
import QRCodeBuilderByMan from "./components/QRCodeBuilderByMan.vue";
import NewbieGuide from "./components/NewbieGuide.vue";
import AdminPanel from "./components/AdminPanel.vue";
import DevMode from "./components/DevMode.vue";
import MonitorPanel from "./components/MonitorPanel.vue";
import GradeManage from "./components/GradeManage.vue";
import AuditLogPanel from "./components/AuditLogPanel.vue";
import ScheduledTaskPanel from "./components/ScheduledTaskPanel.vue";
import NotificationCenter from "./components/NotificationCenter.vue";
import NotificationManager from "./components/NotificationManager.vue";
import MQPanel from "./components/MQPanel.vue";
import DataSource from "./components/DataSource.vue";
import PyScriptPanel from "./components/PyScriptPanel.vue";
import TemplateManage from "./components/TemplateManage.vue";
import TestRequireManage from "./components/TestRequireManage.vue";
import DeepSeekChat from "./components/DeepSeekChat.vue";
import UrlPreviewPanel from "./components/UrlPreviewPanel.vue";
import Setting from "./components/Setting.vue";
import TestHistory from "./components/TestHistory.vue";
import { useTheme } from './composables/useTheme.js'
import { startTokenKeepAlive, stopTokenKeepAlive, markTokenKeepAliveToday, resetTokenKeepAliveMarker } from './composables/useTokenKeepAlive.js'
import { createAutoAnimator } from './utils/autoAnimate.js'


const notifCount = ref(0)
let bellPollTimer = null
const mode = ref('auto')
const errorMsg = ref('')
const loggedIn = ref(false)
const loginUid = ref('')
const loginPwd = ref('')
const lastPollTime = ref(Date.now())
let pollTimer = null
const loginLoading = ref(false)
const loginError = ref('')
const loggingOut = ref(false)
const forcedAlerts = ref([])
const showGuide = ref(false)
const accType = ref('USER')
const globalNotifs = ref([])
const displayName = ref('')
const sidebarCollapsed = ref(false)
const todayCount = ref(0)

// ===== 主题系统 =====
const { initTheme } = useTheme()

// ===== DOM 变化自动动画（排除 AdminPanel） =====
const contentAreaRef = ref(null)
const animator = createAutoAnimator()
function isAdminPanelActive() {
  return mode.value === 'data' && (accType.value === 'ADMIN' || accType.value === 'DEVELOPER')
}

const tabIcons = {
  auto: 'A',
  manual: 'M',
  develop: '🛠',
  qrcode: 'Q',
  data: 'D',
  mon: 'M',
  DS: 'C',
  grade: 'G',
  remark: 'R',
  treq: 'TQ',
  thist: 'TS',
  audit: 'U',
  task: 'T',
  URLProc: 'I',
  ncenter: 'H',
  notify: 'N',
  mq: 'L',
  source: 'S',
  py: 'P',
  setting: 'ST'
}

const componentMap = computed(() => {
  const map = {
    auto: AutoMode,
    manual: ManualMode,
    qrcode: QRCodeBuilderByMan,
    ncenter: NotificationCenter,
    source: DataSource,
    URLProc: UrlPreviewPanel,
    setting: Setting,
  }
  if (accType.value === 'ADMIN' || accType.value === 'DEVELOPER') {
    map.data = AdminPanel
    map.audit = AuditLogPanel
    map.task = ScheduledTaskPanel
    map.notify = NotificationManager
  }
  if (accType.value === 'DEVELOPER') {
    map.develop = DevMode
    map.mon = MonitorPanel
    map.mq = MQPanel
    map.py = PyScriptPanel
    map.DS = DeepSeekChat
  }
  if (accType.value === 'USER' || accType.value === 'ADMIN' || accType.value === 'DEVELOPER') {
    map.grade = GradeManage
    map.remark = TemplateManage
    map.treq = TestRequireManage
    map.URLProc = UrlPreviewPanel
    map.thist = TestHistory
  }
  if (accType.value === 'USER') {
    map.data = DataVisitable
  }
  return map
})


const currentComponent = computed(() => componentMap.value[mode.value])


function dismissGlobalNotif(index) {
  globalNotifs.value.splice(index, 1)
}

const tabs = [
  { key: 'auto', label: '自动模式' },
  { key: 'manual', label: '手动模式' },
  { key: 'develop', label: '开发者模式' },
  { key: 'qrcode', label: '二维码生成' },
  { key: 'data', label: '数据看板&导出' },
  { key: 'mon', label: '监控面板' },
  { key: 'DS', label: 'DeepSeek助手' },
  { key: 'grade', label: '评级管理' },
  { key: 'remark', label: '备注管理' },
  { key: 'treq', label: '测试要求管理' },
  { key: 'thist', label: '测试历史' },
  { key: 'audit', label: '审计日志' },
  { key: 'task', label: '定时任务' },
  { key: 'URLProc', label: 'URL执行器' },
  { key: 'ncenter', label: '通知中心' },
  { key: 'notify', label: '通知管理' },
  { key: 'mq', label: 'MQ监控' },
  { key: 'source', label: '数据源切换' },
  { key: 'py', label: 'Python脚本' },
  { key: 'setting', label: '系统设置' },
]


const filteredTabs = computed(() => {
  let result = [...tabs]
  if (accType.value !== 'DEVELOPER') {
    result = result.filter(t => t.key !== 'develop' && t.key !== 'mon' && t.key !== 'mq' && t.key !== 'DS')
  }
  if (accType.value === 'USER') {
    result = result.filter(t => t.key !== 'audit' && t.key !== 'task' && t.key !== 'notify')
  }
  if (accType.value === 'ADMIN' || accType.value === 'DEVELOPER') {
    result = result.map(t => {
      if (t.key === 'data') return { ...t, label: '管理员看板' }
      return t
    })
  }
  return result
})


const currentTabLabel = computed(() => {
  const found = filteredTabs.value.find(t => t.key === mode.value)
  return found ? found.label : ''
})

function startBellPolling() {
  stopBellPolling()
  pollBell()
  bellPollTimer = setInterval(pollBell, 5000)
}

function stopBellPolling() {
  if (bellPollTimer) {
    clearInterval(bellPollTimer)
    bellPollTimer = null
  }
}

async function pollBell() {
  try {
    const json = await fetchMyNotifications(1, 50)
    if (json.success) {
      const list = json.data || []
      notifCount.value = list.filter(n => {
        if (!n.expireAt) return true
        return new Date(n.expireAt) > new Date()
      }).length
    }
  } catch (e) { /* silent */ }
}

onMounted(async () => {
  try {
    const json = await authStatus()
    if (json.success && json.data && json.data.loggedIn) {
      loggedIn.value = true
      accType.value = json.data.data.type || 'USER'
      displayName.value = json.data.data.name || ''
      localStorage.setItem('userName', json.data.data.name || '')
      localStorage.setItem('accType', json.data.data.type || 'USER')
      startTokenKeepAlive()
      startBellPolling()
    }
  } catch (e) {
    console.warn('检查登录状态失败:', e)
  }
})

onMounted(() => {
  fetchTodayCount()
})

onMounted(() => {
  initTheme()
})

watch(contentAreaRef, (el) => {
  if (el) {
    animator.setSkip(isAdminPanelActive())
    animator.start(el)
  } else {
    animator.stop()
  }
})

watch(mode, () => {
  animator.setSkip(isAdminPanelActive())
})

onUnmounted(() => {
  animator.stop()
})

watch(sidebarCollapsed, (newVal) => {
  if (!newVal) {
    fetchTodayCount()
  }
})

async function doLogin() {
  if (!loginUid.value.trim() || !loginPwd.value.trim()) return
  loginLoading.value = true
  loginError.value = ''
  try {
    const json = await authLogin(loginUid.value.trim(), loginPwd.value.trim())
    if (json.success) {
      const data = json.data
      localStorage.setItem('userName', data.name)
      localStorage.setItem('accType', data.type)
      accType.value = data.type
      displayName.value = data.name
      loggedIn.value = true
      mode.value = 'auto'
      markTokenKeepAliveToday()
      startTokenKeepAlive()
      startBellPolling()
    } else {
      loginError.value = json.message || '登录失败'
    }
  } catch (e) {
    loginError.value = '登录请求失败：' + e.message
  } finally {
    loginLoading.value = false
  }
}

function comfirmLogout() {
  let logout = confirm("确定要退出登录吗")
  if (logout) {
    doLogout()
  } else {
    return
  }
}

async function doLogout() {
  loggingOut.value = true
  try {
    await authLogout()
  } catch (e) { /* silent */ }
  finally {
    stopTokenKeepAlive()
    resetTokenKeepAliveMarker()
    localStorage.removeItem('userName')
    localStorage.removeItem('accType')
    loggedIn.value = false
    accType.value = 'USER'
    displayName.value = ''
    loginUid.value = ''
    loginPwd.value = ''
    loginError.value = ''
    mode.value = 'auto'
    loggingOut.value = false
    notifCount.value = 0
    stopBellPolling()
  }
}

// 登录令牌被清空 / 会话在保活时被发现已失效：统一回到登录页
function handleSessionCleared(msg) {
  stopTokenKeepAlive()
  resetTokenKeepAliveMarker()
  localStorage.removeItem('userName')
  localStorage.removeItem('accType')
  loggedIn.value = false
  accType.value = 'USER'
  displayName.value = ''
  loginUid.value = ''
  loginPwd.value = ''
  loginError.value = typeof msg === 'string' && msg ? msg : '登录状态已失效，请重新登录'
  mode.value = 'auto'
  loggingOut.value = false
  notifCount.value = 0
  stopBellPolling()
}

function handleSessionExpiredEvent(e) {
  if (!loggedIn.value) return
  handleSessionCleared(e && e.detail && e.detail.message)
}

onMounted(() => {
  window.addEventListener('tdm-session-expired', handleSessionExpiredEvent)
})

onUnmounted(() => {
  window.removeEventListener('tdm-session-expired', handleSessionExpiredEvent)
  stopTokenKeepAlive()
})

function setError(msg) { errorMsg.value = msg }

function switchMode(newMode) {
  mode.value = newMode
  errorMsg.value = ''
}

function getTodayStrLocal() {
  const d = new Date()
  return d.getFullYear() + '/' + (d.getMonth() + 1) + '/' + d.getDate()
}

async function fetchTodayCount() {
  try {
    const params = new URLSearchParams({
      recorder: localStorage.getItem('userName') || '',
      recordData: getTodayStrLocal()
    })
    const r = await fetch('/api/record/querybyname?' + params.toString())
    const json = await r.json()
    if (json.success) {
      todayCount.value = json.data || 0
    }
  } catch (e) { /* silent */ }
}

</script>

<style>
@import url('https://fonts.googleapis.com/css2?family=Manrope:wght@400;500;600;700;800&family=Noto+Sans+SC:wght@400;500;600;700&display=swap');

* { margin: 0; padding: 0; box-sizing: border-box; }

:root {
  --sidebar-bg: #c15b34;
  --sidebar-hover: rgba(255, 255, 255, 0.12);
  --sidebar-active: rgba(255, 255, 255, 0.18);
  --sidebar-text: rgba(255, 247, 240, 0.90);
  --sidebar-text-active: #ffffff;
  --sidebar-width: 248px;
  --sidebar-collapsed-width: 76px;
  --accent: #c96a45;
  --accent-strong: #a85638;
  --accent-light: #e0875f;
  --accent-bright: #eda77f;
  --accent-glow: rgba(201, 106, 69, 0.13);
  --accent-soft: #f8e9df;
  --accent-text: #fff;
  --msg-user-bg: linear-gradient(145deg, #675027, #56421f);
  --msg-user-text: #faf6ee;
  --msg-user-border: rgba(4, 95, 86, 0.45);
  --brand-fg: #fff6ee;
  --brand-fg-dim: rgba(255, 244, 235, 0.82);
  --brand-ring: rgba(255, 236, 222, 0.24);
  --cyan: #4e7f93;
  --bg-primary: #faf9f5;
  --bg-elevated: #fdfcf8;
  --bg-card: #fffefb;
  --glass: rgba(255, 255, 255, 0.72);
  --glass-strong: rgba(255, 255, 255, 0.88);
  --text-primary: #2d2a24;
  --text-secondary: #6c665c;
  --text-tertiary: #9a9388;
  --border-color: #e6e1d5;
  --border-strong: #d8cfbd;
  --success: #4a7c59;
  --success-soft: #e9f1e7;
  --warning: #b0791e;
  --warning-soft: #f8efdb;
  --danger: #c0564a;
  --danger-soft: #f9ece7;
  --info: #4f7fa3;
  --info-soft: #eaf2f8;
  --radius-xs: 8px;
  --radius-sm: 10px;
  --radius: 14px;
  --radius-lg: 20px;
  --radius-xl: 28px;
  --shadow-sm: 0 1px 2px rgba(70, 55, 35, 0.03), 0 5px 18px rgba(70, 55, 35, 0.04);
  --shadow-md: 0 14px 40px rgba(70, 55, 35, 0.08), 0 2px 8px rgba(70, 55, 35, 0.04);
  --shadow-lg: 0 28px 80px rgba(45, 35, 22, 0.16), 0 4px 18px rgba(45, 35, 22, 0.07);
  --glass-shadow: inset 0 1px 0 rgba(255,255,255,0.82), inset 0 -1px 0 rgba(201,106,69,0.05), 0 12px 36px rgba(70,55,35,0.08);
  --transition: 180ms cubic-bezier(0.2, 0.8, 0.2, 1);
  --font-sans: 'Manrope', 'Noto Sans SC', 'Microsoft YaHei', sans-serif;
  --font-mono: 'Cascadia Code', 'SFMono-Regular', Consolas, monospace;
}

/* ============================================================
   主题令牌补充层：组件里被抽成变量的“浅色表面 / 边框 / 深色文字”。
   经典主题 = 原始值，保证默认外观与改造前完全一致。
   ============================================================ */
:root {
  --surf-1:#f6f1e7; --surf-2:#fffdf6; --surf-3:#faf6ee; --surf-4:#f8f1e4; --surf-5:#fbf3e2;
  --surf-6:#efe9de; --surf-7:#fbeee7; --surf-8:#eaddca; --surf-9:#fffefb; --surf-10:#fdfcf8;
  --surf-11:#faf9f5; --surf-12:#f7fbf9; --surf-13:#f3f8f6; --surf-14:#f8f5ef; --surf-15:#f7f3ea;
  --surf-16:#fff8ee; --surf-17:#fff6ee; --surf-18:#f3fcf8; --surf-19:#eaf5f8; --surf-20:#eaf2f8;
  --surf-21:#f8efdb; --surf-22:#f9ece7; --surf-23:#e9f1e7; --surf-24:#f8e9df;
  --brd-1:#e0d5c2; --brd-2:#ddd0bb; --brd-3:#e6ddcb; --brd-4:#dbe4ea; --brd-5:#eddbb7;
  --brd-6:#eeddb8; --brd-7:#d9e4d0; --brd-8:#f0d6cc; --brd-9:#f2cfcc; --brd-10:#e6d3c2;
  --brd-11:#e6e1d5; --brd-12:#d8cfbd; --brd-13:#e6d6c0; --brd-14:#cde8da; --brd-15:#cde7df;
  --brd-16:#f1d5d2; --brd-17:#f1d3d0; --brd-18:#efdfbd; --brd-19:#efdcbb; --brd-20:#efd2cf;
  --brd-21:#cce3ea; --brd-22:#cee3eb; --brd-23:#ecd2cb; --brd-24:#d2eae3; --brd-25:#b5d6ce;
  --brd-26:#e0d9c9; --brd-27:#d8c9b0;
  --tx-1:#1c1a16; --tx-2:#2d2a24; --tx-3:#6c665c; --tx-4:#9a9388; --tx-5:#a99f8c;
  --tx-warn:#8c5c17; --tx-warn2:#a05e20; --tx-warn3:#9a641c; --tx-warn4:#91611c;
  --tx-ok:#176e52; --tx-ok2:#4a7c59; --tx-info:#276b83; --tx-info2:#4f7fa3;
  --tx-danger:#b04b45; --tx-danger2:#a94444; --tx-danger3:#b44444; --tx-danger4:#9e4438; --tx-danger5:#a84545;
  --shell-sidebar-bg1:#d17a4f; --shell-sidebar-bg2:#a8492a; --shell-sidebar-border:#94411f;
  --shell-header-bg:rgba(251,250,245,0.8); --shell-header-border:rgba(214,204,188,0.75);
  --shell-content-bg:transparent; --glass-blur:0px;
  /* 扩展表面/边框/高光线 */
  --surf-white:#fff; --surf-cream:#faf9f5; --surf-beige:#f1f0ee; --surf-warm:#f1e3d5;
  --surf-tint-danger:#fff6f5; --surf-tint-warn:#fff9ea; --surf-tint-info:#fff4eb;
  --surf-trans-l:rgba(255,255,255,0.6); --surf-trans-m:rgba(255,255,255,0.72);
  --surf-trans-h:rgba(255,255,255,0.85); --surf-trans-x:rgba(255,255,255,0.96);
  --brd-light:#e5e1da; --brd-warm:#e6d2aa; --brd-danger:#f0d8d4; --brd-info:#d7e4ee;
  --brd-white:rgba(255,255,255,0.82);
  --inset-hi:rgba(255,255,255,0.95); --focus-ring:rgba(255,255,255,0.8);
  --accent-grid:rgba(201,106,69,0.025);
  --card-grad:linear-gradient(145deg, rgba(255,255,255,0.96), rgba(250,246,238,0.92));
  --card-grad-alt:linear-gradient(125deg, rgba(255,255,255,0.88), rgba(248,252,250,0.7));
  --card-grad-warm:linear-gradient(135deg, rgba(248,233,223,0.9), rgba(255,255,255,0.85));
}

/* ============================ 暗黑主题 ============================ */
:root[data-theme="dark"] {
  --bg-primary:#151519; --bg-elevated:#1c1c22; --bg-card:#20202a;
  --glass:rgba(32,32,42,0.72); --glass-strong:rgba(38,38,50,0.9);
  --text-primary:#e9e5db; --text-secondary:#b0aa9d; --text-tertiary:#857f73;
  --border-color:#33333d; --border-strong:#454550;
  --accent:#e9e5db; --accent-strong:#ffffff; --accent-light:#f0ece3; --accent-bright:#ffffff;
  --accent-glow:rgba(255,255,255,0.12); --accent-soft:rgba(255,255,255,0.08); --cyan:#6fa0b5;
  --accent-text:#151519;
  --msg-user-bg:rgba(255,255,255,0.16); --msg-user-text:#ffffff; --msg-user-border:rgba(255,255,255,0.16);
  --brand-fg:#16161a; --brand-fg-dim:rgba(22,22,26,0.66); --brand-ring:rgba(20,20,26,0.16);
  --success:#5fa06f; --success-soft:#22301f; --warning:#cf9a3a; --warning-soft:#2f2716;
  --danger:#d0685a; --danger-soft:#301d1a; --info:#6aa3c4; --info-soft:#1c2833;
  --sidebar-bg:#1b1b21;
  --shadow-sm:0 1px 2px rgba(0,0,0,.45),0 5px 18px rgba(0,0,0,.35);
  --shadow-md:0 14px 40px rgba(0,0,0,.5),0 2px 8px rgba(0,0,0,.4);
  --shadow-lg:0 28px 80px rgba(0,0,0,.62),0 4px 18px rgba(0,0,0,.45);
  --glass-shadow:inset 0 1px 0 rgba(255,255,255,0.06),0 12px 36px rgba(0,0,0,.5);
  --surf-1:#20202a; --surf-2:#23232d; --surf-3:#1e1e27; --surf-4:#22222c; --surf-5:#242430;
  --surf-6:#26262f; --surf-7:#2a2320; --surf-8:#241f1b; --surf-9:#20202a; --surf-10:#1c1c22;
  --surf-11:#151519; --surf-12:#1b2422; --surf-13:#182427; --surf-14:#222019; --surf-15:#221f1a;
  --surf-16:#241f18; --surf-17:#241d18; --surf-18:#18241f; --surf-19:#16242a; --surf-20:#18242c;
  --surf-21:#2a2415; --surf-22:#2a1c1a; --surf-23:#1c261d; --surf-24:#2a201a;
  --brd-1:#3a352c; --brd-2:#403a2f; --brd-3:#3c372e; --brd-4:#2c3a44; --brd-5:#443a22;
  --brd-6:#443a24; --brd-7:#2f4233; --brd-8:#4a322e; --brd-9:#4d3330; --brd-10:#3f352b;
  --brd-11:#33333d; --brd-12:#454550; --brd-13:#3a3226; --brd-14:#2f4233; --brd-15:#2c423c;
  --brd-16:#4a3330; --brd-17:#4a3330; --brd-18:#443a22; --brd-19:#443a24; --brd-20:#4a322e;
  --brd-21:#2c3a44; --brd-22:#2c3a44; --brd-23:#4a322e; --brd-24:#2c423c; --brd-25:#2c423c;
  --brd-26:#3a352c; --brd-27:#403a2f;
  --tx-1:#e9e5db; --tx-2:#e9e5db; --tx-3:#b0aa9d; --tx-4:#8f897d; --tx-5:#9a9488;
  --tx-warn:#e0b061; --tx-warn2:#e0b061; --tx-warn3:#e0b061; --tx-warn4:#e0b061;
  --tx-ok:#7cc79a; --tx-ok2:#7cc79a; --tx-info:#8fc0e0; --tx-info2:#8fc0e0;
  --tx-danger:#e08a80; --tx-danger2:#e08a80; --tx-danger3:#e08a80; --tx-danger4:#e08a80; --tx-danger5:#e08a80;
  --shell-sidebar-bg1:#26262e; --shell-sidebar-bg2:#17171c; --shell-sidebar-border:#0f0f13;
  --shell-header-bg:rgba(22,22,27,0.82); --shell-header-border:rgba(60,60,72,0.7);
  --shell-content-bg:radial-gradient(circle at 100% 0%, rgba(255,255,255,0.04), transparent 30%), linear-gradient(180deg, rgba(255,255,255,0.02), transparent 240px);
  /* 扩展表面/边框/高光线 (dark) */
  --surf-white:#252530; --surf-cream:#1e1e26; --surf-beige:#28282f; --surf-warm:#2a2628;
  --surf-tint-danger:rgba(200,60,60,0.12); --surf-tint-warn:rgba(200,160,60,0.12); --surf-tint-info:rgba(200,120,60,0.12);
  --surf-trans-l:rgba(255,255,255,0.05); --surf-trans-m:rgba(255,255,255,0.07);
  --surf-trans-h:rgba(255,255,255,0.09); --surf-trans-x:rgba(255,255,255,0.12);
  --brd-light:#3a3a45; --brd-warm:#453d30; --brd-danger:rgba(200,80,80,0.3); --brd-info:rgba(80,130,200,0.3);
  --brd-white:rgba(255,255,255,0.08);
  --inset-hi:rgba(255,255,255,0.04); --focus-ring:rgba(255,255,255,0.08);
  --accent-grid:rgba(255,255,255,0.03);
  --card-grad:linear-gradient(145deg, #2a2a35, #22222c);
  --card-grad-alt:linear-gradient(125deg, #252530, #1e2426);
  --card-grad-warm:linear-gradient(135deg, #2a2622, #252530);
}

/* ========================= 液态玻璃主题 ========================= */
:root[data-theme="glass"] {
  --bg-primary:#dbe3ee; --bg-elevated:rgba(255,255,255,0.55); --bg-card:rgba(255,255,255,0.62);
  --glass:rgba(255,255,255,0.45); --glass-strong:rgba(255,255,255,0.7);
  --text-primary:#26303d; --text-secondary:#556170; --text-tertiary:#8592a1;
  --border-color:rgba(255,255,255,0.55); --border-strong:rgba(255,255,255,0.8);
  --accent:#2a9d8f; --accent-strong:#1f7a6e; --accent-light:#40b8a8; --accent-bright:#5fd4c3;
  --accent-glow:rgba(42,157,143,0.16); --accent-soft:rgba(42,157,143,0.14); --cyan:#4e7f93;
  --accent-text:#fff;
  --msg-user-bg:linear-gradient(145deg, #2a9d8f, #1f7a6e); --msg-user-text:#ffffff; --msg-user-border:rgba(31,122,110,0.55);
  --brand-fg:#ffffff; --brand-fg-dim:rgba(255,255,255,0.86); --brand-ring:rgba(255,255,255,0.3);
  --success:#3f7a58; --success-soft:rgba(63,122,88,0.16); --warning:#a9791f; --warning-soft:rgba(169,121,31,0.16);
  --danger:#c0564a; --danger-soft:rgba(192,86,74,0.15); --info:#4f7fa3; --info-soft:rgba(79,127,163,0.15);
  --sidebar-bg:rgba(120,140,170,0.55);
  --shadow-sm:0 1px 2px rgba(40,60,90,0.08),0 8px 24px rgba(40,60,90,0.10);
  --shadow-md:0 16px 44px rgba(40,60,90,0.16),0 2px 8px rgba(40,60,90,0.10);
  --shadow-lg:0 32px 90px rgba(30,50,80,0.24),0 6px 20px rgba(30,50,80,0.12);
  --glass-shadow:inset 0 1px 0 rgba(255,255,255,0.85),0 12px 40px rgba(40,60,90,0.14);
  --surf-1:rgba(255,255,255,0.5); --surf-2:rgba(255,255,255,0.62); --surf-3:rgba(255,255,255,0.48);
  --surf-4:rgba(255,255,255,0.55); --surf-5:rgba(255,255,255,0.6); --surf-6:rgba(255,255,255,0.5);
  --surf-7:rgba(255,255,255,0.55); --surf-8:rgba(255,255,255,0.45); --surf-9:rgba(255,255,255,0.66);
  --surf-10:rgba(255,255,255,0.6); --surf-11:rgba(255,255,255,0.4); --surf-12:rgba(255,255,255,0.55);
  --surf-13:rgba(255,255,255,0.55); --surf-14:rgba(255,255,255,0.5); --surf-15:rgba(255,255,255,0.5);
  --surf-16:rgba(255,255,255,0.6); --surf-17:rgba(255,255,255,0.6); --surf-18:rgba(220,240,235,0.5);
  --surf-19:rgba(215,235,245,0.5); --surf-20:rgba(215,230,245,0.5); --surf-21:rgba(245,230,200,0.5);
  --surf-22:rgba(245,220,215,0.5); --surf-23:rgba(215,235,220,0.5); --surf-24:rgba(245,225,210,0.5);
  --brd-1:rgba(255,255,255,0.6); --brd-2:rgba(255,255,255,0.7); --brd-3:rgba(255,255,255,0.6);
  --brd-4:rgba(255,255,255,0.6); --brd-5:rgba(255,255,255,0.6); --brd-6:rgba(255,255,255,0.6);
  --brd-7:rgba(255,255,255,0.6); --brd-8:rgba(255,255,255,0.6); --brd-9:rgba(255,255,255,0.6);
  --brd-10:rgba(255,255,255,0.6); --brd-11:rgba(255,255,255,0.55); --brd-12:rgba(255,255,255,0.7);
  --brd-13:rgba(255,255,255,0.6); --brd-14:rgba(255,255,255,0.6); --brd-15:rgba(255,255,255,0.6);
  --brd-16:rgba(255,255,255,0.6); --brd-17:rgba(255,255,255,0.6); --brd-18:rgba(255,255,255,0.6);
  --brd-19:rgba(255,255,255,0.6); --brd-20:rgba(255,255,255,0.6); --brd-21:rgba(255,255,255,0.6);
  --brd-22:rgba(255,255,255,0.6); --brd-23:rgba(255,255,255,0.6); --brd-24:rgba(255,255,255,0.6);
  --brd-25:rgba(255,255,255,0.6); --brd-26:rgba(255,255,255,0.6); --brd-27:rgba(255,255,255,0.7);
  --tx-1:#26303d; --tx-2:#26303d; --tx-3:#556170; --tx-4:#8592a1; --tx-5:#7a8695;
  --tx-warn:#8c5c17; --tx-warn2:#a05e20; --tx-warn3:#9a641c; --tx-warn4:#91611c;
  --tx-ok:#1c6b50; --tx-ok2:#3f7a58; --tx-info:#276b83; --tx-info2:#4f7fa3;
  --tx-danger:#b04b45; --tx-danger2:#a94444; --tx-danger3:#b44444; --tx-danger4:#9e4438; --tx-danger5:#a84545;
  --shell-sidebar-bg1:rgba(150,170,200,0.5); --shell-sidebar-bg2:rgba(110,130,165,0.5); --shell-sidebar-border:rgba(255,255,255,0.4);
  --shell-header-bg:rgba(255,255,255,0.4); --shell-header-border:rgba(255,255,255,0.5);
  --shell-content-bg:radial-gradient(circle at 15% 10%, rgba(255,255,255,0.6), transparent 40%), radial-gradient(circle at 85% 90%, rgba(180,200,230,0.5), transparent 45%), linear-gradient(160deg, #e6ecf5 0%, #d3dded 60%, #c9d6ea 100%);
  --glass-blur:18px;
  /* 扩展表面/边框/高光线 (glass) */
  --surf-white:rgba(255,255,255,0.85); --surf-cream:rgba(255,255,255,0.72);
  --surf-beige:rgba(255,255,255,0.55); --surf-warm:rgba(255,245,230,0.55);
  --surf-tint-danger:rgba(255,225,220,0.6); --surf-tint-warn:rgba(255,245,210,0.6); --surf-tint-info:rgba(255,235,215,0.6);
  --surf-trans-l:rgba(255,255,255,0.55); --surf-trans-m:rgba(255,255,255,0.72);
  --surf-trans-h:rgba(255,255,255,0.85); --surf-trans-x:rgba(255,255,255,0.95);
  --brd-light:rgba(255,255,255,0.55); --brd-warm:rgba(255,240,210,0.55);
  --brd-danger:rgba(255,210,200,0.55); --brd-info:rgba(210,235,255,0.55);
  --brd-white:rgba(255,255,255,0.82);
  --inset-hi:rgba(255,255,255,0.85); --focus-ring:rgba(255,255,255,0.6);
  --accent-grid:rgba(42,157,143,0.025);
  --card-grad:linear-gradient(145deg, rgba(255,255,255,0.82), rgba(245,248,255,0.65));
  --card-grad-alt:linear-gradient(125deg, rgba(255,255,255,0.75), rgba(240,250,248,0.55));
  --card-grad-warm:linear-gradient(135deg, rgba(255,245,230,0.72), rgba(255,255,255,0.65));
}

/* ---------- 外壳（App.vue 自身硬编码色）在暗色/玻璃下的覆盖 ---------- */
:root[data-theme="dark"] .sidebar,
:root[data-theme="glass"] .sidebar {
  background:
    radial-gradient(circle at 18% 0%, rgba(255,255,255,0.10), transparent 30%),
    linear-gradient(165deg, var(--shell-sidebar-bg1) 0%, var(--sidebar-bg) 52%, var(--shell-sidebar-bg2) 100%);
  border-right:1px solid var(--shell-sidebar-border);
}
:root[data-theme="glass"] .sidebar { backdrop-filter: blur(20px) saturate(150%); -webkit-backdrop-filter: blur(20px) saturate(150%); }
:root[data-theme="dark"] .main-header,
:root[data-theme="glass"] .main-header {
  background: var(--shell-header-bg);
  border-bottom:1px solid var(--shell-header-border);
}
:root[data-theme="dark"] .content-area,
:root[data-theme="glass"] .content-area { background: var(--shell-content-bg); }
:root[data-theme="dark"] ::-webkit-scrollbar-thumb { background:#3a3a45; background-clip:padding-box; }
:root[data-theme="dark"] ::-webkit-scrollbar-thumb:hover { background:#4a4a58; background-clip:padding-box; }
:root[data-theme="dark"] ::selection { color:#151519; background:#e9e5db; }
:root[data-theme="glass"] ::selection { color:#26303d; background:rgba(42,157,143,0.35); }
:root[data-theme="dark"] .login-overlay { background: radial-gradient(circle at 22% 12%, rgba(255,255,255,0.06), transparent 46%), linear-gradient(165deg,#1a1a20 0%,#151519 55%,#101014 100%); }
:root[data-theme="glass"] .login-overlay { background: radial-gradient(circle at 22% 12%, rgba(255,255,255,0.7), transparent 46%), linear-gradient(165deg,#e6ecf5 0%,#d3dded 55%,#c9d6ea 100%); }

/* ---------- 玻璃主题：给结构性容器加磨砂 ---------- */
:root[data-theme="glass"] .content-area,
:root[data-theme="glass"] .info-section,
:root[data-theme="glass"] .form-section,
:root[data-theme="glass"] .stat-card,
:root[data-theme="glass"] .modal-box,
:root[data-theme="glass"] .gn-modal,
:root[data-theme="glass"] .alert-forced-modal {
  backdrop-filter: blur(var(--glass-blur)) saturate(150%);
  -webkit-backdrop-filter: blur(var(--glass-blur)) saturate(150%);
}

/* ---------- 安全网：未被变量化的输入框/表格，暗色&玻璃下强制跟随 ---------- */
:root[data-theme="dark"] input:not([type="checkbox"]):not([type="radio"]),
:root[data-theme="dark"] textarea,
:root[data-theme="dark"] select {
  background: var(--surf-2) !important; color: var(--text-primary) !important; border-color: var(--border-color) !important;
}
:root[data-theme="glass"] input:not([type="checkbox"]):not([type="radio"]),
:root[data-theme="glass"] textarea,
:root[data-theme="glass"] select {
  background: rgba(255,255,255,0.55) !important; color: var(--text-primary) !important; border-color: rgba(255,255,255,0.6) !important;
}
:root[data-theme="dark"] th, :root[data-theme="dark"] td {
  background: var(--surf-1) !important; border-color: var(--border-color) !important;
}
:root[data-theme="glass"] th, :root[data-theme="glass"] td {
  border-color: rgba(255,255,255,0.5) !important;
}

/* ---------- 归因色锁定：四种归因在所有主题下恒为 绿/黄/蓝/紫 ---------- */
:root[data-theme="dark"] .attr-tag.appflyer, :root[data-theme="glass"] .attr-tag.appflyer { background:#2f6b46 !important; border-color:#2f6b46 !important; }
:root[data-theme="dark"] .attr-tag.adjust, :root[data-theme="glass"] .attr-tag.adjust { background:#b5651d !important; border-color:#b5651d !important; }
:root[data-theme="dark"] .attr-tag.singular, :root[data-theme="glass"] .attr-tag.singular { background:#3a6ea5 !important; border-color:#3a6ea5 !important; }
:root[data-theme="dark"] .attr-tag.tenjin, :root[data-theme="glass"] .attr-tag.tenjin { background:#6b4fa6 !important; border-color:#6b4fa6 !important; }
/* 归因色锁定配套：暗色/玻璃主题下背景被强制为实色，文字统一转白，避免深色字压深色底看不见 */
:root[data-theme="dark"] .attr-tag, :root[data-theme="glass"] .attr-tag { color:#fff !important; }

/* ---------- 非线性动画：DOM 变化入场 + 视图切换 ---------- */
@keyframes tdm-dom-in { from { opacity:0; transform: translateY(8px) scale(.985); } to { opacity:1; transform:none; } }
.tdm-dom-in { animation: tdm-dom-in 320ms cubic-bezier(.22,.61,.36,1) both; }
.tdm-view-enter-active, .tdm-view-leave-active { transition: opacity 260ms cubic-bezier(.22,.61,.36,1), transform 260ms cubic-bezier(.22,.61,.36,1); }
.tdm-view-enter-from { opacity:0; transform: translateY(12px) scale(.99); }
.tdm-view-leave-to { opacity:0; transform: translateY(-6px) scale(.995); }

html { min-width: 320px; background: var(--bg-primary); }
body {
  font-family: var(--font-sans);
  background: var(--bg-primary);
  min-height: 100vh;
  color: var(--text-primary);
  -webkit-font-smoothing: antialiased;
  text-rendering: optimizeLegibility;
}
button, input, textarea, select { font: inherit; }
button { -webkit-tap-highlight-color: transparent; }
button:focus-visible, a:focus-visible, input:focus-visible, textarea:focus-visible, select:focus-visible {
  outline: 2px solid var(--accent-light);
  outline-offset: 3px;
}

::selection { color: #2d2a24; background: #f3ddcb; }
::-webkit-scrollbar { width: 8px; height: 8px; }
::-webkit-scrollbar-track { background: transparent; }
::-webkit-scrollbar-thumb { background: #d8d0bf; border: 2px solid transparent; border-radius: 10px; background-clip: padding-box; }
::-webkit-scrollbar-thumb:hover { background: #bcae97; border: 2px solid transparent; background-clip: padding-box; }
/* ... existing code ... */
.app-layout { display: flex; min-height: 100vh; }

.sidebar {
  width: var(--sidebar-width);
  background:
      radial-gradient(circle at 18% 0%, rgba(255, 210, 180, 0.22), transparent 30%),
      linear-gradient(165deg, #d17a4f 0%, var(--sidebar-bg) 52%, #a8492a 100%);
  border-right: 1px solid #94411f;
  display: flex;
  flex-direction: column;
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 100;
  transition: width 240ms cubic-bezier(0.2, 0.8, 0.2, 1), transform 240ms cubic-bezier(0.2, 0.8, 0.2, 1);
  overflow: hidden;
}
.sidebar::before {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  opacity: 0.16;
  background-image: linear-gradient(rgba(255,255,255,0.05) 1px, transparent 1px), linear-gradient(90deg, rgba(255,255,255,0.05) 1px, transparent 1px);
  background-size: 32px 32px;
  mask-image: linear-gradient(to bottom, black, transparent 65%);
}
.sidebar > * { position: relative; z-index: 1; }
.sidebar-collapsed { width: var(--sidebar-collapsed-width); }
.sidebar-collapsed .sidebar-logo,
.sidebar-collapsed .nav-eyebrow,
.sidebar-collapsed .nav-label,
.sidebar-collapsed .sidebar-stats,
.sidebar-collapsed .sidebar-footer { display: none; }
.sidebar-header {
  min-height: 86px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 18px 16px 18px 20px;
  border-bottom: 1px solid rgba(255,255,255,0.18);
}
.sidebar-collapsed .sidebar-header { justify-content: center; padding-inline: 12px; }
.sidebar-logo { display: flex; align-items: center; gap: 11px; min-width: 0; }
  .brand-mark {
    width: 38px;
    height: 38px;
    flex: 0 0 38px;
    display: grid;
    place-items: center;
    color: var(--accent-strong);
    border: 1px solid rgba(168, 86, 56, 0.22);
    border-radius: 12px;
    background: linear-gradient(145deg, rgba(255,255,255,0.75), rgba(255,255,255,0.3));
    box-shadow: inset 0 1px 0 rgba(255,255,255,0.8), 0 8px 20px rgba(70,55,35,0.10);
  }
.brand-mark svg { width: 24px; height: 24px; }
.brand-copy { display: flex; flex-direction: column; line-height: 1; }
  .brand-name { color: #ffffff; font-size: 17px; font-weight: 800; letter-spacing: -0.45px; }
  .brand-product { color: rgba(255,255,255,0.66); font-size: 8px; font-weight: 700; letter-spacing: 1.8px; margin-top: 7px; }
.sidebar-toggle, .mobile-menu-btn {
  border: 1px solid transparent;
  display: grid;
  place-items: center;
  cursor: pointer;
  transition: var(--transition);
}
  .sidebar-toggle {
    width: 32px;
    height: 32px;
    flex: 0 0 32px;
    color: rgba(255,255,255,0.88);
    background: rgba(255,255,255,0.12);
    border-color: rgba(255,255,255,0.20);
    border-radius: 10px;
  }
.sidebar-toggle svg, .mobile-menu-btn svg { width: 19px; height: 19px; }
.sidebar-toggle:hover { color: #ffffff; background: rgba(255,255,255,0.22); border-color: rgba(255,255,255,0.34); }

.sidebar-nav {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 22px 12px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
  .sidebar-nav::-webkit-scrollbar-thumb { background-color: rgba(255,255,255,0.28); }
.nav-eyebrow {
  padding: 0 12px 10px;
  color: rgba(255, 240, 232, 0.62);
  font-size: 9px;
  font-weight: 800;
  letter-spacing: 1.8px;
}
.nav-item {
  position: relative;
  width: 100%;
  min-height: 44px;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 12px;
  border: 1px solid transparent;
  border-radius: 12px;
  background: transparent;
  color: var(--sidebar-text);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: var(--transition);
  text-align: left;
  white-space: nowrap;
}
.nav-item::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  pointer-events: none;
  opacity: 0;
  background: linear-gradient(115deg, rgba(255,255,255,0.1), transparent 44%);
  transition: opacity var(--transition);
}
.nav-item:hover { background: var(--sidebar-hover); color: #ffffff; transform: translateX(2px); }
.nav-item.active {
  background: linear-gradient(110deg, rgba(255, 255, 255, 0.22), rgba(255, 255, 255, 0.10));
  color: var(--sidebar-text-active);
  border-color: rgba(255, 255, 255, 0.34);
  box-shadow: inset 0 1px 0 rgba(255,255,255,0.28), 0 8px 24px rgba(90, 40, 18, 0.28);
}
.nav-item.active::before {
  content: '';
  position: absolute;
  left: -13px;
  width: 3px;
  height: 22px;
  border-radius: 0 4px 4px 0;
  background: #ffffff;
  box-shadow: 0 0 14px rgba(255,236,220,0.65);
}
.nav-item.active::after { opacity: 1; }
.sidebar-collapsed .nav-item { justify-content: center; padding-inline: 8px; }
.sidebar-collapsed .nav-item:hover { transform: none; }
  .nav-icon {
    position: relative;
    width: 28px;
    height: 28px;
    flex: 0 0 28px;
    display: grid;
    place-items: center;
    border-radius: 8px;
    color: #ffffff;
    background: rgba(255,255,255,0.16);
    border: 1px solid rgba(255,255,255,0.22);
  font-size: 9px;
  font-weight: 800;
  letter-spacing: -0.2px;
  transition: var(--transition);
}
  .nav-item.active .nav-icon { color: var(--accent-strong); background: var(--surf-white); border-color: var(--brd-white); }
.nav-icon-auto::before { content: 'AU'; }
.nav-icon-manual::before { content: 'MN'; }
.nav-icon-develop::before { content: 'DV'; }
.nav-icon-qrcode::before { content: 'QR'; }
.nav-icon-data::before { content: 'DB'; }
.nav-icon-mon::before { content: 'MO'; }
.nav-icon-DS::before { content: 'AI'; }
.nav-icon-grade::before { content: 'GR'; }
.nav-icon-remark::before { content: 'RM'; }
.nav-icon-audit::before { content: 'AD'; }
.nav-icon-task::before { content: 'TM'; }
.nav-icon-ncenter::before { content: 'NT'; }
.nav-icon-thist::before { content: 'TS'; }
.nav-icon-treq::before { content: 'TQ'; }
.nav-icon-notify::before { content: 'NS'; }
.nav-icon-mq::before { content: 'MQ'; }
.nav-icon-source::before { content: 'DS'; }
.nav-icon-py::before { content: 'PY'; }
.nav-icon-URLProc::before { content: 'UR'; }
.nav-icon-setting::before { content: 'ST'; }
.nav-label { overflow: hidden; text-overflow: ellipsis; }
.nav-badge {
  background: #ffffff;
  color: #c0564a;
  font-size: 9px;
  font-weight: 800;
  min-width: 18px;
  height: 18px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 5px;
  margin-left: auto;
  line-height: 1;
  box-shadow: 0 0 0 3px rgba(255,255,255,0.22);
}
  .nav-item-alert { color: #fff0e6; }
  .nav-item-alert.active { color: #ffffff; border-color: rgba(255,255,255,0.34); background: rgba(255,255,255,0.18); }
  .nav-item-alert.active::before { background: #e07a5f; box-shadow: 0 0 14px rgba(255,150,110,0.6); }

  .sidebar-stats { padding: 10px 14px 16px; }
  .stat-card {
    padding: 15px 16px 14px;
    border: 1px solid rgba(255, 255, 255, 0.20);
    border-radius: 15px;
    background: linear-gradient(135deg, rgba(255,255,255,0.18), rgba(255,255,255,0.06));
    box-shadow: inset 0 1px 0 rgba(255,255,255,0.22);
  }
.stat-card-topline { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
  .stat-label { font-size: 11px; color: rgba(255,255,255,0.74); font-weight: 500; }
  .stat-live { display: inline-flex; align-items: center; gap: 4px; color: #bfe6c3; font-size: 8px; font-weight: 800; letter-spacing: 1px; }
.stat-live i, .header-environment i { width: 5px; height: 5px; border-radius: 50%; background: currentColor; box-shadow: 0 0 8px currentColor; }
  .stat-value { font-size: 26px; font-weight: 700; color: #ffffff; line-height: 1.2; margin-top: 8px; letter-spacing: -0.8px; }
  .stat-unit { font-size: 10px; font-weight: 500; color: rgba(255,255,255,0.66); margin-left: 4px; letter-spacing: 0; }
  .stat-track { height: 2px; margin-top: 13px; background: rgba(255,255,255,0.20); overflow: hidden; border-radius: 2px; }
  .stat-track span { display: block; width: 62%; height: 100%; background: linear-gradient(90deg, #ffe0bd, #fff4e6); box-shadow: 0 0 8px rgba(255,220,180,0.7); }


  .sidebar-footer { padding: 16px 18px 18px; border-top: 1px solid rgba(255,255,255,0.18); background: rgba(120,45,18,0.20); }
  /* ... existing code ... */
.sidebar-user { display: flex; align-items: center; gap: 10px; margin-bottom: 15px; }
.user-avatar {
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  border-radius: 11px;
  background: linear-gradient(145deg, #fff6ee, #ffe3cf);
  border: 1px solid rgba(255,255,255,0.85);
  display: grid;
  place-items: center;
  color: var(--accent-strong);
  font-weight: 700;
  font-size: 12px;
  box-shadow: inset 0 1px 0 rgba(255,255,255,0.6);
}
  .user-info { overflow: hidden; flex: 1; }
  .user-name { font-size: 12px; font-weight: 600; color: #ffffff; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .user-role { font-size: 8px; color: rgba(255,255,255,0.60); letter-spacing: 1px; margin-top: 3px; }
  .user-presence { width: 7px; height: 7px; border-radius: 50%; background: #a9e0b4; box-shadow: 0 0 0 3px rgba(255,255,255,0.22); }
  .sidebar-actions { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .action-link { padding: 0; border: 0; background: none; font-size: 10px; color: rgba(255,255,255,0.70); cursor: pointer; transition: color var(--transition); }
  .action-link:hover { color: #ffffff; }
  .logout-link:hover { color: #ffd3c2; }

.main-content {
  flex: 1;
  min-width: 0;
  margin-left: var(--sidebar-width);
  transition: margin-left 240ms cubic-bezier(0.2, 0.8, 0.2, 1);
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}
.sidebar-collapsed ~ .main-content, .sidebar-collapsed + .main-content { margin-left: var(--sidebar-collapsed-width); }
  .main-header {
    min-height: 86px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 20px;
    padding: 15px 32px;
    background: rgba(251, 250, 245, 0.8);
    backdrop-filter: blur(22px) saturate(150%);
    -webkit-backdrop-filter: blur(22px) saturate(150%);
    border-bottom: 1px solid rgba(214, 204, 188, 0.75);
  box-shadow: inset 0 1px 0 rgba(255,255,255,0.8);
  position: sticky;
  top: 0;
  z-index: 50;
}
.header-left, .header-right { display: flex; align-items: center; gap: 14px; min-width: 0; }
.header-heading { display: flex; flex-direction: column; gap: 3px; }
  .header-eyebrow { color: #9a9388; font-size: 8px; font-weight: 800; letter-spacing: 1.7px; }
.header-title { font-size: 19px; line-height: 1.3; font-weight: 700; color: var(--text-primary); letter-spacing: -0.35px; }
.header-environment {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 10px;
  border: 1px solid #e0d9c9;
  border-radius: 8px;
  background: rgba(255,255,255,0.56);
  color: #7d7666;
  font-size: 8px;
  font-weight: 800;
  letter-spacing: 1px;
  white-space: nowrap;
}
  .header-environment i { color: #4a7c59; animation: status-pulse 2.4s ease-in-out infinite; }
  .header-badge { max-width: 460px; font-size: 11px; line-height: 1.5; color: #9e4438; background: var(--danger-soft); border: 1px solid #ecd2cb; padding: 7px 12px; border-radius: 9px; font-weight: 500; }
.mobile-menu-btn { display: none; width: 36px; height: 36px; color: var(--text-primary); background: var(--glass); border-color: var(--border-color); border-radius: 10px; }
.content-area {
  flex: 1;
  min-width: 0;
  padding: 28px 32px 40px;
  background:
    radial-gradient(circle at 100% 0%, rgba(96, 183, 168, 0.07), transparent 25%),
    linear-gradient(180deg, rgba(255,255,255,0.25), transparent 240px);
}

.login-overlay {
  position: relative;
  isolation: isolate;
  display: grid;
  place-items: center;
  min-height: 100vh;
  padding: 36px;
  overflow: hidden;
  background:
    radial-gradient(circle at 22% 12%, rgba(255, 236, 214, 0.9), transparent 46%),
    linear-gradient(165deg, #f7efe2 0%, #f0e3d0 55%, #e9d8c1 100%);
}
.login-grid {
  position: absolute;
  inset: 0;
  z-index: -2;
  opacity: 0.28;
  background-image: linear-gradient(rgba(168, 86, 56, 0.06) 1px, transparent 1px), linear-gradient(90deg, rgba(168, 86, 56, 0.06) 1px, transparent 1px);
  background-size: 48px 48px;
  mask-image: radial-gradient(circle at 45% 50%, black, transparent 72%);
}
.login-ambient { position: absolute; z-index: -1; border-radius: 50%; filter: blur(10px); pointer-events: none; }
.login-ambient-one { width: 620px; height: 620px; top: -300px; left: -180px; background: radial-gradient(circle, var(--accent-glow), transparent 68%); }
.login-ambient-two { width: 560px; height: 560px; right: -220px; bottom: -280px; background: radial-gradient(circle, var(--accent-glow), transparent 68%); }
.login-card {
  width: min(100%, 980px);
  min-height: 600px;
  display: grid;
  grid-template-columns: 1.08fr 0.92fr;
  overflow: hidden;
  border: 1px solid rgba(201, 106, 69, 0.20);
  border-radius: 28px;
  background: rgba(255, 253, 248, 0.78);
  backdrop-filter: blur(28px) saturate(130%);
  -webkit-backdrop-filter: blur(28px) saturate(130%);
  box-shadow: inset 0 1px 0 rgba(255,255,255,0.7), 0 40px 120px rgba(90, 55, 30, 0.22);
  animation: login-enter 650ms cubic-bezier(0.16, 1, 0.3, 1) both;
}
.login-brand { position: relative; display: flex; flex-direction: column; padding: 42px 44px 38px; color: var(--brand-fg); background: linear-gradient(152deg, var(--accent) 0%, var(--accent-strong) 100%); overflow: hidden; }
.login-brand::after {
  content: '';
  position: absolute;
  width: 360px;
  height: 360px;
  right: -180px;
  top: 100px;
  border: 1px solid var(--brand-ring);
  border-radius: 50%;
  box-shadow: 0 0 0 60px var(--brand-ring), 0 0 0 120px var(--brand-ring);
  pointer-events: none;
}
.login-brand-lockup { display: flex; align-items: center; gap: 11px; color: var(--brand-fg-dim); font-size: 12px; font-weight: 700; letter-spacing: 0.2px; }
.login-brand-mark { width: 36px; height: 36px; display: grid; place-items: center; color: var(--brand-fg); }
.login-brand-mark svg { width: 32px; height: 32px; }
.login-brand-copy { margin: auto 0; padding: 56px 0; position: relative; z-index: 1; }
.login-brand-kicker, .login-kicker { display: block; font-size: 9px; font-weight: 800; letter-spacing: 2.2px; }
.login-brand-kicker { color: var(--brand-fg-dim); margin-bottom: 20px; }
.login-brand-copy h2 { font-size: clamp(32px, 3.2vw, 44px); line-height: 1.3; letter-spacing: -1.5px; font-weight: 600; }
.login-brand-copy p { max-width: 360px; color: var(--brand-fg-dim); font-size: 13px; line-height: 1.9; margin-top: 22px; }
.login-brand-meta { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; position: relative; z-index: 1; }
.login-brand-meta > div { padding-top: 14px; border-top: 1px solid var(--brand-ring); }
.login-brand-meta span { color: var(--brand-fg-dim); font-size: 9px; font-weight: 700; }
.login-brand-meta p { color: var(--brand-fg); font-size: 10px; line-height: 1.6; margin-top: 6px; }
.login-brand-meta small { color: var(--brand-fg-dim); font-size: 7px; white-space: nowrap; }
.login-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 38px 44px 30px;
  color: var(--text-primary);
  background: rgba(255, 253, 248, 0.96);
  border-left: 1px solid rgba(255,255,255,0.5);
  box-shadow: inset 1px 0 0 rgba(255,255,255,0.42);
}
.login-logo { width: 72px; height: 42px; object-fit: contain; object-position: left center; margin-bottom: 28px; }
.login-heading { margin-bottom: 28px; }
.login-kicker { color: var(--accent); margin-bottom: 10px; }
.login-card h1 { font-size: 20px; line-height: 1.45; color: var(--text-primary); font-weight: 700; letter-spacing: -0.35px; }
.login-subtitle { font-size: 11px; color: var(--text-secondary); margin-top: 7px; }
.login-form { display: flex; flex-direction: column; gap: 17px; }
.login-field label { display: block; font-size: 10px; font-weight: 700; color: #6c665c; margin-bottom: 7px; letter-spacing: 0.5px; }
.login-input {
  width: 100%;
  height: 46px;
  padding: 0 14px;
  font-size: 13px;
  color: var(--text-primary);
  border: 1px solid #e6ddcb;
  border-radius: 11px;
  outline: none;
  transition: var(--transition);
  background: rgba(255,255,255,0.72);
  box-shadow: inset 0 1px 2px rgba(90,60,35,0.04);
}
.login-input::placeholder { color: #b3a892; }
.login-input:hover { border-color: #d8c9b0; }
.login-input:focus { border-color: var(--accent-light); background: #fff; box-shadow: 0 0 0 4px var(--accent-glow), inset 0 1px 0 #fff; }
.login-btn {
  width: 100%;
  height: 47px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background: linear-gradient(120deg, var(--accent), var(--accent-strong));
  color: var(--accent-text);
  border: 1px solid rgba(168, 86, 56, 0.55);
  padding: 0 18px;
  font-size: 13px;
  border-radius: 12px;
  cursor: pointer;
  font-weight: 600;
  transition: var(--transition);
  margin-top: 4px;
  box-shadow: inset 0 1px 0 rgba(255,255,255,0.22), 0 8px 20px var(--accent-glow);
}
.login-btn svg { width: 18px; height: 18px; transition: transform var(--transition); }
.login-btn:hover:not(:disabled) { transform: translateY(-1px); background: linear-gradient(120deg, var(--accent-strong), var(--accent-strong)); box-shadow: inset 0 1px 0 rgba(255,255,255,0.24), 0 12px 28px var(--accent-glow); }
.login-btn:hover:not(:disabled) svg { transform: translateX(3px); }
.login-btn:active:not(:disabled) { transform: translateY(0); }
.login-btn:disabled { opacity: 0.45; cursor: not-allowed; box-shadow: none; }
.login-error { color: #a84545; font-size: 11px; line-height: 1.6; background: var(--danger-soft); border: 1px solid #f1d5d2; padding: 9px 12px; border-radius: 9px; }
.login-footer { font-size: 8px; line-height: 1.6; color: #a89a86; margin-top: 28px; text-align: center; }

.gn-overlay, .alert-forced-overlay, .modal-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(4, 18, 18, 0.54);
  backdrop-filter: blur(12px) saturate(120%);
  -webkit-backdrop-filter: blur(12px) saturate(120%);
}
.gn-overlay { flex-direction: column; gap: 16px; overflow-y: auto; }
.gn-modal, .alert-forced-modal, .modal-box {
  position: relative;
  width: min(100%, 440px);
  padding: 28px;
  overflow: hidden;
  border: 1px solid rgba(255,255,255,0.78);
  border-radius: 22px;
  background: linear-gradient(145deg, rgba(255,255,255,0.94), rgba(244,250,248,0.86));
  backdrop-filter: blur(28px) saturate(150%);
  -webkit-backdrop-filter: blur(28px) saturate(150%);
  box-shadow: var(--glass-shadow), var(--shadow-lg);
  animation: modal-enter 260ms cubic-bezier(0.16, 1, 0.3, 1) both;
}
.gn-modal::before, .alert-forced-modal::before {
  content: '';
  position: absolute;
  inset: 0 0 auto;
  height: 2px;
  background: linear-gradient(90deg, transparent, var(--accent-light), transparent);
}
.gn-modal.gn-warn::before { background: linear-gradient(90deg, transparent, #dda047, transparent); }
.gn-modal.gn-emergency::before { background: linear-gradient(90deg, transparent, #df6969, transparent); }
.gn-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 15px; }
.gn-type-label { font-size: 9px; font-weight: 800; padding: 5px 9px; border-radius: 7px; letter-spacing: 0.8px; }
.gn-type-label.gn-info { background: var(--accent-soft); color: var(--accent-strong); }
.gn-type-label.gn-warn { background: var(--warning-soft); color: #9a641c; }
.gn-type-label.gn-emergency { background: var(--danger-soft); color: #b44444; }
.gn-close { width: 30px; height: 30px; display: grid; place-items: center; border: 1px solid var(--border-color); border-radius: 9px; background: rgba(255,255,255,0.5); color: var(--text-secondary); cursor: pointer; font-size: 18px; line-height: 1; transition: var(--transition); }
.gn-close:hover { color: var(--text-primary); background: #fff; transform: rotate(4deg); }
.gn-title { font-size: 18px; line-height: 1.5; font-weight: 700; margin-bottom: 8px; }
.gn-content { font-size: 13px; color: var(--text-secondary); line-height: 1.75; margin-bottom: 16px; white-space: pre-wrap; }
.gn-footer { display: flex; justify-content: space-between; gap: 16px; font-size: 10px; color: var(--text-tertiary); margin-bottom: 18px; padding-top: 14px; border-top: 1px solid var(--border-color); }
.gn-dismiss, .alert-forced-btn { width: 100%; min-height: 40px; border: 1px solid var(--border-color); border-radius: 11px; background: rgba(255,255,255,0.62); color: var(--text-primary); font-size: 12px; font-weight: 600; cursor: pointer; transition: var(--transition); }
.gn-dismiss:hover, .alert-forced-btn:hover { border-color: #b5d6ce; background: var(--accent-soft); color: var(--accent-strong); }
.alert-forced-overlay { overflow-y: auto; }
.alert-forced-modal { max-height: calc(100vh - 48px); max-height: calc(100dvh - 48px); overflow-y: auto; text-align: center; }
.alert-forced-icon { width: 58px; height: 58px; display: grid; place-items: center; margin: 0 auto 16px; border-radius: 18px; border: 1px solid #cde7df; background: linear-gradient(145deg, #f3fcf8, #ddf2eb); color: var(--accent); font-size: 8px; font-weight: 800; letter-spacing: 1px; box-shadow: inset 0 1px 0 #fff; }
.alert-forced-kicker { color: var(--accent); font-size: 8px; font-weight: 800; letter-spacing: 1.8px; }
.alert-forced-title { margin-top: 8px; font-size: 20px; line-height: 1.5; }
.alert-forced-content { color: var(--text-secondary); font-size: 13px; line-height: 1.8; margin: 12px 0 22px; white-space: pre-wrap; }
.alert-forced-btn { background: var(--accent); color: var(--accent-text); border-color: var(--accent-strong); }
.alert-forced-btn:hover { background: var(--accent-strong); color: var(--accent-text); }

.error-msg, .duplicate-tip {
  padding: 11px 14px;
  border-radius: 11px;
  margin-bottom: 14px;
  font-size: 12px;
  line-height: 1.6;
  font-weight: 500;
}
.error-msg { color: #a94444; background: var(--danger-soft); border: 1px solid #f1d3d0; }
.duplicate-tip { color: #91611c; background: var(--warning-soft); border: 1px solid #efdfbd; }
.loading { color: var(--text-secondary); font-size: 12px; padding: 14px 0; }

.btn-refresh, .btn-today-count, .btn-event, .btn-frozen, .btn-save, .btn-export-exec,
.btn-timer, .btn-timer-cancel, .btn-modal, .btn-cancel {
  min-height: 38px;
  border: 1px solid transparent;
  border-radius: 10px;
  padding: 9px 18px;
  font-size: 12px;
  line-height: 1.4;
  font-weight: 600;
  cursor: pointer;
  transition: var(--transition);
}
.btn-refresh, .btn-today-count {
  color: #fff;
  background: linear-gradient(125deg, #0d8377, #129888);
  border-color: #0b766c;
  box-shadow: inset 0 1px 0 rgba(255,255,255,0.2), 0 6px 18px rgba(15,143,131,0.16);
}
.btn-event, .btn-export-exec { color: #fff; background: #246e82; border-color: #1b6274; box-shadow: inset 0 1px 0 rgba(255,255,255,0.18), 0 6px 18px rgba(36,110,130,0.14); }
.btn-frozen { color: #276b83; background: #eaf5f8; border-color: #cce3ea; margin-top: 10px; }
.btn-save, .btn-retest { color: #fff; background: #198664; border-color: #147556; box-shadow: inset 0 1px 0 rgba(255,255,255,0.18), 0 6px 18px rgba(25,134,100,0.14); }
.btn-timer { color: #8c5c17; background: var(--warning-soft); border-color: #eddbb7; }
.btn-timer-cancel { color: #a94b4b; background: var(--danger-soft); border-color: #efd2cf; }
.btn-cancel, .btn-modal { color: var(--text-secondary); background: rgba(255,255,255,0.7); border-color: var(--border-color); }
.btn-refresh:hover:not(:disabled), .btn-today-count:hover:not(:disabled), .btn-event:hover:not(:disabled),
.btn-frozen:hover:not(:disabled), .btn-save:hover:not(:disabled), .btn-export-exec:hover:not(:disabled),
.btn-timer:hover:not(:disabled), .btn-timer-cancel:hover:not(:disabled), .btn-modal:hover:not(:disabled), .btn-cancel:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.025);
  box-shadow: var(--shadow-md);
}
button:disabled, .btn-refresh:disabled, .btn-event:disabled, .btn-save:disabled, .btn-modal:disabled { opacity: 0.48; cursor: not-allowed; box-shadow: none; }

.timer-section { margin-bottom: 14px; }
.timer-row { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; }
.timer-label { font-size: 12px; font-weight: 600; color: var(--text-secondary); white-space: nowrap; }
.timer-input, .input-group input, .form-group input, .form-group textarea, .form-group select {
  color: var(--text-primary);
  border: 1px solid var(--border-color);
  border-radius: 10px;
  outline: none;
  transition: var(--transition);
  background: rgba(255,255,255,0.72);
  box-shadow: inset 0 1px 2px rgba(15,45,42,0.025);
}
.timer-input { width: 80px; min-height: 38px; padding: 8px 10px; font-size: 12px; text-align: center; }
.timer-input:focus, .input-group input:focus, .form-group input:focus, .form-group textarea:focus, .form-group select:focus { border-color: var(--accent-light); background: #fff; box-shadow: 0 0 0 3px var(--accent-glow); }
.timer-status { margin-top: 8px; font-size: 11px; color: var(--accent); font-weight: 600; }

.info-section, .form-section {
  background: rgba(255,255,255,0.78);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm), inset 0 1px 0 rgba(255,255,255,0.9);
}
.info-section { padding: 18px 20px; margin-bottom: 16px; }
.info-item { margin-bottom: 12px; word-break: break-word; }
.info-item:last-child { margin-bottom: 0; }
.info-label, .form-group label { display: block; font-weight: 600; color: var(--text-secondary); font-size: 10px; letter-spacing: 0.4px; margin-bottom: 6px; }
.info-value { color: var(--text-primary); font-size: 13px; line-height: 1.7; }
.input-group { display: flex; gap: 10px; margin-bottom: 20px; }
.input-group input { flex: 1; min-width: 0; min-height: 42px; padding: 10px 13px; font-size: 13px; }
.preview-url { background: var(--accent-soft); border: 1px solid #d2eae3; border-radius: 12px; padding: 11px 14px; margin-bottom: 16px; font-size: 12px; line-height: 1.7; color: var(--text-secondary); word-break: break-all; }
.preview-url strong { color: var(--accent-strong); }
.qrcode-container { display: flex; justify-content: center; margin-bottom: 20px; }
.qrcode-container canvas { display: block; padding: 10px; background: #fff; border: 1px solid var(--border-color); border-radius: 14px; box-shadow: var(--shadow-md); }

.event-result, .frozen-result, .save-success, .event-compare {
  border-radius: 12px;
  font-size: 12px;
  line-height: 1.7;
}
.event-result { text-align: left; background: var(--success-soft); padding: 16px 18px; margin-top: 14px; border: 1px solid #cde8da; }
.event-result.no-event { background: var(--success-soft); border-color: #cde8da; }
.event-result .event-label { font-weight: 600; color: var(--text-secondary); font-size: 9px; letter-spacing: 0.6px; margin-bottom: 4px; }
.event-result .event-value { color: var(--text-primary); font-size: 13px; }
.event-result .event-value.highlight { color: var(--accent-strong); font-weight: 700; font-size: 22px; }
.event-compare { background: rgba(247,250,249,0.8); border: 1px solid var(--border-color); padding: 10px 13px; margin-top: 10px; color: var(--text-secondary); }
.event-compare .diff { color: var(--accent-strong); font-weight: 700; }
.attribution-tags { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 11px; }
.attr-tag { display: inline-flex; align-items: center; min-height: 24px; padding: 3px 9px; border-radius: 7px; font-size: 10px; font-weight: 700; color: #fff; }
.attr-tag.appflyer { background: #25896b; }
.attr-tag.adjust { background: #b57b2b; }
.attr-tag.singular { background: #367caa; }
.attr-tag.tenjin { background: #6978a8; }
.no-attribution { color: #a05e20; font-weight: 600; font-size: 11px; margin-top: 10px; background: var(--warning-soft); border: 1px solid #efdcbb; padding: 6px 10px; border-radius: 8px; display: inline-block; }
.frozen-result { background: var(--info-soft); padding: 14px 16px; margin-top: 10px; border: 1px solid #cee3eb; }
.frozen-result .frozen-label { font-weight: 600; color: var(--info); font-size: 9px; letter-spacing: 0.6px; margin-bottom: 3px; }
.save-success { background: var(--success-soft); padding: 10px 13px; margin-top: 10px; color: #176e52; border: 1px solid #cde8da; }
.form-section { padding: 22px; margin-top: 18px; }
.form-section h4 { font-size: 15px; color: var(--text-primary); margin-bottom: 18px; font-weight: 700; }
.form-group { margin-bottom: 15px; }
.form-group input, .form-group textarea, .form-group select { width: 100%; min-height: 40px; padding: 9px 12px; font-size: 12px; }
.form-group textarea { resize: vertical; min-height: 76px; line-height: 1.7; }

.export-header { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin-bottom: 16px; }
.export-count { font-size: 12px; color: var(--text-secondary); font-weight: 500; }
.export-count span { color: var(--accent); font-size: 20px; font-weight: 700; }
.export-table-wrapper { overflow-x: auto; margin-bottom: 20px; border-radius: var(--radius); border: 1px solid var(--border-color); }
.export-table { width: 100%; border-collapse: collapse; font-size: 11px; text-align: left; min-width: 700px; }
.export-table th { background: #f3f8f6; color: var(--text-secondary); padding: 11px 13px; white-space: nowrap; font-size: 10px; font-weight: 700; border-bottom: 1px solid var(--border-color); }
.export-table td { padding: 11px 13px; border-bottom: 1px solid #edf2f0; color: var(--text-primary); max-width: 160px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.export-table tr:hover td { background: #f7fbf9; }
.export-table tr:last-child td { border-bottom: none; }
.export-empty { text-align: center; padding: 50px 20px; color: var(--text-tertiary); font-size: 13px; }
.export-empty .empty-icon { font-size: 36px; margin-bottom: 12px; }
.export-result-box { border-radius: 12px; padding: 13px 16px; margin-top: 16px; font-size: 12px; line-height: 1.7; }
.export-result-box.success { color: #176e52; background: var(--success-soft); border: 1px solid #cde8da; }
.export-result-box.fail { color: #a94444; background: var(--danger-soft); border: 1px solid #f1d3d0; }

.modal-overlay { z-index: 1000; }
.modal-box { min-width: 0; text-align: center; }
.modal-title { font-size: 18px; font-weight: 700; margin-bottom: 10px; color: var(--text-primary); }
.modal-desc { font-size: 12px; line-height: 1.7; color: var(--text-secondary); margin-bottom: 22px; }
.modal-actions { display: flex; flex-direction: column; gap: 9px; }
.floating-text { padding-bottom: 17px; }

@keyframes login-enter { from { opacity: 0; transform: translateY(18px) scale(0.985); } to { opacity: 1; transform: translateY(0) scale(1); } }
@keyframes modal-enter { from { opacity: 0; transform: translateY(12px) scale(0.975); } to { opacity: 1; transform: translateY(0) scale(1); } }
@keyframes status-pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.4; } }

@media (max-width: 980px) {
  .login-card { grid-template-columns: 0.9fr 1.1fr; }
  .login-brand { padding-inline: 30px; }
  .login-panel { padding-inline: 32px; }
  .login-brand-meta { grid-template-columns: 1fr; gap: 8px; }
  .login-brand-meta > div { display: flex; align-items: center; gap: 10px; padding-top: 8px; }
  .login-brand-meta p { margin-top: 0; }
  .login-brand-meta small { display: none; }
  .header-environment { display: none; }
}

@media (max-width: 820px) {
  .sidebar { width: min(286px, 84vw); transform: translateX(-102%); box-shadow: 24px 0 70px rgba(0,0,0,0.32); }
  .sidebar-collapsed { width: min(286px, 84vw); transform: translateX(0); }
  .sidebar-collapsed .sidebar-header { justify-content: space-between; padding-inline: 20px 16px; }
  .sidebar-collapsed .sidebar-logo { display: flex; }
  .sidebar-collapsed .nav-label, .sidebar-collapsed .sidebar-stats, .sidebar-collapsed .sidebar-footer, .sidebar-collapsed .nav-eyebrow { display: initial; }
  .sidebar-collapsed .sidebar-footer { display: block; }
  .sidebar-collapsed .sidebar-stats { display: block; }
  .sidebar-collapsed .nav-item { justify-content: flex-start; padding-inline: 12px; }
  .main-content, .sidebar-collapsed ~ .main-content, .sidebar-collapsed + .main-content { margin-left: 0; }
  .mobile-menu-btn { display: grid; }
  .main-header { min-height: 74px; padding: 12px 18px; }
  .content-area { padding: 22px 18px 32px; }
  .login-overlay { padding: 22px; }
  .login-card { width: min(100%, 520px); min-height: 0; grid-template-columns: 1fr; }
  .login-brand { display: none; }
  .login-panel { padding: 36px; border-left: 0; }
}

@media (max-width: 520px) {
  .main-header { gap: 10px; padding-inline: 14px; }
  .header-title { font-size: 16px; }
  .header-eyebrow { font-size: 7px; letter-spacing: 1.2px; }
  .header-badge { max-width: 160px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .content-area { padding: 18px 12px 28px; }
  .login-overlay { padding: 14px; }
  .login-card { border-radius: 22px; }
  .login-panel { padding: 30px 24px 24px; }
  .login-logo { margin-bottom: 22px; }
  .login-heading { margin-bottom: 24px; }
  .login-card h1 { font-size: 18px; }
  .gn-overlay, .alert-forced-overlay, .modal-overlay { padding: 14px; }
  .gn-modal, .alert-forced-modal, .modal-box { padding: 22px; border-radius: 18px; }
  .gn-footer { flex-direction: column; gap: 5px; }
  .input-group { flex-direction: column; }
}

@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after { scroll-behavior: auto !important; animation-duration: 0.01ms !important; animation-iteration-count: 1 !important; transition-duration: 0.01ms !important; }
}
</style>

