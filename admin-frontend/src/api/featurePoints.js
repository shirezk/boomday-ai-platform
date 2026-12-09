import request from '../utils/request'

export function getFeaturePointsList() {
  return request.get('/admin/feature-points/list')
}

export function saveFeaturePoints(data) {
  return request.post('/admin/feature-points/save', data)
}

export function toggleFeaturePoints(id) {
  return request.post(`/admin/feature-points/${id}/toggle`)
}

export function deleteFeaturePoints(id) {
  return request.delete(`/admin/feature-points/${id}`)
}
