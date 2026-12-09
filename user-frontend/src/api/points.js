import request from '../utils/request'

/**
 * 按功能编码预估积分消耗
 * @param {string} featureCode 功能编码，如 'marketing:generate', 'image:generate', 'video:agent' 等
 * @returns {Promise<{enabled: boolean, cost: number, balance: number, sufficient: boolean}>}
 */
export function estimatePointsByFeature(featureCode) {
  return request({
    url: '/points/estimate-by-feature',
    method: 'get',
    params: { featureCode }
  })
}
