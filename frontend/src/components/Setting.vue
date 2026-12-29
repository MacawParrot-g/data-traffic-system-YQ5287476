<template>
  <div class="setting-page">
    <section class="setting-hero">
      <span class="setting-eyebrow">PREFERENCES</span>
      <h2 class="setting-title">系统设置</h2>
      <p class="setting-sub">
        集中管理测试自动化行为、界面主题与登录令牌策略。测试设置与主题仅作用于当前浏览器；
        登录令牌策略与令牌列表由服务端（Redis）统一维护，跨设备生效。
      </p>
      <div class="setting-tabs" role="tablist" aria-label="设置分类">
        <button
          v-for="tab in settingTabs"
          :key="tab.key"
          type="button"
          role="tab"
          class="setting-tab"
          :class="{ active: activeTab === tab.key }"
          :aria-selected="activeTab === tab.key"
          @click="activeTab = tab.key"
        >
          <span class="setting-tab-eyebrow">{{ tab.en }}</span>
          <span class="setting-tab-label">{{ tab.label }}</span>
        </button>
      </div>
    </section>

    <!-- ==================== 测试设置 ==================== -->
    <div v-show="activeTab === 'test'" class="setting-panel">
      <section class="auto-flow-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">AUTOMATION</span>
          <h3 class="auto-flow-title">冻结后自动化</h3>
          <p class="auto-flow-desc">
            开启后，在自动模式中冻结应用成功（应用状态变为「已冻结」）时，系统将自动完成后续两步操作：
          </p>
          <ol class="auto-flow-steps">
            <li><strong>自动评级</strong>：若该应用尚无评级、或现有评级为 A / B / C，则统一设为 <strong>D</strong>，并把「测试要求」填写为本次的冻结理由；若已是 D 则跳过。</li>
            <li><strong>自动入库</strong>：异常类型优先匹配冻结理由（若该理由在「异常类型」列表内则直接选用，否则归为「其他」），随后提交入库。</li>
          </ol>
          <p class="auto-flow-hint">关闭时保持原有手动操作流程不变。该开关保存在本地浏览器（localStorage），仅影响当前浏览器。</p>
        </div>
        <label class="auto-flow-toggle">
          <input type="checkbox" :checked="autoFlowEnabled" @change="setAutoFlow($event.target.checked)" />
          <span class="toggle-track"><i></i></span>
          <span class="toggle-label">{{ autoFlowEnabled ? '已开启' : '已关闭' }}</span>
        </label>
      </section>

      <section class="auto-flow-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">POLLING</span>
          <h3 class="auto-flow-title">轮询自动入库</h3>
          <p class="auto-flow-desc">
            开启后，自动模式中的「定时查询」将升级为「轮询查询」：按下方设定的间隔秒数自动查询事件，直到命中事件或达到最大次数为止。
          </p>
          <ol class="auto-flow-steps">
            <li>命中事件 → 若该应用已有非 D 评级，自动入库；否则弹出评级窗，用户提交评级后自动入库。</li>
            <li>入库成功后延迟 1 秒自动刷新下一条任务，并终止本轮轮询。</li>
            <li>提前命中事件即停止；否则按上方设定间隔反复查询，直至达到最大轮询次数自动停止。</li>
          </ol>
          <div class="poll-config">
            <label class="poll-field">
              <span class="poll-field-label">间隔（秒）</span>
              <input class="poll-field-input" type="number" min="5" max="3600"
                     :value="autoPollInterval"
                     :disabled="!autoPollEnabled"
                     @change="setAutoPollInterval($event.target.value)" />
            </label>
            <label class="poll-field">
              <span class="poll-field-label">最多轮询次数</span>
              <input class="poll-field-input" type="number" min="1" max="200"
                     :value="autoPollMaxCount"
                     :disabled="!autoPollEnabled"
                     @change="setAutoPollMaxCount($event.target.value)" />
            </label>
          </div>
          <p class="auto-flow-hint">配置同时同步到自动模式的轮询面板；关闭时 AutoMode 保留原有的「一次性倒计时查询」交互。</p>
        </div>
        <label class="auto-flow-toggle">
          <input type="checkbox" :checked="autoPollEnabled" @change="setAutoPollEnabled($event.target.checked)" />
          <span class="toggle-track"><i></i></span>
          <span class="toggle-label">{{ autoPollEnabled ? '已开启' : '已关闭' }}</span>
        </label>
      </section>

      <section class="auto-flow-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">DEDUPE</span>
          <h3 class="auto-flow-title">入库前重复应用检测</h3>
          <p class="auto-flow-desc">
            开启后，在<strong>自动模式</strong>处理刚拉取到的任务前，系统会先比对「测试历史」，若该应用（Bundle ID）此前已被你测过，将弹出提示窗并给出三个选项，避免重复劳动：
          </p>
          <ol class="auto-flow-steps">
            <li><strong>重新测试</strong>：忽略重复提示，保留当前任务按正常流程继续测试、入库。</li>
            <li><strong>刷掉</strong>：不入库（无需密码），直接拉取下一条任务。</li>
            <li><strong>冻结不入库</strong>：需填写冻结理由，系统冻结该应用并评级 D，随后刷新下一条，但<strong>跳过数据入库</strong>。</li>
          </ol>
          <p class="auto-flow-hint">提示窗会显示距上次测试的时间间隔（依据 applyTime / 写入时间）。仅影响自动模式；关闭时保持原有流程。</p>
        </div>
        <label class="auto-flow-toggle">
          <input type="checkbox" :checked="dedupEnabled" @change="setDedupEnabled($event.target.checked)" />
          <span class="toggle-track"><i></i></span>
          <span class="toggle-label">{{ dedupEnabled ? '已开启' : '已关闭' }}</span>
        </label>
      </section>

      <section class="auto-flow-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">AUTO-SUPPLY</span>
          <h3 class="auto-flow-title">自动停止二次下发</h3>
          <p class="auto-flow-desc">
            开启后，在<strong>自动模式</strong>的自动化入库链中，若检测到应用<strong>版本不一致</strong>（current 与 check 版本不同），系统会先自动执行一次「停止二次下发」：
          </p>
          <ol class="auto-flow-steps">
            <li>停止成功 → 继续正常入库流程。</li>
            <li>停止失败或数据缺失 → <strong>中止本次自动入库</strong>并给出错误提示，避免把有问题的数据写进去。</li>
          </ol>
          <p class="auto-flow-hint">默认开启，仅作用于自动化链路（silent 入库），手动入库仍需你自行点击「停止二次下发」按钮。</p>
        </div>
        <label class="auto-flow-toggle">
          <input type="checkbox" :checked="autoStopDelivery" @change="setAutoStopDelivery($event.target.checked)" />
          <span class="toggle-track"><i></i></span>
          <span class="toggle-label">{{ autoStopDelivery ? '已开启' : '已关闭' }}</span>
        </label>
      </section>

      <section class="auto-flow-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">HISTORY-TTL</span>
          <h3 class="auto-flow-title">测试历史有效期</h3>
          <p class="auto-flow-desc">
            每条测试历史记录都会带上一个独立的存活时间（TTL），到期自动焚毁。这里设置的是<strong>新写入记录</strong>的默认有效期，允许 <strong>10 分钟 ~ 30 天</strong>。
          </p>
          <div class="poll-config">
            <label class="poll-field">
              <span class="poll-field-label">有效期（分钟）</span>
              <input class="poll-field-input" type="number" :min="minMinutes" :max="maxMinutes" v-model.number="ttlInputMinutes" />
            </label>
            <button class="poll-apply-btn" @click="applyTtl">应用</button>
          </div>
          <p class="auto-flow-hint">当前默认 <strong>{{ ttlHint }}</strong>。每人最多保留 200 条，超出时自动焚毁最早的（FIFO）。</p>
        </div>
      </section>
    </div>

    <!-- ==================== 主题设置 ==================== -->
    <div v-show="activeTab === 'theme'" class="setting-panel">
      <section class="auto-flow-card theme-intro-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">APPEARANCE</span>
          <h3 class="auto-flow-title">界面主题</h3>
          <p class="auto-flow-desc">
            主题选择保存在本地浏览器（localStorage），登录后默认使用「经典」主题；如需更换请在此手动切换。
            四种归因（appflyer 绿 / adjust 黄 / singular 蓝 / tenjin 紫）在所有主题下颜色保持不变。
          </p>
        </div>
      </section>

      <section class="theme-grid">
        <button
          v-for="t in themes"
          :key="t"
          type="button"
          class="theme-card"
          :class="{ active: currentTheme === t }"
          @click="setTheme(t)"
        >
          <div class="theme-preview" :class="'preview-' + t" aria-hidden="true">
            <div class="pv-nav">
              <span class="pv-dot"></span><span class="pv-dot"></span><span class="pv-dot"></span>
            </div>
            <div class="pv-body">
              <div class="pv-card pv-card-lg"></div>
              <div class="pv-card pv-card-sm"></div>
              <div class="pv-attr-row">
                <span class="pv-attr pv-appflyer"></span>
                <span class="pv-attr pv-adjust"></span>
                <span class="pv-attr pv-singular"></span>
                <span class="pv-attr pv-tenjin"></span>
              </div>
            </div>
          </div>
          <div class="theme-meta">
            <div class="theme-name">
              <span>{{ meta[t].name }}</span>
              <span v-if="currentTheme === t" class="theme-badge">当前使用</span>
            </div>
            <div class="theme-desc">{{ meta[t].desc }}</div>
          </div>
        </button>
      </section>

      <section class="setting-note">
        <div class="note-icon">i</div>
        <div>
          <strong>关于主题</strong>
          <p>主题仅影响界面配色与质感，不会改变任何业务数据、归因判定或权限。切换即时生效，刷新后依旧保持。</p>
        </div>
      </section>
    </div>

    <!-- ==================== 登录设置 ==================== -->
    <div v-show="activeTab === 'login'" class="setting-panel">
      <section class="login-policy-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow">LOGIN TOKEN</span>
          <h3 class="auto-flow-title">登录令牌策略</h3>
          <p class="auto-flow-desc">
            登录后服务端会签发一个 HttpOnly 的登录令牌（默认有效期 <strong>7 天</strong>，可在此修改）。
            只要你在某个自然日内使用过本系统，系统会自动为当前令牌续期一次，把有效期重置为该令牌自身的 TTL —— 持续使用就不会被顶下线。
          </p>
          <ol class="auto-flow-steps">
            <li><strong>独立心跳保活</strong>：前端每个自然日最多调用一次轻量保活接口，不绑定任何业务请求，避免给后端和 Redis 增加额外写入压力。</li>
            <li><strong>服务端幂等闸门</strong>：Redis SETNX 保证同一令牌同一自然日只真正续期一次，多标签页并发调用也不会重复写入。</li>
            <li><strong>滑动过期</strong>：续期时同步刷新 HttpOnly Cookie 的 Max-Age 与 Redis TTL，只延长、不缩短。</li>
          </ol>
        </div>

        <div class="login-stats">
          <div class="login-stat">
            <span>默认 TTL</span>
            <strong>{{ formatDuration(defaultTtlSeconds) }}</strong>
          </div>
          <div class="login-stat">
            <span>有效登录令牌</span>
            <strong>{{ tokenCount }} / {{ maxTokens }}</strong>
          </div>
          <div class="login-stat">
            <span>今日保活状态</span>
            <strong>{{ todayKeepAliveText }}</strong>
          </div>
        </div>

        <div class="ttl-config">
          <label class="poll-field">
            <span class="poll-field-label">默认登录令牌 TTL（天）</span>
            <input
              class="poll-field-input"
              type="number"
              :min="minTtlDays"
              :max="maxTtlDays"
              step="1"
              v-model.number="defaultTtlDays"
              :disabled="savingDefault || loginLoading"
              @keyup.enter="applyDefaultTtl"
            />
          </label>
          <button class="poll-apply-btn" :disabled="savingDefault || loginLoading" @click="applyDefaultTtl">
            {{ savingDefault ? '保存中...' : '应用' }}
          </button>
          <span class="ttl-hint">范围 {{ minTtlDays }} ~ {{ maxTtlDays }} 天；调大立即生效，调小不会缩短现有令牌，新登录与下一次保活按新值生效。</span>
        </div>
        <p v-if="defaultMsg.text" class="inline-msg" :class="defaultMsg.ok ? 'ok' : 'err'">{{ defaultMsg.text }}</p>
      </section>

      <section class="token-card">
        <div class="token-card-head">
          <div class="auto-flow-head">
            <span class="setting-eyebrow">ACTIVE TOKENS</span>
            <h3 class="auto-flow-title">我的登录令牌 <span class="token-count">{{ tokenCount }}/{{ maxTokens }}</span></h3>
            <p class="auto-flow-desc">
              当前账号：<strong>{{ accountName || '—' }}</strong>。最多保留 {{ maxTokens }} 个登录令牌，超过上限时自动淘汰最早签发的令牌并使其立即失效。
              可在这里查看每个令牌的 TTL / 剩余有效期，并单独为其设置不同的 TTL。
            </p>
          </div>
          <button class="ghost-btn" type="button" :disabled="loginLoading" @click="loadTokenSettings()">
            {{ loginLoading ? '刷新中...' : '刷新列表' }}
          </button>
        </div>

        <div v-if="loginErrorMsg" class="login-load-error">
          <span>{{ loginErrorMsg }}</span>
          <button class="ghost-btn" type="button" @click="loadTokenSettings()">重试</button>
        </div>

        <div v-else-if="loginLoading && !tokens.length" class="token-empty">正在加载登录令牌...</div>

        <div v-else-if="!tokens.length" class="token-empty">暂无有效的登录令牌</div>

        <div v-else class="token-list">
          <article v-for="(t, idx) in tokens" :key="t.jti" class="token-item" :class="{ current: t.current }">
            <header class="token-item-head">
              <div class="token-id">
                <span class="token-index">#{{ idx + 1 }}</span>
                <code class="token-jti" :title="'令牌标识：' + t.jti">{{ t.jti }}</code>
                <span v-if="t.current" class="token-badge">当前设备</span>
                <span class="token-badge subtle" :class="{ custom: t.customTtl }">{{ t.customTtl ? '自定义 TTL' : '默认 TTL' }}</span>
              </div>
              <div class="token-expire">
                剩余 <strong>{{ formatDuration(t.remainingSeconds) }}</strong>
                <span class="token-expire-at">（{{ t.expiresTime || '—' }} 到期）</span>
              </div>
            </header>

            <div class="token-progress" aria-hidden="true">
              <span :class="{ low: remainingPercent(t) <= 20 }" :style="{ width: remainingPercent(t) + '%' }"></span>
            </div>

            <div class="token-meta">
              <div class="token-meta-item">
                <span>登录时间</span>
                <strong>{{ t.createdTime || '—' }}</strong>
              </div>
              <div class="token-meta-item">
                <span>最近续期</span>
                <strong>{{ t.lastRenewTime || '—' }}</strong>
              </div>
              <div class="token-meta-item">
                <span>保活次数</span>
                <strong>{{ t.keepAliveCount }} 次<em v-if="t.renewedToday"> · 今日已续期</em></strong>
              </div>
              <div class="token-meta-item">
                <span>登录 IP</span>
                <strong>{{ t.loginIp || '未知' }}</strong>
              </div>
              <div class="token-meta-item wide">
                <span>登录设备</span>
                <strong :title="t.userAgent">{{ t.userAgent || '未知设备' }}</strong>
              </div>
            </div>

            <footer class="token-item-foot">
              <div class="token-ttl-now">
                令牌 TTL：<strong>{{ formatDuration(t.ttlSeconds) }}</strong>
                <span class="ttl-source">{{ t.customTtl ? '（已单独设置）' : '（跟随默认 ' + formatDuration(defaultTtlSeconds) + '）' }}</span>
              </div>
              <div class="token-ttl-edit">
                <label class="poll-field">
                  <span class="poll-field-label">单独设置 TTL（天）</span>
                  <input
                    class="poll-field-input"
                    type="number"
                    :min="minTtlDays"
                    :max="maxTtlDays"
                    step="1"
                    v-model.number="tokenTtlInput[t.jti]"
                    :disabled="!!tokenSaving[t.jti]"
                    @keyup.enter="applyTokenTtl(t)"
                  />
                </label>
                <button class="poll-apply-btn" type="button" :disabled="!!tokenSaving[t.jti]" @click="applyTokenTtl(t)">
                  {{ tokenSaving[t.jti] ? '保存中...' : '应用' }}
                </button>
              </div>
            </footer>
            <p v-if="tokenMsg[t.jti] && tokenMsg[t.jti].text" class="inline-msg" :class="tokenMsg[t.jti].ok ? 'ok' : 'err'">
              {{ tokenMsg[t.jti].text }}
            </p>
          </article>
        </div>
      </section>

      <section class="login-policy-card danger-card">
        <div class="auto-flow-head">
          <span class="setting-eyebrow danger-eyebrow">DANGER ZONE</span>
          <h3 class="auto-flow-title">清空所有登录令牌</h3>
          <p class="auto-flow-desc">
            立即吊销当前账号名下的全部 <strong>{{ tokenCount }}</strong> 个登录令牌（包括当前设备），所有已登录的浏览器都会被踢下线。
            <strong>清除后需要重新登录</strong>，此操作不可撤销。
          </p>
        </div>
        <button class="danger-btn" type="button" :disabled="loginLoading || clearing" @click="openClearConfirm">
          清空所有登录令牌
        </button>
      </section>
    </div>

    <!-- 清空令牌确认弹窗 -->
    <Teleport to="body">
      <div v-if="showClearConfirm" class="clear-overlay" @click.self="closeClearConfirm">
        <div class="clear-box" role="dialog" aria-modal="true" aria-labelledby="clear-token-title">
          <div class="clear-icon" aria-hidden="true">!</div>
          <h3 id="clear-token-title" class="clear-title">确认清空所有登录令牌？</h3>
          <p class="clear-desc">
            将立即清除你（<strong>{{ accountName || '当前账号' }}</strong>）名下的
            <strong>{{ tokenCount }}</strong> 个登录令牌，包括你正在使用的当前设备。
            <strong>清除后需要重新登录</strong>，且已清除的令牌无法恢复。
          </p>
          <p v-if="clearError" class="inline-msg err">{{ clearError }}</p>
          <div class="clear-actions">
            <button class="ghost-btn" type="button" :disabled="clearing" @click="closeClearConfirm">取消</button>
            <button class="danger-btn" type="button" :disabled="clearing" @click="confirmClearAll">
              {{ clearing ? '清除中...' : '确认清空并退出登录' }}
            </button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted, onActivated, onUnmounted } from 'vue'
