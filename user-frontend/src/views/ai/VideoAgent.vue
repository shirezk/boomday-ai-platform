<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Loading } from '@element-plus/icons-vue'
import { getVideoModels, getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { validateImageFile, readCompressedImage } from '../../composables/useEcommerceTask'
import { useAuthStore } from '../../store/auth'
import { downloadUrl } from '../../utils/download'
import {
  createVideoProject,
  listVideoProjects,
  getVideoProject,
  updateVideoProject,
  generateProjectScript,
  saveProjectShots,
  generateProjectShotImage,
  generateProjectShotVideo,
  retryProjectShotVideo,
  getVideoProjectStatus,
  composeVideoProject,
  uploadProductImage
} from '../../api/video'

const route = useRoute()
const router = useRouter()
const { requireFeature } = useFeaturePermission()
const authStore = useAuthStore()

const step = ref(0)
const projectId = ref(route.query.projectId ? Number(route.query.projectId) : null)
const project = ref(null)
const points = ref(null)
const saving = ref(false)
const analyzing = ref(false)
const composing = ref(false)
const scriptProgress = ref(0)
const scriptElapsed = ref(0)
const batchImage = ref(false)
const batchVideo = ref(false)
const busyImage = reactive({})
const busyVideo = reactive({})
const recentProjects = ref([])
const productUploading = ref(false)

const videoModels = ref([])
const llmModels = ref([])
const imageModels = ref([])
const costs = reactive({ script: 5, image: 5, video: 30, compose: 15 })

const form = reactive({
  topic: '',
  title: '',
  videoModelId: null,
  imageModelId: null,
  imageModelCode: '',
  llmModelCode: '',
  totalDuration: 20,
  aspectRatio: '9:16',
  style: '种草测评',
  platform: '抖音',
  quality: '',
  fps: null,
  size: '',
  withAudio: false,
  narration: true,
  subtitles: true,
  bgm: 'off',
  transition: 'fade',
  consistency: 'chain',
  productName: '',
  productSellingPoints: '',
  productDescription: '',
  productImages: []
})

const durationOptions = [
  { label: '15 秒（约 3 镜）', value: 15 },
  { label: '20 秒（约 4 镜）', value: 20 },
  { label: '30 秒（约 6 镜）', value: 30 },
  { label: '60 秒（约 10 镜）', value: 60 }
]
const aspectOptions = [
  { label: '9:16 竖屏', value: '9:16' },
  { label: '16:9 横屏', value: '16:9' },
  { label: '1:1 方形', value: '1:1' }
]
const styleOptions = ['种草测评', '剧情反转', '教程干货', '品牌宣传', '探店 vlog']
const platformOptions = ['抖音', '视频号', '小红书', '快手', '通用']
const bgmOptions = [
  { label: '无 BGM', value: 'off' },
  { label: '轻快', value: '轻快' },
  { label: '温暖', value: '温暖' },
  { label: '悬疑', value: '悬疑' },
  { label: '潮流', value: '潮流' }
]
const transitionOptions = [
  { label: '淡入淡出', value: 'fade' },
  { label: '硬切', value: 'none' }
]

const shots = computed(() => (project.value && project.value.shots) || [])
const currentVideoModel = computed(() => videoModels.value.find((m) => m.id === form.videoModelId))
const maxShotDuration = computed(() => (currentVideoModel.value?.videoDuration || 5))
const estimatedShots = computed(() => {
  const total = Number(form.totalDuration) || 20
  return Math.max(1, Math.ceil(total / Math.min(maxShotDuration.value, 10)))
})
const estimatedPoints = computed(
  () => costs.script + estimatedShots.value * (costs.image + costs.video) + costs.compose
)
const imageReadyCount = computed(() => shots.value.filter((s) => !!s.imageUrl).length)
const productFirstFrameCount = computed(
  () =>
    shots.value.filter(
      (s) => s.productFocus === 1 && s.productFirstFrame === 1 && form.productImages.length > 0
    ).length
)
const canStartVideo = computed(() =>
  shots.value.some(
    (s) => !!s.imageUrl || (s.productFocus === 1 && s.productFirstFrame === 1 && form.productImages.length)
  )
)
const videoReadyCount = computed(() => shots.value.filter((s) => s.status === 'VIDEO_READY').length)
const allVideosReady = computed(
  () => shots.value.length > 0 && videoReadyCount.value === shots.value.length
)
const isComposing = computed(() => project.value?.status === 'COMPOSING')
const canEditShotFields = computed(() =>
  ['SCRIPT_READY', 'FRAME_GENERATING', 'FRAMES_READY', 'PARTIAL_FAILED'].includes(project.value?.status)
)
const imageModelSupportsReference = computed(() => {
  const model = imageModels.value.find((m) => m.code === form.imageModelCode)
  return model?.provider === 'minimax_image'
})
const referenceCapableImageModel = computed(() =>
  imageModels.value.find((m) => m.provider === 'minimax_image')
)
const isProcessing = computed(() => {
  const status = project.value?.status
  return (
    status === 'SHOT_GENERATING' ||
    status === 'COMPOSING' ||
    shots.value.some((s) => s.status === 'VIDEO_QUEUED' || s.status === 'VIDEO_GENERATING')
  )
})
const stageText = computed(() => {
  const map = {
    PENDING: '排队中',
    PREPARE: '准备素材',
    NORMALIZE: '规范化分镜',
    CONCAT: '拼接镜头',
    SUBTITLE: '烧录字幕',
    AUDIO: '混音处理',
    EXPORT: '导出成片',
    DONE: '完成'
  }
  const job = project.value?.renderJob
  return job ? map[job.stage] || job.stage : ''
})

const isScriptGenerating = computed(
  () => analyzing.value || project.value?.status === 'SCRIPT_GENERATING'
)

const scriptStageHint = computed(() => {
  const hints = [
    '正在理解视频主题与目标人群…',
    '正在规划镜头节奏与叙事结构…',
    '正在撰写口播、字幕与画面提示词…',
    '即将完成，正在校验分镜时长与商品信息…'
  ]
  return hints[Math.min(hints.length - 1, Math.floor(scriptElapsed.value / 15))]
})

function mediaUrl(url) {
  if (!url) return ''
  if (url.startsWith('http')) return url
  if (url.startsWith('/files') && import.meta.env.DEV) {
    return 'http://localhost:8080' + url
  }
  return url
}

function statusText(status) {
  const map = {
    DRAFT: '草稿',
    SCRIPT_GENERATING: '生成脚本中',
    SCRIPT_READY: '分镜已就绪',
    FRAME_GENERATING: '生成关键帧中',
    FRAMES_READY: '关键帧已就绪',
    SHOT_GENERATING: '生成分镜视频中',
    SHOTS_READY: '分镜视频已就绪',
    COMPOSING: '合成中',
    SUCCESS: '已完成',
    PARTIAL_FAILED: '部分失败',
    FAILED: '失败',
    CANCELLED: '已取消',
    PENDING: '待生成',
    IMAGE_GENERATING: '关键帧生成中',
    IMAGE_READY: '关键帧已就绪',
    VIDEO_QUEUED: '视频排队中',
    VIDEO_GENERATING: '视频生成中',
    VIDEO_READY: '视频已完成'
  }
  return map[status] || status || '-'
}

function statusTagType(status) {
  if (status === 'SUCCESS' || status === 'SHOTS_READY' || status === 'VIDEO_READY') return 'success'
  if (status === 'FAILED' || status === 'PARTIAL_FAILED') return 'danger'
  if (status === 'COMPOSING' || status === 'SHOT_GENERATING' || status === 'VIDEO_GENERATING') return 'warning'
  return 'info'
}

function imageStatusText(shot) {
  if (shot.status === 'IMAGE_GENERATING') return '关键帧生成中…'
  if (shot.productFocus === 1 && shot.productFirstFrame === 1) return '首帧使用商品图，无需关键帧'
  return '还没有关键帧'
}

function videoStatusText(shot) {
  if (shot.status === 'VIDEO_QUEUED') return '视频排队中…'
  if (shot.status === 'VIDEO_GENERATING') return '视频生成中…'
  if (shot.status === 'FAILED') return shot.errorMsg || '生成失败，可重试'
  return '还没有分镜视频'
}

function restoreStep(status) {
  if (!status) return 0
  if (['COMPOSING', 'SUCCESS'].includes(status)) return 3
  if (['FRAME_GENERATING', 'FRAMES_READY', 'SHOT_GENERATING', 'SHOTS_READY', 'PARTIAL_FAILED'].includes(status)) return 2
  if (status === 'SCRIPT_READY') return 1
  return 0
}

function syncForm(data) {
  const config = data.config || {}
  form.title = data.title || ''
  form.topic = data.topic || form.topic
  form.videoModelId = data.videoModelId || form.videoModelId
  form.imageModelId = data.imageModelId || null
  form.imageModelCode = config.imageModelCode || form.imageModelCode
  form.llmModelCode = data.llmModelCode || form.llmModelCode
  form.totalDuration = data.totalDuration || form.totalDuration
  form.aspectRatio = data.aspectRatio || form.aspectRatio
  if (config.quality) form.quality = config.quality
  if (config.fps) form.fps = config.fps
  if (config.size) form.size = config.size
  if (config.withAudio !== undefined) form.withAudio = !!config.withAudio
  if (config.subtitles !== undefined) form.subtitles = config.subtitles !== false
  if (config.bgm) form.bgm = config.bgm
  if (config.transition) form.transition = config.transition
  if (config.consistency) form.consistency = config.consistency
  if (config.style) form.style = config.style
  if (config.platform) form.platform = config.platform
  form.narration = config.narration !== false
  form.productName = data.productName || ''
  form.productSellingPoints = data.productSellingPoints || ''
  form.productDescription = data.productDescription || ''
  form.productImages = Array.isArray(data.productImages) ? [...data.productImages] : []
}

function applyProject(data, syncStep = false) {
  project.value = data
  if (data.points !== undefined && data.points !== null) points.value = data.points
  if (data.topic) form.topic = data.topic
  syncForm(data)
  if (syncStep) step.value = restoreStep(data.status)
  if (isProcessing.value) ensurePolling()
}

async function loadProject(id, syncStep = true) {
  const data = await getVideoProject(id)
  projectId.value = id
  applyProject(data, syncStep)
  // 刷新/切换项目时若脚本仍在后台生成，继续展示进度并轮询
  if (data.status === 'SCRIPT_GENERATING') {
    startScriptProgress()
    ensureScriptPolling()
  }
  if (String(route.query.projectId || '') !== String(id)) {
    router.replace({ query: { ...route.query, projectId: id } })
  }
  return data
}

async function loadModelsAndCosts() {
  try {
    const [videoRes, llmRes, imageRes] = await Promise.all([
      getVideoModels(),
      getLlmModels(),
      getImageModels()
    ])
    videoModels.value = (videoRes || []).map((m) => ({ ...m }))
    llmModels.value = (llmRes || []).map((m) => ({ ...m }))
    imageModels.value = (imageRes || []).filter((m) =>
      ['minimax_image', 'zhipu_video'].includes(m.provider)
    )
    if (!form.videoModelId && videoModels.value.length) {
      form.videoModelId = videoModels.value[0].id
    }
    if (!form.llmModelCode && llmModels.value.length) {
      form.llmModelCode = llmModels.value[0].code
    }
    if (!form.imageModelCode && imageModels.value.length) {
      // 默认优先支持商品参考图的模型，避免上传商品图后关键帧随机生成
      const preferred =
        imageModels.value.find((m) => m.provider === 'minimax_image') || imageModels.value[0]
      form.imageModelCode = preferred.code
    }
  } catch (e) {
    // 模型加载失败时保留空态，页面仍可展示错误提示
  }
  try {
    points.value = await getPoints()
  } catch (e) {}

  const loadCost = async (code, key, fallback) => {
    try {
      const res = await estimatePointsByFeature(code)
      costs[key] = res && res.cost ? res.cost : fallback
    } catch (e) {
      costs[key] = fallback
    }
  }
  await Promise.all([
    loadCost('video:script', 'script', 5),
    loadCost('image:generate', 'image', 5),
    loadCost('video:agent', 'video', 30),
    loadCost('video:compose', 'compose', 15)
  ])
}

async function loadRecent() {
  try {
    recentProjects.value = await listVideoProjects()
  } catch (e) {
    recentProjects.value = []
  }
}

function syncModelDefaults() {
  const model = currentVideoModel.value
  if (!model) return
  if (model.videoAspectRatio) form.aspectRatio = form.aspectRatio || model.videoAspectRatio
  form.quality = model.videoQualityDefault || ''
  form.fps = model.videoFpsDefault || null
  form.size = model.videoSizeDefault || ''
  form.withAudio = model.videoAudioDefault === 1
}

function payload() {
  return {
    title: form.title,
    topic: form.topic.trim(),
    videoModelId: form.videoModelId,
    imageModelId: form.imageModelId,
    imageModelCode: form.imageModelCode,
    llmModelCode: form.llmModelCode,
    totalDuration: form.totalDuration,
    aspectRatio: form.aspectRatio,
    quality: form.quality,
    fps: form.fps,
    size: form.size,
    withAudio: form.withAudio,
    subtitles: form.subtitles,
    bgm: form.bgm,
    transition: form.transition,
    consistency: form.consistency,
    style: form.style,
    platform: form.platform,
    narration: form.narration,
    productName: form.productName.trim(),
    productSellingPoints: form.productSellingPoints.trim(),
    productDescription: form.productDescription.trim(),
    productImages: [...form.productImages]
  }
}

async function handleProductImageChange(uploadFile) {
  if (isScriptGenerating.value) return
  const file = uploadFile?.raw
  if (!file) return
  if (form.productImages.length >= 3) {
    ElMessage.warning('商品图最多上传 3 张')
    return
  }
  const error = validateImageFile(file, 10)
  if (error) {
    ElMessage.warning(error)
    return
  }
  productUploading.value = true
  try {
    const dataUrl = await readCompressedImage(file, 1600, 0.82)
    const res = await uploadProductImage(dataUrl)
    if (!res?.url) {
      ElMessage.error('商品图上传失败，请重试')
      return
    }
    form.productImages.push(res.url)
    let switched = false
    if (!imageModelSupportsReference.value && referenceCapableImageModel.value) {
      form.imageModelCode = referenceCapableImageModel.value.code
      switched = true
    }
    if (projectId.value) await saveProductDraft(true)
    ElMessage.success(
      switched ? '商品图已上传，已切换为支持商品参考图的图片模型' : '商品图已上传'
    )
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '商品图上传失败')
    }
  } finally {
    productUploading.value = false
  }
}

