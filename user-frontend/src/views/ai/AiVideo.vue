<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { generate, getVideoModels, getPoints } from '../../api/generate'
import { optimizeVideoPrompt, generateEcommerceScript, analyzeViralVideo } from '../../api/video'
import { getUserTaskDetail } from '../../api/task'
import { estimatePointsByFeature } from '../../api/points'
import PointsEstimate from '../../components/PointsEstimate.vue'
import ResultFeedback from '../../components/ResultFeedback.vue'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()
const router = useRouter()

const points = ref(null)

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

// 获取功能积分消耗
const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('video:generate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    // 功能未开放时接口会返回403，此时设置 enabled=false
    featureEnabled.value = false
    featureCost.value = 0
  }
}

const formRef = ref(null)
const form = reactive({
  prompt: '',
  videoModel: '',
  duration: '5',
  aspectRatio: '16:9',
  mode: 't2v',
  referenceImage: '',
  quality: 'speed',
  fps: 30,
  size: '1920x1080',
  withAudio: false
})

const rules = {
  prompt: [{ required: true, message: '请输入视频描述提示词', trigger: 'blur' }],
  videoModel: [{ required: true, message: '请选择视频模型', trigger: 'change' }]
}

// 任务历史/最近使用回到原工具时回填提示词
useTemplatePrefill(form)

const videoModelOptions = ref([])
const durationOptions = [
  { label: '5 秒', value: '5' },
  { label: '10 秒', value: '10' }
]
const aspectRatioOptions = [
  { label: '横屏 16:9', value: '16:9' },
  { label: '竖屏 9:16', value: '9:16' }
]

// 分辨率预设映射
const SIZE_PRESETS = {
  '1280x720': '标清720P 横屏',
  '720x1280': '标清720P 竖屏',
  '1024x1024': '方形1024',
  '1920x1080': '高清1080P 横屏',
  '1080x1920': '高清1080P 竖屏',
  '2048x1080': '2K 横屏',
  '3840x2160': '4K 横屏'
}

// 解析逗号分隔的可选项
const parseOptions = (str) => {
  if (!str) return []
  return str
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
}

const currentVideoModel = computed(() =>
  videoModelOptions.value.find((m) => m.modelName === form.videoModel)
)

// 动态画质选项
const qualityOptions = computed(() => {
  const opts = currentVideoModel.value
    ? parseOptions(currentVideoModel.value.videoQualityOptions)
    : ['speed', 'quality']
  return opts.map((v) => ({
    label: v === 'speed' ? '速度优先' : v === 'quality' ? '质量优先' : v,
    value: v
  }))
})

// 动态帧率选项
const fpsOptions = computed(() => {
  const opts = currentVideoModel.value
    ? parseOptions(currentVideoModel.value.videoFpsOptions).map(Number)
    : [30, 60]
  return opts.map((v) => ({ label: v + ' FPS', value: v }))
})

// 动态分辨率预设选项
const sizeOptions = computed(() => {
  const opts = currentVideoModel.value
    ? parseOptions(currentVideoModel.value.videoSizeOptions)
    : Object.keys(SIZE_PRESETS)
  return opts.map((v) => ({ label: SIZE_PRESETS[v] || v, value: v }))
})

// 是否支持AI音效
const audioSupported = computed(() => {
  return currentVideoModel.value ? currentVideoModel.value.videoAudioSupported !== 0 : true
})

// 模型切换时同步默认值（旧值不在新模型可选项里时强制重置，保证联动）
const handleVideoModelChange = () => {
  const m = currentVideoModel.value
  if (!m) return
  const qOpts = parseOptions(m.videoQualityOptions)
  const fOpts = parseOptions(m.videoFpsOptions).map(Number)
  const sOpts = parseOptions(m.videoSizeOptions)
  // 画质：旧值无效时重置为默认值或首个可选项
  if (!form.quality || !qOpts.includes(form.quality)) {
    form.quality =
      m.videoQualityDefault && qOpts.includes(m.videoQualityDefault)
        ? m.videoQualityDefault
        : qOpts[0] || 'speed'
  }
  // 帧率
  if (!form.fps || !fOpts.includes(Number(form.fps))) {
    form.fps =
      m.videoFpsDefault && fOpts.includes(Number(m.videoFpsDefault))
        ? m.videoFpsDefault
        : fOpts[0] || 30
  }
  // 分辨率
  if (!form.size || !sOpts.includes(form.size)) {
    form.size =
      m.videoSizeDefault && sOpts.includes(m.videoSizeDefault)
        ? m.videoSizeDefault
        : sOpts[0] || '1920x1080'
  }
  // AI音效
  if (m.videoAudioDefault !== null && m.videoAudioDefault !== undefined) {
    form.withAudio = m.videoAudioDefault === 1
  }
}

// 功能积分消耗（基于功能编码）
const featureCost = ref(0)
const featureEnabled = ref(true)

// 二次 AI 动作的积分消耗：点击前先展示价格，避免用户不知情扣费
const secondaryCosts = reactive({
  promptOptimize: 0,
  ecommerceScript: 0,
  viralAnalyze: 0
})

const loadSecondaryCosts = async () => {
  const features = [
    ['promptOptimize', 'video_prompt_optimize'],
    ['ecommerceScript', 'video_ecommerce_script'],
    ['viralAnalyze', 'video_viral_analyze']
  ]
  await Promise.all(
    features.map(async ([key, code]) => {
      try {
        const res = await estimatePointsByFeature(code)
        secondaryCosts[key] = res?.cost || 0
      } catch (e) {
        secondaryCosts[key] = 0
      }
    })
  )
}

const costSuffix = (cost) => (cost > 0 ? `（${cost} 积分）` : '')

const referencePreview = computed(() => form.referenceImage || '')

const handleReferenceChange = (uploadFile) => {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (!file) return
  const isImage = /^image\/(jpeg|jpg|png)$/.test(file.type)
  if (!isImage) {
    ElMessage.error('仅支持 jpg/jpeg/png 格式图片')
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.error('图片大小不能超过 10MB')
    return
  }
  const reader = new FileReader()
  reader.onload = () => {
    form.referenceImage = reader.result
  }
  reader.onerror = () => {
    ElMessage.error('图片读取失败，请重试')
  }
  reader.readAsDataURL(file)
}

const handleReferenceRemove = () => {
  form.referenceImage = ''
}

