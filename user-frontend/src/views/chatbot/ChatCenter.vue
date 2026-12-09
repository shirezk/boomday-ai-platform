<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Plus,
  ChatLineRound,
  Delete,
  Menu,
  Upload,
  Files,
  Setting,
  Service,
  Brush,
  Refresh,
  Microphone,
  Promotion,
  UploadFilled
} from '@element-plus/icons-vue'
import { useAuthStore } from '../../store/auth'
import MessageBubble from '../../components/chat/MessageBubble.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { getPrefillParams } from '../../utils/prefill'
import {
  deleteSession,
  feedbackSession,
  getChatbotConfig,
  getSessionMessages,
  listSessions,
  streamChat,
  transferToHuman,
  uploadDocument
} from '../../api/chatbot'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

/* ---------- 客服配置（云端为准，localStorage 作为缓存） ---------- */
const CONFIG_KEY = 'chatbot_config_v1'
const defaultChatConfig = {
  botName: '智能客服小智',
  welcome: '您好，我是智能客服小智，很高兴为您服务！您可以向我咨询产品、价格、教程等问题。',
  avatarUrl: '',
  replyStyle: 'friendly',
  transferKeywords: '人工,客服,转人工,人工客服,转接人工',
  noAnswerThreshold: 3,
  systemPrompt: '',
  model: 'deepseek-v4-flash'
}
const chatConfig = reactive({ ...defaultChatConfig })

const loadChatConfig = () => {
  try {
    const raw = localStorage.getItem(CONFIG_KEY)
    if (raw) Object.assign(chatConfig, defaultChatConfig, JSON.parse(raw))
  } catch (e) {
    /* 配置解析失败时使用默认值 */
  }
}

// 优先读取云端配置，并写回本地缓存，保证多设备一致
const loadRemoteChatConfig = async () => {
  try {
    const remote = await getChatbotConfig()
    if (remote && Object.keys(remote).length) {
      Object.assign(chatConfig, defaultChatConfig, remote)
      try {
        localStorage.setItem(CONFIG_KEY, JSON.stringify(remote))
      } catch (e) {
        /* 缓存写入失败不影响使用 */
      }
    }
  } catch (e) {
    /* 云端不可用时沿用本地缓存 */
  }
}

// 跨标签页修改配置后同步生效
const onConfigStorage = (e) => {
  if (e.key === CONFIG_KEY) loadChatConfig()
}

/* ---------- 用户信息 ---------- */
const userAvatar = computed(() => authStore.userInfo?.avatar || '')
const userInitial = computed(() => (authStore.nickname || '用户').charAt(0))

/* ---------- 积分 ---------- */
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)
const chatCost = computed(() => featureCost.value)

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

// 获取功能积分消耗
const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('chatbot:chat')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    // 功能未开放时接口会返回403，此时设置 enabled=false
    featureEnabled.value = false
    featureCost.value = 0
  }
}

/* ---------- 会话列表 ---------- */
const sessions = ref([])
const sessionPage = reactive({ current: 1, size: 20, total: 0, loading: false, finished: false })
const activeSessionId = ref(null)
/* 移动端会话抽屉开关 */
const sessionDrawerOpen = ref(false)
/* 最后浏览的会话 ID，用于刷新后恢复会话 */
const LAST_SESSION_KEY = 'chatbot_last_session_id'
const rememberLastSession = (id) => {
  try {
    if (id) localStorage.setItem(LAST_SESSION_KEY, String(id))
    else localStorage.removeItem(LAST_SESSION_KEY)
  } catch (e) {
    /* ignore */
  }
}
const activeSession = computed(
  () => sessions.value.find((s) => s.id === activeSessionId.value) || null
)

const fetchSessions = async (reset = false) => {
  if (sessionPage.loading) return
  if (reset) {
    sessionPage.current = 1
    sessionPage.finished = false
  }
  if (sessionPage.finished) return
  sessionPage.loading = true
  try {
    const res = await listSessions({ page: sessionPage.current, size: sessionPage.size })
    const records = res?.records || []
    if (reset) {
      sessions.value = records
    } else {
      sessions.value = sessions.value.concat(records)
    }
    sessionPage.total = res?.total || 0
    if (records.length < sessionPage.size) sessionPage.finished = true
    else sessionPage.current += 1
  } catch (e) {
    /* request.js 已提示 */
  } finally {
    sessionPage.loading = false
  }
}

const onSessionScroll = (e) => {
  const el = e.target
  if (el.scrollHeight - el.scrollTop - el.clientHeight < 60 && !sessionPage.finished) {
    fetchSessions(false)
  }
}