function removeProductImage(index) {
  if (isScriptGenerating.value) return
  form.productImages.splice(index, 1)
  if (projectId.value) saveProductDraft(true)
}

function setPrimaryProductImage(index) {
  if (isScriptGenerating.value || index <= 0) return
  const [image] = form.productImages.splice(index, 1)
  form.productImages.unshift(image)
  if (projectId.value) saveProductDraft(true)
}

async function saveProductDraft(silent = false) {
  if (!projectId.value) return
  try {
    const data = await updateVideoProject(projectId.value, payload())
    applyProject(data)
  } catch (e) {
    if (!silent) ElMessage.error(e?.message || '商品信息保存失败')
  }
}

async function saveDraft(silent = false) {
  if (!form.topic.trim()) {
    ElMessage.warning('请先填写视频主题')
    return null
  }
  saving.value = true
  try {
    let data
    if (!projectId.value) {
      data = await createVideoProject(payload())
    } else {
      data = await updateVideoProject(projectId.value, payload())
    }
    projectId.value = data.id
    applyProject(data)
    router.replace({ query: { ...route.query, projectId: data.id } })
    if (!silent) ElMessage.success('草稿已保存')
    return data
  } finally {
    saving.value = false
  }
}

async function handleGenerateScript() {
  // 脚本生成按 video:script 计费与授权，视频生成/合成才使用 video:agent
  if (!requireFeature('video:script')) return
  if (isScriptGenerating.value) {
    ElMessage.warning('分镜脚本正在生成中，请稍候')
    return
  }
  if (!form.topic.trim()) {
    ElMessage.warning('请先填写视频主题')
    return
  }
  if (!form.videoModelId) {
    ElMessage.warning('请选择视频模型')
    return
  }
  if (!form.llmModelCode) {
    ElMessage.warning('请选择分镜脚本模型')
    return
  }
  if (!form.imageModelCode) {
    ElMessage.warning('请选择关键帧图片模型')
    return
  }
  if (productUploading.value) {
    ElMessage.warning('商品图上传中，请稍候再生成')
    return
  }
  if (project.value && shots.value.length > 0) {
    const hasFrames = shots.value.some((s) => s.imageUrl || s.videoUrl)
    try {
      await ElMessageBox.confirm(
        hasFrames
          ? '重新生成会覆盖当前分镜，已生成的关键帧/视频也会清空，是否继续？'
          : '重新生成会覆盖当前分镜编辑内容，是否继续？',
        '提示',
        { type: 'warning' }
      )
    } catch (e) {
      return
    }
  }
  // 重新生成时切回基础配置，集中展示生成进度
  step.value = 0
  startScriptProgress()
  try {
    const saved = await saveDraft(true)
    if (!saved) {
      finishScriptProgress()
      return
    }
    const data = await generateProjectScript(projectId.value, payload())
    applyProject(data)
    if (data.status === 'SCRIPT_READY' && !data.errorMsg) {
      scriptProgress.value = 100
      step.value = 1
      ElMessage.success('分镜脚本已生成，可逐条编辑')
      finishScriptProgress()
      loadRecent()
      return
    }
    if (data.errorMsg) {
      finishScriptProgress()
      ElMessage.error(data.errorMsg)
      if ((data.shots || []).length > 0) step.value = 1
      return
    }
    ensureScriptPolling()
    ElMessage.info('已开始生成分镜脚本，完成后会自动进入分镜页面')
  } catch (e) {
    finishScriptProgress()
    ElMessage.error(e?.message || '分镜脚本生成失败')
    if (projectId.value) {
      try {
        const fresh = await getVideoProject(projectId.value)
        applyProject(fresh)
        if ((fresh.shots || []).length > 0) step.value = 1
      } catch (ignore) {}
    }
  }
}

function narrationOver(shot) {
  const limit = Math.max(1, Number(shot.duration) || 5) * 4
  return (shot.narration || '').length > limit
}

function shotsPayload() {
  return shots.value.map((s, index) => ({
    id: s.id,
    duration: s.duration,
    scene: s.scene,
    lighting: s.lighting,
    characters: s.characters,
    objects: s.objects,
    productDetail: s.productDetail || '',
    productFocus: s.productFocus === 1 || s.productFocus === true,
    productRefImage: s.productRefImage || '',
    productFirstFrame: s.productFirstFrame === 1 || s.productFirstFrame === true,
    background: s.background,
    action: s.action,
    narration: s.narration,
    subtitle: s.subtitle,
    imagePrompt: s.imagePrompt,
    imageTweakPrompt: s.imageTweakPrompt || '',
    videoTweakPrompt: s.videoTweakPrompt || '',
    shotNo: index + 1
  }))
}

async function handleSaveShots() {
  if (!projectId.value) return
  saving.value = true
  try {
    const data = await saveProjectShots(projectId.value, shotsPayload())
    applyProject(data)
    step.value = 2
    ElMessage.success('分镜已保存')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '分镜保存失败')
    }
  } finally {
    saving.value = false
  }
}

