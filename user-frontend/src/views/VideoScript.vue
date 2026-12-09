<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { generate, getLlmModels, getVideoModels, getPoints } from '../api/generate'
import { getFeaturePoints } from '../api/featurePoints'
import { getUserTaskDetail } from '../api/task'
import PointsEstimate from '../components/PointsEstimate.vue'
import { useAuthStore } from '../store/auth'
import { toHtml } from '../utils/markdown'
import { useFeaturePermission } from '../composables/useFeaturePermission'
import { useTemplatePrefill } from '../composables/useTemplatePrefill'
import { estimatePointsByFeature } from '../api/points'
import { downloadBlob, downloadUrl, safeFileName } from '../utils/download'

const { requireFeature } = useFeaturePermission()
const authStore = useAuthStore()
const router = useRouter()

const step = ref(1)
const points = ref(null)
const llmModels = ref([])
const featureCosts = ref({})

const featureCost = ref(0)
const featureEnabled = ref(true)
const videoFeatureCost = ref(0)
const videoFeatureEnabled = ref(true)

// 平台选项来自后端权限列表，避免展示后端不支持或用户无权限的平台
const platformOptions = computed(() => {
  const list = (authStore.platformPermissions || [])
    .map((item) => item.platform)
    .filter((p) => p && p !== 'AI图片生成' && p !== 'AI视频生成')
  return Array.from(new Set(list))
})
const durationOptions = ['15s', '30s', '60s']
const styleOptions = ['搞笑', '科普', '剧情']

const form = reactive({
  platform: '抖音',
  duration: '30s',
  topic: '',
  style: '搞笑',
  llmModel: ''
})

watch(
  platformOptions,
  (list) => {
    if (list.length && !list.includes(form.platform)) {
      form.platform = list[0]
    }
  },
  { immediate: true }
)

const videoModelOptions = ref([])
const generating = ref(false)
const scriptResult = ref(null)

const scriptHtml = computed(() =>
  scriptResult.value && scriptResult.value.content ? toHtml(scriptResult.value.content) : ''
)

const segments = computed(() => {
  if (!scriptResult.value || !scriptResult.value.content) return []
  return parseSegments(scriptResult.value.content)
})

// AI 未必按固定格式输出分镜，允许用户手动补充分镜后继续
const extraSegments = ref([])
const allSegments = computed(() => [...segments.value, ...extraSegments.value])

const addManualSegment = async () => {
  let description
  try {
    const result = await ElMessageBox.prompt('请输入分镜画面与口播描述', '手动新增分镜', {
      confirmButtonText: '添加',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：镜头1 近景，海边涂抹防晒霜，口播：夏天出门先防晒'
    })
    description = result.value
  } catch (e) {
    return
  }
  if (!description || !description.trim()) return
  const nextIndex = String(allSegments.value.length + 1)
  extraSegments.value.push({ index: nextIndex, content: description.trim(), manual: true })
  videoForm.segmentIndex = nextIndex
  videoForm.sceneDescription = description.trim()
  ElMessage.success('已添加分镜 ' + nextIndex)
}

const copyScript = async () => {
  const content = scriptResult.value?.content
  if (!content) return
  try {
    await navigator.clipboard.writeText(content)
    ElMessage.success('脚本已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择文本复制')
    }
  }
}

const downloadScript = () => {
  const content = scriptResult.value?.content
  if (!content) return
  downloadBlob(
    new Blob([content], { type: 'text/markdown;charset=utf-8' }),
    safeFileName(`${form.topic || '视频脚本'}-${form.platform}`, 'md')
  )
}