import { useTheme } from '../composables/useTheme.js'
import { useAutoFlow } from '../composables/useAutoFlow.js'
import { useAutoPoll } from '../composables/useAutoPoll.js'
import { useDedup } from '../composables/useDedup.js'
import { useAutoStopDelivery } from '../composables/useAutoStopDelivery.js'
import { useTestHistoryPref, MIN_TTL, MAX_TTL } from '../composables/useTestHistoryPref.js'
import { fetchTokenSettings, updateDefaultTokenTtl, updateTokenTtl, clearAllLoginTokens } from '../api/index.js'

const emit = defineEmits(['session-cleared'])

// ===== 三个设置板块 =====
const settingTabs = [
  { key: 'test', label: '测试设置', en: 'TEST AUTOMATION' },
  { key: 'theme', label: '主题设置', en: 'APPEARANCE' },
  { key: 'login', label: '登录设置', en: 'LOGIN & TOKENS' }
]
const activeTab = ref('test')

// ===== 主题设置 =====
const { currentTheme, themes, meta, setTheme } = useTheme()

// ===== 测试设置 =====
const { autoFlowEnabled, setAutoFlow } = useAutoFlow()
const {
  autoPollEnabled, autoPollInterval, autoPollMaxCount,
  setAutoPollEnabled, setAutoPollInterval, setAutoPollMaxCount
} = useAutoPoll()
const { dedupEnabled, setDedupEnabled } = useDedup()
const { autoStopDelivery, setAutoStopDelivery } = useAutoStopDelivery()
const { testHistoryTtl, setTestHistoryTtl } = useTestHistoryPref()

