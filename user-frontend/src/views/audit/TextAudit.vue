<script setup>
import { onMounted, reactive, ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { auditText, getAuditRecords, getAuditRecordDetail } from '../../api/audit'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import { downloadBlob, safeFileName } from '../../utils/download'
import { getPrefillParams } from '../../utils/prefill'
import { formatDateTime } from '../../utils/datetime'
import PointsEstimate from '../../components/PointsEstimate.vue'

const router = useRouter()
const route = useRoute()

const text = ref('')
const prefillTip = ref('')
const loading = ref(false)
const result = ref(null)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailRecord = ref(null)

const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

const history = ref([])
const historyTotal = ref(0)
const historyLoading = ref(false)
const query = reactive({ current: 1, size: 10, auditType: 'text' })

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

const overallScorePct = computed(() => {
  if (!result.value || result.value.overallScore == null) return 0
  const v = Number(result.value.overallScore)
  return Math.min(100, Math.max(0, v))
})

const riskColor = computed(() => {
  if (!result.value) return '#67c23a'
  return (RISK_META[result.value.riskLevel] || {}).color || '#67c23a'
})

const dimensions = computed(() => {
  if (!result.value || !result.value.dimensions) return []
  let obj = result.value.dimensions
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
})

const riskWords = computed(() => {
  if (!result.value || !result.value.riskWords) return []
  let v = result.value.riskWords
  if (typeof v === 'string') {
    try {
      v = JSON.parse(v)
    } catch (e) {
      v = []
    }
  }
  return Array.isArray(v) ? v : []
})

// 风险词高亮: 将原文中命中的风险词标红
const highlightedContent = computed(() => {
  const raw = text.value || ''
  if (!raw) return ''
  const words = riskWords.value
  if (!words || words.length === 0) {
    return escapeHtml(raw)
  }
  // 按长度降序避免短词覆盖长词
  const sorted = [...words].sort((a, b) => b.length - a.length)
  let escaped = escapeHtml(raw)
  for (const w of sorted) {
    if (!w) continue
    const escapedWord = escapeHtml(w)
    const re = new RegExp(escapeRegExp(escapedWord), 'g')
    escaped = escaped.replace(re, `<span class="risk-word">${escapedWord}</span>`)
  }
  return escaped
})

function escapeHtml(s) {
  return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

function escapeRegExp(s) {
  return String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function formatTime(val) {
  return formatDateTime(val, '-')
}

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('audit_text')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

async function onAudit() {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!text.value || !text.value.trim()) {
    ElMessage.warning('请输入待审核文本')
    return
  }
  loading.value = true
  result.value = null
  try {
    const data = await auditText(text.value)
    result.value = data
    ElMessage.success('审核完成')
    loadHistory()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

async function loadHistory() {
  historyLoading.value = true
  try {
    const res = await getAuditRecords(query)
    const page = res || {}
    history.value = page.records || []
    historyTotal.value = page.total || 0
  } catch (e) {
    history.value = []
  } finally {
    historyLoading.value = false
  }
}

function onPageChange(p) {
  query.current = p
  loadHistory()
}

// 历史记录可下钻查看完整结果，并直接带入申诉
async function openRecord(row) {
  if (!row || row.id == null) return
  detailRecord.value = row
  detailVisible.value = true
  detailLoading.value = true
  try {
    const data = await getAuditRecordDetail(row.id)
    if (data) detailRecord.value = data
  } catch (e) {
    // 详情失败时仍展示列表中的基础信息
  } finally {
    detailLoading.value = false
  }
}

function goAppeal(recordId) {
  if (recordId == null) {
    ElMessage.warning('该记录暂不支持申诉')
    return
  }
  router.push({ path: '/audit/appeals', query: { auditRecordId: String(recordId) } })
}

function currentRecordId() {
  const data = result.value
  return data ? data.id || data.recordId || data.auditRecordId : null
}

// 导出时明确区分「当前审核结果」与「历史详情」，避免导出到旧记录
function pickExportData(source) {
  const data = source === 'detail' ? detailRecord.value : result.value
  return data
}

function recordIdOf(data) {
  return data ? data.id || data.recordId || data.auditRecordId : null
}

async function copyAuditResult(source = 'result') {
  const data = pickExportData(source)
  if (!data) return
  try {
    await navigator.clipboard.writeText(JSON.stringify(data, null, 2))
    ElMessage.success('审核结果已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择内容')
    }
  }
}

function exportAuditResult(source = 'result') {
  const data = pickExportData(source)
  if (!data) return
  const blob = new Blob([JSON.stringify(data, null, 2)], {
    type: 'application/json;charset=utf-8'
  })
  downloadBlob(blob, safeFileName(`审核报告-${recordIdOf(data) || Date.now()}.json`))
  ElMessage.success('审核报告已导出')
}

// 解析维度分数（兼容字符串 JSON）
function parseDimensions(data) {
  let obj = data?.dimensions
  if (!obj) return {}
  if (typeof obj === 'string') {
    try {
      obj = JSON.parse(obj)
    } catch (e) {
      obj = {}
    }
  }
  return obj || {}
}

function exportAuditCsv(source = 'result') {
  const data = pickExportData(source)
  if (!data) return
  const dims = parseDimensions(data)
  const rows = [
    ['记录编号', recordIdOf(data) ?? ''],
    ['风险等级', (RISK_META[data.riskLevel] || {}).label || data.riskLevel || ''],
    ['审核状态', (STATUS_META[data.status] || {}).label || data.status || ''],
    ['综合评分', data.overallScore ?? ''],
    ['审核内容', data.inputContent || ''],
    [
      '风险词',
      typeof data.riskWords === 'string' ? data.riskWords : JSON.stringify(data.riskWords || [])
    ],
    ...DIMENSION_META.map((d) => [d.label + '风险分', dims[d.key] ?? '']),
    ['创建时间', formatTime(data.createTime)]
  ]
  const csv =
    '\ufeff' +
    ['字段,值', ...rows.map(([k, v]) => `"${String(k).replace(/"/g, '""')}","${String(v ?? '').replace(/"/g, '""')}"`)].join('\n')
  downloadBlob(
    new Blob([csv], { type: 'text/csv;charset=utf-8;' }),
    safeFileName(`审核记录-${recordIdOf(data) || Date.now()}.csv`)
  )
  ElMessage.success('CSV 已导出')
}

function exportAuditMarkdown(source = 'result') {
  const data = pickExportData(source)
  if (!data) return
  const dims = parseDimensions(data)
  const lines = [
    '# 审核记录报告',
    '',
    `- 记录编号：${recordIdOf(data) ?? '-'}`,
    `- 风险等级：${(RISK_META[data.riskLevel] || {}).label || data.riskLevel || '-'}`,
    `- 审核状态：${(STATUS_META[data.status] || {}).label || data.status || '-'}`,
    `- 综合评分：${data.overallScore ?? '-'}`,
    `- 创建时间：${formatTime(data.createTime)}`,
    '',
    '## 审核内容',
    '',
    data.inputContent || '-',
    '',
    '## 维度分数',
    '',
    ...DIMENSION_META.map((d) => `- ${d.label}：${dims[d.key] ?? 0}`),
    '',
    '## 风险词',
    '',
    (Array.isArray(data.riskWords) ? data.riskWords.join('、') : data.riskWords) || '未命中风险词'
  ]
  downloadBlob(
    new Blob([lines.join('\n')], { type: 'text/markdown;charset=utf-8' }),
    safeFileName(`审核记录-${recordIdOf(data) || Date.now()}.md`)
  )
  ElMessage.success('Markdown 已导出')
}

// 读取市场/案例预填内容，填入待审核文本框
const applyPrefill = () => {
  const params = getPrefillParams(route)
  const content = params.text || params.content || params.prompt || params.userPrompt
  if (content) {
    text.value = String(content)
    return
  }
  // 模板仅声明审核规则时，展示模板要求供用户替换为待审核文本
  const extra = Object.entries(params)
    .filter(([, value]) => value != null && value !== '')
    .map(([key, value]) => `${key}：${value}`)
    .join('，')
  if (extra) prefillTip.value = `已载入模板审核要求：${extra}`
}

onMounted(() => {
  applyPrefill()
  loadHistory()
  fetchPoints()
  fetchFeatureCost()
})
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
      <div class="audit-layout">
        <!-- 左侧: 输入 + 结果 -->
        <div class="audit-main">
          <el-card shadow="never" class="input-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">文本审核</span>
                <el-tag size="small" type="info">五维度风险评估</el-tag>
              </div>
            </template>
            <el-input
              v-model="text"
              type="textarea"
              :rows="8"
              placeholder="请输入待审核文本,系统将从涉政/色情/暴力/广告/辱骂五个维度评估风险..."
              maxlength="50000"
              show-word-limit
            />
            <PointsEstimate
              :balance="points ?? 0"
              :cost="featureCost"
              :enabled="featureEnabled"
              feature-label="文本审核"
            />
            <div class="actions">
              <el-button @click="(text = ''), (result = null)">清空</el-button>
              <el-button
                type="primary"
                :loading="loading"
                :disabled="!featureEnabled"
                @click="onAudit"
              >
                {{ loading ? '审核中...' : '开始审核' }}
              </el-button>
            </div>
          </el-card>

          <el-card v-if="result" shadow="never" class="result-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">审核结果</span>
                <div class="result-actions">
                  <el-button size="small" @click="copyAuditResult">复制结果</el-button>
                  <el-button size="small" @click="exportAuditCsv">导出 CSV</el-button>
                  <el-button size="small" @click="exportAuditMarkdown">导出 Markdown</el-button>
                  <el-button size="small" @click="exportAuditResult">导出 JSON</el-button>
                  <el-button size="small" type="warning" plain @click="goAppeal(currentRecordId())"
                    >发起申诉</el-button
                  >
                </div>
              </div>
            </template>

            <!-- 综合评分进度条 -->
            <div class="overall">
              <div class="overall-label">综合风险评分</div>
              <div class="overall-score" :style="{ color: riskColor }">
                {{ Number(result.overallScore ?? 0).toFixed(2) }}
                <span class="overall-unit">/100</span>
              </div>
              <el-progress
                :percentage="overallScorePct"
                :color="riskColor"
                :stroke-width="14"
                :show-text="false"
                class="overall-bar"
              />
              <div class="overall-status">
                风险等级:
                <el-tag size="small" :type="(RISK_META[result.riskLevel] || {}).type || 'info'">
                  {{ (RISK_META[result.riskLevel] || {}).label || result.riskLevel }}
                </el-tag>
                <span class="status-sep">状态:</span>
                <el-tag size="small" :type="(STATUS_META[result.status] || {}).type || 'info'">
                  {{ (STATUS_META[result.status] || {}).label || result.status }}
                </el-tag>
                <span v-if="currentRecordId()" class="record-id"
                  >记录编号：{{ currentRecordId() }}</span
                >
              </div>
            </div>

            <!-- 五个维度分数卡片 -->
            <div class="dim-grid">
              <div
                v-for="dim in dimensions"
                :key="dim.key"
                class="dim-card"
                :style="{ borderTopColor: dim.color }"
              >
                <div class="dim-label">{{ dim.label }}</div>
                <div class="dim-score" :style="{ color: dim.color }">
                  {{ Number(dim.score || 0).toFixed(1) }}
                </div>
                <el-progress
                  :percentage="Math.min(100, Math.max(0, Number(dim.score || 0)))"
                  :color="dim.color"
                  :stroke-width="8"
                  :show-text="false"
                />
              </div>
            </div>

            <!-- 风险词高亮展示 -->
            <div class="risk-section">
              <div class="section-title">
                风险词高亮
                <el-tag v-if="riskWords.length" size="small" type="danger">
                  命中 {{ riskWords.length }} 个
                </el-tag>
                <el-tag v-else size="small" type="success">未命中风险词</el-tag>
              </div>
              <div v-if="riskWords.length" class="risk-words-list">
                <span v-for="(w, i) in riskWords" :key="i" class="risk-word-chip">{{ w }}</span>
              </div>
              <div v-if="text" class="highlighted-box" v-html="highlightedContent"></div>
            </div>
          </el-card>
        </div>

        <!-- 右侧: 历史记录 -->
        <div class="audit-side">
          <el-card shadow="never" class="history-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">历史记录</span>
                <el-button link type="primary" @click="loadHistory">刷新</el-button>
              </div>
            </template>
            <div v-loading="historyLoading" class="history-list">
              <div v-if="!history.length && !historyLoading" class="empty">暂无审核记录</div>
              <div
                v-for="row in history"
                :key="row.id"
                class="history-item clickable"
                @click="openRecord(row)"
              >
                <div class="row1">
                  <el-tag size="small" :type="(RISK_META[row.riskLevel] || {}).type || 'info'">
                    {{ (RISK_META[row.riskLevel] || {}).label || row.riskLevel }}
                  </el-tag>
                  <el-tag size="small" :type="(STATUS_META[row.status] || {}).type || 'info'">
                    {{ (STATUS_META[row.status] || {}).label || row.status }}
                  </el-tag>
                  <span class="row-id">#{{ row.id }}</span>
                  <span class="row-score">{{ Number(row.overallScore ?? 0).toFixed(1) }}</span>
                </div>
                <div class="row-content">
                  {{ (row.inputContent || '').slice(0, 80)
                  }}{{ (row.inputContent || '').length > 80 ? '...' : '' }}
                </div>
                <div class="row-time">{{ formatTime(row.createTime) }}</div>
              </div>
            </div>
            <div class="pagination">
              <el-pagination
                v-model:current-page="query.current"
                v-model:page-size="query.size"
                background
                size="small"
                layout="prev, pager, next"
                :total="historyTotal"
                @current-change="onPageChange"
              />
            </div>
          </el-card>
        </div>
      </div>
    </div>

    <!-- 详情抽屉：展示完整记录与记录ID -->
    <el-drawer v-model="detailVisible" title="审核记录详情" size="min(560px, 94vw)">
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detailRecord">
          <div class="detail-grid">
            <div>记录编号：{{ detailRecord.id || '-' }}</div>
            <div>
              风险等级：{{ (RISK_META[detailRecord.riskLevel] || {}).label || detailRecord.riskLevel }}
            </div>
            <div>
              审核状态：{{ (STATUS_META[detailRecord.status] || {}).label || detailRecord.status }}
            </div>
            <div>综合评分：{{ Number(detailRecord.overallScore ?? 0).toFixed(2) }}</div>
            <div>审核类型：{{ detailRecord.auditType || 'text' }}</div>
            <div>创建时间：{{ formatTime(detailRecord.createTime) }}</div>
          </div>
          <div class="detail-block">
            <div class="detail-label">审核内容</div>
            <div class="detail-text">{{ detailRecord.inputContent || '-' }}</div>
          </div>
          <div class="detail-block">
            <div class="detail-label">风险词</div>
            <div class="detail-text">{{ detailRecord.riskWords || '未命中风险词' }}</div>
          </div>
          <div class="detail-block">
            <div class="detail-label">维度分数</div>
            <div class="detail-text">
              <div
                v-for="dim in DIMENSION_META"
                :key="dim.key"
                class="detail-dim"
              >
                <span>{{ dim.label }}</span>
                <span>{{ parseDimensions(detailRecord)[dim.key] ?? 0 }}</span>
              </div>
            </div>
          </div>
          <div class="detail-block">
            <div class="detail-label">完整记录</div>
            <pre class="detail-raw">{{ JSON.stringify(detailRecord, null, 2) }}</pre>
          </div>
        </template>
      </div>
      <div class="detail-footer">
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button @click="copyAuditResult('detail')">复制结果</el-button>
        <el-button @click="exportAuditCsv('detail')">导出 CSV</el-button>
        <el-button @click="exportAuditMarkdown('detail')">导出 Markdown</el-button>
        <el-button @click="exportAuditResult('detail')">导出 JSON</el-button>
        <el-button type="warning" @click="goAppeal(detailRecord?.id)">发起申诉</el-button>
      </div>
    </el-drawer>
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

.audit-layout {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 20px;
}

@media (max-width: 980px) {
  .audit-layout {
    grid-template-columns: 1fr;
  }
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.result-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.status-sep {
  margin-left: 8px;
}

.record-id {
  margin-left: 10px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.history-item.clickable {
  cursor: pointer;
}

.history-item.clickable:hover {
  background: rgba(77, 107, 254, 0.06);
}

.row-id {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 20px;
  font-size: 13px;
  color: var(--ds-text);
  margin-bottom: 16px;
}

.detail-block {
  margin-top: 12px;
}

.detail-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
}

.detail-text {
  padding: 10px 12px;
  background: var(--ds-bg-page, #faf8f5);
  border-radius: 8px;
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.detail-dim {
  display: flex;
  justify-content: space-between;
  padding: 2px 0;
}

.detail-raw {
  margin: 0;
  padding: 10px 12px;
  background: var(--ds-bg-page, #faf8f5);
  border-radius: 8px;
  font-family: var(--ds-font-mono);
  font-size: 12px;
  line-height: 1.6;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.detail-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--ds-border);
}

.card-title {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.input-card :deep(.el-textarea__inner) {
  font-size: 14px;
  line-height: 1.7;
  resize: vertical;
}

.actions {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.overall {
  margin-bottom: 20px;
  padding: 16px 20px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.04), rgba(18, 194, 194, 0.04));
  border-radius: var(--ds-radius);
  border: 1px solid var(--ds-border);
}

.overall-label {
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.overall-score {
  font-family: var(--ds-font-display);
  font-size: 32px;
  font-weight: 700;
  margin: 4px 0 8px;
  letter-spacing: -0.02em;
}

.overall-unit {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  font-weight: 500;
}

.overall-bar {
  margin-top: 4px;
}

.overall-status {
  margin-top: 10px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  display: flex;
  align-items: center;
  gap: 6px;
}

.dim-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px;
  margin-bottom: 20px;
}

@media (max-width: 760px) {
  .dim-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

.dim-card {
  border: 1px solid var(--ds-border);
  border-top: 3px solid #67c23a;
  border-radius: var(--ds-radius-sm);
  padding: 12px 10px;
  background: #fff;
  transition: var(--ds-transition);
}

.dim-card:hover {
  box-shadow: var(--ds-shadow);
  transform: translateY(-2px);
}

.dim-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.dim-score {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  margin: 4px 0 6px;
}

.risk-section {
  border-top: 1px dashed var(--ds-border);
  padding-top: 14px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.risk-words-list {
  margin-bottom: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.risk-word-chip {
  font-size: 12px;
  color: #f56c6c;
  background: rgba(245, 108, 108, 0.1);
  padding: 3px 8px;
  border-radius: 6px;
  font-weight: 600;
}

.highlighted-box {
  background: #fafbfc;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  padding: 12px 14px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 280px;
  overflow: auto;
}

.highlighted-box :deep(.risk-word) {
  color: #fff;
  background: #f56c6c;
  padding: 1px 4px;
  border-radius: 3px;
  font-weight: 600;
}

.history-card {
  position: sticky;
  top: 88px;
}

.history-list {
  max-height: 580px;
  overflow-y: auto;
}

.empty {
  text-align: center;
  color: var(--ds-text-tertiary);
  padding: 30px 0;
  font-size: 13px;
}

.history-item {
  padding: 10px 0;
  border-bottom: 1px dashed var(--ds-border);
}

.history-item:last-child {
  border-bottom: none;
}

.row1 {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}

.row-score {
  margin-left: auto;
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-weight: 600;
}

.row-content {
  font-size: 13px;
  color: var(--ds-text);
  line-height: 1.5;
  margin-bottom: 4px;
  word-break: break-word;
}

.row-time {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.pagination {
  margin-top: 12px;
  display: flex;
  justify-content: center;
}
</style>
