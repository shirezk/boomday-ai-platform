import request from '../utils/request'

// A5 用户通知中心
export function getNotifications(params) {
  return request.get('/user/notifications', { params })
}

export function getUnreadCount() {
  return request.get('/user/notifications/unread-count')
}

export function markNotificationRead(id) {
  return request.put(`/user/notifications/${id}/read`)
}

export function markAllNotificationsRead() {
  return request.put('/user/notifications/read-all')
}

// 通知偏好（站内信/邮件开关）
export function getNotificationPreferences() {
  return request.get('/user/notifications/preferences')
}

export function saveNotificationPreferences(preferences) {
  return request.put('/user/notifications/preferences', preferences)
}