const generating = ref(false)
const result = ref(null)
const videoPending = ref(false)
// 视频任务失败/超时状态：保留上一版结果，仅提示并给出后续操作
const videoFailed = ref(false)
const videoErrorMsg = ref('')

const goTaskHistory = () => {
  router.push('/history')
}

// 异步视频任务：持久化 taskId，刷新页面后继续轮询找回结果
const PENDING_TASK_KEY = 'ai_video_pending_task'
let videoPollTimer = null

const stopVideoPoll = () => {
  if (videoPollTimer) {
    clearTimeout(videoPollTimer)
    videoPollTimer = null
  }
}

const extractVideoResult = (task) => {
  if (!task) return null
  const results = Array.isArray(task.results) ? task.results : []
  const videoItem = results.find((r) => r && r.videoUrl)
  const textItem = results.find((r) => r && r.content && String(r.content).trim())
  return {
    taskId: task.id,
    videoUrl: (videoItem && videoItem.videoUrl) || task.outputUrl || '',
    coverUrl: (videoItem && videoItem.coverUrl) || '',
    content: (textItem && textItem.content) || ''
  }
}

const pollVideoTask = (taskId, attempt = 0) => {
  stopVideoPoll()
  videoPollTimer = setTimeout(async () => {
    try {
      const task = await getUserTaskDetail(taskId)
      if (task && task.status === 'SUCCESS') {
        const data = extractVideoResult(task)
        if (data) result.value = data
        videoPending.value = false
        videoFailed.value = false
        videoErrorMsg.value = ''
        try {
          localStorage.removeItem(PENDING_TASK_KEY)
        } catch (e) {}
        fetchPoints()
        ElMessage.success('视频生成完成')
        return
      }
      if (task && task.status === 'FAILED') {
        videoPending.value = false
        videoFailed.value = true
        videoErrorMsg.value = '视频生成失败：' + (task.errorMsg || '未知原因')
        try {
          localStorage.removeItem(PENDING_TASK_KEY)
        } catch (e) {}
        ElMessage.error(videoErrorMsg.value)
        return
      }
      if (attempt >= 180) {
        // 超时后停止轮询，保留上一版结果，给出失败态与后续入口
        videoPending.value = false
        videoFailed.value = true
        videoErrorMsg.value = '视频生成耗时较长，已停止等待，可到「任务历史」查看结果或重试'
        try {
          localStorage.removeItem(PENDING_TASK_KEY)
        } catch (e) {}
        ElMessage.warning(videoErrorMsg.value)
        return
      }
      pollVideoTask(taskId, attempt + 1)
    } catch (e) {
      // 网络抖动时继续轮询，连续失败交给请求层提示
      if (attempt < 180) {
        pollVideoTask(taskId, attempt + 1)
      } else {
        videoPending.value = false
        videoFailed.value = true
        videoErrorMsg.value = '查询视频任务失败，可到「任务历史」查看结果或重试'
      }
    }
  }, 5000)
}

const progressTip = ref('')
const progressStage = ref(0)
const tipTimer = ref(null)
const generateStartTime = ref(0)
const stages = [
  { text: '正在解析提示词...', duration: 5000 },
  { text: '正在生成视频画面...', duration: 10000 },
  { text: '正在合成视频...', duration: 8000 },
  { text: '正在优化画质...', duration: 5000 }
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
  // 同步与异步任务进行中均不允许重复提交，避免重复扣费
  if (generating.value || videoPending.value) return
  // 权限校验：未登录触发登录弹窗，已登录无权限弹升级提示
  if (!requireFeature('video:generate')) return

  formRef.value.validate(async (valid) => {
    if (!valid) return
    if (form.mode === 'i2v' && !form.referenceImage) {
      ElMessage.error('图生视频模式请先上传参考图片')
      return
    }
    generating.value = true
    startTips()
    // 重新生成时保留上一版结果，成功后再替换
    videoFailed.value = false
    videoErrorMsg.value = ''
    const payload = {
      platform: 'AI视频生成',
      brand: form.prompt.trim().slice(0, 30) || 'AI视频',
      videoModel: form.videoModel,
      userPrompt: form.prompt.trim().slice(0, 512),
      videoDuration: form.duration,
      videoAspectRatio: form.aspectRatio,
      videoMode: form.mode,
      videoQuality: form.quality,
      videoFps: form.fps,
      videoSize: form.size,
      videoWithAudio: form.withAudio
    }
    if (form.mode === 'i2v') {
      payload.referenceImage = form.referenceImage
    }
    try {
      const data = await generate(payload)
      fetchPoints()
      if (data.videoUrl) {
        // 同步直接返回视频，替换旧结果
        result.value = data
      } else if (data.taskId) {
        // 异步任务：旧结果有视频时先保留展示，完成后再替换
        if (!result.value || !result.value.videoUrl) result.value = data
        videoPending.value = true
        try {
          localStorage.setItem(
            PENDING_TASK_KEY,
            JSON.stringify({ taskId: data.taskId, prompt: form.prompt })
          )
        } catch (e) {}
        pollVideoTask(data.taskId)
      } else {
        result.value = data
      }
    } catch (e) {
      const msg =
        e && e.code === 'ECONNABORTED'
          ? '生成超时，视频生成耗时较长，请稍后重试'
          : e && e.message
            ? e.message
            : '生成失败'
      videoFailed.value = true
      videoErrorMsg.value = msg
      ElMessage.error(msg)
    } finally {
      stopTips()
      generating.value = false
    }
  })
}

const handleRegenerate = () => {
  handleGenerate()
}

const handleDownloadVideo = () => {
  if (result.value && result.value.videoUrl) {
    const a = document.createElement('a')
    a.href = result.value.videoUrl
    a.download = 'ai-video.mp4'
    a.target = '_blank'
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    ElMessage.success('开始下载视频')
  }
}

/* ---------- 提示词优化（基于 dream-video-prompt-generator 公式） ---------- */
const promptOptimizing = ref(false)
const optimizedPrompt = ref(null)
const sceneTypeOptions = [
  { label: '自定义', value: 'custom' },
  { label: '产品推荐', value: 'product' },
  { label: '产品展示', value: 'product_show' },
  { label: '价格对比', value: 'price_compare' },
  { label: '促销活动', value: 'promotion' }
]
const emotionToneOptions = [
  '自然流畅',
  '热情专业',
  '温馨治愈',
  '科技感',
  '活力青春',
  '高级质感',
  '浪漫唯美'
]
const promptForm = reactive({
  sceneType: 'custom',
  emotionTone: '自然流畅'
})

