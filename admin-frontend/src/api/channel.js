import request from '../utils/request'

export function pageChannels(params) {
  return request.get('/admin/channels', { params })
}

export function listAllChannels(platform) {
  return request.get('/admin/channels/all', { params: { platform } })
}

export function createChannel(data) {
  return request.post('/admin/channels', data)
}

export function updateChannel(id, data) {
  return request.put(`/admin/channels/${id}`, data)
}

export function deleteChannel(id) {
  return request.delete(`/admin/channels/${id}`)
}

export function toggleChannelStatus(id, enabled) {
  return request.patch(`/admin/channels/${id}/status`, null, { params: { enabled } })
}
