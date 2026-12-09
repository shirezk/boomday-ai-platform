<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useVoiceRecorder } from '../../composables/useVoiceRecorder'
import { streamRecognizeSpeech, synthesizeSpeech } from '../../api/voice'
import { streamChat } from '../../api/chatbot'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'

const { requireFeature, hasFeature } = useFeaturePermission()

const running = ref(false)
const status = ref('idle')
const level = ref(0)
const messages = ref([])
const recognizingText = ref('')
const listRef = ref(null)
const points = ref(null)
const asrCost = ref(0)
const chatSessionId = ref(null)

let asrAbort = null
let chatAbort = null
let answerBuffer = ''
let utteranceQueue = []
let processingUtterance = false
let ttsQueue = []
let ttsPlaying = false
let ttsEpoch = 0
let ttsController = null
let currentAudio = null
let currentAudioResolve = null

const STATUS_TEXT = {
  idle: '未开始',
  listening: '正在聆听',
  recognizing: '识别中',
  thinking: '思考中',
  speaking: '播报中'
}

const statusLabel = computed(() => STATUS_TEXT[status.value] || '未开始')
const statusType = computed(() => {
  if (status.value === 'listening') return 'success'
  if (status.value === 'recognizing' || status.value === 'thinking') return 'warning'
  if (status.value === 'speaking') return 'primary'
  return 'info'
})

const {
  supported,
  start: startRecorder,
  stop: stopRecorder,
  setThresholdBoost
} = useVoiceRecorder({
  onUtterance: (payload) => enqueueUtterance(payload),
  onSpeechStart: () => handleSpeechStart(),
  onLevel: (value) => {
    level.value = value
  },
  onError: (e) => ElMessage.error(e?.message || '录音失败')
})

function scrollToBottom() {
  nextTick(() => {
    if (listRef.value) {
      listRef.value.scrollTop = listRef.value.scrollHeight
    }
  })
}

