import request from '../utils/request'

// 告警列表
export function getAlertList(params) {
  return request.get('/admin/alerts', { params })
}

// 确认告警
export function acknowledgeAlert(id, remark) {
  return request.put(`/admin/alerts/${id}/acknowledge`, { remark })
}

// 解决告警
export function resolveAlert(id, remark) {
  return request.put(`/admin/alerts/${id}/resolve`, { remark })
}

// 告警统计
export function getAlertStats() {
  return request.get('/admin/alerts/stats')
}

// 告警通知配置
export function getAlertNotifyConfig() {
  return request.get('/admin/alerts/notification-config')
}

// 保存告警通知配置
export function updateAlertNotifyConfig(data) {
  return request.put('/admin/alerts/notification-config', data)
}

// 测试告警通知（邮件 + Webhook）
export function testAlertNotify() {
  return request.post('/admin/alerts/notification-config/test')
}
