import request from '../utils/request'

export function listWorkflowTemplates() {
  return request.get('/admin/workflow-agent/templates')
}

export function getWorkflowTemplate(code) {
  return request.get(`/admin/workflow-agent/templates/${code}`)
}

export function createWorkflowTemplate(data) {
  return request.post('/admin/workflow-agent/templates', data)
}

export function saveWorkflowTemplate(code, data) {
  return request.put(`/admin/workflow-agent/templates/${code}`, data)
}

export function publishWorkflowTemplate(code, version) {
  return request.post(`/admin/workflow-agent/templates/${code}/publish`, version ? { version } : {})
}

export function offlineWorkflowTemplate(code) {
  return request.post(`/admin/workflow-agent/templates/${code}/offline`)
}

export function rollbackWorkflowTemplate(code, version) {
  return request.post(`/admin/workflow-agent/templates/${code}/rollback`, { version })
}

export function updateWorkflowTemplateGray(code, data) {
  return request.put(`/admin/workflow-agent/templates/${code}/gray`, data)
}

export function toggleWorkflowTemplate(code, enabled) {
  return request.put(`/admin/workflow-agent/templates/${code}/enabled`, { enabled })
}

export function getWorkflowTemplateStats(code) {
  return request.get(`/admin/workflow-agent/templates/${code}/stats`)
}
