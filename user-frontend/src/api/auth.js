import request from '../utils/request'

export function userLogin(data) {
  return request({
    url: '/user/login',
    method: 'post',
    data
  })
}

export function getUserMe() {
  return request({
    url: '/user/me',
    method: 'get'
  })
}

export function userRegister(data) {
  return request({
    url: '/user/register',
    method: 'post',
    data
  })
}

export function sendVerifyCode(email, purpose = 'register') {
  return request({
    url: '/user/send-code',
    method: 'post',
    params: { email, purpose }
  })
}

// 更新用户信息（邮箱、手机号、头像等）
export function updateProfile(data) {
  return request({
    url: '/user/profile',
    method: 'put',
    data
  })
}

// 修改密码
export function changePassword(data) {
  return request({
    url: '/user/change-password',
    method: 'post',
    data
  })
}

// 上传用户头像（返回头像 URL）
export function uploadAvatar(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request({
    url: '/user/avatar',
    method: 'post',
    data: formData,
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  })
}

// 获取当前登录用户拥有的全部功能权限码列表
export function getFeaturePermissions() {
  return request({
    url: '/user/feature-permissions',
    method: 'get'
  })
}

// 获取当前登录用户可用的平台生成权限列表（返回 PlatformOption 对象数组）
export function getPlatformPermissions() {
  return request({
    url: '/user/generate/permissions',
    method: 'get'
  })
}

// A9 发送找回密码验证码
export function forgotPassword(email) {
  return request({
    url: '/user/forgot-password',
    method: 'post',
    data: { email }
  })
}

// A9 重置密码
export function resetPassword(data) {
  return request({
    url: '/user/reset-password',
    method: 'post',
    data
  })
}

// A9 MFA 登录二次验证
export function verifyUserMfa(data) {
  return request({
    url: '/user/mfa/verify',
    method: 'post',
    data
  })
}

// A9 MFA 状态
export function getMfaStatus() {
  return request({
    url: '/user/mfa/status',
    method: 'get'
  })
}

// A9 生成 MFA 密钥与二维码
export function setupMfa() {
  return request({
    url: '/user/mfa/setup',
    method: 'post'
  })
}

// A9 启用 MFA
export function enableMfa(code) {
  return request({
    url: '/user/mfa/enable',
    method: 'post',
    data: { code }
  })
}

// A9 关闭 MFA
export function disableMfa(code) {
  return request({
    url: '/user/mfa/disable',
    method: 'post',
    data: { code }
  })
}
