import request from '../utils/request'

export function pageLlmModels(params) {
  return request.get('/admin/llm-models', { params })
}

export function createLlmModel(data) {
  return request.post('/admin/llm-models', data)
}

export function updateLlmModel(id, data) {
  return request.put(`/admin/llm-models/${id}`, data)
}

export function deleteLlmModel(id) {
  return request.delete(`/admin/llm-models/${id}`)
}

export function updateLlmModelStatus(id, enabled) {
  return request.patch(`/admin/llm-models/${id}/status`, null, { params: { enabled } })
}

export function testModelHealth(id) {
  return request.post(`/admin/llm-models/${id}/health/test`)
}

export function updateAutoFallback(id, enabled) {
  return request.put(`/admin/llm-models/${id}/health/auto-fallback`, null, { params: { enabled } })
}
