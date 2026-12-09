import request from '../utils/request'

export function pageCases(params) {
  return request.get('/admin/cases', { params })
}

export function importCase(data) {
  return request.post('/admin/cases', data)
}

export function deleteCase(id) {
  return request.delete(`/admin/cases/${id}`)
}

export function createCase(data) {
  return request.post('/admin/cases-cms', data)
}

export function updateCase(id, data) {
  return request.put(`/admin/cases-cms/${id}`, data)
}

export function convertTaskToCase(taskId) {
  return request.post(`/admin/cases-cms/from-task/${taskId}`)
}

export function toggleCaseEnabled(id, enabled) {
  return request.patch(`/admin/cases-cms/${id}/enabled`, null, { params: { enabled } })
}
