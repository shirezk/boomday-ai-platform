<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { generate, generateImagePrompt, getImageModels, getPoints } from '../../api/generate'
import { getUserTasks } from '../../api/task'
import { estimatePointsByFeature } from '../../api/points'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { useAuthStore } from '../../store/auth'
import { downloadUrl } from '../../utils/download'
import { formatDateTime } from '../../utils/datetime'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const formRef = ref(null)
const form = reactive({
  imageMode: 't2i',
  imagePrompt: '',
  referenceImage: '',
  imageModel: 'image-01',
  imageStyle: '',
  aspectRatio: '1:1',
  imageCount: 1
})

const rules = {
  imagePrompt: [{ required: true, message: '请输入图片描述提示词', trigger: 'blur' }]
}

const imageModelOptions = ref([])
const aspectRatioOptions = ['1:1', '16:9', '4:3', '3:2', '2:3', '3:4', '9:16', '21:9']
const styleOptions = [
  '摄影写实',
  '手绘插画',
  '3D渲染',
  '像素风',
  '国潮',
  '赛博朋克',
  '漫画',
  '元气',
  '中世纪',
  '水彩'
]

const availableAspectRatios = computed(() =>
  form.imageModel === 'image-01'
    ? aspectRatioOptions
    : aspectRatioOptions.filter((r) => r !== '21:9')
)

const currentImageModel = computed(() =>
  imageModelOptions.value.find((m) => m.modelName === form.imageModel)
)

// 功能积分消耗（基于功能编码）
const featureCost = ref(0)
const featureEnabled = ref(true)

const imageCountNum = computed(() => form.imageCount || 1)
const currentImageTotalCost = computed(() => featureCost.value * imageCountNum.value)

const points = ref(null)

// 余额不足时提前拦截，避免提交后才失败
const balanceInsufficient = computed(
  () => points.value !== null && currentImageTotalCost.value > 0 && points.value < currentImageTotalCost.value
)

// AI 代写提示词的积分消耗：点击前展示价格
const aiWriteCost = ref(0)
const loadAiWriteCost = async () => {
  try {
    const res = await estimatePointsByFeature('image_prompt_generate')
    aiWriteCost.value = res?.cost || 0
  } catch (e) {
    aiWriteCost.value = 0
  }
}

const referencePreview = computed(() => form.referenceImage || '')

watch(
  () => form.imageModel,
  (val) => {
    if (val !== 'image-01' && form.aspectRatio === '21:9') {
      form.aspectRatio = '1:1'
    }
    if (val !== 'image-01-live') {
      form.imageStyle = ''
    }
  }
)

watch(
  () => form.imageMode,
  (val) => {
    if (val !== 'i2i') {
      form.referenceImage = ''
    }
  }
)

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

const aiWriting = ref(false)
const aiGeneratedPrompt = ref('')
const showPromptPreview = ref(false)

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

// 获取功能积分消耗
const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('image:generate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    // 功能未开放时接口会返回403，此时设置 enabled=false
    featureEnabled.value = false
    featureCost.value = 0
  }
}

const handleAiWritePrompt = async () => {
  if (!requireFeature('image:generate')) return
  const desc = form.imagePrompt.trim()
  if (!desc) {
    ElMessage.warning('请先输入图片描述')
    return
  }
  aiWriting.value = true
  try {
    const data = await generateImagePrompt({ description: desc })
    aiGeneratedPrompt.value = data.prompt || ''
    showPromptPreview.value = true
    fetchPoints()
  } catch (e) {
    const msg =
      e && e.code === 'ECONNABORTED'
        ? 'AI 代写超时，请稍后重试'
        : e && e.message
          ? e.message
          : 'AI 代写失败'
    ElMessage.error(msg)
  } finally {
    aiWriting.value = false
  }
}

const handleUseAiPrompt = () => {
  if (aiGeneratedPrompt.value.trim()) {
    form.imagePrompt = aiGeneratedPrompt.value.trim()
    showPromptPreview.value = false
    aiGeneratedPrompt.value = ''
    ElMessage.success('已应用 AI 生成的提示词')
  }
}

const handleCancelAiPrompt = () => {
  showPromptPreview.value = false
  aiGeneratedPrompt.value = ''
}