function parseSegments(content) {
  const lines = content
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean)
  const result = []
  for (const line of lines) {
    // Markdown 分镜表：| 分镜 | 时间 | 画面描述 | 口播文案 | 字幕 |
    const tableMatch = line.match(/^\|\s*(\d+)\s*\|\s*([^|]*)\|\s*([^|]*)\|\s*([^|]*)\|\s*([^|]*)\|/)
    if (tableMatch) {
      const [, index, time, visual, narration, subtitle] = tableMatch
      result.push({
        index,
        visual: visual.trim(),
        content: `时间 ${time.trim()}｜${visual.trim()}｜口播：${narration.trim()}｜字幕：${subtitle.trim()}`
      })
      continue
    }
    const m =
      line.match(/^[-*]?\s*(?:分镜|镜头|场景)?\s*(\d+)[.、:：]\s*(.+)$/) ||
      line.match(/^#{1,3}\s*(?:分镜|镜头|场景)?\s*(\d+)[.、:：]?\s*(.+)$/)
    if (m) {
      result.push({ index: m[1], content: m[2] })
    }
  }
  return result
}

const fetchVideoModels = async () => {
  try {
    const vidModels = await getVideoModels()
    videoModelOptions.value = (vidModels || []).map((m) => ({
      code: m.code,
      name: m.name,
      modelName: m.modelName,
      pointsCost: m.pointsCost
    }))
  } catch (e) {}
}

const fetchLlmModels = async () => {
  try {
    const models = await getLlmModels()
    llmModels.value = (models || []).map((m) => ({
      name: m.name,
      modelName: m.modelName,
      pointsCost: m.pointsCost
    }))
    if (!form.llmModel && llmModels.value.length) {
      form.llmModel = llmModels.value[0].modelName
    }
  } catch (e) {}
}

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCosts = async () => {
  try {
    const list = await getFeaturePoints()
    const map = {}
    ;(list || []).forEach((fp) => {
      if (fp && fp.featureCode) map[fp.featureCode] = fp.pointsCost || 0
    })
    featureCosts.value = map
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('marketing:generate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

const fetchVideoFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('video:generate')
    videoFeatureCost.value = res?.cost || 0
    videoFeatureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    videoFeatureCost.value = 0
    videoFeatureEnabled.value = false
  }
}

const handleGenerateScript = () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('video:script')) return
  if (!form.topic.trim()) {
    ElMessage.warning('请输入视频主题')
    return
  }
  generating.value = true
  scriptResult.value = null
  const payload = {
    brand: form.topic.trim(),
    platform: form.platform,
    taskType: 'video_script',
    userPrompt: `请为${form.platform}平台生成一个${form.duration}时长的视频脚本，主题：${form.topic.trim()}，风格：${form.style}。请以分镜表格形式输出，包含分镜编号、画面描述、口播文案、字幕。`,
    llmModel: form.llmModel || undefined
  }
  generate(payload)
    .then((data) => {
      scriptResult.value = data
      ElMessage.success('脚本生成成功')
      fetchPoints()
    })
    .catch((e) => {
      const msg =
        e && e.code === 'ECONNABORTED'
          ? '生成超时，请稍后重试'
          : e && e.message
            ? e.message
            : '生成失败'
      ElMessage.error(msg)
    })
    .finally(() => {
      generating.value = false
    })
}

const handleRegenerate = () => {
  handleGenerateScript()
}

const videoForm = reactive({
  segmentIndex: '',
  sceneDescription: '',
  videoModel: ''
})

const videoGenerating = ref(false)
const videoResult = ref(null)
const videoPending = ref(false)
const videoError = ref('')

// 脚本、分镜与视频任务本地暂存，刷新或切换步骤后仍可恢复
const STATE_KEY = 'video_script_state_v1'
const VIDEO_PENDING_KEY = 'video_script_pending_video'
let restoring = false
let videoPollTimer = null

const persistState = () => {
  try {
    localStorage.setItem(
      STATE_KEY,
      JSON.stringify({
        step: step.value,
        form: { ...form },
        scriptResult: scriptResult.value,
        extraSegments: extraSegments.value,
        videoForm: { ...videoForm },
        videoResult: videoResult.value
      })
    )
  } catch (e) {}
}

