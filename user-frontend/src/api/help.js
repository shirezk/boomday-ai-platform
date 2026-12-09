import request from '../utils/request'

// 获取 FAQ 列表（按分类组织）
export function getFaqs() {
  return request({
    url: '/help/faqs',
    method: 'get'
  })
}

// 获取视频教程列表
export function getTutorials() {
  return request({
    url: '/help/tutorials',
    method: 'get'
  })
}

// 帮助中心搜索（关键词匹配 FAQ 与教程）
export function searchHelp(keyword) {
  return request({
    url: '/help/search',
    method: 'post',
    data: { keyword }
  })
}

// 提交工单
export function createHelpTicket(data) {
  return request({
    url: '/help/tickets',
    method: 'post',
    data
  })
}

// 我的工单（最近 20 条）
export function getMyHelpTickets() {
  return request({
    url: '/help/tickets',
    method: 'get'
  })
}
