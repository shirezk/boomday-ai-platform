import request from '../utils/request'

/* ============================================================
 * 产品埋点
 * ========================================================== */

// 上报埋点事件：支持单个事件对象或事件数组，批量上限 50
export function trackEvent(events) {
  const payload = Array.isArray(events) ? events : [events]
  return request({
    url: '/user/events',
    method: 'post',
    data: payload,
    silent: true
  })
}
