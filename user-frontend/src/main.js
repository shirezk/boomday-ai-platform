import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElLoading, ElMessage } from 'element-plus'
// 按需引入组件后，以服务方式调用的组件需要手动引入样式
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/notification/style/css'
import 'element-plus/es/components/loading/style/css'
import App from './App.vue'
import router from './router'
import './style.css'
import './styles/responsive.css'

// 全局错误去重：请求拦截器与页面 catch 可能提示同一错误，只保留一次
const originalError = ElMessage.error
let lastErrorText = ''
let lastErrorAt = 0
ElMessage.error = (options) => {
  const text = typeof options === 'string' ? options : options?.message
  if (text && text === lastErrorText && Date.now() - lastErrorAt < 1500) {
    return
  }
  if (text) {
    lastErrorText = text
    lastErrorAt = Date.now()
  }
  return originalError(options)
}

const app = createApp(App)

app.use(createPinia())
app.use(router)
// 注册 v-loading 指令（按需引入后不再由 ElementPlus 全量插件注册）
app.use(ElLoading)

app.mount('#app')
