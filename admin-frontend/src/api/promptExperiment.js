import request from '../utils/request'

export function listExperiments(promptCode) {
  return request.get('/admin/prompt-experiments', { params: { promptCode } })
}

export function listVariants(id) {
  return request.get(`/admin/prompt-experiments/${id}/variants`)
}

export function createExperiment(data) {
  return request.post('/admin/prompt-experiments', data)
}

export function updateExperimentStatus(id, status) {
  return request.put(`/admin/prompt-experiments/${id}/status?status=${status}`)
}

export function experimentStats(id) {
  return request.get(`/admin/prompt-experiments/${id}/stats`)
}
