import request from '../utils/request'

export function pageApiKeys(params) {
  return request.get('/admin/api-keys', { params })
}

export function createApiKey(data) {
  return request.post('/admin/api-keys', data)
}

export function updateApiKey(id, data) {
  return request.put(`/admin/api-keys/${id}`, data)
}

export function deleteApiKey(id) {
  return request.delete(`/admin/api-keys/${id}`)
}

export function updateApiKeyStatus(id, enabled) {
  return request.patch(`/admin/api-keys/${id}/status`, null, { params: { enabled } })
}

export function getApiKeyStats(keyId) {
  return request.get(`/admin/api-keys/${keyId}/stats`)
}
