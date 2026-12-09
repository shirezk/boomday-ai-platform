import request from '../utils/request'

// 模板列表(含待审核)
export function listMarketTemplates(params) {
  return request.get('/admin/market/templates', { params })
}

// 创建模板
export function createMarketTemplate(data) {
  return request.post('/admin/market/templates', data)
}

// 更新模板
export function updateMarketTemplate(id, data) {
  return request.put(`/admin/market/templates/${id}`, data)
}

// 删除模板
export function deleteMarketTemplate(id) {
  return request.delete(`/admin/market/templates/${id}`)
}

// 设为推荐
export function toggleTemplateRecommend(id) {
  return request.put(`/admin/market/templates/${id}/recommend`)
}

// 统计
export function getMarketStats() {
  return request.get('/admin/market/stats')
}

// 模板效果榜
export function getTemplateEffectRanking(limit = 10) {
  return request.get('/admin/market/templates/effect-ranking', { params: { limit } })
}

// B13 模板效果详情
export function getTemplateEffect(id) {
  return request.get(`/admin/market/templates/${id}/effect`)
}

// 审核模板（decision: published/rejected，note 为审核备注）
export function auditMarketTemplate(id, decision, note) {
  return request.post(`/admin/market/templates/${id}/audit`, null, {
    params: { decision, note: note || '' }
  })
}

// 模板版本历史
export function getTemplateVersions(id) {
  return request.get(`/admin/market/templates/${id}/versions`)
}

// 回滚模板到指定版本
export function rollbackTemplate(id, targetVersion) {
  return request.post(`/admin/market/templates/${id}/rollback`, null, {
    params: { targetVersion }
  })
}
