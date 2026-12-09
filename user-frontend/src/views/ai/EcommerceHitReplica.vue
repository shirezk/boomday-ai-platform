<script setup>
import { computed, onMounted, reactive, ref, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import { getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { submitHitReplica, getHitReplica, retrySubTask } from '../../api/ecommerce'
import {
  useResultStats,
  scrollToForm,
  readCompressedImage,
  validateImageFile,
  parseSubTaskMeta
} from '../../composables/useEcommerceTask'
import EcommerceResultPanel from '../../components/ecommerce/EcommerceResultPanel.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { downloadUrl, downloadZip } from '../../utils/download'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const FEATURE_CODE = 'ecommerce:replica'
const SCENE_CODE = 'replica'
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

const DIMENSION_OPTIONS = [
  { label: '光影', value: 'lighting' },
  { label: '构图', value: 'composition' },
  { label: '配色', value: 'color' },
  { label: '装饰元素', value: 'decoration' },
  { label: '文案', value: 'copy' }
]
const DIMENSION_LABELS = {
  lighting: '光影',
  composition: '构图',
  color: '配色',
  decoration: '装饰元素',
  copy: '文案'
}

// 4张复刻图固定槽位
const SLOT_DEFS = [
  { key: 'replica1', label: '复刻图1' },
  { key: 'replica2', label: '复刻图2' },
  { key: 'replica3', label: '复刻图3' },
  { key: 'replica4', label: '复刻图4' }
]

const form = reactive({
  referenceImage: '',
  productImage: '',
  replicaDimensions: ['lighting', 'composition', 'color'],
  llmModelCode: '',
  imageModelCode: ''
})

// 后端每次提交只扣一次 featureCost，不按张数累加
const estimatedCost = computed(() => featureCost.value)
const isLowPoints = computed(
  () => points.value !== null && points.value < estimatedCost.value
)

// 提交时快照原图，避免用户后续更换图片导致对比区展示错位
const submittedImages = ref({ referenceImage: '', productImage: '' })

const handleImageChange = async (uploadFile, target) => {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (!file) return
  const error = validateImageFile(file)
  if (error) {
    ElMessage.error(error)
    return
  }
  try {
    // 参考图与商品图统一压缩后上传，降低请求体大小
    form[target] = await readCompressedImage(file)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e.message || '图片读取失败')
    }
  }
}

const handleReferenceRemove = () => {
  form.referenceImage = ''
}
const handleProductRemove = () => {
  form.productImage = ''
}

// 提交与轮询
const taskId = ref(null)
const submitting = ref(false)
const subTasks = ref([])
const { doneCount, failedCount, isGenerating } = useResultStats(subTasks, submitting)
const styleTags = ref([])
const styleSummary = ref('')
const pollTimer = ref(null)
const pollCount = ref(0)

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

// 风格分析结果只写入父任务 content，需从父任务结果中解析 styleAnalysis
const parseStyleAnalysis = (detail) => {
  const results = Array.isArray(detail?.results) ? detail.results : []
  const parentResult = results.find(
    (r) => typeof r?.content === 'string' && r.content.trim().startsWith('{')
  )
  if (!parentResult) return { tags: [], summary: '' }
  try {
    const obj = JSON.parse(parentResult.content)
    const style = obj?.styleAnalysis
    if (!style) return { tags: [], summary: '' }
    const groups = [
      style.lightingTags,
      style.compositionTags,
      style.colorTags,
      style.decorationTags,
      style.copyTags
    ]
    const tags = []
    groups.forEach((group) => {
      if (Array.isArray(group)) {
        group.forEach((t) => {
          if (t != null && String(t).trim()) tags.push(String(t).trim())
        })
      }
    })
    return {
      tags: Array.from(new Set(tags)),
      summary: typeof style.summary === 'string' ? style.summary : ''
    }
  } catch (e) {
    return { tags: [], summary: '' }
  }
}

