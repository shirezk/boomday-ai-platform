import request from '../utils/request'

export function generatePrd(data) {
  return request.post('/prd/generate', data, { timeout: 180000 })
}

export function generateUserStories(data) {
  return request.post('/prd/user-stories', data, { timeout: 180000 })
}
