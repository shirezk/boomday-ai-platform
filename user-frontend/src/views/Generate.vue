<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
  generate,
  generateBatch,
  getChannels,
  getHotTopics,
  getLlmModels,
  getPoints,
  getPointsLog,
  optimizeContent
} from '../api/generate'
import { getBrands } from '../api/brand'
import { getDraft, saveDraft } from '../api/draft'
import { getMembershipBenefits } from '../api/membership'
import { useAuthStore } from '../store/auth'
import { useFeaturePermission } from '../composables/useFeaturePermission'
import { toHtml } from '../utils/markdown'
import { estimatePointsByFeature } from '../api/points'
import { useTemplatePrefill } from '../composables/useTemplatePrefill'
import PublishPanel from './generate/PublishPanel.vue'
import XhsNotePreview from '../components/XhsNotePreview.vue'
import XhsReviewPanel from '../components/XhsReviewPanel.vue'
import ResultFeedback from '../components/ResultFeedback.vue'
import { parseXhsContent } from '../utils/xhsContent'
import { downloadBlob, safeFileName } from '../utils/download'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const LOW_POINTS_THRESHOLD = 10
const isLowPoints = computed(() => points.value !== null && points.value < LOW_POINTS_THRESHOLD)
const goRecharge = () => {
  router.push('/credits/recharge')
}

const formRef = ref(null)
const brandOptions = ref([])
const form = reactive({
  brand: '',
  brandId: null,
  platform: '',
  channel: '',
  hotTopic: '',
  userPrompt: '',
  llmModel: '',
  enableBrandSearch: true
})
const handleBrandSelect = (id) => {
  const brand = brandOptions.value.find((b) => b.id === id)
  if (brand) {
    form.brand = brand.name
    formRef.value && formRef.value.validateField('brand')
  }
}
const HOT_TOPIC_FALLBACK = [
  '双11返场',
  '黑五海淘',
  '年终总结',
  '跨年旅行',
  '冬季健康',
  'AI新工具',
  '秋冬穿搭',
  '暖冬好物'
]
const hotTopics = ref([])
const hotTopicsLoading = ref(false)
const hotTopicsRealtime = ref(true)
const hotTopicsMessage = ref('')
let hotTopicRequestId = 0
let hotTopicReady = false

const loadHotTopics = async (force = false) => {
  const reqId = ++hotTopicRequestId
  hotTopicsLoading.value = true
  try {
    // 热点为非关键数据，单独 10 秒超时，避免接口变慢时长时间占用加载态
    const data = await getHotTopics(form.platform, force, 10000)
    if (reqId !== hotTopicRequestId) return
    const items = data && Array.isArray(data.items) ? data.items : []
    hotTopics.value = items.length ? items : HOT_TOPIC_FALLBACK
    hotTopicsRealtime.value = !!(data && data.realtime)
    hotTopicsMessage.value = (data && data.message) || ''
  } catch (e) {
    if (reqId !== hotTopicRequestId) return
    hotTopics.value = HOT_TOPIC_FALLBACK
    hotTopicsRealtime.value = false
    hotTopicsMessage.value =
      e && e.code === 'ECONNABORTED'
        ? '热点获取超时，已展示推荐话题'
        : '实时热点暂时不可用，展示推荐话题'
  } finally {
    if (reqId === hotTopicRequestId) {
      hotTopicsLoading.value = false
    }
  }
}
const refreshHotTopics = () => {
  // 请求进行中不重复触发
  if (hotTopicsLoading.value) return
  loadHotTopics(true)
}
const rules = {
  brand: [{ required: true, message: '请输入品牌', trigger: 'blur' }],
  platform: [{ required: true, message: '请选择平台', trigger: 'change' }],
  llmModel: [{ required: true, message: '请选择大模型', trigger: 'change' }]
}

const permissions = computed(() => authStore.platformPermissions || [])

const platformOptions = computed(() => {
  const map = new Map()
  for (const opt of permissions.value) {
    if (opt.platform === 'AI图片生成' || opt.platform === 'AI视频生成') continue
    if (!map.has(opt.platform)) {
      map.set(opt.platform, { platform: opt.platform })
    }
  }
  return Array.from(map.values())
})

const platformWordLimits = {
  小红书: 1000,
  抖音: 500,
  B站: 1500,
  微信公众号: 1500,
  微博: 140,
  知乎: 1500
}
// 兼容历史文案里的“公众号”写法，统一归一到后端平台名
const platformAliases = { 公众号: '微信公众号' }
const normalizePlatform = (p) => platformAliases[p] || p
const currentWordLimit = computed(() => platformWordLimits[normalizePlatform(form.platform)] || 0)

const platformDescMap = {
  小红书: '种草笔记，含标题/正文/标签/配图建议',
  抖音: '视频分镜脚本，含口播/画面/字幕',
  B站: '视频脚本，含弹幕互动设计',
  微信公众号: '长图文推文',
  微博: '短文案 + 话题标签',
  知乎: '专业回答，含数据支撑'
}
const platformDesc = (p) => platformDescMap[normalizePlatform(p)] || ''

/* ---------- 频道选择 ---------- */
const channelList = ref([])
const fetchChannels = async (platform) => {
  if (!platform) {
    channelList.value = []
    form.channel = ''
    return
  }
  try {
    const list = await getChannels(platform)
    channelList.value = Array.isArray(list) ? list : []
  } catch (e) {
    channelList.value = []
  }
  form.channel = ''
}

const currentLlmModel = computed(() => llmModels.value.find((m) => m.code === form.llmModel))

// 功能积分消耗（基于功能编码）
const featureCost = ref(0)
const featureEnabled = ref(true)

const totalCost = computed(() => featureCost.value)

const llmModels = ref([])
const points = ref(null)

/* ---------- 会员权益：模型灰显 ---------- */
const membershipBenefits = ref([])
const currentMembershipLevel = computed(() => authStore.userInfo?.membershipLevel || 1)
const allowedModelIds = computed(() => {
  const b = membershipBenefits.value.find((x) => x.level === currentMembershipLevel.value)
  if (!b || !b.modelIds) return []
  try {
    const arr = JSON.parse(b.modelIds)
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return []
  }
})
const isModelAllowed = (modelId) => {
  if (!modelId) return true
  if (allowedModelIds.value.length === 0) return true
  return allowedModelIds.value.includes(modelId)
}
const llmModelLabel = (m) => {
  if (isModelAllowed(m.id)) return m.name
  return `${m.name}（升级解锁）`
}
const fetchMembershipBenefits = async () => {
  try {
    const list = await getMembershipBenefits()
    membershipBenefits.value = list || []
  } catch (e) {
    membershipBenefits.value = []
  }
}

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

// 获取功能积分消耗
const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('marketing:generate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureEnabled.value = false
    featureCost.value = 0
  }
}

const pointsLogVisible = ref(false)
const pointsLogLoading = ref(false)
const pointsLogList = ref([])
const pointsLogTotal = ref(0)
const pointsLogQuery = reactive({ current: 1, size: 10 })

const formatTime = (t) => {
  if (!t) return ''
  return String(t).replace('T', ' ').slice(0, 16)
}

const openPointsLog = () => {
  pointsLogVisible.value = true
  pointsLogQuery.current = 1
  loadPointsLog()
}

const loadPointsLog = async () => {
  pointsLogLoading.value = true
  try {
    const res = await getPointsLog(pointsLogQuery)
    pointsLogList.value = res.records || []
    pointsLogTotal.value = res.total || 0
  } catch (e) {
    pointsLogList.value = []
  } finally {
    pointsLogLoading.value = false
  }
}

watch(
  () => form.platform,
  (val, oldVal) => {
    if (oldVal && val !== oldVal) {
      form.brand = ''
      form.hotTopic = ''
      form.userPrompt = ''
      result.value = null
    }
    if (val) {
      fetchChannels(val)
      if (hotTopicReady) loadHotTopics()
    }
  }
)

const generating = ref(false)
const optimizing = ref(false)
const result = ref(null)
const xhsReviewVisible = ref(false)

const contentHtml = computed(() =>
  result.value && result.value.content ? toHtml(result.value.content) : ''
)

const xhsNote = computed(() => {
  const parsed = parseXhsContent(result.value?.content || '')
  const tags = parsed.tags.length ? parsed.tags : result.value?.tags || []
  return { ...parsed, tags }
})

const applyXhsRewrite = (payload) => {
  if (!result.value || !payload) return
  const title = payload.title || xhsNote.value.title
  const body = payload.body || xhsNote.value.body
  const tags = payload.tags && payload.tags.length ? payload.tags : xhsNote.value.tags
  const tagLine = tags.map((t) => `#${String(t).replace(/^#/, '')}`).join(' ')
  result.value.content = `# ${title}\n\n${body}${tagLine ? `\n\n${tagLine}` : ''}`
}