const restoreState = () => {
  try {
    const raw = localStorage.getItem(STATE_KEY)
    if (!raw) return
    const data = JSON.parse(raw)
    restoring = true
    if (data.form && typeof data.form === 'object') Object.assign(form, data.form)
    if (data.scriptResult) scriptResult.value = data.scriptResult
    if (Array.isArray(data.extraSegments)) extraSegments.value = data.extraSegments
    if (data.videoForm && typeof data.videoForm === 'object') Object.assign(videoForm, data.videoForm)
    if (data.videoResult) videoResult.value = data.videoResult
    if ([1, 2].includes(Number(data.step))) step.value = Number(data.step)
    // 已有异步任务时继续轮询；完成后自动恢复视频结果
    let pendingTaskId = ''
    try {
      const pending = JSON.parse(localStorage.getItem(VIDEO_PENDING_KEY) || 'null')
      pendingTaskId = (pending && pending.taskId) || ''
    } catch (e) {}
    if (!pendingTaskId && videoResult.value && videoResult.value.taskId && !videoResult.value.videoUrl) {
      pendingTaskId = videoResult.value.taskId
    }
    if (pendingTaskId) {
      videoPending.value = true
      pollVideoTask(pendingTaskId)
    }
    nextTick(() => {
      restoring = false
    })
  } catch (e) {
    restoring = false
  }
}

watch(
  [step, form, scriptResult, extraSegments, videoForm, videoResult],
  () => {
    if (restoring) return
    persistState()
  },
  { deep: true }
)

// 选择分镜时自动把画面描述带入视频生成输入
watch(
  () => videoForm.segmentIndex,
  (val) => {
    if (restoring || !val) return
    const seg = allSegments.value.find((s) => s.index === val)
    if (seg) videoForm.sceneDescription = seg.visual || seg.content || ''
  }
)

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
        if (data && data.videoUrl) {
          videoResult.value = { ...(videoResult.value || {}), ...data }
          videoError.value = ''
          ElMessage.success('视频生成完成')
          fetchPoints()
        }
        videoPending.value = false
        try {
          localStorage.removeItem(VIDEO_PENDING_KEY)
        } catch (e) {}
        return
      }
      if (task && task.status === 'FAILED') {
        videoPending.value = false
        videoError.value = '视频生成失败：' + (task.errorMsg || '未知原因')
        try {
          localStorage.removeItem(VIDEO_PENDING_KEY)
        } catch (e) {}
        ElMessage.error(videoError.value)
        return
      }
      if (attempt >= 180) {
        // 超时停止轮询，保留已有结果并给出后续入口
        videoPending.value = false
        videoError.value = '视频生成耗时较长，已停止等待，可到「任务历史」查看结果'
        try {
          localStorage.removeItem(VIDEO_PENDING_KEY)
        } catch (e) {}
        return
      }
      pollVideoTask(taskId, attempt + 1)
    } catch (e) {
      if (attempt < 180) {
        pollVideoTask(taskId, attempt + 1)
      } else {
        videoPending.value = false
        videoError.value = '查询视频任务失败，可到「任务历史」查看结果'
      }
    }
  }, 5000)
}

const goTaskHistory = () => {
  router.push('/history')
}

const selectedSegment = computed(() => {
  if (!videoForm.segmentIndex) return null
  return allSegments.value.find((s) => s.index === videoForm.segmentIndex) || null
})

