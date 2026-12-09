import request from '../utils/request'

// 用量明细
export function getUsage(params) {
  return request.get('/user/billing/usage', { params })
}

// 用量汇总
export function getUsageSummary(params) {
  return request.get('/user/billing/summary', { params })
}

// 导出用量 CSV
export function exportUsage(params) {
  return request.get('/user/billing/usage/export', { params, responseType: 'blob' })
}

// 套餐列表
export function getPlans() {
  return request.get('/user/billing/plans')
}

// 发票信息
export function getInvoice() {
  return request.get('/user/billing/invoice')
}

export function saveInvoice(data) {
  return request.put('/user/billing/invoice', data)
}

// 设置月度预算（budget 为空表示清除）
export function saveBudget(budget) {
  return request({
    url: '/user/billing/budget',
    method: 'put',
    params: { budget }
  })
}
