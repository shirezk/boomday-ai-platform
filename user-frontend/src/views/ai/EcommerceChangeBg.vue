<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { submitChangeBg, getChangeBg } from '../../api/ecommerce'
import {
  useEcommerceTask,
  useResultStats,
  scrollToForm,
  readCompressedImage,
  validateImageFile
} from '../../composables/useEcommerceTask'
import EcommerceResultPanel from '../../components/ecommerce/EcommerceResultPanel.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const FEATURE_CODE = 'ecommerce:change_bg'
const SCENE_CODE = 'change_bg'
const MIN_COUNT = 1
const MAX_COUNT = 6

const SCENE_OPTIONS = [
  { value: 'home', label: '家居场景', desc: '木质台面与自然光' },
  { value: 'outdoor', label: '户外自然', desc: '绿植与阳光氛围' },
  { value: 'kitchen', label: '厨房场景', desc: '明亮干净的台面' },
  { value: 'office', label: '办公桌面', desc: '简洁办公氛围' },
  { value: 'solid', label: '纯色背景', desc: '无缝影棚底色' },
  { value: 'festival', label: '节日氛围', desc: '暖光与节庆元素' },
  { value: 'studio', label: '影棚光影', desc: '专业柔光箱布光' }
]
const ASPECT_RATIO_OPTIONS = ['1:1', '3:4', '4:3', '16:9']

const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)
const imageModelOptions = ref([])

const form = reactive({
  image: '',
  scene: 'home',
  customScene: '',
  aspectRatio: '1:1',
  count: 4,
  imageModelCode: ''
})

useTemplatePrefill(form, {
  ignore: ['userPrompt', 'prompt', 'imagePrompt'],
  fallbackField: 'customScene'
})

// 后端每次提交只扣一次 featureCost，不按张数累加
const estimatedCost = computed(() => featureCost.value)
const isLowPoints = computed(
  () => points.value !== null && points.value < estimatedCost.value
)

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
} = useEcommerceTask({ fetchDetail: getChangeBg, onFinished: () => fetchPoints() })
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
  if (form.count < MIN_COUNT || form.count > MAX_COUNT) {
    ElMessage.error(`生成张数需在 ${MIN_COUNT}-${MAX_COUNT} 之间`)
    return
  }
  if (isLowPoints.value) {
    ElMessage.error('积分余额不足，请充值后再提交')
    return
  }
  submitting.value = true
  try {
    const data = await submitChangeBg({
      image: form.image,
      scene: form.scene,
      customScene: form.customScene,
      aspectRatio: form.aspectRatio,
      count: form.count,
      imageModelCode: form.imageModelCode
    })
    const id = data?.taskId || data?.id
    if (!id) {
      ElMessage.error('提交失败：未返回任务ID')
      return
    }
    const placeholders = Array.from({ length: form.count }, (_, i) => ({
      subTaskId: null,
      slotKey: `change_bg_${i + 1}`,
      title: `换背景图${i + 1}`,
      status: 'PENDING',
      imageUrl: '',
      errorMsg: ''
    }))
    begin(id, placeholders)
    ElMessage.success('已提交，正在生成换背景图...')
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
        <h1 class="section-title">商品换背景</h1>
        <p class="section-subtitle">商品主体不变，一键替换拍摄背景，可按需生成 1-6 张商拍图</p>
      </div>

      <div v-if="!featureEnabled" class="feature-disabled">功能暂未开放</div>
      <template v-else>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="estimatedCost"
          :enabled="featureEnabled"
          :feature-label="`商品换背景（按次扣费，本次最多生成 ${form.count} 张）`"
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

                <el-form-item label="背景场景">
                  <el-select v-model="form.scene" style="width: 100%">
                    <el-option
                      v-for="s in SCENE_OPTIONS"
                      :key="s.value"
                      :label="`${s.label} · ${s.desc}`"
                      :value="s.value"
                    />
                  </el-select>
                </el-form-item>

                <el-form-item label="自定义场景描述（可选，填写后优先使用）">
                  <el-input
                    v-model="form.customScene"
                    type="textarea"
                    :rows="2"
                    maxlength="500"
                    placeholder="例如：暖色木纹台面，柔光，留白多，日系家居感"
                  />
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="生成比例" class="flex-1">
                    <el-select v-model="form.aspectRatio" style="width: 100%">
                      <el-option v-for="r in ASPECT_RATIO_OPTIONS" :key="r" :label="r" :value="r" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="生成张数" class="flex-1">
                    <el-input-number
                      v-model="form.count"
                      :min="MIN_COUNT"
                      :max="MAX_COUNT"
                      style="width: 100%"
                    />
                  </el-form-item>
                </div>

                <el-form-item label="图片模型">
                  <el-select v-model="form.imageModelCode" style="width: 100%">
                    <el-option v-for="m in imageModelOptions" :key="m.code" :label="m.name" :value="m.code" />
                  </el-select>
                </el-form-item>

                <el-form-item>
                  <el-button
                    type="primary"
                    class="generate-btn"
                    :loading="submitting"
                    :disabled="isLowPoints"
                    @click="handleSubmit"
                    >{{ submitting ? '提交中...' : `生成 ${form.count} 张换背景图` }}</el-button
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
                        @click="downloadAll('换背景图.zip')"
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
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
