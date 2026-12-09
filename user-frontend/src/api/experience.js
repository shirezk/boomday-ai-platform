import request from '../utils/request'

// 当前运行模式、体验限额与今日用量
export function getExperienceStatus() {
  return request({
    url: '/user/experience/status',
    method: 'get'
  })
}