const handleOptimizePrompt = async () => {
  if (!form.prompt || !form.prompt.trim()) {
    ElMessage.warning('请先输入视频描述')
    return
  }
  promptOptimizing.value = true
  optimizedPrompt.value = null
  try {
    const data = await optimizeVideoPrompt({
      prompt: form.prompt.trim(),
      sceneType: promptForm.sceneType,
      emotionTone: promptForm.emotionTone
    })
    optimizedPrompt.value = data
    fetchPoints()
    ElMessage.success('提示词优化完成')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '提示词优化失败')
    }
  } finally {
    promptOptimizing.value = false
  }
}

const applyOptimizedPrompt = (lang) => {
  if (!optimizedPrompt.value) return
  const text =
    lang === 'en' ? optimizedPrompt.value.englishPrompt : optimizedPrompt.value.chinesePrompt
  if (text) {
    form.prompt = text
    ElMessage.success(lang === 'en' ? '已应用英文提示词' : '已应用中文提示词')
  }
}

const clearOptimizedPrompt = () => {
  optimizedPrompt.value = null
}

/* ---------- 创作模式切换 ---------- */
const createMode = ref('simple') // simple / ecommerce / viral / agent

/* ---------- 电商模板 ---------- */
const ecommerceLoading = ref(false)
const ecommerceResult = ref(null)
const categoryOptions = [
  { label: '宠物用品', value: 'pet' },
  { label: '家居生活', value: 'home' },
  { label: '美妆护肤', value: 'beauty' },
  { label: '数码电器', value: 'digital' },
  { label: '服装鞋包', value: 'clothing' },
  { label: '食品饮料', value: 'food' },
  { label: '健康保健', value: 'health' },
  { label: '其他', value: 'other' }
]
const styleOptions = [
  { label: '生活方式', value: 'lifestyle' },
  { label: '产品演示', value: 'demo' },
  { label: '情感驱动', value: 'emotion' },
  { label: '幽默搞笑', value: 'humor' },
  { label: '科技感', value: 'tech' },
  { label: '简约高级', value: 'minimal' }
]
const durationOptions2 = [
  { label: '15 秒', value: 15 },
  { label: '30 秒', value: 30 },
  { label: '60 秒', value: 60 }
]
const platformOptions = ['抖音', '快手', '小红书', '淘宝', '京东']
const ecommerceForm = reactive({
  productName: '',
  category: 'home',
  price: '',
  sellingPoints: '',
  targetAudience: '',
  videoStyle: 'lifestyle',
  duration: 30,
  platform: '抖音',
  painPoint: ''
})

const handleEcommerceGenerate = async () => {
  if (!ecommerceForm.productName.trim()) {
    ElMessage.warning('请输入商品名称')
    return
  }
  if (!ecommerceForm.sellingPoints.trim()) {
    ElMessage.warning('请输入核心卖点')
    return
  }
  if (!ecommerceForm.targetAudience.trim()) {
    ElMessage.warning('请输入目标人群')
    return
  }
  ecommerceLoading.value = true
  ecommerceResult.value = null
  try {
    const data = await generateEcommerceScript({
      productName: ecommerceForm.productName.trim(),
      category: ecommerceForm.category,
      price: ecommerceForm.price,
      sellingPoints: ecommerceForm.sellingPoints.trim(),
      targetAudience: ecommerceForm.targetAudience.trim(),
      videoStyle: ecommerceForm.videoStyle,
      duration: ecommerceForm.duration,
      platform: ecommerceForm.platform,
      painPoint: ecommerceForm.painPoint
    })
    ecommerceResult.value = data
    fetchPoints()
    ElMessage.success('电商视频脚本生成完成')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '生成失败')
    }
  } finally {
    ecommerceLoading.value = false
  }
}

const applyEcommercePrompt = () => {
  if (ecommerceResult.value && ecommerceResult.value.videoPrompt) {
    form.prompt = ecommerceResult.value.videoPrompt
    createMode.value = 'simple'
    ElMessage.success('已应用视频提示词到输入框')
  }
}

/* ---------- 爆款对标 ---------- */
const viralLoading = ref(false)
const viralResult = ref(null)
const viralForm = reactive({
  referenceText: '',
  referenceTitle: '',
  userTopic: '',
  targetAudience: '',
  deliverValue: '',
  stylePreference: ''
})

const handleViralAnalyze = async () => {
  if (!viralForm.referenceText.trim()) {
    ElMessage.warning('请输入对标视频文案')
    return
  }
  if (!viralForm.userTopic.trim()) {
    ElMessage.warning('请输入你的创作主题')
    return
  }
  viralLoading.value = true
  viralResult.value = null
  try {
    const data = await analyzeViralVideo({
      referenceText: viralForm.referenceText.trim(),
      referenceTitle: viralForm.referenceTitle,
      userTopic: viralForm.userTopic.trim(),
      targetAudience: viralForm.targetAudience,
      deliverValue: viralForm.deliverValue,
      stylePreference: viralForm.stylePreference
    })
    viralResult.value = data
    fetchPoints()
    ElMessage.success('爆款拆解完成')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '拆解失败')
    }
  } finally {
    viralLoading.value = false
  }
}

const applyViralPrompt = (script) => {
  if (script && script.videoPrompt) {
    form.prompt = script.videoPrompt
    createMode.value = 'simple'
    ElMessage.success('已应用视频提示词到输入框')
  }
}

/* ---------- 广告Agent ---------- */
const goAdAgent = () => {
  router.push('/ad-agent')
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  // 恢复上次未完成的视频任务，刷新后仍能看到进度与结果
  try {
    const pending = JSON.parse(localStorage.getItem(PENDING_TASK_KEY) || 'null')
    if (pending && pending.taskId) {
      result.value = { taskId: pending.taskId, videoUrl: '', content: '' }
      videoPending.value = true
      pollVideoTask(pending.taskId)
    }
  } catch (e) {}
  try {
    const vidModels = await getVideoModels()
    videoModelOptions.value = (vidModels || []).map((m) => ({
      code: m.code,
      name: m.name,
      modelName: m.modelName,
      pointsCost: m.pointsCost,
      videoDuration: m.videoDuration,
      videoAspectRatio: m.videoAspectRatio,
      videoQualityDefault: m.videoQualityDefault,
      videoQualityOptions: m.videoQualityOptions,
      videoFpsDefault: m.videoFpsDefault,
      videoFpsOptions: m.videoFpsOptions,
      videoSizeDefault: m.videoSizeDefault,
      videoSizeOptions: m.videoSizeOptions,
      videoAudioDefault: m.videoAudioDefault,
      videoAudioSupported: m.videoAudioSupported
    }))
    if (videoModelOptions.value.length > 0) {
      form.videoModel = videoModelOptions.value[0].modelName
      handleVideoModelChange()
    }
  } catch (e) {}
  fetchPoints()
  fetchFeatureCost()
  loadSecondaryCosts()
})

