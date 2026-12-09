import request from '../utils/request'

export function getPaymentConfigList() {
  return request.get('/admin/payment-config/list')
}

export function savePaymentConfig(data) {
  return request.post('/admin/payment-config/save', data)
}

export function togglePaymentConfig(id) {
  return request.post(`/admin/payment-config/${id}/toggle`)
}