/* ---------- 消息列表 ---------- */
const messages = ref([])
const messagesScrollRef = ref(null)
/* 连续无答案轮次：AI 回复包含「暂无相关信息」时 +1，正常回答重置为 0 */
const noAnswerCount = ref(0)
const NO_ANSWER_KEYWORD = '暂无相关信息'
const updateNoAnswerCount = (content) => {
  if (content && String(content).includes(NO_ANSWER_KEYWORD)) {
    noAnswerCount.value += 1
  } else {
    noAnswerCount.value = 0
  }
}
const msgPage = reactive({ current: 1, size: 20, total: 0, loading: false })
const hasMoreMessages = computed(() => messages.value.length < msgPage.total)

/* ---------- 消息级反馈（后端暂未提供消息反馈接口，先本地持久化并标注） ---------- */
const FEEDBACK_KEY = 'chatbot_message_feedback_v1'
const loadFeedbackStore = () => {
  try {
    return JSON.parse(localStorage.getItem(FEEDBACK_KEY) || '{}')
  } catch (e) {
    return {}
  }
}
const feedbackStore = loadFeedbackStore()
const saveFeedbackStore = () => {
  try {
    localStorage.setItem(FEEDBACK_KEY, JSON.stringify(feedbackStore))
  } catch (e) {
    /* ignore */
  }
}
// 优先使用 messageId 作为反馈键，本地临时消息退化为前端 id
const feedbackKeyFor = (message) =>
  message.messageId ? 'm:' + message.messageId : 'l:' + message.id
const feedbackStoreKey = (message) => `${activeSessionId.value}:${feedbackKeyFor(message)}`

// 统一把后端消息映射为前端消息结构
const mapToMessage = (m) => {
  const msg = {
    id: m.id,
    role: m.role,
    content: m.content || '',
    sources: parseSources(m.sourceSegments),
    messageId: m.id,
    createTime: m.createTime,
    latencyMs: m.latencyMs,
    loading: false,
    streaming: false,
    satisfaction: m.satisfaction || 0
  }
  const stored = feedbackStore[feedbackStoreKey(msg)]
  if (stored != null) {
    msg.satisfaction = stored
    msg.feedbackLocal = true
  }
  return msg
}

const formatRelative = (t) => {
  if (!t) return ''
  const d = new Date(String(t).replace(/-/g, '/').replace('T', ' '))
  if (isNaN(d.getTime())) return String(t).slice(0, 16).replace('T', ' ')
  const diff = Date.now() - d.getTime()
  const min = 60 * 1000
  const hour = 60 * min
  const day = 24 * hour
  if (diff < min) return '刚刚'
  if (diff < hour) return Math.floor(diff / min) + ' 分钟前'
  if (diff < day) return Math.floor(diff / hour) + ' 小时前'
  if (diff < 7 * day) return Math.floor(diff / day) + ' 天前'
  return String(t).replace('T', ' ').slice(5, 16)
}

const loadMessages = async (sessionId) => {
  if (!sessionId) {
    messages.value = []
    msgPage.current = 1
    msgPage.total = 0
    return
  }
  msgPage.loading = true
  try {
    // 后端消息按 id 升序分页，先取第一页拿到 total，再直接定位到最后一页展示最近消息
    const first = await getSessionMessages(sessionId, { page: 1, size: msgPage.size })
    const total = first?.total || 0
    const lastPage = Math.max(1, Math.ceil(total / msgPage.size))
    const res =
      lastPage > 1
        ? await getSessionMessages(sessionId, { page: lastPage, size: msgPage.size })
        : first
    messages.value = (res?.records || []).map(mapToMessage)
    msgPage.total = total
    msgPage.current = lastPage
    await nextTick()
    scrollToBottom()
  } catch (e) {
    messages.value = []
    msgPage.current = 1
    msgPage.total = 0
  } finally {
    msgPage.loading = false
  }
}

// 滚动/点击加载更早的消息，并保持当前阅读位置
const loadEarlierMessages = async () => {
  if (!activeSessionId.value || msgPage.loading || msgPage.current <= 1) return
  const el = messagesScrollRef.value
  const prevHeight = el ? el.scrollHeight : 0
  msgPage.loading = true
  try {
    const res = await getSessionMessages(activeSessionId.value, {
      page: msgPage.current - 1,
      size: msgPage.size
    })
    messages.value = (res?.records || []).map(mapToMessage).concat(messages.value)
    msgPage.total = res?.total || msgPage.total
    msgPage.current -= 1
    await nextTick()
    if (el) el.scrollTop = el.scrollHeight - prevHeight
  } catch (e) {
    /* request.js 已提示 */
  } finally {
    msgPage.loading = false
  }
}