const previewData = computed(() => {
  if (!result.value || !result.value.content) return { title: '', body: '', tags: [], segments: [] }
  const content = result.value.content

  if (form.platform === '小红书') {
    const lines = content.split('\n').filter((l) => l.trim())
    const titleMatch = lines.find((l) => l.startsWith('#'))
    const title = titleMatch ? titleMatch.replace(/^#+\s*/, '') : '小红书笔记'
    const tagMatches = content.match(/#[\u4e00-\u9fa5\w]+/g) || []
    const tags = [...new Set(tagMatches.map((t) => t.replace(/^#/, '')))].slice(0, 5)
    const body = content
      .replace(/#+\s*[^\n]*/g, '')
      .replace(/#[\u4e00-\u9fa5\w]+/g, '')
      .trim()
      .slice(0, 200)
    return { title, body, tags, segments: [] }
  }

  if (form.platform === '抖音') {
    const segments = [
      { time: '0-3s', label: '开头钩子', script: '用悬念或冲突抓住注意力' },
      { time: '3-6s', label: '痛点引入', script: content.slice(0, 60) },
      { time: '6-15s', label: '产品讲解', script: content.slice(60, 180) },
      { time: '15-30s', label: '行动号召', script: content.slice(180, 260) }
    ]
    return { title: '', body: '', tags: [], segments }
  }

  return { title: '', body: '', tags: [], segments: [] }
})

/* ---------- 多平台发布面板 props：从生成结果派生 ---------- */
const publishTitle = computed(() => {
  if (!result.value) return ''
  if (form.platform === '小红书' && previewData.value && previewData.value.title) {
    return previewData.value.title
  }
  if (result.value.scriptTitle) return result.value.scriptTitle
  const content = result.value.content || ''
  const match = content.match(/^#\s+(.+)$/m)
  return match ? match[1].trim() : ''
})

const publishBody = computed(() => {
  if (!result.value) return ''
  return result.value.content || ''
})

const prefillMediaUrls = ref([])
const publishMediaUrls = computed(() => prefillMediaUrls.value)

/**
 * 小红书工作台点击「去多平台发布」时，通过 sessionStorage 交接完整笔记，
 * 避免标题/正文/标签/封面在跳转后丢失。
 */
const applyXhsPublishPrefill = () => {
  try {
    const raw = sessionStorage.getItem('xhs_publish_prefill_v1')
    if (!raw) return
    sessionStorage.removeItem('xhs_publish_prefill_v1')
    const data = JSON.parse(raw) || {}
    form.platform = '小红书'
    if (data.brand) form.brand = data.brand
    if (data.title) form.hotTopic = data.title
    const tags = Array.isArray(data.tags) ? data.tags : []
    const tagLine = tags.map((t) => `#${String(t).replace(/^#/, '')}`).join(' ')
    const content = [data.title ? `# ${data.title}` : '', data.body || '', tagLine]
      .filter(Boolean)
      .join('\n\n')
    result.value = { content, tags }
    prefillMediaUrls.value = Array.isArray(data.mediaUrls) ? data.mediaUrls : []
    ElMessage.success('已带入小红书笔记，可在下方直接发布')
  } catch (e) {}
}

const streaming = ref(false)

const progressTip = ref('')
const progressStage = ref(0)
const tipTimer = ref(null)
const generateStartTime = ref(0)
const stages = [
  { text: '正在分析品牌特征...', duration: 5000 },
  { text: '正在获取实时热点...', duration: 5000 },
  { text: '正在创作中...', duration: 10000 },
  { text: '正在优化文案排版...', duration: 5000 }
]

const startTips = () => {
  progressStage.value = 0
  generateStartTime.value = Date.now()
  progressTip.value = stages[0].text
  let stageIdx = 0
  let elapsed = 0
  tipTimer.value = setInterval(() => {
    elapsed += 1000
    const stage = stages[stageIdx]
    if (elapsed >= stage.duration && stageIdx < stages.length - 1) {
      stageIdx++
      progressStage.value = stageIdx
      progressTip.value = stages[stageIdx].text
    }
    if (stageIdx === stages.length - 1) {
      const totalElapsed = Math.floor((Date.now() - generateStartTime.value) / 1000)
      progressTip.value = `${stages[stageIdx].text}（已等待 ${totalElapsed}s）`
    }
  }, 1000)
}

const stopTips = () => {
  if (tipTimer.value) {
    clearInterval(tipTimer.value)
    tipTimer.value = null
  }
}

const handleGenerate = () => {
  if (!requireFeature('marketing:generate')) return
  formRef.value.validate(async (valid) => {
    if (!valid) return
    // 历史草稿/预填可能仍是“公众号”等旧写法，提交前统一归一为后端标准平台名
    const platform = normalizePlatform(form.platform)
    if (
      platformOptions.value.length &&
      !platformOptions.value.some((o) => o.platform === platform)
    ) {
      ElMessage.warning('当前账号无该平台权限，请重新选择平台')
      return
    }
    // 草稿或本地缓存可能保留已停用/未授权的模型，提交前回退到可用模型，避免后端返回 400
    if (!llmModels.value.length) {
      ElMessage.warning('暂无可用的生成模型，请联系管理员')
      return
    }
    if (!llmModels.value.some((m) => m.code === form.llmModel)) {
      const fallback = llmModels.value[0]
      form.llmModel = fallback.code
      ElMessage.info(`原模型不可用，已切换为：${fallback.name || fallback.code}`)
    }
    if (currentWordLimit.value > 0) {
      ElMessage.info(`当前平台字数上限：${currentWordLimit.value} 字，生成结果将严格控制在限制内`)
    }
    generating.value = true
    startTips()
    const payload = {
      brand: form.brand.trim(),
      brandId: form.brandId || undefined,
      platform,
      channel: form.channel || undefined,
      hotTopic: form.hotTopic.trim() || undefined,
      userPrompt: form.userPrompt.trim() || undefined,
      llmModel: form.llmModel,
      enableBrandSearch: form.enableBrandSearch
    }
    try {
      const data = await generate(payload)
      // 请求成功后再替换旧结果，失败时保留上一版内容
      result.value = null
      if (data.content && data.content.length > 50) {
        const fullContent = data.content
        result.value = { ...data, content: '' }
        fetchPoints()
        await streamText(fullContent)
      } else {
        result.value = data
        fetchPoints()
      }
    } catch (e) {
      const msg =
        e && e.code === 'ECONNABORTED'
          ? '生成超时，LLM 响应时间过长，请稍后重试或检查 API Key 配置'
          : e && e.message
            ? e.message
            : '生成失败'
      ElMessage.error(msg)
    } finally {
      stopTips()
      generating.value = false
      streaming.value = false
    }
  })
}

const handleRegenerate = () => {
  if (generating.value || streaming.value) return
  handleGenerate()
}

/* ---------- A3 一稿多平台批量生成 ---------- */
const batchDialogVisible = ref(false)
const batchPlatforms = ref([])
const batchLoading = ref(false)
const batchResult = ref(null)
const batchSuccessList = computed(() => {
  if (!batchResult.value || !batchResult.value.successes) return []
  return Object.entries(batchResult.value.successes).map(([platform, item]) => ({
    platform,
    item
  }))
})
const batchFailureList = computed(() => {
  if (!batchResult.value || !batchResult.value.failures) return []
  return Object.entries(batchResult.value.failures).map(([platform, message]) => ({
    platform,
    message
  }))
})
// 批量生成按已选平台数计费，余额不足时禁用提交
const batchTotalCost = computed(() => featureCost.value * batchPlatforms.value.length)
const batchInsufficient = computed(
  () =>
    batchPlatforms.value.length > 0 &&
    points.value !== null &&
    batchTotalCost.value > 0 &&
    points.value < batchTotalCost.value
)
const openBatchDialog = () => {
  batchPlatforms.value = form.platform ? [normalizePlatform(form.platform)] : []
  batchResult.value = null
  batchDialogVisible.value = true
}
const handleBatchGenerate = async () => {
  if (batchPlatforms.value.length === 0) {
    ElMessage.warning('请至少选择一个平台')
    return
  }
  if (batchInsufficient.value) {
    ElMessage.warning('积分余额不足，请先充值后再批量生成')
    return
  }
  if (!form.brand || !form.brand.trim()) {
    ElMessage.warning('请先填写品牌')
    return
  }
  if (!form.llmModel) {
    ElMessage.warning('请先选择大模型')
    return
  }
  if (!llmModels.value.length) {
    ElMessage.warning('暂无可用的生成模型，请联系管理员')
    return
  }
  if (!llmModels.value.some((m) => m.code === form.llmModel)) {
    const fallback = llmModels.value[0]
    form.llmModel = fallback.code
    ElMessage.info(`原模型不可用，已切换为：${fallback.name || fallback.code}`)
  }
  batchLoading.value = true
  batchResult.value = null
  const payload = {
    brand: form.brand.trim(),
    brandId: form.brandId || undefined,
    platforms: batchPlatforms.value.map(normalizePlatform),
    hotTopic: form.hotTopic.trim() || undefined,
    userPrompt: form.userPrompt.trim() || undefined,
    llmModel: form.llmModel,
    enableBrandSearch: form.enableBrandSearch
  }
  try {
    const data = await generateBatch(payload)
    batchResult.value = data
    fetchPoints()
    const failCount = batchFailureList.value.length
    if (failCount > 0) {
      ElMessage.warning(`部分平台生成失败：${failCount} 个`)
    } else {
      ElMessage.success(`批量生成完成：${batchSuccessList.value.length} 个平台`)
    }
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '批量生成失败')
    }
  } finally {
    batchLoading.value = false
  }
}

// 批量结果：单项复制 / 下载
const copyBatchContent = async (entry) => {
  const text = entry && entry.item && entry.item.content
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(`已复制「${entry.platform}」文案`)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择文本复制')
    }
  }
}

const downloadBatchContent = (entry) => {
  const text = entry && entry.item && entry.item.content
  if (!text) return
  const name = safeFileName(`${form.brand || 'AI营销'}-${entry.platform}`, '文案')
  downloadBlob(new Blob([text], { type: 'text/markdown;charset=utf-8' }), `${name}.md`)
}

// 整批结果打包为 txt 下载
const downloadAllBatch = () => {
  if (!batchSuccessList.value.length) return
  const text = batchSuccessList.value
    .map((entry) => `===== ${entry.platform} =====\n\n${entry.item.content || '（无文本内容）'}`)
    .join('\n\n\n')
  const name = safeFileName(`${form.brand || 'AI营销'}-多平台批量`, '批量文案')
  downloadBlob(new Blob([text], { type: 'text/plain;charset=utf-8' }), `${name}.txt`)
}

// 将某个平台的批量结果带入下方发布面板
const applyBatchToPublish = (entry) => {
  if (!entry || !entry.item) return
  result.value = { ...entry.item }
  batchDialogVisible.value = false
  ElMessage.success(`已带入「${entry.platform}」文案到发布面板`)
}

const handleSwitchModel = () => {
  if (generating.value || streaming.value) return
  if (llmModels.value.length > 1) {
    const currentIdx = llmModels.value.findIndex((m) => m.code === form.llmModel)
    const nextIdx = (currentIdx + 1) % llmModels.value.length
    form.llmModel = llmModels.value[nextIdx].code
    ElMessage.info(`已切换模型为：${llmModels.value[nextIdx].name}`)
  }
  handleGenerate()
}

const streamText = (fullText) => {
  return new Promise((resolve) => {
    streaming.value = true
    const totalLen = fullText.length
    const chunkSize = Math.max(2, Math.ceil(totalLen / 120))
    let pos = 0
    const timer = setInterval(() => {
      pos += chunkSize
      if (pos >= totalLen) {
        result.value = { ...result.value, content: fullText }
        clearInterval(timer)
        streaming.value = false
        resolve()
      } else {
        result.value = { ...result.value, content: fullText.slice(0, pos) }
      }
    }, 30)
  })
}

const handleCopy = () => {
  if (result.value && result.value.content) {
    navigator.clipboard
      .writeText(result.value.content)
      .then(() => {
        ElMessage.success('已复制到剪贴板')
      })
      .catch(() => {})
  }
}

// 下载生成文案（Markdown 文本），便于本地留存
const handleDownloadText = () => {
  const content = result.value?.content
  if (!content) return
  const title = safeFileName(`${form.platform || 'AI营销'}-${form.brand || '文案'}`, '生成文案')
  downloadBlob(new Blob([content], { type: 'text/markdown;charset=utf-8' }), `${title}.md`)
}

// 内容优化
const optimizeCost = ref(0)
const loadOptimizeCost = async () => {
  try {
    const res = await estimatePointsByFeature('content_optimize')
    optimizeCost.value = res?.cost || 0
  } catch (e) {
    optimizeCost.value = 0
  }
}

const handleOptimize = async () => {
  if (optimizing.value || generating.value) return
  if (!result.value?.content) {
    ElMessage.warning('暂无内容可优化')
    return
  }
  optimizing.value = true
  try {
    const data = await optimizeContent({
      content: result.value.content,
      platform: form.platform
    })
    if (data?.optimizedContent) {
      result.value.content = data.optimizedContent
      ElMessage.success('内容已优化')
      fetchPoints()
    }
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error('优化失败，请重试')
    }
  } finally {
    optimizing.value = false
  }
}

const guideVisible = ref(false)
const guideStep = ref(0)
const guideTick = ref(0)
const guideSteps = [
  {
    selector: '.platform-grid',
    title: '选择平台',
    desc: '选择你要生成内容的平台，如小红书、抖音、B站等，不同平台有专属文案结构'
  },
  {
    selector: '.brand-form-item',
    title: '输入品牌',
    desc: '输入品牌名称，AI 会结合品牌特征创作专属内容，还可选填热点话题'
  },
  {
    selector: '.generate-btn',
    title: '点击生成',
    desc: '确认参数无误后点击此按钮即可触发创作，过程中可查看实时进度'
  },
  {
    selector: '.result-section',
    title: '查看结果',
    desc: '生成完成后，结果将在此区域展示，支持复制文案、下载图片/视频和预览效果'
  }
]

const scrollToGuideElement = (selector) => {
  const el = document.querySelector(selector)
  if (!el) return
  const rect = el.getBoundingClientRect()
  const viewportHeight = window.innerHeight
  if (rect.top < 60 || rect.bottom > viewportHeight - 60) {
    el.scrollIntoView({ behavior: 'smooth', block: 'center' })
  }
}

const onGuideScroll = () => {
  guideTick.value++
}

watch(guideVisible, (val) => {
  if (val) {
    window.addEventListener('scroll', onGuideScroll, true)
    window.addEventListener('resize', onGuideScroll)
  } else {
    window.removeEventListener('scroll', onGuideScroll, true)
    window.removeEventListener('resize', onGuideScroll)
  }
})

onUnmounted(() => {
  stopTips()
  stopAutoSave()
  window.removeEventListener('scroll', onGuideScroll, true)
  window.removeEventListener('resize', onGuideScroll)
})

watch(guideStep, (val) => {
  const g = guideSteps[val]
  if (g) {
    setTimeout(() => {
      scrollToGuideElement(g.selector)
      guideTick.value++
    }, 50)
    setTimeout(() => {
      guideTick.value++
    }, 400)
  }
})

const guideHighlightStyle = (g) => {
  void guideTick.value
  const el = document.querySelector(g.selector)
  if (!el) return { display: 'none' }
  const rect = el.getBoundingClientRect()
  return {
    position: 'fixed',
    top: Math.max(4, rect.top - 4) + 'px',
    left: Math.max(4, rect.left - 4) + 'px',
    width: rect.width + 8 + 'px',
    height: rect.height + 8 + 'px',
    borderRadius: '8px',
    boxShadow: '0 0 0 9999px rgba(0,0,0,0.5)',
    zIndex: 3000,
    pointerEvents: 'none'
  }
}

const guideTooltipStyle = () => {
  void guideTick.value
  const g = guideSteps[guideStep.value]
  if (!g) return {}
  const el = document.querySelector(g.selector)
  const viewportH = window.innerHeight
  const viewportW = window.innerWidth
  const tooltipW = 340
  const tooltipH = 220
  const left = Math.max(16, Math.min((viewportW - tooltipW) / 2, viewportW - tooltipW - 16))
  let top
  if (!el) {
    top = Math.max(16, (viewportH - tooltipH) / 2)
  } else {
    const rect = el.getBoundingClientRect()
    if (rect.bottom + tooltipH + 16 < viewportH) {
      top = rect.bottom + 12
    } else if (rect.top - tooltipH - 16 > 0) {
      top = rect.top - tooltipH - 12
    } else {
      top = Math.max(16, (viewportH - tooltipH) / 2)
    }
  }
  top = Math.min(top, viewportH - tooltipH - 16)
  return {
    position: 'fixed',
    top: top + 'px',
    left: left + 'px',
    width: tooltipW + 'px',
    maxHeight: '70vh',
    zIndex: 3001
  }
}

const nextGuideStep = () => {
  if (guideStep.value < guideSteps.length - 1) guideStep.value++
}

const prevGuideStep = () => {
  if (guideStep.value > 0) guideStep.value--
}

const finishGuide = () => {
  guideVisible.value = false
  const uid = authStore.userInfo?.id || 'default'
  localStorage.setItem('guide_completed_' + uid, '1')
}

const skipGuide = () => {
  guideVisible.value = false
  const uid = authStore.userInfo?.id || 'default'
  localStorage.setItem('guide_completed_' + uid, '1')
}

const checkFirstVisit = () => {
  const uid = authStore.userInfo?.id || 'default'
  if (!localStorage.getItem('guide_completed_' + uid)) {
    setTimeout(() => {
      guideVisible.value = true
      const g = guideSteps[0]
      if (g) setTimeout(() => scrollToGuideElement(g.selector), 100)
    }, 800)
  }
}

/* ============================================================
 * 草稿箱：保存草稿 + 30 秒自动保存 + 通过 draftId 载入草稿
 * ========================================================== */

const AUTO_SAVE_INTERVAL = 30000
const savingDraft = ref(false)
const currentDraftId = ref(null)
const lastSavedSnapshot = ref('')
const autoSaveTimer = ref(null)
const autoSaveStatus = ref('')

const buildDraftTitle = () => {
  const parts = []
  if (form.brand) parts.push(form.brand.trim())
  if (form.platform) parts.push(form.platform)
  if (parts.length) return parts.join(' · ').slice(0, 255)
  return '未命名草稿'
}

const buildDraftSnapshot = () => {
  return JSON.stringify({
    form: { ...form },
    result: result.value
  })
}

const hasDraftableContent = () => {
  return !!(form.platform || form.brand || form.userPrompt || result.value)
}

const formatNow = () => {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

const handleSaveDraft = async () => {
  if (!hasDraftableContent()) {
    ElMessage.warning('请先填写内容后再保存草稿')
    return
  }
  savingDraft.value = true
  try {
    const snapshot = buildDraftSnapshot()
    const payload = {
      title: buildDraftTitle(),
      content: snapshot,
      platform: form.platform || null
    }
    if (currentDraftId.value) {
      payload.id = currentDraftId.value
    }
    const id = await saveDraft(payload)
    currentDraftId.value = id
    lastSavedSnapshot.value = snapshot
    autoSaveStatus.value = '草稿已保存 · ' + formatNow()
    ElMessage.success('草稿已保存')
  } catch (e) {
    /* ignore, request util already shows error */
  } finally {
    savingDraft.value = false
  }
}

const doAutoSave = async () => {
  if (!hasDraftableContent()) return
  const snapshot = buildDraftSnapshot()
  if (snapshot === lastSavedSnapshot.value) return
  try {
    const payload = {
      title: buildDraftTitle(),
      content: snapshot,
      platform: form.platform || null
    }
    if (currentDraftId.value) {
      payload.id = currentDraftId.value
    }
    const id = await saveDraft(payload)
    currentDraftId.value = id
    lastSavedSnapshot.value = snapshot
    autoSaveStatus.value = '已自动保存 · ' + formatNow()
  } catch (e) {
    /* 自动保存失败静默处理，不打扰用户 */
  }
}

const startAutoSave = () => {
  stopAutoSave()
  autoSaveTimer.value = setInterval(doAutoSave, AUTO_SAVE_INTERVAL)
}

const stopAutoSave = () => {
  if (autoSaveTimer.value) {
    clearInterval(autoSaveTimer.value)
    autoSaveTimer.value = null
  }
}

const loadDraft = async (draftId) => {
  try {
    const draft = await getDraft(draftId)
    if (!draft) return
    currentDraftId.value = draft.id
    let parsed = null
    try {
      parsed = draft.content ? JSON.parse(draft.content) : null
    } catch (e) {
      parsed = null
    }
    if (!parsed) {
      lastSavedSnapshot.value = buildDraftSnapshot()
      autoSaveStatus.value = '已载入草稿「' + (draft.title || '未命名') + '」'
      return
    }
    const f = parsed.form && typeof parsed.form === 'object' ? parsed.form : parsed
    if (f.platform != null) form.platform = normalizePlatform(f.platform)
    else if (draft.platform) form.platform = normalizePlatform(draft.platform)
    await nextTick()
    if (f.brand != null) form.brand = f.brand
    if (f.brandId != null) form.brandId = f.brandId
    if (f.hotTopic != null) form.hotTopic = f.hotTopic
    if (f.userPrompt != null) form.userPrompt = f.userPrompt
    if (f.llmModel != null) form.llmModel = f.llmModel
    if (f.enableBrandSearch != null) form.enableBrandSearch = f.enableBrandSearch
    if (parsed.result) {
      result.value = parsed.result
    } else if (typeof parsed.content === 'string' && parsed.content.trim()) {
      // 兼容流式生成保存的扁平草稿：正文直接作为结果回填
      result.value = { content: parsed.content, taskId: parsed.taskId || undefined }
    }
    lastSavedSnapshot.value = buildDraftSnapshot()
    autoSaveStatus.value = '已载入草稿「' + (draft.title || '未命名') + '」'
    ElMessage.success('已载入草稿')
  } catch (e) {
    /* 载入草稿失败静默处理 */
  }
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  if (!authStore.platformPermissions || authStore.platformPermissions.length === 0) {
    try {
      await authStore.fetchPlatformPermissions()
    } catch (e) {}
  }
  try {
    llmModels.value = await getLlmModels()
    // 未显式选择时默认使用服务端置顶的默认模型（deepseek-v4-flash）
    if (!form.llmModel && llmModels.value.length) {
      form.llmModel = llmModels.value[0].code
    }
  } catch (e) {}
  try {
    brandOptions.value = await getBrands()
  } catch (e) {}
  fetchMembershipBenefits()
  fetchPoints()
  fetchFeatureCost()
  loadOptimizeCost()
  checkFirstVisit()
  if (route.query.from === 'xhs') {
    applyXhsPublishPrefill()
  }
  if (route.query.platform) form.platform = normalizePlatform(route.query.platform)
  if (route.query.brand) form.brand = route.query.brand
  if (route.query.hotTopic) form.hotTopic = route.query.hotTopic
  loadHotTopics()
  hotTopicReady = true
  // 草稿载入（draftId 优先级最高，会覆盖 query 传入的字段）
  if (route.query.draftId) {
    await loadDraft(route.query.draftId)
  }
  startAutoSave()
})

useTemplatePrefill(form, { fallbackField: 'userPrompt' })
</script>

<template>
  <div class="generate-page">
    <div class="page-inner">
      <div class="content-grid">
        <section class="form-section">
          <div class="section-header">
            <h1 class="section-title">内容生成</h1>
            <p class="section-subtitle">选择平台，输入品牌，AI 为你生成优质内容</p>
          </div>

          <el-tooltip
            v-if="points !== null"
            :content="isLowPoints ? '余额不足，请充值' : '点击查看积分明细'"
            placement="top"
          >
            <div
              class="points-pill points-clickable"
              :class="{ 'points-low': isLowPoints }"
              @click="openPointsLog"
            >
              <svg class="bolt" viewBox="0 0 24 24" width="16" height="16" fill="currentColor">
                <path
                  d="M13 2L4.09 12.97a.5.5 0 00.39.81H11l-1 8.22 8.91-10.97a.5.5 0 00-.39-.81H13l1-7.22z"
                />
              </svg>
              <span class="points-label">积分余额</span>
              <span class="points-value">{{ points }}</span>
              <svg
                class="points-arrow"
                viewBox="0 0 24 24"
                width="12"
                height="12"
                fill="currentColor"
              >
                <path d="M9 6l6 6-6 6" stroke="currentColor" stroke-width="2" fill="none" />
              </svg>
              <span v-if="isLowPoints" class="points-recharge-btn" @click.stop="goRecharge">
                立即充值
              </span>
            </div>
          </el-tooltip>

          <div class="form-card">
            <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
              <el-form-item v-if="brandOptions.length" label="品牌库" class="brand-library-item">
                <el-select
                  v-model="form.brandId"
                  clearable
                  filterable
                  placeholder="从品牌库选择（可选，自动带出品牌档案）"
                  style="width: 100%"
                  @change="handleBrandSelect"
                >
                  <el-option v-for="b in brandOptions" :key="b.id" :label="b.name" :value="b.id" />
                </el-select>
              </el-form-item>
              <el-form-item label="品牌" prop="brand" class="brand-form-item">
                <el-input
                  v-model="form.brand"
                  placeholder="请输入品牌名称"
                  clearable
                  maxlength="50"
                />
              </el-form-item>

              <el-form-item label="平台" prop="platform">
                <div v-if="platformOptions.length" class="platform-grid">
                  <div
                    v-for="opt in platformOptions"
                    :key="opt.platform"
                    class="platform-card"
                    :class="{ active: form.platform === opt.platform }"
                    @click="
                      (form.platform = opt.platform), formRef && formRef.validateField('platform')
                    "
                  >
                    <span class="platform-name">{{ opt.platform }}</span>
                    <span v-if="platformDesc(opt.platform)" class="platform-desc">{{
                      platformDesc(opt.platform)
                    }}</span>
                    <span v-if="form.platform === opt.platform" class="platform-check">
                      <svg viewBox="0 0 24 24" width="14" height="14" fill="currentColor">
                        <path d="M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z" />
                      </svg>
                    </span>
                  </div>
                </div>
                <!-- 平台权限为空时给出空态与开通入口，避免只留空白 -->
                <div v-else class="platform-empty">
                  <div class="platform-empty-title">暂无可用的生成平台</div>
                  <p class="platform-empty-desc">
                    当前账号未开通任何内容平台权限，请先开通平台或升级会员后再生成内容。
                  </p>
                  <div class="platform-empty-actions">
                    <el-button type="primary" size="small" @click="router.push('/accounts')"
                      >去开通平台</el-button
                    >
                    <el-button size="small" @click="router.push('/membership/upgrade')"
                      >升级会员</el-button
                    >
                  </div>
                </div>
              </el-form-item>

              <el-form-item v-if="channelList.length > 0" label="选择频道（可选）">
                <div class="channel-grid">
                  <div
                    v-for="ch in channelList"
                    :key="ch.id"
                    class="channel-tag"
                    :class="{ active: form.channel === ch.channel }"
                    @click="form.channel = form.channel === ch.channel ? '' : ch.channel"
                  >
                    {{ ch.channelName }}
                  </div>
                </div>
              </el-form-item>

              <el-form-item label="热点话题">
                <el-input
                  v-model="form.hotTopic"
                  placeholder="选填，留空则自动获取实时热点"
                  clearable
                  maxlength="100"
                />
                <div class="hot-tags">
                  <span class="hot-tags-label"
                    >🔥 {{ form.platform ? form.platform + '实时热点' : '今日热点' }}</span
                  >
                  <span v-if="hotTopicsLoading && hotTopics.length === 0" class="hot-loading"
                    >加载中…</span
                  >
                  <el-tag
                    v-for="tag in hotTopics"
                    :key="tag"
                    class="hot-tag"
                    type="info"
                    effect="plain"
                    size="small"
                    @click="form.hotTopic = tag"
                    >{{ tag }}</el-tag
                  >
                  <span v-if="!hotTopicsLoading && !hotTopicsRealtime" class="hot-fallback-hint">{{
                    hotTopicsMessage || '实时热点暂时不可用'
                  }}</span>
                  <span
                    class="hot-refresh"
                    :class="{ 'is-loading': hotTopicsLoading }"
                    @click="refreshHotTopics"
                  >
                    <el-icon><Refresh /></el-icon>
                    <span>刷新</span>
                  </span>
                </div>
              </el-form-item>

              <el-form-item label="自定义提示词">
                <el-input
                  v-model="form.userPrompt"
                  type="textarea"
                  :rows="3"
                  placeholder="选填，输入额外创作要求或指令，会追加到生成请求中"
                  maxlength="500"
                  show-word-limit
                />
              </el-form-item>

              <el-form-item label="大模型" prop="llmModel">
                <el-select
                  v-model="form.llmModel"
                  placeholder="选择大模型"
                  clearable
                  style="width: 100%"
                >
                  <el-option
                    v-for="m in llmModels"
                    :key="m.code"
                    :label="llmModelLabel(m)"
                    :value="m.code"
                    :disabled="!isModelAllowed(m.id)"
                  />
                </el-select>
              </el-form-item>

              <el-form-item label="品牌联网搜索">
                <div class="brand-search-row">
                  <el-switch v-model="form.enableBrandSearch" />
                  <span class="brand-search-desc"
                    >生成前先联网搜索品牌公开信息，文案更贴合品牌；关闭则仅用品牌档案生成</span
                  >
                </div>
              </el-form-item>

              <div class="cost-summary">
                <div class="cost-summary-header">
                  <svg
                    class="cost-icon"
                    viewBox="0 0 24 24"
                    width="18"
                    height="18"
                    fill="currentColor"
                  >
                    <path
                      d="M13 2L4.09 12.97a.5.5 0 00.39.81H11l-1 8.22 8.91-10.97a.5.5 0 00-.39-.81H13l1-7.22z"
                    />
                  </svg>
                  <span class="cost-title">积分消耗预估</span>
                </div>
                <div class="cost-list">
                  <div v-if="featureCost > 0" class="cost-row">
                    <span class="cost-label">内容生成</span>
                    <span class="cost-value">{{ featureCost }} 积分</span>
                  </div>
                </div>
                <div class="cost-total">
                  <span class="cost-total-label">预计总消耗</span>
                  <span v-if="featureEnabled && featureCost > 0" class="cost-total-value"
                    >{{ totalCost }} 积分</span
                  >
                  <span v-else-if="!featureEnabled" class="cost-total-value cost-empty"
                    >功能未开放</span
                  >
                  <span v-else class="cost-total-value cost-empty">暂无积分消耗</span>
                </div>
              </div>

              <el-form-item>
                <el-button
                  type="primary"
                  class="generate-btn"
                  :loading="generating"
                  @click="handleGenerate"
                >
                  {{ generating ? (streaming ? '正在输出...' : '生成中...') : '生成内容' }}
                </el-button>
                <el-button class="batch-entry-btn" @click="openBatchDialog">多平台批量</el-button>
                <router-link to="/generate/stream">
                  <el-button class="batch-entry-btn">流式生成</el-button>
                </router-link>
              </el-form-item>

              <el-form-item>
                <div class="draft-action-row">
                  <span v-if="autoSaveStatus" class="autosave-status">{{ autoSaveStatus }}</span>
                  <span v-else class="autosave-hint">系统每 30 秒自动保存草稿</span>
                  <el-button class="save-draft-btn" :loading="savingDraft" @click="handleSaveDraft"
                    >保存为草稿</el-button
                  >
                </div>
              </el-form-item>
            </el-form>
          </div>
        </section>

        <section class="result-section">
          <div v-if="!result && !generating" class="empty-state">
            <div class="empty-illustration">
              <svg viewBox="0 0 120 120" width="96" height="96" fill="none">
                <rect x="20" y="30" width="80" height="64" rx="10" fill="#eef1ff" />
                <rect x="32" y="44" width="32" height="6" rx="3" fill="#c8d3fe" />
                <rect x="32" y="58" width="56" height="6" rx="3" fill="#dbe2fe" />
                <rect x="32" y="72" width="48" height="6" rx="3" fill="#dbe2fe" />
                <circle cx="92" cy="40" r="10" fill="#4D6BFE" opacity="0.85" />
                <path
                  d="M88 40l3 3 5-6"
                  stroke="#fff"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
            </div>
            <p class="empty-title">尚未生成内容</p>
            <p class="empty-desc">填写左侧表单，点击生成即可在此查看结果</p>
          </div>

          <div v-if="generating && !result" class="generating-progress">
            <div class="progress-header">
              <div class="progress-spinner"></div>
              <span class="progress-text">{{
                streaming ? '正在生成内容...' : 'AI 正在创作中...'
              }}</span>
            </div>
            <div class="progress-bar-track">
              <div class="progress-bar-fill" :class="{ indeterminate: !streaming }"></div>
            </div>
            <div class="progress-stages">
              <div
                v-for="(s, i) in stages"
                :key="i"
                class="stage-item"
                :class="{ active: i <= progressStage, current: i === progressStage }"
              >
                <span class="stage-dot"></span>
                <span class="stage-text">{{ s.text }}</span>
              </div>
            </div>
            <div class="progress-tips">
              <span class="tip-icon">💡</span>
              <span class="tip-text">{{ progressTip }}</span>
            </div>
          </div>

          <div v-if="generating && !result" class="skeleton-card">
            <div class="skeleton-toolbar">
              <div class="sk-line w-30"></div>
              <div class="sk-line w-15"></div>
            </div>
            <div class="sk-line w-60"></div>
            <div class="sk-line"></div>
            <div class="sk-line w-90"></div>
            <div class="sk-line w-75"></div>
            <div class="sk-block"></div>
            <div class="sk-line w-50"></div>
          </div>

          <transition name="fade">
            <div v-if="result" class="result-card">
              <div class="result-toolbar">
                <span class="result-title">生成结果</span>
                <div class="result-actions">
                  <span v-if="streaming" class="streaming-indicator">
                    <span class="streaming-dot"></span>正在生成...
                  </span>
                  <el-button v-if="result.content" text size="small" @click="handleCopy"
                    >复制文案</el-button
                  >
                  <el-button v-if="result.content" text size="small" @click="handleDownloadText"
                    >下载文案</el-button
                  >
                  <el-button
                    v-if="!streaming && result && form.platform === '小红书'"
                    text
                    size="small"
                    @click="xhsReviewVisible = true"
                    >发布前质检</el-button
                  >
                  <el-button
                    v-if="!streaming && result"
                    text
                    size="small"
                    :loading="optimizing"
                    :disabled="generating || optimizing"
                    @click="handleOptimize"
                    >优化内容{{ optimizeCost > 0 ? `（${optimizeCost} 积分）` : '' }}</el-button
                  >
                  <el-button
                    v-if="!streaming && result"
                    text
                    size="small"
                    :disabled="generating"
                    @click="handleRegenerate"
                    >重新生成</el-button
                  >
                  <el-button
                    v-if="!streaming && result"
                    text
                    size="small"
                    :disabled="generating || llmModels.length <= 1"
                    @click="handleSwitchModel"
                    >换一换</el-button
                  >
                  <span v-if="currentWordLimit > 0" class="word-limit-tag"
                    >字数上限 {{ currentWordLimit }}</span
                  >
                </div>
              </div>

              <div class="result-content">
                <div
                  v-if="contentHtml"
                  class="markdown-body"
                  :class="{ 'streaming-cursor': streaming }"
                  v-html="contentHtml"
                ></div>
                <div v-else class="panel-empty">暂无文案</div>

                <div
                  v-if="contentHtml && form.platform === '小红书'"
                  class="platform-preview xhs-preview"
                >
                  <div class="preview-header">
                    <span class="preview-badge">📱 小红书发布预览</span>
                  </div>
                  <XhsNotePreview
                    :title="xhsNote.title"
                    :body="xhsNote.body"
                    :tags="xhsNote.tags"
                    :images="result.imageUrls || []"
                  />
                </div>

                <div
                  v-if="contentHtml && form.platform === '抖音'"
                  class="platform-preview dy-preview"
                >
                  <div class="preview-header">
                    <span class="preview-badge">🎬 抖音脚本预览</span>
                  </div>
                  <div class="dy-timeline">
                    <div v-for="(seg, i) in previewData.segments" :key="i" class="dy-segment">
                      <div class="dy-time">{{ seg.time }}</div>
                      <div class="dy-content">
                        <div class="dy-label">{{ seg.label }}</div>
                        <div class="dy-script">{{ seg.script }}</div>
                      </div>
                    </div>
                  </div>
                </div>

                <ResultFeedback v-if="result.taskId && !streaming" :task-id="result.taskId" />
              </div>

              <div v-if="result.scriptTitle || result.scriptContent" class="result-block">
                <div class="block-label">脚本</div>
                <div v-if="result.scriptTitle" class="script-title">{{ result.scriptTitle }}</div>
                <div v-if="result.scriptContent" class="script-content">
                  {{ result.scriptContent }}
                </div>
              </div>

              <div v-if="result.tags && result.tags.length" class="result-block">
                <div class="block-label">标签</div>
                <div class="tag-list">
                  <span v-for="(t, i) in result.tags" :key="i" class="result-tag">{{ t }}</span>
                </div>
              </div>

              <div
                v-if="result.brandSearchUsed && result.brandSearchSources && result.brandSearchSources.length"
                class="result-block brand-search-block"
              >
                <div class="block-label">
                  已参考 {{ result.brandSearchSources.length }} 条网络信息
                </div>
                <ul class="brand-search-sources">
                  <li v-for="(s, i) in result.brandSearchSources" :key="i">
                    <a :href="s.url" target="_blank" rel="noopener noreferrer">{{
                      s.title || s.url
                    }}</a>
                    <span v-if="s.site" class="brand-search-site">{{ s.site }}</span>
                  </li>
                </ul>
              </div>
            </div>
          </transition>
        </section>

        <PublishPanel
          :title="publishTitle"
          :body="publishBody"
          :media-urls="publishMediaUrls"
          :gen-task-id="result?.taskId"
        />
      </div>
    </div>

    <el-drawer
      v-model="xhsReviewVisible"
      class="resizable-drawer"
      title="小红书发布前质检"
      size="min(560px, 94vw)"
      direction="rtl"
      resizable
    >
      <XhsReviewPanel
        v-if="xhsReviewVisible"
        :title="xhsNote.title"
        :body="xhsNote.body"
        :tags="xhsNote.tags"
        @apply="applyXhsRewrite"
      />
    </el-drawer>

    <el-drawer
      v-model="pointsLogVisible"
      class="resizable-drawer"
      title="积分明细"
      size="min(480px, 94vw)"
      direction="rtl"
      resizable
    >
      <div v-loading="pointsLogLoading" class="points-log-body">
        <div class="points-log-summary">
          <span class="log-summary-label">当前余额</span>
          <span class="log-summary-value">{{ points }} 积分</span>
        </div>
        <el-table :data="pointsLogList" border stripe size="small" style="width: 100%">
          <el-table-column label="时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="用途" prop="remark" show-overflow-tooltip />
          <el-table-column label="变动" width="80">
            <template #default="{ row }">
              <span :class="row.changeAmount > 0 ? 'log-add' : 'log-deduct'">
                {{ row.changeAmount > 0 ? '+' : '' }}{{ row.changeAmount }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="余额" prop="balanceAfter" width="70" />
        </el-table>
        <div v-if="pointsLogTotal > 10" class="log-pagination">
          <el-pagination
            v-model:current-page="pointsLogQuery.current"
            v-model:page-size="pointsLogQuery.size"
            :total="pointsLogTotal"
            layout="prev, pager, next"
            size="small"
            @current-change="loadPointsLog"
          />
        </div>
      </div>
    </el-drawer>

    <div v-if="guideVisible" class="guide-overlay" @click="nextGuideStep">
      <div class="guide-mask"></div>
      <div
        v-for="(g, i) in guideSteps"
        v-show="guideStep === i"
        :key="i"
        class="guide-highlight"
        :style="guideHighlightStyle(g)"
      ></div>
      <div
        v-show="guideStep < guideSteps.length"
        class="guide-tooltip"
        :style="guideTooltipStyle()"
      >
        <div class="guide-tooltip-title">{{ guideSteps[guideStep]?.title }}</div>
        <div class="guide-tooltip-desc">{{ guideSteps[guideStep]?.desc }}</div>
        <div class="guide-tooltip-footer">
          <div class="guide-footer-left">
            <span class="guide-skip-btn" @click.stop="skipGuide">跳过引导</span>
            <span class="guide-step-indicator">{{ guideStep + 1 }} / {{ guideSteps.length }}</span>
          </div>
          <div>
            <el-button v-if="guideStep > 0" size="small" @click.stop="prevGuideStep"
              >上一步</el-button
            >
            <el-button
              v-if="guideStep < guideSteps.length - 1"
              size="small"
              type="primary"
              @click.stop="guideStep++"
              >下一步</el-button
            >
            <el-button v-else size="small" type="primary" @click.stop="finishGuide">完成</el-button>
          </div>
        </div>
      </div>
      <div
        v-show="guideStep === guideSteps.length"
        class="guide-complete"
        @click.stop="finishGuide"
      >
        <div class="guide-complete-icon">🎉</div>
        <div class="guide-complete-text">引导完成！开始你的创作之旅吧</div>
        <el-button type="primary" size="small" @click.stop="finishGuide">开始使用</el-button>
      </div>

    </div>

    <!-- 批量生成弹窗需独立于新手引导层，否则引导结束后老用户无法打开 -->
    <el-dialog
      v-model="batchDialogVisible"
        title="一稿多平台批量生成"
        width="min(720px, 94vw)"
        class="resizable-dialog"
        destroy-on-close
      >
        <div class="batch-platforms">
          <div class="batch-label">
            选择目标平台（可多选，将基于当前品牌 / 大模型逐平台生成，各平台独立计费与失败隔离）
          </div>
          <el-checkbox-group v-model="batchPlatforms" class="batch-check-group">
            <el-checkbox
              v-for="opt in platformOptions"
              :key="opt.platform"
              :label="opt.platform"
              class="batch-platform-check"
            >
              {{ opt.platform }}
              <span v-if="platformDesc(opt.platform)" class="batch-platform-desc">
                {{ platformDesc(opt.platform) }}
              </span>
            </el-checkbox>
          </el-checkbox-group>
        </div>
        <div class="batch-estimate">
          <span class="batch-estimate-text">
            预计消耗
            <strong>{{ batchTotalCost }}</strong>
            积分（{{ batchPlatforms.length }} 个平台 × {{ featureCost }} 积分）
          </span>
          <span v-if="batchInsufficient" class="batch-insufficient">
            余额 {{ points }} 积分不足，无法批量生成
            <el-button link type="primary" size="small" @click="goRecharge">去充值</el-button>
          </span>
        </div>
        <div v-if="batchResult" class="batch-result">
          <div class="batch-summary">
            <span>成功 {{ batchSuccessList.length }} 个 / 失败 {{ batchFailureList.length }} 个</span>
            <el-button
              v-if="batchSuccessList.length"
              size="small"
              text
              type="primary"
              @click="downloadAllBatch"
              >下载全部（txt）</el-button
            >
          </div>
          <div
            v-for="entry in batchSuccessList"
            :key="'s-' + entry.platform"
            class="batch-result-item"
          >
            <div class="batch-result-head">
              <div class="batch-result-platform success">{{ entry.platform }}</div>
              <div class="batch-item-actions">
                <el-button size="small" text type="primary" @click="copyBatchContent(entry)"
                  >复制</el-button
                >
                <el-button size="small" text @click="downloadBatchContent(entry)">下载</el-button>
                <el-button size="small" text type="success" @click="applyBatchToPublish(entry)"
                  >带入发布面板</el-button
                >
              </div>
            </div>
            <pre class="batch-result-content">{{ entry.item.content || '（无文本内容）' }}</pre>
          </div>
          <div
            v-for="entry in batchFailureList"
            :key="'f-' + entry.platform"
            class="batch-result-item"
          >
            <div class="batch-result-platform fail">{{ entry.platform }}</div>
            <div class="batch-result-error">{{ entry.message }}</div>
          </div>
        </div>
        <template #footer>
          <el-button @click="batchDialogVisible = false">关闭</el-button>
          <el-button
            type="primary"
            :loading="batchLoading"
            :disabled="batchPlatforms.length === 0 || batchInsufficient"
            @click="handleBatchGenerate"
          >
            开始批量生成
          </el-button>
        </template>
      </el-dialog>
  </div>
</template>

<style scoped>
.hot-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
.hot-tags-label {
  font-size: 12px;
  color: #909399;
  font-weight: 500;
}
.hot-tag {
  cursor: pointer;
  transition: all 0.2s;
}
.hot-tag:hover {
  color: #4d6bfe;
  border-color: #4d6bfe;
  background: rgba(77, 107, 254, 0.06);
}
.hot-refresh {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 4px;
  padding: 2px 8px;
  font-size: 12px;
  color: #909399;
  cursor: pointer;
  border-radius: 4px;
  transition: all 0.2s;
  user-select: none;
}
.hot-refresh:hover {
  color: #4d6bfe;
  background: rgba(77, 107, 254, 0.06);
}
.hot-refresh .el-icon {
  font-size: 13px;
}
.hot-refresh.is-loading {
  pointer-events: none;
  opacity: 0.6;
}
.hot-refresh.is-loading .el-icon {
  animation: hot-spin 0.9s linear infinite;
}
@keyframes hot-spin {
  to {
    transform: rotate(360deg);
  }
}
.hot-loading {
  font-size: 12px;
  color: #909399;
}
.hot-fallback-hint {
  font-size: 12px;
  color: #c0c4cc;
}
.platform-preview {
  margin-top: 20px;
  border-top: 1px dashed #e4e7ed;
  padding-top: 16px;
}
.preview-header {
  margin-bottom: 12px;
}
.preview-badge {
  font-size: 13px;
  font-weight: 600;
  color: #606266;
  background: #f5f7fa;
  padding: 4px 10px;
  border-radius: 10px;
}
.xhs-card {
  background: #fff;
  border: 1px solid #eee;
  border-radius: 12px;
  overflow: hidden;
  max-width: 360px;
}
.xhs-cover {
  height: 180px;
  background: linear-gradient(135deg, #ff6b6b 0%, #ff8e53 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(255, 255, 255, 0.5);
  font-size: 14px;
}
.xhs-cover::after {
  content: '配图占位区';
}
.xhs-body {
  padding: 12px;
}
.xhs-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 8px;
  color: #333;
}
.xhs-text {
  font-size: 13px;
  color: #666;
  line-height: 1.6;
  margin-bottom: 8px;
}
.xhs-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.xhs-tag {
  font-size: 12px;
  color: #4d6bfe;
}
.dy-timeline {
  display: flex;
  flex-direction: column;
  gap: 0;
}
.dy-segment {
  display: flex;
  gap: 12px;
  padding: 10px 0;
  border-left: 2px solid #4d6bfe;
  padding-left: 16px;
  margin-left: 8px;
  position: relative;
}
.dy-segment::before {
  content: '';
  position: absolute;
  left: -6px;
  top: 14px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #4d6bfe;
}
.dy-time {
  font-size: 12px;
  font-weight: 600;
  color: #4d6bfe;
  min-width: 50px;
}
.dy-content {
  flex: 1;
}
.dy-label {
  font-size: 12px;
  color: #909399;
  margin-bottom: 4px;
}
.dy-script {
  font-size: 13px;
  color: #606266;
  line-height: 1.5;
}

.generate-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1080px;
  margin: 0 auto;
}

.content-grid {
  display: flex;
  flex-direction: column;
  gap: 32px;
  align-items: stretch;
}

.form-section {
  max-width: 720px;
  width: 100%;
  margin: 0 auto;
  animation: fadeInUp 0.5s ease both;
}

.section-header {
  margin-bottom: 20px;
  animation: fadeInUp 0.5s ease both;
}

.section-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
  letter-spacing: 0.3px;
}

.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.points-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 20px;
  padding: 8px 16px;
  background: rgba(77, 107, 254, 0.08);
  border-radius: 999px;
  font-size: 13px;
  color: var(--ds-primary);
  animation: fadeInUp 0.5s ease 0.08s both;
}

.points-pill .bolt {
  color: var(--ds-primary);
}

.points-label {
  color: var(--ds-primary);
  opacity: 0.8;
}

.points-value {
  font-weight: 700;
  color: var(--ds-primary);
}

.points-pill.points-low {
  background: rgba(245, 87, 108, 0.1);
  border: 1px solid rgba(245, 87, 108, 0.35);
  animation:
    fadeInUp 0.5s ease 0.08s both,
    lowPulse 2s ease-in-out infinite;
}

.points-pill.points-low .bolt,
.points-pill.points-low .points-label,
.points-pill.points-low .points-value {
  color: #f5576c;
}

.points-pill.points-low .points-label {
  opacity: 1;
}

@keyframes lowPulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(245, 87, 108, 0.35);
  }
  50% {
    box-shadow: 0 0 0 6px rgba(245, 87, 108, 0);
  }
}

