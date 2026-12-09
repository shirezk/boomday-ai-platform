import request from '../utils/request'

export function pageKbDocuments(params) {
  return request.get('/admin/kb/documents', { params })
}
