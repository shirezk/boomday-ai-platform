import request from '../utils/request'

// B5 当前用户默认工作空间
export function getDefaultWorkspace() {
  return request.get('/user/workspaces/default')
}

// B5 我的工作空间列表
export function listWorkspaces() {
  return request.get('/user/workspaces')
}

// B5 创建新的工作空间
export function createWorkspace(name) {
  return request.post('/user/workspaces', { name })
}

// B5 成员列表
export function listWorkspaceMembers(workspaceId) {
  return request.get(`/user/workspaces/${workspaceId}/members`)
}

// B5 搜索可邀请用户（邮箱/昵称/用户名）
export function searchWorkspaceUsers(workspaceId, keyword) {
  return request.get(`/user/workspaces/${workspaceId}/members/search`, { params: { keyword } })
}

// B5 添加成员
export function addWorkspaceMember(workspaceId, data) {
  return request.post(`/user/workspaces/${workspaceId}/members`, data)
}

// B5 修改成员角色
export function updateWorkspaceMemberRole(workspaceId, memberId, role) {
  return request.put(`/user/workspaces/${workspaceId}/members/${memberId}/role`, { role })
}

// B5 移除成员
export function removeWorkspaceMember(workspaceId, memberId) {
  return request.delete(`/user/workspaces/${workspaceId}/members/${memberId}`)
}
