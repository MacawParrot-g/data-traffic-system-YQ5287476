<template>
  <Teleport to="body">
    <div class="pcd-overlay" v-if="visible" @click.self="handleCancel">
      <div class="pcd-box" role="dialog" aria-modal="true">
        <div class="pcd-title">{{ title }}</div>
        <div class="pcd-desc" v-html="safeDesc"></div>
        <input
            ref="inputRef"
            class="pcd-input"
            type="password"
            v-model="pwd"
            placeholder="请输入当前账户的登录密码"
            autocomplete="off"
            @keyup.enter="handleConfirm"
        />
        <div v-if="error" class="pcd-error">{{ error }}</div>
        <div class="pcd-actions">
          <button class="pcd-btn pcd-btn-primary" @click="handleConfirm" :disabled="submitting">
            {{ submitting ? '验证中...' : confirmText }}
          </button>
          <button class="pcd-btn pcd-btn-ghost" @click="handleCancel" :disabled="submitting">取消</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup>
import { ref, watch, nextTick, computed } from 'vue'
import DOMPurify from 'dompurify'
import { verifyPassword } from '../api/index.js'

const props = defineProps({
  visible: { type: Boolean, default: false },
  title: { type: String, default: '强制确认：数据即将丢失' },
  desc: {
    type: String,
    default: '刷新会清除当前页面尚未入库的测试数据，且不可撤销。<br />为防止误操作，请输入当前账户的登录密码以继续。'
  },
  confirmText: { type: String, default: '验证并刷新' }
})

// desc 是对外暴露的 prop，渲染前一律经 DOMPurify 消毒，保留 <br> 换行但剥离脚本/事件，防 v-html XSS
const safeDesc = computed(() => DOMPurify.sanitize(props.desc || '', { ALLOWED_TAGS: ['br'], ALLOWED_ATTR: [] }))

const emit = defineEmits(['confirm', 'cancel'])

const pwd = ref('')
const error = ref('')
const submitting = ref(false)
const inputRef = ref(null)

watch(() => props.visible, (v) => {
  if (v) {
    pwd.value = ''
    error.value = ''
    submitting.value = false
    nextTick(() => { inputRef.value && inputRef.value.focus() })
  }
})

function handleCancel() {
  if (submitting.value) return
  emit('cancel')
}

async function handleConfirm() {
  if (submitting.value) return
  if (!pwd.value) { error.value = '请输入登录密码'; return }
  submitting.value = true
  error.value = ''
  try {
    const json = await verifyPassword(pwd.value)
    if (json && json.success) {
      pwd.value = ''
      error.value = ''
      emit('confirm')
    } else {
      error.value = (json && json.message) || '密码校验失败'
    }
  } catch (e) {
    error.value = '校验请求失败：' + (e && e.message ? e.message : '网络异常')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.pcd-overlay {
  position: fixed;
  inset: 0;
  z-index: 2400;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  overflow-y: auto;
  background: rgba(45,35,22,0.48);
  backdrop-filter: blur(12px) saturate(120%);
  -webkit-backdrop-filter: blur(12px) saturate(120%);
  animation: pcd-fade 200ms ease both;
}
.pcd-box {
  position: relative;
  width: min(100%, 440px);
  max-height: calc(100dvh - 40px);
  padding: 24px;
  overflow-y: auto;
  color: var(--text-primary);
  text-align: left;
  background: var(--card-grad);
  border: 1px solid var(--brd-white);
  border-radius: 20px;
  box-shadow: inset 0 1px 0 var(--inset-hi), var(--shadow-lg);
  backdrop-filter: blur(26px) saturate(140%);
  -webkit-backdrop-filter: blur(26px) saturate(140%);
  animation: pcd-pop 260ms cubic-bezier(.22,.61,.36,1) both;
}
.pcd-box::before { content: ''; position: absolute; inset: 0 20% auto; height: 1px; background: var(--accent-light); opacity: 0.75; }
.pcd-title { margin-bottom: 8px; color: var(--text-primary); font-size: 17px; line-height: 1.5; font-weight: 750; }
.pcd-desc { margin-bottom: 16px; color: var(--text-secondary); font-size: 11px; line-height: 1.8; }
.pcd-input {
  width: 100%;
  min-height: 40px;
  margin: 3px 0 12px;
  padding: 9px 11px;
  color: var(--text-primary);
  background: var(--surf-trans-m);
  border: 1px solid var(--border-color);
  border-radius: 9px;
  outline: none;
  font-size: 12px;
}
.pcd-input:focus { border-color: var(--danger); box-shadow: 0 0 0 3px rgba(213,82,82,0.1); }
.pcd-error { margin: -5px 0 13px; color: var(--tx-danger); font-size: 10px; font-weight: 600; }
.pcd-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 8px; }
.pcd-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 38px;
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 10px;
  font-size: 11px;
  line-height: 1.4;
  font-weight: 650;
  white-space: nowrap;
  cursor: pointer;
  transition: transform 160ms ease, box-shadow 160ms ease, background 160ms ease;
}
.pcd-btn:hover:not(:disabled) { transform: translateY(-1px); box-shadow: var(--shadow-md); }
.pcd-btn:disabled { opacity: 0.6; cursor: not-allowed; }
.pcd-btn-primary { color: #fff; background: var(--danger); border-color: var(--danger); }
.pcd-btn-ghost { color: var(--text-secondary); background: var(--surf-trans-m); border-color: var(--border-color); }
@media (max-width: 480px) {
  .pcd-overlay { align-items: flex-start; padding: 14px; }
  .pcd-box { max-height: calc(100dvh - 28px); margin: auto 0; padding: 20px; border-radius: 17px; }
  .pcd-actions { flex-direction: column; }
  .pcd-actions .pcd-btn { width: 100%; }
}
@keyframes pcd-fade { from { opacity: 0 } to { opacity: 1 } }
@keyframes pcd-pop { from { opacity: 0; transform: translateY(10px) scale(.97) } to { opacity: 1; transform: translateY(0) scale(1) } }
@media (prefers-reduced-motion: reduce) {
  .pcd-overlay, .pcd-box { animation: none; }
}
</style>
