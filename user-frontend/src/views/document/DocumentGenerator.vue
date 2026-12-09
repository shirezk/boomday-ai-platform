<script setup>
import { reactive, ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  generateDocument,
  generateApiDoc,
  generateArchitectureDoc,
  generateManual
} from '../../api/document'
import { getPoints } from '../../api/generate'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { toHtml } from '../../utils/markdown'
import { downloadBlob, safeFileName } from '../../utils/download'
import { estimatePointsByFeature } from '../../api/points'

const { requireFeature } = useFeaturePermission()

const points = ref(null)
const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const docTypeOptions = [
  { label: 'API接口文档', value: 'api' },
  { label: '系统架构设计', value: 'architecture' },
  { label: '用户操作手册', value: 'manual' },
  { label: '项目README', value: 'readme' },
  { label: '技术设计文档', value: 'design' },
  { label: '测试用例文档', value: 'test' }
]

const languageOptions = [
  { label: '中文', value: 'zh' },
  { label: 'English', value: 'en' }
]

const form = reactive({
  description: '',
  type: 'api',
  language: 'zh'
})

useTemplatePrefill(form, { fallbackField: 'description' })

const generating = ref(false)
const result = ref(null)
const hasResult = ref(false)
const activeTab = ref('content')

const featureCost = ref(0)
const featureEnabled = ref(true)

// 成本直接使用后端返回的真实值，不再用 1 积分兜底
const docCost = computed(() => featureCost.value)

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('document_generate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

onMounted(() => {
  fetchFeatureCost()
})

const handleGenerate = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('document_generate')) return
  if (!form.description.trim()) {
    ElMessage.warning('请输入文档需求描述')
    return
  }
  generating.value = true
  hasResult.value = true
  result.value = null
  try {
    const data = await generateDocument({
      description: form.description.trim(),
      type: form.type,
      language: form.language
    })
    result.value = data
    fetchPoints()
    ElMessage.success('文档生成成功')
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e.message || '生成失败')
    }
  } finally {
    generating.value = false
  }
}

const handleApiDoc = async () => {
  form.type = 'api'
  await handleGenerate()
}

const handleArchitectureDoc = async () => {
  form.type = 'architecture'
  await handleGenerate()
}

const handleManual = async () => {
  form.type = 'manual'
  await handleGenerate()
}

// 将结构化结果拼接为 Markdown 全文
const buildDocumentMarkdown = () => {
  const r = result.value
  if (!r) return ''
  const parts = []
  if (r.title) parts.push('# ' + r.title)
  if (r.summary) parts.push('> ' + r.summary)
  if (r.content) {
    parts.push(r.content)
  } else if (r.sections && r.sections.length) {
    r.sections.forEach((section) => {
      const level = Math.min(6, Math.max(1, section.level || 2))
      parts.push('#'.repeat(level) + ' ' + (section.title || ''))
      if (section.content) parts.push(section.content)
    })
  }
  return parts.join('\n\n')
}

// 复制全文
const handleCopyFull = () => {
  const text = buildDocumentMarkdown()
  if (!text) {
    ElMessage.warning('暂无可复制内容')
    return
  }
  navigator.clipboard
    .writeText(text)
    .then(() => {
      ElMessage.success('已复制全文')
    })
    .catch(() => {
      ElMessage.error('复制失败')
    })
}

// 下载 Markdown
const handleDownloadMarkdown = () => {
  const text = buildDocumentMarkdown()
  if (!text) {
    ElMessage.warning('暂无可下载内容')
    return
  }
  const name = `${safeFileName(result.value?.title || '技术文档')}-${Date.now()}.md`
  downloadBlob(new Blob([text], { type: 'text/markdown;charset=utf-8' }), name)
  ElMessage.success('已下载 Markdown')
}

// 下载 Word（HTML 转 .doc，Word 可直接打开）
const handleDownloadWord = () => {
  const text = buildDocumentMarkdown()
  if (!text) {
    ElMessage.warning('暂无可下载内容')
    return
  }
  const title = (result.value?.title || '技术文档')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
  const html = `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<title>${title}</title>
<style>
body{font-family:"Microsoft YaHei","PingFang SC",sans-serif;font-size:14px;line-height:1.8;color:#333;padding:32px;}
h1,h2,h3,h4{color:#16213e;margin:16px 0 8px;}
pre{background:#f5f7fb;padding:12px;border-radius:6px;white-space:pre-wrap;}
table{border-collapse:collapse;width:100%;}
th,td{border:1px solid #d9dee8;padding:6px 8px;}
</style>
</head>
<body>${toHtml(text)}</body>
</html>`
  const name = `${safeFileName(result.value?.title || '技术文档')}-${Date.now()}.doc`
  downloadBlob(new Blob([html], { type: 'application/msword;charset=utf-8' }), name)
  ElMessage.success('已下载 Word 文档')
}

