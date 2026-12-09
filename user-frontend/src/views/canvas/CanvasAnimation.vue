<script setup>
import { reactive, ref, computed, onMounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { generateCanvasAnimation } from '../../api/canvas'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { downloadBlob, safeFileName } from '../../utils/download'
const { requireFeature } = useFeaturePermission()
const points = ref(null)
const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}
const styleOptions = [
  { label: '现代科技', value: 'modern' },
  { label: '简约清新', value: 'minimal' },
  { label: '渐变梦幻', value: 'gradient' },
  { label: '像素风格', value: 'pixel' },
  { label: '赛博朋克', value: 'cyberpunk' },
  { label: '流体艺术', value: 'fluid' },
  { label: '几何图形', value: 'geometric' },
  { label: '自然风景', value: 'nature' }
]
const form = reactive({
  description: '',
  style: 'modern',
  width: 800,
  height: 600
})

useTemplatePrefill(form, { fallbackField: 'description' })

const generating = ref(false)
const result = ref(null)
const hasResult = ref(false)

// 本地历史记录：刷新后仍可回看参数与结果
const HISTORY_KEY = 'canvas_animation_history_v1'
const historyVisible = ref(false)
const canvasHistory = ref([])
const loadCanvasHistory = () => {
  try {
    const raw = localStorage.getItem(HISTORY_KEY)
    canvasHistory.value = raw ? JSON.parse(raw) : []
  } catch (e) {
    canvasHistory.value = []
  }
}
const saveCanvasHistory = (entry) => {
  canvasHistory.value = [entry, ...canvasHistory.value].slice(0, 10)
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(canvasHistory.value))
  } catch (e) {}
}
// 回填历史参数并恢复结果
const restoreCanvasHistory = (item) => {
  if (!item) return
  form.description = item.description || ''
  form.style = item.style || 'modern'
  form.width = item.width || 800
  form.height = item.height || 600
  result.value = item.result || null
  historyVisible.value = false
  ElMessage.success('已恢复历史动画')
}
loadCanvasHistory()
const featureCosts = ref({})
const featureCost = ref(0)
const featureEnabled = ref(true)
const showPreview = ref(false)
const activeTab = ref('full')
const canvasCost = computed(() => featureCosts.value['canvas_animate'] || 1)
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
    const res = await estimatePointsByFeature('canvas_animate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}
const handleGenerate = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('canvas_animate')) return
  if (!form.description.trim()) {
    ElMessage.warning('请输入动画描述')
    return
  }
  generating.value = true
  hasResult.value = true
  showPreview.value = false
  try {
    const data = await generateCanvasAnimation({
      description: form.description.trim(),
      style: form.style,
      width: form.width,
      height: form.height
    })
    result.value = data
    saveCanvasHistory({
      id: Date.now(),
      description: form.description.trim(),
      style: form.style,
      width: form.width,
      height: form.height,
      result: data,
      createTime: new Date().toLocaleString('zh-CN')
    })
    ElMessage.success('动画生成成功')
  } catch (e) {
    // 拦截器已统一提示时不再重复弹窗，且保留上一次成功结果
    if (!e.__notified) ElMessage.error(e.message || '生成失败')
  } finally {
    generating.value = false
  }
}
const handlePreview = () => {
  if (!result.value?.fullCode) {
    ElMessage.warning('暂无可预览的动画代码')
    return
  }
  showPreview.value = true
}

