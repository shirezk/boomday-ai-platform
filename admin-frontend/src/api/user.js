import request from '../utils/request'

export function pageUsers(params) {
  return request.get('/admin/users', { params })
}

// 导出用户 CSV
export function exportUsers(params) {
  return request.get('/admin/users/export', { params, responseType: 'blob' })
}

export function getUserById(id) {
  return request.get(`/admin/users/${id}`)
}

// 用户登录记录
export function getUserLoginLogs(id, params) {
  return request.get(`/admin/users/${id}/login-logs`, { params })
}

// 用户操作时间线（管理端审计日志）
export function getUserTimeline(id, params) {
  return request.get(`/admin/users/${id}/timeline`, { params })
}

export function createUser(data) {
  return request.post('/admin/users', data)
}

export function updateUser(id, data) {
  return request.put(`/admin/users/${id}`, data)
}

export function deleteUser(id) {
  return request.delete(`/admin/users/${id}`)
}

export function updateUserStatus(id, status) {
  return request.patch(`/admin/users/${id}/status`, null, { params: { status } })
}

export function rechargePoints(userId, data) {
  return request.post(`/admin/users/${userId}/points`, data)
}

export function getUserPoints(userId) {
  return request.get(`/admin/users/${userId}/points`)
}

export function pagePointsLog(params) {
  return request.get('/admin/points/log', { params })
}
