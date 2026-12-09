import { onBeforeUnmount, ref } from 'vue'
import { getWorkflowRun, streamWorkflowRun } from '../api/workflowAgent'

const TERMINAL = ['success', 'partial_success', 'failed', 'cancelled']
const STALE_MS = 30000
const MAX_RETRIES = 5

export function useWorkflowRun() {
  const run = ref(null)
  const steps = ref([])
  const artifacts = ref([])
  const pendingAction = ref(null)
  const connected = ref(false)
  const stale = ref(false)
  const polling = ref(false)
  const lastError = ref('')
  const progressMap = ref({})

  let abortController = null
  let lastEventId = 0
  let retryCount = 0
  let stopped = false
  let runIdRef = null
  let staleTimer = null
  let pollTimer = null

  const clearTimers = () => {
    if (staleTimer) {
      clearTimeout(staleTimer)
      staleTimer = null
    }
    if (pollTimer) {
      clearInterval(pollTimer)
      pollTimer = null
    }
    polling.value = false
  }

  const armStaleTimer = () => {
    if (staleTimer) clearTimeout(staleTimer)
    staleTimer = setTimeout(() => {
      stale.value = true
    }, STALE_MS)
  }

  const markAlive = () => {
    stale.value = false
    armStaleTimer()
  }

  const applyDetail = (detail) => {
    run.value = detail || null
    steps.value = detail?.steps ? [...detail.steps] : []
    artifacts.value = detail?.artifacts ? [...detail.artifacts] : []
    if (run.value && TERMINAL.includes(run.value.status)) {
      pendingAction.value = null
      stopped = true
      clearTimers()
    }
  }

  const refresh = async (runId) => {
    const detail = await getWorkflowRun(runId)
    applyDetail(detail)
    return detail
  }

  const upsertStep = (payload) => {
    const index = steps.value.findIndex((item) => item.stepKey === payload.stepKey)
    if (index < 0) {
      steps.value.push({
        stepKey: payload.stepKey,
        name: payload.name,
        stepType: payload.stepType,
        seq: payload.seq,
        status: payload.status,
        pointsCost: payload.pointsCost,
        errorMsg: payload.message
      })
      return
    }
    const current = steps.value[index]
    steps.value[index] = {
      ...current,
      name: payload.name || current.name,
      stepType: payload.stepType || current.stepType,
      seq: payload.seq ?? current.seq,
      status: payload.status || current.status,
      pointsCost: payload.pointsCost ?? current.pointsCost,
      errorMsg: payload.message ?? current.errorMsg
    }
  }

  const upsertArtifact = (payload) => {
    const index = artifacts.value.findIndex((item) => item.id === payload.id)
    if (index < 0) {
      artifacts.value.push(payload)
    } else {
      artifacts.value[index] = payload
    }
  }

  const handleEvent = (id) => {
    lastEventId = Number(id || lastEventId) || lastEventId
    markAlive()
  }

  const startPolling = (runId) => {
    if (pollTimer) return
    polling.value = true
    pollTimer = setInterval(async () => {
      if (stopped) {
        clearTimers()
        return
      }
      try {
        const detail = await refresh(runId)
        if (detail && TERMINAL.includes(detail.status)) {
          stopped = true
          clearTimers()
        }
      } catch (e) {
        /* 轮询失败时继续重试 */
      }
    }, 3000)
  }

  const connect = async (runId, options = {}) => {
    if (!runId) return
    runIdRef = runId
    if (abortController) {
      abortController.abort()
    }
    if (options.resetRetry) {
      retryCount = 0
    }
    stopped = false
    abortController = new AbortController()
    connected.value = true
    markAlive()
    try {
      await streamWorkflowRun({
        runId,
        lastEventId,
        signal: abortController.signal,
        handlers: {
          __heartbeat: () => markAlive(),
          run: (data, id) => {
            handleEvent(id)
            if (run.value) {
              run.value = {
                ...run.value,
                status: data.status || run.value.status,
                currentStepKey: data.currentStepKey || run.value.currentStepKey
              }
            }
          },
          step: (data, id) => {
            handleEvent(id)
            upsertStep(data)
          },
          progress: (data, id) => {
            handleEvent(id)
            progressMap.value = { ...progressMap.value, [data.stepKey]: data }
          },
          artifact: (data, id) => {
            handleEvent(id)
            upsertArtifact(data)
          },
          action_required: (data, id) => {
            handleEvent(id)
            pendingAction.value = data
          },
          error: (data, id) => {
            handleEvent(id)
            lastError.value = data.message || '步骤执行失败'
          },
          done: (data, id) => {
            handleEvent(id)
            pendingAction.value = null
            if (run.value) {
              run.value = { ...run.value, status: data.status || run.value.status }
            }
            stopped = true
            clearTimers()
          }
        }
      })
      if (!stopped && run.value && !TERMINAL.includes(run.value.status)) {
        scheduleReconnect(runId)
      }
    } catch (e) {
      if (e && e.name === 'AbortError') return
      if (stopped) return
      lastError.value = e.message || '运行事件连接失败'
      scheduleReconnect(runId)
    } finally {
      connected.value = false
    }
  }

  const scheduleReconnect = (runId) => {
    if (stopped) return
    if (retryCount >= MAX_RETRIES) {
      // 5 次指数退避仍失败后降级为 3 秒轮询
      startPolling(runId)
      return
    }
    const delay = Math.min(8000, 1000 * 2 ** retryCount)
    retryCount += 1
    setTimeout(() => {
      if (!stopped) connect(runId)
    }, delay)
  }

  const disconnect = () => {
    stopped = true
    if (abortController) {
      abortController.abort()
      abortController = null
    }
    connected.value = false
    stale.value = false
    clearTimers()
  }

  onBeforeUnmount(disconnect)

  return {
    run,
    steps,
    artifacts,
    pendingAction,
    connected,
    stale,
    polling,
    lastError,
    progressMap,
    refresh,
    connect,
    disconnect,
    applyDetail,
    runIdRef
  }
}
