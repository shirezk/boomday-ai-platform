import request from '../utils/request'

export function listAllPermissions() {
  return request.get('/admin/permissions')
}

export function listUserSidePermissions() {
  return request.get('/admin/permissions/user-side')
}

// 权限点字典分页
export function pagePermissions(params) {
  return request.get('/admin/permissions/page', { params })
}

export function createPermission(data) {
  return request.post('/admin/permissions', data)
}

export function updatePermission(id, data) {
  return request.put(`/admin/permissions/${id}`, data)
}

export function deletePermission(id) {
  return request.delete(`/admin/permissions/${id}`)
}

export function getUserPermissions(id) {
  return request.get(`/admin/users/${id}/permissions`)
}

export function grantUserPermissions(id, codes) {
  return request.put(`/admin/users/${id}/permissions`, codes)
}