const handleGenerateVideo = () => {
  if (!videoFeatureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('video:script')) return
  if (!videoForm.segmentIndex) {
    ElMessage.warning('请选择分镜')
    return
  }
  if (!videoForm.sceneDescription.trim()) {
    ElMessage.warning('请输入画面描述')
    return
  }
  if (!videoForm.videoModel) {
    ElMessage.warning('请选择视频模型')
    return
  }
  videoGenerating.value = true
  // 保留上一版视频结果，成功后再替换
  videoError.value = ''
  stopVideoPoll()
  try {
    localStorage.removeItem(VIDEO_PENDING_KEY)
  } catch (e) {}
  const payload = {
    brand: form.topic.trim(),
    platform: 'AI视频生成',
    taskType: 'video_generate',
    videoModel: videoForm.videoModel,
    imagePrompt: videoForm.sceneDescription.trim(),
    userPrompt: `基于分镜${videoForm.segmentIndex}生成视频，画面描述：${videoForm.sceneDescription.trim()}`,
    withImage: false,
    llmModel: form.llmModel || undefined
  }
  generate(payload)
    .then((data) => {
      if (data.videoUrl) {
        videoResult.value = data
        videoPending.value = false
        ElMessage.success('视频生成成功')
      } else if (data.taskId) {
        if (!videoResult.value || !videoResult.value.videoUrl) videoResult.value = data
        try {
          localStorage.setItem(VIDEO_PENDING_KEY, JSON.stringify({ taskId: data.taskId }))
        } catch (e) {}
        videoPending.value = true
        pollVideoTask(data.taskId)
        ElMessage.info('视频生成中，完成后会自动刷新结果，也可在「任务历史」中查看')
      } else {
        videoResult.value = data
        videoPending.value = false
      }
      fetchPoints()
    })
    .catch((e) => {
      const msg =
        e && e.code === 'ECONNABORTED'
          ? '生成超时，请稍后重试'
          : e && e.message
            ? e.message
            : '生成失败'
      videoError.value = msg
      ElMessage.error(msg)
    })
    .finally(() => {
      videoGenerating.value = false
    })
}

const handleDownloadVideo = async () => {
  if (!videoResult.value || !videoResult.value.videoUrl) return
  const name = safeFileName(`${form.topic || '视频'}-分镜${videoForm.segmentIndex || ''}`)
  await downloadUrl(videoResult.value.videoUrl, `${name}.mp4`)
}

const goStep = (n) => {
  step.value = n
}

onMounted(() => {
  // 先恢复本地暂存，刷新后继续查看脚本与视频任务
  restoreState()
  if (!authStore.userInfo) {
    try {
      authStore.fetchMe()
    } catch (e) {}
  }
  if (!authStore.platformPermissions || authStore.platformPermissions.length === 0) {
    try {
      authStore.fetchPlatformPermissions()
    } catch (e) {}
  }
  fetchVideoModels()
  fetchLlmModels()
  fetchPoints()
  fetchFeatureCosts()
  fetchFeatureCost()
  fetchVideoFeatureCost()
})

onBeforeUnmount(() => {
  stopVideoPoll()
})

useTemplatePrefill(form)
</script>