.points-recharge-btn {
  display: inline-flex;
  align-items: center;
  margin-left: 4px;
  padding: 2px 10px;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
  background: linear-gradient(135deg, #f5576c, #ff7a59);
  border-radius: 999px;
  cursor: pointer;
  transition: var(--ds-transition);
  white-space: nowrap;
}

.points-recharge-btn:hover {
  filter: brightness(1.05);
  transform: translateY(-1px);
}

.form-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 28px;
  box-shadow: var(--ds-shadow);
  animation: fadeInUp 0.5s ease 0.16s both;
}

.form-card :deep(.el-form-item) {
  margin-bottom: 24px;
}

.form-card :deep(.el-form-item__label) {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  padding-bottom: 8px;
}

.form-row {
  display: flex;
  gap: 20px;
  align-items: flex-start;
}

.form-row .flex-1 {
  flex: 1;
}

.platform-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(110px, 1fr));
  gap: 12px;
  width: 100%;
}

.platform-empty {
  width: 100%;
  padding: 22px 20px;
  text-align: center;
  background: var(--ds-bg-page);
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
}

.platform-empty-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin-bottom: 6px;
}

.platform-empty-desc {
  margin: 0 0 14px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-tertiary);
}

.platform-empty-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  flex-wrap: wrap;
}

