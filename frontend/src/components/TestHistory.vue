<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import {
  fetchTestHistory,
  fetchTestHistoryReport,
  clearTestHistory,
  deleteTestHistoryRecord
} from '../api/index.js'
import { useTestHistoryPref, MIN_TTL, MAX_TTL } from '../composables/useTestHistoryPref.js'

// 测试历史（Redis 0 号库）：查看「每个用户每天测过哪些应用」。三角色（USER/ADMIN/DEVELOPER）均可见。
// 字段与落库 MySQL 的数据条目保持一致，额外展示写入时间与剩余有效期。
const { testHistoryTtl, setTestHistoryTtl } = useTestHistoryPref()

const emit = defineEmits(['error'])

const loading = ref(false)
const list = ref([])
const redisOk = ref(true)
const statusMsg = ref('')
const todayCount = ref(0)

const query = reactive({
  bundleId: '',
  keyword: '',
  dateFrom: '',
  dateTo: '',
  page: 1,
  size: 20
})
const total = ref(0)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.size)))

// 报告弹窗
const reportVisible = ref(false)
const reportLoading = ref(false)
const report = ref([])
const reportRange = reactive({ dateFrom: '', dateTo: '' })
const reportTotal = computed(() => report.value.reduce((s, r) => s + (Number(r.count) || 0), 0))

// 删除确认
const deleteTarget = ref(null)

// TTL 自定义（分钟为单位输入，内部转秒）
const ttlInputMinutes = ref(Math.round(testHistoryTtl.value / 60))
const ttlHint = computed(() => humanTtl(testHistoryTtl.value))
const minMinutes = Math.round(MIN_TTL / 60)
const maxMinutes = Math.round(MAX_TTL / 60)

function todayStr() {
  const d = new Date()
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0')
}

function humanTtl(sec) {
  const s = Number(sec) || 0
  if (s < 60) return s + ' 秒'
  const m = Math.floor(s / 60)
  if (m < 60) return m + ' 分钟'
  const h = Math.floor(m / 60)
  const mm = m % 60
  if (h < 24) return h + ' 小时' + (mm ? ' ' + mm + ' 分' : '')
  const d = Math.floor(h / 24)
  const hh = h % 24
  return d + ' 天' + (hh ? ' ' + hh + ' 小时' : '')
}

// 依据 expireAt 计算剩余有效期
function remainingText(item) {
  const exp = Number(item.expireAt) || 0
  if (!exp) return '-'
  const diff = exp - Date.now()
  if (diff <= 0) return '已过期'
  return humanTtl(Math.floor(diff / 1000))
}

function formatTime(ms) {
  const ts = Number(ms) || 0
  if (!ts) return '-'
  const d = new Date(ts)
  const p = (n) => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes())
}

async function loadList() {
  loading.value = true
  emit('error', '')
  try {
    const json = await fetchTestHistory({
      bundleId: query.bundleId.trim(),
      keyword: query.keyword.trim(),
      dateFrom: query.dateFrom,
      dateTo: query.dateTo,
      page: query.page,
      size: query.size
    })
    if (json && json.success && json.data) {
      list.value = json.data.list || []
      total.value = json.data.total || 0
      redisOk.value = json.data.redisAvailable !== false
      statusMsg.value = redisOk.value ? 'Redis 正常' : (json.message || 'Redis 不可用，使用本地缓存')
      computeTodayCount()
    } else {
      list.value = []
      total.value = 0
      emit('error', (json && json.message) || '查询测试历史失败')
    }
  } catch (e) {
    emit('error', '查询测试历史请求失败：' + e.message)
  } finally {
    loading.value = false
  }
}

// 今日测试次数（按 record_data / createTime 落在今天统计，宽松匹配）
function computeTodayCount() {
  const t = todayStr()
  let c = 0
  for (const item of list.value) {
    const rd = String(item.record_data || item.recordData || '')
    const ct = formatTime(item.createTime)
    if (rd.startsWith(t) || ct.startsWith(t)) c++
  }
  todayCount.value = c
}

function searchFirstPage() {
  query.page = 1
  loadList()
}

function resetQuery() {
  query.bundleId = ''
  query.keyword = ''
  query.dateFrom = ''
  query.dateTo = ''
  query.page = 1
  loadList()
}

function gotoPage(p) {
  if (p < 1 || p > totalPages.value || p === query.page) return
  query.page = p
  loadList()
}

