<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Loading } from '@element-plus/icons-vue'
import { reviewCode, getPoints } from '../../api/code'
import { estimatePointsByFeature } from '../../api/points'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { downloadBlob, safeFileName } from '../../utils/download'

const { requireFeature } = useFeaturePermission()

const languageOptions = [
  { label: 'Python', value: 'Python' },
  { label: 'Java', value: 'Java' },
  { label: 'JavaScript', value: 'JavaScript' },
  { label: 'Go', value: 'Go' },
  { label: 'Rust', value: 'Rust' },
  { label: 'C++', value: 'C++' },
  { label: 'SQL', value: 'SQL' },
  { label: 'Shell', value: 'Shell' }
]

const form = reactive({
  code: '',
  language: 'Python',
  // 任务类型由历史/模板回填，不参与接口请求
  taskType: ''
})

// 任务历史/市场模板回填：prompt/text 等写入待审查代码
useTemplatePrefill(form, {
  mapping: {
    prompt: 'code',
    userPrompt: 'code',
    imagePrompt: 'code',
    topic: 'code',
    hotTopic: 'code',
    brand: 'code',
    text: 'code',
    taskType: 'taskType',
    platform: '__ignore__'
  }
})

const reviewing = ref(false)
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)
const result = ref(null)

// 问题类型筛选
const filterType = ref('all')

// 问题类型选项
const typeOptions = [
  { label: '全部', value: 'all' },
  { label: 'Bug', value: 'bug' },
  { label: '安全', value: '安全' },
  { label: '性能', value: '性能' },
  { label: '风格', value: '风格' }
]

// 类型对应的标签颜色
const typeTagType = (type) => {
  switch (type) {
    case 'bug':
      return 'danger'
    case '安全':
      return 'danger'
    case '性能':
      return 'warning'
    case '风格':
      return 'info'
    default:
      return 'info'
  }
}

// 严重程度对应的标签颜色
const severityTagType = (severity) => {
  switch (severity) {
    case 'high':
      return 'danger'
    case 'medium':
      return 'warning'
    case 'low':
      return 'info'
    default:
      return 'info'
  }
}

const severityLabel = (severity) => {
  switch (severity) {
    case 'high':
      return '严重'
    case 'medium':
      return '中等'
    case 'low':
      return '轻微'
    default:
      return severity
  }
}

// 按类型筛选后的问题
const filteredIssues = computed(() => {
  if (!result.value || !result.value.issues) return []
  if (filterType.value === 'all') return result.value.issues
  return result.value.issues.filter((i) => i.type === filterType.value)
})

// 问题数量统计
const issueCount = (type) => {
  if (!result.value || !result.value.issues) return 0
  if (type === 'all') return result.value.issues.length
  return result.value.issues.filter((i) => i.type === type).length
}

// 评分对应的颜色与文案
const scoreColor = computed(() => {
  const s = result.value?.score
  if (s == null) return '#909399'
  if (s >= 80) return '#67c23a'
  if (s >= 60) return '#e6a23c'
  return '#f56c6c'
})

const scoreText = computed(() => {
  const s = result.value?.score
  if (s == null) return '未评分'
  if (s >= 80) return '代码质量优秀'
  if (s >= 60) return '代码质量一般'
  return '代码质量较差'
})

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('code_review')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

const copyText = async (text, successMsg = '已复制') => {
  if (!text) {
    ElMessage.warning('暂无可复制内容')
    return
  }
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(successMsg)
    return
  } catch (e) {
    /* 剪贴板 API 不可用时走降级方案 */
  }
  try {
    const ta = document.createElement('textarea')
    ta.value = text
    ta.style.position = 'fixed'
    ta.style.opacity = '0'
    document.body.appendChild(ta)
    ta.select()
    document.execCommand('copy')
    document.body.removeChild(ta)
    ElMessage.success(successMsg)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择内容')
    }
  }
}

const issueToText = (issue) =>
  [
    issue.location ? `位置：${issue.location}` : '',
    issue.description ? `问题：${issue.description}` : '',
    issue.suggestion ? `修复建议：${issue.suggestion}` : ''
  ]
    .filter(Boolean)
    .join('\n')

const copyIssueSuggestion = (issue) => {
  copyText(issue.suggestion || issueToText(issue), '修复片段已复制')
}

const copyAllSuggestions = () => {
  const issues = result.value?.issues || []
  if (!issues.length) {
    ElMessage.warning('暂无修复建议可复制')
    return
  }
  const text = issues
    .map(
      (issue, index) =>
        `【${index + 1}】[${issue.type || '问题'}/${severityLabel(issue.severity)}]\n${issueToText(issue)}`
    )
    .join('\n\n')
  copyText(text, '全部修复建议已复制')
}

