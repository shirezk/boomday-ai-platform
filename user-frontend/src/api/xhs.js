import request from '../utils/request'

// 发布前质检（规则 + AI）
export function reviewXhs(data) {
  return request.post('/xhs/review', data, { timeout: 120000 })
}

// 一键改写标题/正文/标签
export function rewriteXhs(data) {
  return request.post('/xhs/rewrite', data, { timeout: 120000 })
}

// 选题简报
export function planXhsTopic(data) {
  return request.post('/xhs/topic-plan', data, { timeout: 120000 })
}

// 封面策划
export function planXhsCover(data) {
  return request.post('/xhs/cover-plan', data, { timeout: 120000 })
}

// 置顶评论
export function generatePinnedComment(data) {
  return request.post('/xhs/pinned-comment', data, { timeout: 120000 })
}

// ---------- 笔记项目 ----------
export function createXhsProject(data) {
  return request.post('/xhs/projects', data)
}

export function listXhsProjects() {
  return request.get('/xhs/projects')
}

export function getXhsProject(id) {
  return request.get(`/xhs/projects/${id}`)
}

export function updateXhsProject(id, data) {
  return request.put(`/xhs/projects/${id}`, data)
}

export function deleteXhsProject(id) {
  return request.delete(`/xhs/projects/${id}`)
}
