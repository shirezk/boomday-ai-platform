import request from '../utils/request'

export function getVoiceModels(params) {
  return request.get('/voice/models', { params })
}

export function getTtsModels() {
  return request.get('/voice/tts/models')
}

export function getVoiceLlmModels(type) {
  return request.get('/voice/llm-models', { params: { type } })
}

export function synthesizeSpeech(data, config) {
  return request.post('/voice/tts', data, { timeout: 180000, ...(config || {}) })
}

export function recognizeSpeech(formData, onProgress) {
  return request.post('/voice/asr', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180000,
    onUploadProgress: onProgress
  })
}

/**
 * 单句流式语音识别（SSE）。
 * 返回 Promise<finalPayload>；识别失败抛出带 code/retryable 的 Error。
 */
export async function streamRecognizeSpeech({
  audioFile,
  language = 'auto',
  durationMs,
  signal,
  onDelta
}) {
  const token = localStorage.getItem('user_token') || ''
  const formData = new FormData()
  formData.append('audioFile', audioFile)
  formData.append('language', language)
  if (durationMs) {
    formData.append('durationMs', String(Math.round(durationMs)))
  }

  const response = await fetch('/api/voice/asr/stream', {
    method: 'POST',
    headers: {
      Accept: 'text/event-stream',
      ...(token ? { Authorization: 'Bearer ' + token } : {})
    },
    body: formData,
    signal
  })

  const contentType = response.headers.get('content-type') || ''
  if (!response.ok || !contentType.includes('text/event-stream')) {
    let message = '语音识别失败'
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
  let dataLines = []
  let finalPayload = null
  let streamError = null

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
      /* 非 JSON 数据原样透传 */
    }
    if (eventName === 'delta') {
      onDelta && onDelta(data)
    } else if (eventName === 'final') {
      finalPayload = data
    } else if (eventName === 'error') {
      streamError = data
    }
    eventName = 'message'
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
          /* SSE 心跳 */
        } else if (line.startsWith('event:')) {
          eventName = line.slice(6).trim()
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trim())
        }
        index = buffer.indexOf('\n')
      }
      if (finalPayload || streamError) break
    }
  } finally {
    try {
      await reader.cancel()
    } catch (e) {
      /* 已结束 */
    }
  }

  if (streamError) {
    const error = new Error(streamError.message || '语音识别失败')
    error.code = streamError.code
    error.retryable = streamError.retryable
    throw error
  }
  if (!finalPayload) {
    throw new Error('语音识别未返回结果')
  }
  return finalPayload
}
