import request from '../utils/request'

// 获取用户模型权限详情（会员等级模型 + 手动分配模型）
export function getUserModels(userId) {
  return request.get(`/admin/users/${userId}/models`)
}

// 批量授予用户模型权限
export function grantUserModels(userId, modelIds) {
  return request.post(`/admin/users/${userId}/models`, { modelIds })
}

// 撤销用户单个模型权限
export function revokeUserModel(userId, modelId) {
  return request.delete(`/admin/users/${userId}/models/${modelId}`)
}