const minMinutes = Math.round(MIN_TTL / 60)
const maxMinutes = Math.round(MAX_TTL / 60)
const ttlInputMinutes = ref(Math.round(testHistoryTtl.value / 60))
function applyTtl() {
  let m = Number(ttlInputMinutes.value)
  if (isNaN(m) || m < minMinutes) m = minMinutes
  if (m > maxMinutes) m = maxMinutes
  ttlInputMinutes.value = m
  setTestHistoryTtl(m * 60)
}
const ttlHint = computed(() => {
  const s = Number(testHistoryTtl.value) || 0
  if (s < 60) return s + ' 秒'
  const min = Math.floor(s / 60)
  if (min < 60) return min + ' 分钟'
  const h = Math.floor(min / 60)
  if (h < 24) {
    const mm = min % 60
    return h + ' 小时' + (mm ? ' ' + mm + ' 分' : '')
  }
  const d = Math.floor(h / 24)
  const hh = h % 24
  return d + ' 天' + (hh ? ' ' + hh + ' 小时' : '')
})

// ===== 登录设置（登录令牌） =====
const DEFAULT_TTL_DAYS = 7
const SECONDS_PER_DAY = 24 * 60 * 60
const MIN_TTL_DAYS = 1
const MAX_TTL_DAYS = 90

