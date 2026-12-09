import request from '../utils/request'

// 操作日志列表
export function getLogList(params) {
  return request.get('/admin/logs', { params })
}

// 日志详情
export function getLogDetail(id) {
  return request.get(`/admin/logs/${id}`)
}

// 导出操作日志 CSV
export function exportLogs(params) {
  return request.get('/admin/logs/export', { params, responseType: 'blob' })
}
