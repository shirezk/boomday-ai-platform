import request from '../utils/request'

// 敏感词列表
export function getSensitiveWords(params) {
  return request.get('/admin/content-safety/sensitive-words', { params })
}

// 添加敏感词
export function addSensitiveWord(data) {
  return request.post('/admin/content-safety/sensitive-words', data)
}

// 编辑敏感词
export function updateSensitiveWord(id, data) {
  return request.put(`/admin/content-safety/sensitive-words/${id}`, data)
}

// 启停敏感词
export function toggleSensitiveWord(id, enabled) {
  return request.patch(`/admin/content-safety/sensitive-words/${id}/enabled`, null, {
    params: { enabled }
  })
}

// 批量导入敏感词
export function batchImportSensitiveWords(data) {
  return request.post('/admin/content-safety/sensitive-words/batch-import', data)
}

// 删除敏感词
export function deleteSensitiveWord(id) {
  return request.delete(`/admin/content-safety/sensitive-words/${id}`)
}

// 举报列表（服务端分页）
export function getReports(params) {
  return request.get('/admin/content-safety/reports', { params })
}

// 举报统计
export function getReportStats() {
  return request.get('/admin/content-safety/reports/stats')
}

// 处理举报
export function handleReport(id, data) {
  return request.put(`/admin/content-safety/reports/${id}/handle`, data)
}
