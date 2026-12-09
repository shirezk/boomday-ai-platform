/**
 * A8 流式生成（SSE）：使用 fetch 读取 POST 响应流，逐事件回调。
 * Spring SseEmitter 输出格式为 "event:xxx\ndata:{...}\n\n"。
 */
export async function streamGenerate(payload, handlers = {}, signal) {
  const token = localStorage.getItem('user_token')
  const response = await fetch('/api/user/generate/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {})
    },
    body: JSON.stringify(payload),
    signal
  })
  if (!response.ok) {
    let message = '流式生成失败'
    try {
      const data = await response.json()
      if (data && data.message) message = data.message
    } catch (e) {
      // 非 JSON 错误响应，保留默认提示
    }
    throw new Error(message)
  }
  if (!response.body) {
    throw new Error('当前浏览器不支持流式响应')
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let eventName = 'message'
  let dataLines = []

  const dispatch = () => {
    if (!dataLines.length) {
      eventName = 'message'
      return
    }
    const raw = dataLines.join('\n')
    let data = raw
    try {
      data = JSON.parse(raw)
    } catch (e) {
      // 非 JSON data 原样透传
    }
    const handler = handlers[eventName]
    if (handler) handler(data)
    eventName = 'message'
    dataLines = []
  }

  const consumeLine = (line) => {
    if (line === '') {
      dispatch()
      return
    }
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim())
    }
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    let idx = buffer.indexOf('\n')
    while (idx >= 0) {
      consumeLine(buffer.slice(0, idx).replace(/\r$/, ''))
      buffer = buffer.slice(idx + 1)
      idx = buffer.indexOf('\n')
    }
  }
  if (buffer.length) consumeLine(buffer.replace(/\r$/, ''))
  dispatch()
}
