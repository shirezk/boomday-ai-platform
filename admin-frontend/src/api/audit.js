import request from '../utils/request'

// 复核队列分页
export function pageAuditRecords(params) {
  return request.get('/admin/audit/records', { params })
}

// 审核记录详情
export function getAuditRecordDetail(id) {
  return request.get(`/admin/audit/records/${id}`)
}

// 复核操作(单条)
export function reviewAuditRecord(id, data) {
  return request.post(`/admin/audit/records/${id}/review`, data)
}

// 批量复核
export function batchReviewAuditRecords(data) {
  return request.post('/admin/audit/records/batch-review', data)
}

// 审核规则列表
export function getAuditRules(params) {
  return request.get('/admin/audit/rules', { params })
}

// 更新审核规则
export function updateAuditRule(id, data) {
  return request.put(`/admin/audit/rules/${id}`, data)
}

// 新增审核规则
export function createAuditRule(data) {
  return request.post('/admin/audit/rules', data)
}

// 启用/禁用审核规则
export function toggleAuditRule(id, enabled) {
  return request.patch(`/admin/audit/rules/${id}/enabled`, null, { params: { enabled } })
}

// 删除审核规则
export function deleteAuditRule(id) {
  return request.delete(`/admin/audit/rules/${id}`)
}

// A4 申诉单分页
export function pageAuditAppeals(params) {
  return request.get('/admin/audit/appeals', { params })
}

// A4 处理申诉
export function handleAuditAppeal(id, data) {
  return request.post(`/admin/audit/appeals/${id}/handle`, data)
}