const accountName = ref(localStorage.getItem('userName') || '')
const loginLoading = ref(false)
const loginErrorMsg = ref('')
const tokens = ref([])
const tokenCount = ref(0)
const maxTokens = ref(5)
const defaultTtlSeconds = ref(DEFAULT_TTL_DAYS * SECONDS_PER_DAY)
const defaultTtlDays = ref(DEFAULT_TTL_DAYS)
const minTtlDays = ref(MIN_TTL_DAYS)
const maxTtlDays = ref(MAX_TTL_DAYS)
const savingDefault = ref(false)
const defaultMsg = reactive({ text: '', ok: true })
const tokenTtlInput = reactive({})
const tokenSaving = reactive({})
const tokenMsg = reactive({})
const showClearConfirm = ref(false)
const clearing = ref(false)
const clearError = ref('')

const currentToken = computed(() => tokens.value.find(t => t.current) || null)
const todayKeepAliveText = computed(() => {
  const cur = currentToken.value
  if (!cur) return '—'
  if (cur.renewedToday) {
    return cur.keepAliveCount > 0 ? `今日已续期（累计 ${cur.keepAliveCount} 次）` : '今日已续期'
  }
  return '今日未续期'
})

function formatDuration(sec) {
  const s = Math.max(0, Math.round(Number(sec) || 0))
  if (s < 60) return s + ' 秒'
  const m = Math.floor(s / 60)
  if (m < 60) return m + ' 分钟'
  const h = Math.floor(m / 60)
  if (h < 24) {
    const mm = m % 60
    return h + ' 小时' + (mm ? ' ' + mm + ' 分' : '')
  }
  const d = Math.floor(h / 24)
  const hh = h % 24
  return d + ' 天' + (hh ? ' ' + hh + ' 小时' : '')
}

