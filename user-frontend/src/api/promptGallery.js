import request from '../utils/request'

// 提示词模板库列表
export function getPromptGallery(params) {
  return request({
    url: '/user/prompts/gallery',
    method: 'get',
    params: {
      page: params.page,
      size: params.size,
      category: params.category || undefined,
      keyword: params.keyword || undefined
    }
  })
}

// 获取分类列表
export function getPromptCategories() {
  return request({
    url: '/user/prompts/categories',
    method: 'get'
  })
}

// 获取模板详情
export function getPromptDetail(id) {
  return request({
    url: '/user/prompts/' + id,
    method: 'get'
  })
}

// 使用模板(usage_count+1,返回模板内容)
export function usePrompt(id) {
  return request({
    url: '/user/prompts/' + id + '/use',
    method: 'post'
  })
}

// 提示词评分（按模板ID）
export function ratePrompt(id) {
  return request({
    url: '/user/prompts/' + id + '/rate',
    method: 'post'
  })
}

// 提示词内容评分（直接输入内容）
export function ratePromptContent(data) {
  return request({
    url: '/user/prompts/rate',
    method: 'post',
    data
  })
}