async function updateShotField(shot, patch) {
  Object.assign(shot, patch)
  if (!projectId.value || !canEditShotFields.value) return
  try {
    const data = await saveProjectShots(projectId.value, shotsPayload())
    applyProject(data)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '镜头设置保存失败')
    }
    await refreshFailedState()
  }
}

/** 保存镜头微调提示词，供后续重新生成关键帧/视频使用 */
function saveShotTweak(shot, field, value) {
  if (!projectId.value || !canEditShotFields.value) return
  updateShotField(shot, { [field]: value || '' })
}

/** 第 2 步切换商品出镜：开启时默认引用主图，关闭时同时关闭商品首帧 */
function toggleShotProductFocus(shot, value) {
  const focus = value === 1 || value === true
  shot.productFocus = focus ? 1 : 0
  if (!focus) {
    shot.productFirstFrame = 0
  } else if (!shot.productRefImage && form.productImages.length) {
    shot.productRefImage = form.productImages[0]
  }
}

/** 第 3 步切换商品图作首帧：开启时若未选参考图，默认回到主图 */
function toggleProductFirstFrame(shot, value) {
  const enabled = value === true || value === 1
  const patch = { productFirstFrame: enabled ? 1 : 0 }
  if (enabled && !shot.productRefImage && form.productImages.length) {
    patch.productRefImage = form.productImages[0]
  }
  updateShotField(shot, patch)
}

/**
 * 商品出镜镜头必须使用商品参考图：当前模型不支持参考图时自动切换到 MiniMax。
 */
async function ensureReferenceCapableImageModel() {
  if (imageModelSupportsReference.value) return true
  const target = referenceCapableImageModel.value
  if (!target) {
    ElMessage.warning(
      '当前关键帧模型不支持商品参考图，请在后台配置 MiniMax 图片模型，或开启「商品图作首帧」保证商品外观'
    )
    return false
  }
  form.imageModelCode = target.code
  if (projectId.value) {
    try {
      const data = await updateVideoProject(projectId.value, { imageModelCode: target.code })
      applyProject(data)
    } catch (e) {
      // 保存失败不阻塞本次生成，仍按 MiniMax 模型生图
    }
  }
  ElMessage.info(
    `已切换为 ${target.vendorName || target.provider} · ${target.name}，保持商品外观一致`
  )
  return true
}

async function generateImage(shot, silent = false) {
  if (!projectId.value) return
  if (shot.productFocus === 1 && form.productImages.length && !imageModelSupportsReference.value) {
    const ready = await ensureReferenceCapableImageModel()
    if (!ready) {
      throw new Error('当前关键帧模型不支持商品参考图')
    }
  }
  const id = shot.id
  busyImage[id] = true
  try {
    const data = await generateProjectShotImage(projectId.value, id, {
      imageModelCode: form.imageModelCode,
      aspectRatio: form.aspectRatio,
      tweakPrompt: (shot.imageTweakPrompt || '').trim()
    })
    applyProject(data)
    if (!silent) ElMessage.success(`镜头 ${shot.shotNo} 关键帧已生成`)
  } catch (e) {
    if (!silent) ElMessage.error(e?.message || '关键帧生成失败')
    await refreshFailedState()
    throw e
  } finally {
    busyImage[id] = false
  }
}

/**
 * 生成失败后刷新项目详情，让镜头状态与后端保存的失败原因及时展示。
 */
async function refreshFailedState() {
  if (!projectId.value) return
  try {
    applyProject(await getVideoProject(projectId.value))
  } catch (ignore) {}
}

async function generateVideo(shot, silent = false) {
  if (!requireFeature('video:agent')) return
  if (!projectId.value) return
  const id = shot.id
  busyVideo[id] = true
  try {
    const data = await generateProjectShotVideo(projectId.value, id, {
      quality: form.quality,
      fps: form.fps,
      size: form.size,
      withAudio: form.withAudio,
      aspectRatio: form.aspectRatio,
      tweakPrompt: (shot.videoTweakPrompt || '').trim()
    })
    applyProject(data)
    ensurePolling()
    if (!silent) ElMessage.success(`镜头 ${shot.shotNo} 已提交生成，约 1–3 分钟`)
  } catch (e) {
    if (!silent) ElMessage.error(e?.message || '视频提交失败')
    await refreshFailedState()
    throw e
  } finally {
    busyVideo[id] = false
  }
}

async function retryVideo(shot) {
  if (!projectId.value) return
  const id = shot.id
  busyVideo[id] = true
  try {
    const data = await retryProjectShotVideo(projectId.value, id, {
      tweakPrompt: (shot.videoTweakPrompt || '').trim()
    })
    applyProject(data)
    ensurePolling()
    ElMessage.success('已重新提交生成')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '重试失败')
    }
    await refreshFailedState()
  } finally {
    busyVideo[id] = false
  }
}

async function handleVideoModelChange(id) {
  syncModelDefaults()
  const model = videoModels.value.find((m) => m.id === id)
  const label = model ? `${model.vendorName || model.provider} · ${model.name}` : ''
  if (projectId.value) {
    try {
      const data = await updateVideoProject(projectId.value, {
        videoModelId: id,
        quality: form.quality,
        fps: form.fps,
        size: form.size,
        withAudio: form.withAudio
      })
      applyProject(data)
    } catch (e) {
      // request.js 已统一提示，避免重复弹错
      if (!e || !e.__notified) {
        ElMessage.error(e?.message || '视频模型切换失败')
      }
      return
    }
  }
  const limit = Number(model?.videoDuration) || 0
  const over = limit > 0 ? shots.value.filter((s) => (Number(s.duration) || 0) > limit).length : 0
  if (over > 0) {
    ElMessage.warning(`已切换为 ${label}，${over} 个镜头超过单镜 ${limit}s，提交时会按模型支持时长生成`)
  } else {
    ElMessage.success(`视频模型已切换为 ${label}`)
  }
}

async function handleImageModelChange(code) {
  const model = imageModels.value.find((m) => m.code === code)
  const label = model ? `${model.vendorName || model.provider} · ${model.name}` : code
  if (projectId.value) {
    try {
      const data = await updateVideoProject(projectId.value, { imageModelCode: code })
      applyProject(data)
    } catch (e) {
      // 切换失败不阻塞，单镜生成时仍会按当前选择传参
    }
  }
  if (form.productImages.length && model && model.provider !== 'minimax_image') {
    ElMessage.warning(
      `已切换到 ${label}，但该模型不支持商品参考图；商品出镜镜头生成时会自动改用 MiniMax 图片模型`
    )
    return
  }
  const failed = shots.value.filter((s) => !s.imageUrl && s.status === 'FAILED').length
  if (failed > 0) {
    ElMessage.info(`已切换到 ${label}，点击「一键生成全部关键帧」可重试 ${failed} 个失败镜头`)
  } else {
    ElMessage.success(`关键帧模型已切换为 ${label}`)
  }
}

async function handleBatchImages() {
  const ids = shots.value
    .filter((s) => !s.imageUrl && s.productFirstFrame !== 1)
    .map((s) => s.id)
  if (!ids.length) {
    ElMessage.info('没有需要生成关键帧的分镜')
    return
  }
  batchImage.value = true
  let done = 0
  let lastError = ''
  try {
    for (const id of ids) {
      const shot = shots.value.find((s) => s.id === id)
      if (!shot) continue
      try {
        await generateImage(shot, true)
        done++
      } catch (e) {
        lastError = e?.message || '关键帧生成失败'
        break
      }
    }
    if (done === ids.length) {
      ElMessage.success(`全部 ${done} 张关键帧已生成，人物形象保持一致`)
    } else if (done > 0) {
      ElMessage.warning(`已生成 ${done} 张，后续失败：${lastError}；可切换图片模型后重试`)
    } else if (lastError) {
      ElMessage.error(`${lastError}；可在上方切换其他图片模型后重试`)
    }
  } finally {
    batchImage.value = false
  }
}

async function handleBatchVideos() {
  if (!requireFeature('video:agent')) return
  const targets = shots.value.filter(
    (s) =>
      (s.imageUrl ||
        (s.productFocus === 1 && s.productFirstFrame === 1 && form.productImages.length > 0)) &&
      s.status !== 'VIDEO_READY' &&
      s.status !== 'VIDEO_QUEUED' &&
      s.status !== 'VIDEO_GENERATING'
  )
  if (!targets.length) {
    ElMessage.info('没有待生成的分镜视频')
    return
  }
  batchVideo.value = true
  let done = 0
  let lastError = ''
  try {
    for (const target of targets) {
      const shot = shots.value.find((s) => s.id === target.id)
      if (!shot) continue
      try {
        await generateVideo(shot, true)
        done++
      } catch (e) {
        lastError = e?.message || '视频提交失败'
        break
      }
    }
    if (lastError) {
      ElMessage.warning(`已提交 ${done} 个分镜视频，其余失败：${lastError}`)
    } else if (done > 0) {
      ElMessage.success(`已提交 ${done} 个分镜视频，生成完成后可合成`)
    }
  } finally {
    batchVideo.value = false
  }
}

async function handleTrialFirstShot() {
  const shot = shots.value[0]
  if (!shot) return
  try {
    if (
      !shot.imageUrl &&
      !(shot.productFocus === 1 && shot.productFirstFrame === 1)
    ) {
      await generateImage(shot, true)
    }
    const fresh = shots.value.find((s) => s.id === shot.id)
    if (fresh) {
      await generateVideo(fresh, true)
      ElMessage.success('第 1 镜已试拍，满意后再批量生成其余镜头')
    }
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '试拍失败')
    }
  }
}

