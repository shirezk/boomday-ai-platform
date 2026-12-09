import request from '../utils/request'

/* ============================================================
 * 任务市场 / 淘金广场
 * ========================================================== */

// 任务列表（含剩余名额）
export function getTaskMarketList(params) {
  return request({
    url: '/user/tasks-market/list',
    method: 'get',
    params
  })
}

// 任务详情
export function getTaskMarketDetail(id) {
  return request({
    url: '/user/tasks-market/' + id,
    method: 'get'
  })
}

// 创建任务
export function createTaskMarketTask(data) {
  return request({
    url: '/user/tasks-market/create',
    method: 'post',
    data
  })
}

// 接取任务
export function acceptTaskMarketTask(id) {
  return request({
    url: '/user/tasks-market/accept/' + id,
    method: 'post'
  })
}

// 提交内容URL
export function submitTaskMarketContent(acceptId, contentUrl) {
  return request({
    url: '/user/tasks-market/accept/' + acceptId + '/submit',
    method: 'post',
    data: { contentUrl }
  })
}

// 我发布的任务
export function getMyCreatedTasks(params) {
  return request({
    url: '/user/tasks-market/my',
    method: 'get',
    params
  })
}

// 我接取的任务
export function getMyAcceptedTasks(params) {
  return request({
    url: '/user/tasks-market/accepted',
    method: 'get',
    params
  })
}

// 取消任务
export function cancelTaskMarketTask(id) {
  return request({
    url: '/user/tasks-market/' + id + '/cancel',
    method: 'post'
  })
}

// 任务接取记录（发布者视角）
export function getTaskAccepts(taskId, params) {
  return request({
    url: '/user/tasks-market/' + taskId + '/accepts',
    method: 'get',
    params
  })
}

// 审核通过接取记录
export function approveTaskAccept(acceptId, engagementCount) {
  return request({
    url: '/user/tasks-market/accept/' + acceptId + '/approve',
    method: 'post',
    data: { engagementCount }
  })
}

// 驳回接取记录
export function rejectTaskAccept(acceptId, reason) {
  return request({
    url: '/user/tasks-market/accept/' + acceptId + '/reject',
    method: 'post',
    data: { reason }
  })
}

// 结算接取记录
export function settleTaskAccept(acceptId) {
  return request({
    url: '/user/tasks-market/accept/' + acceptId + '/settle',
    method: 'post'
  })
}

// AI任务拆解
export function breakdownTask(data) {
  return request({
    url: '/user/tasks-market/breakdown',
    method: 'post',
    data
  })
}
