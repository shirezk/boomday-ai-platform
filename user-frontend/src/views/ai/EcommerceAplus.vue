<script setup>
import { computed, onMounted, reactive, ref, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { submitAplusDetail, getAplusDetail, retrySubTask } from '../../api/ecommerce'
import {
  useResultStats,
  scrollToForm,
  readCompressedImage,
  validateImageFile,
  parseSubTaskMeta
} from '../../composables/useEcommerceTask'
import EcommerceResultPanel from '../../components/ecommerce/EcommerceResultPanel.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { downloadUrl } from '../../utils/download'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const FEATURE_CODE = 'ecommerce:aplus'
const SCENE_CODE = 'aplus'
const POLL_INTERVAL = 3000
// 图片生成耗时较长，轮询上限约 15 分钟
const POLL_MAX_TIMES = 300

const points = ref(null)
const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const featureCost = ref(0)
const featureEnabled = ref(true)
const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature(FEATURE_CODE)
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureEnabled.value = false
    featureCost.value = 0
  }
}

const llmModelOptions = ref([])
const imageModelOptions = ref([])

const MODULE_OPTIONS = [
  { label: '品牌故事', value: 'brand_story' },
  { label: '场景应用', value: 'scene_application' },
  { label: '对比展示', value: 'comparison' },
  { label: '特征解析', value: 'feature_analysis' }
]

const MODULE_LABELS = {
  brand_story: '品牌故事',
  scene_application: '场景应用',
  comparison: '对比展示',
  feature_analysis: '特征解析'
}

const form = reactive({
  images: [],
  title: '',
  sellingPoints: '',
  brand: '',
  modules: ['brand_story', 'scene_application'],
  llmModelCode: '',
  imageModelCode: ''
})

useTemplatePrefill(form, {
  ignore: ['userPrompt', 'prompt', 'imagePrompt'],
  fallbackField: 'sellingPoints'
})

// 后端每次提交只扣一次 featureCost，不按模块数累加
const estimatedCost = computed(() => featureCost.value)
const isLowPoints = computed(
  () => points.value !== null && points.value < estimatedCost.value
)

