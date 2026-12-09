import request from '../utils/request'

// B6 套餐列表
export function listSubscriptionPlans() {
  return request.get('/user/subscriptions/plans')
}

// B6 当前空间订阅
export function getCurrentSubscription(workspaceId) {
  return request.get('/user/subscriptions/current', { params: { workspaceId } })
}

// B6 创建订阅订单
export function createSubscriptionOrder(data) {
  return request.post('/user/subscriptions/orders', data)
}

// B6 模拟支付订阅订单
export function paySubscriptionOrder(id) {
  return request.post(`/user/subscriptions/orders/${id}/pay`)
}

// B6 空间订阅订单列表
export function listSubscriptionOrders(workspaceId) {
  return request.get('/user/subscriptions/orders', { params: { workspaceId } })
}

// B6 提交发票申请
export function submitInvoiceRequest(data) {
  return request.post('/user/subscriptions/invoices', data)
}

// B6 空间发票申请列表
export function listInvoiceRequests(workspaceId) {
  return request.get('/user/subscriptions/invoices', { params: { workspaceId } })
}