async function handleCompose() {
  if (!projectId.value) return
  if (!allVideosReady.value) {
    ElMessage.warning('请先完成全部分镜视频')
    return
  }
  composing.value = true
  try {
    const data = await composeVideoProject(projectId.value, {
      bgm: form.bgm,
      transition: form.transition,
      subtitles: form.subtitles
    })
    applyProject(data)
    step.value = 3
    ensurePolling()
    ElMessage.success('已开始合成，可在本页查看进度')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '合成失败')
    }
  } finally {
    composing.value = false
  }
}

async function copyShare() {
  if (!project.value?.finalVideoUrl) return
  const url = project.value.finalVideoUrl.startsWith('http')
    ? project.value.finalVideoUrl
    : window.location.origin + project.value.finalVideoUrl
  try {
    await navigator.clipboard.writeText(url)
    ElMessage.success('分享链接已复制')
  } catch (e) {
    ElMessage.info(url)
  }
}

// 真正落盘下载成片，而不是新窗口打开
async function downloadFinalVideo() {
  if (!project.value?.finalVideoUrl) {
    ElMessage.warning('暂无可下载的成片')
    return
  }
  await downloadUrl(
    mediaUrl(project.value.finalVideoUrl),
    `${form.productName || '短视频'}-成片.mp4`
  )
}

async function openProject(item) {
  stopPolling()
  finishScriptProgress()
  try {
    await loadProject(item.id)
    if (project.value?.status === 'SUCCESS') {
      step.value = 3
    }
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '项目加载失败')
    }
  }
}

function startNewProject() {
  stopPolling()
  finishScriptProgress()
  projectId.value = null
  project.value = null
  step.value = 0
  form.topic = ''
  form.title = ''
  form.productName = ''
  form.productSellingPoints = ''
  form.productDescription = ''
  form.productImages = []
  router.replace({ query: {} })
}

/* ---------------- 分镜脚本生成进度 ---------------- */
let scriptTimer = null
let scriptProgressTimer = null

function startScriptProgress() {
  stopScriptTimers()
  analyzing.value = true
  scriptElapsed.value = 0
  scriptProgress.value = Math.max(scriptProgress.value, 8)
  scriptProgressTimer = setInterval(() => {
    scriptElapsed.value += 1
    if (scriptProgress.value < 90) {
      scriptProgress.value = Math.min(
        90,
        scriptProgress.value + (scriptProgress.value < 60 ? 2 : 1)
      )
    }
  }, 1000)
}

function stopScriptTimers() {
  if (scriptTimer) {
    clearInterval(scriptTimer)
    scriptTimer = null
  }
  if (scriptProgressTimer) {
    clearInterval(scriptProgressTimer)
    scriptProgressTimer = null
  }
}

function finishScriptProgress() {
  stopScriptTimers()
  analyzing.value = false
  scriptProgress.value = 0
  scriptElapsed.value = 0
}

function ensureScriptPolling() {
  if (scriptTimer) return
  scriptTimer = setInterval(pollScriptStatus, 2500)
}

async function pollScriptStatus() {
  if (!projectId.value) {
    stopScriptTimers()
    analyzing.value = false
    return
  }
  try {
    const data = await getVideoProjectStatus(projectId.value)
    if (data.status === 'SCRIPT_GENERATING') return
    if (data.status === 'SCRIPT_READY' && !data.errorMsg) {
      scriptProgress.value = 100
      await finishScriptReady()
      return
    }
    finishScriptProgress()
    ElMessage.error(data.errorMsg || '分镜脚本生成失败，请重试')
    try {
      const fresh = await getVideoProject(projectId.value)
      applyProject(fresh)
      if ((fresh.shots || []).length > 0) step.value = 1
    } catch (ignore) {}
  } catch (e) {
    // 单次轮询失败不打断，等待下一次轮询
  }
}

async function finishScriptReady() {
  try {
    await loadProject(projectId.value, false)
    if (isProcessing.value) ensurePolling()
    step.value = 1
    ElMessage.success('分镜脚本已生成，可逐条编辑')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '分镜脚本加载失败')
    }
  } finally {
    finishScriptProgress()
    loadRecent()
  }
}

/* ---------------- 轮询 ---------------- */
let timer = null
// 网络抖动时允许有限重试，连续失败后展示错误态与后续入口
const pollFailures = ref(0)
const pollError = ref('')

function ensurePolling() {
  if (timer) return
  timer = setInterval(pollStatus, 3000)
}

function stopPolling() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

const refreshStatus = async () => {
  if (!projectId.value) return
  pollError.value = ''
  pollFailures.value = 0
  await pollStatus()
}

async function pollStatus() {
  if (!projectId.value) {
    stopPolling()
    return
  }
  try {
    const data = await getVideoProjectStatus(projectId.value)
    pollFailures.value = 0
    pollError.value = ''
    mergeStatus(data)
    if (!needsPoll(data)) {
      stopPolling()
      if (data.status === 'SUCCESS') {
        try {
          applyProject(await getVideoProject(projectId.value))
        } catch (e) {}
      } else if (data.status === 'PARTIAL_FAILED') {
        ElMessage.warning(data.errorMsg || '部分镜头生成失败，可单镜重试')
      } else if (data.status === 'SHOTS_READY' && data.errorMsg) {
        ElMessage.error(data.errorMsg)
      } else if (data.status === 'SHOTS_READY') {
        ElMessage.success('全部分镜视频已完成，可以合成成片了')
      }
    }
  } catch (e) {
    pollFailures.value += 1
    if (pollFailures.value < 3) {
      // 网络抖动：保持轮询，最多连续失败 3 次
      return
    }
    stopPolling()
    pollError.value = '任务状态查询连续失败，请检查网络后重试'
  }
}

function needsPoll(data) {
  if (!data) return false
  if (['SHOT_GENERATING', 'COMPOSING', 'FRAME_GENERATING'].includes(data.status)) return true
  return (data.shots || []).some(
    (s) => s.status === 'VIDEO_QUEUED' || s.status === 'VIDEO_GENERATING'
  )
}

function mergeStatus(data) {
  if (!project.value) return
  const previousStatus = project.value.status
  project.value.status = data.status
  project.value.progress = data.progress
  project.value.errorMsg = data.errorMsg
  if (data.finalVideoUrl) project.value.finalVideoUrl = data.finalVideoUrl
  if (data.coverUrl) project.value.coverUrl = data.coverUrl
  if (data.points !== undefined && data.points !== null) points.value = data.points
  if (data.renderJob) project.value.renderJob = data.renderJob
  const map = new Map((data.shots || []).map((s) => [s.id, s]))
  for (const shot of project.value.shots || []) {
    const state = map.get(shot.id)
    if (state) {
      shot.status = state.status
      shot.imageUrl = state.imageUrl
      shot.videoUrl = state.videoUrl
      shot.errorMsg = state.errorMsg
    }
  }
  if (previousStatus !== data.status && data.status === 'SUCCESS') {
    ElMessage.success('成片已合成完成')
  }
}

onMounted(async () => {
  if (!authStore.isLoggedIn) {
    return
  }
  await loadModelsAndCosts()
  syncModelDefaults()
  await loadRecent()
  if (projectId.value) {
    try {
      await loadProject(projectId.value)
      if (isProcessing.value) ensurePolling()
    } catch (e) {
      // request.js 已统一提示，避免重复弹错
      if (!e || !e.__notified) {
        ElMessage.error(e?.message || '项目加载失败')
      }
    }
  }
})

onBeforeUnmount(() => {
  stopPolling()
  stopScriptTimers()
})

useTemplatePrefill(form)
</script>

