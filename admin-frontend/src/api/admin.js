import request from '../utils/request'

export function pageAdmins(params) {
  return request.get('/admin/admins', { params })
}

export function createAdmin(data) {
  return request.post('/admin/admins', data)
}

export function updateAdmin(id, data) {
  return request.put(`/admin/admins/${id}`, data)
}

export function deleteAdmin(id) {
  return request.delete(`/admin/admins/${id}`)
}

export function updateAdminStatus(id, status) {
  return request.patch(`/admin/admins/${id}/status`, null, { params: { status } })
}

export function getAdminRoles(id) {
  return request.get(`/admin/admins/${id}/roles`)
}

export function assignAdminRoles(id, roleIds) {
  return request.put(`/admin/admins/${id}/roles`, roleIds)
}
