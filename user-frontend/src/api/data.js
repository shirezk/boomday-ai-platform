import request from '../utils/request'

/* ============================================================
 * 数据源管理
 * ========================================================== */

export function createDataSource(data) {
  return request({
    url: '/data/sources',
    method: 'post',
    data
  })
}

export function listDataSources() {
  return request({
    url: '/data/sources',
    method: 'get'
  })
}

export function updateDataSource(id, data) {
  return request({
    url: '/data/sources/' + id,
    method: 'put',
    data
  })
}

export function deleteDataSource(id) {
  return request({
    url: '/data/sources/' + id,
    method: 'delete'
  })
}

export function testConnection(id) {
  return request({
    url: '/data/sources/' + id + '/test',
    method: 'post'
  })
}

export function getTables(id) {
  return request({
    url: '/data/sources/' + id + '/tables',
    method: 'get'
  })
}

export function getTableColumns(id, tableName) {
  return request({
    url: '/data/sources/' + id + '/tables/' + tableName + '/columns',
    method: 'get'
  })
}

/* ============================================================
 * 自然语言查询 / SQL 执行
 * ========================================================== */

export function naturalLanguageQuery(data) {
  return request({
    url: '/data/query',
    method: 'post',
    data
  })
}

export function executeSql(data) {
  return request({
    url: '/data/query/sql',
    method: 'post',
    data
  })
}

/* ============================================================
 * SQL 优化
 * ========================================================== */

export function optimizeSql(data) {
  return request({
    url: '/data/optimize',
    method: 'post',
    data
  })
}

export function auditSql(data) {
  return request({
    url: '/data/security/audit',
    method: 'post',
    data
  })
}

/* ============================================================
 * 查询历史
 * ========================================================== */

export function listQueries(params) {
  return request({
    url: '/data/queries',
    method: 'get',
    params
  })
}

export function saveAsReport(id, name) {
  return request({
    url: '/data/queries/' + id + '/save-report',
    method: 'post',
    params: name ? { name } : {}
  })
}

/* ============================================================
 * 报表管理
 * ========================================================== */

export function listReports(params) {
  return request({
    url: '/data/reports',
    method: 'get',
    params
  })
}

export function updateReport(id, data) {
  return request({
    url: '/data/reports/' + id,
    method: 'put',
    data
  })
}

export function deleteReport(id) {
  return request({
    url: '/data/reports/' + id,
    method: 'delete'
  })
}

export function runReport(id) {
  return request({
    url: '/data/reports/' + id + '/run',
    method: 'post'
  })
}