function applyTtl() {
  let minutes = Number(ttlInputMinutes.value)
  if (isNaN(minutes) || minutes < minMinutes) minutes = minMinutes
  if (minutes > maxMinutes) minutes = maxMinutes
  ttlInputMinutes.value = minutes
  setTestHistoryTtl(minutes * 60)
}

async function openReport() {
  reportVisible.value = true
  reportLoading.value = true
  report.value = []
  try {
    const json = await fetchTestHistoryReport(reportRange.dateFrom, reportRange.dateTo)
    if (json && json.success && json.data) {
      report.value = json.data.list || []
    } else {
      emit('error', (json && json.message) || '生成报告失败')
    }
  } catch (e) {
    emit('error', '生成报告请求失败：' + e.message)
  } finally {
    reportLoading.value = false
  }
}

function confirmDelete() {
  if (!deleteTarget.value) return
  const id = deleteTarget.value.id
  deleteTarget.value = null
  deleteOne(id)
}

async function deleteOne(id) {
  try {
    const json = await deleteTestHistoryRecord(id)
    if (json && json.success) {
      await loadList()
    } else {
      emit('error', (json && json.message) || '删除失败')
    }
  } catch (e) {
    emit('error', '删除请求失败：' + e.message)
  }
}

async function doClear() {
  if (!window.confirm('确定清空当前用户的全部测试历史？此操作不可撤销。')) return
  try {
    const json = await clearTestHistory()
    if (json && json.success) {
      query.page = 1
      await loadList()
    } else {
      emit('error', (json && json.message) || '清空失败')
    }
  } catch (e) {
    emit('error', '清空请求失败：' + e.message)
  }
}

function attrList(ascribe) {
  if (!ascribe) return []
  return String(ascribe).split(';').map(s => s.trim()).filter(Boolean)
}

let tickTimer = null
onMounted(() => {
  loadList()
  // 每分钟刷新一次"剩余有效期"展示
  tickTimer = setInterval(() => {
    if (list.value.length) list.value = [...list.value]
  }, 60000)
})
onBeforeUnmount(() => {
  if (tickTimer) clearInterval(tickTimer)
})
</script>