function secondsToDays(sec) {
  return Math.max(MIN_TTL_DAYS, Math.round(Number(sec || 0) / SECONDS_PER_DAY))
}

function normalizeDays(value, fallback) {
  let d = Number(value)
  if (!Number.isFinite(d)) d = fallback
  d = Math.round(d)
  if (d < MIN_TTL_DAYS) d = MIN_TTL_DAYS
  if (d > MAX_TTL_DAYS) d = MAX_TTL_DAYS
  return d
}

function remainingPercent(t) {
  const ttl = Number(t.ttlSeconds) || 0
  const rem = Number(t.remainingSeconds) || 0
  if (ttl <= 0) return 0
  return Math.max(0, Math.min(100, Math.round((rem / ttl) * 100)))
}

function isAuthExpiredMessage(msg) {
  return typeof msg === 'string' && /未登录|失效|过期|重新登录/.test(msg)
}

function applyTokenSettings(data) {
  const d = data || {}
  defaultTtlSeconds.value = Number(d.defaultTtlSeconds) || DEFAULT_TTL_DAYS * SECONDS_PER_DAY
  if (!savingDefault.value) defaultTtlDays.value = secondsToDays(defaultTtlSeconds.value)
  if (d.minTtlSeconds) minTtlDays.value = Math.max(MIN_TTL_DAYS, Math.round(Number(d.minTtlSeconds) / SECONDS_PER_DAY) || MIN_TTL_DAYS)
  if (d.maxTtlSeconds) maxTtlDays.value = Math.max(MIN_TTL_DAYS, Math.round(Number(d.maxTtlSeconds) / SECONDS_PER_DAY) || MAX_TTL_DAYS)
  maxTokens.value = Number(d.maxTokens) || 5

  const list = Array.isArray(d.tokens) ? d.tokens : []
  tokens.value = list
  tokenCount.value = list.length

  const alive = new Set(list.map(t => t.jti))
  for (const k of Object.keys(tokenTtlInput)) if (!alive.has(k)) delete tokenTtlInput[k]
  for (const k of Object.keys(tokenSaving)) if (!alive.has(k)) delete tokenSaving[k]
  for (const k of Object.keys(tokenMsg)) if (!alive.has(k)) delete tokenMsg[k]
  for (const t of list) {
    if (tokenSaving[t.jti]) continue
    tokenTtlInput[t.jti] = secondsToDays(t.ttlSeconds)
  }
}

async function loadTokenSettings(silent = false) {
  if (!silent) loginLoading.value = true
  loginErrorMsg.value = ''
  try {
    const json = await fetchTokenSettings()
    if (!json || !json.success) {
      const msg = (json && json.message) || '加载登录令牌失败'
      if (isAuthExpiredMessage(msg)) {
        emit('session-cleared', msg)
        return
      }
      loginErrorMsg.value = msg
      return
    }
    applyTokenSettings(json.data)
  } catch (e) {
    loginErrorMsg.value = '加载登录令牌失败：' + (e && e.message ? e.message : '网络异常')
  } finally {
    loginLoading.value = false
  }
}

async function applyDefaultTtl() {
  if (savingDefault.value || loginLoading.value) return
  const days = normalizeDays(defaultTtlDays.value, secondsToDays(defaultTtlSeconds.value))
  defaultTtlDays.value = days
  savingDefault.value = true
  defaultMsg.text = ''
  try {
    const json = await updateDefaultTokenTtl(days * SECONDS_PER_DAY)
    if (json && json.success) {
      defaultMsg.text = (json.message || '默认登录令牌 TTL 已更新') + `，当前默认 ${days} 天`
      defaultMsg.ok = true
      savingDefault.value = false
      await loadTokenSettings(true)
    } else {
      const msg = (json && json.message) || '保存失败'
      if (isAuthExpiredMessage(msg)) {
        emit('session-cleared', msg)
        return
      }
      defaultMsg.text = msg
      defaultMsg.ok = false
    }
  } catch (e) {
    defaultMsg.text = '保存失败：' + (e && e.message ? e.message : '网络异常')
    defaultMsg.ok = false
  } finally {
    savingDefault.value = false
  }
}

async function applyTokenTtl(t) {
  if (!t || tokenSaving[t.jti]) return
  const days = normalizeDays(tokenTtlInput[t.jti], secondsToDays(t.ttlSeconds))
  tokenTtlInput[t.jti] = days
  tokenSaving[t.jti] = true
  tokenMsg[t.jti] = { text: '', ok: true }
  try {
    const json = await updateTokenTtl(t.jti, days * SECONDS_PER_DAY)
    if (json && json.success) {
      tokenMsg[t.jti] = { text: (json.message || '该登录令牌的 TTL 已更新') + `，当前 TTL 为 ${days} 天`, ok: true }
      tokenSaving[t.jti] = false
      await loadTokenSettings(true)
    } else {
      const msg = (json && json.message) || '保存失败'
      if (isAuthExpiredMessage(msg)) {
        emit('session-cleared', msg)
        return
      }
      tokenMsg[t.jti] = { text: msg, ok: false }
    }
  } catch (e) {
    tokenMsg[t.jti] = { text: '保存失败：' + (e && e.message ? e.message : '网络异常'), ok: false }
  } finally {
    tokenSaving[t.jti] = false
  }
}

function openClearConfirm() {
  clearError.value = ''
  showClearConfirm.value = true
}

function closeClearConfirm() {
  if (clearing.value) return
  showClearConfirm.value = false
}