const onMessagesScroll = () => {
  const el = messagesScrollRef.value
  if (el && el.scrollTop < 40 && hasMoreMessages.value && !msgPage.loading) {
    loadEarlierMessages()
  }
}

const parseSources = (raw) => {
  if (!raw) return []
  if (Array.isArray(raw)) return raw
  try {
    const arr = JSON.parse(raw)
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return []
  }
}

const scrollToBottom = () => {
  const el = messagesScrollRef.value
  if (el) el.scrollTop = el.scrollHeight
}

/* ---------- 选择会话 ---------- */
const selectSession = async (s) => {
  sessionDrawerOpen.value = false
  if (activeSessionId.value === s.id) return
  activeSessionId.value = s.id
  rememberLastSession(s.id)
  await loadMessages(s.id)
}

/* ---------- 新建对话 ---------- */
const startNewChat = () => {
  sessionDrawerOpen.value = false
  activeSessionId.value = null
  rememberLastSession(null)
  messages.value = []
  inputText.value = ''
  noAnswerCount.value = 0
  msgPage.current = 1
  msgPage.total = 0
  transferKeywordHit.value = false
  refreshRecommendQuestions()
}

/* ---------- 删除会话 ---------- */
const handleDeleteSession = (s) => {
  ElMessageBox.confirm(`确定删除会话「${s.title || '未命名'}」吗？`, '删除会话', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(async () => {
      try {
        await deleteSession(s.id)
        ElMessage.success('已删除')
        if (activeSessionId.value === s.id) {
          activeSessionId.value = null
          rememberLastSession(null)
          messages.value = []
        }
        await fetchSessions(true)
      } catch (e) {}
    })
    .catch(() => {})
}

/* ---------- 输入框 / 发送 ---------- */
const inputText = ref('')
const sending = ref(false)
const inputRef = ref(null)
const transferKeywordHit = ref(false)

// 判断用户消息是否命中配置的转人工关键词
const isTransferMessage = (text) => {
  const keywords = String(chatConfig.transferKeywords || '')
    .split(/[,，]/)
    .map((k) => k.trim())
    .filter(Boolean)
  return keywords.some((k) => text.includes(k))
}

const canSend = computed(() => inputText.value.trim().length > 0 && !sending.value)

const questionPool = [
  { icon: '✨', text: '请介绍一下你们的产品' },
  { icon: '💰', text: '价格方案有哪些？' },
  { icon: '📖', text: '如何快速上手使用教程' },
  { icon: '🔄', text: '退款政策是怎样的？' },
  { icon: '🛠️', text: '遇到技术问题如何反馈' },
  { icon: '🎯', text: '推荐一些营销玩法' },
  { icon: '📝', text: '小红书种草文案怎么写？' },
  { icon: '🎬', text: '抖音短视频脚本怎么生成？' },
  { icon: '🖼️', text: 'AI 图片生成支持哪些风格？' },
  { icon: '📊', text: '如何查看我的积分消耗明细？' },
  { icon: '🎁', text: '会员套餐有哪些权益？' },
  { icon: '📤', text: '生成的内容可以导出吗？' }
]

const recommendedQuestions = ref([])

// Fisher-Yates 洗牌
const shufflePool = (pool) => {
  const arr = [...pool]
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[arr[i], arr[j]] = [arr[j], arr[i]]
  }
  return arr
}

// 每次新对话随机展示 4-6 个快捷问题
const refreshRecommendQuestions = () => {
  const count = 4 + Math.floor(Math.random() * 3) // 4 ~ 6
  recommendedQuestions.value = shufflePool(questionPool).slice(0, count)
}

const sendQuestion = (q) => {
  inputText.value = q
  handleSend()
}

const onInputKeydown = (e) => {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    if (canSend.value) handleSend()
  }
}

