import request from '../utils/request'

// 计费规则配置
export function getBillingConfig() {
  return request.get('/admin/config/billing')
}

// 更新计费规则
export function updateBillingConfig(data) {
  return request.put('/admin/config/billing', data)
}

// 会员配置
export function getMembershipConfig() {
  return request.get('/admin/config/membership')
}

// 更新会员配置
export function updateMembershipConfig(data) {
  return request.put('/admin/config/membership', data)
}

// 系统参数
export function getSystemConfig() {
  return request.get('/admin/config/system')
}

// 更新系统参数
export function updateSystemConfig(data) {
  return request.put('/admin/config/system', data)
}

// 配置版本列表
export function getConfigVersions(group) {
  return request.get(`/admin/config/${group}/versions`)
}

// 回滚配置版本
export function rollbackConfigVersion(group, versionId) {
  return request.post(`/admin/config/${group}/versions/${versionId}/rollback`)
}