<template>
  <div class="studio-page">
    <div class="studio-inner">
      <header class="studio-header">
        <div class="studio-title-wrap">
          <h1 class="studio-title">AI短视频工作室</h1>
          <p class="studio-subtitle">
            四步完成 15–60 秒成片：分镜脚本 → 关键帧 → 首帧图生视频 → 自动剪辑
          </p>
        </div>
        <div class="studio-header-right">
          <div class="points-pill">
            <span class="points-label">积分余额</span>
            <span class="points-value">{{ points ?? '-' }}</span>
          </div>
          <el-tag v-if="project" :type="statusTagType(project.status)" effect="light">
            {{ statusText(project.status) }}
          </el-tag>
        </div>
      </header>

      <el-steps :active="step" align-center finish-status="success" class="studio-steps">
        <el-step title="基础配置" />
        <el-step title="分镜脚本" />
        <el-step title="关键帧与视频" />
        <el-step title="合成成片" />
      </el-steps>

      <el-alert
        v-if="pollError"
        class="poll-error"
        type="error"
        show-icon
        :closable="false"
        :title="pollError"
      >
        <div class="poll-error-actions">
          <el-button size="small" @click="refreshStatus">刷新状态</el-button>
          <el-button size="small" type="primary" plain @click="router.push('/history')"
            >去任务历史</el-button
          >
        </div>
      </el-alert>

      <div v-if="!authStore.isLoggedIn" class="login-tip">
        <span>登录后即可创建项目、保存进度，并使用积分生成成片</span>
        <el-button type="primary" size="small" @click="authStore.openAuthModal('login')">
          立即登录
        </el-button>
      </div>

      <!-- 第 1 步：基础配置 -->
      <section v-show="step === 0" class="studio-panel">
        <div class="panel-head">
          <div>
            <h2>1. 基础配置</h2>
            <p>先确定主题与模型，脚本和画面会按配置生成</p>
          </div>
          <el-button v-if="projectId" text @click="startNewProject">新建项目</el-button>
        </div>

        <el-form
          label-position="top"
          class="config-form"
          :disabled="isScriptGenerating"
        >
          <el-form-item label="视频主题" required>
            <el-input
              v-model="form.topic"
              type="textarea"
              :rows="3"
              maxlength="200"
              show-word-limit
              placeholder="例如：夏天油皮女生的 3 步防晒攻略，真实测评某防晒霜"
            />
            <div class="topic-chips">
              <el-check-tag
                v-for="chip in [
                  '油皮夏日防晒实测',
                  '3 步搞定通勤妆',
                  '平价蓝牙耳机开箱',
                  '周末城市探店 vlog'
                ]"
                :key="chip"
                @change="form.topic = chip"
              >
                {{ chip }}
              </el-check-tag>
            </div>
          </el-form-item>

          <div class="product-card">
            <div class="product-head">
              <div>
                <h3>商品信息（可选）</h3>
                <p>上传商品后，分镜会围绕商品卖点、细节和使用场景生成；不填则按普通主题生成</p>
              </div>
              <el-tag v-if="form.productImages.length" size="small" effect="plain">
                已上传 {{ form.productImages.length }}/3
              </el-tag>
            </div>
            <div class="product-grid">
              <el-form-item label="商品名称">
                <el-input v-model="form.productName" maxlength="60" placeholder="例如：XX 防晒霜" />
              </el-form-item>
              <el-form-item label="商品外观（颜色/材质/包装）">
                <el-input
                  v-model="form.productDescription"
                  maxlength="300"
                  placeholder="例如：白色磨砂瓶身，金色泵头，正面印有品牌 LOGO"
                />
              </el-form-item>
            </div>
            <el-form-item label="核心卖点（每行一条，最多 5 条）">
              <el-input
                v-model="form.productSellingPoints"
                type="textarea"
                :rows="3"
                maxlength="500"
                show-word-limit
                placeholder="轻薄不油腻&#10;SPF50+ 持久防晒&#10;敏感肌可用"
              />
            </el-form-item>
            <el-form-item label="商品图（最多 3 张，第一张为主图）">
              <div class="product-image-list">
                <div v-for="(img, index) in form.productImages" :key="img" class="product-image-item">
                  <img :src="mediaUrl(img)" alt="商品图" />
                  <span v-if="index === 0" class="primary-badge">主图</span>
                  <button
                    v-else
                    type="button"
                    class="primary-set"
                    @click="setPrimaryProductImage(index)"
                  >
                    设为主图
                  </button>
                  <button type="button" class="product-remove" @click="removeProductImage(index)">
                    ×
                  </button>
                </div>
                <el-upload
                  v-if="form.productImages.length < 3"
                  class="product-uploader"
                  :auto-upload="false"
                  :show-file-list="false"
                  accept="image/jpeg,image/jpg,image/png,image/webp"
                  :disabled="productUploading || isScriptGenerating"
                  @change="handleProductImageChange"
                >
                  <div class="product-upload">
                    <el-icon v-if="productUploading" class="is-loading"><Loading /></el-icon>
                    <span v-else>＋</span>
                    <small>{{ productUploading ? '上传中' : '上传商品图' }}</small>
                  </div>
                </el-upload>
              </div>
              <div class="product-tip">
                上传后自动保存；商品出镜镜头的关键帧会强制引用商品图，不支持参考图的模型会自动切换为 MiniMax 图片模型。
              </div>
            </el-form-item>
          </div>

          <div class="form-grid">
            <el-form-item label="成片时长">
              <el-select v-model="form.totalDuration" style="width: 100%">
                <el-option
                  v-for="opt in durationOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="画幅">
              <el-select v-model="form.aspectRatio" style="width: 100%">
                <el-option
                  v-for="opt in aspectOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="叙事风格">
              <el-select v-model="form.style" style="width: 100%">
                <el-option v-for="s in styleOptions" :key="s" :label="s" :value="s" />
              </el-select>
            </el-form-item>
            <el-form-item label="目标平台">
              <el-select v-model="form.platform" style="width: 100%">
                <el-option v-for="p in platformOptions" :key="p" :label="p" :value="p" />
              </el-select>
            </el-form-item>
          </div>

          <div class="model-grid">
            <el-form-item label="视频模型" required>
              <el-select v-model="form.videoModelId" style="width: 100%" @change="syncModelDefaults">
                <el-option
                  v-for="m in videoModels"
                  :key="m.id"
                  :label="`${m.vendorName || m.provider} · ${m.name}`"
                  :value="m.id"
                >
                  <div class="model-option">
                    <span>{{ m.vendorName || m.provider }} · {{ m.name }}</span>
                    <span class="model-tags">
                      单镜≤{{ m.videoDuration || '-' }}s
                      <template v-if="m.videoI2vSupported !== 0">首帧✓</template>
                      <template v-if="m.videoAudioSupported === 1">音效✓</template>
                    </span>
                  </div>
                </el-option>
              </el-select>
            </el-form-item>
            <el-form-item label="关键帧图片模型" required>
              <el-select v-model="form.imageModelCode" style="width: 100%">
                <el-option
                  v-for="m in imageModels"
                  :key="m.code"
                  :label="`${m.vendorName || m.provider} · ${m.name}`"
                  :value="m.code"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="分镜脚本模型" required>
              <el-select v-model="form.llmModelCode" style="width: 100%">
                <el-option
                  v-for="m in llmModels"
                  :key="m.code"
                  :label="m.name"
                  :value="m.code"
                />
              </el-select>
            </el-form-item>
          </div>

          <el-collapse class="advanced">
            <el-collapse-item title="高级设置（分辨率 / 音效 / 字幕 / BGM / 转场）" name="advanced">
              <div class="form-grid">
                <el-form-item label="分辨率">
                  <el-select v-model="form.size" style="width: 100%" clearable>
                    <el-option label="1080P 竖屏 (1080x1920)" value="1080x1920" />
                    <el-option label="1080P 横屏 (1920x1080)" value="1920x1080" />
                    <el-option label="720P 竖屏 (720x1280)" value="720x1280" />
                    <el-option label="720P 横屏 (1280x720)" value="1280x720" />
                    <el-option label="方形 (1024x1024)" value="1024x1024" />
                  </el-select>
                </el-form-item>
                <el-form-item label="帧率">
                  <el-select v-model="form.fps" style="width: 100%" clearable>
                    <el-option label="30 FPS" :value="30" />
                    <el-option label="60 FPS" :value="60" />
                  </el-select>
                </el-form-item>
                <el-form-item label="画质">
                  <el-select v-model="form.quality" style="width: 100%" clearable>
                    <el-option label="速度优先" value="speed" />
                    <el-option label="质量优先" value="quality" />
                  </el-select>
                </el-form-item>
                <el-form-item label="模型音效">
                  <el-switch v-model="form.withAudio" active-text="生成" inactive-text="关闭" />
                </el-form-item>
                <el-form-item label="字幕">
                  <el-switch v-model="form.subtitles" active-text="烧录" inactive-text="关闭" />
                </el-form-item>
                <el-form-item label="BGM">
                  <el-select v-model="form.bgm" style="width: 100%">
                    <el-option
                      v-for="b in bgmOptions"
                      :key="b.value"
                      :label="b.label"
                      :value="b.value"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="转场">
                  <el-select v-model="form.transition" style="width: 100%">
                    <el-option
                      v-for="t in transitionOptions"
                      :key="t.value"
                      :label="t.label"
                      :value="t.value"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="人物一致性">
                  <el-select v-model="form.consistency" style="width: 100%">
                    <el-option label="参考上一镜图片" value="chain" />
                    <el-option label="不参考" value="none" />
                  </el-select>
                </el-form-item>
              </div>
            </el-collapse-item>
          </el-collapse>
        </el-form>

        <div class="estimate-card">
          <div class="estimate-row">
            <span>预估镜头数</span>
            <strong>{{ estimatedShots }} 镜 × {{ Math.min(maxShotDuration, 10) }}s</strong>
          </div>
          <div class="estimate-row">
            <span>脚本 / 关键帧 / 视频 / 合成</span>
            <strong>{{ costs.script }} + {{ estimatedShots * costs.image }} + {{ estimatedShots * costs.video }} + {{ costs.compose }}</strong>
          </div>
          <div class="estimate-total">
            <span>预计消耗积分</span>
            <strong>{{ estimatedPoints }}</strong>
          </div>
        </div>

        <div class="primary-actions">
          <el-button :loading="saving" :disabled="isScriptGenerating" @click="saveDraft()">
            保存草稿
          </el-button>
          <el-button
            type="primary"
            size="large"
            :loading="analyzing"
            :disabled="isScriptGenerating"
            class="main-btn"
            @click="handleGenerateScript"
          >
            {{ analyzing ? 'AI 正在生成分镜…' : '生成分镜脚本' }}
          </el-button>
        </div>

        <div v-if="isScriptGenerating" class="script-progress-card">
          <div class="script-progress-head">
            <div class="script-progress-title">
              <el-icon class="is-loading"><Loading /></el-icon>
              <strong>AI 正在生成分镜脚本</strong>
            </div>
            <span class="script-progress-percent">{{ scriptProgress }}%</span>
          </div>
          <el-progress
            :percentage="scriptProgress"
            :show-text="false"
            :stroke-width="8"
            color="#4d6bfe"
          />
          <p class="script-progress-hint">{{ scriptStageHint }}</p>
          <p class="script-progress-tip">
            生成完成后会自动进入「分镜脚本」页面；中途离开也没关系，回来后会继续显示进度。
          </p>
        </div>

        <div v-if="recentProjects.length" class="recent-projects">
          <div class="recent-head">
            <h3>我的短视频项目</h3>
            <span>刷新/关闭页面后可从这里继续</span>
          </div>
          <div class="recent-list">
            <div
              v-for="item in recentProjects"
              :key="item.id"
              class="recent-card"
              @click="openProject(item)"
            >
              <div class="recent-cover">
                <img v-if="item.coverUrl" :src="mediaUrl(item.coverUrl)" alt="封面" />
                <span v-else>🎬</span>
              </div>
              <div class="recent-info">
                <div class="recent-title">{{ item.title || item.topic }}</div>
                <div class="recent-meta">
                  <el-tag size="small" :type="statusTagType(item.status)">
                    {{ statusText(item.status) }}
                  </el-tag>
                  <span>{{ item.totalDuration || 0 }}s</span>
                  <span>{{ item.progress || 0 }}%</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- 第 2 步：分镜脚本 -->
      <section v-show="step === 1" class="studio-panel">
        <div class="panel-head">
          <div>
            <h2>2. 分镜脚本</h2>
            <p>可逐条修改口播/字幕/画面提示词，满意后再生成画面</p>
          </div>
          <div class="panel-actions">
            <el-button @click="handleGenerateScript">重新生成</el-button>
            <el-button type="primary" :loading="saving" @click="handleSaveShots">保存并下一步</el-button>
          </div>
        </div>

        <div class="script-summary">
          <div class="summary-item">
            <span>标题</span><strong>{{ project?.title || '未命名脚本' }}</strong>
          </div>
          <div class="summary-item">
            <span>镜头</span><strong>{{ shots.length }} 个</strong>
          </div>
          <div class="summary-item">
            <span>总时长</span><strong>{{ project?.totalDuration || 0 }}s</strong>
          </div>
          <div class="summary-item">
            <span>风格</span><strong>{{ form.style }}</strong>
          </div>
        </div>

        <div v-if="project?.characterSetting" class="character-card">
          <div class="character-title">统一角色设定（保证多镜人物一致）</div>
          <div class="character-content">{{ project.characterSetting }}</div>
        </div>

        <div v-if="form.productName || form.productImages.length" class="character-card product-summary-card">
          <div class="character-title">
            商品参考
            <span v-if="form.productName">· {{ form.productName }}</span>
          </div>
          <div v-if="form.productImages.length" class="product-thumb-row">
            <img
              v-for="(img, index) in form.productImages"
              :key="img"
              :src="mediaUrl(img)"
              :class="{ primary: index === 0 }"
              alt="商品图"
            />
          </div>
          <div v-if="form.productSellingPoints" class="character-content product-selling">
            卖点：{{ form.productSellingPoints }}
          </div>
          <div v-if="form.productDescription" class="character-content">
            外观：{{ form.productDescription }}
          </div>
        </div>

        <div class="shot-edit-list">
          <div v-for="(shot, index) in shots" :key="shot.id" class="shot-edit-card">
            <div class="shot-edit-head">
              <span class="shot-index">镜头 {{ index + 1 }}</span>
              <div class="shot-duration">
                <el-input-number
                  v-model="shot.duration"
                  :min="1"
                  :max="maxShotDuration"
                  size="small"
                  controls-position="right"
                />
                <span>秒</span>
              </div>
              <el-tag v-if="shot.scene" size="small" effect="plain">{{ shot.scene }}</el-tag>
              <el-switch
                :model-value="shot.productFocus === 1"
                size="small"
                active-text="商品出镜"
                @change="(val) => toggleShotProductFocus(shot, val)"
              />
            </div>
            <el-form label-position="top" class="shot-form">
              <el-form-item v-if="shot.productFocus === 1" label="商品细节">
                <el-input
                  v-model="shot.productDetail"
                  maxlength="120"
                  placeholder="例如：按压泵头特写 / 瓶身磨砂质感"
                />
              </el-form-item>
              <el-form-item label="口播文案">
                <el-input v-model="shot.narration" type="textarea" :rows="2" maxlength="120" />
                <div class="char-count" :class="{ over: narrationOver(shot) }">
                  {{ (shot.narration || '').length }} 字 / 建议 ≤
                  {{ Math.max(1, shot.duration) * 4 }} 字
                </div>
              </el-form-item>
              <el-form-item label="字幕">
                <el-input v-model="shot.subtitle" maxlength="60" placeholder="留空则使用口播" />
              </el-form-item>
              <el-collapse>
                <el-collapse-item title="画面提示词（生图 / 生视频）" :name="`prompt-${shot.id}`">
                  <el-input v-model="shot.imagePrompt" type="textarea" :rows="4" />
                </el-collapse-item>
              </el-collapse>
            </el-form>
          </div>
        </div>

        <div class="primary-actions">
          <el-button @click="step = 0">上一步</el-button>
          <el-button type="primary" size="large" :loading="saving" @click="handleSaveShots">
            确认分镜，去生成关键帧
          </el-button>
        </div>
      </section>

      <!-- 第 3 步：关键帧与分镜视频 -->
      <section v-show="step === 2" class="studio-panel">
        <div class="panel-head">
          <div>
            <h2>3. 关键帧与分镜视频</h2>
            <p>先生成首帧图，再图生视频；每镜可单独重试，失败自动退积分</p>
          </div>
          <div class="panel-actions">
            <el-button @click="step = 1">返回改分镜</el-button>
          </div>
        </div>

        <div class="image-model-bar">
          <div class="bar-left">
            <span class="bar-label">视频模型</span>
            <el-select
              v-model="form.videoModelId"
              class="bar-select"
              :disabled="isProcessing"
              @change="handleVideoModelChange"
            >
              <el-option
                v-for="m in videoModels"
                :key="m.id"
                :label="`${m.vendorName || m.provider} · ${m.name}`"
                :value="m.id"
              >
                <div class="model-option">
                  <span>{{ m.vendorName || m.provider }} · {{ m.name }}</span>
                  <span class="model-tags">
                    单镜≤{{ m.videoDuration || '-' }}s
                    <template v-if="m.videoI2vSupported !== 0">首帧✓</template>
                    <template v-if="m.videoAudioSupported === 1">音效✓</template>
                  </span>
                </div>
              </el-option>
            </el-select>
          </div>
          <div class="bar-left">
            <span class="bar-label">关键帧模型</span>
            <el-select v-model="form.imageModelCode" class="bar-select" @change="handleImageModelChange">
              <el-option
                v-for="m in imageModels"
                :key="m.code"
                :label="`${m.vendorName || m.provider} · ${m.name}`"
                :value="m.code"
              >
                <div class="model-option">
                  <span>{{ m.vendorName || m.provider }} · {{ m.name }}</span>
                  <span class="model-tags">
                    {{ m.provider === 'minimax_image' ? '支持商品参考图' : '不支持参考图' }}
                  </span>
                </div>
              </el-option>
            </el-select>
          </div>
          <span class="bar-hint">生成失败可切换模型后重试，无需重建项目</span>
        </div>

        <div v-if="form.productImages.length" class="image-model-bar product-ref-bar">
          <div class="bar-left">
            <span class="bar-label">商品参考图</span>
            <div class="product-thumb-row">
              <img
                v-for="(img, index) in form.productImages"
                :key="img"
                :src="mediaUrl(img)"
                :class="{ primary: index === 0 }"
                alt="商品图"
              />
            </div>
          </div>
          <span class="bar-hint">
            {{
              imageModelSupportsReference
                ? '商品出镜镜头生成关键帧时会强制引用商品图，可在单镜卡片中更换参考图'
                : '当前模型不支持参考图；商品出镜镜头生成时会自动切换为 MiniMax，也可开启「商品图作首帧」保证外观'
            }}
          </span>
        </div>

        <div class="progress-board">
          <div class="progress-item">
            <span>关键帧</span>
            <strong>{{ imageReadyCount }} / {{ shots.length }}</strong>
          </div>
          <div class="progress-item">
            <span>分镜视频</span>
            <strong>{{ videoReadyCount }} / {{ shots.length }}</strong>
          </div>
          <div v-if="form.productImages.length" class="progress-item">
            <span>商品图 / 首帧</span>
            <strong>{{ form.productImages.length }} 张 / {{ productFirstFrameCount }}</strong>
          </div>
          <div class="progress-item">
            <span>项目进度</span>
            <strong>{{ project?.progress || 0 }}%</strong>
          </div>
          <div class="progress-item">
            <span>状态</span>
            <el-tag :type="statusTagType(project?.status)">
              {{ statusText(project?.status) }}
            </el-tag>
          </div>
        </div>

        <div class="batch-actions">
          <el-button type="primary" plain :loading="batchImage" :disabled="isComposing" @click="handleBatchImages">
            一键生成全部关键帧
          </el-button>
          <el-button :loading="batchVideo" :disabled="!canStartVideo || isProcessing" @click="handleTrialFirstShot">
            先试拍第 1 镜
          </el-button>
          <el-button type="primary" :loading="batchVideo" :disabled="!canStartVideo || isProcessing" @click="handleBatchVideos">
            一键生成全部分镜视频
          </el-button>
        </div>

        <div class="shot-media-list">
          <div v-for="shot in shots" :key="shot.id" class="shot-media-card">
            <div class="shot-media-head">
              <span class="shot-index">镜头 {{ shot.shotNo }}</span>
              <el-tag size="small" :type="statusTagType(shot.status)">
                {{ statusText(shot.status) }}
              </el-tag>
              <span class="shot-dur">{{ shot.duration }}s</span>
            </div>
            <div v-if="form.productImages.length" class="shot-product-bar">
              <el-tag v-if="shot.productFocus === 1" size="small" type="warning" effect="plain">
                商品出镜
              </el-tag>
              <span v-if="shot.productDetail" class="shot-product-detail">{{ shot.productDetail }}</span>
              <template v-if="shot.productFocus === 1">
                <el-select
                  :model-value="shot.productRefImage || ''"
                  size="small"
                  class="shot-product-select"
                  :disabled="isProcessing || !canEditShotFields"
                  @change="(val) => updateShotField(shot, { productRefImage: val })"
                >
                  <el-option
                    v-for="(img, index) in form.productImages"
                    :key="img"
                    :label="index === 0 ? '主图' : `细节图 ${index}`"
                    :value="img"
                  />
                </el-select>
                <el-switch
                  :model-value="shot.productFirstFrame === 1"
                  size="small"
                  active-text="商品图作首帧"
                  :disabled="
                    isProcessing ||
                    !canEditShotFields ||
                    currentVideoModel?.videoI2vSupported === 0
                  "
                  @change="(val) => toggleProductFirstFrame(shot, val)"
                />
                <span v-if="shot.productFirstFrame === 1" class="shot-product-hint">
                  外观 100% 保真，可跳过关键帧
                </span>
              </template>
            </div>
            <div class="media-grid">
              <div class="media-box">
                <el-image
                  v-if="shot.imageUrl"
                  :src="mediaUrl(shot.imageUrl)"
                  fit="cover"
                  :preview-src-list="[mediaUrl(shot.imageUrl)]"
                  preview-teleported
                />
                <div v-else class="media-empty">
                  <el-icon v-if="shot.status === 'IMAGE_GENERATING'" class="is-loading"><Loading /></el-icon>
                  <span>{{ imageStatusText(shot) }}</span>
                </div>
              </div>
              <div class="media-box">
                <video
                  v-if="shot.videoUrl && shot.status === 'VIDEO_READY'"
                  :src="mediaUrl(shot.videoUrl)"
                  controls
                  preload="metadata"
                />
                <div v-else class="media-empty">
                  <el-icon
                    v-if="shot.status === 'VIDEO_QUEUED' || shot.status === 'VIDEO_GENERATING'"
                    class="is-loading"
                  >
                    <Loading />
                  </el-icon>
                  <span>{{ videoStatusText(shot) }}</span>
                </div>
              </div>
            </div>
            <div class="shot-tweak">
              <el-input
                v-model="shot.imageTweakPrompt"
                size="small"
                maxlength="300"
                clearable
                placeholder="关键帧微调（可选）：如背景换成暖色客厅、商品特写更近"
                :disabled="isComposing"
                @change="(val) => saveShotTweak(shot, 'imageTweakPrompt', val)"
              />
              <el-button
                size="small"
                :loading="!!busyImage[shot.id]"
                :disabled="isComposing"
                @click="generateImage(shot)"
              >
                {{ shot.imageUrl ? '重生成关键帧' : '生成关键帧' }}
              </el-button>
            </div>
            <div class="shot-tweak">
              <el-input
                v-model="shot.videoTweakPrompt"
                size="small"
                maxlength="300"
                clearable
                placeholder="视频微调（可选）：如镜头缓慢推进、动作更自然"
                :disabled="isComposing"
                @change="(val) => saveShotTweak(shot, 'videoTweakPrompt', val)"
              />
              <el-button
                v-if="
                  shot.status === 'FAILED' &&
                  (shot.imageUrl || (shot.productFocus === 1 && shot.productFirstFrame === 1))
                "
                size="small"
                type="warning"
                :loading="!!busyVideo[shot.id]"
                @click="retryVideo(shot)"
              >
                重试视频
              </el-button>
              <el-button
                v-else
                size="small"
                type="primary"
                :loading="!!busyVideo[shot.id]"
                :disabled="
                  !(
                    shot.imageUrl ||
                    (shot.productFocus === 1 &&
                      shot.productFirstFrame === 1 &&
                      form.productImages.length)
                  ) || isProcessing
                "
                @click="generateVideo(shot)"
              >
                {{ shot.videoUrl ? '重新生成视频' : '生成视频' }}
              </el-button>
            </div>
            <p v-if="shot.status === 'FAILED' && shot.errorMsg" class="shot-error" :title="shot.errorMsg">
              {{ shot.errorMsg }}
            </p>
          </div>
        </div>

        <div class="primary-actions">
          <el-button @click="step = 1">上一步</el-button>
          <el-button
            type="primary"
            size="large"
            :disabled="!allVideosReady"
            @click="step = 3"
          >
            全部分镜完成，去合成
          </el-button>
        </div>
        <p v-if="!allVideosReady" class="hint-text">
          完成全部分镜视频后才能进入合成（当前 {{ videoReadyCount }}/{{ shots.length }}）
        </p>
      </section>

      <!-- 第 4 步：合成成片 -->
      <section v-show="step === 3" class="studio-panel">
        <div class="panel-head">
          <div>
            <h2>4. 合成成片</h2>
            <p>拼接、转场、字幕、BGM、封面一次完成</p>
          </div>
          <el-button @click="step = 2">返回改镜头</el-button>
        </div>

        <div v-if="project?.finalVideoUrl" class="result-panel">
          <video
            :src="mediaUrl(project.finalVideoUrl)"
            controls
            class="final-video"
            :poster="mediaUrl(project.coverUrl)"
          />
          <div class="result-meta">
            <div><span>成片时长</span><strong>{{ project.totalDuration }}s</strong></div>
            <div><span>状态</span><el-tag type="success">已完成</el-tag></div>
            <div>
              <span>封面</span>
              <img v-if="project.coverUrl" :src="mediaUrl(project.coverUrl)" class="result-cover" />
              <span v-else class="muted">首镜首帧</span>
            </div>
            <div v-if="form.productName || form.productImages.length">
              <span>商品</span>
              <div class="result-product">
                <img
                  v-if="form.productImages.length"
                  :src="mediaUrl(form.productImages[0])"
                  alt="商品图"
                />
                <strong>{{ form.productName || '未命名商品' }}</strong>
              </div>
            </div>
          </div>
          <div class="result-actions">
            <el-button type="primary" @click="downloadFinalVideo">下载成片</el-button>
            <el-button @click="copyShare">复制分享链接</el-button>
            <el-button @click="project.finalVideoUrl = null">换配置重新合成</el-button>
            <el-button @click="startNewProject">新建项目</el-button>
          </div>
        </div>

        <div v-else class="compose-panel">
          <div class="compose-config">
            <div class="compose-item">
              <span>BGM</span>
              <el-select v-model="form.bgm">
                <el-option v-for="b in bgmOptions" :key="b.value" :label="b.label" :value="b.value" />
              </el-select>
            </div>
            <div class="compose-item">
              <span>转场</span>
              <el-select v-model="form.transition">
                <el-option
                  v-for="t in transitionOptions"
                  :key="t.value"
                  :label="t.label"
                  :value="t.value"
                />
              </el-select>
            </div>
            <div class="compose-item">
              <span>字幕</span>
              <el-switch v-model="form.subtitles" active-text="烧录" inactive-text="关闭" />
            </div>
          </div>

          <div v-if="project?.status === 'COMPOSING'" class="render-progress">
            <div class="render-stage">
              <span>{{ stageText }}…</span>
              <strong>{{ project.renderJob?.progress || 0 }}%</strong>
            </div>
            <el-progress :percentage="project.renderJob?.progress || 0" :show-text="false" />
            <p class="hint-text">合成期间可以离开页面，稍后从「我的短视频项目」继续查看</p>
          </div>

          <div v-else class="compose-action">
            <div class="compose-summary">
              {{ shots.length }} 个镜头 · 约 {{ project?.totalDuration || 0 }} 秒 · 预计
              {{ costs.compose }} 积分
            </div>
            <el-button
              type="primary"
              size="large"
              class="main-btn"
              :loading="composing"
              :disabled="!allVideosReady"
              @click="handleCompose"
            >
              开始合成成片
            </el-button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.studio-page {
  min-height: 100vh;
  background: linear-gradient(180deg, #f7f9ff 0%, #ffffff 40%);
  padding: 24px 16px 64px;
}

.studio-inner {
  max-width: 1080px;
  margin: 0 auto;
}

.studio-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.studio-title {
  font-size: 26px;
  font-weight: 800;
  color: var(--ds-text, #1f2430);
  margin: 0 0 6px;
}

.studio-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0;
}

.studio-header-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.points-pill {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 14px;
  border-radius: 999px;
  background: rgba(77, 107, 254, 0.08);
  border: 1px solid rgba(77, 107, 254, 0.18);
}

.points-label {
  font-size: 12px;
  color: var(--ds-text-secondary, #6b7280);
}

.points-value {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-primary, #4d6bfe);
}

.studio-steps {
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 16px;
  padding: 18px 12px;
  margin-bottom: 20px;
  box-shadow: var(--ds-shadow, 0 6px 20px rgba(31, 36, 48, 0.06));
}

.poll-error {
  margin-bottom: 16px;
}

.poll-error-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
  flex-wrap: wrap;
}

.studio-panel {
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 18px;
  padding: 24px;
  box-shadow: var(--ds-shadow, 0 6px 20px rgba(31, 36, 48, 0.06));
  animation: fadeInUp 0.35s ease both;
}

.login-tip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  margin-bottom: 16px;
  border-radius: 12px;
  background: rgba(77, 107, 254, 0.06);
  border: 1px solid rgba(77, 107, 254, 0.18);
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  flex-wrap: wrap;
}