.platform-card {
  position: relative;
  padding: 14px 12px;
  border: 1.5px solid var(--ds-border);
  border-radius: var(--ds-radius);
  background: #fff;
  cursor: pointer;
  transition: var(--ds-transition);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

.platform-card:hover {
  border-color: var(--ds-primary-light);
  background: var(--el-color-primary-light-9);
  transform: translateY(-1px);
}

.platform-card.active {
  border-color: var(--ds-primary);
  border-width: 2px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.08), rgba(77, 107, 254, 0.03));
  box-shadow: 0 4px 12px rgba(77, 107, 254, 0.18);
}

.platform-card.active::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  width: 4px;
  height: 100%;
  background: var(--ds-primary);
}

.platform-check {
  position: absolute;
  top: 6px;
  left: 6px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--ds-primary);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(77, 107, 254, 0.4);
}

.platform-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  transition: color 0.2s;
}

.platform-card.active .platform-name {
  color: var(--ds-primary);
}

.platform-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary, #909399);
  margin-top: 2px;
  line-height: 1.3;
}

.channel-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  width: 100%;
}
.channel-tag {
  padding: 6px 16px;
  border-radius: 20px;
  border: 1px solid var(--ds-border);
  background: #fff;
  color: var(--ds-text-secondary);
  cursor: pointer;
  transition: var(--ds-transition);
  font-size: 14px;
  user-select: none;
}
.channel-tag:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.04);
}
.channel-tag.active {
  background: var(--ds-primary);
  color: #fff;
  border-color: var(--ds-primary);
  box-shadow: 0 2px 8px rgba(77, 107, 254, 0.3);
}

