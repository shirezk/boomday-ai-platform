import request from '../utils/request'

/* ============================================================
 * 会员等级配置
 * ========================================================== */

// 会员等级配置列表
export function listMemberships() {
  return request({
    url: '/admin/membership/memberships',
    method: 'get'
  })
}

// 更新会员等级配置
export function updateMembership(id, data) {
  return request.put('/admin/membership/memberships/' + id, data)
}

// 新增会员等级配置
export function addMembership(data) {
  return request.post('/admin/membership/memberships', data)
}

// 删除会员等级配置
export function deleteMembership(id) {
  return request.delete('/admin/membership/memberships/' + id)
}

/* ============================================================
 * 订单管理
 * ========================================================== */

// 所有订单列表（支持筛选）
export function pageOrders(params) {
  return request.get('/admin/membership/orders', { params })
}

// 订单退款：会员订单回收权益，充值订单扣回积分
export function refundOrder(id, data) {
  return request.post(`/admin/membership/orders/${id}/refund`, data || {})
}

/* ============================================================
 * 积分调整
 * ========================================================== */

// 手动调整用户积分
export function adjustPoints(data) {
  return request.post('/admin/membership/points/adjust', data)
}

/* ============================================================
 * 会员统计
 * ========================================================== */

// 会员统计
export function getMembershipStats() {
  return request.get('/admin/membership/stats')
}

/* ============================================================
 * 会员升级（手动调整）
 * ========================================================== */

// 升级/调整用户会员等级（管理员手动调整时 planType='manual'）
export function upgradeMembership(data) {
  return request({
    url: '/admin/membership/upgrade',
    method: 'post',
    data
  })
}

/* ============================================================
 * 等级权限映射
 * ========================================================== */

// 获取所有会员等级的权限码映射 Map<level, List<String>>
export function getMembershipPermissions() {
  return request.get('/admin/membership/permissions')
}

// 更新指定会员等级的权限码列表
export function updateMembershipPermissions(level, codes) {
  return request.put(`/admin/membership/permissions/${level}`, codes)
}

/* ============================================================
 * 会员权益配置（功能权限 + 可用大模型 + 积分折扣 + 月度额度）
 * ========================================================== */

// 获取全部等级权益配置
export function getMembershipBenefits() {
  return request({
    url: '/admin/membership/benefits',
    method: 'get'
  })
}

// 保存/更新指定等级权益配置
export function updateMembershipBenefit(level, data) {
  return request({
    url: `/admin/membership/benefits/${level}`,
    method: 'put',
    data
  })
}
