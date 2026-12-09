import request from '../utils/request'

/* ============================================================
 * 用户工作流模板
 * ========================================================== */

export function listWorkflows() {
  return request.get('/user/workflows')
}

export function saveWorkflowFromTask(taskId, data) {
  return request.post(`/user/workflows/from-task/${taskId}`, data)
}

export function deleteWorkflow(id) {
  return request.delete(`/user/workflows/${id}`)
}

export function runWorkflow(id) {
  return request.post(`/user/workflows/${id}/run`)
}