.cost-summary {
  margin-bottom: 20px;
  padding: 16px 20px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.06), rgba(77, 107, 254, 0.02));
  border: 1px solid rgba(77, 107, 254, 0.18);
  border-radius: 12px;
}

.cost-summary-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.cost-icon {
  color: var(--ds-primary);
}

.cost-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
}

.cost-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.cost-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.cost-label {
  color: var(--ds-text-secondary);
}

.cost-value {
  color: var(--ds-text);
  font-weight: 600;
}

.cost-empty {
  color: var(--ds-text-tertiary);
  font-weight: 400;
}

.cost-total {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px dashed rgba(77, 107, 254, 0.2);
}

.cost-total-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.cost-total-value {
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-primary);
}

.generate-btn {
  width: 100%;
  height: 48px;
  font-size: 15px;
  font-weight: 600;
  border: none !important;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  box-shadow: 0 4px 14px rgba(77, 107, 254, 0.28);
  transition: var(--ds-transition);
}

.generate-btn:hover {
  background: linear-gradient(135deg, var(--ds-primary-light), var(--ds-primary)) !important;
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}

.result-section {
  width: 100%;
}

.empty-state {
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 16px;
  padding: 56px 32px;
  text-align: center;
  animation: fadeInUp 0.5s ease 0.24s both;
}

