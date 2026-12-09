import request from '../utils/request'

// 财务概览（真实数据）
export function getFinanceOverview() {
  return request.get('/admin/finance/overview')
}

// 收入分析
export function getFinanceRevenue(params) {
  return request.get('/admin/finance/revenue', { params })
}

// 成本分析
export function getFinanceCost(params) {
  return request.get('/admin/finance/cost', { params })
}

// 毛利计算
export function getFinanceProfit(params) {
  return request.get('/admin/finance/profit', { params })
}

// 账单导出(返回 blob)
export function exportFinanceBill(params) {
  return request.get('/admin/finance/export', {
    params,
    responseType: 'blob'
  })
}

// B13 管理端用量明细
export function getAdminUsage(params) {
  return request.get('/admin/billing/usage', { params })
}

// B13 设置工作空间月度预算（budget 传空表示取消）
export function updateWorkspaceBudget(id, budget) {
  return request.put(`/admin/billing/workspaces/${id}/budget`, null, { params: { budget } })
}
