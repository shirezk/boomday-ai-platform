<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { submitMultiView, getMultiView } from '../../api/ecommerce'
import {
  useEcommerceTask,
  useResultStats,
  scrollToForm,
  mapEcommerceSubTasks,
  readCompressedImage,
  validateImageFile
} from '../../composables/useEcommerceTask'
import EcommerceResultPanel from '../../components/ecommerce/EcommerceResultPanel.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const FEATURE_CODE = 'ecommerce:multi_view'
const SCENE_CODE = 'multi_view'
const LOW_POINTS_THRESHOLD = 10

const VIEW_OPTIONS = [
  { value: 'front', label: '正面' },
  { value: 'back', label: '背面' },
  { value: 'left', label: '左侧' },
  { value: 'right', label: '右侧' },
  { value: 'top', label: '顶部俯视' },
  { value: 'angle45', label: '45°俯视' },
  { value: 'low45', label: '45°仰视' },
  { value: 'detail', label: '局部细节' }
]
const ASPECT_RATIO_OPTIONS = ['1:1', '3:4', '4:3', '16:9']

const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)
const imageModelOptions = ref([])

const form = reactive({
  image: '',
  views: ['front', 'left', 'right', 'back'],
  aspectRatio: '1:1',
  imageModelCode: ''
})

// 后端每次提交只扣一次 featureCost，不按视角数累加
const estimatedCost = computed(() => featureCost.value)
const isLowPoints = computed(
  () => points.value !== null && points.value < estimatedCost.value
)

const mapDetail = (detail) =>
  mapEcommerceSubTasks(detail).sort((a, b) => a.sourceIndex - b.sourceIndex)

const {
  taskId,
  subTasks,
  submitting,
  retrying,
  begin,
  handleRetry,
  retryAllFailed,
  handleDownload,
  downloadAll,
  statusText,
  statusType
} = useEcommerceTask({ fetchDetail: getMultiView, mapDetail, onFinished: () => fetchPoints() })
const { doneCount, failedCount, isGenerating } = useResultStats(subTasks, submitting)

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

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

const handleImageChange = async (uploadFile) => {
  const file = uploadFile?.raw
  const error = validateImageFile(file)
  if (error) {
    ElMessage.error(error)
    return
  }
  try {
    form.image = await readCompressedImage(file)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e.message || '图片读取失败')
    }
  }
}

