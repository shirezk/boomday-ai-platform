import request from '../utils/request'

export function getModelHealth() {
  return request.get('/admin/monitor/models/health')
}

export function getQueueMonitor() {
  return request.get('/admin/monitor/queue')
}

export function getResponseTime() {
  return request.get('/admin/monitor/response-time')
}

// 手动执行模型健康探活(全量或指定 modelId)
export function triggerHealthCheck(modelId) {
  const params = modelId ? { modelId } : {}
  return request.post('/admin/llm-models/health-check', null, { params })
}
