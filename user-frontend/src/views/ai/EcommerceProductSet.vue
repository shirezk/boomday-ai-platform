<script setup>
import { computed, onMounted, reactive, ref, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import {
  submitProductSet,
  getProductSet,
  aiWriteSellingPoints,
  retrySubTask
} from '../../api/ecommerce'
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

const FEATURE_CODE = 'ecommerce:product_set'
const SCENE_CODE = 'product_set'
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

const PLATFORM_OPTIONS = [
  '淘宝',
  '天猫',
  '1688',
  '京东',
  '亚马逊',
  '速卖通',
  'Shopee',
  '小红书',
  '抖音'
]
const MARKET_OPTIONS = [
  { label: '中国大陆', value: 'CN' },
  { label: '北美', value: 'NA' },
  { label: '欧洲', value: 'EU' },
  { label: '东南亚', value: 'SEA' },
  { label: '中东', value: 'ME' },
  { label: '日韩', value: 'JP_KR' },
  { label: '全球', value: 'GLOBAL' }
]
const LANGUAGE_OPTIONS = [
  { label: '中文', value: 'zh' },
  { label: '英文', value: 'en' },
  { label: '日文', value: 'ja' },
  { label: '韩文', value: 'ko' },
  { label: '法文', value: 'fr' },
  { label: '德文', value: 'de' },
  { label: '西班牙文', value: 'es' }
]
const ASPECT_RATIO_OPTIONS = [
  { label: '1:1', value: '1:1' },
  { label: '3:4', value: '3:4' },
  { label: '4:3', value: '4:3' },
  { label: '16:9', value: '16:9' }
]

// 7张套图固定槽位
const SLOT_DEFS = [
  { key: 'main', label: '主图' },
  { key: 'white', label: '白底图' },
  { key: 'scene1', label: '场景图1' },
  { key: 'scene2', label: '场景图2' },
  { key: 'detail1', label: '细节图1' },
  { key: 'detail2', label: '细节图2' },
  { key: 'selling', label: '卖点图' }
]

const form = reactive({
  images: [],
  productName: '',
  targetPlatform: '淘宝',
  targetMarket: 'CN',
  language: 'zh',
  aspectRatio: '1:1',
  sellingPoints: '',
  llmModelCode: '',
  imageModelCode: ''
})

// 任务历史/最近使用回到原工具时回填卖点等参数
useTemplatePrefill(form, {
  mapping: {
    platform: '__ignore__',
    taskType: '__ignore__',
    brand: '__ignore__',
    topic: '__ignore__',
    hotTopic: '__ignore__'
  },
  ignore: ['userPrompt', 'prompt', 'imagePrompt', 'scene'],
  labelMap: { category: '商品品类', style: '风格' },
  fallbackField: 'sellingPoints'
})

// 后端每次提交只扣一次 featureCost，不按张数累加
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
  if (form.images.length >= 3) {
    ElMessage.warning('最多上传 3 张商品图')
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

// AI帮写卖点
const writingPoints = ref(false)
const aiWriteCost = ref(0)
const loadAiWriteCost = async () => {
  try {
    const res = await estimatePointsByFeature('ecommerce:ai_write')
    aiWriteCost.value = res?.cost || 0
  } catch (e) {
    aiWriteCost.value = 0
  }
}
const handleAiWrite = async () => {
  if (writingPoints.value) return
  if (form.images.length === 0) {
    ElMessage.warning('请先上传商品图')
    return
  }
  writingPoints.value = true
  try {
    const text = await aiWriteSellingPoints({
      images: form.images,
      // 商品名称由用户填写；留空交由后端根据图片推断，不能把目标平台当商品名
      productName: form.productName.trim() || undefined,
      targetPlatform: form.targetPlatform,
      featureCode: FEATURE_CODE,
      llmModelCode: form.llmModelCode
    })
    form.sellingPoints = typeof text === 'string' ? text : text?.sellingPoints || ''
    fetchPoints()
    ElMessage.success('卖点已生成')
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || 'AI帮写失败')
    }
  } finally {
    writingPoints.value = false
  }
}

// 提交与轮询
const taskId = ref(null)
const submitting = ref(false)
const subTasks = ref([]) // [{ subTaskId, slotKey, slotLabel, status, imageUrl }]
const { doneCount, failedCount, isGenerating } = useResultStats(subTasks, submitting)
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

