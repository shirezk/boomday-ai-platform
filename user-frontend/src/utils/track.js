/**
 * 轻量埋点：使用 fetch keepalive 上报，失败静默。
 * 不使用 sendBeacon，因为其无法携带 Authorization 头，会被鉴权拦截。
 */
const ENDPOINT = '/api/user/events'

function buildEvent(eventName, props) {
  const { taskId = null, ...rest } = props || {}
  const page = typeof window !== 'undefined' && window.location ? window.location.pathname : null
  return { eventName, page, taskId, properties: rest }
}

export function track(eventName, props = {}) {
  if (!eventName) return
  try {
    const token = localStorage.getItem('user_token')
    // 未登录时不上报，避免产生 401 噪音
    if (!token) return
    const body = JSON.stringify([buildEvent(eventName, props)])
    fetch(ENDPOINT, {
      method: 'POST',
      keepalive: true,
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body
    }).catch(() => {})
  } catch (e) {
    // 埋点失败静默，不影响业务
  }
}
