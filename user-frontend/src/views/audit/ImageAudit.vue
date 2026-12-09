<script setup>
import { ref, computed, reactive, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'
import { auditImage, getAuditRecords } from '../../api/audit'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import { getPrefillParams } from '../../utils/prefill'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { formatDateTime } from '../../utils/datetime'

const router = useRouter()
const route = useRoute()

const uploading = ref(false)
const pendingImages = ref([])
const results = ref([])
const prefillTip = ref('')

const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

const DIMENSION_META = [
  { key: 'politics', label: '涉政', color: '#f56c6c' },
  { key: 'porn', label: '色情', color: '#e6a23c' },
  { key: 'violence', label: '暴力', color: '#e6317b' },
  { key: 'ad', label: '广告', color: '#409eff' },
  { key: 'abuse', label: '辱骂', color: '#909399' }
]

const RISK_META = {
  pass: { label: '通过', type: 'success', color: '#67c23a' },
  suspicious: { label: '可疑', type: 'warning', color: '#e6a23c' },
  violation: { label: '违规', type: 'danger', color: '#f56c6c' }
}

const STATUS_META = {
  auto_passed: { label: '自动通过', type: 'success' },
  auto_violation: { label: '自动违规', type: 'danger' },
  pending_review: { label: '待复核', type: 'warning' },
  review_passed: { label: '复核通过', type: 'success' },
  review_violated: { label: '复核违规', type: 'danger' },
  false_alarm: { label: '误报', type: 'info' }
}

const pendingCount = computed(() => pendingImages.value.length)

/* ---------- 图像审核历史（复用审核记录接口） ---------- */
const history = ref([])
const historyLoading = ref(false)
const historyTotal = ref(0)
const historyQuery = reactive({ current: 1, size: 10, auditType: 'image' })

const loadHistory = async () => {
  historyLoading.value = true
  try {
    const res = await getAuditRecords(historyQuery)
    const page = res || {}
    history.value = page.records || []
    historyTotal.value = page.total || 0
  } catch (e) {
    history.value = []
    historyTotal.value = 0
  } finally {
    historyLoading.value = false
  }
}

const onHistoryPageChange = (p) => {
  historyQuery.current = p
  loadHistory()
}

function handleFileChange(file, fileList) {
  // 校验类型和大小
  const f = file.raw
  if (!f) return
  if (!/^image\//.test(f.type || '')) {
    ElMessage.error('仅支持图片文件')
    fileList.splice(fileList.indexOf(file), 1)
    return
  }
  if (f.size > 10 * 1024 * 1024) {
    ElMessage.error('图片大小不能超过 10MB')
    fileList.splice(fileList.indexOf(file), 1)
    return
  }
  pendingImages.value = fileList
}

function handleRemove(file, fileList) {
  pendingImages.value = fileList
}

function handleExceed() {
  ElMessage.warning('单次最多批量审核 10 张图片')
}

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('audit_image')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

// 读取预填参数：支持直接携带图片 URL 自动审核，或展示模板说明
async function applyPrefill() {
  const params = getPrefillParams(route)
  const text = params.text || params.prompt || params.description
  if (text) prefillTip.value = `已载入模板：${String(text).slice(0, 120)}`
  const imageUrl = params.imageUrl || params.image || params.url
  if (!imageUrl) return
  uploading.value = true
  try {
    const data = await auditImage(String(imageUrl))
    results.value = [
      { file: '模板预填图片', url: String(imageUrl), result: data, error: null },
      ...results.value
    ]
    ElMessage.success('已载入模板图片并完成审核')
    loadHistory()
  } catch (e) {
    results.value = [
      { file: '模板预填图片', url: String(imageUrl), result: null, error: e?.message || '审核失败' },
      ...results.value
    ]
  } finally {
    uploading.value = false
  }
}

onMounted(() => {
  applyPrefill()
  loadHistory()
  fetchPoints()
  fetchFeatureCost()
})

async function onBatchAudit() {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (pendingImages.value.length === 0) {
    ElMessage.warning('请先上传图片')
    return
  }
  uploading.value = true
  const batch = pendingImages.value.slice(0, 10)
  const newResults = []
  for (const file of batch) {
    try {
      const url = await readAsDataUrl(file.raw)
      const data = await auditImage(url)
      newResults.push({ file: file.name, url, result: data, error: null })
    } catch (e) {
      newResults.push({ file: file.name, url: null, result: null, error: e?.message || '审核失败' })
    }
  }
  results.value = [...newResults, ...results.value]
  pendingImages.value = []
  uploading.value = false
  const success = newResults.filter((r) => !r.error).length
  if (success === 0) {
    ElMessage.error('审核失败，请稍后重试')
  } else {
    ElMessage.success(`批量审核完成：成功 ${success} 张，失败 ${newResults.length - success} 张`)
  }
  loadHistory()
}

function goAppeal(recordId) {
  if (recordId == null) {
    ElMessage.warning('该记录暂不支持申诉')
    return
  }
  // 同时写入 sessionStorage，供申诉页在刷新后仍能预填记录 ID
  try {
    sessionStorage.setItem('audit_appeal_record_id', String(recordId))
  } catch (e) {
    /* ignore */
  }
  router.push({ path: '/audit/appeals', query: { recordId: String(recordId) } })
}

function readAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result)
    reader.onerror = () => reject(new Error('图片读取失败'))
    reader.readAsDataURL(file)
  })
}

