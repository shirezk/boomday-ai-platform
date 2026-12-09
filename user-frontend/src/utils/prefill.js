// 预填参数统一编码/解码：query 中使用 URL 安全的 base64，避免中文与特殊字符丢失
// 统一契约：?prefill=<base64(JSON.stringify({ id, name, source, params }))>
const RESERVED_KEYS = [
  'prefill',
  'template',
  'projectId',
  'status',
  'orderId',
  'draftId',
  'taskId',
  'docId',
  'keyword',
  'id'
]

// 非参数元信息，避免写入目标表单
const META_KEYS = ['id', 'name', 'module', 'source', 'params']

function toBase64Unicode(str) {
  const bytes = new TextEncoder().encode(str)
  let binary = ''
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i])
  }
  return btoa(binary)
}

function fromBase64Unicode(base64) {
  const binary = atob(base64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i)
  }
  return new TextDecoder().decode(bytes)
}

// 编码预填参数（URL 安全 base64，去掉末尾 =）
export function encodePrefill(payload) {
  try {
    const json = JSON.stringify(payload || {})
    return toBase64Unicode(json).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
  } catch (e) {
    return ''
  }
}

// 解码预填参数，兼容旧版直接传 JSON 字符串
export function decodePrefill(value) {
  if (!value) return null
  try {
    let base64 = String(value).replace(/-/g, '+').replace(/_/g, '/')
    while (base64.length % 4) base64 += '='
    return JSON.parse(fromBase64Unicode(base64))
  } catch (e) {
    try {
      const decoded = decodeURIComponent(String(value))
      return JSON.parse(decoded)
    } catch (e2) {
      return null
    }
  }
}

// 读取当前路由的预填载荷，兼容旧的 sessionStorage 模板预填
export function getPrefillPayload(route) {
  const fromQuery = decodePrefill(route && route.query ? route.query.prefill : '')
  if (fromQuery) return fromQuery
  const templateId = route && route.query ? route.query.template : ''
  if (templateId) {
    try {
      const payload = JSON.parse(sessionStorage.getItem('market_template_prefill') || 'null')
      if (payload && String(payload.id) === String(templateId)) return payload
    } catch (e) {}
  }
  // 任务历史/最近使用回到原工具时，从 sessionStorage 读取任务参数
  const taskId = route && route.query ? route.query.taskId : ''
  if (taskId) {
    try {
      const payload = JSON.parse(sessionStorage.getItem('task_prefill') || 'null')
      if (payload && String(payload.taskId) === String(taskId)) return payload
    } catch (e) {}
  }
  return null
}

// 汇总预填参数：载荷 params 优先，同时兼容平铺在 query 上的字段
export function getPrefillParams(route) {
  const payload = getPrefillPayload(route)
  const params = {}
  if (payload) {
    if (payload.params && typeof payload.params === 'object') {
      Object.assign(params, payload.params)
    } else {
      // 兼容没有 params 包裹的旧载荷
      Object.entries(payload).forEach(([key, value]) => {
        if (!META_KEYS.includes(key)) params[key] = value
      })
    }
  }
  Object.entries((route && route.query) || {}).forEach(([key, value]) => {
    if (!RESERVED_KEYS.includes(key) && value != null && value !== '') {
      params[key] = value
    }
  })
  return params
}
