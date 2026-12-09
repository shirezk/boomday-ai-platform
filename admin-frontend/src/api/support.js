import request from '../utils/request'

// ===== 发票管理 =====
export function getInvoiceList(params) {
  return request.get('/admin/invoices', { params })
}

export function getInvoiceStats() {
  return request.get('/admin/invoices/stats')
}

export function issueInvoice(id, data) {
  return request.put(`/admin/invoices/${id}/issue`, data)
}

export function rejectInvoice(id, data) {
  return request.put(`/admin/invoices/${id}/reject`, data)
}

// ===== 工单管理 =====
export function getTicketList(params) {
  return request.get('/admin/tickets', { params })
}

export function getTicketStats() {
  return request.get('/admin/tickets/stats')
}

export function handleTicket(id, data) {
  return request.put(`/admin/tickets/${id}/handle`, data)
}