<template>
  <div class="video-script-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">视频脚本</h1>
        <p class="section-subtitle">生成视频分镜脚本，并可选生成对应视频片段</p>
      </div>

      <div class="stepper">
        <div
          class="step-item"
          :class="{ active: step >= 1, current: step === 1 }"
          @click="goStep(1)"
        >
          <span class="step-num">1</span>
          <span class="step-label">脚本生成</span>
        </div>
        <div class="step-line" :class="{ active: step >= 2 }"></div>
        <div
          class="step-item"
          :class="{ active: step >= 2, current: step === 2 }"
          @click="scriptResult && goStep(2)"
        >
          <span class="step-num">2</span>
          <span class="step-label">视频生成</span>
        </div>
      </div>

      <section v-if="step === 1" class="form-section">
        <div class="form-card">
          <div class="form-row">
            <div class="form-group flex-1">
              <label class="form-label">平台</label>
              <div class="option-grid">
                <div
                  v-for="p in platformOptions"
                  :key="p"
                  class="option-card"
                  :class="{ active: form.platform === p }"
                  @click="form.platform = p"
                >
                  <span class="option-name">{{ p }}</span>
                </div>
              </div>
            </div>
          </div>

          <div class="form-row">
            <div class="form-group flex-1">
              <label class="form-label">时长</label>
              <div class="option-grid">
                <div
                  v-for="d in durationOptions"
                  :key="d"
                  class="option-card"
                  :class="{ active: form.duration === d }"
                  @click="form.duration = d"
                >
                  <span class="option-name">{{ d }}</span>
                </div>
              </div>
            </div>
          </div>

          <div class="form-group">
            <label class="form-label">主题</label>
            <el-input
              v-model="form.topic"
              placeholder="请输入视频主题，例如：夏日防晒好物推荐"
              clearable
              maxlength="100"
              show-word-limit
            />
          </div>

          <div v-if="llmModels.length" class="form-group">
            <label class="form-label">LLM 模型</label>
            <el-select v-model="form.llmModel" placeholder="选择 LLM 模型" style="width: 100%">
              <el-option
                v-for="m in llmModels"
                :key="m.modelName"
                :label="m.name"
                :value="m.modelName"
              />
            </el-select>
          </div>

          <div class="form-row">
            <div class="form-group flex-1">
              <label class="form-label">风格</label>
              <div class="option-grid">
                <div
                  v-for="s in styleOptions"
                  :key="s"
                  class="option-card"
                  :class="{ active: form.style === s }"
                  @click="form.style = s"
                >
                  <span class="option-name">{{ s }}</span>
                </div>
              </div>
            </div>
          </div>

          <div v-if="videoModelOptions.length" class="form-group">
            <label class="form-label">视频模型（可选，用于第二步）</label>
            <el-select
              v-model="videoForm.videoModel"
              placeholder="选择视频模型"
              clearable
              style="width: 100%"
            >
              <el-option
                v-for="m in videoModelOptions"
                :key="m.modelName"
                :label="m.name"
                :value="m.modelName"
              />
            </el-select>
          </div>

          <PointsEstimate
            v-if="step === 1"
            :balance="points === null ? 0 : points"
            :cost="featureCost"
            :enabled="featureEnabled"
            feature-label="脚本生成"
          />

          <div style="display: flex; align-items: center; gap: 12px">
            <div style="flex: 1; display: flex; align-items: center; gap: 8px">
              <span v-if="!featureEnabled" class="warn-text">该功能暂未开放</span>
            </div>
            <el-button
              type="primary"
              class="primary-btn"
              :loading="generating"
              :disabled="!featureEnabled"
              @click="handleGenerateScript"
            >
              {{ generating ? '生成中...' : '生成脚本' }}
            </el-button>
          </div>
        </div>

        <div v-if="generating && !scriptResult" class="generating-progress">
          <div class="progress-header">
            <div class="progress-spinner"></div>
            <span class="progress-text">AI 正在创作脚本...</span>
          </div>
          <div class="progress-bar-track">
            <div class="progress-bar-fill indeterminate"></div>
          </div>
        </div>

        <transition name="fade">
          <div v-if="scriptResult" class="result-card">
            <div class="result-toolbar">
              <span class="result-title">脚本结果</span>
              <div class="result-actions">
                <el-button text size="small" @click="copyScript">复制</el-button>
                <el-button text size="small" @click="downloadScript">下载</el-button>
                <el-button text size="small" @click="handleRegenerate">重新生成</el-button>
                <el-button type="primary" size="small" @click="goStep(2)"
                  >下一步：生成视频</el-button
                >
              </div>
            </div>

            <div v-if="scriptHtml" class="markdown-body" v-html="scriptHtml"></div>
          </div>
        </transition>
      </section>

      <section v-if="step === 2" class="form-section">
        <div class="form-card">
          <div class="section-sub-title">选择分镜并生成视频</div>

          <div class="form-group">
            <label class="form-label">选择分镜</label>
            <el-select
              v-model="videoForm.segmentIndex"
              placeholder="请选择分镜，或手动新增"
              style="width: 100%"
            >
              <el-option
                v-for="seg in allSegments"
                :key="seg.index"
                :label="`分镜 ${seg.index}${seg.manual ? '（手动）' : ''}`"
                :value="seg.index"
              />
            </el-select>
            <div class="segment-add-row">
              <el-button size="small" @click="addManualSegment">+ 手动新增分镜</el-button>
              <span class="segment-add-hint"
                >脚本格式不规范未识别出分镜时，可手动补充后继续生成视频</span
              >
            </div>
            <p v-if="selectedSegment" class="segment-preview">{{ selectedSegment.content }}</p>
          </div>

          <div class="form-group">
            <label class="form-label">画面描述</label>
            <el-input
              v-model="videoForm.sceneDescription"
              type="textarea"
              :rows="4"
              placeholder="请输入画面描述，例如：夏日阳光下，一位女生在海边涂抹防晒霜，特写镜头"
              maxlength="500"
              show-word-limit
            />
          </div>

          <div class="form-group">
            <label class="form-label">视频模型</label>
            <el-select
              v-model="videoForm.videoModel"
              placeholder="选择视频模型"
              style="width: 100%"
            >
              <el-option
                v-for="m in videoModelOptions"
                :key="m.modelName"
                :label="m.name"
                :value="m.modelName"
              />
            </el-select>
          </div>

          <PointsEstimate
            v-if="step === 2"
            :balance="points === null ? 0 : points"
            :cost="videoFeatureCost"
            :enabled="videoFeatureEnabled"
            feature-label="视频生成"
          />

          <div style="display: flex; align-items: center; gap: 12px">
            <div style="flex: 1; display: flex; align-items: center; gap: 8px">
              <span v-if="!videoFeatureEnabled" class="warn-text">该功能暂未开放</span>
            </div>
            <el-button
              type="primary"
              class="primary-btn"
              :loading="videoGenerating"
              :disabled="!videoFeatureEnabled"
              @click="handleGenerateVideo"
            >
              {{ videoGenerating ? '生成中...' : '生成视频' }}
            </el-button>
          </div>
        </div>

        <div v-if="videoGenerating && !videoResult" class="generating-progress">
          <div class="progress-header">
            <div class="progress-spinner"></div>
            <span class="progress-text">AI 正在生成视频...</span>
          </div>
          <div class="progress-bar-track">
            <div class="progress-bar-fill indeterminate"></div>
          </div>
        </div>

        <!-- 任务失败/超时提示：保留旧结果并给出后续入口 -->
        <div v-if="videoError" class="video-error-card">
          <div class="video-error-title">视频生成未完成</div>
          <div class="video-error-msg">{{ videoError }}</div>
          <div class="video-error-actions">
            <el-button size="small" @click="goTaskHistory">去任务历史</el-button>
            <el-button
              type="primary"
              size="small"
              :loading="videoGenerating"
              @click="handleGenerateVideo"
              >重试</el-button
            >
          </div>
        </div>

        <transition name="fade">
          <div v-if="videoResult && (videoResult.videoUrl || videoPending)" class="result-card">
            <div class="result-toolbar">
              <span class="result-title">视频结果</span>
              <div class="result-actions">
                <el-button
                  v-if="videoResult.videoUrl"
                  text
                  size="small"
                  @click="handleDownloadVideo"
                  >下载视频</el-button
                >
              </div>
            </div>

            <div v-if="videoPending && videoResult.videoUrl" class="video-refreshing">
              <div class="loading-dots"><span></span><span></span><span></span></div>
              <span>新视频生成中，完成后会自动替换当前结果</span>
            </div>

            <div v-if="videoResult.videoUrl" class="video-preview">
              <video
                :src="videoResult.videoUrl"
                controls
                class="result-video"
                :poster="videoResult.coverUrl || undefined"
              ></video>
            </div>
            <div v-else-if="videoResult.taskId" class="video-pending">
              <div class="loading-dots"><span></span><span></span><span></span></div>
              <span>视频生成中，页面会自动刷新结果</span>
              <el-button size="small" text type="primary" @click="goTaskHistory"
                >去任务历史</el-button
              >
            </div>
          </div>
        </transition>
      </section>
    </div>
  </div>
