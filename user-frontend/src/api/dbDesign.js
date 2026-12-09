import request from '../utils/request'

export function generateDbDesign(data) {
  return request.post('/db-design/generate', data, { timeout: 180000 })
}

export function optimizeSql(data) {
  return request.post('/db-design/optimize', data, { timeout: 180000 })
}

export function securityReview(data) {
  return request.post('/db-design/security-review', data, { timeout: 180000 })
}