function addMessage(role, content, extra = {}) {
  const message = reactive({
    id: `${role}-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
    role,
    content,
    streaming: false,
    ...extra
  })
  messages.value.push(message)
  scrollToBottom()
  return message
}

async function handleStart() {
  if (!requireFeature('voice_asr')) return
  try {
    await startRecorder()
    running.value = true
    status.value = 'listening'
    setThresholdBoost(1)
    if (!messages.value.length) {
      addMessage('system', '已开启实时语音。请直接说话，我会自动识别并回答；播报时可直接插话打断。')
    }
  } catch (e) {
    ElMessage.error(e?.message || '无法访问麦克风，请检查浏览器权限')
  }
}

function stopAll() {
  running.value = false
  stopRecorder()
  stopSpeaking()
  if (asrAbort) {
    asrAbort.abort()
    asrAbort = null
  }
  if (chatAbort) {
    chatAbort.abort()
    chatAbort = null
  }
  utteranceQueue = []
  recognizingText.value = ''
  status.value = 'idle'
}

function handleSpeechStart() {
  if (ttsPlaying || status.value === 'speaking') {
    stopSpeaking()
  }
  if (chatAbort) {
    chatAbort.abort()
    chatAbort = null
  }
  messages.value.forEach((message) => {
    if (message.role === 'assistant') message.streaming = false
  })
  if (status.value === 'thinking') {
    status.value = 'listening'
  }
}

function enqueueUtterance({ blob, durationMs }) {
  if (!running.value) return
  if (utteranceQueue.length >= 2) {
    utteranceQueue.shift()
  }
  utteranceQueue.push({ blob, durationMs })
  pumpUtterances()
}

async function pumpUtterances() {
  if (processingUtterance || !utteranceQueue.length) return
  processingUtterance = true
  const item = utteranceQueue.shift()
  try {
    await processUtterance(item)
  } finally {
    processingUtterance = false
    if (utteranceQueue.length) pumpUtterances()
  }
}

async function processUtterance({ blob, durationMs }) {
  if (!running.value) return
  const file = new File([blob], `utterance-${Date.now()}.wav`, { type: 'audio/wav' })
  const userMessage = addMessage('user', '', { pending: true })
  status.value = 'recognizing'
  recognizingText.value = ''
  asrAbort = new AbortController()
  const controller = asrAbort
  try {
    const final = await streamRecognizeSpeech({
      audioFile: file,
      language: 'auto',
      durationMs,
      signal: controller.signal,
      onDelta: (data) => {
        recognizingText.value = data.fullText || recognizingText.value + (data.text || '')
        userMessage.content = recognizingText.value
        scrollToBottom()
      }
    })
    userMessage.pending = false
    userMessage.content = final?.text || recognizingText.value
    recognizingText.value = ''
    refreshPoints()
    if (!userMessage.content) {
      userMessage.content = '（未识别到语音）'
      status.value = running.value ? 'listening' : 'idle'
      return
    }
    await sendToChat(userMessage.content)
  } catch (e) {
    if (e?.name === 'AbortError') {
      userMessage.pending = false
      return
    }
    userMessage.pending = false
    userMessage.content = userMessage.content || '（识别失败）'
    status.value = running.value ? 'listening' : 'idle'
    ElMessage.error(e?.message || '语音识别失败')
  } finally {
    if (asrAbort === controller) asrAbort = null
  }
}

async function sendToChat(text) {
  status.value = 'thinking'
  const assistantMessage = addMessage('assistant', '', { streaming: true })
  answerBuffer = ''
  chatAbort = new AbortController()
  const controller = chatAbort
  await streamChat({
    sessionId: chatSessionId.value,
    message: text,
    signal: controller.signal,
    onDelta: (delta) => {
      assistantMessage.content += delta
      answerBuffer += delta
      flushSentences(false)
      scrollToBottom()
    },
    onDone: (data) => {
      assistantMessage.streaming = false
      if (data?.sessionId) chatSessionId.value = data.sessionId
      flushSentences(true)
      if (status.value === 'thinking') {
        status.value = running.value ? 'listening' : 'idle'
      }
      refreshPoints()
    },
    onError: (error) => {
      assistantMessage.streaming = false
      if (!assistantMessage.content) assistantMessage.content = '回答失败，请重试。'
      status.value = running.value ? 'listening' : 'idle'
      ElMessage.error(error?.message || '对话失败')
    }
  }).finally(() => {
    if (chatAbort === controller) chatAbort = null
  })
}

function findSentenceEnd(text) {
  const match = /[。！？!?；;\n]/.exec(text)
  if (match) return match.index
  if (text.length > 60) {
    const comma = text.lastIndexOf('，', 60)
    return comma > 20 ? comma + 1 : 60
  }
  return -1
}

function flushSentences(final) {
  let guard = 0
  while (answerBuffer && guard < 12) {
    const end = findSentenceEnd(answerBuffer)
    if (end < 0) break
    const sentence = answerBuffer.slice(0, end + 1).trim()
    answerBuffer = answerBuffer.slice(end + 1)
    guard += 1
    if (sentence) enqueueTts(sentence)
  }
  if (final && answerBuffer.trim()) {
    enqueueTts(answerBuffer.trim())
    answerBuffer = ''
  }
}

function stripMarkdown(text) {
  return String(text || '')
    .replace(/```[\s\S]*?```/g, '')
    .replace(/\[(.*?)\]\(.*?\)/g, '$1')
    .replace(/[*#>`_~]/g, '')
    .trim()
}

function enqueueTts(text) {
  if (!hasFeature('voice_tts')) return
  const clean = stripMarkdown(text)
  if (!clean) return
  ttsQueue.push(clean)
  pumpTts()
}

async function pumpTts() {
  if (ttsPlaying || !ttsQueue.length || !running.value) return
  ttsPlaying = true
  const epoch = ttsEpoch
  status.value = 'speaking'
  setThresholdBoost(2.5)
  const text = ttsQueue.shift()
  const controller = new AbortController()
  ttsController = controller
  try {
    const result = await synthesizeSpeech(
      {
        text,
        voiceId: 'mimo_default',
        model: 'mimo-v2.5-tts'
      },
      { signal: controller.signal, silent: true }
    )
    if (epoch !== ttsEpoch) return
    if (result?.audioUrl) {
      await playAudio(result.audioUrl)
    }
  } catch (e) {
    // 用户打断或播报失败都不阻断后续对话
  } finally {
    if (ttsController === controller) ttsController = null
    if (epoch === ttsEpoch) {
      ttsPlaying = false
      if (!ttsQueue.length) {
        setThresholdBoost(1)
        if (status.value === 'speaking') {
          status.value = running.value ? 'listening' : 'idle'
        }
      }
      pumpTts()
    }
  }
}

