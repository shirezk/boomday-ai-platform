import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'

const service = axios.create({
  baseURL: '/api',
  timeout: 60000
})

service.interceptors.request.use(
  (config) => {
    const publicUrls = ['/admin/login']
    const isPublicUrl = publicUrls.some((url) => config.url === url)
    const token = localStorage.getItem('admin_token')
    if (token && !isPublicUrl) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

service.interceptors.response.use(
  (response) => {
    // 文件下载直接返回二进制，避免被 JSON 拦截器误判
    if (response.config && response.config.responseType === 'blob') {
      return response.data
    }
    const res = response.data
    if (res.code === 200) {
      return res
    }
    if (res.code === 401 || res.code === 403) {
      handleAuthError(res.message)
      return Promise.reject(new Error(res.message || 'Error'))
    }
    ElMessage.error(res.message || '请求失败')
    return Promise.reject(new Error(res.message || 'Error'))
  },
  (error) => {
    const status = error.response ? error.response.status : 0
    const data = error.response ? error.response.data : null
    const msg = (data && data.message) || error.message || '请求失败'
    if (status === 401 || status === 403) {
      handleAuthError(msg)
    } else {
      ElMessage.error(msg)
    }
    return Promise.reject(error)
  }
)

function handleAuthError(msg) {
  ElMessage.error(msg || '登录状态已失效，请重新登录')
  localStorage.removeItem('admin_token')
  if (router.currentRoute.value.path !== '/login') {
    router.replace('/login')
  }
}

export default service