const handleImageChange = async (uploadFile) => {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (!file) return
  const error = validateImageFile(file)
  if (error) {
    ElMessage.error(error)
    return
  }
  if (form.images.length >= 5) {
    ElMessage.warning('最多上传 5 张商品图')
    return
  }
  // 图片较大时提示将自动压缩，确认后再读取
  if (file.size > 2 * 1024 * 1024) {
    try {
      await ElMessageBox.confirm('图片较大，将自动压缩后上传，是否继续？', '上传提示', {
        confirmButtonText: '继续上传',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch (e) {
      return
    }
  }
  try {
    const dataUrl = await readCompressedImage(file)
    form.images.push(dataUrl)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e.message || '图片读取失败')
    }
  }
}

const handleImageRemove = (index) => {
  form.images.splice(index, 1)
}

// 提交与轮询
const taskId = ref(null)
const submitting = ref(false)
const subTasks = ref([]) // [{ subTaskId, moduleKey, moduleLabel, status, copy, imageUrl }]
const { doneCount, failedCount, isGenerating } = useResultStats(subTasks, submitting)
const pollTimer = ref(null)
const pollCount = ref(0)

const parseResultField = (sub, fieldName) => {
  if (!sub || !Array.isArray(sub.results)) return ''
  for (const r of sub.results) {
    if (r && r[fieldName] != null && r[fieldName] !== '') return r[fieldName]
  }
  return ''
}

const parseImageUrls = (sub) => {
  if (!sub || !Array.isArray(sub.results)) return ''
  const r = sub.results.find((x) => x.resultType === 'image' || x.resultType === 'IMAGE')
  if (!r) return ''
  let urls = r.imageUrls
  if (typeof urls === 'string') {
    try {
      urls = JSON.parse(urls)
    } catch (e) {
      urls = []
    }
  }
  if (!Array.isArray(urls)) return ''
  return urls[0] || ''
}

const parseCopy = (sub) => {
  if (!sub || !Array.isArray(sub.results)) return ''
  const r = sub.results.find(
    (x) => x.resultType === 'text' || x.resultType === 'TEXT' || x.resultType === 'copy'
  )
  if (!r) return ''
  return r.content || r.text || r.copy || ''
}

const mapSubTasks = (detail) => {
  const list = detail?.subTasks || detail?.subTasksList || []
  return list.map((s, i) => {
    // 模块标识与标题优先取子任务 meta.type/meta.title
    const meta = parseSubTaskMeta(s)
    const moduleKey = meta.type || s.subType || form.modules[i] || `module_${i}`
    return {
      subTaskId: s.subTaskId || s.id || s.taskId,
      moduleKey,
      moduleLabel: meta.title || MODULE_LABELS[moduleKey] || s.moduleName || `模块${i + 1}`,
      status: (s.status || 'PENDING').toUpperCase(),
      // 文案优先取结果内容，其次取子任务 meta.copy（后端已写入）
      copy: parseCopy(s) || meta.copy || '',
      imageUrl: parseImageUrls(s),
      errorMsg: s.errorMsg || ''
    }
  })
}

const isAllDone = (list) => {
  if (!list || list.length === 0) return false
  return list.every((s) => s.status === 'SUCCESS' || s.status === 'FAILED')
}

const stopPolling = () => {
  if (pollTimer.value) {
    clearTimeout(pollTimer.value)
    pollTimer.value = null
  }
}

const startPolling = () => {
  stopPolling()
  pollCount.value = 0
  const tick = async () => {
    if (!taskId.value) return
    pollCount.value += 1
    try {
      const detail = await getAplusDetail(taskId.value)
      const mapped = mapSubTasks(detail)
      subTasks.value = mapped
      if (isAllDone(mapped)) {
        stopPolling()
        ElMessage.success('A+详情生成已完成')
        fetchPoints()
        return
      }
    } catch (e) {}
    if (pollCount.value >= POLL_MAX_TIMES) {
      stopPolling()
      // 超时后不把任务判为失败：后端可能仍在生成，仅提示稍后到任务历史查看
      ElMessage.warning('生成时间较长，后台可能仍在继续，可稍后到任务历史查看')
      return
    }
    pollTimer.value = setTimeout(tick, POLL_INTERVAL)
  }
  pollTimer.value = setTimeout(tick, POLL_INTERVAL)
}

const handleSubmit = async () => {
  if (!requireFeature(FEATURE_CODE)) return
  if (form.images.length === 0) {
    ElMessage.error('请至少上传 1 张商品图')
    return
  }
  if (!form.title.trim()) {
    ElMessage.error('请输入商品标题')
    return
  }
  if (form.modules.length === 0) {
    ElMessage.error('请至少选择 1 个模块')
    return
  }
  if (isLowPoints.value) {
    ElMessage.error('积分余额不足，请充值后再提交')
    return
  }
  submitting.value = true
  stopPolling()
  subTasks.value = []
  taskId.value = null
  try {
    const data = await submitAplusDetail({
      images: form.images,
      title: form.title.trim(),
      sellingPoints: form.sellingPoints,
      brand: form.brand,
      modules: form.modules,
      llmModelCode: form.llmModelCode,
      imageModelCode: form.imageModelCode
    })
    const id = data?.taskId || data?.id
    if (!id) {
      ElMessage.error('提交失败：未返回任务ID')
      return
    }
    taskId.value = id
    subTasks.value = form.modules.map((k) => ({
      subTaskId: null,
      moduleKey: k,
      moduleLabel: MODULE_LABELS[k] || k,
      status: 'PENDING',
      copy: '',
      imageUrl: '',
      errorMsg: ''
    }))
    ElMessage.success('已提交，正在生成A+详情...')
    startPolling()
    fetchPoints()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '提交失败')
    }
  } finally {
    submitting.value = false
  }
}