const nowStamp = () => {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

const handleSend = async () => {
  if (!canSend.value) return
  const text = inputText.value.trim()
  if (!text) return
  if (isTransferMessage(text)) transferKeywordHit.value = true

  // 推入用户消息
  const userMsg = reactive({
    id: 'local-' + Date.now(),
    role: 'user',
    content: text,
    createTime: nowStamp(),
    loading: false,
    streaming: false
  })
  messages.value.push(userMsg)

  // 推入 AI 占位
  const aiMsg = reactive({
    id: 'ai-' + Date.now(),
    role: 'assistant',
    content: '',
    sources: [],
    createTime: nowStamp(),
    messageId: null,
    loading: true,
    streaming: true,
    satisfaction: 0
  })
  messages.value.push(aiMsg)

  inputText.value = ''
  sending.value = true
  await nextTick()
  scrollToBottom()

  // 调用 SSE
  await streamChat({
    sessionId: activeSessionId.value || null,
    message: text,
    systemPrompt: chatConfig.systemPrompt,
    model: chatConfig.model,
    onDelta: (delta) => {
      aiMsg.loading = false
      aiMsg.content += delta
      nextTick(scrollToBottom)
    },
    onSources: (sources) => {
      aiMsg.sources = sources
    },
    onDone: (data) => {
      aiMsg.loading = false
      aiMsg.streaming = false
      if (data && data.messageId) aiMsg.messageId = data.messageId
      if (data && data.latencyMs != null) aiMsg.latencyMs = data.latencyMs
      // 兜底：若 sources 事件未送达，从 done 事件补充参考来源
      if (
        data &&
        Array.isArray(data.sources) &&
        data.sources.length &&
        !(aiMsg.sources && aiMsg.sources.length)
      ) {
        aiMsg.sources = data.sources
      }
      // 检测连续无答案轮次
      updateNoAnswerCount(aiMsg.content)
      // 若新会话拿到 sessionId
      if (data && data.sessionId && !activeSessionId.value) {
        activeSessionId.value = data.sessionId
        rememberLastSession(data.sessionId)
      }
      // 兜底：刷新会话列表（拿到新的会话）
      if (!activeSessionId.value) {
        fetchSessions(true).then(() => {
          if (sessions.value.length && !activeSessionId.value) {
            activeSessionId.value = sessions.value[0].id
            rememberLastSession(activeSessionId.value)
          }
        })
      } else {
        fetchSessions(true)
      }
      fetchPoints()
      sending.value = false
    },
    onError: (err) => {
      aiMsg.loading = false
      aiMsg.streaming = false
      aiMsg.content = '⚠️ 回复出错：' + (err?.message || '未知错误')
      sending.value = false
      ElMessage.error(err?.message || '对话失败')
    }
  })
}

/* ---------- 重新生成 ---------- */
const handleRegenerate = async (msg) => {
  // 找到上一条 user 消息
  const idx = messages.value.findIndex((m) => m.id === msg.id)
  if (idx <= 0) {
    ElMessage.info('未找到对应的提问')
    return
  }
  let userIdx = idx - 1
  while (userIdx >= 0 && messages.value[userIdx].role !== 'user') userIdx--
  if (userIdx < 0) {
    ElMessage.info('未找到对应的提问')
    return
  }
  const userMsg = messages.value[userIdx]
  const text = userMsg.content

  // 移除原 AI 消息
  messages.value.splice(idx, 1)

  // 重新发起
  const aiMsg = reactive({
    id: 'ai-' + Date.now(),
    role: 'assistant',
    content: '',
    sources: [],
    createTime: nowStamp(),
    messageId: null,
    loading: true,
    streaming: true,
    satisfaction: 0
  })
  messages.value.push(aiMsg)
  sending.value = true
  await nextTick()
  scrollToBottom()

  await streamChat({
    sessionId: activeSessionId.value || null,
    message: text,
    systemPrompt: chatConfig.systemPrompt,
    model: chatConfig.model,
    onDelta: (delta) => {
      aiMsg.loading = false
      aiMsg.content += delta
      nextTick(scrollToBottom)
    },
    onSources: (sources) => {
      aiMsg.sources = sources
    },
    onDone: (data) => {
      aiMsg.loading = false
      aiMsg.streaming = false
      if (data && data.messageId) aiMsg.messageId = data.messageId
      // 兜底：若 sources 事件未送达，从 done 事件补充参考来源
      if (
        data &&
        Array.isArray(data.sources) &&
        data.sources.length &&
        !(aiMsg.sources && aiMsg.sources.length)
      ) {
        aiMsg.sources = data.sources
      }
      // 检测连续无答案轮次
      updateNoAnswerCount(aiMsg.content)
      fetchPoints()
      sending.value = false
    },
    onError: (err) => {
      aiMsg.loading = false
      aiMsg.streaming = false
      aiMsg.content = '⚠️ 回复出错：' + (err?.message || '未知错误')
      sending.value = false
      ElMessage.error(err?.message || '对话失败')
    }
  })
}

/* ---------- 反馈（消息级本地记录 + 会话级服务端记录） ---------- */
const handleFeedback = async ({ message, satisfaction }) => {
  if (message.role !== 'assistant') return
  if (message.streaming) {
    ElMessage.info('回答生成中，请稍后再反馈')
    return
  }
  // 切换：已选 -> 取消
  const next = message.satisfaction === satisfaction ? 0 : satisfaction
  message.satisfaction = next
  message.feedbackLocal = true
  if (activeSessionId.value) {
    const key = feedbackStoreKey(message)
    if (next === 0) delete feedbackStore[key]
    else feedbackStore[key] = next
    saveFeedbackStore()
    // 保留消息级本地记录的同时，把会话级反馈同步到服务端（以最后一次反馈为准）
    try {
      await feedbackSession(activeSessionId.value, next)
    } catch (e) {
      /* request.js 已提示，本地记录仍保留 */
    }
  }
  if (next === 0) ElMessage.success('已取消反馈')
  else ElMessage.success('反馈已记录')
}

/* ---------- 转人工 ---------- */
const handleTransferHuman = () => {
  if (!activeSessionId.value) {
    ElMessage.info('请先发送一条消息创建会话')
    return
  }
  ElMessageBox.confirm('确定将当前会话转给人工客服吗？', '转人工', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(async () => {
      try {
        await transferToHuman(activeSessionId.value)
        ElMessage.success('已转接人工客服')
        await fetchSessions(true)
        const s = sessions.value.find((x) => x.id === activeSessionId.value)
        if (s) s.transferredToHuman = true
      } catch (e) {}
    })
    .catch(() => {})
}

/* ---------- 清空当前对话消息（仅前端） ---------- */
const handleClearMessages = () => {
  if (!messages.value.length) return
  ElMessageBox.confirm('确定清空当前对话的消息显示吗？（不影响服务器记录）', '清空对话', {
    confirmButtonText: '清空',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(() => {
      messages.value = []
      noAnswerCount.value = 0
      refreshRecommendQuestions()
    })
    .catch(() => {})
}

/* ---------- 文档上传 ---------- */
const uploadDialogVisible = ref(false)
const uploadFile = ref(null)
const uploading = ref(false)

const openUploadDialog = () => {
  uploadFile.value = null
  uploadDialogVisible.value = true
}

const onFileChange = (file) => {
  if (file.raw) uploadFile.value = file.raw
}

const handleUploadSubmit = async () => {
  if (!uploadFile.value) {
    ElMessage.info('请先选择文件')
    return
  }
  uploading.value = true
  try {
    await uploadDocument(uploadFile.value)
    ElMessage.success('已加入知识库，正在后台索引')
    uploadDialogVisible.value = false
    uploadFile.value = null
  } catch (e) {
    /* request.js 已提示 */
  } finally {
    uploading.value = false
  }
}

/* ---------- 语音输入占位 ---------- */
const handleVoice = () => {
  ElMessage.info('语音输入功能即将上线')
}

/* ---------- 顶部工具：跳转知识库 / 配置 ---------- */
const goKb = () => router.push('/chatbot/kb')
const goConfig = () => router.push('/chatbot/config')

// 读取市场/案例预填内容，填入输入框
const applyPrefill = () => {
  const params = getPrefillParams(route)
  const text = params.text || params.prompt || params.question || params.hotTopic || params.userPrompt
  if (text) {
    inputText.value = String(text)
    return
  }
  // 模板未提供常见字段时，把场景/语气等要求组合成一条提问
  const extra = Object.entries(params)
    .filter(([, value]) => value != null && value !== '')
    .map(([key, value]) => `${key}：${value}`)
    .join('，')
  if (extra) inputText.value = `请按以下要求帮我：${extra}`
}

// 刷新后自动恢复上次浏览的会话并加载消息
const restoreLastSession = async () => {
  let savedId = null
  try {
    savedId = Number(localStorage.getItem(LAST_SESSION_KEY)) || null
  } catch (e) {
    savedId = null
  }
  if (!savedId) return
  try {
    activeSessionId.value = savedId
    await loadMessages(savedId)
  } catch (e) {
    rememberLastSession(null)
  }
}

onMounted(() => {
  loadChatConfig()
  loadRemoteChatConfig()
  window.addEventListener('storage', onConfigStorage)
  applyPrefill()
  fetchSessions(true).then(() => restoreLastSession())
  refreshRecommendQuestions()
  fetchPoints()
  fetchFeatureCost()
})

onUnmounted(() => {
  window.removeEventListener('storage', onConfigStorage)
})
</script>

<template>
  <div class="chat-page">
    <!-- 移动端会话抽屉遮罩 -->
    <div v-if="sessionDrawerOpen" class="session-mask" @click="sessionDrawerOpen = false"></div>
    <!-- 左侧会话列表（移动端为抽屉） -->
    <aside class="session-panel" :class="{ 'mobile-open': sessionDrawerOpen }">
      <div class="section-header">
        <h1 class="section-title">{{ chatConfig.botName || '智能客服' }}</h1>
        <p class="section-subtitle">7×24 智能问答助手</p>
      </div>

      <div class="session-head">
        <el-button type="primary" class="new-chat-btn" @click="startNewChat">
          <el-icon><Plus /></el-icon>
          <span>新建对话</span>
        </el-button>
      </div>

      <div class="session-list" @scroll="onSessionScroll">
        <div v-if="sessions.length === 0 && !sessionPage.loading" class="session-empty">
          <el-empty description="暂无会话" :image-size="64" />
        </div>
        <div
          v-for="s in sessions"
          :key="s.id"
          class="session-item"
          :class="{ active: s.id === activeSessionId }"
          @click="selectSession(s)"
        >
          <div class="session-icon">
            <el-icon><ChatLineRound /></el-icon>
          </div>
          <div class="session-meta">
            <div class="session-title-row">
              <span class="session-title">{{ s.title || '未命名会话' }}</span>
              <el-tag
                v-if="s.transferredToHuman"
                size="small"
                type="warning"
                effect="plain"
                class="tf-tag"
              >
                人工
              </el-tag>
            </div>
            <div class="session-sub">
              <span>{{ s.totalMessages || 0 }} 条消息</span>
              <span class="dot">·</span>
              <span>{{ formatRelative(s.lastMessageAt || s.createTime) }}</span>
            </div>
          </div>
          <span class="session-del" @click.stop="handleDeleteSession(s)">
            <el-icon><Delete /></el-icon>
          </span>
        </div>
        <div v-if="sessionPage.loading" class="loading-more">加载中…</div>
        <div v-else-if="sessionPage.finished && sessions.length" class="loading-more end">
          已加载全部
        </div>
      </div>

      <div class="points-estimate-bar">
        <PointsEstimate
          :balance="points ?? 0"
          :cost="chatCost"
          feature-label="智能客服"
          :enabled="featureEnabled"
        />
      </div>
    </aside>

    <!-- 右侧对话区 -->
    <section class="chat-panel">
      <!-- 顶部工具栏 -->
      <header class="chat-header">
        <el-button
          class="mobile-session-toggle"
          size="small"
          plain
          @click="sessionDrawerOpen = !sessionDrawerOpen"
        >
          <el-icon><Menu /></el-icon>
        </el-button>
        <div class="chat-tools">
          <el-button size="small" plain @click="openUploadDialog">
            <el-icon><Upload /></el-icon>
            <span>上传文档</span>
          </el-button>
          <el-button size="small" plain @click="goKb">
            <el-icon><Files /></el-icon>
            <span>知识库</span>
          </el-button>
          <el-button size="small" plain @click="goConfig">
            <el-icon><Setting /></el-icon>
            <span>配置</span>
          </el-button>
          <el-button
            size="small"
            plain
            :disabled="
              !transferKeywordHit && noAnswerCount < (chatConfig.noAnswerThreshold || 2)
            "
            @click="handleTransferHuman"
          >
            <el-icon><Service /></el-icon>
            <span>转人工</span>
          </el-button>
          <el-button size="small" plain :disabled="!messages.length" @click="handleClearMessages">
            <el-icon><Brush /></el-icon>
            <span>清空</span>
          </el-button>
        </div>
      </header>

      <!-- 消息列表 -->
      <div ref="messagesScrollRef" class="messages-area" @scroll="onMessagesScroll">
        <!-- 空状态 -->
        <div v-if="messages.length === 0" class="empty-state">
          <div class="empty-card">
            <div class="empty-icon">💬</div>
            <h2 class="empty-title">开始新对话</h2>
            <p class="empty-desc">
              {{ chatConfig.welcome || '你可以向智能客服提问产品介绍、价格、使用教程等问题。' }}
            </p>
            <div class="recommend-grid">
              <div
                v-for="(q, i) in recommendedQuestions"
                :key="i"
                class="recommend-card"
                @click="sendQuestion(q.text)"
              >
                <span class="rec-icon">{{ q.icon }}</span>
                <span class="rec-text">{{ q.text }}</span>
              </div>
            </div>
            <div class="recommend-refresh">
              <span class="refresh-btn" @click="refreshRecommendQuestions">
                <el-icon><Refresh /></el-icon>
                <span>换一批</span>
              </span>
            </div>
          </div>
        </div>

        <!-- 消息列表 -->
        <div v-else class="messages-inner">
          <div v-if="hasMoreMessages" class="load-earlier">
            <el-button size="small" text :loading="msgPage.loading" @click="loadEarlierMessages">
              加载更早消息（剩余 {{ msgPage.total - messages.length }} 条）
            </el-button>
          </div>
          <MessageBubble
            v-for="m in messages"
            :key="m.id"
            :message="m"
            :user-avatar="userAvatar"
            :user-initial="userInitial"
            :bot-avatar="chatConfig.avatarUrl"
            @regenerate="handleRegenerate"
            @feedback="handleFeedback"
          />
        </div>
      </div>

      <!-- 输入区 -->
      <footer class="input-area">
        <div class="input-wrap">
          <el-input
            ref="inputRef"
            v-model="inputText"
            type="textarea"
            :autosize="{ minRows: 1, maxRows: 6 }"
            placeholder="输入你的问题，Enter 发送 / Shift+Enter 换行"
            resize="none"
            @keydown="onInputKeydown"
          />
          <div class="input-actions">
            <el-tooltip content="语音输入" placement="top">
              <span class="icon-btn" @click="handleVoice">
                <el-icon><Microphone /></el-icon>
              </span>
            </el-tooltip>
            <el-button type="primary" :loading="sending" :disabled="!canSend" @click="handleSend">
              <el-icon><Promotion /></el-icon>
              <span>发送</span>
            </el-button>
          </div>
        </div>
        <div class="input-tip">
          <span>智能客服由 AI 驱动，回答仅供参考，重要事项请转人工客服</span>
        </div>
      </footer>
    </section>

    <!-- 文档上传弹窗 -->
    <el-dialog v-model="uploadDialogVisible" title="上传文档到知识库" width="min(460px, 94vw)">
      <el-upload
        drag
        :auto-upload="false"
        :limit="1"
        accept=".pdf,.doc,.docx,.txt"
        :on-change="onFileChange"
      >
        <el-icon class="upload-icon"><UploadFilled /></el-icon>
        <div class="upload-text">拖拽文件到此处，或<em>点击选择</em></div>
        <template #tip>
          <div class="upload-tip">支持 PDF / Word / TXT，单文件 ≤ 20MB</div>
        </template>
      </el-upload>
      <template #footer>
        <el-button @click="uploadDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="handleUploadSubmit">
          确认上传
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.chat-page {
  width: 100%;
  box-sizing: border-box;
  display: flex;
  height: calc(100vh - 68px);
  max-width: 1400px;
  margin: 0 auto;
  padding: 0 100px;
  background: var(--ds-bg-page);
  border-top: 1px solid rgba(0, 0, 0, 0.06);
}

/* 移动端才显示的会话抽屉开关与遮罩 */
.mobile-session-toggle {
  display: none;
}

.session-mask {
  display: none;
}

/* ---------- 左侧会话列表 ---------- */
.session-panel {
  width: 30%;
  min-width: 260px;
  max-width: 360px;
  background: var(--ds-bg-elevated);
  border-right: 1px solid var(--ds-border);
  display: flex;
  flex-direction: column;
}

.section-header {
  margin-bottom: 16px;
  padding: 12px 16px 0;
}

.section-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px;
}

.section-subtitle {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.session-head {
  padding: 16px 16px 8px;
}

.new-chat-btn {
  width: 100%;
  justify-content: center;
}

.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px 10px 16px;
}

.session-empty {
  padding: 40px 0;
  display: flex;
  justify-content: center;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 12px;
  border-radius: 12px;
  cursor: pointer;
  transition: var(--ds-transition);
  margin-bottom: 4px;
  position: relative;
}

.session-item:hover {
  background: rgba(15, 18, 34, 0.04);
}

.session-item.active {
  background: rgba(77, 107, 254, 0.1);
}

.session-item.active .session-title {
  color: var(--ds-primary);
}

.session-icon {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.session-meta {
  flex: 1;
  min-width: 0;
}

.session-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}

.session-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}

.tf-tag {
  flex-shrink: 0;
}

.session-sub {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  display: flex;
  align-items: center;
  gap: 5px;
}

.session-sub .dot {
  color: var(--ds-border-strong);
}

.session-del {
  flex-shrink: 0;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  display: none;
  align-items: center;
  justify-content: center;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  transition: var(--ds-transition);
}

.session-item:hover .session-del {
  display: flex;
}

.session-del:hover {
  background: rgba(245, 87, 108, 0.1);
  color: #f5576c;
}

.loading-more {
  text-align: center;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  padding: 12px 0;
}

.loading-more.end {
  color: var(--ds-border-strong);
}

/* ---------- 右侧对话区 ---------- */
.chat-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: var(--ds-bg);
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  padding: 14px 24px;
  border-bottom: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
  gap: 12px;
  flex-wrap: wrap;
}

.chat-tools {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.messages-area {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
}

.messages-inner {
  max-width: 880px;
  margin: 0 auto;
}

.load-earlier {
  text-align: center;
  padding: 0 0 12px;
}

/* ---------- 空状态 ---------- */
.empty-state {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  min-height: 460px;
}

.empty-card {
  text-align: center;
  max-width: 640px;
  padding: 30px 24px;
}

.empty-icon {
  font-size: 56px;
  margin-bottom: 16px;
  animation: floatY 2.6s ease-in-out infinite;
}

@keyframes floatY {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-8px);
  }
}

