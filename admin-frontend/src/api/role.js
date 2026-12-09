import request from '../utils/request'

export function getRoles() {
  return request.get('/admin/roles')
}

export function createRole(data) {
  return request.post('/admin/roles', data)
}

export function updateRole(id, data) {
  return request.put(`/admin/roles/${id}`, data)
}

export function deleteRole(id) {
  return request.delete(`/admin/roles/${id}`)
}

export function getRolePermissions(id) {
  return request.get(`/admin/roles/${id}/permissions`)
}

export function assignRolePermissions(id, permissionIds) {
  return request.put(`/admin/roles/${id}/permissions`, permissionIds)
}

export function getUserRoles(userId) {
  return request.get(`/admin/roles/user/${userId}`)
}

export function assignUserRoles(userId, roleIds) {
  return request.put(`/admin/roles/user/${userId}`, roleIds)
}
