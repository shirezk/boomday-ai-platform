import request from '../utils/request'

export function listVoiceModels() {
  return request.get('/admin/voice/models')
}

export function createVoiceModel(data) {
  return request.post('/admin/voice/models', data)
}

export function updateVoiceModel(id, data) {
  return request.put(`/admin/voice/models/${id}`, data)
}

export function deleteVoiceModel(id) {
  return request.delete(`/admin/voice/models/${id}`)
}

export function toggleVoiceRecommend(id) {
  return request.patch(`/admin/voice/models/${id}/recommend`)
}

// 试听：调用 TTS 生成示例音频
export function previewVoiceModel(id, text) {
  return request.post(`/admin/voice/models/${id}/preview`, { text: text || '' })
}
