import request from '../utils/request'

/* ============================================================
 * 资产中心
 * ========================================================== */

// 资产分页列表（支持 assetType 类型筛选、keyword 匹配名称/URL）
export function listAssets(params) {
  return request({
    url: '/user/assets',
    method: 'get',
    params
  })
}

// 删除单条资产（后端为软删除）
export function deleteAsset(id) {
  return request({
    url: '/user/assets/' + id,
    method: 'delete'
  })
}