const retrying = ref(new Set())
const handleRetry = async (sub) => {
  if (!sub.subTaskId) {
    ElMessage.warning('子任务ID不存在，请稍后再试')
    return
  }
  if (retrying.value.has(sub.subTaskId)) return
  retrying.value.add(sub.subTaskId)
  try {
    await retrySubTask(sub.subTaskId)
    sub.status = 'RUNNING'
    sub.errorMsg = ''
    ElMessage.success('已重新提交，正在生成...')
    if (!pollTimer.value && taskId.value) startPolling()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '重试失败')
    }
  } finally {
    retrying.value.delete(sub.subTaskId)
  }
}

const retryAllFailed = async () => {
  const failedList = subTasks.value.filter((s) => s.status === 'FAILED' && s.subTaskId)
  for (const sub of failedList) {
    await handleRetry(sub)
  }
}

// 下载单个模块配图
const downloadImage = async (sub) => {
  if (!sub.imageUrl) return
  await downloadUrl(sub.imageUrl, `${sub.moduleLabel || 'A+详情'}-配图.png`)
}

// 复制模块文案，兼容非安全上下文
const copyText = async (sub) => {
  if (!sub.copy) return
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(sub.copy)
    } else {
      const ta = document.createElement('textarea')
      ta.value = sub.copy
      ta.style.position = 'fixed'
      ta.style.opacity = '0'
      document.body.appendChild(ta)
      ta.select()
      document.execCommand('copy')
      document.body.removeChild(ta)
    }
    ElMessage.success('文案已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择文案复制')
    }
  }
}

const statusText = (s) => {
  const map = { PENDING: '排队中', RUNNING: '生成中', SUCCESS: '已完成', FAILED: '生成失败' }
  return map[s] || s
}
const statusType = (s) => {
  const map = { PENDING: 'info', RUNNING: 'warning', SUCCESS: 'success', FAILED: 'danger' }
  return map[s] || 'info'
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  try {
    const [llmModels, imgModels] = await Promise.all([getLlmModels(), getImageModels()])
    llmModelOptions.value = (llmModels || []).map((m) => ({
      code: m.code,
      name: m.name,
      modelName: m.modelName,
      pointsCost: m.pointsCost
    }))
    imageModelOptions.value = (imgModels || []).map((m) => ({
      code: m.code,
      name: m.name,
      modelName: m.modelName,
      pointsCost: m.pointsCost
    }))
    if (llmModelOptions.value.length > 0) form.llmModelCode = llmModelOptions.value[0].code
    if (imageModelOptions.value.length > 0) form.imageModelCode = imageModelOptions.value[0].code
  } catch (e) {}
  fetchPoints()
  fetchFeatureCost()
})

