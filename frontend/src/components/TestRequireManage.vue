<template>
  <div class="tr-page">
    <div class="tr-header">
      <div class="tr-heading">
        <span class="page-eyebrow">TEST REQUIRE</span>
        <h2>测试要求管理</h2>
        <span class="tr-header-sub">评级 A/B/C 时「测试要求」下拉可选的内容库，由所有用户共同维护，内容本身即主键（自动去重）</span>
      </div>
      <span class="header-code">test_require</span>
    </div>

    <div class="tr-add-card">
      <div class="tr-card-title">新增条目</div>
      <div class="tr-add-row">
        <div class="filter-field tr-add-content">
          <label>内容</label>
          <input v-model="addForm.content" class="filter-input" maxlength="500" placeholder="输入测试要求内容，作为下拉选项展示" @keyup.enter="handleAdd" />
        </div>
        <div class="filter-field">
          <label>记录人（不可修改）</label>
          <input :value="recorder" class="filter-input writer-input" disabled />
        </div>
        <button class="btn-search" @click="handleAdd" :disabled="adding">
          {{ adding ? '提交中...' : '新增' }}
        </button>
      </div>
      <div v-if="addMsg" class="tr-feedback" :class="addMsgOk ? 'tr-ok' : 'tr-err'">{{ addMsg }}</div>
    </div>

    <div class="tr-filter">
      <div class="filter-row">
        <div class="filter-field">
          <label>内容关键字</label>
          <input v-model="filters.keyword" class="filter-input" placeholder="模糊搜索内容" @keyup.enter="doSearch(true)" />
        </div>
        <div class="filter-field">
          <label>记录人</label>
          <input v-model="filters.recorder" class="filter-input" placeholder="输入记录人姓名" @keyup.enter="doSearch(true)" />
        </div>
        <div class="filter-actions">
          <button class="btn-search" @click="doSearch(true)" :disabled="loading">
            {{ loading ? '查询中...' : '查询' }}
          </button>
          <button class="btn-reset" @click="resetFilters">重置</button>
        </div>
      </div>
    </div>

    <div v-if="queried" class="result-bar">
      <span class="result-indicator"></span>
      <span>共 <strong>{{ total }}</strong> 条记录 · 第 {{ currentPage }}/{{ totalPages }} 页</span>
    </div>

    <div v-if="loading && list.length === 0" class="state-block">
      <div class="state-spinner"></div>
      <div class="state-text">正在查询...</div>
    </div>

    <div v-if="!loading && queried && list.length === 0" class="state-block">
      <div class="state-text">还没有测试要求记录，在上方新增第一条吧</div>
    </div>

    <div v-if="list.length > 0" class="tr-table-wrap">
      <table class="tr-table">
        <thead>
        <tr>
          <th>#</th>
          <th>内容</th>
          <th>记录人</th>
          <th>操作</th>
        </tr>
        </thead>
        <tbody>
        <tr v-for="(item, idx) in list" :key="item.content" :class="{ 'row-editing': editingKey === item.content }">
          <td class="cell-index">{{ (currentPage - 1) * pageSize + idx + 1 }}</td>
          <td class="cell-content">
            <span v-if="editingKey !== item.content">{{ item.content }}</span>
            <input v-else v-model="editForm.content" class="edit-input" placeholder="内容" maxlength="500" @keyup.enter="handleUpdate" />
          </td>
          <td class="cell-recorder">{{ item.recorder || '-' }}</td>
          <td class="cell-actions">
            <template v-if="editingKey !== item.content">
              <button class="btn-sm btn-edit" @click="startEdit(item)">编辑</button>
              <button class="btn-sm btn-del" @click="handleDelete(item)">删除</button>
            </template>
            <template v-else>
              <button class="btn-sm btn-save" @click="handleUpdate" :disabled="saving">
                {{ saving ? '保存中...' : '保存' }}
              </button>
              <button class="btn-sm btn-cancel" @click="cancelEdit">取消</button>
            </template>
          </td>
        </tr>
        </tbody>
      </table>
    </div>

    <div v-if="total > pageSize" class="pagination">
      <button class="page-btn" :disabled="currentPage <= 1" @click="prevPage">‹ 上一页</button>
      <span class="page-info">第 {{ currentPage }} / {{ totalPages }} 页</span>
      <button class="page-btn" :disabled="currentPage >= totalPages" @click="nextPage">下一页 ›</button>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import {
  testRequireSearch, testRequireAdd,
  testRequireUpdate, testRequireDelete
} from '../api/index.js'

