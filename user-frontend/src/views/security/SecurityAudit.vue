<script setup>
import { reactive, ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { securityAudit } from '../../api/security'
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

const languageOptions = [
  { label: 'Java', value: 'Java' },
  { label: 'JavaScript', value: 'JavaScript' },
  { label: 'Python', value: 'Python' },
  { label: 'Go', value: 'Go' },
  { label: 'PHP', value: 'PHP' },
  { label: 'C++', value: 'C++' },
  { label: 'C#', value: 'C#' },
  { label: 'SQL', value: 'SQL' },
  { label: 'Shell', value: 'Shell' },
  { label: 'HTML/CSS', value: 'HTML/CSS' }
]

const severityColors = {
  low: 'success',
  medium: 'warning',
  high: 'danger',
  critical: 'danger'
}

const severityLabels = {
  low: '低风险',
  medium: '中风险',
  high: '高风险',
  critical: '严重'
}

const riskTypeLabels = {
  sql_injection: 'SQL注入',
  xss: 'XSS攻击',
  data_leakage: '数据泄露',
  privilege_escalation: '越权访问',
  csrf: 'CSRF攻击',
  command_injection: '命令注入',
  file_upload: '文件上传',
  crypto: '加密安全',
  input_validation: '输入验证',
  other: '其他风险'
}

const form = reactive({
  code: '',
  language: 'Java',
  // 任务类型由历史/模板回填，不参与接口请求
  taskType: ''
})

// 任务历史/市场模板回填：prompt/text 等写入待审计代码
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

const auditing = ref(false)
const result = ref(null)
const hasResult = ref(false)
const activeTab = ref('overview')
const featureCosts = ref({})
const featureCost = ref(0)
const featureEnabled = ref(true)

const auditCost = computed(() => featureCosts.value['security_audit'] || 1)

const riskLevelColor = computed(() => {
  if (!result.value) return ''
  const level = result.value.riskLevel
  return level === 'safe'
    ? 'success'
    : level === 'low'
      ? 'info'
      : level === 'medium'
        ? 'warning'
        : 'danger'
})

const riskLevelLabel = computed(() => {
  if (!result.value) return ''
  const level = result.value.riskLevel
  return level === 'safe'
    ? '安全'
    : level === 'low'
      ? '低风险'
      : level === 'medium'
        ? '中风险'
        : level === 'high'
          ? '高风险'
          : '严重'
})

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
    const res = await estimatePointsByFeature('security_audit')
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

// 复制单条修复片段，优先复制“修复后代码”
const copyFixSnippet = (suggestion) => {
  const text =
    suggestion.afterCode ||
    [suggestion.description, suggestion.explanation].filter(Boolean).join('\n')
  copyText(text, '修复片段已复制')
}

// 复制全部修复建议
const copyAllFixes = () => {
  const list = result.value?.suggestions || []
  if (!list.length) {
    ElMessage.warning('暂无修复建议可复制')
    return
  }
  const text = list
    .map((s, i) => {
      const parts = [`【${i + 1}】${s.type || '修复建议'}`, s.description || '']
      if (s.beforeCode) parts.push(`修复前：\n${s.beforeCode}`)
      if (s.afterCode) parts.push(`修复后：\n${s.afterCode}`)
      if (s.explanation) parts.push(`说明：${s.explanation}`)
      return parts.filter(Boolean).join('\n')
    })
    .join('\n\n')
  copyText(text, '全部修复建议已复制')
}

// 拼接完整审计报告（用于复制/下载）
const buildReport = () => {
  const r = result.value
  if (!r) return ''
  const lines = [
    '# 代码安全审计报告',
    '',
    `风险评分：${r.riskScore ?? '--'}/100`,
    `风险等级：${riskLevelLabel.value}`,
    ''
  ]
  if (r.summary) {
    lines.push('## 审计摘要', r.summary, '')
  }
  lines.push('## 风险列表')
  const risks = r.risks || []
  if (!risks.length) {
    lines.push('未检测到安全漏洞。', '')
  } else {
    risks.forEach((risk, index) => {
      lines.push(
        `### ${index + 1}. ${riskTypeLabels[risk.type] || risk.type}（${
          severityLabels[risk.severity] || risk.severity
        }）`
      )
      if (risk.title) lines.push(risk.title)
      if (risk.description) lines.push(risk.description)
      if (risk.location) lines.push('位置：' + risk.location)
      lines.push('')
    })
  }
  lines.push('## 修复建议')
  const suggestions = r.suggestions || []
  if (!suggestions.length) {
    lines.push('暂无修复建议。')
  } else {
    suggestions.forEach((s, index) => {
      lines.push(`### ${index + 1}. ${s.type || '修复建议'}`, s.description || '')
      if (s.beforeCode) lines.push('修复前：\n```\n' + s.beforeCode + '\n```')
      if (s.afterCode) lines.push('修复后：\n```\n' + s.afterCode + '\n```')
      if (s.explanation) lines.push('说明：' + s.explanation)
      lines.push('')
    })
  }
  return lines.join('\n')
}

const copyReport = () => {
  const text = buildReport()
  if (!text) {
    ElMessage.warning('暂无审计报告可复制')
    return
  }
  copyText(text, '审计报告已复制')
}

const handleDownloadReport = () => {
  const text = buildReport()
  if (!text) {
    ElMessage.warning('暂无审计报告可下载')
    return
  }
  const name = `${safeFileName('security-audit')}-${Date.now()}.md`
  downloadBlob(new Blob([text], { type: 'text/markdown;charset=utf-8' }), name)
  ElMessage.success('已下载审计报告')
}

/* ---------- 本地历史（最近 5 次结果） ---------- */
const HISTORY_KEY = 'security_audit_history'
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
  hasResult.value = !!result.value
  activeTab.value = 'overview'
  historyVisible.value = false
  if (result.value) ElMessage.success('已恢复历史结果')
}