</template>

<style scoped>
.video-script-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 860px;
  margin: 0 auto;
}

.section-header {
  margin-bottom: 24px;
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

.stepper {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 28px;
  animation: fadeInUp 0.5s ease 0.08s both;
}

.step-item {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}

.step-num {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
  background: var(--ds-bg-page);
  color: var(--ds-text-tertiary);
  border: 1px solid var(--ds-border);
  transition: var(--ds-transition);
}

.step-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  transition: var(--ds-transition);
}

.step-item.active .step-num {
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
  color: #fff;
  border-color: var(--ds-primary);
  box-shadow: 0 4px 12px -4px rgba(77, 107, 254, 0.5);
}

.step-item.active .step-label {
  color: var(--ds-text);
}

.step-item.current .step-label {
  color: var(--ds-primary);
}

.step-line {
  flex: 1;
  height: 2px;
  background: var(--ds-border);
  border-radius: 1px;
  transition: var(--ds-transition);
  max-width: 80px;
}

.step-line.active {
  background: var(--ds-primary);
}

.form-section {
  animation: fadeInUp 0.5s ease 0.16s both;
}

.form-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 28px;
  box-shadow: var(--ds-shadow);
}

.form-group {
  margin-bottom: 24px;
}

.form-label {
  display: block;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin-bottom: 8px;
}