const handleGenerate = () => {
  if (generating.value) return
  if (!requireFeature('image:generate')) return
  if (balanceInsufficient.value) {
    ElMessage.warning('积分余额不足，请先充值')
    return
  }
  formRef.value.validate(async (valid) => {
    if (!valid) return
    if (form.imageMode === 'i2i' && !form.referenceImage) {
      ElMessage.error('图生图模式请先上传参考图片')
      return
    }
    generating.value = true
    const payload = {
      brand: 'AI配图',
      platform: 'AI图片生成',
      withImage: true,
      imagePrompt: form.imagePrompt.trim() || undefined,
      imageParams: {
        model: form.imageModel,
        style: form.imageModel === 'image-01-live' ? form.imageStyle || undefined : undefined,
        aspectRatio: form.aspectRatio,
        n: form.imageCount
      }
    }
    if (form.imageMode === 'i2i') {
      payload.referenceImage = form.referenceImage
    }
    try {
      const data = await generate(payload)
      result.value = data
      fetchPoints()
    } catch (e) {
      const msg =
        e && e.code === 'ECONNABORTED'
          ? '生成超时，请稍后重试'
          : e && e.message
            ? e.message
            : '生成失败'
      ElMessage.error(msg)
    } finally {
      generating.value = false
    }
  })
}

const handleDownloadImage = async () => {
  if (result.value && result.value.imageUrls && result.value.imageUrls.length) {
    for (let i = 0; i < result.value.imageUrls.length; i++) {
      await downloadUrl(result.value.imageUrls[i], `AI配图-${i + 1}.png`)
    }
    ElMessage.success('已开始下载图片')
  }
}

const downloadSingle = async (url, index) => {
  await downloadUrl(url, `AI配图-${index + 1}.png`)
}

// 历史作品：按 AI 图片任务回看参数与结果
const historyVisible = ref(false)
const historyLoading = ref(false)
const historyList = ref([])

const openHistory = async () => {
  historyVisible.value = true
  historyLoading.value = true
  try {
    const res = await getUserTasks({
      current: 1,
      size: 12,
      platform: 'AI图片生成',
      status: 'SUCCESS',
      includeResults: true
    })
    historyList.value = (res && res.records) || []
  } catch (e) {
    historyList.value = []
  } finally {
    historyLoading.value = false
  }
}

const reuseHistoryPrompt = (item) => {
  if (!item) return
  if (item.imagePrompt) form.imagePrompt = item.imagePrompt
  historyVisible.value = false
  ElMessage.success('已回填历史提示词，可继续创作')
}

// 历史作品批量下载：聚合该任务下所有结果图片
const downloadHistoryImages = async (item) => {
  const urls = []
  ;(item?.results || []).forEach((r) => {
    ;(r.imageUrls || []).forEach((url) => urls.push(url))
  })
  if (!urls.length) {
    ElMessage.info('该历史任务暂无可下载图片')
    return
  }
  for (let i = 0; i < urls.length; i++) {
    await downloadUrl(urls[i], `AI配图-${item.id}-${i + 1}.png`)
  }
  ElMessage.success(`已开始下载 ${urls.length} 张图片`)
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  try {
    const imgModels = await getImageModels()
    imageModelOptions.value = (imgModels || []).map((m) => ({
      code: m.code,
      name: m.name,
      modelName: m.modelName,
      pointsCost: m.pointsCost
    }))
    if (
      imageModelOptions.value.length > 0 &&
      !imageModelOptions.value.some((m) => m.modelName === form.imageModel)
    ) {
      form.imageModel = imageModelOptions.value[0].modelName
    }
  } catch (e) {}
  fetchPoints()
  fetchFeatureCost()
  loadAiWriteCost()
})

useTemplatePrefill(form, { mapping: { style: '__ignore__' }, fallbackField: 'imagePrompt' })
</script>