// 用 Blob 新窗口打开完整 HTML，避免 iframe 沙箱限制导致动画不执行
const openInNewWindow = () => {
  if (!result.value?.fullCode) {
    ElMessage.warning('暂无可预览的动画代码')
    return
  }
  const blob = new Blob([result.value.fullCode], { type: 'text/html;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  window.open(url, '_blank')
  setTimeout(() => URL.revokeObjectURL(url), 10000)
}
const copyCode = async () => {
  if (!result.value) return
  const code = result.value.fullCode || result.value.jsCode || ''
  try {
    await navigator.clipboard.writeText(code)
    ElMessage.success('代码已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败')
    }
  }
}
// 下载完整 HTML，可直接在浏览器打开或二次编辑
const downloadHtml = () => {
  if (!result.value?.fullCode) {
    ElMessage.warning('暂无可下载的动画代码')
    return
  }
  downloadBlob(
    new Blob([result.value.fullCode], { type: 'text/html;charset=utf-8' }),
    safeFileName(`canvas动画-${form.style}`, 'html')
  )
}
watch(result, () => {
  showPreview.value = false
})
fetchFeatureCosts()
fetchPoints()
fetchFeatureCost()
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">Canvas动画生成器</h1>
        <p class="section-subtitle">根据描述生成HTML5 Canvas动画代码，支持多种风格</p>
      </div>

      <div class="row">
        <div class="col-left">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <span class="card-title">动画需求</span>
            </template>

            <el-form label-position="top">
              <el-form-item label="动画风格">
                <el-select v-model="form.style" placeholder="动画风格" class="form-field-medium">
                  <el-option
                    v-for="opt in styleOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </el-form-item>

              <el-form-item label="画布尺寸">
                <div class="size-inputs">
                  <el-input-number
                    v-model="form.width"
                    :min="200"
                    :max="1920"
                    label="宽度"
                    style="width: 120px"
                  />
                  <span class="size-separator">x</span>
                  <el-input-number
                    v-model="form.height"
                    :min="200"
                    :max="1080"
                    label="高度"
                    style="width: 120px"
                  />
                </div>
              </el-form-item>

              <el-form-item label="动画描述">
                <el-input
                  v-model="form.description"
                  type="textarea"
                  :rows="6"
                  placeholder="请描述想要生成的动画效果，例如：

- 粒子漂浮动画
- 波浪流动效果
- 旋转的几何图形
- 星空背景
- 渐变色彩流动"
                  class="form-textarea"
                />
              </el-form-item>
            </el-form>

            <div v-if="generating" class="loading-inline">
              <div class="spinner"></div>
              <span>AI正在生成动画...</span>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="canvasCost"
              feature-label="Canvas动画"
              :enabled="featureEnabled"
            />

            <div class="action-row">
              <el-button
                type="primary"
                :loading="generating"
                :disabled="!featureEnabled"
                @click="handleGenerate"
              >
                {{ generating ? '生成中...' : '生成动画' }}
              </el-button>
              <el-button :disabled="!canvasHistory.length" @click="historyVisible = true"
                >历史记录（{{ canvasHistory.length }}）</el-button
              >
            </div>
          </el-card>
        </div>

        <div class="col-right">
          <el-card v-if="result" shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">动画代码</span>
                <div class="header-actions">
                  <el-button size="small" @click="handlePreview">预览动画</el-button>
                  <el-button size="small" @click="copyCode">复制代码</el-button>
                  <el-button size="small" type="primary" @click="downloadHtml"
                    >下载 HTML</el-button
                  >
                </div>
              </div>
            </template>

            <div v-if="result.description" class="result-summary">{{ result.description }}</div>

            <div v-if="result.effects && result.effects.length" class="effects-tags">
              <el-tag
                v-for="(effect, index) in result.effects"
                :key="index"
                size="small"
                class="effect-tag"
              >
                {{ effect.name }}
              </el-tag>
            </div>

            <el-tabs v-model="activeTab" type="card" class="code-tabs">
              <el-tab-pane label="完整代码" name="full">
                <pre class="code-block">{{ result.fullCode || '暂无完整代码' }}</pre>
              </el-tab-pane>
              <el-tab-pane label="HTML" name="html">
                <pre class="code-block">{{ result.htmlCode || '暂无HTML代码' }}</pre>
              </el-tab-pane>
              <el-tab-pane label="CSS" name="css">
                <pre class="code-block">{{ result.cssCode || '暂无CSS代码' }}</pre>
              </el-tab-pane>
              <el-tab-pane label="JS" name="js">
                <pre class="code-block">{{ result.jsCode || '暂无JavaScript代码' }}</pre>
              </el-tab-pane>
            </el-tabs>

            <div v-if="showPreview" class="preview-section">
              <div class="preview-head">
                <div class="preview-title">动画预览</div>
                <el-button size="small" plain @click="openInNewWindow">新窗口打开</el-button>
              </div>
              <iframe
                :srcdoc="result.fullCode"
                class="preview-frame"
                sandbox="allow-scripts allow-pointer-lock allow-downloads"
                title="动画预览"
              ></iframe>
            </div>
          </el-card>

          <el-card v-else shadow="never" class="panel-card empty-card">
            <div class="empty-state">
              <div class="empty-icon">🎨</div>
              <div class="empty-title">开始生成动画</div>
              <div class="empty-desc">描述您想要的动画效果，AI将为您生成Canvas动画代码</div>
            </div>
          </el-card>
        </div>
      </div>
    </div>

    <!-- 历史记录：本地保存最近 10 次生成 -->
    <el-dialog v-model="historyVisible" title="历史记录" width="min(560px, 94vw)">
      <el-empty v-if="!canvasHistory.length" description="暂无历史记录" />
      <ul v-else class="history-list">
        <li v-for="item in canvasHistory" :key="item.id" class="history-item">
          <div class="history-main">
            <div class="history-desc">{{ item.description || '未命名动画' }}</div>
            <div class="history-meta">
              <span>{{ item.width }}×{{ item.height }}</span>
              <span>{{ item.style }}</span>
              <span>{{ item.createTime }}</span>
            </div>
          </div>
          <el-button size="small" type="primary" plain @click="restoreCanvasHistory(item)"
            >恢复</el-button
          >
        </li>
      </ul>
    </el-dialog>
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
  max-width: 1100px;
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
}