.empty-title {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 10px;
}

.empty-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  line-height: 1.7;
  margin: 0 0 24px;
}

.recommend-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
  text-align: left;
}

.recommend-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.recommend-card:hover {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.04);
  transform: translateY(-1px);
}

.rec-icon {
  font-size: 18px;
}

.rec-text {
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-text);
}

.recommend-refresh {
  margin-top: 14px;
  display: flex;
  justify-content: center;
}

.refresh-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 14px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 999px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.refresh-btn:hover {
  color: var(--ds-primary);
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.04);
}

/* ---------- 输入区 ---------- */
.input-area {
  border-top: 1px solid var(--ds-border);
  padding: 14px 24px 12px;
  background: var(--ds-bg-elevated);
}

.points-estimate-bar {
  flex-shrink: 0;
  padding: 12px 16px;
  border-top: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
}

.points-estimate-bar :deep(.points-estimate) {
  margin-bottom: 0;
}

.input-wrap {
  max-width: 880px;
  margin: 0 auto;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 10px 12px;
  transition: var(--ds-transition);
}

.input-wrap:focus-within {
  border-color: var(--ds-primary);
  box-shadow: 0 0 0 4px rgba(77, 107, 254, 0.1);
}

.input-wrap :deep(.el-textarea__inner) {
  box-shadow: none !important;
  background: transparent !important;
  border: none !important;
  padding: 0;
  font-size: 14px;
  line-height: 1.6;
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.icon-btn {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  transition: var(--ds-transition);
  font-size: 16px;
}

.icon-btn:hover {
  background: rgba(15, 18, 34, 0.05);
  color: var(--ds-primary);
}

.input-tip {
  max-width: 880px;
  margin: 6px auto 0;
  text-align: center;
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

/* ---------- 上传弹窗 ---------- */
.upload-icon {
  font-size: 40px;
  color: var(--ds-primary);
  margin-bottom: 8px;
}

.upload-text {
  font-size: 14px;
  color: var(--ds-text-secondary);
}

.upload-text em {
  color: var(--ds-primary);
  font-style: normal;
  font-weight: 600;
}

.upload-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 6px;
}

@media (max-width: 768px) {
  /* 移动端左右留白收窄，避免内容被挤占 */
  .chat-page {
    padding: 0 12px;
  }
  /* 会话侧栏改为可折叠抽屉，输入区保持可用 */
  .session-panel {
    position: fixed;
    top: 68px;
    left: 0;
    bottom: 0;
    z-index: 120;
    width: 82%;
    min-width: 0;
    max-width: 320px;
    transform: translateX(-100%);
    transition: transform 0.25s ease;
  }
  .session-panel.mobile-open {
    transform: translateX(0);
    box-shadow: 0 8px 30px rgba(0, 0, 0, 0.18);
  }
  .session-mask {
    display: block;
    position: fixed;
    top: 68px;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 110;
    background: rgba(0, 0, 0, 0.35);
  }
  .chat-header {
    justify-content: flex-start;
  }
  .mobile-session-toggle {
    display: inline-flex;
    margin-right: auto;
  }
  .recommend-grid {
    grid-template-columns: 1fr;
  }
  .chat-tools .el-button span {
    display: none;
  }
}
</style>
