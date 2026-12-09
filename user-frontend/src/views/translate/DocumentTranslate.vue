<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { UploadFilled, Document, Download } from '@element-plus/icons-vue'
import { getLanguages, translateDocument } from '../../api/translate'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const { requireFeature } = useFeaturePermission()
const MAX_SIZE_MB = 5
const MAX_SIZE = MAX_SIZE_MB * 1024 * 1024
const ACCEPT_EXTS = ['.txt', '.md']

const languages = ref([])
const loading = ref(false)
const uploadProgress = ref(0)
const result = ref(null)
const currentFileName = ref('')
// 当前选中的文件(手动管理，不自动上传)
const currentFile = ref(null)

const form = reactive({
  targetLang: 'en',
  style: 'formal'
})

const points = ref(null)
const featureCosts = ref({})

const featureCost = ref(0)
const featureEnabled = ref(true)

const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('translate_document')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

// 风格选项
const STYLE_OPTIONS = [
  { value: 'formal', label: '正式' },
  { value: 'colloquial', label: '口语' },
  { value: 'academic', label: '学术' },
  { value: 'literary', label: '文学' }
]

const targetLangLabel = computed(() => {
  const lang = languages.value.find((l) => l.code === form.targetLang)
  return lang ? lang.name : form.targetLang
})

async function loadLanguages() {
  try {
    const data = await getLanguages()
    languages.value = data || []
  } catch (e) {
    languages.value = []
  }
}

// 校验文件
const validateFile = (file) => {
  const name = file.name.toLowerCase()
  const ext = name.substring(name.lastIndexOf('.'))
  if (['.docx', '.doc', '.pdf'].includes(ext)) {
    ElMessage.error('后端文档翻译暂仅支持 txt/md 文本格式，暂不支持 docx/pdf')
    return false
  }
  if (!ACCEPT_EXTS.includes(ext)) {
    ElMessage.error('仅支持 txt/md 格式文件')
    return false
  }
  if (file.size > MAX_SIZE) {
    ElMessage.error(`文件大小不能超过 ${MAX_SIZE_MB}MB`)
    return false
  }
  return true
}

// 按源文件格式输出译文扩展名
const outputExt = computed(() => {
  return currentFileName.value.toLowerCase().endsWith('.md') ? '.md' : '.txt'
})

// el-upload 自动上传前校验(配合 auto-upload=false 仅做校验)
const beforeUpload = (file) => {
  return validateFile(file)
}

// 文件选择变化时捕获文件引用
const handleFileChange = (file) => {
  if (!file || !file.raw) return
  if (!validateFile(file.raw)) return
  currentFile.value = file.raw
  currentFileName.value = file.name
  result.value = null
  uploadProgress.value = 0
}

// 文件移除
const handleRemove = () => {
  currentFile.value = null
  currentFileName.value = ''
  result.value = null
  uploadProgress.value = 0
}

// 触发文档翻译
const handleTranslate = async () => {
  if (!requireFeature('translate_document')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!currentFile.value) {
    ElMessage.warning('请先上传文档文件')
    return
  }
  if (!form.targetLang) {
    ElMessage.warning('请选择目标语言')
    return
  }
  loading.value = true
  uploadProgress.value = 0
  result.value = null
  try {
    const formData = new FormData()
    formData.append('file', currentFile.value)
    formData.append('targetLang', form.targetLang)
    formData.append('style', form.style)
    const data = await translateDocument(formData, (e) => {
      if (e.total) {
        uploadProgress.value = Math.round((e.loaded / e.total) * 100)
      }
    })
    result.value = data
    saveHistory()
    ElMessage.success('文档翻译完成')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

// 复制译文
const handleCopy = async () => {
  if (!result.value || !result.value.translatedText) {
    ElMessage.warning('暂无译文可复制')
    return
  }
  try {
    await navigator.clipboard.writeText(result.value.translatedText)
    ElMessage.success('译文已复制到剪贴板')
  } catch (e) {
    // 兼容不支持剪贴板 API 的浏览器
    const textarea = document.createElement('textarea')
    textarea.value = result.value.translatedText
    textarea.style.position = 'fixed'
    textarea.style.opacity = '0'
    document.body.appendChild(textarea)
    textarea.select()
    document.execCommand('copy')
    document.body.removeChild(textarea)
    ElMessage.success('译文已复制到剪贴板')
  }
}

// 下载译文（按源文件格式输出扩展名，md 不再降级为 txt）
const handleDownload = () => {
  if (!result.value || !result.value.translatedText) {
    ElMessage.warning('暂无译文可下载')
    return
  }
  const ext = outputExt.value
  const mime = ext === '.md' ? 'text/markdown;charset=utf-8' : 'text/plain;charset=utf-8'
  const blob = new Blob([result.value.translatedText], { type: mime })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  const baseName = currentFileName.value.replace(/\.(txt|md)$/i, '') || 'translated'
  a.download = `${baseName}_${form.targetLang}${ext}`
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}

/* ---------- 本地历史（最近 5 次结果） ---------- */
const HISTORY_KEY = 'document_translate_history'
const historyVisible = ref(false)
const historyList = ref([])

const readHistory = () => {
  try {
    const list = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
    return Array.isArray(list) ? list : []
  } catch (e) {
    return []
  }
}

const saveHistory = () => {
  if (!result.value?.translatedText) return
  const entry = {
    time: new Date().toLocaleString(),
    fileName: currentFileName.value,
    targetLang: form.targetLang,
    originalText: result.value.originalText || '',
    translatedText: result.value.translatedText
  }
  const list = [entry, ...readHistory()].slice(0, 5)
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(list))
  } catch (e) {
    /* localStorage 不可用时忽略 */
  }
  historyList.value = list
}