async function confirmClearAll() {
  if (clearing.value) return
  clearing.value = true
  clearError.value = ''
  try {
    const json = await clearAllLoginTokens()
    if (json && json.success) {
      showClearConfirm.value = false
      emit('session-cleared', '登录令牌已全部清空，请重新登录')
    } else {
      clearError.value = (json && json.message) || '清空失败，请稍后重试'
    }
  } catch (e) {
    clearError.value = '清空失败：' + (e && e.message ? e.message : '网络异常')
  } finally {
    clearing.value = false
  }
}

function onKeydown(e) {
  if (e.key === 'Escape' && showClearConfirm.value) closeClearConfirm()
}

watch(activeTab, (tab) => {
  if (tab === 'login') loadTokenSettings()
})

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  if (activeTab.value === 'login') loadTokenSettings()
})

onActivated(() => {
  // keep-alive 切回设置页时，如果停留在登录设置，刷新一次令牌列表
  if (activeTab.value === 'login') loadTokenSettings(true)
})

onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<style scoped>
.setting-page {
  display: flex;
  flex-direction: column;
  gap: 22px;
  width: 100%;
  max-width: 1400px;
  min-width: 0;
  margin: 0 auto;
  padding: 0 20px 40px;
}
.setting-hero {
  padding: 22px 24px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  background: var(--bg-card);
  box-shadow: var(--shadow-sm);
}
.setting-eyebrow {
  display: block;
  font-size: 9px;
  font-weight: 800;
  letter-spacing: 2px;
  color: var(--accent);
}
.setting-eyebrow.danger-eyebrow { color: var(--danger); }
.setting-title {
  margin: 8px 0 8px;
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.3px;
}
.setting-sub {
  max-width: 760px;
  font-size: 13px;
  line-height: 1.85;
  color: var(--text-secondary);
}

/* ===== 板块切换 Tab ===== */
.setting-tabs {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 18px;
  padding: 5px;
  border: 1px solid var(--border-color);
  border-radius: 14px;
  background: var(--accent-soft);
}
.setting-tab {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  min-width: 126px;
  padding: 9px 16px;
  text-align: left;
  cursor: pointer;
  color: var(--text-secondary);
  background: transparent;
  border: 1px solid transparent;
  border-radius: 10px;
  transition: var(--transition);
}
.setting-tab:hover {
  color: var(--text-primary);
  background: var(--surf-trans-m);
}
.setting-tab.active {
  color: var(--text-primary);
  background: var(--bg-card);
  border-color: var(--border-color);
  box-shadow: var(--shadow-sm);
}
.setting-tab-eyebrow {
  font-size: 8px;
  font-weight: 800;
  letter-spacing: 1.4px;
  color: var(--accent);
  opacity: 0.9;
}
.setting-tab-label {
  font-size: 14px;
  font-weight: 700;
}
.setting-panel {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

/* ===== 主题设置 ===== */
.theme-intro-card { align-items: stretch; }
.theme-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 18px;
}
.theme-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 14px;
  text-align: left;
  cursor: pointer;
  border: 1.5px solid var(--border-color);
  border-radius: var(--radius-lg);
  background: var(--bg-card);
  box-shadow: var(--shadow-sm);
  transition: var(--transition);
}
.theme-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-md);
  border-color: var(--accent-light);
}
.theme-card.active {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-glow), var(--shadow-md);
}