.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}

.col-left,
.col-right {
  min-width: 0;
}

@media (max-width: 1024px) {
  .row {
    grid-template-columns: 1fr;
  }
}

.panel-card {
  border-radius: 16px;
  border: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow);
  animation: fadeInUp 0.5s ease both;
}

.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.form-field-medium {
  width: 200px;
}

.form-row {
  display: flex;
  gap: 12px;
  align-items: center;
}

.size-inputs {
  display: flex;
  align-items: center;
  gap: 8px;
}

.size-separator {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
}

.form-textarea {
  width: 100%;
}

.empty-hint {
  text-align: center;
  padding: 32px;
  color: var(--ds-text-tertiary);
}

.empty-card {
  border-style: dashed;
}

.empty-state {
  text-align: center;
  padding: 60px 20px;
}

.empty-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.empty-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary);
}

.loading-inline {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 0;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}

.spinner {
  width: 16px;
  height: 16px;
  border: 2px solid var(--ds-border);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.action-row {
  display: flex;
  gap: 8px;
  margin-top: 16px;
}

.result-summary {
  padding: 12px 16px;
  background: var(--ds-bg-page);
  border-radius: 8px;
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin-bottom: 16px;
  line-height: 1.6;
}

.effects-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 16px;
}

.effect-tag {
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
}

.code-tabs {
  margin-top: 8px;
}

.code-block {
  background: #1a1a2e;
  color: #e6e8f0;
  padding: 16px;
  border-radius: 10px;
  font-size: 12px;
  overflow-x: auto;
  margin: 0;
  max-height: 400px;
  overflow-y: auto;
  line-height: 1.6;
}

.preview-section {
  margin-top: 20px;
}

.preview-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.preview-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0;
}

.preview-frame {
  width: 100%;
  height: 440px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  display: block;
  background: #000;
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

/* 历史记录列表 */
.history-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.history-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
}

.history-desc {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  word-break: break-all;
}

.history-meta {
  display: flex;
  gap: 12px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
</style>