const openHistory = () => {
  historyList.value = readHistory()
  historyVisible.value = true
}

const restoreHistory = (item) => {
  result.value = {
    originalText: item.originalText || '',
    translatedText: item.translatedText || '',
    detectedLang: item.targetLang || ''
  }
  currentFileName.value = item.fileName || ''
  if (item.targetLang) form.targetLang = item.targetLang
  historyVisible.value = false
  ElMessage.success('已恢复历史译文')
}

onMounted(() => {
  loadLanguages()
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

// 应用市场/案例复用预填：写入目标语言与翻译风格
useTemplatePrefill(form)
</script>

<template>
  <div class="doc-translate-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">AI 文档翻译</h1>
        <p class="section-subtitle">仅支持 txt/md 文本格式（后端暂不支持 docx/pdf），译文按源格式输出</p>
      </div>

      <!-- 上传与配置区 -->
      <el-card class="upload-card" shadow="never">
        <el-upload
          drag
          :auto-upload="false"
          :show-file-list="false"
          :before-upload="beforeUpload"
          :on-change="handleFileChange"
          accept=".txt,.md"
          class="doc-uploader"
        >
          <template v-if="!currentFileName">
            <el-icon class="upload-icon"><UploadFilled /></el-icon>
            <div class="upload-text">将文件拖到此处，或<em>点击上传</em></div>
            <div class="upload-hint">
              仅支持 txt / md 文本格式（docx/pdf 暂不支持），文件不超过 {{ MAX_SIZE_MB }}MB
            </div>
          </template>
          <template v-else>
            <el-icon class="upload-icon uploaded"><Document /></el-icon>
            <div class="upload-text file-name">{{ currentFileName }}</div>
            <div class="upload-hint">点击重新上传可更换文件</div>
          </template>
        </el-upload>

        <div v-if="currentFileName" class="file-actions">
          <el-button text type="danger" size="small" @click="handleRemove">移除文件</el-button>
        </div>

        <PointsEstimate
          :balance="points ?? 0"
          :cost="featureCosts['translate_document'] || 0"
          feature-label="文档翻译"
          :enabled="featureEnabled"
        />

        <div class="config-bar">
          <div class="config-item">
            <span class="config-label">目标语言</span>
            <el-select v-model="form.targetLang" placeholder="选择目标语言" style="width: 180px">
              <el-option
                v-for="lang in languages"
                :key="lang.code"
                :label="lang.name"
                :value="lang.code"
              />
            </el-select>
          </div>
          <div class="config-item">
            <span class="config-label">翻译风格</span>
            <el-select v-model="form.style" style="width: 140px">
              <el-option
                v-for="opt in STYLE_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
          </div>
          <el-button
            type="primary"
            :loading="loading"
            :disabled="!currentFileName || !featureEnabled"
            @click="handleTranslate"
          >
            {{ loading ? '翻译中...' : '开始翻译' }}
          </el-button>
          <el-button plain @click="openHistory">历史</el-button>
        </div>
      </el-card>

      <!-- 翻译进度 -->
      <el-card v-if="loading" class="progress-card" shadow="never">
        <div class="progress-bar">
          <el-progress
            :percentage="uploadProgress < 100 ? uploadProgress : 100"
            :status="uploadProgress < 100 ? '' : 'success'"
          />
          <p class="progress-text">
            {{ uploadProgress < 100 ? '正在上传文档...' : 'AI 正在翻译文档，请稍候...' }}
          </p>
        </div>
      </el-card>

      <!-- 双语对照展示 -->
      <el-card v-if="result && !loading" class="result-card" shadow="never">
        <div class="result-toolbar">
          <span class="card-title">翻译结果</span>
          <div class="result-actions">
            <el-button size="small" @click="handleCopy">复制译文</el-button>
            <el-button type="primary" size="small" :icon="Download" @click="handleDownload">
              下载译文
            </el-button>
          </div>
        </div>
        <el-row :gutter="16" class="bilingual-row">
          <el-col :xs="24" :span="12">
            <div class="text-pane source-pane">
              <div class="pane-header">
                <span class="pane-title">原文</span>
                <span class="pane-meta">{{ currentFileName }}</span>
              </div>
              <div class="text-box">{{ result.originalText }}</div>
            </div>
          </el-col>
          <el-col :xs="24" :span="12">
            <div class="text-pane target-pane">
              <div class="pane-header">
                <span class="pane-title">{{ targetLangLabel }} 译文</span>
                <span v-if="result.pointsCost" class="pane-meta"
                  >消耗 {{ result.pointsCost }} 积分</span
                >
              </div>
              <div class="text-box translated">{{ result.translatedText }}</div>
            </div>
          </el-col>
        </el-row>
      </el-card>

      <!-- 空状态 -->
      <el-card v-if="!result && !loading" class="empty-card" shadow="never">
        <div class="empty-state">
          <el-icon class="empty-icon"><Document /></el-icon>
          <p class="empty-title">尚未翻译文档</p>
          <p class="empty-desc">
            当前后端仅支持 txt/md 文本格式（不支持 docx/pdf），上传后点击「开始翻译」
          </p>
        </div>
      </el-card>
    </div>

    <!-- 本地历史译文 -->
    <el-dialog v-model="historyVisible" title="最近译文（最多 5 条）" width="min(640px, 94vw)">
      <div v-if="!historyList.length" class="empty-desc">暂无历史记录</div>
      <div v-else class="history-list">
        <div v-for="(item, i) in historyList" :key="i" class="history-item">
          <div class="history-meta">
            <span class="pane-title">#{{ i + 1 }} · {{ item.fileName || '未命名文件' }}</span>
            <span class="pane-meta">{{ item.time }}</span>
          </div>
          <el-button link type="primary" size="small" @click="restoreHistory(item)"
            >恢复</el-button
          >
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.doc-translate-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page, #f5f7fa);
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
  color: var(--ds-text, #1d2129);
  margin: 0 0 8px;
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary, #86909c);
  margin: 0;
}
.upload-card,
.progress-card,
.result-card,
.empty-card {
  margin-bottom: 16px;
  border-radius: 16px;
  border: 1px solid var(--ds-border, #e5e6eb);
  animation: fadeInUp 0.5s ease 0.08s both;
}
.progress-card,
.result-card {
  animation-delay: 0.16s;
}
.empty-card {
  animation-delay: 0.24s;
}
.doc-uploader {
  width: 100%;
}
:deep(.doc-uploader .el-upload-dragger) {
  width: 100%;
  border-radius: 12px;
  padding: 32px 20px;
}
.upload-icon {
  font-size: 48px;
  color: var(--ds-primary, #4d6bfe);
  margin-bottom: 8px;
}
.upload-icon.uploaded {
  color: var(--el-color-success, #67c23a);
}
.upload-text {
  font-size: 14px;
  color: var(--ds-text-secondary, #4e5969);
  margin: 4px 0;
}
.upload-text em {
  color: var(--ds-primary, #4d6bfe);
  font-style: normal;
}
.upload-text.file-name {
  font-weight: 600;
  font-size: 15px;
  color: var(--ds-text, #1d2129);
}
.upload-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary, #86909c);
}
.file-actions {
  margin-top: 8px;
  text-align: right;
}
.config-bar {
  display: flex;
  align-items: flex-end;
  gap: 16px;
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px dashed var(--ds-border, #e5e6eb);
  flex-wrap: wrap;
}
.config-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.config-label {
  font-size: 12px;
  color: var(--ds-text-tertiary, #86909c);
  font-weight: 500;
}
.points-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-tertiary, #86909c);
  margin-left: auto;
}
.progress-bar {
  padding: 16px 8px;
}
.progress-text {
  text-align: center;
  font-size: 13px;
  color: var(--ds-text-secondary, #4e5969);
  margin: 12px 0 0;
}
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 8px;
}
.result-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.card-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text, #1d2129);
}
.bilingual-row {
  margin: 0 !important;
}
.text-pane {
  display: flex;
  flex-direction: column;
}
.pane-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  padding: 0 2px;
}
.pane-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4e5969);
}
.pane-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary, #86909c);
}
.text-box {
  min-height: 360px;
  max-height: 480px;
  overflow-y: auto;
  padding: 14px 16px;
  border: 1px solid var(--ds-border, #e5e6eb);
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
  background: var(--ds-bg-page, #f7f8fa);
  color: var(--ds-text, #1d2129);
}
.text-box.translated {
  background: rgba(77, 107, 254, 0.04);
  border-color: rgba(77, 107, 254, 0.2);
}
/* 历史译文列表 */
.history-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.history-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  background: var(--ds-bg-page, #f7f8fa);
  border: 1px solid var(--ds-border, #e5e6eb);
  border-radius: 10px;
}
.history-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  min-width: 0;
}
.empty-state {
  text-align: center;
  padding: 56px 32px;
}
.empty-icon {
  font-size: 64px;
  color: var(--ds-text-tertiary, #c9cdd4);
  margin-bottom: 16px;
}
.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4e5969);
  margin: 0 0 6px;
}
.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary, #86909c);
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
  /* 窄屏上下堆叠时，原文与译文之间留出间距 */
  .source-pane {
    margin-bottom: 16px;
  }
  .config-bar {
    flex-direction: column;
    align-items: stretch;
  }
  .config-item {
    width: 100%;
  }
  .points-tip {
    margin-left: 0;
  }
}
</style>
