import request from '../utils/request'

// 队列统计
export function getQueueStats() {
  return request.get('/admin/queue/stats')
}

// 队列任务列表
export function listQueueJobs(params) {
  return request.get('/admin/queue/jobs', { params })
}

// 重试队列任务
export function retryQueueJob(id) {
  return request.post(`/admin/queue/retry/${id}`)
}

// 队列名称列表
export function getQueueNames() {
  return request.get('/admin/queue/queue-names')
}

// 死信任务列表
export function listDeadLetters(params) {
  return request.get('/admin/queue/dead-letters', { params })
}

// 死信任务数量
export function getDeadLetterCount() {
  return request.get('/admin/queue/dead-letters/count')
}

// 批量重试死信任务
export function retryDeadLetters(ids) {
  return request.post('/admin/queue/dead-letters/retry', ids)
}

// 批量丢弃死信任务
export function discardDeadLetters(ids) {
  return request.post('/admin/queue/dead-letters/discard', ids)
}
