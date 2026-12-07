import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/dist/locale/zh-cn.mjs'
import App from './App.vue'
import router from './router'
import './assets/main.css'

// 创建 Vue 应用并注册插件
const app = createApp(App)
app.use(createPinia())   // 状态管理
app.use(router)          // 路由
app.use(ElementPlus, { locale: zhCn }) // Element Plus 中文
app.mount('#app')
