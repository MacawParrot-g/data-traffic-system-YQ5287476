<template>
  <div class="setting-page">
    <section class="setting-hero">
      <span class="setting-eyebrow">PREFERENCES</span>
      <h2 class="setting-title">系统设置</h2>
      <p class="setting-sub">
        切换界面主题。主题选择保存在本地浏览器（localStorage），登录后默认使用「经典」主题；
        如需更换请在此手动切换。四种归因（appflyer 绿 / adjust 黄 / singular 蓝 / tenjin 紫）在所有主题下颜色保持不变。
      </p>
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

    <section class="setting-note">
      <div class="note-icon">i</div>
      <div>
        <strong>关于主题</strong>
        <p>主题仅影响界面配色与质感，不会改变任何业务数据、归因判定或权限。切换即时生效，刷新后依旧保持。</p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useTheme } from '../composables/useTheme.js'
import { useAutoFlow } from '../composables/useAutoFlow.js'
import { useAutoPoll } from '../composables/useAutoPoll.js'
import { useDedup } from '../composables/useDedup.js'
import { useAutoStopDelivery } from '../composables/useAutoStopDelivery.js'
import { useTestHistoryPref, MIN_TTL, MAX_TTL } from '../composables/useTestHistoryPref.js'
const { currentTheme, themes, meta, setTheme } = useTheme()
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
</script>

<style scoped>
.setting-page {
  display: flex;
  flex-direction: column;
  gap: 22px;
  max-width: 1080px;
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
.setting-title {
  margin: 8px 0 8px;
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.3px;
}
.setting-sub {
  max-width: 720px;
  font-size: 13px;
  line-height: 1.85;
  color: var(--text-secondary);
}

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

/* ===== 冻结后自动化 分区 ===== */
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

@media (max-width: 640px) {
  .auto-flow-card { flex-direction: column; gap: 16px; }
}

/* 轮询参数输入 */
.poll-config {
  display: flex;
  flex-wrap: wrap;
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
  transition: filter 160ms ease;
}
.poll-apply-btn:hover { filter: brightness(1.06); }
</style>