.form-row {
  display: flex;
  gap: 20px;
  align-items: flex-start;
}

.flex-1 {
  flex: 1;
}

.option-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(100px, 1fr));
  gap: 12px;
  width: 100%;
}

.option-card {
  position: relative;
  padding: 12px;
  border: 1.5px solid var(--ds-border);
  border-radius: var(--ds-radius);
  background: #fff;
  cursor: pointer;
  transition: var(--ds-transition);
  text-align: center;
}

.option-card:hover {
  border-color: var(--ds-primary-light);
  background: var(--el-color-primary-light-9);
}

.option-card.active {
  border-color: var(--ds-primary);
  border-width: 2px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.08), rgba(77, 107, 254, 0.03));
  box-shadow: 0 4px 12px rgba(77, 107, 254, 0.18);
}

.option-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.option-card.active .option-name {
  color: var(--ds-primary);
}

.section-sub-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 20px;
}

.segment-preview {
  margin: 8px 0 0;
  padding: 10px 12px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  background: var(--ds-bg-page);
  border-radius: 8px;
  line-height: 1.6;
}

.segment-add-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 8px;
}

.segment-add-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.5;
}

.primary-btn {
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

.primary-btn:hover {
  background: linear-gradient(135deg, var(--ds-primary-light), var(--ds-primary)) !important;
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}

.generating-progress {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px 28px;
  margin-top: 16px;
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

.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  margin-top: 16px;
  box-shadow: var(--ds-shadow);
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

.segment-table-wrap {
  overflow-x: auto;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  margin-bottom: 16px;
}

.segment-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.segment-table th {
  background: #f7f8fc;
  color: var(--ds-text-secondary);
  font-weight: 600;
  text-align: left;
  padding: 10px 14px;
  border-bottom: 1px solid var(--ds-border);
}

.segment-table td {
  padding: 12px 14px;
  border-bottom: 1px solid var(--ds-border);
  color: var(--ds-text-secondary);
  line-height: 1.6;
  vertical-align: top;
}

.segment-table tr:last-child td {
  border-bottom: none;
}

.col-index {
  width: 80px;
  white-space: nowrap;
  font-weight: 600;
  color: var(--ds-primary);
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

.markdown-body :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 12px 0 16px;
  font-size: 13px;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--ds-border);
  padding: 8px 10px;
  text-align: left;
  vertical-align: top;
}

.markdown-body :deep(th) {
  background: #f7f8fc;
  font-weight: 600;
}

.video-preview {
  margin-top: 8px;
}

.result-video {
  width: 100%;
  border-radius: 12px;
  background: #000;
}

.video-pending {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px 20px;
  background: var(--el-color-primary-light-9);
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
  background: var(--el-color-primary-light-9);
  border-radius: 10px;
  font-size: 13px;
  color: var(--ds-primary);
}

.video-error-card {
  margin-top: 16px;
  padding: 18px 20px;
  background: #fff;
  border: 1px solid rgba(245, 87, 108, 0.35);
  border-radius: 14px;
  box-shadow: var(--ds-shadow);
}

.video-error-title {
  font-size: 15px;
  font-weight: 700;
  color: #d94a5f;
  margin-bottom: 6px;
}

.video-error-msg {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.7;
  margin-bottom: 12px;
}

.video-error-actions {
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
  .stepper {
    gap: 8px;
  }
  .step-line {
    max-width: 40px;
  }
}
</style>
