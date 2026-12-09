import request from '../utils/request'

export function adminLogin(data) {
  return request.post('/admin/login', data)
}

export function getAdminMe() {
  return request.get('/admin/me')
}