onBeforeUnmount(() => {
  stopVideoPoll()
  stopTips()
})
</script>

<template>
  <div class="ai-video-page">
    <div class="page-inner">
      <div class="content-grid">
        <section class="form-section">
          <div class="section-header">
            <h1 class="section-title">AI 视频生成</h1>
            <p class="section-subtitle">输入提示词，AI 为你自动生成视频</p>
          </div>

          <div class="form-card">
            <el-tabs v-model="createMode" class="create-mode-tabs">
              <el-tab-pane label="自由创作" name="simple">
                <template #label>
                  <span class="tab-label">✏️ 自由创作</span>
                </template>
              </el-tab-pane>
              <el-tab-pane label="电商模板" name="ecommerce">
                <template #label>
                  <span class="tab-label">🛒 电商模板</span>
                </template>
              </el-tab-pane>
              <el-tab-pane label="爆款对标" name="viral">
                <template #label>
                  <span class="tab-label">🔥 爆款对标</span>
                </template>
              </el-tab-pane>
              <el-tab-pane label="广告Agent" name="agent">
                <template #label>
                  <span class="tab-label">🤖 广告Agent</span>
                </template>
              </el-tab-pane>
            </el-tabs>

            <div v-show="createMode === 'simple'">
              <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
                <el-form-item label="生成模式">
                  <el-radio-group v-model="form.mode">
                    <el-radio-button label="t2v">文生视频</el-radio-button>
                    <el-radio-button label="i2v">图生视频</el-radio-button>
                  </el-radio-group>
                </el-form-item>

                <el-form-item label="视频描述提示词" prop="prompt">
                  <div class="prompt-input-wrap">
                    <el-input
                      v-model="form.prompt"
                      type="textarea"
                      :rows="4"
                      placeholder="请输入要生成的视频内容描述，例如：夕阳下的海边，海浪轻拍沙滩，远处帆船缓缓驶过"
                      maxlength="512"
                      show-word-limit
                    />
                    <div class="prompt-toolbar">
                      <div class="prompt-options">
                        <el-select
                          v-model="promptForm.sceneType"
                          size="small"
                          style="width: 130px"
                          placeholder="场景类型"
                        >
                          <el-option
                            v-for="s in sceneTypeOptions"
                            :key="s.value"
                            :label="s.label"
                            :value="s.value"
                          />
                        </el-select>
                        <el-select
                          v-model="promptForm.emotionTone"
                          size="small"
                          style="width: 130px"
                          placeholder="情绪基调"
                        >
                          <el-option
                            v-for="e in emotionToneOptions"
                            :key="e"
                            :label="e"
                            :value="e"
                          />
                        </el-select>
                      </div>
                      <el-button
                        type="primary"
                        plain
                        size="small"
                        :loading="promptOptimizing"
                        @click="handleOptimizePrompt"
                      >
                        <span v-if="!promptOptimizing"
                          >✨ 优化提示词{{ costSuffix(secondaryCosts.promptOptimize) }}</span
                        >
                        <span v-else>优化中...</span>
                      </el-button>
                    </div>
                  </div>
                </el-form-item>

                <transition name="fade">
                  <div v-if="optimizedPrompt" class="optimized-prompt-card">
                    <div class="op-header">
                      <span class="op-title">✨ 优化结果</span>
                      <div class="op-actions">
                        <el-tag v-if="optimizedPrompt.emotionTone" size="small" effect="plain">
                          {{ optimizedPrompt.emotionTone }}
                        </el-tag>
                        <el-tag
                          v-if="optimizedPrompt.duration"
                          size="small"
                          type="info"
                          effect="plain"
                        >
                          {{ optimizedPrompt.duration }}s
                        </el-tag>
                        <el-button link size="small" @click="clearOptimizedPrompt">关闭</el-button>
                      </div>
                    </div>
                    <div v-if="optimizedPrompt.chinesePrompt" class="op-section">
                      <div class="op-label">
                        <span>中文提示词</span>
                        <el-button link size="small" @click="applyOptimizedPrompt('zh')"
                          >应用</el-button
                        >
                      </div>
                      <div class="op-text">{{ optimizedPrompt.chinesePrompt }}</div>
                    </div>
                    <div v-if="optimizedPrompt.englishPrompt" class="op-section">
                      <div class="op-label">
                        <span>English Prompt</span>
                        <el-button link size="small" @click="applyOptimizedPrompt('en')"
                          >应用</el-button
                        >
                      </div>
                      <div class="op-text">{{ optimizedPrompt.englishPrompt }}</div>
                    </div>
                    <div v-if="optimizedPrompt.sceneDesc" class="op-section">
                      <div class="op-label"><span>分镜说明</span></div>
                      <div class="op-text op-text-desc">{{ optimizedPrompt.sceneDesc }}</div>
                    </div>
                  </div>
                </transition>

                <el-form-item v-if="form.mode === 'i2v'" label="参考图片">
                  <div class="reference-upload">
                    <el-upload
                      :auto-upload="false"
                      :show-file-list="false"
                      accept="image/jpeg,image/jpg,image/png"
                      @change="handleReferenceChange"
                    >
                      <div v-if="!referencePreview" class="upload-placeholder">
                        <span class="upload-plus">+</span>
                        <span class="upload-text">上传参考图</span>
                      </div>
                      <div v-else class="upload-preview">
                        <img :src="referencePreview" alt="参考图" />
                      </div>
                    </el-upload>
                    <el-button
                      v-if="referencePreview"
                      link
                      type="danger"
                      class="upload-remove"
                      @click="handleReferenceRemove"
                    >
                      移除
                    </el-button>
                    <p class="upload-tip">支持 jpg/png，小于 10MB。模型将参考该图生成视频。</p>
                  </div>
                </el-form-item>

                <el-form-item label="视频模型" prop="videoModel">
                  <el-select
                    v-model="form.videoModel"
                    placeholder="选择视频模型"
                    style="width: 100%"
                    @change="handleVideoModelChange"
                  >
                    <el-option
                      v-for="m in videoModelOptions"
                      :key="m.modelName"
                      :label="m.name"
                      :value="m.modelName"
                    >
                      <template #label>
                        <span>{{ m.name }}</span>
                        <span v-if="m.videoDuration" class="model-duration"
                          >{{ m.videoDuration }}秒</span
                        >
                        <span v-if="m.videoAspectRatio" class="model-ratio">{{
                          m.videoAspectRatio
                        }}</span>
                        <span v-if="m.pointsCost" class="model-cost">{{ m.pointsCost }}积分</span>
                      </template>
                    </el-option>
                  </el-select>
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="视频时长" class="flex-1">
                    <el-select v-model="form.duration" style="width: 100%">
                      <el-option
                        v-for="d in durationOptions"
                        :key="d.value"
                        :label="d.label"
                        :value="d.value"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="分辨率预设" class="flex-1">
                    <el-select v-model="form.size" style="width: 100%">
                      <el-option
                        v-for="s in sizeOptions"
                        :key="s.value"
                        :label="s.label"
                        :value="s.value"
                      />
                    </el-select>
                  </el-form-item>
                </div>

                <div class="form-row">
                  <el-form-item label="画质" class="flex-1">
                    <el-select v-model="form.quality" style="width: 100%">
                      <el-option
                        v-for="q in qualityOptions"
                        :key="q.value"
                        :label="q.label"
                        :value="q.value"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="帧率" class="flex-1">
                    <el-select v-model="form.fps" style="width: 100%">
                      <el-option
                        v-for="f in fpsOptions"
                        :key="f.value"
                        :label="f.label"
                        :value="f.value"
                      />
                    </el-select>
                  </el-form-item>
                </div>

                <el-form-item v-if="audioSupported" label="AI音效">
                  <el-switch
                    v-model="form.withAudio"
                    active-text="生成AI音效"
                    inactive-text="不生成音效"
                  />
                </el-form-item>

                <PointsEstimate
                  :balance="points ?? 0"
                  :cost="featureCost"
                  :enabled="featureEnabled"
                  feature-label="视频生成"
                />

                <el-form-item>
                  <el-button
                    type="primary"
                    class="generate-btn"
                    :loading="generating"
                    :disabled="generating || videoPending"
                    @click="handleGenerate"
                  >
                    {{ generating ? '生成中...' : videoPending ? '任务生成中...' : '生成视频' }}
                  </el-button>
                </el-form-item>
              </el-form>
            </div>

            <!-- 电商模板 -->
            <div v-show="createMode === 'ecommerce'" class="ecommerce-panel">
              <el-form label-position="top" :model="ecommerceForm">
                <el-form-item label="商品名称" required>
                  <el-input v-model="ecommerceForm.productName" placeholder="例如：智能保温杯" />
                </el-form-item>
                <el-form-item label="商品品类">
                  <el-select v-model="ecommerceForm.category" style="width: 100%">
                    <el-option
                      v-for="c in categoryOptions"
                      :key="c.value"
                      :label="c.label"
                      :value="c.value"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="商品价格（可选）">
                  <el-input v-model="ecommerceForm.price" placeholder="例如：99元" />
                </el-form-item>
                <el-form-item label="核心卖点（3-5个，逗号分隔）" required>
                  <el-input
                    v-model="ecommerceForm.sellingPoints"
                    type="textarea"
                    :rows="2"
                    placeholder="例如：24小时保温,智能显温,食品级材质"
                  />
                </el-form-item>
                <el-form-item label="目标人群" required>
                  <el-input
                    v-model="ecommerceForm.targetAudience"
                    placeholder="例如：25-35岁都市白领,注重生活品质"
                  />
                </el-form-item>
                <el-form-item label="核心痛点（可选，不填AI自动提炼）">
                  <el-input
                    v-model="ecommerceForm.painPoint"
                    type="textarea"
                    :rows="2"
                    placeholder="例如：传统保温杯不显温,喝水容易烫嘴"
                  />
                </el-form-item>
                <div class="form-row">
                  <el-form-item label="视频风格" class="flex-1">
                    <el-select v-model="ecommerceForm.videoStyle" style="width: 100%">
                      <el-option
                        v-for="s in styleOptions"
                        :key="s.value"
                        :label="s.label"
                        :value="s.value"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="视频时长" class="flex-1">
                    <el-select v-model="ecommerceForm.duration" style="width: 100%">
                      <el-option
                        v-for="d in durationOptions2"
                        :key="d.value"
                        :label="d.label"
                        :value="d.value"
                      />
                    </el-select>
                  </el-form-item>
                </div>
                <el-form-item label="目标平台">
                  <el-select v-model="ecommerceForm.platform" style="width: 100%">
                    <el-option v-for="p in platformOptions" :key="p" :label="p" :value="p" />
                  </el-select>
                </el-form-item>
                <el-form-item>
                  <el-button
                    type="primary"
                    class="generate-btn"
                    :loading="ecommerceLoading"
                    @click="handleEcommerceGenerate"
                  >
                    {{ ecommerceLoading ? '生成中...' : `🛒 生成电商脚本${costSuffix(secondaryCosts.ecommerceScript)}` }}
                  </el-button>
                </el-form-item>
              </el-form>

              <transition name="fade">
                <div v-if="ecommerceResult" class="ecommerce-result-card">
                  <div class="er-header">
                    <span class="er-title">📋 {{ ecommerceResult.title }}</span>
                    <el-button
                      v-if="ecommerceResult.videoPrompt"
                      type="primary"
                      plain
                      size="small"
                      @click="applyEcommercePrompt"
                      >应用到提示词</el-button
                    >
                  </div>
                  <div v-if="ecommerceResult.painPoint" class="er-section">
                    <div class="er-label">核心痛点</div>
                    <div class="er-text">{{ ecommerceResult.painPoint }}</div>
                  </div>
                  <div v-if="ecommerceResult.script" class="er-section">
                    <div class="er-label">完整脚本</div>
                    <div class="er-script">{{ ecommerceResult.script }}</div>
                  </div>
                  <div
                    v-if="ecommerceResult.shotSuggestions && ecommerceResult.shotSuggestions.length"
                    class="er-section"
                  >
                    <div class="er-label">镜头设计建议</div>
                    <ul class="er-list">
                      <li v-for="(s, i) in ecommerceResult.shotSuggestions" :key="i">{{ s }}</li>
                    </ul>
                  </div>
                  <div v-if="ecommerceResult.postProduction" class="er-section">
                    <div class="er-label">后期优化建议</div>
                    <div class="er-text">{{ ecommerceResult.postProduction }}</div>
                  </div>
                  <div v-if="ecommerceResult.videoPrompt" class="er-section">
                    <div class="er-label">视频提示词（英文）</div>
                    <div class="er-text er-text-en">{{ ecommerceResult.videoPrompt }}</div>
                  </div>
                </div>
              </transition>
            </div>

            <!-- 爆款对标 -->
            <div v-show="createMode === 'viral'" class="viral-panel">
              <el-form label-position="top" :model="viralForm">
                <el-form-item label="对标视频文案/字幕" required>
                  <el-input
                    v-model="viralForm.referenceText"
                    type="textarea"
                    :rows="4"
                    placeholder="粘贴对标视频的口播文案或字幕内容"
                  />
                </el-form-item>
                <el-form-item label="对标视频标题（可选）">
                  <el-input v-model="viralForm.referenceTitle" placeholder="对标视频的标题" />
                </el-form-item>
                <el-form-item label="你的创作主题" required>
                  <el-input v-model="viralForm.userTopic" placeholder="例如：如何提高工作效率" />
                </el-form-item>
                <el-form-item label="目标受众">
                  <el-input v-model="viralForm.targetAudience" placeholder="例如：职场新人" />
                </el-form-item>
                <el-form-item label="希望传递的价值/情感">
                  <el-input
                    v-model="viralForm.deliverValue"
                    placeholder="例如：实用方法,快速上手"
                  />
                </el-form-item>
                <el-form-item label="风格偏好">
                  <el-select
                    v-model="viralForm.stylePreference"
                    style="width: 100%"
                    clearable
                    placeholder="选择风格（可选）"
                  >
                    <el-option label="接地气" value="接地气" />
                    <el-option label="专业" value="专业" />
                    <el-option label="幽默" value="幽默" />
                    <el-option label="温情" value="温情" />
                  </el-select>
                </el-form-item>
                <el-form-item>
                  <el-button
                    type="primary"
                    class="generate-btn"
                    :loading="viralLoading"
                    @click="handleViralAnalyze"
                  >
                    {{ viralLoading ? '拆解中...' : `🔥 拆解爆款并创作${costSuffix(secondaryCosts.viralAnalyze)}` }}
                  </el-button>
                </el-form-item>
              </el-form>

              <transition name="fade">
                <div v-if="viralResult" class="viral-result-card">
                  <div v-if="viralResult.analysis" class="vr-analysis">
                    <div class="vr-section-title">📊 爆款方法论拆解报告</div>
                    <div v-if="viralResult.analysis.hookAnalysis" class="vr-section">
                      <div class="vr-label">开头钩子分析</div>
                      <div class="vr-text">{{ viralResult.analysis.hookAnalysis }}</div>
                    </div>
                    <div v-if="viralResult.analysis.structureAnalysis" class="vr-section">
                      <div class="vr-label">文案结构分析</div>
                      <div class="vr-text">{{ viralResult.analysis.structureAnalysis }}</div>
                    </div>
                    <div v-if="viralResult.analysis.styleAnalysis" class="vr-section">
                      <div class="vr-label">表达风格分析</div>
                      <div class="vr-text">{{ viralResult.analysis.styleAnalysis }}</div>
                    </div>
                    <div v-if="viralResult.analysis.rhythmAnalysis" class="vr-section">
                      <div class="vr-label">时长节奏分析</div>
                      <div class="vr-text">{{ viralResult.analysis.rhythmAnalysis }}</div>
                    </div>
                    <div
                      v-if="
                        viralResult.analysis.viralFactors &&
                        viralResult.analysis.viralFactors.length
                      "
                      class="vr-section"
                    >
                      <div class="vr-label">爆款要素</div>
                      <ul class="vr-list">
                        <li v-for="(f, i) in viralResult.analysis.viralFactors" :key="i">
                          {{ f }}
                        </li>
                      </ul>
                    </div>
                    <div v-if="viralResult.analysis.reusablePatterns" class="vr-section">
                      <div class="vr-label">可复用的规律</div>
                      <div class="vr-text">{{ viralResult.analysis.reusablePatterns }}</div>
                    </div>
                  </div>

                  <div v-if="viralResult.scripts && viralResult.scripts.length" class="vr-scripts">
                    <div class="vr-section-title">
                      ✨ 原创文案（{{ viralResult.scripts.length }}版）
                    </div>
                    <div v-for="(s, i) in viralResult.scripts" :key="i" class="vr-script-card">
                      <div class="vrs-header">
                        <span class="vrs-version">版本 {{ s.version }}</span>
                        <el-tag v-if="s.style" size="small" effect="plain">{{ s.style }}</el-tag>
                        <el-tag v-if="s.wordCount" size="small" type="info" effect="plain"
                          >{{ s.wordCount }}字</el-tag
                        >
                        <el-tag v-if="s.estimatedDuration" size="small" type="info" effect="plain"
                          >{{ s.estimatedDuration }}s</el-tag
                        >
                        <el-button
                          v-if="s.videoPrompt"
                          type="primary"
                          plain
                          size="small"
                          @click="applyViralPrompt(s)"
                          >应用提示词</el-button
                        >
                      </div>
                      <div v-if="s.highlightHook" class="vrs-highlight">
                        <span class="vrs-hl-label">钩子：</span>{{ s.highlightHook }}
                      </div>
                      <div class="vrs-content">{{ s.content }}</div>
                      <div v-if="s.highlightQuote" class="vrs-highlight">
                        <span class="vrs-hl-label">金句：</span>{{ s.highlightQuote }}
                      </div>
                      <div v-if="s.videoPrompt" class="vrs-prompt">
                        <div class="vrs-hl-label">视频提示词：</div>
                        <div class="vr-text er-text-en">{{ s.videoPrompt }}</div>
                      </div>
                    </div>
                  </div>
                </div>
              </transition>
            </div>

            <!-- 广告Agent -->
            <div v-show="createMode === 'agent'" class="agent-panel">
              <div class="agent-redirect">
                <div class="agent-redirect-icon">🤖</div>
                <div class="agent-redirect-title">广告素材生成 Agent</div>
                <div class="agent-redirect-desc">
                  输入产品信息，AI 自动完成 需求理解 → 创意策略 → 广告文案 → 脚本分镜 → 投放建议
                  全流程，一键生成完整广告素材包。
                </div>
                <el-button type="primary" size="large" class="generate-btn" @click="goAdAgent">
                  🚀 前往广告 Agent
                </el-button>
              </div>
            </div>
          </div>
        </section>

        <section class="result-section">
          <div v-if="!result && !generating" class="empty-state">
            <div class="empty-illustration">
              <svg viewBox="0 0 120 120" width="96" height="96" fill="none">
                <rect x="14" y="28" width="92" height="64" rx="10" fill="#eef1ff" />
                <circle cx="60" cy="60" r="14" fill="#4D6BFE" opacity="0.85" />
                <path d="M55 53l12 7-12 7z" fill="#fff" />
                <rect x="48" y="96" width="24" height="4" rx="2" fill="#c8d3fe" />
              </svg>
            </div>
            <p class="empty-title">尚未生成视频</p>
            <p class="empty-desc">填写左侧表单，点击生成即可在此查看结果</p>
          </div>

          <div v-if="generating && !result" class="generating-progress">
            <div class="progress-header">
              <div class="progress-spinner"></div>
              <span class="progress-text">AI 正在生成视频...</span>
            </div>
            <div class="progress-bar-track">
              <div class="progress-bar-fill indeterminate"></div>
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

          <!-- 失败/超时提示：保留上一版结果，仅给出后续操作 -->
          <div v-if="videoFailed" class="video-failed-card">
            <div class="video-failed-title">视频生成未完成</div>
            <div class="video-failed-msg">{{ videoErrorMsg }}</div>
            <div class="video-failed-actions">
              <el-button size="small" @click="goTaskHistory">去任务历史</el-button>
              <el-button
                type="primary"
                size="small"
                :loading="generating"
                :disabled="generating || videoPending"
                @click="handleGenerate"
                >重试</el-button
              >
            </div>
          </div>

          <transition name="fade">
            <div v-if="result && (result.videoUrl || result.content || videoPending)" class="result-card">
              <div class="result-toolbar">
                <span class="result-title">生成结果</span>
                <div class="result-actions">
                  <el-button
                    v-if="!generating && !videoPending && result.videoUrl"
                    text
                    size="small"
                    @click="handleRegenerate"
                    >重新生成</el-button
                  >
                  <el-button v-if="result.videoUrl" text size="small" @click="handleDownloadVideo"
                    >下载视频</el-button
                  >
                </div>
              </div>

              <div v-if="videoPending && result.videoUrl" class="video-refreshing">
                <div class="loading-dots sm"><span></span><span></span><span></span></div>
                <span>新视频生成中，完成后会自动替换当前结果</span>
              </div>

              <div class="result-body">
                <div v-if="result.videoUrl" class="video-player-wrap">
                  <video
                    :src="result.videoUrl"
                    controls
                    class="result-video"
                    :poster="result.coverUrl || undefined"
                  ></video>
                  <div class="video-download">
                    <a :href="result.videoUrl" target="_blank" rel="noopener">下载视频</a>
                  </div>
                </div>
                <div v-else-if="videoPending" class="video-pending">
                  <div class="loading-dots sm"><span></span><span></span><span></span></div>
                  <span>视频生成中，页面会自动刷新进度，完成后直接展示结果</span>
                </div>
              </div>

              <div v-if="result.content" class="result-block">
                <div class="block-label">生成描述</div>
                <div class="script-content">{{ result.content }}</div>
              </div>

              <ResultFeedback v-if="result.taskId && !generating" :task-id="result.taskId" />
            </div>
          </transition>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.ai-video-page {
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

.reference-upload {
  width: 100%;
}

/* 提示词优化 */
.prompt-input-wrap {
  width: 100%;
}

.prompt-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
  flex-wrap: wrap;
}

