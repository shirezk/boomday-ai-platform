import request from '../utils/request'

export function pageTasks(params) {
  return request.get('/admin/tasks', { params })
}

export function getTaskById(id) {
  return request.get(`/admin/tasks/${id}`)
}

export function refreshVideoStatus(id) {
  return request.post(`/admin/tasks/${id}/refresh-video-status`)
}

export function getSubTasks(parentTaskId) {
  return request.get(`/admin/tasks/${parentTaskId}/sub-tasks`)
}

export function cancelTask(id) {
  return request.post(`/admin/tasks/${id}/cancel`)
}

// 重跑任务：按原参数重新生成（以任务所属用户身份执行）
export function rerunTask(id) {
  return request.post(`/admin/tasks/${id}/rerun`)
}

// 批量取消任务
export function batchCancelTasks(ids) {
  return request.post('/admin/tasks/batch-cancel', ids)
}

// 任务总览统计（今日任务数/成功率/失败数）
export function getTaskStats() {
  return request.get('/admin/tasks/stats-overview')
}

// 导出任务 CSV
export function exportTasks(params) {
  return request.get('/admin/tasks/export', { params, responseType: 'blob' })
}
