import request from '../utils/request'

/* ============================================================
 * 平台账号管理
 * ========================================================== */

// 当前用户已授权账号列表
export function listAccounts() {
  return request({
    url: '/user/accounts',
    method: 'get'
  })
}

// 获取授权URL
export function getAuthorizeUrl(platform) {
  return request({
    url: '/user/accounts/authorize-url',
    method: 'get',
    params: { platform }
  })
}

// 授权状态轮询（替代原 OAuth 回调）
export function checkAuthStatus(platform, sessionId) {
  return request({
    url: '/user/accounts/auth-status',
    method: 'get',
    params: { platform, sessionId }
  })
}

// 删除账号（取消授权）
export function deleteAccount(id) {
  return request({
    url: '/user/accounts/' + id,
    method: 'delete'
  })
}

// 平台元数据 + 当前用户授权状态
export function listPlatforms() {
  return request({
    url: '/user/accounts/platforms',
    method: 'get'
  })
}