.prompt-options {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.optimized-prompt-card {
  margin-bottom: 20px;
  padding: 16px 18px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.06), rgba(77, 107, 254, 0.02));
  border: 1px solid rgba(77, 107, 254, 0.22);
  border-radius: 12px;
}

.op-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  flex-wrap: wrap;
  gap: 8px;
}

.op-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-primary);
}

.op-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.op-section {
  margin-bottom: 12px;
}

.op-section:last-child {
  margin-bottom: 0;
}

.op-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
}

.op-text {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.75;
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.7);
  border-radius: 8px;
  border: 1px solid rgba(77, 107, 254, 0.1);
  word-break: break-word;
}

.op-text-desc {
  color: var(--ds-text-tertiary);
  font-style: italic;
}

.upload-placeholder {
  width: 148px;
  height: 148px;
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--ds-text-secondary);
  cursor: pointer;
  transition: border-color 0.2s;
}

.upload-placeholder:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
}

.upload-plus {
  font-size: 28px;
  line-height: 1;
}

.upload-text {
  font-size: 13px;
}

.upload-preview {
  width: 148px;
  height: 148px;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--ds-border);
}

.upload-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.upload-remove {
  margin-top: 6px;
}

.upload-tip {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--ds-text-secondary);
}

.model-duration {
  margin-left: 8px;
  font-size: 12px;
  color: #52c41a;
  background: rgba(82, 196, 26, 0.1);
  padding: 2px 6px;
  border-radius: 4px;
}