onBeforeUnmount(() => {
  stopPolling()
})
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">A+详情</h1>
        <p class="section-subtitle">上传商品图，AI 自动生成亚马逊 A+ 详情页模块（文案 + 配图）</p>
      </div>

      <div v-if="!featureEnabled" class="feature-disabled">功能暂未开放</div>
      <template v-else>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="estimatedCost"
          :enabled="featureEnabled"
          :feature-label="`A+详情（按次扣费，本次最多生成 ${form.modules.length || 1} 张）`"
        />

        <div class="content-grid">
          <section class="form-section">
            <div class="form-card">
              <el-form label-position="top">
                <el-form-item label="商品图片（1-5张）" required>
                  <div class="image-list">
                    <el-upload
                      v-if="form.images.length < 5"
                      :auto-upload="false"
                      :show-file-list="false"
                      accept="image/jpeg,image/jpg,image/png,image/webp"
                      class="image-uploader"
                      @change="handleImageChange"
                    >
                      <div class="upload-placeholder">
                        <span class="upload-plus">+</span>
                        <span class="upload-text">上传商品图</span>
                      </div>
                    </el-upload>
                    <div v-for="(img, i) in form.images" :key="i" class="image-item">
                      <img :src="img" alt="商品图" />
                      <span v-if="i === 0" class="image-main-badge">首图</span>
                      <span class="image-remove" @click="handleImageRemove(i)">×</span>
                    </div>
                  </div>
                  <p class="upload-tip">
                    支持 jpg/jpeg/png/webp，单张不超过 10MB。当前生成使用第一张图作为主参考，其他图片仅作留档。
                  </p>
                </el-form-item>

                <el-form-item label="商品标题" required>
                  <el-input
                    v-model="form.title"
                    placeholder="请输入商品标题"
                    maxlength="200"
                    show-word-limit
                  />
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="品牌" class="flex-1">
                    <el-input v-model="form.brand" placeholder="请输入品牌名称" />
                  </el-form-item>
                  <el-form-item label="模块类型" class="flex-1">
                    <el-select
                      v-model="form.modules"
                      multiple
                      style="width: 100%"
                      placeholder="选择模块"
                    >
                      <el-option
                        v-for="m in MODULE_OPTIONS"
                        :key="m.value"
                        :label="m.label"
                        :value="m.value"
                      />
                    </el-select>
                  </el-form-item>
                </div>

                <el-form-item label="卖点文案">
                  <el-input
                    v-model="form.sellingPoints"
                    type="textarea"
                    :rows="3"
                    placeholder="请输入商品卖点（可选）"
                  />
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="LLM 模型" class="flex-1">
                    <el-select v-model="form.llmModelCode" style="width: 100%">
                      <el-option
                        v-for="m in llmModelOptions"
                        :key="m.code"
                        :label="m.name"
                        :value="m.code"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="图片模型" class="flex-1">
                    <el-select v-model="form.imageModelCode" style="width: 100%">
                      <el-option
                        v-for="m in imageModelOptions"
                        :key="m.code"
                        :label="m.name"
                        :value="m.code"
                      />
                    </el-select>
                  </el-form-item>
                </div>

                <el-form-item>
                  <el-button
                    type="primary"
                    class="generate-btn"
                    :loading="submitting"
                    :disabled="isLowPoints"
                    @click="handleSubmit"
                    >{{ submitting ? '提交中...' : '生成 A+ 详情' }}</el-button
                  >
                </el-form-item>
              </el-form>
            </div>
          </section>

          <section class="result-section">
            <EcommerceResultPanel
              :scene="SCENE_CODE"
              :has-result="subTasks.length > 0"
              :generating="isGenerating"
              :done-count="doneCount"
              :total-count="subTasks.length"
              :failed-count="failedCount"
              @retry-failed="retryAllFailed"
              @start-create="scrollToForm"
            >
              <template #result>
                <div class="result-list">
                  <div v-if="taskId" class="task-id-line">任务ID：{{ taskId }}</div>
                  <div v-for="sub in subTasks" :key="sub.moduleKey" class="module-card">
                    <div class="card-header">
                      <span class="card-label">{{ sub.moduleLabel }}</span>
                      <el-tag :type="statusType(sub.status)" size="small">{{
                        statusText(sub.status)
                      }}</el-tag>
                    </div>
                    <div class="card-body">
                      <div v-if="sub.imageUrl" class="card-image">
                        <img :src="sub.imageUrl" :alt="sub.moduleLabel" />
                      </div>
                      <div v-else-if="sub.status === 'FAILED'" class="card-failed">
                        {{ sub.errorMsg || '图片生成失败' }}
                      </div>
                      <div v-else class="card-loading">
                        <div class="spinner"></div>
                        <span>生成中...</span>
                      </div>
                      <div v-if="sub.copy" class="card-copy">{{ sub.copy }}</div>
                      <div
                        v-else-if="sub.status !== 'FAILED' && sub.status !== 'SUCCESS'"
                        class="card-copy-placeholder"
                      >
                        文案生成中...
                      </div>
                    </div>
                    <div class="card-actions">
                      <el-button
                        v-if="sub.status === 'FAILED'"
                        size="small"
                        type="primary"
                        plain
                        :loading="retrying.has(sub.subTaskId)"
                        @click="handleRetry(sub)"
                        >重试</el-button
                      >
                      <el-button v-if="sub.imageUrl" size="small" plain @click="downloadImage(sub)"
                        >下载配图</el-button
                      >
                      <el-button v-if="sub.copy" size="small" plain @click="copyText(sub)"
                        >复制文案</el-button
                      >
                    </div>
                  </div>
                </div>
              </template>
            </EcommerceResultPanel>
          </section>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.office-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}
