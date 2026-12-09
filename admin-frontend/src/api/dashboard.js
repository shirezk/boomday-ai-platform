import request from '../utils/request'

export function getDashboardStats() {
  return request.get('/admin/dashboard/stats')
}

export function getDashboardCharts() {
  return request.get('/admin/dashboard/charts')
}

// 核心指标总览
export function getDashboardOverview() {
  return request.get('/admin/dashboard/overview')
}

// 模块使用占比
export function getModuleStats() {
  return request.get('/admin/dashboard/module-stats')
}

// 任务趋势(近30天)
export function getTaskTrend() {
  return request.get('/admin/dashboard/task-trend')
}

// 模型健康状态
export function getModelHealthOverview() {
  return request.get('/admin/dashboard/model-health')
}

// 队列状态
export function getQueueStatus() {
  return request.get('/admin/dashboard/queue-status')
}

// 最近告警列表
export function getRecentAlerts() {
  return request.get('/admin/dashboard/alerts')
}

// 系统状态(健康百分比+在线用户数)
export function getSystemStatus() {
  return request.get('/admin/dashboard/system-status')
}