.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.panel-head h2 {
  font-size: 18px;
  font-weight: 700;
  margin: 0 0 4px;
  color: var(--ds-text, #1f2430);
}

.panel-head p {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
}

.panel-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.form-grid,
.model-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.model-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.topic-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.model-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.model-tags {
  font-size: 11px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.advanced {
  margin: 4px 0 12px;
  border-top: 1px dashed var(--ds-border, #e5e7eb);
}

.estimate-card {
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.06), rgba(77, 107, 254, 0.01));
  border: 1px solid rgba(77, 107, 254, 0.16);
  border-radius: 14px;
  padding: 14px 18px;
  margin: 8px 0 18px;
}

.estimate-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  padding: 4px 0;
}

.estimate-total {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  border-top: 1px dashed rgba(77, 107, 254, 0.2);
  margin-top: 8px;
  padding-top: 10px;
  font-size: 14px;
  font-weight: 600;
}

.estimate-total strong {
  font-size: 22px;
  color: var(--ds-primary, #4d6bfe);
}

.primary-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 20px;
  flex-wrap: wrap;
}

.main-btn {
  min-width: 200px;
  height: 46px;
  font-size: 15px;
  font-weight: 600;
  border: none !important;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary, #4d6bfe), #6d5bff) !important;
  box-shadow: 0 6px 18px rgba(77, 107, 254, 0.3);
}

