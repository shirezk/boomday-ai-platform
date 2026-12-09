import request from '../utils/request'

export function getFeaturePoints() {
  return request({ url: '/user/feature-points', method: 'get' })
}