<template>
  <div class="ai-image-page">
    <div class="page-inner">
      <section class="form-section">
        <div class="section-header">
          <h1 class="section-title">AI 配图</h1>
          <p class="section-subtitle">输入描述，AI 为你生成专属图片，支持文生图与图生图两种模式</p>
        </div>

        <div class="form-card">
          <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
            <el-form-item label="生成模式">
              <el-radio-group v-model="form.imageMode">
                <el-radio-button label="t2i">文生图</el-radio-button>
                <el-radio-button label="i2i">图生图</el-radio-button>
              </el-radio-group>
            </el-form-item>

            <el-form-item label="图片描述提示词" prop="imagePrompt">
              <el-input
                v-model="form.imagePrompt"
                type="textarea"
                :rows="4"
                placeholder="请输入图片描述，例如：一只坐在沙滩上的橘猫，写实摄影风格，黄昏光线"
                maxlength="1500"
                show-word-limit
              />
              <div class="ai-write-bar">
                <el-button
                  type="primary"
                  plain
                  :loading="aiWriting"
                  :disabled="generating"
                  @click="handleAiWritePrompt"
                >
                  {{
                    aiWriting
                      ? 'AI 代写中...'
                      : `AI 代写提示词${aiWriteCost > 0 ? `（${aiWriteCost} 积分）` : ''}`
                  }}
                </el-button>
                <span class="ai-write-tip"
                  >输入中文描述，AI 自动生成专业英文生图 prompt
                  {{ aiWriteCost > 0 ? `（消耗 ${aiWriteCost} 积分）` : '（免费）' }}</span
                >
              </div>
            </el-form-item>

            <transition name="fade">
              <div v-if="showPromptPreview" class="ai-prompt-preview">
                <div class="preview-header">
                  <span class="preview-title">AI 生成的提示词（可编辑）</span>
                  <div class="preview-actions">
                    <el-button size="small" :loading="aiWriting" @click="handleAiWritePrompt"
                      >重新生成</el-button
                    >
                    <el-button size="small" type="primary" @click="handleUseAiPrompt"
                      >使用此提示词</el-button
                    >
                    <el-button size="small" text type="danger" @click="handleCancelAiPrompt"
                      >取消</el-button
                    >
                  </div>
                </div>
                <el-input
                  v-model="aiGeneratedPrompt"
                  type="textarea"
                  :rows="5"
                  placeholder="AI 生成的英文 prompt"
                />
              </div>
            </transition>

            <el-form-item v-if="form.imageMode === 'i2i'" label="参考图片">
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
                <p class="upload-tip">支持 jpg/png，小于 10MB。模型将参考该图进行生成。</p>
              </div>
            </el-form-item>

            <div class="image-params">
              <div class="image-params-title">图片生成参数</div>
              <div class="form-row">
                <el-form-item label="图片模型" class="flex-1">
                  <el-select v-model="form.imageModel" style="width: 100%">
                    <el-option
                      v-for="m in imageModelOptions"
                      :key="m.modelName"
                      :label="m.name"
                      :value="m.modelName"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="宽高比" class="flex-1">
                  <el-select v-model="form.aspectRatio" style="width: 100%">
                    <el-option v-for="r in availableAspectRatios" :key="r" :label="r" :value="r" />
                  </el-select>
                </el-form-item>
              </div>
              <div class="form-row">
                <el-form-item label="生成数量" class="flex-1">
                  <el-input-number
                    v-model="form.imageCount"
                    :min="1"
                    :max="4"
                    style="width: 100%"
                  />
                </el-form-item>
                <el-form-item
                  v-if="form.imageModel === 'image-01-live'"
                  label="画风"
                  class="flex-1"
                >
                  <el-select
                    v-model="form.imageStyle"
                    placeholder="选择画风"
                    clearable
                    style="width: 100%"
                  >
                    <el-option v-for="s in styleOptions" :key="s" :label="s" :value="s" />
                  </el-select>
                </el-form-item>
              </div>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="currentImageTotalCost"
              :enabled="featureEnabled"
              :show-estimate="false"
            />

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
                  <span class="cost-label">图片生成</span>
                  <span class="cost-value"
                    >{{ featureCost }} 积分/张 × {{ imageCountNum }} 张 =
                    {{ currentImageTotalCost }} 积分</span
                  >
                </div>
              </div>
              <div class="cost-total">
                <span class="cost-total-label">预计总消耗</span>
                <span v-if="featureEnabled && featureCost > 0" class="cost-total-value"
                  >{{ currentImageTotalCost }} 积分</span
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
                :disabled="generating || balanceInsufficient"
                @click="handleGenerate"
              >
                {{
                  generating
                    ? '生成中...'
                    : balanceInsufficient
                      ? '积分不足，请先充值'
                      : '生成图片'
                }}
              </el-button>
            </el-form-item>
          </el-form>
        </div>
      </section>

      <section class="result-section">
        <div class="result-section-head">
          <el-button text size="small" @click="openHistory">历史作品</el-button>
        </div>
        <div v-if="!result && !generating" class="empty-state">
          <div class="empty-illustration">
            <svg viewBox="0 0 120 120" width="96" height="96" fill="none">
              <rect x="20" y="30" width="80" height="64" rx="10" fill="#faf2dd" />
              <circle cx="48" cy="54" r="8" fill="#e0bc7a" />
              <path
                d="M28 86l20-20 14 14 10-10 18 18"
                stroke="#d4a857"
                stroke-width="3"
                fill="none"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
              <circle cx="92" cy="40" r="10" fill="#d4a857" opacity="0.85" />
              <path
                d="M88 40l3 3 5-6"
                stroke="#fff"
                stroke-width="2"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
            </svg>
          </div>
          <p class="empty-title">尚未生成图片</p>
          <p class="empty-desc">填写左侧表单，点击生成即可在此查看结果</p>
        </div>

        <div v-if="generating" class="generating-progress">
          <div class="progress-header">
            <div class="progress-spinner"></div>
            <span class="progress-text">AI 正在创作图片中...</span>
          </div>
          <div class="progress-bar-track">
            <div class="progress-bar-fill"></div>
          </div>
          <div class="image-skeleton">
            <div v-for="i in form.imageCount" :key="i" class="img-skeleton-item"></div>
          </div>
        </div>

        <transition name="fade">
          <div v-if="result" class="result-card">
            <div class="result-toolbar">
              <span class="result-title">生成结果</span>
              <div class="result-actions">
                <el-button
                  v-if="result.imageUrls && result.imageUrls.length"
                  text
                  size="small"
                  @click="handleDownloadImage"
                  >下载全部</el-button
                >
                <el-button
                  text
                  size="small"
                  :loading="generating"
                  :disabled="generating || balanceInsufficient"
                  @click="handleGenerate"
                  >重新生成</el-button
                >
              </div>
            </div>
            <div v-if="result.imageUrls && result.imageUrls.length" class="image-list">
              <div v-for="(url, i) in result.imageUrls" :key="i" class="image-item">
                <el-image
                  :src="url"
                  :preview-src-list="result.imageUrls"
                  :initial-index="i"
                  fit="cover"
                  class="result-img"
                />
                <span class="download-single" @click="downloadSingle(url, i)">
                  <svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor">
                    <path d="M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z" />
                  </svg>
                </span>
              </div>
            </div>
            <div v-else class="panel-empty">暂无图片结果</div>
          </div>
        </transition>

        <el-dialog v-model="historyVisible" title="历史作品" width="min(720px, 94vw)">
          <div v-loading="historyLoading">
            <el-empty v-if="!historyLoading && !historyList.length" description="暂无历史作品" />
            <div v-else class="history-list">
              <div v-for="item in historyList" :key="item.id" class="history-item">
                <div class="history-head">
                  <span class="history-title">{{ item.imagePrompt || 'AI 配图' }}</span>
                  <span class="history-time">{{ formatDateTime(item.createTime) }}</span>
                </div>
                <div v-if="item.results && item.results.length" class="history-images">
                  <template v-for="(r, ri) in item.results" :key="ri">
                    <div v-for="(url, ui) in r.imageUrls || []" :key="ui" class="history-image">
                      <el-image :src="url" fit="cover" :preview-src-list="[url]" />
                      <el-button link type="primary" size="small" @click="downloadUrl(url, `AI配图-${item.id}-${ui + 1}.png`)"
                        >下载</el-button
                      >
                    </div>
                  </template>
                </div>
                <div class="history-actions">
                  <el-button size="small" @click="downloadHistoryImages(item)">全部下载</el-button>
                  <el-button size="small" type="primary" plain @click="reuseHistoryPrompt(item)"
                    >继续创作</el-button
                  >
                </div>
              </div>
            </div>
          </div>
        </el-dialog>
      </section>
    </div>
  </div>