<template>
  <div class="test-history">
    <header class="th-head">
      <div class="th-title-block">
        <h2 class="th-title">测试历史</h2>
        <p class="th-subtitle">记录每位用户每天测试过的应用（Redis 0 号库 · 每人最多 200 条 · 每条独立有效期）</p>
      </div>
      <div class="th-status" :class="{ bad: !redisOk }">
        <span class="dot"></span>{{ statusMsg || '加载中…' }}
      </div>
    </header>

    <!-- 查询栏 -->
    <section class="th-query">
      <div class="th-query-grid">
        <label class="th-field">
          <span>Bundle ID</span>
          <input v-model="query.bundleId" placeholder="按包名过滤" @keyup.enter="searchFirstPage" />
        </label>
        <label class="th-field">
          <span>关键字</span>
          <input v-model="query.keyword" placeholder="备注 / 归因 / 异常 / URL / 记录人" @keyup.enter="searchFirstPage" />
        </label>
        <label class="th-field">
          <span>起始日期</span>
          <input type="date" v-model="query.dateFrom" />
        </label>
        <label class="th-field">
          <span>结束日期</span>
          <input type="date" v-model="query.dateTo" />
        </label>
      </div>
      <div class="th-query-actions">
        <button class="th-btn th-btn-primary" @click="searchFirstPage" :disabled="loading">查询</button>
        <button class="th-btn" @click="resetQuery" :disabled="loading">重置</button>
        <button class="th-btn th-btn-ghost" @click="openReport">查看报告</button>
        <button class="th-btn th-btn-danger" @click="doClear" :disabled="loading">清空我的历史</button>
        <span class="th-today">今日测试 <strong>{{ todayCount }}</strong> 条 · 共 <strong>{{ total }}</strong> 条</span>
      </div>
    </section>

    <!-- TTL 自定义 -->
    <section class="th-ttl">
      <span class="th-ttl-label">新记录有效期（分钟）</span>
      <input class="th-ttl-input" type="number" v-model.number="ttlInputMinutes" :min="minMinutes" :max="maxMinutes" />
      <button class="th-btn th-btn-sm" @click="applyTtl">应用</button>
      <span class="th-ttl-hint">当前默认 <strong>{{ ttlHint }}</strong>（可设 {{ minMinutes }} 分钟 ~ {{ maxMinutes }} 分钟，约 30 天）</span>
    </section>

    <!-- 表格 -->
    <section class="th-table-wrap">
      <table class="th-table">
        <thead>
          <tr>
            <th>Bundle ID</th>
            <th>URL</th>
            <th>归因</th>
            <th>事件数</th>
            <th>异常类型</th>
            <th>记录日期</th>
            <th>记录人</th>
            <th>备注</th>
            <th>写入时间</th>
            <th>剩余有效期</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="11" class="th-empty-row">加载中…</td>
          </tr>
          <tr v-else-if="list.length === 0">
            <td colspan="11" class="th-empty-row">暂无测试历史记录</td>
          </tr>
          <tr v-for="(item, i) in list" :key="item.id || i">
            <td class="mono">{{ item.bundleId || '-' }}</td>
            <td class="th-url" :title="item.URL">{{ item.URL || '-' }}</td>
            <td>
              <span v-for="a in attrList(item.ascribe)" :key="a" class="attr-tag" :class="a">{{ a }}</span>
              <span v-if="attrList(item.ascribe).length === 0" class="muted">-</span>
            </td>
            <td class="mono center">{{ item.event_number ?? '-' }}</td>
            <td>{{ item.exception_type || '-' }}</td>
            <td class="mono">{{ item.record_data || '-' }}</td>
            <td>{{ item.recorder || '-' }}</td>
            <td class="th-remark">{{ item.remark || '-' }}</td>
            <td class="mono">{{ formatTime(item.createTime) }}</td>
            <td class="mono">{{ remainingText(item) }}</td>
            <td>
              <button class="th-btn-mini th-btn-del" @click="deleteTarget = item">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <!-- 分页 -->
    <footer class="th-pager" v-if="totalPages > 1">
      <button class="th-btn th-btn-sm" @click="gotoPage(query.page - 1)" :disabled="query.page <= 1">上一页</button>
      <span class="th-page-info">第 {{ query.page }} / {{ totalPages }} 页</span>
      <button class="th-btn th-btn-sm" @click="gotoPage(query.page + 1)" :disabled="query.page >= totalPages">下一页</button>
      <select class="th-page-size" v-model.number="query.size" @change="searchFirstPage">
        <option :value="20">20 条/页</option>
        <option :value="50">50 条/页</option>
        <option :value="100">100 条/页</option>
      </select>
    </footer>

    <!-- 报告弹窗 -->
    <div class="th-overlay" v-if="reportVisible" @click.self="reportVisible = false">
      <div class="th-modal">
        <div class="th-modal-head">
          <h3>测试报告 · 应用出现次数统计</h3>
          <button class="th-modal-close" @click="reportVisible = false">×</button>
        </div>
        <div class="th-modal-controls">
          <label class="th-field-inline"><span>起始</span><input type="date" v-model="reportRange.dateFrom" /></label>
          <label class="th-field-inline"><span>结束</span><input type="date" v-model="reportRange.dateTo" /></label>
          <button class="th-btn th-btn-primary th-btn-sm" @click="openReport" :disabled="reportLoading">统计</button>
          <span class="th-report-sum">区间内共测试 <strong>{{ reportTotal }}</strong> 次，涉及 <strong>{{ report.length }}</strong> 个应用</span>
        </div>
        <div class="th-modal-body">
          <div v-if="reportLoading" class="th-empty-row">统计中…</div>
          <table v-else-if="report.length" class="th-table">
            <thead>
              <tr><th>#</th><th>Bundle ID</th><th>出现次数</th><th>最近测试时间</th><th>最近 applyTime</th></tr>
            </thead>
            <tbody>
              <tr v-for="(r, i) in report" :key="r.bundleId + i">
                <td class="center">{{ i + 1 }}</td>
                <td class="mono">{{ r.bundleId }}</td>
                <td class="center">
                  <span class="rep-count" :class="{ hot: r.count >= 3 }">{{ r.count }}</span>
                </td>
                <td class="mono">{{ formatTime(r.lastTime) }}</td>
                <td class="mono">{{ r.lastApplyTime || '-' }}</td>
              </tr>
            </tbody>
          </table>
          <div v-else class="th-empty-row">该时间区间内暂无测试记录</div>
        </div>
      </div>
    </div>

    <!-- 删除确认 -->
    <div class="th-overlay" v-if="deleteTarget" @click.self="deleteTarget = null">
      <div class="th-modal th-modal-sm">
        <div class="th-modal-head">
          <h3>删除该条测试历史？</h3>
          <button class="th-modal-close" @click="deleteTarget = null">×</button>
        </div>
        <div class="th-modal-body">
          <p class="th-del-line"><strong>Bundle ID：</strong><span class="mono">{{ deleteTarget.bundleId }}</span></p>
          <p class="th-del-line"><strong>记录日期：</strong><span class="mono">{{ deleteTarget.record_data || '-' }}</span></p>
          <p class="th-del-line"><strong>备注：</strong>{{ deleteTarget.remark || '-' }}</p>
        </div>
        <div class="th-modal-actions">
          <button class="th-btn" @click="deleteTarget = null">取消</button>
          <button class="th-btn th-btn-danger" @click="confirmDelete">确认删除</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.test-history { width: 100%; max-width: 1180px; margin: 0 auto; padding: 18px; color: var(--text-primary); }
