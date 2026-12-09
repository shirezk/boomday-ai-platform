import request from '../utils/request'

/* ============================================================
 * 品牌资产
 * ========================================================== */

export function getBrands() {
  return request.get('/user/brands')
}

export function getBrand(id) {
  return request.get(`/user/brands/${id}`)
}

export function createBrand(data) {
  return request.post('/user/brands', data)
}

export function updateBrand(id, data) {
  return request.put(`/user/brands/${id}`, data)
}

export function deleteBrand(id) {
  return request.delete(`/user/brands/${id}`)
}

export function getBrandAssets(id) {
  return request.get(`/user/brands/${id}/assets`)
}

export function addBrandAsset(id, data) {
  return request.post(`/user/brands/${id}/assets`, data)
}

export function deleteBrandAsset(assetId) {
  return request.delete(`/user/brands/assets/${assetId}`)
}
