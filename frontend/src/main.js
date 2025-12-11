// frontend\src\main.js
import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { createPinia } from 'pinia'

// 引入 Element Plus（全局引入，简单粗暴）
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'

// 引入 axios
import axios from 'axios'

const app = createApp(App)

// 挂载 Element Plus
app.use(ElementPlus)

// 挂载 Pinia 和 Router
app.use(createPinia())
app.use(router)

// 挂载 axios 和 API 基础路径（注意路径不要带多余前缀！）
app.config.globalProperties.$axios = axios
// ⚠️ 关键：根据你实际后端接口调整，不要包含 /forum
app.config.globalProperties.$FdForum = 'http://localhost:8080/fastgptApi/forum/' // 示例

app.mount('#app')