</template>

<style scoped>
.ai-image-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-height: 520px;
  overflow: auto;
}

.history-item {
  padding: 12px;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 10px;
}
.history-actions {
  display: flex;
  gap: 8px;
  margin-top: 10px;
}

.history-head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  font-size: 13px;
  margin-bottom: 10px;
}

.history-title {
  font-weight: 600;
  color: var(--ds-text, #111827);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.history-time {
  flex-shrink: 0;
  color: var(--ds-text-tertiary, #9ca3af);
}

.history-images {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 10px;
}

.history-image {
  width: 120px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.history-image :deep(.el-image) {
  width: 120px;
  height: 90px;
  border-radius: 8px;
  overflow: hidden;
}

.page-inner {
  max-width: 1080px;
  margin: 0 auto;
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
  font-family: var(--ds-font-display);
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
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-lg);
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

.image-params {
  margin-bottom: 24px;
  padding: 18px 20px 2px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
}

.image-params-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 16px;
}

.reference-upload {
  width: 100%;
}

.upload-placeholder {
  width: 148px;
  height: 148px;
  border: 1px dashed var(--ds-border-strong);
  border-radius: var(--ds-radius);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--ds-text-secondary);
  cursor: pointer;
  transition: var(--ds-transition);
}

.upload-placeholder:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
  background: var(--el-color-primary-light-9);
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
  border-radius: var(--ds-radius);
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

.cost-summary {
  margin-bottom: 20px;
  padding: 16px 20px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.08), rgba(212, 168, 87, 0.02));
  border: 1px solid rgba(212, 168, 87, 0.22);
  border-radius: var(--ds-radius);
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