const handleAudit = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('security_audit')) return
  if (!form.code.trim()) {
    ElMessage.warning('请输入要审计的代码')
    return
  }
  auditing.value = true
  hasResult.value = true
  result.value = null
  try {
    const data = await securityAudit({
      code: form.code.trim(),
      language: form.language
    })
    result.value = data
    saveHistory()
    ElMessage.success('审计完成')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e.message || '审计失败')
    }
  } finally {
    auditing.value = false
  }
}

fetchFeatureCosts()
fetchPoints()
fetchFeatureCost()
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">安全审计助手</h1>
        <p class="section-subtitle">检测代码中的安全漏洞，包括SQL注入、XSS、敏感信息泄露等</p>
      </div>

      <div class="row">
        <div class="col-left">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">代码安全审计</span>
                <el-button size="small" text @click="openHistory">历史</el-button>
              </div>
            </template>

            <el-form label-position="top">
              <el-form-item label="编程语言">
                <el-select v-model="form.language" placeholder="请选择编程语言">
                  <el-option
                    v-for="opt in languageOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </el-form-item>

              <el-form-item label="代码">
                <el-input
                  v-model="form.code"
                  type="textarea"
                  :rows="10"
                  placeholder="请粘贴要审计的代码，AI将检测其中的安全漏洞..."
                  maxlength="20000"
                  show-word-limit
                />
              </el-form-item>
            </el-form>

            <div v-if="auditing" class="loading-inline">
              <div class="spinner"></div>
              <span>AI正在审计代码...</span>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="auditCost"
              feature-label="安全审计"
              :enabled="featureEnabled"
            />

            <div class="action-row">
              <el-button
                type="primary"
                :loading="auditing"
                :disabled="!featureEnabled"
                @click="handleAudit"
              >
                {{ auditing ? '审计中...' : '开始审计' }}
              </el-button>
            </div>
          </el-card>
        </div>

        <div class="col-right">
          <el-card v-if="result" shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">审计结果</span>
                <div class="header-actions">
                  <el-button size="small" text @click="copyReport">复制报告</el-button>
                  <el-button size="small" text @click="handleDownloadReport">下载报告</el-button>
                  <el-button size="small" text @click="openHistory">历史</el-button>
                  <el-tag :type="riskLevelColor" size="small">{{ riskLevelLabel }}</el-tag>
                </div>
              </div>
            </template>

            <el-tabs v-model="activeTab" type="card">
              <el-tab-pane label="审计概览">
                <div class="overview-section">
                  <div class="risk-summary">
                    <span class="risk-score" :class="riskLevelColor"
                      >风险评分: {{ result.riskScore }}/100</span
                    >
                    <el-tag :type="riskLevelColor" size="small">{{ riskLevelLabel }}</el-tag>
                  </div>
                  <div v-if="result.summary" class="result-summary">{{ result.summary }}</div>
                  <div v-if="result.safe" class="safe-message">
                    <div class="safe-icon">✓</div>
                    <div class="safe-text">代码安全，未检测到安全漏洞</div>
                  </div>
                </div>
              </el-tab-pane>

              <el-tab-pane label="风险列表">
                <div v-if="result.risks && result.risks.length" class="risks-list">
                  <div
                    v-for="(risk, index) in result.risks"
                    :key="index"
                    class="risk-item"
                    :class="'severity-' + risk.severity"
                  >
                    <div class="risk-header">
                      <span class="risk-type">{{ riskTypeLabels[risk.type] || risk.type }}</span>
                      <el-tag :type="severityColors[risk.severity]" size="small">
                        {{ severityLabels[risk.severity] || risk.severity }}
                      </el-tag>
                    </div>
                    <div class="risk-title">{{ risk.title }}</div>
                    <div class="risk-desc">{{ risk.description }}</div>
                    <div v-if="risk.location" class="risk-location">位置: {{ risk.location }}</div>
                  </div>
                </div>
                <div v-else-if="result.safe" class="safe-message">
                  <div class="safe-icon">✓</div>
                  <div class="safe-text">代码安全，未检测到安全漏洞</div>
                </div>
                <div v-else class="empty-hint">暂无风险数据</div>
              </el-tab-pane>

              <el-tab-pane label="修复建议">
                <div v-if="result.suggestions && result.suggestions.length" class="fix-toolbar">
                  <el-button size="small" plain @click="copyAllFixes">复制全部建议</el-button>
                </div>
                <div
                  v-if="result.suggestions && result.suggestions.length"
                  class="suggestions-list"
                >
                  <div
                    v-for="(suggestion, index) in result.suggestions"
                    :key="index"
                    class="suggestion-item"
                  >
                    <div class="suggestion-header">
                      <span class="suggestion-type">{{ suggestion.type }}</span>
                      <el-button
                        link
                        type="primary"
                        size="small"
                        @click="copyFixSnippet(suggestion)"
                        >复制修复片段</el-button
                      >
                    </div>
                    <div class="suggestion-desc">{{ suggestion.description }}</div>
                    <div v-if="suggestion.beforeCode" class="code-compare">
                      <div class="code-before">
                        <span class="code-label">修复前</span>
                        <pre class="code-block">{{ suggestion.beforeCode }}</pre>
                      </div>
                      <div class="code-after">
                        <span class="code-label">修复后</span>
                        <pre class="code-block">{{ suggestion.afterCode }}</pre>
                      </div>
                    </div>
                    <div v-if="suggestion.explanation" class="suggestion-explanation">
                      说明: {{ suggestion.explanation }}
                    </div>
                  </div>
                </div>
                <div v-else class="empty-hint">暂无修复建议</div>
              </el-tab-pane>
            </el-tabs>
          </el-card>

          <el-card v-else-if="auditing" shadow="never" class="panel-card">
            <div class="loading-inline">
              <div class="spinner"></div>
              <span>AI正在审计代码...</span>
            </div>
          </el-card>

          <el-card v-else shadow="never" class="panel-card empty-card">
            <div class="empty-state">
              <div class="empty-icon">🔒</div>
              <div class="empty-title">开始安全审计</div>
              <div class="empty-desc">输入代码，AI将自动检测安全漏洞并提供修复建议</div>
            </div>
          </el-card>
        </div>
      </div>
    </div>

    <!-- 本地历史结果 -->
    <el-dialog v-model="historyVisible" title="最近结果（最多 5 条）" width="min(640px, 94vw)">
      <div v-if="!historyList.length" class="empty-hint">暂无历史记录</div>
      <div v-else class="risks-list">
        <div v-for="(item, i) in historyList" :key="i" class="risk-item severity-low">
          <div class="risk-header">
            <span class="risk-type">#{{ i + 1 }} · {{ item.time }}</span>
            <el-button link type="primary" size="small" @click="restoreHistory(item)"
              >恢复</el-button
            >
          </div>
          <div class="risk-desc">
            风险评分 {{ item.result?.riskScore ?? '--' }}/100 ·
            {{ (item.result?.risks || []).length }} 个风险
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.office-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  animation: fadeInUp 0.5s ease both;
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

