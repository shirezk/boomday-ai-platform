import request from '../utils/request'

export function getWorkflowCatalog() {
  return request.get('/workflows/agent/catalog')
}

export function getWorkflowDefinition(code) {
  return request.get(`/workflows/agent/catalog/${code}`)
}

export function quoteWorkflow(data) {
  return request.post('/workflows/agent/quote', data)
}

export function createWorkflowRun(data) {
  return request.post('/workflows/agent/runs', data)
}

export function listWorkflowRuns(params) {
  return request.get('/workflows/agent/runs', { params })
}

export function getWorkflowRun(runId) {
  return request.get(`/workflows/agent/runs/${runId}`)
}

export function getLatestWorkflowInput(workflowCode) {
  return request.get('/workflows/agent/runs/latest-input', { params: { workflowCode } })
}

export function getWorkflowRunInput(runId) {
  return request.get(`/workflows/agent/runs/${runId}/input`)
}

export function updateWorkflowArtifact(runId, artifactId, content) {
  return request.put(`/workflows/agent/runs/${runId}/artifacts/${artifactId}`, { content })
}

export function getWorkflowArtifactVersions(runId, artifactId) {
  return request.get(`/workflows/agent/runs/${runId}/artifacts/${artifactId}/versions`)
}

export function restoreWorkflowArtifactVersion(runId, artifactId, versionId) {
  return request.post(`/workflows/agent/runs/${runId}/artifacts/${artifactId}/versions/${versionId}/restore`)
}

export function favoriteWorkflowArtifact(runId, artifactId) {
  return request.post(`/workflows/agent/runs/${runId}/artifacts/${artifactId}/favorite`)
}

export function setWorkflowArtifactCover(runId, artifactId) {
  return request.post(`/workflows/agent/runs/${runId}/artifacts/${artifactId}/cover`)
}

export function clearWorkflowCover(runId) {
  return request.delete(`/workflows/agent/runs/${runId}/cover`)
}

export function executeWorkflowAction(runId, data) {
  return request.post(`/workflows/agent/runs/${runId}/actions`, data)
}

export function regenerateWorkflowArtifact(runId, artifactId) {
  return request.post(`/workflows/agent/runs/${runId}/artifacts/${artifactId}/regenerate`)
}

export function publishWorkflowRun(runId, data) {
  return request.post(`/workflows/agent/runs/${runId}/publish`, data || {})
}

export function saveWorkflowRunAsTemplate(runId, data) {
  return request.post(`/workflows/agent/runs/${runId}/save-template`, data || {})
}

export function deleteWorkflowRun(runId) {
  return request.delete(`/workflows/agent/runs/${runId}`)
}

export function downloadWorkflowZip(urls) {
  return request.post('/media/download-zip', { urls }, { responseType: 'blob', timeout: 180000 })
}

/**
 * 订阅工作流运行事件（SSE）。
 * 返回 Promise<{ status }>，流结束时 resolve；失败时抛出带 status 的 Error。
 */
export async function streamWorkflowRun({ runId, lastEventId, signal, handlers = {} }) {
  const token = localStorage.getItem('user_token') || ''
  const headers = {
    Accept: 'text/event-stream'
  }
  if (token) headers.Authorization = 'Bearer ' + token
  if (lastEventId) headers['Last-Event-ID'] = String(lastEventId)

  const response = await fetch(`/api/workflows/agent/runs/${runId}/stream`, {
    method: 'GET',
    headers,
    signal
  })
  const contentType = response.headers.get('content-type') || ''
  if (!response.ok || !contentType.includes('text/event-stream')) {
    let message = '运行事件订阅失败'
    try {
      const data = await response.json()
      if (data && data.message) message = data.message
    } catch (e) {
      /* 非 JSON 错误响应 */
    }
    const error = new Error(message)
    error.status = response.status
    throw error
  }
  if (!response.body) {
    throw new Error('当前浏览器不支持流式响应')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let eventName = 'message'
  let eventId = ''
  let dataLines = []
  let finished = false

  const dispatch = () => {
    if (!dataLines.length) {
      eventName = 'message'
      eventId = ''
      return
    }
    const raw = dataLines.join('\n')
    let data = raw
    try {
      data = JSON.parse(raw)
    } catch (e) {
      /* 非 JSON 原样透传 */
    }
    const handler = handlers[eventName]
    if (typeof handler === 'function') handler(data, eventId)
    if (eventName === 'done') finished = true
    eventName = 'message'
    eventId = ''
    dataLines = []
  }

  try {
    // eslint-disable-next-line no-constant-condition
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      let index = buffer.indexOf('\n')
      while (index >= 0) {
        const line = buffer.slice(0, index).replace(/\r$/, '')
        buffer = buffer.slice(index + 1)
        if (line === '') {
          dispatch()
        } else if (line.startsWith(':')) {
          if (typeof handlers.__heartbeat === 'function') handlers.__heartbeat()
        } else if (line.startsWith('event:')) {
          eventName = line.slice(6).trim()
        } else if (line.startsWith('id:')) {
          eventId = line.slice(3).trim()
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trim())
        }
        index = buffer.indexOf('\n')
      }
      if (finished) break
    }
  } finally {
    try {
      await reader.cancel()
    } catch (e) {
      /* 已结束 */
    }
  }
  return { status: finished ? 'done' : 'closed' }
}
