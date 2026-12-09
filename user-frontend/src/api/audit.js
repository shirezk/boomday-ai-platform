import request from '../utils/request'

// 文本审核
export function auditText(text) {
  return request({
    url: '/audit/text',
    method: 'post',
    data: { text },
    timeout: 180000
  })
}

// 图像审核
export function auditImage(imageUrl) {
  return request({
    url: '/audit/image',
    method: 'post',
    data: { imageUrl },
    timeout: 180000
  })
}

// 当前用户审核记录列表
export function getAuditRecords(params) {
  return request.get('/audit/records', { params })
}

// 审核记录详情
export function getAuditRecordDetail(id) {
  return request.get(`/audit/records/${id}`)
}

// A4 提交申诉
export function submitAppeal(data) {
  return request.post('/audit/appeals', data)
}

// A4 我的申诉列表
export function getMyAppeals(params) {
  return request.get('/audit/appeals', { params })
}
