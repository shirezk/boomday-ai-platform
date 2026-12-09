import request from '../utils/request'

export function totpSetup(data) {
  return request.post('/admin/totp/setup', data || {})
}

export function totpBind(data) {
  return request.post('/admin/totp/bind', data)
}

export function totpVerify(data) {
  return request.post('/admin/totp/verify', data)
}

export function totpBindAndLogin(data) {
  return request.post('/admin/totp/bind-and-login', data)
}

export function totpStatus() {
  return request.get('/admin/totp/status')
}

export function verifyTotpAction(totpCode) {
  return request.post('/admin/totp/verify-action', { totpCode })
}

// 修改当前管理员密码（成功后旧令牌失效）
export function changeAdminPassword(data) {
  return request.put('/admin/password', data)
}

// 解绑当前管理员 Google 验证器
export function unbindAdminTotp(data) {
  return request.post('/admin/totp/unbind', data)
}