.empty-illustration {
  display: flex;
  justify-content: center;
  margin-bottom: 20px;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}

.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
  line-height: 1.7;
}

.skeleton-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 28px;
  box-shadow: var(--ds-shadow);
}

.generating-progress {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px 28px;
  margin-bottom: 16px;
  box-shadow: var(--ds-shadow);
}
.progress-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.progress-spinner {
  width: 24px;
  height: 24px;
  border: 3px solid rgba(77, 107, 254, 0.2);
  border-top-color: #4d6bfe;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.progress-text {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}
.progress-bar-track {
  height: 6px;
  background: #f0f0f0;
  border-radius: 3px;
  overflow: hidden;
  margin-bottom: 14px;
}
.progress-bar-fill {
  height: 100%;
  border-radius: 3px;
  background: linear-gradient(90deg, #4d6bfe, #6d8aff);
  width: 100%;
}
.progress-bar-fill.indeterminate {
  width: 40%;
  animation: indeterminate 1.5s ease-in-out infinite;
}
@keyframes indeterminate {
  0% {
    margin-left: -40%;
  }
  50% {
    margin-left: 100%;
  }
  100% {
    margin-left: 100%;
  }
}
.progress-stages {
  display: flex;
  justify-content: space-between;
  margin-bottom: 14px;
  padding: 0 4px;
}
.stage-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #c0c4cc;
  transition: all 0.3s;
}
.stage-item.active {
  color: #4d6bfe;
}
.stage-item.current {
  font-weight: 600;
}
.stage-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #dcdfe6;
  transition: all 0.3s;
}
.stage-item.active .stage-dot {
  background: #4d6bfe;
}
.stage-item.current .stage-dot {
  box-shadow: 0 0 0 4px rgba(77, 107, 254, 0.2);
}
.progress-tips {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #909399;
}
.tip-icon {
  font-size: 14px;
}

