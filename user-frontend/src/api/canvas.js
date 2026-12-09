import request from '../utils/request'

export function generateCanvasAnimation(data) {
  return request.post('/canvas/animate', data, { timeout: 180000 })
}