.cost-total {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px dashed rgba(212, 168, 87, 0.3);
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
  border-radius: var(--ds-radius) !important;
  box-shadow: 0 6px 18px -8px rgba(212, 168, 87, 0.6);
}

.generate-btn:hover {
  box-shadow: 0 12px 26px -10px rgba(212, 168, 87, 0.6);
}

.result-section {
  width: 100%;
}

.result-section-head {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 8px;
}

.empty-state {
  background: var(--ds-bg-elevated);
  border: 1px dashed var(--ds-border-strong);
  border-radius: var(--ds-radius-lg);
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
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-lg);
  padding: 24px 28px;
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
  border: 3px solid rgba(212, 168, 87, 0.2);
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
  background: var(--ds-bg-page);
  border-radius: 3px;
  overflow: hidden;
  margin-bottom: 20px;
}

.progress-bar-fill {
  height: 100%;
  border-radius: 3px;
  background: linear-gradient(90deg, var(--ds-primary), var(--ds-primary-light));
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

.image-skeleton {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
}

.img-skeleton-item {
  height: 240px;
  border-radius: var(--ds-radius);
  background: linear-gradient(
    90deg,
    var(--ds-bg-page) 25%,
    var(--ds-border) 37%,
    var(--ds-bg-page) 63%
  );
  background-size: 800px 100%;
  animation: shimmer 1.4s infinite linear;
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
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-lg);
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

.result-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.image-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
}

.image-item {
  position: relative;
  border-radius: var(--ds-radius);
  overflow: hidden;
  border: 1px solid var(--ds-border);
}

.result-img {
  width: 100%;
  height: auto;
  max-width: 100%;
  display: block;
}

.download-single {
  position: absolute;
  right: 8px;
  bottom: 8px;
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: rgba(26, 24, 20, 0.55);
  color: #fff;
  cursor: pointer;
  opacity: 0;
  transition: var(--ds-transition);
}

.image-item:hover .download-single {
  opacity: 1;
}

.download-single:hover {
  background: var(--ds-primary);
}

.panel-empty {
  padding: 24px;
  text-align: center;
  font-size: 14px;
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

.ai-write-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 10px;
  flex-wrap: wrap;
}

.ai-write-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.ai-prompt-preview {
  margin-bottom: 20px;
  padding: 16px 20px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  animation: fadeInUp 0.3s ease both;
}

.preview-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  flex-wrap: wrap;
  gap: 8px;
}

.preview-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
}

.preview-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

@media (max-width: 768px) {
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
  .image-list,
  .image-skeleton {
    grid-template-columns: 1fr;
  }
}
</style>
