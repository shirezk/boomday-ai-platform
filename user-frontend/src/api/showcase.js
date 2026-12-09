import request from '../utils/request'

export function getShowcases(params) {
  return request.get('/showcases', { params })
}

/** 调用后台配置的图片模型生成案例封面 */
export function generateShowcaseCover(id, force = false) {
  return request.post(`/showcases/${id}/cover`, null, { params: { force } })
}
