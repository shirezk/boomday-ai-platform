import request from '../utils/request'

// 商品套图
export function submitProductSet(data) {
  return request({ url: '/ecommerce/product-set/submit', method: 'post', data, timeout: 180000 })
}
export function getProductSet(taskId) {
  return request({ url: `/ecommerce/product-set/${taskId}`, method: 'get' })
}

// A+详情
export function submitAplusDetail(data) {
  return request({ url: '/ecommerce/aplus/submit', method: 'post', data, timeout: 180000 })
}
export function getAplusDetail(taskId) {
  return request({ url: `/ecommerce/aplus/${taskId}`, method: 'get' })
}

// 服饰穿搭
export function submitWearing(data) {
  return request({ url: '/ecommerce/wearing/submit', method: 'post', data, timeout: 180000 })
}
export function getWearing(taskId) {
  return request({ url: `/ecommerce/wearing/${taskId}`, method: 'get' })
}

// 爆款复刻
export function submitHitReplica(data) {
  return request({ url: '/ecommerce/replica/submit', method: 'post', data, timeout: 180000 })
}
export function getHitReplica(taskId) {
  return request({ url: `/ecommerce/replica/${taskId}`, method: 'get' })
}

// 电商详情页
export function submitDetailPage(data) {
  return request({ url: '/ecommerce/detail-page/submit', method: 'post', data, timeout: 180000 })
}
export function getDetailPage(taskId) {
  return request({ url: `/ecommerce/detail-page/${taskId}`, method: 'get' })
}

// 商品换背景
export function submitChangeBg(data) {
  return request({ url: '/ecommerce/change-bg/submit', method: 'post', data, timeout: 180000 })
}
export function getChangeBg(taskId) {
  return request({ url: `/ecommerce/change-bg/${taskId}`, method: 'get' })
}

// 商品白底图
export function submitWhiteBg(data) {
  return request({ url: '/ecommerce/white-bg/submit', method: 'post', data, timeout: 180000 })
}
export function getWhiteBg(taskId) {
  return request({ url: `/ecommerce/white-bg/${taskId}`, method: 'get' })
}

// 商品多视角图
export function submitMultiView(data) {
  return request({ url: '/ecommerce/multi-view/submit', method: 'post', data, timeout: 180000 })
}
export function getMultiView(taskId) {
  return request({ url: `/ecommerce/multi-view/${taskId}`, method: 'get' })
}

// 电商示例图（效果示意 / 创作案例）
export function getEcommerceShowcase(scene) {
  return request({ url: '/ecommerce/showcase', method: 'get', params: { scene } })
}
export function retryEcommerceShowcase(scene) {
  return request({ url: '/ecommerce/showcase/retry', method: 'post', params: { scene } })
}

// AI帮写卖点
export function aiWriteSellingPoints(data) {
  return request({
    url: '/ecommerce/ai-write/selling-points',
    method: 'post',
    data,
    timeout: 60000
  })
}

// 重试子任务
export function retrySubTask(subTaskId) {
  return request({ url: `/ecommerce/retry/${subTaskId}`, method: 'post' })
}