.page-inner {
  max-width: 1200px;
  margin: 0 auto;
}
.section-header {
  margin-bottom: 20px;
}
.section-title {
  font-size: 28px;
  font-weight: 700;
  margin: 0 0 8px;
  color: var(--ds-text);
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.feature-disabled {
  padding: 60px 24px;
  text-align: center;
  color: var(--ds-text-tertiary);
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
}
.points-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 20px;
  padding: 8px 16px;
  background: rgba(212, 168, 87, 0.08);
  border-radius: 999px;
  font-size: 13px;
  color: var(--ds-primary-dark);
}
.points-pill.points-low {
  background: rgba(245, 87, 108, 0.1);
  border: 1px solid rgba(245, 87, 108, 0.35);
  color: #f5576c;
}
.points-value {
  font-weight: 700;
}
.points-cost {
  margin-left: 8px;
  opacity: 0.8;
}
.content-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
  align-items: start;
}
.form-section {
  min-width: 0;
}
.form-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
}
.form-card :deep(.el-form-item) {
  margin-bottom: 18px;
}
.form-card :deep(.el-form-item__label) {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  padding-bottom: 6px;
}
.form-row {
  display: flex;
  gap: 16px;
}
.form-row .flex-1 {
  flex: 1;
}
.image-list {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.image-uploader :deep(.el-upload) {
  width: auto;
}
.upload-placeholder {
  width: 120px;
  height: 120px;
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
  font-size: 26px;
  line-height: 1;
}
.upload-text {
  font-size: 12px;
}
.image-item {
  position: relative;
  width: 120px;
  height: 120px;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--ds-border);
}
.image-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.image-main-badge {
  position: absolute;
  left: 6px;
  bottom: 6px;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--ds-primary);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
}
.image-remove {
  position: absolute;
  top: 4px;
  right: 6px;
  width: 20px;
  height: 20px;
  line-height: 18px;
  text-align: center;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  border-radius: 50%;
  cursor: pointer;
  font-size: 14px;
}
.upload-tip {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.generate-btn {
  width: 100%;
  height: 46px;
  font-size: 15px;
  font-weight: 600;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  border: none !important;
  box-shadow: 0 4px 14px rgba(212, 168, 87, 0.28);
}
.result-section {
  min-width: 0;
}
.empty-state {
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 16px;
  padding: 56px 32px;
  text-align: center;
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
}
.task-id-line {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-mono);
  margin-bottom: 12px;
}
.result-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.module-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  overflow: hidden;
  box-shadow: var(--ds-shadow);
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--ds-border);
  background: var(--ds-bg-page);
}
.card-label {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
}
.card-body {
  padding: 16px;
}
.card-image {
  border-radius: 8px;
  overflow: hidden;
  margin-bottom: 12px;
}
.card-image img {
  width: 100%;
  display: block;
}
.card-loading {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 24px;
  color: var(--ds-text-tertiary);
  font-size: 12px;
}
.card-failed {
  color: #f5576c;
  font-size: 13px;
  padding: 24px;
  text-align: center;
}
.spinner {
  width: 22px;
  height: 22px;
  border: 2px solid rgba(212, 168, 87, 0.2);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.card-copy {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
  padding: 12px;
  background: var(--ds-bg-page);
  border-radius: 8px;
}
.card-copy-placeholder {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  padding: 8px 0;
}
.card-actions {
  padding: 8px 16px 12px;
  display: flex;
  gap: 8px;
}
@media (max-width: 1024px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 768px) {
  .office-page {
    padding: 24px 16px 60px;
  }
  .form-row {
    flex-direction: column;
    gap: 0;
  }
}
</style>