.model-ratio {
  margin-left: 8px;
  font-size: 12px;
  color: #4d6bfe;
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 6px;
  border-radius: 4px;
}

.model-cost {
  margin-left: 8px;
  font-size: 12px;
  color: #faad14;
  background: rgba(250, 173, 20, 0.1);
  padding: 2px 6px;
  border-radius: 4px;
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
  border-top-color: var(--ds-primary);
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
  color: var(--ds-text);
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
  background: linear-gradient(90deg, var(--ds-primary), var(--ds-primary-light));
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
  color: var(--ds-primary);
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
  background: var(--ds-primary);
}

.stage-item.current .stage-dot {
  box-shadow: 0 0 0 4px rgba(77, 107, 254, 0.2);
}

.progress-tips {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.tip-icon {
  font-size: 14px;
}

.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
  overflow: hidden;
  word-break: break-word;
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

.result-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.result-body {
  min-height: 120px;
}

.video-player-wrap {
  width: 100%;
}

.result-video {
  width: 100%;
  border-radius: 12px;
  background: #000;
}

.video-download {
  margin-top: 12px;
}

.video-download a {
  color: var(--ds-primary);
  font-size: 14px;
  font-weight: 500;
}

.video-pending {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px 20px;
  background: rgba(77, 107, 254, 0.08);
  border-radius: 12px;
  font-size: 14px;
  color: var(--ds-primary);
  line-height: 1.6;
}

.video-refreshing {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  padding: 10px 14px;
  background: rgba(77, 107, 254, 0.06);
  border-radius: 10px;
  font-size: 13px;
  color: var(--ds-primary);
}

.video-failed-card {
  margin-bottom: 16px;
  padding: 18px 20px;
  background: #fff;
  border: 1px solid rgba(245, 87, 108, 0.35);
  border-radius: 14px;
  box-shadow: var(--ds-shadow);
}

.video-failed-title {
  font-size: 15px;
  font-weight: 700;
  color: #d94a5f;
  margin-bottom: 6px;
}

.video-failed-msg {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.7;
  margin-bottom: 12px;
}

.video-failed-actions {
  display: flex;
  gap: 10px;
}

.loading-dots {
  display: inline-flex;
  gap: 6px;
}

.loading-dots span {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--ds-primary);
  animation: dotPulse 1.4s infinite ease-in-out both;
}

