import axios from 'axios'
import { ElMessage } from 'element-plus'

const service = axios.create({
  baseURL: '/api',
  timeout: 180000
})

// 登录/注册接口本身返回 401 时不应触发全局登录失效流程
const PUBLIC_URLS = ['/user/login', '/user/register']

function isPublicApi(url) {
  return PUBLIC_URLS.some((u) => (url || '').startsWith(u))
}

// 存在待支付订单时，提示后自动跳转订单中心，便于用户继续支付或取消
function notifyPendingOrder(message) {
  if (message && String(message).includes('待支付订单')) {
    window.dispatchEvent(new CustomEvent('order:pending'))
  }
}

// 登录态失效：清除本地令牌并广播事件，由 App.vue 统一弹出登录框（与路由守卫策略保持一致）
function handleUnauthorized() {
  localStorage.removeItem('user_token')
  window.dispatchEvent(new CustomEvent('auth:unauthorized'))
}

// 统一错误文案：避免把 Network Error / status code 等英文技术信息直接暴露给用户
function normalizeMessage(message) {
  const text = message == null ? '' : String(message).trim()
  if (!text) return '请求失败，请稍后重试'
  if (/Network Error/i.test(text)) return '网络异常，请检查网络后重试'
  if (/timeout/i.test(text)) return '请求超时，请稍后重试'
  if (/status code 5\d\d/i.test(text)) return '服务暂时不可用，请稍后重试'
  if (/status code 4\d\d/i.test(text)) return '请求失败，请检查后重试'
  if (/Failed to fetch/i.test(text)) return '网络异常，请检查网络后重试'
  return text
}

// 同一错误在 1.5 秒内只提示一次，避免拦截器与页面 catch 重复弹 toast
let lastNotify = { text: '', at: 0 }
function notifyError(message) {
  const text = normalizeMessage(message)
  if (text === lastNotify.text && Date.now() - lastNotify.at < 1500) return
  lastNotify = { text, at: Date.now() }
  ElMessage.error(text)
}

service.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('user_token')
    if (token && !isPublicApi(config.url)) {
      config.headers.Authorization = 'Bearer ' + token
    }
    return config
  },
  (error) => Promise.reject(error)
)

service.interceptors.response.use(
  (response) => {
    // 文件流（ZIP/图片下载）直接返回 Blob，不按业务 JSON 解析
    if (response.config && response.config.responseType === 'blob') {
      return response.data
    }
    const res = response.data
    if (res.code !== 200) {
      const hasToken = !!localStorage.getItem('user_token')
      const isAuthApi = isPublicApi(response.config && response.config.url)
      // 游客请求受保护接口时只弹登录框，不再额外报错；登录/注册接口的失败必须提示
      // silent 标记用于非关键接口静默失败
      if (!(res.code === 401 && !hasToken && !isAuthApi) && !(response.config && response.config.silent)) {
        notifyError(res.message || '请求失败')
      }
      notifyPendingOrder(res.message)
      // 仅登录态失效才清理并弹登录框；游客访问受保护接口保持静默，避免首次体验被打断
      if (res.code === 401 && hasToken && !isPublicApi(response.config && response.config.url)) {
        handleUnauthorized()
      }
      const err = new Error(res.message || '请求失败')
      err.__notified = true
      // 同时暴露 HTTP 状态与业务 code，便于调用方按 403/业务码做差异化处理
      err.status = response.status
      err.code = res.code
      return Promise.reject(err)
    }
    return res.data
  },
  (error) => {
    const status = error.response ? error.response.status : 0
    const respData = error.response ? error.response.data : null
    const message = respData && respData.message ? respData.message : error.message || '请求失败'
    const hasToken = !!localStorage.getItem('user_token')
    const isAuthApi = isPublicApi(error.config && error.config.url)
    // 登录/注册失败即使没有 token 也要提示；其余游客 401 保持静默
    if (!(status === 401 && !hasToken && !isAuthApi) && !(error.config && error.config.silent)) {
      notifyError(message)
    }
    notifyPendingOrder(message)
    // 401 为登录态失效；403 仅表示无权限，不清除令牌
    if (status === 401 && hasToken && !isPublicApi(error.config && error.config.url)) {
      handleUnauthorized()
    }
    error.__notified = true
    // 补充统一的错误标识：status 为 HTTP 状态，code 优先取后端业务码
    error.status = status
    error.code = respData && respData.code != null ? respData.code : status
    return Promise.reject(error)
  }
)

export default service
