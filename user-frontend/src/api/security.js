import request from '../utils/request'

export function securityAudit(data) {
  return request.post('/security/audit', data, { timeout: 180000 })
}
