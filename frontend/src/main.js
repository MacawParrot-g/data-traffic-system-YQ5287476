import { createApp } from 'vue'
import App from './App.vue'
import { useTheme } from './composables/useTheme.js'

// 挂载前先应用已保存的主题，避免首屏闪一下默认配色
useTheme().initTheme()

createApp(App).mount('#app')