const handleSubmit = async () => {
  if (!requireFeature(FEATURE_CODE)) return
  if (!form.image) {
    ElMessage.error('请先上传商品图')
    return
  }
  if (form.views.length === 0) {
    ElMessage.error('请至少选择 1 个视角')
    return
  }
  if (isLowPoints.value) {
    ElMessage.error('积分余额不足，请充值后再提交')
    return
  }
  submitting.value = true
  try {
    const data = await submitMultiView({
      image: form.image,
      views: form.views,
      aspectRatio: form.aspectRatio,
      imageModelCode: form.imageModelCode
    })
    const id = data?.taskId || data?.id
    if (!id) {
      ElMessage.error('提交失败：未返回任务ID')
      return
    }
    const placeholders = form.views.map((view) => {
      const option = VIEW_OPTIONS.find((v) => v.value === view)
      return {
        subTaskId: null,
        slotKey: `multi_view_${view}`,
        title: `${option?.label || view}视角图`,
        status: 'PENDING',
        imageUrl: '',
        errorMsg: ''
      }
    })
    begin(id, placeholders)
    ElMessage.success('已提交，正在生成多视角图...')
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

// 单视角重生成：调用免费重试接口，不会再次全额扣费
const regeneratingView = ref(new Set())
const regenerateView = async (sub) => {
  if (!sub?.subTaskId) {
    ElMessage.warning('子任务ID不存在，请刷新后重试')
    return
  }
  if (regeneratingView.value.has(sub.subTaskId)) return
  try {
    await ElMessageBox.confirm(
      '将使用该视角的原提示词重新生成图片，重试不会重复扣费，是否继续？',
      '单视角重生成',
      {
        confirmButtonText: '开始重生成',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch (e) {
    return
  }
  regeneratingView.value.add(sub.subTaskId)
  try {
    await handleRetry(sub)
  } finally {
    regeneratingView.value.delete(sub.subTaskId)
  }
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  try {
    const models = await getImageModels()
    imageModelOptions.value = (models || []).map((m) => ({
      code: m.code,
      name: m.name,
      modelName: m.modelName
    }))
    if (imageModelOptions.value.length > 0) form.imageModelCode = imageModelOptions.value[0].code
  } catch (e) {}
  fetchPoints()
  fetchFeatureCost()
})
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">商品多视角图</h1>
        <p class="section-subtitle">上传一张商品图，按固定机位生成多视角图，最多 8 个视角</p>
      </div>

      <div v-if="!featureEnabled" class="feature-disabled">功能暂未开放</div>
      <template v-else>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="estimatedCost"
          :enabled="featureEnabled"
          :feature-label="`多视角图（按次扣费，本次最多生成 ${form.views.length || 1} 张）`"
        />

        <div class="content-grid">
          <section class="form-section">
            <div class="form-card">
              <el-form label-position="top">
                <el-form-item label="商品图片" required>
                  <div class="image-list">
                    <el-upload
                      v-if="!form.image"
                      :auto-upload="false"
                      :show-file-list="false"
                      accept="image/jpeg,image/jpg,image/png,image/webp"
                      @change="handleImageChange"
                    >
                      <div class="upload-placeholder">
                        <span class="upload-plus">+</span>
                        <span class="upload-text">上传商品图</span>
                      </div>
                    </el-upload>
                    <div v-else class="image-item">
                      <img :src="form.image" alt="商品图" />
                      <span class="image-remove" @click="form.image = ''">×</span>
                    </div>
                  </div>
                  <p class="upload-tip">支持 jpg/png/webp，单张不超过 10MB</p>
                </el-form-item>

                <el-form-item label="视角选择（多选）" required>
                  <el-checkbox-group v-model="form.views" class="view-group">
                    <el-checkbox v-for="v in VIEW_OPTIONS" :key="v.value" :value="v.value" :label="v.value">
                      {{ v.label }}
                    </el-checkbox>
                  </el-checkbox-group>
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="生成比例" class="flex-1">
                    <el-select v-model="form.aspectRatio" style="width: 100%">
                      <el-option v-for="r in ASPECT_RATIO_OPTIONS" :key="r" :label="r" :value="r" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="图片模型" class="flex-1">
                    <el-select v-model="form.imageModelCode" style="width: 100%">
                      <el-option v-for="m in imageModelOptions" :key="m.code" :label="m.name" :value="m.code" />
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
                    >{{ submitting ? '提交中...' : `生成 ${form.views.length || ''} 张视角图` }}</el-button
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
                    <span class="result-title">生成结果</span>
                    <div class="toolbar-right">
                      <span v-if="taskId" class="task-id">任务ID：{{ taskId }}</span>
                      <el-button
                        v-if="subTasks.some((s) => s.imageUrl)"
                        size="small"
                        plain
                        @click="downloadAll('多视角图.zip')"
                        >批量下载</el-button
                      >
                    </div>
                  </div>
                  <div class="image-grid">
                    <div v-for="sub in subTasks" :key="sub.slotKey" class="image-card">
                      <div class="card-header">
                        <span class="card-label">{{ sub.title }}</span>
                        <el-tag :type="statusType(sub.status)" size="small">{{ statusText(sub.status) }}</el-tag>
                      </div>
                      <div class="card-body">
                        <img v-if="sub.imageUrl" :src="sub.imageUrl" :alt="sub.title" />
                        <div v-else-if="sub.status === 'FAILED'" class="card-failed">
                          {{ sub.errorMsg || '生成失败' }}
                        </div>
                        <div v-else class="card-loading"><div class="spinner"></div><span>生成中...</span></div>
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
                          v-if="sub.status === 'SUCCESS' || sub.status === 'FAILED'"
                          size="small"
                          plain
                          :loading="regeneratingView.has(sub.subTaskId)"
                          @click="regenerateView(sub)"
                          >单视角重生成</el-button
                        >
                        <el-button v-if="sub.imageUrl" size="small" plain @click="handleDownload(sub)">下载</el-button>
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
.form-section,
.result-section {
  min-width: 0;
}
.form-card,
.result-card {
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
.view-group {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
}
.image-list {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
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
  gap: 8px;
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
  .image-grid {
    grid-template-columns: 1fr;
  }
}
</style>