const mapSubTasks = (detail) => {
  const list = detail?.subTasks || detail?.subTasksList || []
  return list.map((s, i) => {
    // 槽位名称优先取子任务 meta.type/meta.title，避免仅按索引映射
    const meta = parseSubTaskMeta(s)
    return {
      subTaskId: s.subTaskId || s.id || s.taskId,
      slotKey: meta.type || (SLOT_DEFS[i] ? SLOT_DEFS[i].key : `slot_${i}`),
      slotLabel: meta.title || (SLOT_DEFS[i] ? SLOT_DEFS[i].label : `复刻图${i + 1}`),
      status: (s.status || 'PENDING').toUpperCase(),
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
      const detail = await getHitReplica(taskId.value)
      const mapped = mapSubTasks(detail)
      subTasks.value = mapped
      const style = parseStyleAnalysis(detail)
      styleTags.value = style.tags
      styleSummary.value = style.summary
      if (isAllDone(mapped)) {
        stopPolling()
        ElMessage.success('复刻图生成已完成')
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
  if (!form.referenceImage) {
    ElMessage.error('请上传爆款参考图')
    return
  }
  if (!form.productImage) {
    ElMessage.error('请上传商品图')
    return
  }
  if (form.replicaDimensions.length === 0) {
    ElMessage.error('请至少选择 1 个复刻维度')
    return
  }
  if (isLowPoints.value) {
    ElMessage.error('积分余额不足，请充值后再提交')
    return
  }
  submitting.value = true
  stopPolling()
  subTasks.value = []
  styleTags.value = []
  styleSummary.value = ''
  taskId.value = null
  try {
    const data = await submitHitReplica({
      referenceImage: form.referenceImage,
      productImage: form.productImage,
      replicaDimensions: form.replicaDimensions,
      llmModelCode: form.llmModelCode,
      imageModelCode: form.imageModelCode
    })
    const id = data?.taskId || data?.id
    if (!id) {
      ElMessage.error('提交失败：未返回任务ID')
      return
    }
    taskId.value = id
    // 记录本次任务使用的原图快照
    submittedImages.value = {
      referenceImage: form.referenceImage,
      productImage: form.productImage
    }
    subTasks.value = SLOT_DEFS.map((d) => ({
      subTaskId: null,
      slotKey: d.key,
      slotLabel: d.label,
      status: 'PENDING',
      imageUrl: '',
      errorMsg: ''
    }))
    ElMessage.success('已提交，正在生成复刻图...')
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

// 下载单张复刻图
const downloadSingle = async (sub) => {
  if (!sub.imageUrl) return
  await downloadUrl(sub.imageUrl, `${sub.slotLabel || '复刻图'}.png`)
}

// 批量打包下载复刻图
const downloadAllZip = async () => {
  const urls = subTasks.value.filter((s) => s.imageUrl).map((s) => s.imageUrl)
  if (!urls.length) {
    ElMessage.warning('暂无可下载的复刻图')
    return
  }
  try {
    await downloadZip(urls, '爆款复刻图.zip')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '批量下载失败')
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
        <h1 class="section-title">爆款复刻</h1>
        <p class="section-subtitle">上传爆款参考图与商品图，AI 提取风格特征生成 4 张复刻图</p>
      </div>

      <div v-if="!featureEnabled" class="feature-disabled">功能暂未开放</div>
      <template v-else>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="estimatedCost"
          :enabled="featureEnabled"
          feature-label="爆款复刻（按次扣费，本次最多生成 4 张）"
        />

        <div class="content-grid">
          <section class="form-section">
            <div class="form-card">
              <el-form label-position="top">
                <div class="image-pair">
                  <el-form-item label="爆款参考图" required>
                    <el-upload
                      :auto-upload="false"
                      :show-file-list="false"
                      accept="image/jpeg,image/jpg,image/png,image/webp"
                      @change="(f) => handleImageChange(f, 'referenceImage')"
                    >
                      <div v-if="!form.referenceImage" class="upload-placeholder">
                        <span class="upload-plus">+</span>
                        <span class="upload-text">上传参考图</span>
                      </div>
                      <div v-else class="upload-preview">
                        <img :src="form.referenceImage" alt="参考图" />
                      </div>
                    </el-upload>
                    <el-button
                      v-if="form.referenceImage"
                      link
                      type="danger"
                      size="small"
                      @click="handleReferenceRemove"
                      >移除</el-button
                    >
                  </el-form-item>

                  <el-form-item label="商品图" required>
                    <el-upload
                      :auto-upload="false"
                      :show-file-list="false"
                      accept="image/jpeg,image/jpg,image/png,image/webp"
                      @change="(f) => handleImageChange(f, 'productImage')"
                    >
                      <div v-if="!form.productImage" class="upload-placeholder">
                        <span class="upload-plus">+</span>
                        <span class="upload-text">上传商品图</span>
                      </div>
                      <div v-else class="upload-preview">
                        <img :src="form.productImage" alt="商品图" />
                      </div>
                    </el-upload>
                    <el-button
                      v-if="form.productImage"
                      link
                      type="danger"
                      size="small"
                      @click="handleProductRemove"
                      >移除</el-button
                    >
                  </el-form-item>
                </div>

                <el-form-item label="复刻维度">
                  <el-checkbox-group v-model="form.replicaDimensions">
                    <el-checkbox v-for="d in DIMENSION_OPTIONS" :key="d.value" :label="d.value">{{
                      d.label
                    }}</el-checkbox>
                  </el-checkbox-group>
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
                    >{{ submitting ? '提交中...' : '生成复刻图' }}</el-button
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

                  <div v-if="styleTags.length > 0 || styleSummary" class="style-tags-card">
                    <div class="style-tags-title">风格特征</div>
                    <div v-if="styleSummary" class="style-summary">{{ styleSummary }}</div>
                    <div class="style-tags-cloud">
                      <el-tag
                        v-for="(t, i) in styleTags"
                        :key="i"
                        size="small"
                        effect="plain"
                        class="style-tag"
                        >{{ t }}</el-tag
                      >
                    </div>
                  </div>

                  <div
                    v-if="submittedImages.referenceImage || submittedImages.productImage"
                    class="compare-card"
                  >
                    <div class="compare-title">本次任务原图</div>
                    <div class="compare-grid">
                      <div v-if="submittedImages.referenceImage" class="compare-item">
                        <img :src="submittedImages.referenceImage" alt="参考图" />
                        <span class="compare-label">参考图</span>
                      </div>
                      <div v-if="submittedImages.productImage" class="compare-item">
                        <img :src="submittedImages.productImage" alt="商品图" />
                        <span class="compare-label">商品图</span>
                      </div>
                    </div>
                  </div>

                  <div class="result-toolbar">
                    <span class="result-title">复刻结果</span>
                    <el-button
                      v-if="subTasks.some((s) => s.imageUrl)"
                      size="small"
                      plain
                      @click="downloadAllZip"
                      >批量下载</el-button
                    >
                  </div>

                  <div class="image-grid">
                    <div v-for="sub in subTasks" :key="sub.slotKey" class="image-card">
                      <div class="card-header">
                        <span class="card-label">{{ sub.slotLabel }}</span>
                        <el-tag :type="statusType(sub.status)" size="small">{{
                          statusText(sub.status)
                        }}</el-tag>
                      </div>
                      <div class="card-body">
                        <img v-if="sub.imageUrl" :src="sub.imageUrl" :alt="sub.slotLabel" />
                        <div v-else-if="sub.status === 'FAILED'" class="card-failed">
                          <span>{{ sub.errorMsg || '生成失败' }}</span>
                        </div>
                        <div v-else class="card-loading">
                          <div class="spinner"></div>
                          <span>生成中...</span>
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
                        <el-button
                          v-if="sub.imageUrl"
                          size="small"
                          plain
                          @click="downloadSingle(sub)"
                          >下载</el-button
                        >
                      </div>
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
.image-pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.form-row {
  display: flex;
  gap: 16px;
}
.form-row .flex-1 {
  flex: 1;
}
.upload-placeholder {
  width: 100%;
  min-height: 160px;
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
  padding: 12px;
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
.upload-preview {
  width: 100%;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--ds-border);
}
.upload-preview img {
  width: 100%;
  max-height: 200px;
  object-fit: cover;
  display: block;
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
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.result-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
}
.style-tags-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 14px 16px;
  box-shadow: var(--ds-shadow);
}
.style-tags-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 10px;
}
.style-summary {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
  margin-bottom: 10px;
}
.style-tags-cloud {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.style-tag {
  font-size: 12px;
}
.compare-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 14px 16px;
  box-shadow: var(--ds-shadow);
}
.compare-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 10px;
}
.compare-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.compare-item {
  position: relative;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--ds-border);
}
.compare-item img {
  width: 100%;
  max-height: 220px;
  object-fit: cover;
  display: block;
}
.compare-label {
  position: absolute;
  top: 6px;
  left: 6px;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
}
.image-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
}
.image-card {
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  border-bottom: 1px solid var(--ds-border);
}
.card-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}
.card-body {
  aspect-ratio: 1 / 1;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  overflow: hidden;
}
.card-body img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.card-loading {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  color: var(--ds-text-tertiary);
  font-size: 12px;
}
.card-failed {
  color: #f5576c;
  font-size: 13px;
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
.card-actions {
  display: flex;
  gap: 8px;
  padding: 8px 10px;
  border-top: 1px solid var(--ds-border);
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
  .image-pair {
    grid-template-columns: 1fr;
  }
  .compare-grid {
    grid-template-columns: 1fr;
  }
  .image-grid {
    grid-template-columns: 1fr;
  }
}
</style>
