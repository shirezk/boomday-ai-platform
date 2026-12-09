import request from '../utils/request'

export function pageMailConfigs(params) {
  return request.get('/admin/mail-configs', { params })
}

export function createMailConfig(data) {
  return request.post('/admin/mail-configs', data)
}

export function updateMailConfig(id, data) {
  return request.put(`/admin/mail-configs/${id}`, data)
}

export function deleteMailConfig(id) {
  return request.delete(`/admin/mail-configs/${id}`)
}

export function updateMailConfigStatus(id, enabled) {
  return request.patch(`/admin/mail-configs/${id}/status`, null, { params: { enabled } })
}

export function testMailConfig(id, data) {
  return request.post(`/admin/mail-configs/${id}/test`, data)
}