function parseDimensions(result) {
  if (!result || !result.dimensions) return []
  let obj = result.dimensions
  if (typeof obj === 'string') {
    try {
      obj = JSON.parse(obj)
    } catch (e) {
      obj = {}
    }
  }
  return DIMENSION_META.map((m) => ({
    ...m,
    score: Number(obj[m.key] ?? 0)
  }))
}

function riskTag(riskLevel) {
  return (RISK_META[riskLevel] || {}).type || 'info'
}

function riskLabel(riskLevel) {
  return (RISK_META[riskLevel] || {}).label || riskLevel
}

function statusTag(status) {
  return (STATUS_META[status] || {}).type || 'info'
}

function statusLabel(status) {
  return (STATUS_META[status] || {}).label || status
}
</script>

<template>
  <div class="audit-page">
    <div class="page-inner">
      <el-alert
        v-if="prefillTip"
        :title="prefillTip"
        type="info"
        show-icon
        class="prefill-tip"
        @close="prefillTip = ''"
      />
      <el-card shadow="never" class="upload-card">
        <template #header>
          <div class="card-header">
            <span class="card-title">图像审核</span>
            <span class="card-tip">支持拖拽上传,单次最多批量审核 10 张图片</span>
          </div>
        </template>
        <el-upload
          drag
          multiple
          :limit="10"
          :auto-upload="false"
          :on-change="handleFileChange"
          :on-remove="handleRemove"
          :on-exceed="handleExceed"
          :file-list="pendingImages"
          accept="image/*"
          list-type="picture"
        >
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">将图片拖拽到此处,或<em>点击上传</em></div>
          <template #tip>
            <div class="upload-tip">支持 JPG / PNG / GIF / WEBP,单张不超过 10MB</div>
          </template>
        </el-upload>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="featureCost"
          :enabled="featureEnabled"
          feature-label="图像审核"
        />
        <div class="actions">
          <el-button @click="pendingImages = []">清空</el-button>
          <el-button
            type="primary"
            :loading="uploading"
            :disabled="pendingCount === 0 || !featureEnabled"
            @click="onBatchAudit"
          >
            {{ uploading ? '审核中...' : `开始审核(${pendingCount})` }}
          </el-button>
        </div>
      </el-card>

      <div v-if="results.length" class="results-grid">
        <div v-for="(item, idx) in results" :key="idx" class="result-card">
          <div class="result-thumb">
            <img v-if="item.url" :src="item.url" alt="" />
            <div v-else class="thumb-fallback">无图像</div>
            <el-tag
              v-if="item.result"
              class="thumb-tag"
              :type="riskTag(item.result.riskLevel)"
              effect="dark"
            >
              {{ riskLabel(item.result.riskLevel) }}
            </el-tag>
          </div>
          <div class="result-body">
            <div class="result-row">
              <span class="file-name">{{ item.file }}</span>
              <span class="result-score">
                综合评分:
                <strong
                  :style="{ color: (RISK_META[item.result?.riskLevel] || {}).color || '#67c23a' }"
                >
                  {{ item.result ? Number(item.result.overallScore ?? 0).toFixed(2) : '-' }}
                </strong>
              </span>
            </div>
            <div v-if="item.error" class="result-error">审核失败: {{ item.error }}</div>
            <template v-if="item.result">
              <div class="result-status">
                状态:
                <el-tag size="small" :type="statusTag(item.result.status)">
                  {{ statusLabel(item.result.status) }}
                </el-tag>
                <el-button
                  v-if="item.result.id || item.result.recordId"
                  link
                  type="warning"
                  size="small"
                  @click="goAppeal(item.result.id || item.result.recordId)"
                  >申诉</el-button
                >
              </div>
              <div class="dim-grid">
                <div
                  v-for="dim in parseDimensions(item.result)"
                  :key="dim.key"
                  class="dim-card"
                  :style="{ borderTopColor: dim.color }"
                >
                  <div class="dim-label">{{ dim.label }}</div>
                  <div class="dim-score" :style="{ color: dim.color }">
                    {{ Number(dim.score || 0).toFixed(0) }}
                  </div>
                </div>
              </div>
              <div v-if="item.result.ocrText" class="ocr-text">
                <div class="ocr-label">OCR 文本</div>
                <div class="ocr-content">{{ item.result.ocrText }}</div>
              </div>
            </template>
          </div>
        </div>
      </div>
      <el-empty v-else description="暂无审核结果,请上传图片进行审核" />

      <!-- 历史审核记录：支持一键发起申诉 -->
      <el-card v-if="history.length || historyTotal" shadow="never" class="history-card">
        <template #header>
          <div class="card-header">
            <span class="card-title">历史记录</span>
            <el-button link type="primary" @click="loadHistory">刷新</el-button>
          </div>
        </template>
        <div v-loading="historyLoading" class="history-list">
          <div v-if="!history.length && !historyLoading" class="history-empty">暂无图像审核记录</div>
          <div v-for="row in history" :key="row.id" class="history-item">
            <div class="history-thumb">
              <img v-if="row.inputImageUrl" :src="row.inputImageUrl" alt="" />
              <div v-else class="thumb-fallback">无图像</div>
            </div>
            <div class="history-info">
              <div class="history-row">
                <el-tag size="small" :type="riskTag(row.riskLevel)">
                  {{ riskLabel(row.riskLevel) }}
                </el-tag>
                <el-tag size="small" :type="statusTag(row.status)">
                  {{ statusLabel(row.status) }}
                </el-tag>
                <span class="history-id">#{{ row.id }}</span>
                <span class="history-score">
                  {{ Number(row.overallScore ?? 0).toFixed(1) }}
                </span>
              </div>
              <div class="history-time">{{ formatDateTime(row.createTime, '-') }}</div>
            </div>
            <el-button size="small" type="warning" plain @click="goAppeal(row.id)">
              一键申诉
            </el-button>
          </div>
        </div>
        <div class="pagination">
          <el-pagination
            v-model:current-page="historyQuery.current"
            v-model:page-size="historyQuery.size"
            background
            size="small"
            layout="prev, pager, next"
            :total="historyTotal"
            @current-change="onHistoryPageChange"
          />
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.audit-page {
  width: 100%;
  box-sizing: border-box;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.audit-page .page-inner {
  max-width: 1240px;
  margin: 0 auto;
}

.prefill-tip {
  margin-bottom: 16px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-title {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.card-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.upload-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  text-align: center;
  margin-top: 6px;
}

.actions {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.results-grid {
  margin-top: 20px;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
}

.result-card {
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  overflow: hidden;
  background: #fff;
  transition: var(--ds-transition);
}

.result-card:hover {
  box-shadow: var(--ds-shadow);
  transform: translateY(-2px);
}

.result-thumb {
  position: relative;
  width: 100%;
  height: 180px;
  background: #f5f7fa;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.result-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.thumb-fallback {
  color: var(--ds-text-tertiary);
  font-size: 13px;
}

.thumb-tag {
  position: absolute;
  top: 10px;
  right: 10px;
  font-weight: 700;
}

.result-body {
  padding: 12px 14px;
}

.result-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.file-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 60%;
}

.result-score {
  font-size: 12px;
  color: var(--ds-text-secondary);
}

.result-error {
  color: #f56c6c;
  font-size: 12px;
  margin-top: 6px;
}

.result-status {
  font-size: 12px;
  color: var(--ds-text-secondary);
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  gap: 4px;
}

.dim-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 6px;
  margin-bottom: 8px;
}

.dim-card {
  border: 1px solid var(--ds-border);
  border-top: 3px solid #67c23a;
  border-radius: 6px;
  padding: 6px 4px;
  text-align: center;
  background: #fff;
}

.dim-label {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.dim-score {
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 700;
  margin-top: 2px;
}

.ocr-text {
  border-top: 1px dashed var(--ds-border);
  padding-top: 8px;
  margin-top: 6px;
}

.ocr-label {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-bottom: 4px;
}

.ocr-content {
  font-size: 12px;
  color: var(--ds-text);
  background: #f5f7fa;
  border-radius: 6px;
  padding: 6px 8px;
  max-height: 80px;
  overflow: auto;
  line-height: 1.5;
  word-break: break-word;
  white-space: pre-wrap;
}

/* ---------- 历史记录 ---------- */
.history-card {
  margin-top: 20px;
}

.history-empty {
  padding: 24px 0;
  text-align: center;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}

.history-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px dashed var(--ds-border);
}

.history-item:last-child {
  border-bottom: none;
}

.history-thumb {
  flex-shrink: 0;
  width: 64px;
  height: 48px;
  border-radius: 6px;
  overflow: hidden;
  background: #f5f7fa;
  display: flex;
  align-items: center;
  justify-content: center;
}

.history-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.history-info {
  flex: 1;
  min-width: 0;
}

.history-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}

.history-id,
.history-time {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.history-score {
  margin-left: auto;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.pagination {
  margin-top: 12px;
  display: flex;
  justify-content: center;
}
</style>
