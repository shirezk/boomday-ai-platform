import request from '../utils/request'

// 全局搜索（任务历史 + 知识库文档 + 提示词模板）
export function globalSearch(keyword) {
  return request({
    url: '/search',
    method: 'get',
    params: { keyword }
  })
}