const mapSubTasks = (detail) => {
  const list = detail?.subTasks || detail?.subTasksList || []
  return list.map((s, i) => {
    // 槽位名称优先取子任务 meta.type/meta.title，避免仅按索引映射
    const meta = parseSubTaskMeta(s)
    return {
      subTaskId: s.subTaskId || s.id || s.taskId,
      slotKey: meta.type || (SLOT_DEFS[i] ? SLOT_DEFS[i].key : `slot_${i}`),
      slotLabel: meta.title || (SLOT_DEFS[i] ? SLOT_DEFS[i].label : `图片${i + 1}`),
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
      const detail = await getProductSet(taskId.value)
      const mapped = mapSubTasks(detail)
      subTasks.value = mapped
      if (isAllDone(mapped)) {
        stopPolling()
        ElMessage.success('套图生成已完成')
        fetchPoints()
        return
      }
    } catch (e) {
      // 静默错误，继续轮询
    }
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
  if (isLowPoints.value) {
    ElMessage.error('积分余额不足，请充值后再提交')
    return
  }
  submitting.value = true
  stopPolling()
  subTasks.value = []
  taskId.value = null
  try {
    const data = await submitProductSet({
      images: form.images,
      targetPlatform: form.targetPlatform,
      targetMarket: form.targetMarket,
      language: form.language,
      aspectRatio: form.aspectRatio,
      sellingPoints: form.sellingPoints,
      llmModelCode: form.llmModelCode,
      imageModelCode: form.imageModelCode
    })
    const id = data?.taskId || data?.id
    if (!id) {
      ElMessage.error('提交失败：未返回任务ID')
      return
    }
    taskId.value = id
    // 初始化占位卡片
    subTasks.value = SLOT_DEFS.map((d) => ({
      subTaskId: null,
      slotKey: d.key,
      slotLabel: d.label,
      status: 'PENDING',
      imageUrl: '',
      errorMsg: ''
    }))
    ElMessage.success('已提交，正在生成套图...')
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
    // 若轮询已停止，重新启动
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

const handleDownload = async (sub) => {
  if (!sub.imageUrl) return
  await downloadUrl(sub.imageUrl, `${sub.slotLabel || 'image'}.jpg`)
}

// 批量打包下载套图
const downloadAllZip = async () => {
  const urls = subTasks.value.filter((s) => s.imageUrl).map((s) => s.imageUrl)
  if (!urls.length) {
    ElMessage.warning('暂无可下载的图片')
    return
  }
  try {
    await downloadZip(urls, '商品套图.zip')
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
  loadAiWriteCost()
})

onBeforeUnmount(() => {
  stopPolling()
})
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">商品套图</h1>
        <p class="section-subtitle">上传商品图，AI 一键生成 7 张标准电商套图</p>
      </div>

      <div v-if="!featureEnabled" class="feature-disabled">功能暂未开放</div>
      <template v-else>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="estimatedCost"
          :enabled="featureEnabled"
          feature-label="商品套图（按次扣费，本次最多生成 7 张）"
        />

        <div class="content-grid">
          <section class="form-section">
            <div class="form-card">
              <el-form label-position="top">
                <el-form-item label="商品图片（1-3张）" required>
                  <div class="image-list">
                    <el-upload
                      v-if="form.images.length < 3"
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

                <el-form-item label="商品名称（可选，留空由 AI 根据图片推断）">
                  <el-input
                    v-model="form.productName"
                    placeholder="例如：智能保温杯"
                    maxlength="60"
                    show-word-limit
                  />
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="目标平台" class="flex-1">
                    <el-select v-model="form.targetPlatform" style="width: 100%">
                      <el-option v-for="p in PLATFORM_OPTIONS" :key="p" :label="p" :value="p" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="目标市场" class="flex-1">
                    <el-select v-model="form.targetMarket" style="width: 100%">
                      <el-option
                        v-for="m in MARKET_OPTIONS"
                        :key="m.value"
                        :label="m.label"
                        :value="m.value"
                      />
                    </el-select>
                  </el-form-item>
                </div>

                <div class="form-row">
                  <el-form-item label="输出语言" class="flex-1">
                    <el-select v-model="form.language" style="width: 100%">
                      <el-option
                        v-for="l in LANGUAGE_OPTIONS"
                        :key="l.value"
                        :label="l.label"
                        :value="l.value"
                      />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="输出比例" class="flex-1">
                    <el-select v-model="form.aspectRatio" style="width: 100%">
                      <el-option
                        v-for="a in ASPECT_RATIO_OPTIONS"
                        :key="a.value"
                        :label="a.label"
                        :value="a.value"
                      />
                    </el-select>
                  </el-form-item>
                </div>

                <el-form-item label="卖点文案">
                  <div class="selling-wrap">
                    <el-input
                      v-model="form.sellingPoints"
                      type="textarea"
                      :rows="3"
                      placeholder="请输入商品卖点，可点击右侧 AI 帮写"
                    />
                    <el-button
                      type="primary"
                      plain
                      :loading="writingPoints"
                      :disabled="writingPoints || submitting"
                      class="ai-write-btn"
                      @click="handleAiWrite"
                      >✨ AI 帮写{{ aiWriteCost > 0 ? `（${aiWriteCost} 积分）` : '' }}</el-button
                    >
                  </div>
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
                    >{{ submitting ? '提交中...' : '生成套图' }}</el-button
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
                <div class="result-card">
                  <div class="result-toolbar">
                    <span class="result-title">套图结果</span>
                    <div class="toolbar-right">
                      <span v-if="taskId" class="task-id">任务ID：{{ taskId }}</span>
                      <el-button
                        v-if="subTasks.some((s) => s.imageUrl)"
                        size="small"
                        plain
                        @click="downloadAllZip"
                        >批量下载</el-button
                      >
                    </div>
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
                        <el-button v-if="sub.imageUrl" size="small" plain @click="handleDownload(sub)"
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
  align-items: stretch;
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
.upload-tip {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.selling-wrap {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ai-write-btn {
  align-self: flex-end;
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
.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 20px;
  box-shadow: var(--ds-shadow);
}
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  gap: 12px;
}
.result-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.task-id {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-mono);
}
.image-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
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
  .image-grid {
    grid-template-columns: repeat(2, 1fr);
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
  .image-grid {
    grid-template-columns: 1fr;
  }
}
</style>