.skeleton-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
}

.sk-line {
  height: 12px;
  border-radius: 6px;
  background: linear-gradient(90deg, #f0f0f0 25%, #e6e6e6 37%, #f0f0f0 63%);
  background-size: 800px 100%;
  animation: shimmer 1.4s infinite linear;
  margin-bottom: 16px;
}

.sk-line.w-15 {
  width: 15%;
}
.sk-line.w-30 {
  width: 30%;
  margin-bottom: 0;
}
.sk-line.w-50 {
  width: 50%;
}
.sk-line.w-60 {
  width: 60%;
}
.sk-line.w-75 {
  width: 75%;
}
.sk-line.w-90 {
  width: 90%;
}

.sk-block {
  height: 96px;
  border-radius: 12px;
  background: linear-gradient(90deg, #f0f0f0 25%, #e6e6e6 37%, #f0f0f0 63%);
  background-size: 800px 100%;
  animation: shimmer 1.4s infinite linear;
  margin-bottom: 16px;
}

@keyframes shimmer {
  0% {
    background-position: -400px 0;
  }
  100% {
    background-position: 400px 0;
  }
}

.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
}

.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.result-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.word-limit-tag {
  padding: 2px 8px;
  border-radius: 10px;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  font-size: 12px;
  font-weight: 500;
}

.streaming-indicator {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--ds-primary);
  font-weight: 500;
}

