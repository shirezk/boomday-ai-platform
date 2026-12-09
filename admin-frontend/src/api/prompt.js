import request from '../utils/request'

export function pagePrompts(params) {
  return request.get('/admin/prompts', { params })
}

export function createPrompt(data) {
  return request.post('/admin/prompts', data)
}

export function updatePrompt(id, data) {
  return request.put(`/admin/prompts/${id}`, data)
}

export function deletePrompt(id) {
  return request.delete(`/admin/prompts/${id}`)
}

export function updatePromptStatus(id, enabled) {
  return request.patch(`/admin/prompts/${id}/status`, null, { params: { enabled } })
}

// 发布状态: draft 草稿 / published 已发布 / offline 已下线
export function updatePromptPublishStatus(id, status) {
  return request.patch(`/admin/prompts/${id}/publish-status`, null, { params: { status } })
}

export function getPromptVersions(promptId) {
  return request.get(`/admin/prompts/${promptId}/versions`)
}

export function diffPromptVersions(promptId, v1, v2) {
  return request.get(`/admin/prompts/${promptId}/versions/diff`, { params: { v1, v2 } })
}

export function rollbackPromptVersion(promptId, versionId) {
  return request.post(`/admin/prompts/${promptId}/versions/${versionId}/rollback`)
}