.th-head { display: flex; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; gap: 12px; margin-bottom: 16px; }
.th-title { margin: 0 0 4px; font-size: 20px; font-weight: 780; }
.th-subtitle { margin: 0; color: var(--text-secondary); font-size: 11px; line-height: 1.7; }
.th-status { display: inline-flex; align-items: center; gap: 7px; padding: 6px 12px; background: var(--success-soft); border: 1px solid var(--brd-7); border-radius: 999px; color: var(--tx-ok); font-size: 10px; font-weight: 650; }
.th-status.bad { background: var(--warning-soft); border-color: var(--brd-5); color: var(--tx-warn); }
.th-status .dot { width: 8px; height: 8px; border-radius: 50%; background: currentColor; }

.th-query { padding: 14px 15px; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: var(--radius-lg); box-shadow: var(--shadow-sm); }
.th-query-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.th-field { display: flex; flex-direction: column; gap: 5px; }
.th-field > span { color: var(--text-secondary); font-size: 10px; font-weight: 650; }
.th-field input { width: 100%; padding: 8px 10px; color: var(--text-primary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 8px; outline: none; font-size: 11px; }
.th-field input:focus { border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.th-query-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin-top: 13px; }
.th-today { margin-left: auto; color: var(--text-tertiary); font-size: 10px; }
.th-today strong { color: var(--text-primary); font-family: var(--font-mono); }

.th-ttl { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin-top: 14px; padding: 12px 15px; background: var(--panel-muted); border: 1px solid var(--border-color); border-radius: var(--radius-lg); }
.th-ttl-label { color: var(--text-secondary); font-size: 11px; font-weight: 650; }
.th-ttl-input { width: 110px; padding: 7px 10px; color: var(--text-primary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 8px; outline: none; font-size: 11px; font-family: var(--font-mono); }
.th-ttl-input:focus { border-color: var(--accent-light); box-shadow: 0 0 0 3px var(--accent-glow); }
.th-ttl-hint { color: var(--text-tertiary); font-size: 10px; }
.th-ttl-hint strong { color: var(--text-secondary); }

.th-table-wrap { margin-top: 16px; overflow-x: auto; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: var(--radius-lg); box-shadow: var(--shadow-sm); }
.th-table { width: 100%; border-collapse: collapse; font-size: 11px; }
.th-table th { position: sticky; top: 0; padding: 11px 12px; text-align: left; color: var(--text-secondary); background: var(--surf-trans-m); border-bottom: 1px solid var(--border-color); font-weight: 700; white-space: nowrap; }
.th-table td { padding: 10px 12px; border-bottom: 1px solid var(--border-color); color: var(--text-primary); vertical-align: top; overflow-wrap: anywhere; }
.th-table tbody tr:nth-child(even) { background: rgba(128,128,128,0.04); }
.th-table tbody tr:hover { background: var(--accent-soft, rgba(201,106,69,0.06)); }
.mono { font-family: var(--font-mono); }
.center { text-align: center; }
.muted { color: var(--text-tertiary); }
.th-url { max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.th-remark { max-width: 260px; }
.th-empty-row { padding: 28px; text-align: center; color: var(--text-tertiary); }
.attr-tag { display: inline-flex; align-items: center; margin: 1px 4px 1px 0; padding: 2px 8px; border: 1px solid transparent; border-radius: 6px; font-size: 9px; font-weight: 750; font-family: var(--font-mono); }
.attr-tag.appflyer { color: #2e7d4f; background: rgba(46,158,91,0.14); border-color: rgba(46,158,91,0.32); }
.attr-tag.adjust { color: #b4611d; background: rgba(224,122,47,0.16); border-color: rgba(224,122,47,0.34); }
.attr-tag.singular { color: #3a6f9e; background: rgba(106,169,216,0.18); border-color: rgba(106,169,216,0.36); }
.attr-tag.tenjin { color: #6b3fd4; background: rgba(139,92,246,0.16); border-color: rgba(139,92,246,0.34); }

.th-btn { display: inline-flex; align-items: center; min-height: 34px; padding: 7px 15px; color: var(--text-secondary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 9px; font-size: 11px; font-weight: 650; cursor: pointer; transition: background 150ms ease, filter 150ms ease, opacity 150ms ease; }
.th-btn:hover:not(:disabled) { background: var(--surf-white); }
.th-btn:disabled { opacity: .5; cursor: not-allowed; }
.th-btn-primary { color: var(--accent-text); background: var(--accent); border-color: var(--accent-strong); }
.th-btn-primary:hover:not(:disabled) { filter: brightness(1.06); }
.th-btn-ghost { color: var(--text-primary); }
.th-btn-danger { color: #fff; background: var(--danger, #d55252); border-color: var(--brd-danger); }
.th-btn-danger:hover:not(:disabled) { filter: brightness(1.05); }
.th-btn-sm { min-height: 30px; padding: 5px 12px; font-size: 10px; }
.th-btn-mini { min-height: 26px; padding: 4px 10px; border-radius: 7px; font-size: 10px; }
.th-btn-del { color: var(--tx-danger2); background: var(--danger-soft); border: 1px solid var(--brd-8); cursor: pointer; }
.th-btn-del:hover { filter: brightness(0.97); }

.th-pager { display: flex; align-items: center; justify-content: center; gap: 12px; margin-top: 14px; }
.th-page-info { color: var(--text-secondary); font-size: 11px; font-family: var(--font-mono); }
.th-page-size { padding: 6px 10px; color: var(--text-primary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 8px; font-size: 11px; outline: none; }

.th-overlay { position: fixed; inset: 0; z-index: 2000; display: flex; align-items: center; justify-content: center; padding: 20px; overflow-y: auto; background: rgba(45,35,22,0.48); backdrop-filter: blur(12px) saturate(120%); -webkit-backdrop-filter: blur(12px) saturate(120%); }
.th-modal { position: relative; width: min(100%, 720px); max-height: calc(100dvh - 40px); display: flex; flex-direction: column; padding: 22px; background: var(--card-grad); border: 1px solid var(--brd-white); border-radius: 18px; box-shadow: inset 0 1px 0 var(--inset-hi), var(--shadow-lg); }
.th-modal-sm { width: min(100%, 440px); }
.th-modal-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; }
.th-modal-head h3 { margin: 0; font-size: 15px; font-weight: 760; }
.th-modal-close { width: 30px; height: 30px; color: var(--text-secondary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 8px; font-size: 18px; line-height: 1; cursor: pointer; }
.th-modal-controls { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; margin-bottom: 14px; padding: 11px 13px; background: var(--panel-muted); border: 1px solid var(--border-color); border-radius: 11px; }
.th-field-inline { display: inline-flex; align-items: center; gap: 6px; font-size: 10px; color: var(--text-secondary); }
.th-field-inline input { padding: 6px 8px; color: var(--text-primary); background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 7px; font-size: 10px; }
.th-report-sum { color: var(--text-tertiary); font-size: 10px; }
.th-report-sum strong { color: var(--text-primary); font-family: var(--font-mono); }
.th-modal-body { flex: 1; min-height: 0; overflow-y: auto; }
.th-modal-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 18px; }
.th-del-line { margin: 0 0 9px; font-size: 12px; line-height: 1.7; color: var(--text-secondary); overflow-wrap: anywhere; }
.th-del-line strong { color: var(--text-primary); }
.rep-count { display: inline-block; min-width: 26px; padding: 2px 8px; background: var(--surf-trans-m); border: 1px solid var(--border-color); border-radius: 7px; font-family: var(--font-mono); font-weight: 700; }
.rep-count.hot { color: var(--accent-text); background: var(--accent); border-color: var(--accent-strong); }

@media (max-width: 820px) {
  .th-query-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 560px) {
  .th-query-grid { grid-template-columns: 1fr; }
  .th-today { margin-left: 0; flex-basis: 100%; }
}
</style>