/* 移动端：前后代码对比改为单列，避免横向挤压 */
@media (max-width: 768px) {
  .row {
    grid-template-columns: 1fr;
  }
  .code-compare {
    grid-template-columns: 1fr;
  }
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

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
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

/* 审计概览 */
.overview-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.risk-summary {
  display: flex;
  align-items: center;
  gap: 12px;
}

.risk-score {
  font-size: 16px;
  font-weight: 700;
}

.risk-score.success {
  color: #67c23a;
}
.risk-score.info {
  color: #909399;
}
.risk-score.warning {
  color: #e6a23c;
}
.risk-score.danger {
  color: #f56c6c;
}

.result-summary {
  padding: 12px 16px;
  background: var(--ds-bg-page);
  border-left: 4px solid var(--ds-primary);
  border-radius: 8px;
  font-size: 14px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

/* 安全消息 */
.safe-message {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 48px 24px;
  background: rgba(103, 194, 58, 0.06);
  border-radius: 12px;
}

.safe-icon {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: #67c23a;
  color: #fff;
  font-size: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
}

.safe-text {
  font-size: 16px;
  font-weight: 600;
  color: #67c23a;
}

/* 风险列表 */
.risks-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.risk-item {
  padding: 16px;
  border-radius: 12px;
  border-left: 4px solid;
}

.risk-item.severity-low {
  background: rgba(103, 194, 58, 0.06);
  border-color: #67c23a;
}

.risk-item.severity-medium {
  background: rgba(230, 162, 60, 0.06);
  border-color: #e6a23c;
}

.risk-item.severity-high,
.risk-item.severity-critical {
  background: rgba(245, 108, 108, 0.06);
  border-color: #f56c6c;
}

.risk-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.risk-type {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
}

.risk-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 4px;
}

.risk-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.risk-location {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 8px;
}

/* 修复建议 */
.suggestions-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.suggestion-item {
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: 12px;
}

.suggestion-header {
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.fix-toolbar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 12px;
}

.suggestion-type {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  padding: 2px 8px;
  background: rgba(212, 168, 87, 0.1);
  border-radius: 4px;
}

.suggestion-desc {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
}

.code-compare {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-bottom: 12px;
}

.code-before,
.code-after {
  display: flex;
  flex-direction: column;
}

.code-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
}

.code-block {
  background: #1a1a2e;
  color: #e6e8f0;
  padding: 12px;
  border-radius: 8px;
  font-size: 12px;
  overflow-x: auto;
  margin: 0;
}

.suggestion-explanation {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  padding-top: 8px;
  border-top: 1px solid var(--ds-border);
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
</style>
