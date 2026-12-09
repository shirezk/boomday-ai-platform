import request from '../utils/request'

// 选题简报：定位、标题、大纲、金句与素材清单
export function planWechatArticleBrief(data) {
  return request.post('/wechat/article/brief', data, { timeout: 180000 })
}

// 正文写作：按简报生成文章 Markdown
export function writeWechatArticle(data) {
  return request.post('/wechat/article/write', data, { timeout: 300000 })
}

// 发布前质检 / 去 AI 味
export function reviewWechatArticle(data) {
  return request.post('/wechat/article/review', data, { timeout: 180000 })
}

// ---------- 文章项目 ----------
export function createWechatArticleProject(data) {
  return request.post('/wechat/article/projects', data)
}

export function listWechatArticleProjects() {
  return request.get('/wechat/article/projects')
}

export function getWechatArticleProject(id) {
  return request.get(`/wechat/article/projects/${id}`)
}

export function updateWechatArticleProject(id, data) {
  return request.put(`/wechat/article/projects/${id}`, data)
}

export function deleteWechatArticleProject(id) {
  return request.delete(`/wechat/article/projects/${id}`)
}
