import request from '../utils/request'

// 相同查询条件的任务列表请求共享进行中的 Promise，避免布局侧栏与页面重复拉取
const taskRequests = new Map()

export function getUserTasks(params) {
  const key = JSON.stringify(params || {})
  const existing = taskRequests.get(key)
  if (existing) return existing
  const pending = request({
    url: '/user/tasks',
    method: 'get',
    params
  }).finally(() => {
    taskRequests.delete(key)
  })
  taskRequests.set(key, pending)
  return pending
}

export function getUserTaskDetail(id) {
  return request({
    url: '/user/tasks/' + id,
    method: 'get'
  })
}

export function getSubTasks(parentTaskId) {
  return request({
    url: '/user/tasks/' + parentTaskId + '/sub-tasks',
    method: 'get'
  })
}

export function cancelTask(id) {
  return request({
    url: '/user/tasks/' + id + '/cancel',
    method: 'post'
  })
}

// 重跑任务：复用任务创建参数重新生成，会重新校验权限与余额并再次扣费
export function retryTask(id) {
  return request({
    url: '/user/tasks/' + id + '/retry',
    method: 'post'
  })
}

// 批量取消任务（最多 50 个），返回成功/失败数量与明细
export function batchCancelTasks(ids) {
  return request({
    url: '/user/tasks/batch-cancel',
    method: 'post',
    data: { ids }
  })
}

// 导出任务历史 CSV，参数与列表接口一致
export function exportTasks(params) {
  return request({
    url: '/user/tasks/export',
    method: 'get',
    params,
    responseType: 'blob'
  })
}
