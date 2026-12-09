<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  documentSummarize,
  documentExtract,
  documentRewrite,
  documentTranslate,
  documentUpload
} from '../../api/office'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'

const { hasFeature, requireFeature } = useFeaturePermission()

// 操作类型
const OPERATION_OPTIONS = [
  { value: 'summarize', label: '摘要', icon: '📝', desc: '生成摘要与关键词' },
  { value: 'extract', label: '提取', icon: '🔍', desc: '提取关键信息' },
  { value: 'rewrite', label: '改写', icon: '✏️', desc: '调整文本风格' },
  { value: 'translate', label: '翻译', icon: '🌐', desc: '翻译为目标语言' }
]

// 改写风格
const STYLE_OPTIONS = [
  { value: '正式', label: '正式' },
  { value: '口语', label: '口语' },
  { value: '学术', label: '学术' },
  { value: '营销', label: '营销' }
]

// 翻译目标语言
const LANGUAGE_OPTIONS = [
  '英语',
  '日语',
  '韩语',
  '法语',
  '德语',
  '西班牙语',
  '俄语',
  '阿拉伯语',
  '葡萄牙语'
]

const text = ref('')
const fileName = ref('')
const currentOp = ref('summarize')
const style = ref('正式')
const targetLanguage = ref('英语')
const extractPoints = ref('')

const loading = ref(false)
const result = ref(null)
const uploading = ref(false)

const featureCost = ref(0)
// 各操作对应的功能开放状态（仅判断全局开关，权限由 ensureOperationPermission 校验）
const featureEnabledMap = ref({})

const SUPPORTED_EXT = ['txt', 'md', 'csv', 'pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx']
const ACCEPT_STR = '.txt,.md,.csv,.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx'

const charCount = computed(() => text.value.length)

const FEATURE_CODE_MAP = {
  summarize: 'office_summarize',
  extract: 'office_extract',
  rewrite: 'office_rewrite',
  translate: 'office_translate'
}

// 当前操作的细粒度权限码；后台登录态尚可回退到文档助手页面级权限
const OP_PERMISSION_CODES = {
  summarize: ['office_summarize', 'office_document'],
  extract: ['office_extract', 'office_document'],
  rewrite: ['office_rewrite', 'office_document'],
  translate: ['office_translate', 'office_document']
}

const featureEnabled = computed(
  () => featureEnabledMap.value[FEATURE_CODE_MAP[currentOp.value]] !== false
)

const canSubmit = computed(
  () => text.value.trim().length > 0 && !loading.value && featureEnabled.value
)

const points = ref(null)
const featureCosts = ref({})
const currentCost = computed(() => featureCosts.value[FEATURE_CODE_MAP[currentOp.value]] || 0)
const currentFeatureLabel = computed(() => {
  const op = OPERATION_OPTIONS.find((o) => o.value === currentOp.value)
  return op ? op.label : '文档处理'
})
const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const fetchFeatureCost = async () => {
  const codes = Object.values(FEATURE_CODE_MAP)
  await Promise.all(
    codes.map(async (code) => {
      try {
        const res = await estimatePointsByFeature(code)
        // 仅依据功能全局开关；权限缺失交由 ensureOperationPermission 处理，避免误拦截
        featureEnabledMap.value = {
          ...featureEnabledMap.value,
          [code]: res?.enabled !== false
        }
        if (!featureCost.value) {
          featureCost.value = res?.cost || 0
        }
      } catch (e) {
        // 查询失败时不拦截用户，登录/权限校验由 requireFeature 兜底
        featureEnabledMap.value = { ...featureEnabledMap.value, [code]: true }
      }
    })
  )
}

// 按当前操作校验权限：优先操作级权限码，缺失时退化为文档助手页面级权限/登录校验
const ensureOperationPermission = () => {
  const codes = OP_PERMISSION_CODES[currentOp.value] || []
  if (codes.some((code) => hasFeature(code))) {
    return true
  }
  return requireFeature('office_document', currentFeatureLabel.value)
}

onMounted(() => {
  fetchPoints()
  fetchFeatureCost()
  getFeaturePoints()
    .then((list) => {
      const map = {}
      const arr = list || []
      arr.forEach((f) => {
        map[f.featureCode] = f.pointsCost
      })
      featureCosts.value = map
    })
    .catch(() => {})
})

