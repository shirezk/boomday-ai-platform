import request from '../utils/request'

/* ============================================================
 * AI Agent 任务接口（架构借鉴 AiToEarn Agent 工作流）
 * ========================================================== */

// 任务列表（分页）
export function listAgentTasks(params) {
  return request({
    url: '/user/agent/tasks',
    method: 'get',
    params: { page: params.page, size: params.size }
  })
}

// 任务详情（含 messages JSON）
export function getAgentTask(id) {
  return request({
    url: '/user/agent/tasks/' + id,
    method: 'get'
  })
}

// 执行 Action（确认执行/跳过/立即发布/修改内容）
export function executeAgentAction(id, data) {
  return request({
    url: '/user/agent/tasks/' + id + '/action',
    method: 'post',
    data
  })
}

/* ============================================================
 * SSE 流式创建任务（不能用 axios，必须用 fetch + ReadableStream）
 *
 * 事件协议：
 *   - task    : { taskId, title }
 *   - message : AgentMessage JSON（type: text/step/action/error/progress）
 *   - done    : { taskId, status }
 * ========================================================== */

export async function streamCreateTask({ prompt, onTask, onMessage, onDone, onError }) {
  const token = localStorage.getItem('user_token') || ''

  let res
  try {
    res = await fetch('/api/user/agent/tasks', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
        ...(token ? { Authorization: 'Bearer ' + token } : {})
      },
      body: JSON.stringify({ prompt })
    })
  } catch (e) {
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
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let newlineIdx
    while ((newlineIdx = buffer.indexOf('\n')) >= 0) {
      const line = buffer.slice(0, newlineIdx).replace(/\r$/, '')
      buffer = buffer.slice(newlineIdx + 1)

      if (line === '') {
        // SSE 事件分隔，重置事件类型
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
          if (currentEvent === 'task') {
            onTask && onTask(parsed || {})
          } else if (currentEvent === 'message') {
            onMessage && onMessage(parsed || {})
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