// 拼接完整审查报告（用于复制/下载）
const buildReport = () => {
  const r = result.value
  if (!r) return ''
  const lines = ['# 代码审查报告', '', `评分：${r.score ?? '--'}/100`, '']
  if (r.summary) {
    lines.push('## 总结', r.summary, '')
  }
  lines.push('## 问题列表')
  const issues = r.issues || []
  if (!issues.length) {
    lines.push('未发现问题。')
  } else {
    issues.forEach((issue, index) => {
      lines.push(
        `### ${index + 1}. [${issue.type || '问题'}/${severityLabel(issue.severity)}]`,
        issueToText(issue),
        ''
      )
    })
  }
  return lines.join('\n')
}

const copyReport = () => {
  const text = buildReport()
  if (!text) {
    ElMessage.warning('暂无审查报告可复制')
    return
  }
  copyText(text, '审查报告已复制')
}

const handleDownloadReport = () => {
  const text = buildReport()
  if (!text) {
    ElMessage.warning('暂无审查报告可下载')
    return
  }
  const name = `${safeFileName('code-review')}-${Date.now()}.md`
  downloadBlob(new Blob([text], { type: 'text/markdown;charset=utf-8' }), name)
  ElMessage.success('已下载审查报告')
}

/* ---------- 本地历史（最近 5 次结果） ---------- */
const HISTORY_KEY = 'code_reviewer_history'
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
  if (!result.value) return
  const entry = { time: new Date().toLocaleString(), result: result.value }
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
  result.value = item.result || null
  filterType.value = 'all'
  historyVisible.value = false
  if (result.value) ElMessage.success('已恢复历史结果')
}

const handleReview = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('code_review')) return
  if (!form.code.trim()) {
    ElMessage.warning('请粘贴需要审查的代码')
    return
  }
  reviewing.value = true
  result.value = null
  filterType.value = 'all'
  try {
    const data = await reviewCode({
      code: form.code.trim(),
      language: form.language,
      operation: 'review'
    })
    result.value = data
    saveHistory()
    ElMessage.success('代码审查完成')
    fetchPoints()
  } catch (e) {
    // 错误已在拦截器提示
  } finally {
    reviewing.value = false
  }
}

fetchPoints()
fetchFeatureCost()
</script>

<template>
  <div class="code-reviewer-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">AI 代码审查</h1>
        <p class="page-subtitle">粘贴代码，AI 自动检测 bug、安全、性能与风格问题</p>
      </div>

      <el-card class="input-card" shadow="never">
        <template #header>
          <div class="card-header">
            <span class="card-title">代码输入</span>
            <div class="header-right">
              <el-button size="small" plain @click="openHistory">历史</el-button>
              <el-select v-model="form.language" placeholder="选择语言" style="width: 140px">
                <el-option
                  v-for="opt in languageOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </div>
          </div>
        </template>

        <el-input
          v-model="form.code"
          type="textarea"
          :rows="12"
          placeholder="粘贴需要审查的代码..."
          maxlength="20000"
          show-word-limit
          resize="vertical"
        />

        <PointsEstimate
          :balance="points ?? 0"
          :cost="featureCost"
          :enabled="featureEnabled"
          feature-label="代码审查"
        />

        <div class="action-bar">
          <el-button
            type="primary"
            :loading="reviewing"
            :disabled="!featureEnabled"
            @click="handleReview"
          >
            {{ reviewing ? '审查中...' : '开始审查' }}
          </el-button>
        </div>
      </el-card>

      <!-- 审查结果 -->
      <div v-if="reviewing" class="loading-state">
        <el-icon class="is-loading"><Loading /></el-icon>
        <span class="loading-text">AI 正在审查代码...</span>
      </div>

      <div v-if="result && !reviewing" class="result-section">
        <!-- 评分卡片 -->
        <el-card class="score-card" shadow="never">
          <div class="score-wrap">
            <div class="score-ring" :style="{ borderColor: scoreColor }">
              <span class="score-num" :style="{ color: scoreColor }">{{
                result.score ?? '--'
              }}</span>
              <span class="score-unit">/100</span>
            </div>
            <div class="score-info">
              <div class="score-text" :style="{ color: scoreColor }">{{ scoreText }}</div>
              <div class="score-summary">{{ result.summary || '暂无总结' }}</div>
            </div>
            <div class="issue-stats">
              <div class="stat-item">
                <span class="stat-num">{{ issueCount('all') }}</span>
                <span class="stat-label">问题总数</span>
              </div>
              <div class="stat-item danger">
                <span class="stat-num">{{ issueCount('bug') + issueCount('安全') }}</span>
                <span class="stat-label">Bug/安全</span>
              </div>
              <div class="stat-item warning">
                <span class="stat-num">{{ issueCount('性能') }}</span>
                <span class="stat-label">性能</span>
              </div>
              <div class="stat-item info">
                <span class="stat-num">{{ issueCount('风格') }}</span>
                <span class="stat-label">风格</span>
              </div>
            </div>
          </div>
        </el-card>

        <!-- 问题列表 -->
        <el-card class="issues-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span class="card-title">问题列表</span>
              <div class="issues-tools">
                <el-radio-group v-model="filterType" size="small">
                  <el-radio-button v-for="opt in typeOptions" :key="opt.value" :value="opt.value"
                    >{{ opt.label }} ({{ issueCount(opt.value) }})</el-radio-button
                  >
                </el-radio-group>
                <el-button size="small" plain @click="copyAllSuggestions"
                  >复制全部建议</el-button
                >
                <el-button size="small" plain @click="copyReport">复制报告</el-button>
                <el-button size="small" plain @click="handleDownloadReport">下载报告</el-button>
              </div>
            </div>
          </template>

          <div v-if="filteredIssues.length === 0" class="empty-issues">
            <span>没有发现该类型的问题 🎉</span>
          </div>

          <div v-else class="issue-list">
            <div v-for="(issue, idx) in filteredIssues" :key="idx" class="issue-item">
              <div class="issue-meta">
                <el-tag :type="typeTagType(issue.type)" size="small" effect="dark">{{
                  issue.type
                }}</el-tag>
                <el-tag :type="severityTagType(issue.severity)" size="small" effect="plain">
                  {{ severityLabel(issue.severity) }}
                </el-tag>
                <span v-if="issue.location" class="issue-location">📍 {{ issue.location }}</span>
              </div>
              <div class="issue-desc">{{ issue.description }}</div>
              <div v-if="issue.suggestion" class="issue-suggestion">
                <div class="suggestion-head">
                  <span class="suggestion-label">修复建议：</span>
                  <el-button
                    link
                    type="primary"
                    size="small"
                    @click="copyIssueSuggestion(issue)"
                    >复制修复片段</el-button
                  >
                </div>
                <span class="suggestion-text">{{ issue.suggestion }}</span>
              </div>
            </div>
          </div>
        </el-card>
      </div>
    </div>

    <!-- 本地历史结果 -->
    <el-dialog v-model="historyVisible" title="最近结果（最多 5 条）" width="min(640px, 94vw)">
      <div v-if="!historyList.length" class="empty-issues">暂无历史记录</div>
      <div v-else class="issue-list">
        <div v-for="(item, i) in historyList" :key="i" class="issue-item">
          <div class="issue-meta">
            <el-tag size="small" effect="plain">#{{ i + 1 }}</el-tag>
            <span class="issue-location">{{ item.time }}</span>
            <span class="issue-location"
              >评分 {{ item.result?.score ?? '--' }}/100 ·
              {{ (item.result?.issues || []).length }} 个问题</span
            >
            <el-button link type="primary" size="small" @click="restoreHistory(item)"
              >恢复</el-button
            >
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.code-reviewer-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1100px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0 0 12px;
}