// 上传 txt 文件
const handleFileChange = async (uploadFile) => {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (!file) return
  const ext = file.name.split('.').pop().toLowerCase()
  if (!SUPPORTED_EXT.includes(ext)) {
    ElMessage.error('仅支持 txt/md/csv/pdf/doc/docx/xls/xlsx/ppt/pptx 格式')
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.error('文件大小不能超过 10MB')
    return
  }
  if (ext === 'txt' || ext === 'md' || ext === 'csv') {
    const reader = new FileReader()
    reader.onload = (e) => {
      text.value = e.target.result
      fileName.value = file.name
      result.value = null
      ElMessage.success(`已加载文件：${file.name}`)
    }
    reader.onerror = () => {
      ElMessage.error('文件读取失败')
    }
    reader.readAsText(file, 'UTF-8')
    return
  }
  uploading.value = true
  try {
    const formData = new FormData()
    formData.append('file', file)
    const data = await documentUpload(formData)
    text.value = data.text || ''
    fileName.value = file.name
    result.value = null
    ElMessage.success(`已解析文件：${file.name}（${data.charCount || text.value.length} 字）`)
  } catch (e) {
    // 错误已由拦截器提示
  } finally {
    uploading.value = false
  }
}

// 清空文本
const handleClear = () => {
  text.value = ''
  fileName.value = ''
  result.value = null
}

// 复制结果
const handleCopy = (content) => {
  if (!content) return
  navigator.clipboard
    .writeText(content)
    .then(() => {
      ElMessage.success('已复制到剪贴板')
    })
    .catch(() => {
      ElMessage.error('复制失败')
    })
}