.streaming-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-primary);
  animation: streamPulse 1s infinite ease-in-out;
}

@keyframes streamPulse {
  0%,
  100% {
    opacity: 0.3;
    transform: scale(0.8);
  }
  50% {
    opacity: 1;
    transform: scale(1.2);
  }
}

.streaming-cursor::after {
  content: '▋';
  color: var(--ds-primary);
  animation: cursorBlink 0.8s infinite;
}

@keyframes cursorBlink {
  0%,
  50% {
    opacity: 1;
  }
  51%,
  100% {
    opacity: 0;
  }
}

.result-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.panel-empty {
  padding: 24px;
  text-align: center;
  font-size: 14px;
  color: var(--ds-text-tertiary);
}

.markdown-body {
  line-height: 1.85;
  color: var(--ds-text);
  word-break: break-word;
  font-size: 15px;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3) {
  margin: 16px 0 10px;
  font-weight: 600;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  padding-left: 24px;
  margin: 10px 0;
}

.markdown-body :deep(p) {
  margin: 10px 0;
}

.markdown-body :deep(img) {
  max-width: 100%;
  height: auto;
  border-radius: 8px;
}

.result-card {
  overflow: hidden;
  word-break: break-word;
}

.result-block {
  margin-top: 24px;
  padding-top: 24px;
  border-top: 1px solid var(--ds-border);
}

.block-label {
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-text-tertiary);
  margin-bottom: 12px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.script-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.script-content {
  font-size: 14px;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  line-height: 1.85;
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.result-tag {
  padding: 4px 12px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  background: var(--ds-bg-page);
  border-radius: 6px;
  border: 1px solid var(--ds-border);
}

.brand-search-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.brand-search-desc {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.brand-search-sources {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.brand-search-sources li {
  font-size: 13px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
}

.brand-search-sources a {
  color: var(--ds-primary-dark);
  text-decoration: none;
  word-break: break-all;
}

.brand-search-sources a:hover {
  text-decoration: underline;
}

.brand-search-site {
  margin-left: 8px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.3s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 768px) {
  .progress-stages {
    flex-wrap: wrap;
    gap: 12px;
    justify-content: flex-start;
  }
  .result-toolbar {
    flex-wrap: wrap;
    gap: 8px;
  }
  .skeleton-toolbar {
    flex-wrap: wrap;
    gap: 8px;
  }
  .form-row {
    flex-direction: column;
    gap: 0;
  }
}

@media (max-width: 640px) {
  .form-row {
    flex-direction: column;
    gap: 0;
  }
  .form-card {
    padding: 20px;
  }
  .section-title {
    font-size: 24px;
  }
}


.guide-overlay {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  z-index: 2999;
}
.guide-mask {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
}
.guide-tooltip {
  background: #fff;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.2);
  max-height: 70vh;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
}
.guide-tooltip-title {
  font-size: 16px;
  font-weight: 700;
  color: #303133;
  margin-bottom: 8px;
}
.guide-tooltip-desc {
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
  margin-bottom: 16px;
}
.guide-tooltip-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
}
.guide-footer-left {
  display: flex;
  align-items: center;
  gap: 12px;
}
.guide-skip-btn {
  font-size: 12px;
  color: #909399;
  cursor: pointer;
  transition: color 0.2s;
}
.guide-skip-btn:hover {
  color: #606266;
}
.guide-step-indicator {
  font-size: 12px;
  color: #909399;
}
.guide-complete {
  position: fixed;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  background: #fff;
  border-radius: 16px;
  padding: 32px 40px;
  text-align: center;
  z-index: 3001;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.2);
}
.guide-complete-icon {
  font-size: 48px;
  margin-bottom: 12px;
}
.guide-complete-text {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 20px;
}

.draft-action-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  gap: 12px;
  flex-wrap: wrap;
}
.autosave-status {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.autosave-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  opacity: 0.85;
}
.save-draft-btn {
  height: 40px;
  padding: 0 22px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 10px !important;
  border: 1px solid var(--ds-border) !important;
  color: var(--ds-text-secondary) !important;
  background: #fff !important;
  transition: var(--ds-transition);
}
.save-draft-btn:hover {
  border-color: var(--ds-primary) !important;
  color: var(--ds-primary) !important;
  background: rgba(77, 107, 254, 0.04) !important;
}
.batch-entry-btn {
  margin-left: 8px;
}
.batch-label {
  font-size: 13px;
  color: #606266;
  margin-bottom: 10px;
}
.batch-check-group {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 18px;
}
.batch-platform-check {
  margin-right: 0;
}
.batch-platform-desc {
  margin-left: 4px;
  color: #909399;
  font-size: 12px;
}
.batch-result {
  margin-top: 16px;
  max-height: 420px;
  overflow-y: auto;
}
.batch-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 13px;
  color: #606266;
  margin-bottom: 10px;
}
.batch-result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.batch-item-actions {
  display: flex;
  align-items: center;
  gap: 2px;
  padding-right: 8px;
}
.batch-estimate {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 14px;
  padding: 10px 14px;
  background: rgba(77, 107, 254, 0.05);
  border: 1px solid rgba(77, 107, 254, 0.16);
  border-radius: 10px;
  font-size: 13px;
  color: var(--ds-text-secondary);
}
.batch-estimate-text strong {
  color: var(--ds-primary);
  font-size: 15px;
}
.batch-insufficient {
  font-size: 12px;
  color: #f5576c;
  display: inline-flex;
  align-items: center;
  gap: 2px;
}
.batch-result-item {
  margin-bottom: 12px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  overflow: hidden;
}
.batch-result-platform {
  padding: 6px 12px;
  font-size: 13px;
  font-weight: 600;
}
.batch-result-platform.success {
  background: #f0f9eb;
  color: #67c23a;
}
.batch-result-platform.fail {
  background: #fef0f0;
  color: #f56c6c;
}
.batch-result-content {
  margin: 0;
  padding: 10px 12px;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 13px;
  color: #303133;
  background: #fafafa;
}
.batch-result-error {
  padding: 8px 12px;
  font-size: 12px;
  color: #f56c6c;
}
</style>