.loading-dots span:nth-child(1) {
  animation-delay: -0.32s;
}
.loading-dots span:nth-child(2) {
  animation-delay: -0.16s;
}

.loading-dots.sm span {
  width: 6px;
  height: 6px;
}

@keyframes dotPulse {
  0%,
  80%,
  100% {
    transform: scale(0.6);
    opacity: 0.4;
  }
  40% {
    transform: scale(1);
    opacity: 1;
  }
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

.script-content {
  font-size: 14px;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  line-height: 1.85;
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

/* 创作模式Tab */
.create-mode-tabs {
  margin-bottom: 20px;
}
.create-mode-tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}
.create-mode-tabs :deep(.el-tabs__item) {
  font-size: 14px;
  font-weight: 600;
}
.tab-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

/* 电商模板结果 */
.ecommerce-result-card,
.viral-result-card {
  margin-top: 20px;
  padding: 20px;
  background: linear-gradient(135deg, rgba(255, 152, 0, 0.04), rgba(255, 152, 0, 0.01));
  border: 1px solid rgba(255, 152, 0, 0.2);
  border-radius: 12px;
}

.viral-result-card {
  background: linear-gradient(135deg, rgba(245, 87, 108, 0.04), rgba(245, 87, 108, 0.01));
  border-color: rgba(245, 87, 108, 0.2);
}

.er-header,
.vrs-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 8px;
}