// 执行操作
const handleRun = async () => {
  if (!ensureOperationPermission()) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!canSubmit.value) return
  loading.value = true
  result.value = null
  try {
    const base = { text: text.value, operation: currentOp.value }
    let data
    if (currentOp.value === 'summarize') {
      data = await documentSummarize(base)
      result.value = {
        type: 'summarize',
        summary: data.summary || '',
        keywords: data.keywords || []
      }
    } else if (currentOp.value === 'extract') {
      const points = extractPoints.value
        .split(/[,，\n]/)
        .map((s) => s.trim())
        .filter(Boolean)
      data = await documentExtract({ ...base, params: { points } })
      result.value = { type: 'extract', fields: data.fields || [], points }
    } else if (currentOp.value === 'rewrite') {
      data = await documentRewrite({ ...base, params: { style: style.value } })
      result.value = { type: 'rewrite', result: data.result || '', style: style.value }
    } else if (currentOp.value === 'translate') {
      data = await documentTranslate({ ...base, params: { targetLanguage: targetLanguage.value } })
      result.value = {
        type: 'translate',
        result: data.result || '',
        targetLanguage: targetLanguage.value
      }
    }
    ElMessage.success('处理完成')
    fetchPoints()
  } catch (e) {
    // 错误已由拦截器提示
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">AI 文档助手</h1>
        <p class="section-subtitle">上传文档或输入文本，一键完成摘要、提取、改写与翻译</p>
      </div>

      <div class="content-grid">
        <!-- 左侧：文本输入 -->
        <section class="input-section">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">文档内容</span>
                <div class="header-actions">
                  <el-upload
                    :auto-upload="false"
                    :show-file-list="false"
                    :accept="ACCEPT_STR"
                    @change="handleFileChange"
                  >
                    <el-button size="small" plain :loading="uploading">
                      {{ uploading ? '解析中...' : '上传文档' }}
                    </el-button>
                  </el-upload>
                  <el-button size="small" link @click="handleClear">清空</el-button>
                </div>
              </div>
            </template>

            <el-input
              v-model="text"
              type="textarea"
              :rows="14"
              placeholder="请输入或粘贴文档内容，也可上传 txt/pdf/word/excel/ppt 文件..."
              resize="none"
              maxlength="20000"
              show-word-limit
            />
            <div v-if="fileName" class="file-tag">
              <span class="file-icon">📄</span>
              <span>{{ fileName }}</span>
            </div>
          </el-card>
        </section>

        <!-- 右侧：操作与结果 -->
        <section class="result-section">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <span class="card-title">操作与结果</span>
            </template>

            <!-- 操作选择 -->
            <div class="op-grid">
              <div
                v-for="op in OPERATION_OPTIONS"
                :key="op.value"
                class="op-item"
                :class="{ active: currentOp === op.value }"
                @click="currentOp = op.value"
              >
                <span class="op-icon">{{ op.icon }}</span>
                <span class="op-label">{{ op.label }}</span>
              </div>
            </div>

            <!-- 操作参数 -->
            <div class="op-params">
              <template v-if="currentOp === 'rewrite'">
                <div class="param-row">
                  <span class="param-label">改写风格</span>
                  <el-select v-model="style" size="small" style="width: 140px">
                    <el-option
                      v-for="s in STYLE_OPTIONS"
                      :key="s.value"
                      :label="s.label"
                      :value="s.value"
                    />
                  </el-select>
                </div>
              </template>
              <template v-else-if="currentOp === 'translate'">
                <div class="param-row">
                  <span class="param-label">目标语言</span>
                  <el-select v-model="targetLanguage" size="small" style="width: 140px">
                    <el-option
                      v-for="lang in LANGUAGE_OPTIONS"
                      :key="lang"
                      :label="lang"
                      :value="lang"
                    />
                  </el-select>
                </div>
              </template>
              <template v-else-if="currentOp === 'extract'">
                <div class="param-row">
                  <span class="param-label">提取要点</span>
                  <el-input
                    v-model="extractPoints"
                    size="small"
                    placeholder="人名、时间、地点（逗号分隔）"
                    style="width: 280px"
                  />
                </div>
              </template>
              <template v-else>
                <p class="param-tip">
                  {{ OPERATION_OPTIONS.find((o) => o.value === currentOp).desc }}
                </p>
              </template>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="currentCost"
              :feature-label="currentFeatureLabel"
              :enabled="featureEnabled"
            />

            <el-button
              type="primary"
              class="run-btn"
              :loading="loading"
              :disabled="!canSubmit"
              @click="handleRun"
            >
              {{ loading ? '处理中...' : '开始处理' }}
            </el-button>

            <!-- 结果展示 -->
            <div v-if="loading" class="loading-state">
              <div class="spinner"></div>
              <p>AI 正在处理文档...</p>
            </div>

            <div v-else-if="result" class="result-block">
              <!-- 摘要结果 -->
              <template v-if="result.type === 'summarize'">
                <div class="result-toolbar">
                  <span class="result-label">文档摘要</span>
                  <el-button text size="small" @click="handleCopy(result.summary)">复制</el-button>
                </div>
                <div class="result-text">{{ result.summary }}</div>
                <div class="keywords-block">
                  <span class="result-label">关键词</span>
                  <div class="keywords-list">
                    <el-tag
                      v-for="(kw, i) in result.keywords"
                      :key="i"
                      type="primary"
                      effect="light"
                      round
                    >
                      {{ kw }}
                    </el-tag>
                  </div>
                </div>
              </template>

              <!-- 提取结果 -->
              <template v-else-if="result.type === 'extract'">
                <div class="result-toolbar">
                  <span class="result-label">提取结果</span>
                </div>
                <el-table :data="result.fields" border stripe size="small" style="width: 100%">
                  <el-table-column label="序号" type="index" width="60" align="center" />
                  <el-table-column label="字段" prop="name" width="140" />
                  <el-table-column label="内容" prop="value" show-overflow-tooltip />
                </el-table>
              </template>

              <!-- 改写/翻译结果 -->
              <template v-else>
                <div class="result-toolbar">
                  <span class="result-label">
                    {{
                      result.type === 'rewrite'
                        ? `改写结果（${result.style}）`
                        : `翻译结果（${result.targetLanguage}）`
                    }}
                  </span>
                  <el-button text size="small" @click="handleCopy(result.result)">复制</el-button>
                </div>
                <div class="result-text">{{ result.result }}</div>
              </template>
            </div>

            <div v-else class="empty-state">
              <p>选择操作并输入文本后，点击「开始处理」</p>
            </div>
          </el-card>
        </section>
      </div>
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
.content-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
  align-items: start;
}
.input-section,
.result-section {
  animation: fadeInUp 0.5s ease 0.08s both;
}
.result-section {
  animation-delay: 0.16s;
}
.panel-card {
  border-radius: 16px;
  border: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow);
}
.panel-card :deep(.el-card__header) {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border);
}
.panel-card :deep(.el-card__body) {
  padding: 20px;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.file-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
  padding: 4px 10px;
  background: rgba(77, 107, 254, 0.08);
  border-radius: 6px;
  font-size: 12px;
  color: var(--ds-primary);
}
.op-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-bottom: 16px;
}
.op-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 12px 8px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
  background: var(--ds-bg-page);
}
.op-item:hover {
  border-color: var(--ds-primary);
  transform: translateY(-1px);
}
.op-item.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.08);
}
.op-icon {
  font-size: 20px;
}
.op-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.op-item.active .op-label {
  color: var(--ds-primary);
}
.op-params {
  margin-bottom: 16px;
  min-height: 32px;
}
.param-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.param-label {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  white-space: nowrap;
}
.param-tip {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.run-btn {
  width: 100%;
  height: 44px;
  font-size: 15px;
  font-weight: 600;
  border: none !important;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  box-shadow: 0 4px 14px rgba(77, 107, 254, 0.28);
}
.run-btn:hover:not(:disabled) {
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}
.loading-state {
  margin-top: 24px;
  padding: 40px 20px;
  text-align: center;
}
.spinner {
  width: 32px;
  height: 32px;
  border: 3px solid rgba(77, 107, 254, 0.2);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  margin: 0 auto 12px;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.loading-state p {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.result-block {
  margin-top: 20px;
}
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.result-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.result-text {
  padding: 14px 16px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
  white-space: pre-wrap;
  word-break: break-word;
}
.keywords-block {
  margin-top: 16px;
}
.keywords-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
.empty-state {
  margin-top: 24px;
  padding: 40px 20px;
  text-align: center;
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
}
.empty-state p {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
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
@media (max-width: 880px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
  .op-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
