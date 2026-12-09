import request from '../utils/request'

/* ============================================================
 * 内容效果：CSV 导入 + 看板
 * ========================================================== */

// 导入平台效果 CSV
export function importContentMetrics(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request({
    url: '/user/content-metrics/import',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

// 内容效果看板
export function getContentMetricDashboard(params) {
  return request({
    url: '/user/content-metrics/dashboard',
    method: 'get',
    params
  })
}

// A11 最佳发布时间建议
export function getBestPublishHours(days = 30) {
  return request({
    url: '/user/content-metrics/best-publish-hours',
    method: 'get',
    params: { days }
  })
}

// 手动同步效果数据（复用后端指标回收任务）
export function syncContentMetrics() {
  return request({
    url: '/user/content-metrics/sync',
    method: 'post'
  })
}