const emit = defineEmits(['error'])

const recorder = localStorage.getItem('userName') || ''

const addForm = reactive({ content: '' })
const adding = ref(false)
const addMsg = ref('')
const addMsgOk = ref(false)

const filters = reactive({ keyword: '', recorder: '' })
const list = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(15)
const loading = ref(false)
const queried = ref(false)
const saving = ref(false)

const editingKey = ref(null)
const editForm = reactive({ content: '' })

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

async function doSearch(resetPage = false) {
  if (resetPage) currentPage.value = 1
  loading.value = true
  queried.value = true
  try {
    const json = await testRequireSearch({
      keyword: filters.keyword.trim() || null,
      recorder: filters.recorder.trim() || null,
      page: currentPage.value,
      size: pageSize.value
    })
    if (json.success && json.data) {
      list.value = json.data.list || []
      total.value = json.data.total || 0
    } else {
      emit('error', json.message || '查询失败')
      list.value = []
      total.value = 0
    }
  } catch (e) {
    emit('error', '查询请求失败：' + e.message)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.keyword = ''
  filters.recorder = ''
  doSearch(true)
}

async function handleAdd() {
  addMsg.value = ''
  if (!addForm.content.trim()) { addMsgOk.value = false; addMsg.value = '内容不能为空'; return }
  adding.value = true
  try {
    const json = await testRequireAdd(addForm.content.trim())
    if (json.success) {
      addMsgOk.value = true
      addMsg.value = '新增成功'
      addForm.content = ''
      await doSearch()
    } else {
      addMsgOk.value = false
      addMsg.value = json.message || '新增失败'
    }
  } catch (e) {
    addMsgOk.value = false
    addMsg.value = '新增请求失败：' + e.message
  } finally {
    adding.value = false
  }
}

function startEdit(item) {
  editingKey.value = item.content
  editForm.content = item.content
}

function cancelEdit() {
  editingKey.value = null
  editForm.content = ''
}

async function handleUpdate() {
  if (!editForm.content.trim()) { emit('error', '内容不能为空'); return }
  saving.value = true
  try {
    const json = await testRequireUpdate(editingKey.value, editForm.content.trim())
    if (json.success) {
      cancelEdit()
      await doSearch()
    } else {
      emit('error', json.message || '更新失败')
    }
  } catch (e) {
    emit('error', '更新请求失败：' + e.message)
  } finally {
    saving.value = false
  }
}

async function handleDelete(item) {
  if (!confirm(`确定要删除该条测试要求吗？\n内容: ${item.content}\n记录人: ${item.recorder || '-'}\n\n此操作不可撤销。`)) return
  try {
    const json = await testRequireDelete(item.content)
    if (json.success) {
      await doSearch()
    } else {
      emit('error', json.message || '删除失败')
    }
  } catch (e) {
    emit('error', '删除请求失败：' + e.message)
  }
}

function prevPage() { if (currentPage.value > 1) { currentPage.value--; doSearch() } }
function nextPage() { if (currentPage.value < totalPages.value) { currentPage.value++; doSearch() } }

onMounted(() => { doSearch(true) })
</script>

<style scoped>
.tr-page,
.tr-page * { box-sizing: border-box; }
.tr-page { width: 100%; max-width: 1400px; margin: 0 auto; padding-bottom: 36px; color: var(--text-primary); font-family: var(--font-sans); }
.tr-page button,
.tr-page input { font-family: inherit; }
.tr-header { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; margin-bottom: 18px; padding-bottom: 17px; border-bottom: 1px solid var(--border-color); }
.tr-heading { min-width: 0; }
.page-eyebrow { display: block; margin-bottom: 7px; color: var(--accent); font-family: var(--font-mono); font-size: 10px; font-weight: 700; letter-spacing: .12em; }
.tr-header h2 { margin: 0; color: var(--text-primary); font-size: 23px; font-weight: 700; letter-spacing: -.025em; }
.tr-header-sub { display: block; max-width: 900px; margin-top: 7px; color: var(--text-secondary); font-size: 12px; line-height: 1.55; overflow-wrap: anywhere; }
.header-code { flex: 0 0 auto; color: var(--text-tertiary); font-family: var(--font-mono); font-size: 10px; letter-spacing: .08em; }
.tr-add-card { padding: 17px; margin-bottom: 14px; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: var(--radius-lg); box-shadow: var(--shadow-sm), inset 0 1px 0 var(--inset-hi); }
.tr-card-title { color: var(--text-primary); font-size: 13px; font-weight: 700; margin-bottom: 14px; }
.tr-add-row { display: flex; align-items: flex-end; flex-wrap: wrap; gap: 10px; }
.filter-field { display: flex; flex: 0 1 170px; min-width: 0; flex-direction: column; gap: 6px; }
.filter-field label { color: var(--text-secondary); font-size: 10px; font-weight: 600; line-height: 1.4; }
.tr-add-content { flex: 1 1 320px; }
.filter-input { width: 100%; min-width: 0; height: 38px; padding: 0 11px; color: var(--text-primary); background: var(--surf-2); border: 1px solid var(--border-color); border-radius: var(--radius); outline: none; font-size: 12px; transition: border-color .16s ease, box-shadow .16s ease, background .16s ease; }
.filter-input::placeholder { color: var(--text-tertiary); }
.filter-input:hover { border-color: var(--accent-light); }
.filter-input:focus { background: var(--surf-white); border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.writer-input { color: var(--text-tertiary); background: var(--surf-beige); cursor: not-allowed; }
.tr-feedback { display: flex; align-items: center; gap: 7px; margin-top: 12px; padding: 9px 11px; border: 1px solid; border-radius: var(--radius); font-size: 11px; font-weight: 550; line-height: 1.5; overflow-wrap: anywhere; }
.tr-feedback::before { flex: 0 0 auto; width: 6px; height: 6px; background: currentColor; border-radius: 50%; content: ""; }
.tr-ok { color: var(--tx-ok2); background: var(--surf-4); border-color: var(--brd-7); }
.tr-err { color: var(--danger); background: var(--surf-7); border-color: var(--brd-9); }
.tr-filter { position: relative; isolation: isolate; margin-bottom: 16px; padding: 16px; background: var(--surf-trans-m); border: 1px solid rgba(215,227,225,.9); border-radius: var(--radius-lg); box-shadow: var(--shadow-sm), inset 0 1px 0 var(--inset-hi); backdrop-filter: blur(14px) saturate(120%); -webkit-backdrop-filter: blur(14px) saturate(120%); }
.filter-row { display: flex; align-items: flex-end; flex-wrap: wrap; gap: 10px; }
.filter-row .filter-field { flex: 1 1 200px; }
.filter-actions { display: flex; flex: 0 0 auto; gap: 7px; }
.btn-search,
.btn-reset,
.page-btn,
.btn-sm { display: inline-flex; align-items: center; justify-content: center; border: 1px solid transparent; border-radius: var(--radius); outline: none; font-size: 12px; font-weight: 600; white-space: nowrap; cursor: pointer; transition: background .16s ease, border-color .16s ease, color .16s ease, box-shadow .16s ease; }
.btn-search,
.btn-reset { min-height: 38px; padding: 8px 16px; }
.btn-search { color: var(--accent-text); background: var(--accent); border-color: var(--accent); box-shadow: inset 0 1px 0 var(--inset-hi); }
.btn-search:hover:not(:disabled) { background: var(--accent-strong); border-color: var(--accent-strong); }
.btn-reset { color: var(--text-secondary); background: var(--surf-white); border-color: var(--border-color); }
.btn-reset:hover { color: var(--accent-strong); background: var(--accent-soft); border-color: var(--accent-light); }
.btn-search:focus-visible,
.btn-reset:focus-visible,
.page-btn:focus-visible,
.btn-sm:focus-visible { box-shadow: 0 0 0 3px var(--accent-soft); }
.btn-search:disabled,
.page-btn:disabled,
.btn-sm:disabled { opacity: .45; cursor: not-allowed; }
.result-bar { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin: 0 2px 12px; color: var(--text-secondary); font-size: 11px; }
.result-bar strong { margin: 0 2px; color: var(--accent-strong); font-family: var(--font-mono); font-size: 14px; }
.result-indicator { width: 6px; height: 6px; background: var(--accent); border-radius: 50%; }
.state-block { display: flex; min-height: 220px; align-items: center; justify-content: center; flex-direction: column; padding: 38px 20px; background: var(--bg-card); border: 1px dashed var(--border-color); border-radius: var(--radius-lg); text-align: center; }
.state-spinner { width: 28px; height: 28px; margin-bottom: 13px; border: 2px solid var(--accent-soft); border-top-color: var(--accent); border-radius: 50%; animation: tr-spin .75s linear infinite; }
@keyframes tr-spin { to { transform: rotate(360deg); } }
.state-text { margin-top: 7px; color: var(--text-tertiary); font-size: 12px; }
.tr-table-wrap { max-width: 100%; overflow-x: auto; overscroll-behavior-x: contain; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: var(--radius-lg); box-shadow: var(--shadow-sm); }
.tr-table { width: 100%; min-width: 720px; border-collapse: separate; border-spacing: 0; color: var(--text-primary); font-size: 12px; text-align: left; }
.tr-table th { height: 38px; padding: 9px 13px; color: var(--text-secondary); background: var(--surf-6); border-bottom: 1px solid var(--border-color); font-size: 10px; font-weight: 650; letter-spacing: .035em; white-space: nowrap; }
.tr-table td { min-height: 46px; padding: 10px 13px; color: var(--text-primary); background: var(--bg-card); border-bottom: 1px solid var(--surf-6); vertical-align: middle; transition: background .14s ease; }
.tr-table tbody tr:last-child td { border-bottom: 0; }
.tr-table tbody tr:hover td { background: var(--surf-3); }
.tr-table tbody tr.row-editing td { background: var(--accent-soft); }
.cell-index { width: 48px; color: var(--text-tertiary) !important; font-family: var(--font-mono); font-size: 10px; text-align: center; }
.cell-content { min-width: 300px; max-width: 620px; color: var(--text-secondary) !important; line-height: 1.6; overflow-wrap: anywhere; }
.cell-recorder { width: 140px; color: var(--text-tertiary) !important; font-size: 11px; white-space: nowrap; }
.cell-actions { min-width: 138px; white-space: nowrap; }
.edit-input { height: 30px; padding: 4px 8px; color: var(--text-primary); background: var(--surf-white); border: 1px solid var(--accent); border-radius: 7px; outline: none; font-size: 11px; width: min(100%, 420px); }
.edit-input:focus { box-shadow: 0 0 0 3px var(--focus-ring); }
.btn-sm { min-height: 29px; margin-right: 5px; padding: 4px 9px; font-size: 11px; }
.btn-sm:last-child { margin-right: 0; }
.btn-edit { color: var(--accent-strong); background: var(--accent-soft); border-color: var(--accent-light); }
.btn-edit:hover { background: var(--accent-light); }
.btn-del { color: var(--danger); background: transparent; border-color: transparent; }
.btn-del:hover { background: var(--surf-7); border-color: var(--brd-9); }
.btn-save { color: var(--accent-text); background: var(--accent); border-color: var(--accent); }
.btn-cancel { color: var(--text-secondary); background: var(--surf-white); border-color: var(--border-color); }
.pagination { display: flex; align-items: center; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 16px; }
.page-btn { min-height: 34px; padding: 6px 14px; color: var(--text-secondary); background: var(--bg-card); border-color: var(--border-color); }
.page-btn:hover:not(:disabled) { color: var(--accent-strong); background: var(--accent-soft); border-color: var(--accent-light); }
.page-info { color: var(--text-secondary); font-family: var(--font-mono); font-size: 11px; }
@media (max-width: 700px) {
  .tr-header { align-items: flex-start; }
  .header-code { display: none; }
  .tr-add-card,
  .tr-filter { padding: 14px; }
  .tr-add-row .filter-field,
  .filter-row .filter-field { flex: 1 1 calc(50% - 6px); }
  .tr-add-content { flex-basis: 100%; }
  .tr-add-row > .btn-search { flex: 1; }
  .filter-actions { width: 100%; margin-top: 2px; }
  .filter-actions .btn-search { flex: 1; }
}
@media (max-width: 480px) {
  .tr-header h2 { font-size: 21px; }
  .tr-add-card,
  .tr-filter { padding: 13px; border-radius: var(--radius); }
  .tr-add-row .filter-field,
  .filter-row .filter-field { flex-basis: 100%; }
  .filter-actions .btn-reset { min-width: 82px; }
  .state-block { min-height: 200px; }
  .page-info { width: 100%; order: -1; text-align: center; }
}
@supports not ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px))) {
  .tr-filter { background: var(--bg-card); }
}
@media (prefers-reduced-motion: reduce) {
  .tr-page * { animation-duration: .01ms !important; animation-iteration-count: 1 !important; transition-duration: .01ms !important; }
}
</style>