function playAudio(url) {
  return new Promise((resolve) => {
    const audio = new Audio(url)
    currentAudio = audio
    currentAudioResolve = resolve
    const finish = () => {
      if (currentAudio === audio) {
        currentAudio = null
        currentAudioResolve = null
      }
      resolve()
    }
    audio.onended = finish
    audio.onerror = finish
    audio.play().catch(finish)
  })
}

function stopSpeaking() {
  ttsEpoch += 1
  ttsQueue = []
  if (ttsController) {
    ttsController.abort()
    ttsController = null
  }
  if (currentAudio) {
    try {
      currentAudio.pause()
      currentAudio.src = ''
    } catch (e) {
      /* ignore */
    }
  }
  if (currentAudioResolve) {
    const resolve = currentAudioResolve
    currentAudioResolve = null
    resolve()
  }
  currentAudio = null
  ttsPlaying = false
  setThresholdBoost(1)
  if (status.value === 'speaking') {
    status.value = running.value ? 'listening' : 'idle'
  }
}

async function refreshPoints() {
  try {
    points.value = await getPoints()
  } catch (e) {
    /* 积分展示失败不影响对话 */
  }
}

async function fetchCost() {
  try {
    const res = await estimatePointsByFeature('voice_asr')
    asrCost.value = res?.cost || 0
  } catch (e) {
    asrCost.value = 0
  }
}

function formatLevel(value) {
  return `${Math.round(Math.min(1, Math.max(0, value)) * 100)}%`
}

onMounted(() => {
  refreshPoints()
  fetchCost()
})

onBeforeUnmount(() => {
  stopAll()
})
</script>

<template>
  <div class="realtime-page">
    <div class="page-inner">
      <header class="page-header">
        <div>
          <h1 class="page-title">实时语音</h1>
          <p class="page-subtitle">
            说完一句自动断句识别，交给智能客服回答并语音播报；播报中可直接插话打断。
          </p>
        </div>
        <div class="header-meta">
          <el-tag :type="statusType" effect="light" round>{{ statusLabel }}</el-tag>
          <span v-if="points != null" class="points-hint">积分 {{ points }}</span>
        </div>
      </header>

      <el-alert
        v-if="!supported"
        title="当前浏览器不支持实时录音"
        description="请使用 Chrome / Edge 最新版，并通过 HTTPS 或 localhost 访问。"
        type="warning"
        show-icon
        :closable="false"
        class="support-alert"
      />

      <section ref="listRef" class="conversation">
        <div v-if="!messages.length" class="empty-state">
          <div class="empty-icon">
            <svg viewBox="0 0 24 24" width="42" height="42" fill="none">
              <path
                d="M12 3a3 3 0 00-3 3v6a3 3 0 006 0V6a3 3 0 00-3-3z"
                fill="currentColor"
                opacity="0.35"
              />
              <path
                d="M5 11a7 7 0 0014 0M12 18v3"
                stroke="currentColor"
                stroke-width="2"
                stroke-linecap="round"
              />
            </svg>
          </div>
          <p class="empty-title">点击下方麦克风开始</p>
          <p class="empty-desc">建议佩戴耳机，减少播报声音被麦克风再次采集。</p>
        </div>

        <div
          v-for="message in messages"
          :key="message.id"
          class="message-row"
          :class="`is-${message.role}`"
        >
          <div class="bubble" :class="{ 'is-pending': message.pending }">
            <div v-if="message.role === 'system'" class="system-text">{{ message.content }}</div>
            <template v-else>
              <div class="bubble-text">{{ message.content || (message.pending ? '识别中…' : '') }}</div>
              <span v-if="message.streaming" class="typing-dot">▍</span>
            </template>
          </div>
        </div>

      </section>

      <section class="control-card">
        <div class="level-wrap">
          <div class="level-bar">
            <div class="level-fill" :style="{ width: formatLevel(level) }"></div>
          </div>
          <span class="level-text">麦克风 {{ formatLevel(level) }}</span>
        </div>

        <div class="control-main">
          <el-button
            v-if="!running"
            type="primary"
            size="large"
            class="mic-btn"
            :disabled="!supported"
            @click="handleStart"
          >
            <span class="mic-dot"></span>
            开始说话
          </el-button>
          <el-button v-else type="danger" plain size="large" class="mic-btn" @click="stopAll">
            停止对话
          </el-button>
        </div>

        <p class="control-tip">
          每次识别约消耗 {{ asrCost }} 积分；语音合成按句计费。单句最长 15 秒，静音 0.6 秒自动断句。
        </p>
        <p v-if="!hasFeature('voice_tts')" class="control-tip is-warning">
          当前会员不含语音合成权限，将只显示文字回答，不进行播报。
        </p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.realtime-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 28px clamp(16px, 6vw, 80px) 48px;
}

