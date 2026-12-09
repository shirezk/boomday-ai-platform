import request from '../utils/request'

/* ============================================================
 * 会员信息 / 套餐
 * ========================================================== */

// 当前用户会员信息
export function getMembershipInfo() {
  return request({
    url: '/membership/info',
    method: 'get'
  })
}

// 会员权益配置列表（4 档对比数据，用于权益摘要与模型灰显）
let benefitsRequest = null
export function getMembershipBenefits() {
  if (benefitsRequest) return benefitsRequest
  benefitsRequest = request({
    url: '/membership/benefits',
    method: 'get'
  }).finally(() => {
    benefitsRequest = null
  })
  return benefitsRequest
}

// 会员套餐列表
export function getMembershipPlans() {
  return request({
    url: '/membership/plans',
    method: 'get'
  })
}

// 升级会员
export function upgradeMembership(data) {
  return request({
    url: '/membership/upgrade',
    method: 'post',
    data
  })
}

// 创建会员升级订单（pending，未支付）
export function createMembershipOrder(data) {
  return request({
    url: '/membership/orders',
    method: 'post',
    data
  })
}

// 查询订单详情
export function getMembershipOrder(orderId) {
  return request({
    url: '/membership/orders/' + orderId,
    method: 'get'
  })
}

// 支付会员订单
export function payMembershipOrder(orderId) {
  return request({
    url: '/membership/orders/' + orderId + '/pay',
    method: 'post'
  })
}

export function createAlipayPayment(orderId) {
  return request({
    url: '/alipay/create/' + orderId,
    method: 'post'
  })
}

export function getOrderPayStatus(orderId) {
  return request({
    url: '/alipay/status/' + orderId,
    method: 'get'
  })
}

export function getUserOrders(params) {
  return request({ url: '/membership/orders/list', method: 'get', params })
}

export function cancelOrder(orderId) {
  return request({ url: '/membership/orders/' + orderId + '/cancel', method: 'post' })
}

/* ============================================================
 * 积分充值
 * ========================================================== */

// 积分充值套餐列表
export function getRechargePlans() {
  return request({
    url: '/membership/credits/plans',
    method: 'get'
  })
}

// 创建充值订单
export function createRechargeOrder(planId) {
  return request({
    url: '/membership/credits/recharge',
    method: 'post',
    data: { planId }
  })
}

// 模拟支付订单
export function payRechargeOrder(orderId) {
  return request({
    url: '/membership/credits/orders/' + orderId + '/pay',
    method: 'post'
  })
}

// 用户订单列表
export function getRechargeOrders(params) {
  return request({
    url: '/membership/credits/orders',
    method: 'get',
    params
  })
}

// 账单明细（积分变动明细，用于导出 CSV）
export function getBill(params) {
  return request({
    url: '/membership/credits/bill',
    method: 'get',
    params
  })
}

// 用量统计（按模块统计消耗，本月消耗，累计消耗）
export function getUsageStats() {
  return request({
    url: '/membership/credits/usage',
    method: 'get'
  })
}
