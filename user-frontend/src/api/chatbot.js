import request from '../utils/request'

/* ============================================================
 * 会话 / 消息 接口
 * ========================================================== */

// 分页获取会话列表
export function listSessions(params) {
  return request({
    url: '/chatbot/sessions',
    method: 'get',
    params: { current: params.page, size: params.size }
  })
}

// 获取会话消息列表（分页）
export function getSessionMessages(id, params) {
  return request({
    url: '/chatbot/sessions/' + id + '/messages',
    method: 'get',
    params: { current: params.page, size: params.size }
  })
}

// 会话反馈（1 点赞 / -1 点踩 / 0 取消）
export function feedbackSession(id, satisfaction) {
  return request({
    url: '/chatbot/sessions/' + id + '/feedback',
    method: 'post',
    data: { satisfaction }
  })
}

// 转人工
export function transferToHuman(id) {
  return request({
    url: '/chatbot/sessions/' + id + '/transfer-human',
    method: 'post'
  })
}

// 删除会话
export function deleteSession(id) {
  return request({
    url: '/chatbot/sessions/' + id,
    method: 'delete'
  })
}

/* ============================================================
 * 客服配置（按用户+工作空间云端保存）
 * ========================================================== */

export function getChatbotConfig() {
  return request.get('/user/chatbot/config')
}

export function saveChatbotConfig(config) {
  return request.put('/user/chatbot/config', config)
}

/* ============================================================
 * SSE 流式对话（不能用 axios，必须用 fetch + ReadableStream）
 * ========================================================== */

export async function streamChat({
  sessionId,
  message,
  systemPrompt,
  model,
  signal,
  onDelta,
  onSources,
  onDone,
  onError
}) {
  const token = localStorage.getItem('user_token') || ''

  let res
  try {
    res = await fetch('/api/chatbot/chat', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
        ...(token ? { Authorization: 'Bearer ' + token } : {})
      },
      // systemPrompt/model 来自客服配置；后端当前仅消费 sessionId/message，保留透传以便后续支持
      body: JSON.stringify({ sessionId: sessionId ?? null, message, systemPrompt, model }),
      signal
    })
  } catch (e) {
    if (e && e.name === 'AbortError') return
    onError && onError(e)
    return
  }

  if (!res.ok) {
    let msg = 'HTTP ' + res.status
    try {
      const txt = await res.text()
      const obj = JSON.parse(txt)
      if (obj && obj.message) msg = obj.message
    } catch (_) {}
    onError && onError(new Error(msg))
    return
  }

  const reader = res.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let currentEvent = 'message'
  let finished = false

  // eslint-disable-next-line no-constant-condition
  while (true) {
    let chunk
    try {
      chunk = await reader.read()
    } catch (e) {
      if (e && e.name === 'AbortError') return
      onError && onError(e)
      return
    }
    const { done, value } = chunk
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    // 按行处理
    let newlineIdx
    while ((newlineIdx = buffer.indexOf('\n')) >= 0) {
      const line = buffer.slice(0, newlineIdx).replace(/\r$/, '')
      buffer = buffer.slice(newlineIdx + 1)

      if (line === '') {
        // 空行：SSE 事件分隔，重置事件类型
        currentEvent = 'message'
        continue
      }
      if (line.startsWith('event:')) {
        currentEvent = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        const data = line.slice(5).trim()
        if (!data) continue
        try {
          const parsed = JSON.parse(data)
          if (currentEvent === 'delta') {
            onDelta && onDelta(parsed.content || '')
          } else if (currentEvent === 'sources') {
            onSources && onSources(Array.isArray(parsed) ? parsed : parsed.data || [])
          } else if (currentEvent === 'done') {
            finished = true
            onDone && onDone(parsed || {})
            return
          }
        } catch (e) {
          /* 忽略解析失败 */
        }
      }
    }
  }

  // 兜底结束
  if (!finished) {
    onDone && onDone({})
  }
}

/* ============================================================
 * 知识库管理接口
 * ========================================================== */

// 上传文档（multipart/form-data, field: file）
export function uploadDocument(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request({
    url: '/chatbot/kb/upload',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180000
  })
}

// 文档分页列表（title 支持服务端标题模糊搜索）
export function listDocuments(params) {
  return request({
    url: '/chatbot/kb/documents',
    method: 'get',
    params: { current: params.page, size: params.size, status: params.status, title: params.title }
  })
}

// 文档状态统计（服务端全量口径）
export function getDocumentStats() {
  return request({
    url: '/chatbot/kb/documents/stats',
    method: 'get'
  })
}

// 文档详情（含 segments 前 5 段预览）
export function getDocument(id) {
  return request({
    url: '/chatbot/kb/documents/' + id,
    method: 'get'
  })
}

// 删除文档
export function deleteDocument(id) {
  return request({
    url: '/chatbot/kb/documents/' + id,
    method: 'delete'
  })
}

// 重新索引
export function reindexDocument(id) {
  return request({
    url: '/chatbot/kb/documents/' + id + '/reindex',
    method: 'post'
  })
}

// 检索测试
export function searchTest({ question, topK }) {
  return request({
    url: '/chatbot/kb/search-test',
    method: 'post',
    data: { question, topK }
  })
}