// 功能成本已在 onMounted 中获取，这里只需补充积分余额
fetchPoints()
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">技术文档生成器</h1>
        <p class="section-subtitle">根据代码或描述自动生成专业技术文档</p>
      </div>

      <div class="row">
        <div class="col-left">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <span class="card-title">文档需求</span>
            </template>

            <el-form label-position="top">
              <el-form-item label="文档类型">
                <el-select v-model="form.type" placeholder="选择文档类型">
                  <el-option
                    v-for="opt in docTypeOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </el-form-item>

              <el-form-item label="语言">
                <el-select v-model="form.language" placeholder="选择语言">
                  <el-option
                    v-for="opt in languageOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </el-form-item>

              <el-form-item label="文档需求描述" required>
                <el-input
                  v-model="form.description"
                  type="textarea"
                  :rows="6"
                  placeholder="请输入文档需求描述，例如：

1. 描述系统功能和接口
2. 粘贴代码让我分析
3. 描述产品使用流程"
                />
              </el-form-item>
            </el-form>

            <div v-if="generating" class="loading-inline">
              <div class="spinner"></div>
              <span>AI正在生成文档...</span>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="docCost"
              feature-label="技术文档"
              :enabled="featureEnabled"
            />

            <div class="action-row">
              <el-button
                type="primary"
                :loading="generating"
                :disabled="!featureEnabled"
                @click="handleGenerate"
              >
                {{ generating ? '生成中...' : '生成文档' }}
              </el-button>
              <el-button :loading="generating" :disabled="!featureEnabled" @click="handleApiDoc"
                >API文档</el-button
              >
              <el-button
                :loading="generating"
                :disabled="!featureEnabled"
                @click="handleArchitectureDoc"
                >架构设计</el-button
              >
              <el-button :loading="generating" :disabled="!featureEnabled" @click="handleManual"
                >用户手册</el-button
              >
            </div>
          </el-card>
        </div>

        <div class="col-right">
          <el-card v-if="hasResult && result" shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">{{ result.title || '技术文档' }}</span>
                <div class="header-actions">
                  <span class="doc-type-tag">{{
                    docTypeOptions.find((o) => o.value === result.documentType)?.label || '技术文档'
                  }}</span>
                  <el-button size="small" text @click="handleCopyFull">复制全文</el-button>
                  <el-button size="small" text @click="handleDownloadMarkdown"
                    >下载 Markdown</el-button
                  >
                  <el-button size="small" text @click="handleDownloadWord">下载 Word</el-button>
                </div>
              </div>
            </template>

            <el-tabs v-model="activeTab" type="card">
              <el-tab-pane label="文档内容" name="content">
                <div v-if="result.title" class="result-title">{{ result.title }}</div>
                <div v-if="result.summary" class="result-summary">{{ result.summary }}</div>
                <div
                  v-if="result.content"
                  class="markdown-body"
                  v-html="toHtml(result.content)"
                ></div>
                <div v-else class="empty-hint">暂无文档内容</div>
              </el-tab-pane>

              <el-tab-pane label="章节列表" name="sections">
                <div v-if="result.sections && result.sections.length" class="doc-sections">
                  <div
                    v-for="(section, index) in result.sections"
                    :key="index"
                    class="doc-section"
                    :class="'level-' + section.level"
                  >
                    <h3 class="doc-section-title">{{ section.title }}</h3>
                    <div class="section-content" v-html="toHtml(section.content || '')"></div>
                  </div>
                </div>
                <div v-else class="empty-hint">暂无章节列表数据</div>
              </el-tab-pane>
            </el-tabs>
          </el-card>

          <el-card v-else shadow="never" class="panel-card empty-card">
            <div class="empty-state">
              <div class="empty-icon">📄</div>
              <div class="empty-title">开始生成文档</div>
              <div class="empty-desc">输入需求描述，AI将为您自动生成专业技术文档</div>
            </div>
          </el-card>
        </div>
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
  padding: 24px;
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
  flex-wrap: wrap;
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

@media (max-width: 640px) {
  .action-row {
    flex-direction: column;
    align-items: stretch;
  }
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.markdown-body {
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
}

.markdown-body h1,
.markdown-body h2,
.markdown-body h3 {
  margin: 16px 0 8px;
  font-weight: 600;
}

.markdown-body h1 {
  font-size: 20px;
}
.markdown-body h2 {
  font-size: 18px;
}
.markdown-body h3 {
  font-size: 16px;
}

.markdown-body p {
  margin: 8px 0;
}
.markdown-body ul,
.markdown-body ol {
  padding-left: 20px;
  margin: 8px 0;
}
.markdown-body li {
  margin: 4px 0;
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
  flex-wrap: wrap;
}

/* 文档特有样式 */
.result-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 16px;
}

.result-summary {
  padding: 12px 16px;
  background: var(--ds-bg-page);
  border-radius: 8px;
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin-bottom: 20px;
  border-left: 4px solid var(--ds-primary);
}

.doc-sections {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.doc-section {
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: 12px;
}

.doc-section.level-1 {
  border-left: 4px solid var(--ds-primary);
}

.doc-section.level-2 {
  border-left: 4px solid var(--ds-primary-light);
  margin-left: 16px;
}

.doc-section.level-3 {
  border-left: 4px solid var(--ds-border);
  margin-left: 32px;
}

.doc-section-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.section-content {
  font-size: 14px;
  color: var(--ds-text-secondary);
  line-height: 1.8;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.doc-type-tag {
  padding: 4px 12px;
  border-radius: 20px;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  font-size: 12px;
  font-weight: 500;
}
</style>
