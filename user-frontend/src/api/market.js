import request from '../utils/request'

// 模板列表(分类筛选+关键词+排序)
export function getMarketTemplates(params) {
  return request.get('/market/templates', { params })
}

// 模板详情
export function getMarketTemplateDetail(id) {
  return request.get(`/market/templates/${id}`)
}

// 分类列表
export function getMarketCategories() {
  return request.get('/market/categories')
}

// 推荐模板
export function getMarketRecommended() {
  return request.get('/market/recommended')
}

// 使用模板(自增使用次数，返回预填参数)
export function useMarketTemplate(id) {
  return request.post(`/market/templates/${id}/use`)
}

// 模板评分
export function rateMarketTemplate(id, rating) {
  return request.post(`/market/templates/${id}/rate`, { rating })
}

// 模板效果榜
export function getTemplateEffectRanking(limit = 5) {
  return request.get('/market/templates/effect-ranking', { params: { limit } })
}

// 单模板效果
export function getTemplateEffect(id) {
  return request.get(`/market/templates/${id}/effect`)
}