.script-progress-card {
  margin-top: 16px;
  padding: 16px 18px;
  border: 1px solid rgba(77, 107, 254, 0.18);
  border-radius: 14px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.06), rgba(109, 91, 255, 0.04));
}

.script-progress-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.script-progress-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}

.script-progress-title .el-icon {
  color: var(--ds-primary, #4d6bfe);
}

.script-progress-percent {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-primary, #4d6bfe);
}

.script-progress-hint {
  margin: 10px 0 4px;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
}

.script-progress-tip {
  margin: 0;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.recent-projects {
  margin-top: 28px;
  border-top: 1px solid var(--ds-border, #e5e7eb);
  padding-top: 18px;
}

.recent-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}

.recent-head h3 {
  font-size: 15px;
  margin: 0;
}

.recent-head span {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.recent-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.recent-card {
  display: flex;
  gap: 10px;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 12px;
  padding: 10px;
  cursor: pointer;
  transition: all 0.2s;
  background: #fff;
}

.recent-card:hover {
  border-color: var(--ds-primary, #4d6bfe);
  transform: translateY(-1px);
}

.recent-cover {
  width: 56px;
  height: 74px;
  border-radius: 8px;
  overflow: hidden;
  background: #f1f3f9;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  flex-shrink: 0;
}

.recent-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.recent-info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}

.recent-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text, #1f2430);
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.recent-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--ds-text-tertiary, #9ca3af);
  flex-wrap: wrap;
}

.script-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  background: #f8f9ff;
  border: 1px solid rgba(77, 107, 254, 0.12);
  border-radius: 12px;
  padding: 14px 16px;
  margin-bottom: 16px;
}

.summary-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: var(--ds-text-secondary, #6b7280);
}

.summary-item strong {
  font-size: 15px;
  color: var(--ds-text, #1f2430);
}

.character-card {
  background: linear-gradient(135deg, #f0f7ff 0%, #fef6f0 100%);
  border: 1px solid #ffd9b8;
  border-radius: 12px;
  padding: 14px 16px;
  margin-bottom: 16px;
}

.character-title {
  font-size: 13px;
  font-weight: 700;
  margin-bottom: 6px;
}

.character-content {
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  line-height: 1.6;
}

.product-card {
  border: 1px solid rgba(212, 168, 87, 0.28);
  border-radius: 14px;
  padding: 16px;
  margin-bottom: 18px;
  background: linear-gradient(180deg, #fffdf8 0%, #ffffff 100%);
}

.product-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.product-head h3 {
  margin: 0 0 4px;
  font-size: 14px;
  color: var(--ds-text, #1f2430);
}

.product-head p {
  margin: 0;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.product-image-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.product-image-item {
  position: relative;
  width: 110px;
  height: 110px;
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 10px;
  overflow: hidden;
  background: #fff;
}

.product-image-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.primary-badge {
  position: absolute;
  left: 0;
  top: 0;
  padding: 2px 6px;
  font-size: 10px;
  color: #fff;
  background: var(--ds-primary, #d4a857);
  border-bottom-right-radius: 8px;
}

.primary-set {
  position: absolute;
  left: 0;
  bottom: 0;
  width: 100%;
  border: none;
  padding: 3px 0;
  font-size: 10px;
  color: #fff;
  background: rgba(31, 36, 48, 0.62);
  cursor: pointer;
}

.primary-set:hover {
  background: rgba(31, 36, 48, 0.8);
}

.product-remove {
  position: absolute;
  right: 2px;
  top: 2px;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 50%;
  background: rgba(31, 36, 48, 0.6);
  color: #fff;
  font-size: 14px;
  line-height: 18px;
  cursor: pointer;
}

.product-uploader {
  width: 110px;
  height: 110px;
}

.product-upload {
  width: 110px;
  height: 110px;
  border: 1px dashed var(--ds-border, #d9cfb8);
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  color: var(--ds-text-tertiary, #9ca3af);
  background: #fffdf8;
}

.product-upload span {
  font-size: 22px;
  line-height: 1;
}

.product-upload small {
  font-size: 11px;
}

.product-uploader:hover .product-upload {
  border-color: var(--ds-primary, #d4a857);
  color: var(--ds-primary, #d4a857);
}

.product-tip {
  margin-top: 8px;
  font-size: 11px;
  line-height: 1.5;
  color: var(--ds-text-tertiary, #9ca3af);
}

.product-summary-card {
  background: linear-gradient(135deg, #fffaf1 0%, #ffffff 100%);
  border-color: rgba(212, 168, 87, 0.28);
}

.product-thumb-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 6px 0;
}

.product-thumb-row img {
  width: 56px;
  height: 56px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid var(--ds-border, #ebe5d6);
}

.product-thumb-row img.primary {
  border: 2px solid var(--ds-primary, #d4a857);
}

.product-selling {
  white-space: pre-line;
}

.shot-product-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
  padding: 8px 10px;
  border-radius: 10px;
  background: var(--ds-surface-muted, #fbfaf7);
}

.shot-product-detail {
  font-size: 12px;
  color: var(--ds-text-secondary, #6b7280);
}

.shot-product-select {
  width: 150px;
}

.shot-product-hint {
  font-size: 11px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.result-product {
  display: flex;
  align-items: center;
  gap: 8px;
}

.result-product img {
  width: 40px;
  height: 40px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid var(--ds-border, #ebe5d6);
}

.shot-edit-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.shot-edit-card {
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 14px;
  padding: 16px;
  background: #fff;
}

.shot-edit-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.shot-index {
  font-weight: 700;
  font-size: 14px;
  color: var(--ds-primary, #4d6bfe);
}

.shot-duration {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.shot-form {
  margin-bottom: 0;
}

.char-count {
  font-size: 11px;
  color: var(--ds-text-tertiary, #9ca3af);
  margin-top: 4px;
}

.char-count.over {
  color: #e6a23c;
}

.image-model-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 14px;
  margin-bottom: 12px;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 12px;
  background: var(--ds-surface-muted, #fbfaf7);
}

.bar-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.bar-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text, #1f2430);
  white-space: nowrap;
}

.bar-select {
  width: 260px;
}

.bar-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.shot-error {
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: #d4574e;
  word-break: break-all;
}

.progress-board {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
  background: #f8f9ff;
  border: 1px solid rgba(77, 107, 254, 0.12);
  border-radius: 12px;
  padding: 14px 16px;
  margin-bottom: 16px;
}

.progress-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
  color: var(--ds-text-secondary, #6b7280);
}

.progress-item strong {
  font-size: 16px;
  color: var(--ds-text, #1f2430);
}

.batch-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.shot-media-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.shot-media-card {
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 14px;
  padding: 14px;
}

.shot-media-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.shot-dur {
  margin-left: auto;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.media-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.media-box {
  aspect-ratio: 9 / 12;
  max-height: 320px;
  background: #f5f6fa;
  border-radius: 10px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

.media-box :deep(.el-image),
.media-box video {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.media-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  padding: 16px;
  text-align: center;
}

.shot-tweak {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}

.shot-tweak .el-input {
  flex: 1;
  min-width: 0;
}

.shot-tweak .el-button {
  flex-shrink: 0;
}

.hint-text {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  margin-top: 10px;
  text-align: right;
}

.compose-config {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.compose-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
}

.compose-summary {
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  margin-bottom: 14px;
}

.compose-action {
  text-align: right;
}

.render-progress {
  background: #f8f9ff;
  border: 1px solid rgba(77, 107, 254, 0.16);
  border-radius: 14px;
  padding: 16px 18px;
}

.render-stage {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  margin-bottom: 8px;
}

.render-stage strong {
  color: var(--ds-primary, #4d6bfe);
}

.result-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.final-video {
  width: 100%;
  max-height: 560px;
  background: #000;
  border-radius: 14px;
}

.result-meta {
  display: flex;
  gap: 28px;
  flex-wrap: wrap;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
}

.result-meta div {
  display: flex;
  align-items: center;
  gap: 8px;
}

.result-meta strong {
  color: var(--ds-text, #1f2430);
}

.result-cover {
  width: 42px;
  height: 56px;
  border-radius: 6px;
  object-fit: cover;
}

.result-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.muted {
  color: var(--ds-text-tertiary, #9ca3af);
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 768px) {
  .studio-page {
    padding: 16px 10px 48px;
  }

  .studio-header {
    flex-direction: column;
    gap: 10px;
  }

  .studio-title {
    font-size: 21px;
  }

  .studio-panel {
    padding: 16px 14px;
  }

  .form-grid,
  .model-grid,
  .product-grid,
  .recent-list,
  .script-summary,
  .progress-board,
  .compose-config,
  .media-grid {
    grid-template-columns: 1fr;
  }

  .panel-head {
    flex-direction: column;
  }

  .panel-actions {
    width: 100%;
  }

  .primary-actions {
    flex-direction: column-reverse;
  }

  .primary-actions .el-button,
  .main-btn {
    width: 100%;
  }

  .media-box {
    max-height: 260px;
  }

  .image-model-bar {
    align-items: stretch;
  }

  .bar-left {
    flex-direction: column;
    align-items: stretch;
    gap: 6px;
  }

  .bar-select {
    width: 100%;
  }
}
</style>