.page-inner {
  max-width: 960px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-height: calc(100vh - 140px);
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.page-title {
  margin: 0 0 6px;
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
}

.page-subtitle {
  margin: 0;
  font-size: 14px;
  color: var(--ds-text-tertiary);
  line-height: 1.7;
}

.header-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.points-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.support-alert {
  border-radius: 12px;
}

.conversation {
  flex: 1;
  min-height: 320px;
  max-height: calc(100vh - 420px);
  overflow-y: auto;
  padding: 20px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 18px;
  box-shadow: var(--ds-shadow);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.empty-state {
  margin: auto;
  text-align: center;
  padding: 36px 16px;
}

.empty-icon {
  color: var(--ds-primary);
  margin-bottom: 10px;
}

.empty-title {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.empty-desc {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.message-row {
  display: flex;
}

.message-row.is-user {
  justify-content: flex-end;
}

.message-row.is-assistant {
  justify-content: flex-start;
}

.message-row.is-system {
  justify-content: center;
}

.bubble {
  max-width: 78%;
  padding: 11px 14px;
  border-radius: 14px;
  font-size: 14px;
  line-height: 1.75;
  word-break: break-word;
  white-space: pre-wrap;
}

.is-user .bubble {
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
  color: #fff;
  border-bottom-right-radius: 4px;
}

.is-assistant .bubble {
  background: var(--ds-bg-page);
  color: var(--ds-text);
  border: 1px solid var(--ds-border);
  border-bottom-left-radius: 4px;
}

.is-system .bubble {
  background: transparent;
  color: var(--ds-text-tertiary);
  font-size: 12px;
  padding: 4px 12px;
}

.bubble.is-pending {
  opacity: 0.72;
}

.system-text {
  text-align: center;
}

.typing-dot {
  display: inline-block;
  margin-left: 2px;
  color: var(--ds-primary);
  animation: blink 0.9s steps(2, start) infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.control-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 18px;
  padding: 18px 22px 16px;
  box-shadow: var(--ds-shadow);
}

.level-wrap {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.level-bar {
  flex: 1;
  height: 6px;
  background: rgba(77, 107, 254, 0.12);
  border-radius: 999px;
  overflow: hidden;
}

.level-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #6f86ff, var(--ds-primary));
  transition: width 0.08s linear;
}

.level-text {
  width: 92px;
  text-align: right;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-variant-numeric: tabular-nums;
}

.control-main {
  display: flex;
  justify-content: center;
}

.mic-btn {
  min-width: 180px;
  height: 48px;
  border-radius: 999px;
  font-size: 15px;
  font-weight: 600;
}

.mic-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  margin-right: 8px;
  border-radius: 50%;
  background: #fff;
  vertical-align: middle;
}

.control-tip {
  margin: 12px 0 0;
  text-align: center;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.control-tip.is-warning {
  color: #d97706;
}

@media (max-width: 720px) {
  .page-header {
    flex-direction: column;
  }

  .conversation {
    max-height: none;
    min-height: 260px;
  }

  .bubble {
    max-width: 88%;
  }

  .level-text {
    width: 76px;
  }
}
</style>
