import request from '../utils/request'

// 待复核发布列表
export function pagePublishAudit(params) {
  return request.get('/admin/publish/audit-queue', { params })
}

// 复核发布内容：passed / rejected
export function reviewPublishAudit(id, data) {
  return request.post(`/admin/publish/${id}/audit`, data)
}
