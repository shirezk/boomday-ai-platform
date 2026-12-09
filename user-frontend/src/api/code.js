import request from '../utils/request'

// 代码生成
export function generateCode(data) {
  return request.post('/code/generate', data, { timeout: 180000 })
}

// 代码解释
export function explainCode(data) {
  return request.post('/code/explain', data, { timeout: 180000 })
}

// 代码优化
export function optimizeCode(data) {
  return request.post('/code/optimize', data, { timeout: 180000 })
}

// 添加注释
export function commentCode(data) {
  return request.post('/code/comment', data, { timeout: 180000 })
}

// 代码审查
export function reviewCode(data) {
  return request.post('/code/review', data, { timeout: 180000 })
}

// 生成测试用例
export function generateTest(data) {
  return request.post('/code/test', data, { timeout: 180000 })
}

// 重构建议
export function refactorCode(data) {
  return request.post('/code/refactor', data, { timeout: 180000 })
}

// 获取积分余额
export function getPoints() {
  return request.get('/user/points')
}
