import request from '../utils/request'

export function generateDocument(data) {
  return request.post('/document/generate', data, { timeout: 180000 })
}

export function generateApiDoc(data) {
  return request.post('/document/api', data, { timeout: 180000 })
}

export function generateArchitectureDoc(data) {
  return request.post('/document/architecture', data, { timeout: 180000 })
}

export function generateManual(data) {
  return request.post('/document/manual', data, { timeout: 180000 })
}
