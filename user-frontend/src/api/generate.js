import request from '../utils/request'

export function getPermissions() {
  return request({
    url: '/user/generate/permissions',
    method: 'get'
  })
}

// 获取平台频道列表
export function getChannels(platform) {
  return request({
    url: '/user/generate/channels',
    method: 'get',
    params: { platform }
  })
}

export function generate(data) {
  return request({
    url: '/user/generate',
    method: 'post',
    data,
    timeout: 180000
  })
}

// 工作流表单字段 AI 帮写：只生成单个字段内容
export function assistField(data) {
  return request({
    url: '/user/generate/field-assist',
    method: 'post',
    data,
    timeout: 120000
  })
}

// A3 一稿多平台批量生成
export function generateBatch(data) {
  return request({
    url: '/user/generate/batch',
    method: 'post',
    data,
    timeout: 300000
  })
}

// 内容优化
export function optimizeContent(data) {
  return request({
    url: '/user/generate/optimize',
    method: 'post',
    data,
    timeout: 180000
  })
}

// AI代写生图提示词
export function generateImagePrompt(data) {
  return request({
    url: '/user/generate/image-prompt',
    method: 'post',
    data,
    timeout: 60000
  })
}

export function getLlmModels() {
  return request.get('/user/generate/llm-models')
}

export function getImageModels() {
  return request.get('/user/generate/image-models')
}

export function getVideoModels() {
  return request.get('/user/generate/video-models')
}

// 平台实时热点话题（非关键数据：单独超时且静默失败，由页面展示兜底话题）
export function getHotTopics(platform, refresh = false, timeout = 10000) {
  return request.get('/user/hot-topics', {
    params: { platform, refresh },
    timeout,
    silent: true
  })
}

// 积分余额：布局、侧栏与页面可能同时拉取，共享同一请求避免重复
let pointsRequest = null
export function getPoints() {
  if (pointsRequest) return pointsRequest
  pointsRequest = request.get('/user/points').finally(() => {
    pointsRequest = null
  })
  return pointsRequest
}

// 工作台概览：积分余额、本月消耗、任务统计与会员权益（聚合接口）
export function getUserOverview() {
  return request.get('/user/dashboard/summary')
}

export function getPointsLog(params) {
  return request.get('/user/points/log', { params })
}

// 结果反馈：rating 支持 useful/useless/error，error 时可带 reason/detail
export function submitFeedback(taskId, payload) {
  const body = typeof payload === 'string' ? { rating: payload } : payload || {}
  return request.post(`/user/feedback/${taskId}`, body)
}