.er-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.er-section,
.vr-section {
  margin-bottom: 16px;
}

.er-section:last-child,
.vr-section:last-child {
  margin-bottom: 0;
}

.er-label,
.vr-label {
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.er-text,
.vr-text {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.75;
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.7);
  border-radius: 8px;
  word-break: break-word;
}

.er-text-en {
  font-family: 'Consolas', 'Monaco', monospace;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.er-script,
.vrs-content {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.85;
  padding: 14px 16px;
  background: rgba(255, 255, 255, 0.8);
  border-radius: 10px;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 400px;
  overflow-y: auto;
}

.er-list,
.vr-list {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.85;
}

.er-list li,
.vr-list li {
  margin-bottom: 4px;
}

/* 爆款拆解 */
.vr-section-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 16px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border);
}

.vr-scripts {
  margin-top: 24px;
}

.vr-script-card {
  margin-bottom: 16px;
  padding: 16px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
}

.vr-script-card:last-child {
  margin-bottom: 0;
}

.vrs-version {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-primary);
}

.vrs-highlight {
  margin-top: 10px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  padding: 8px 12px;
  background: rgba(77, 107, 254, 0.05);
  border-radius: 6px;
}

.vrs-hl-label {
  font-weight: 600;
  color: var(--ds-primary);
}

.vrs-prompt {
  margin-top: 10px;
}

.vrs-content {
  margin-top: 10px;
}

/* 广告Agent */
.agent-redirect {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 48px 24px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.06), rgba(77, 107, 254, 0.01));
  border: 1px dashed rgba(77, 107, 254, 0.3);
  border-radius: 12px;
}

.agent-redirect-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.agent-redirect-title {
  font-size: 20px;
  font-weight: 700;
  color: #2b3a67;
  margin-bottom: 12px;
}

.agent-redirect-desc {
  font-size: 14px;
  color: #6b7280;
  line-height: 1.8;
  max-width: 460px;
  margin-bottom: 24px;
}

.agent-result-card {
  margin-top: 20px;
  padding: 20px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.05), rgba(77, 107, 254, 0.01));
  border: 1px solid rgba(77, 107, 254, 0.2);
  border-radius: 12px;
}

.ag-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
  flex-wrap: wrap;
  gap: 8px;
}

.ag-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.ag-tags {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.ag-block {
  margin-bottom: 24px;
}

.ag-block:last-child {
  margin-bottom: 0;
}

.ag-block-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 14px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border);
}

.ag-section {
  margin-bottom: 14px;
}

.ag-section:last-child {
  margin-bottom: 0;
}

.ag-label {
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.ag-text {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.75;
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.7);
  border-radius: 8px;
  word-break: break-word;
}

.ag-tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ag-copy-item {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
  padding: 12px 14px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
}

.ag-copy-item:last-child {
  margin-bottom: 0;
}

.ag-copy-text {
  flex: 1;
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.75;
  word-break: break-word;
}

.ag-script {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.85;
  padding: 14px 16px;
  background: rgba(255, 255, 255, 0.8);
  border-radius: 10px;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 400px;
  overflow-y: auto;
}

.ag-table {
  width: 100%;
}

.ag-table :deep(.cell) {
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 768px) {
  .progress-stages {
    flex-wrap: wrap;
    gap: 12px;
    justify-content: flex-start;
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
</style>