.input-card,
.score-card,
.issues-card {
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  box-shadow: var(--ds-shadow);
  margin-bottom: 20px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}

.card-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.action-bar {
  margin-top: 16px;
  text-align: right;
}

.loading-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 56px 24px;
  color: var(--ds-primary);
}

.loading-state .is-loading {
  font-size: 28px;
}

.loading-text {
  font-size: 14px;
  color: var(--ds-text-secondary);
}

/* 评分卡片 */
.score-wrap {
  display: flex;
  align-items: center;
  gap: 32px;
  flex-wrap: wrap;
}

.score-ring {
  width: 110px;
  height: 110px;
  border-radius: 50%;
  border: 6px solid #67c23a;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: #fff;
}

.score-num {
  font-size: 32px;
  font-weight: 700;
  line-height: 1;
}

.score-unit {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}

.score-info {
  flex: 1;
  min-width: 220px;
}

.score-text {
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 8px;
}

.score-summary {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.7;
}

.issue-stats {
  display: flex;
  gap: 24px;
  flex-wrap: wrap;
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.stat-num {
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
}

.stat-item.danger .stat-num {
  color: #f56c6c;
}

.stat-item.warning .stat-num {
  color: #e6a23c;
}

.stat-item.info .stat-num {
  color: #909399;
}

.stat-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

/* 问题列表 */
.empty-issues {
  padding: 40px 16px;
  text-align: center;
  color: var(--ds-text-tertiary);
  font-size: 14px;
}

.issue-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.issue-item {
  padding: 16px 18px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  border-left: 4px solid var(--ds-primary);
}

.issue-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.issue-location {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.issue-desc {
  font-size: 14px;
  color: var(--ds-text);
  line-height: 1.7;
  margin-bottom: 8px;
}

.issue-suggestion {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.7;
  padding: 10px 12px;
  background: rgba(77, 107, 254, 0.05);
  border-radius: 6px;
}

.suggestion-label {
  font-weight: 600;
  color: var(--ds-primary);
}

.suggestion-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}

.issues-tools {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.suggestion-text {
  white-space: pre-wrap;
  word-break: break-word;
}

@media (max-width: 640px) {
  .score-wrap {
    gap: 20px;
  }
  .issue-stats {
    gap: 16px;
  }
}
</style>