.theme-preview {
  position: relative;
  height: 150px;
  overflow: hidden;
  border-radius: var(--radius);
  border: 1px solid rgba(0, 0, 0, 0.06);
}
.pv-nav {
  display: flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 12px;
}
.pv-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--surf-trans-m); }
.pv-body { padding: 12px; display: flex; flex-direction: column; gap: 9px; }
.pv-card { height: 26px; border-radius: 7px; }
.pv-card-lg { width: 82%; }
.pv-card-sm { width: 58%; }
.pv-attr-row { display: flex; gap: 6px; margin-top: 2px; }
.pv-attr { width: 26px; height: 12px; border-radius: 4px; }
/* 归因色固定，不随主题变化 */
.pv-appflyer { background: #2f6b46; }
.pv-adjust { background: #b5651d; }
.pv-singular { background: #3a6ea5; }
.pv-tenjin { background: #6b4fa6; }

/* 经典预览 */
.preview-classic { background: var(--surf-cream); }
.preview-classic .pv-nav { background: linear-gradient(120deg, #d17a4f, #c15b34); }
.preview-classic .pv-card { background: var(--surf-warm); border: 1px solid var(--brd-light); }

/* 液态玻璃预览 */
.preview-glass {
  background:
    radial-gradient(circle at 20% 20%, rgba(255, 255, 255, 0.8), transparent 45%),
    linear-gradient(160deg, #e6ecf5, #c9d6ea);
}
.preview-glass .pv-nav { background: var(--surf-trans-l); backdrop-filter: blur(6px); }
.preview-glass .pv-card { background: var(--surf-trans-l); border: 1px solid var(--brd-white); backdrop-filter: blur(4px); }

/* 暗黑预览 */
.preview-dark { background: #151519; }
.preview-dark .pv-nav { background: linear-gradient(120deg, #26262e, #1b1b21); }
.preview-dark .pv-card { background: #23232d; border: 1px solid #33333d; }

.theme-meta { display: flex; flex-direction: column; gap: 4px; padding: 0 2px 2px; }
.theme-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}
.theme-badge {
  padding: 2px 8px;
  font-size: 9px;
  font-weight: 800;
  letter-spacing: 0.5px;
  color: var(--accent-text);
  background: var(--accent);
  border-radius: 999px;
}
.theme-desc { font-size: 12px; line-height: 1.6; color: var(--text-secondary); }

.setting-note {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 15px 18px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  background: var(--accent-soft);
  color: var(--text-secondary);
}
.setting-note strong { color: var(--text-primary); font-size: 13px; }
.setting-note p { margin-top: 4px; font-size: 12px; line-height: 1.7; }
.note-icon {
  flex: 0 0 24px;
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  font-style: italic;
  font-weight: 800;
  color: var(--accent-text);
  background: var(--accent);
}

/* ===== 通用设置卡片 ===== */
.auto-flow-card {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  padding: 22px 24px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  background: var(--bg-card);
  box-shadow: var(--shadow-sm);
}
.auto-flow-head { flex: 1 1 auto; min-width: 0; }
.auto-flow-title {
  margin: 8px 0 8px;
  font-size: 17px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.2px;
}
.auto-flow-desc {
  margin-bottom: 8px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--text-secondary);
}
.auto-flow-desc strong { color: var(--text-primary); font-weight: 700; }
.auto-flow-steps {
  margin: 0 0 10px;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--text-secondary);
}
.auto-flow-steps li { margin-bottom: 4px; }
.auto-flow-steps strong { color: var(--text-primary); font-weight: 700; }
.auto-flow-hint {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary);
  opacity: 0.85;
}

/* 药丸式滑动开关（与 MQPanel 自动刷新开关同款交互） */
.auto-flow-toggle {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding-top: 4px;
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  white-space: nowrap;
}
.auto-flow-toggle input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
  pointer-events: none;
}
.toggle-track {
  position: relative;
  width: 44px;
  height: 24px;
  border-radius: 999px;
  background: var(--brd-2);
  transition: background var(--transition);
}
.toggle-track i {
  position: absolute;
  top: 3px;
  left: 3px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--surf-white);
  box-shadow: 0 1px 3px rgba(70, 55, 35, 0.18);
  transition: transform var(--transition);
}
.auto-flow-toggle input:checked + .toggle-track { background: var(--accent); }
.auto-flow-toggle input:checked + .toggle-track i { transform: translateX(20px); }
.auto-flow-toggle input:focus-visible + .toggle-track {
  outline: 2px solid var(--accent-light);
  outline-offset: 3px;
}
.auto-flow-toggle input:checked ~ .toggle-label { color: var(--accent-strong); }

/* 暗黑 / 液态玻璃下未选中态开关对比度修正（选中态沿用主题令牌） */
:root[data-theme="dark"] .auto-flow-toggle input:not(:checked) + .toggle-track { background: #4a4a55; }
:root[data-theme="dark"] .auto-flow-toggle input:not(:checked) + .toggle-track i { background: #f0ece3; }
:root[data-theme="glass"] .auto-flow-toggle input:not(:checked) + .toggle-track { background: rgba(70, 82, 98, 0.4); }
:root[data-theme="glass"] .auto-flow-toggle input:not(:checked) + .toggle-track i { background: #ffffff; }

@media (max-width: 700px) {
  .setting-page { padding: 0 14px 28px; }
}
@media (max-width: 480px) {
  .setting-page { padding-inline: 10px; }
}
@media (max-width: 640px) {
  .auto-flow-card { flex-direction: column; gap: 16px; }
  .setting-tabs { display: flex; width: 100%; }
  .setting-tab { flex: 1 1 0; min-width: 0; padding: 8px 10px; }
}

/* 轮询参数输入 / 通用行内输入 */
.poll-config {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px 22px;
  margin: 10px 0 6px;
}
.poll-field {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--text-secondary);
}
.poll-field-label { font-weight: 600; white-space: nowrap; }
.poll-field-input {
  width: 90px;
  padding: 5px 10px;
  font-size: 13px;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  transition: var(--transition);
}
.poll-field-input:focus {
  outline: none;
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-glow);
}
.poll-field-input:disabled { opacity: 0.45; cursor: not-allowed; }
.poll-apply-btn {
  align-self: flex-end;
  padding: 6px 16px;
  font-size: 12px;
  font-weight: 700;
  color: var(--accent-text);
  background: var(--accent);
  border: 1px solid var(--accent-strong);
  border-radius: var(--radius);
  cursor: pointer;
  transition: filter 160ms ease, opacity 160ms ease;
  white-space: nowrap;
}
.poll-apply-btn:hover:not(:disabled) { filter: brightness(1.06); }
.poll-apply-btn:disabled { opacity: 0.5; cursor: not-allowed; }

/* ===== 登录设置 ===== */
.login-policy-card,
.token-card {
  padding: 22px 24px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  background: var(--bg-card);
  box-shadow: var(--shadow-sm);
}
.login-policy-card .auto-flow-desc:last-child,
.login-policy-card .auto-flow-steps:last-child { margin-bottom: 0; }

.login-stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
  margin: 14px 0 4px;
}
.login-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  background: var(--surf-trans-m);
}
.login-stat span {
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.4px;
  color: var(--text-tertiary);
}
.login-stat strong {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.5;
}

.ttl-config {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 14px;
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px dashed var(--border-color);
}
.ttl-config .poll-apply-btn { align-self: center; }
.ttl-hint {
  flex: 1 1 260px;
  min-width: 0;
  font-size: 11px;
  line-height: 1.7;
  color: var(--text-tertiary);
}

.inline-msg {
  margin: 8px 0 0;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.6;
}
.inline-msg.ok { color: var(--accent-strong); }
.inline-msg.err { color: var(--tx-danger); }

.token-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.token-count {
  display: inline-block;
  margin-left: 6px;
  padding: 2px 9px;
  font-size: 11px;
  font-weight: 800;
  color: var(--accent-text);
  background: var(--accent);
  border-radius: 999px;
  vertical-align: middle;
}

.ghost-btn {
  flex: 0 0 auto;
  padding: 7px 14px;
  font-size: 12px;
  font-weight: 700;
  color: var(--text-primary);
  background: var(--surf-trans-m);
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  cursor: pointer;
  transition: var(--transition);
  white-space: nowrap;
}
.ghost-btn:hover:not(:disabled) { border-color: var(--accent); }
.ghost-btn:disabled { opacity: 0.5; cursor: not-allowed; }

.danger-btn {
  flex: 0 0 auto;
  padding: 8px 16px;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
  background: var(--danger);
  border: 1px solid var(--danger);
  border-radius: var(--radius);
  cursor: pointer;
  transition: filter 160ms ease, opacity 160ms ease;
  white-space: nowrap;
}
.danger-btn:hover:not(:disabled) { filter: brightness(1.06); }
.danger-btn:disabled { opacity: 0.55; cursor: not-allowed; }

.login-load-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 14px;
  padding: 12px 14px;
  font-size: 12px;
  font-weight: 600;
  color: var(--tx-danger);
  background: var(--danger-soft);
  border: 1px solid var(--danger);
  border-radius: var(--radius);
}
.token-empty {
  margin-top: 14px;
  padding: 22px 14px;
  text-align: center;
  font-size: 12px;
  color: var(--text-secondary);
  border: 1px dashed var(--border-color);
  border-radius: var(--radius);
}

.token-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 16px;
}
.token-item {
  padding: 16px 18px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  background: var(--surf-trans-m);
  transition: var(--transition);
}
.token-item.current {
  border-color: var(--accent-light);
  box-shadow: 0 0 0 3px var(--accent-glow);
}
.token-item-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 14px;
}
.token-id {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.token-index {
  font-size: 11px;
  font-weight: 800;
  color: var(--text-tertiary);
}
.token-jti {
  padding: 2px 7px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: var(--text-primary);
  background: var(--accent-soft);
  border: 1px solid var(--border-color);
  border-radius: 6px;
}
.token-badge {
  padding: 3px 8px;
  font-size: 9px;
  font-weight: 800;
  letter-spacing: 0.5px;
  color: var(--accent-text);
  background: var(--accent);
  border-radius: 999px;
  white-space: nowrap;
}
.token-badge.subtle {
  color: var(--text-secondary);
  background: transparent;
  border: 1px solid var(--border-color);
}
.token-badge.subtle.custom {
  color: var(--accent-strong);
  border-color: var(--accent-light);
}
.token-expire {
  font-size: 12px;
  color: var(--text-secondary);
}
.token-expire strong {
  font-size: 13px;
  font-weight: 800;
  color: var(--text-primary);
}
.token-expire-at { font-size: 11px; color: var(--text-tertiary); }

.token-progress {
  position: relative;
  height: 5px;
  margin: 12px 0 14px;
  overflow: hidden;
  border-radius: 999px;
  background: var(--border-color);
}
.token-progress span {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: var(--accent);
  transition: width var(--transition);
}
.token-progress span.low { background: var(--danger); }

.token-meta {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 10px 18px;
}
.token-meta-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.token-meta-item.wide { grid-column: 1 / -1; }
.token-meta-item span {
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.4px;
  color: var(--text-tertiary);
}
.token-meta-item strong {
  font-size: 12px;
  font-weight: 600;
  line-height: 1.6;
  color: var(--text-primary);
  overflow-wrap: anywhere;
}
.token-meta-item em {
  font-style: normal;
  font-weight: 700;
  color: var(--accent-strong);
}

.token-item-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 20px;
  margin-top: 14px;
  padding-top: 13px;
  border-top: 1px dashed var(--border-color);
}
.token-ttl-now {
  font-size: 12px;
  color: var(--text-secondary);
}
.token-ttl-now strong { color: var(--text-primary); }
.ttl-source {
  font-size: 11px;
  color: var(--text-tertiary);
}
.token-ttl-edit {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.token-ttl-edit .poll-apply-btn { align-self: center; }

.danger-card {
  border-color: var(--brd-danger, var(--border-color));
}
.danger-card .auto-flow-desc { margin-bottom: 14px; }

/* ===== 清空令牌确认弹窗 ===== */
.clear-overlay {
  position: fixed;
  inset: 0;
  z-index: 2600;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: rgba(30, 24, 18, 0.52);
  backdrop-filter: blur(12px) saturate(120%);
  -webkit-backdrop-filter: blur(12px) saturate(120%);
  animation: clear-fade 180ms ease both;
}
.clear-box {
  width: min(100%, 460px);
  max-height: calc(100dvh - 40px);
  overflow-y: auto;
  padding: 24px;
  border: 1px solid var(--border-color);
  border-radius: 20px;
  background: var(--card-grad, var(--bg-card));
  box-shadow: var(--shadow-md), var(--shadow-lg, 0 28px 80px rgba(45, 35, 22, 0.16));
  animation: clear-pop 240ms cubic-bezier(0.22, 0.61, 0.36, 1) both;
}
.clear-icon {
  width: 38px;
  height: 38px;
  display: grid;
  place-items: center;
  margin-bottom: 12px;
  font-size: 20px;
  font-weight: 800;
  color: var(--danger);
  background: var(--danger-soft);
  border: 1px solid var(--danger);
  border-radius: 50%;
}
.clear-title {
  margin: 0 0 8px;
  font-size: 17px;
  font-weight: 750;
  color: var(--text-primary);
}
.clear-desc {
  margin: 0;
  font-size: 13px;
  line-height: 1.85;
  color: var(--text-secondary);
}
.clear-desc strong { color: var(--text-primary); font-weight: 700; }
.clear-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 20px;
}
.clear-actions .ghost-btn,
.clear-actions .danger-btn { padding: 9px 16px; font-size: 13px; }
.clear-actions .ghost-btn { border-radius: var(--radius); }

@keyframes clear-fade { from { opacity: 0; } to { opacity: 1; } }
@keyframes clear-pop {
  from { opacity: 0; transform: translateY(10px) scale(0.97); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}

@media (max-width: 640px) {
  .token-card-head { flex-direction: column; align-items: stretch; }
  .token-card-head .ghost-btn { align-self: flex-start; }
  .token-item-foot { flex-direction: column; align-items: stretch; }
  .clear-actions { flex-direction: column-reverse; }
  .clear-actions .ghost-btn,
  .clear-actions .danger-btn { width: 100%; }
}
</style>
