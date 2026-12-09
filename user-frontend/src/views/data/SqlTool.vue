<script setup>
import { ref, reactive } from 'vue'
import { ElMessage, ElTag } from 'element-plus'
import { optimizeSql, auditSql } from '../../api/data'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import PointsEstimate from '../../components/PointsEstimate.vue'

const activeTab = ref('optimize')

const DEFAULT_SQL = `SELECT * FROM orders o
LEFT JOIN users u ON o.user_id = u.id
LEFT JOIN products p ON o.product_id = p.id
WHERE o.status = 'completed'
AND o.created_at >= '2024-01-01'
ORDER BY o.amount DESC
LIMIT 100`

// 两个 Tab 各自维护 SQL、结果与历史，切换时互不覆盖
const optimizeState = reactive({ sql: DEFAULT_SQL, dbType: 'mysql', result: null })
const auditState = reactive({ sql: DEFAULT_SQL, dbType: 'mysql', result: null })

const loading = ref(false)
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)
// 安全审计使用独立功能计费，避免与 SQL 优化共用一个价格
const auditCost = ref(0)
const auditEnabled = ref(true)

/* ---------- 历史记录（localStorage） ---------- */
const HISTORY_LIMIT = 20
const historyKey = (kind) => `sql_tool_history_${kind}`

const loadHistory = (kind) => {
  try {
    const arr = JSON.parse(localStorage.getItem(historyKey(kind)) || '[]')
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return []
  }
}
const optimizeHistory = ref(loadHistory('optimize'))
const auditHistory = ref(loadHistory('audit'))

const saveHistory = (kind, list) => {
  try {
    localStorage.setItem(historyKey(kind), JSON.stringify(list.slice(0, HISTORY_LIMIT)))
  } catch (e) {
    /* ignore */
  }
}

const recordHistory = (kind, sql, dbType, summary) => {
  const target = kind === 'optimize' ? optimizeHistory : auditHistory
  target.value.unshift({
    id: Date.now() + '-' + Math.random().toString(36).slice(2, 6),
    sql,
    dbType,
    summary,
    time: new Date().toLocaleString()
  })
  target.value = target.value.slice(0, HISTORY_LIMIT)
  saveHistory(kind, target.value)
}

const restoreHistory = (kind, item) => {
  const state = kind === 'optimize' ? optimizeState : auditState
  state.sql = item.sql
  state.dbType = item.dbType || 'mysql'
  state.result = null
  ElMessage.success('已载入历史 SQL')
}

const clearHistory = (kind) => {
  const target = kind === 'optimize' ? optimizeHistory : auditHistory
  target.value = []
  saveHistory(kind, [])
  ElMessage.success('历史记录已清空')
}

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('data_optimize')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
  // 安全审计单独查询价格与权限
  try {
    const res = await estimatePointsByFeature('data_security_audit')
    auditCost.value = res?.cost || 0
    auditEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    auditCost.value = 0
    auditEnabled.value = false
  }
}

const handleOptimize = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!optimizeState.sql.trim()) {
    ElMessage.warning('请输入 SQL 语句')
    return
  }
  loading.value = true
  optimizeState.result = null
  try {
    const res = await optimizeSql({
      sql: optimizeState.sql,
      dbType: optimizeState.dbType
    })
    optimizeState.result = res
    recordHistory(
      'optimize',
      optimizeState.sql,
      optimizeState.dbType,
      res.performanceImprovementPercent
        ? `预计提升 ${res.performanceImprovementPercent}%`
        : '优化完成'
    )
    ElMessage.success('SQL 优化完成')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('优化失败，请重试')
    }
  } finally {
    loading.value = false
  }
}

const handleAudit = async () => {
  if (!auditEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!auditState.sql.trim()) {
    ElMessage.warning('请输入 SQL 语句')
    return
  }
  loading.value = true
  auditState.result = null
  try {
    const res = await auditSql({
      sql: auditState.sql,
      dbType: auditState.dbType
    })
    auditState.result = res
    recordHistory(
      'audit',
      auditState.sql,
      auditState.dbType,
      res.isSafe ? '安全' : `检测到 ${res.risks?.length || 0} 个风险`
    )
    if (res.isSafe) {
      ElMessage.success('SQL 安全检测通过')
    } else {
      ElMessage.warning(`检测到 ${res.risks?.length || 0} 个安全风险`)
    }
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error('安全审计失败，请重试')
    }
  } finally {
    loading.value = false
  }
}

const handleCopy = async (text, msg = '已复制') => {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(msg)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败')
    }
  }
}

const levelColors = {
  safe: 'success',
  low: 'info',
  medium: 'warning',
  high: 'danger',
  critical: 'danger'
}

const typeLabels = {
  sql_injection: 'SQL 注入',
  data_leakage: '数据泄露',
  privilege_escalation: '权限提升',
  destructive: '破坏性操作',
  performance: '性能攻击',
  index: '索引优化',
  rewrite: '查询重写',
  structure: '数据结构',
  other: '其他'
}

const getLevelText = (level) => {
  const map = { safe: '安全', low: '低风险', medium: '中风险', high: '高风险', critical: '严重' }
  return map[level] || level
}

fetchPoints()
fetchFeatureCost()
</script>

<template>
  <div class="sql-tool-page">
    <div class="page-inner">
      <div class="page-header">
        <div>
          <h1 class="page-title">SQL 工具</h1>
          <p class="page-subtitle">SQL 优化与安全审计，提升查询性能和安全性</p>
        </div>
      </div>

      <div class="tool-tabs">
        <el-tabs v-model="activeTab" @tab-change="activeTab">
          <el-tab-pane label="SQL 优化" name="optimize">
            <div class="tool-content">
              <div class="input-section">
                <div class="input-header">
                  <span class="label">输入 SQL</span>
                  <el-select v-model="optimizeState.dbType" size="small" class="db-select">
                    <el-option label="MySQL" value="mysql" />
                    <el-option label="PostgreSQL" value="postgresql" />
                    <el-option label="Oracle" value="oracle" />
                    <el-option label="SQL Server" value="sqlserver" />
                  </el-select>
                </div>
                <textarea
                  v-model="optimizeState.sql"
                  class="sql-textarea"
                  placeholder="请输入需要优化的 SQL 语句..."
                  :rows="6"
                />
                <PointsEstimate
                  :balance="points ?? 0"
                  :cost="featureCost"
                  :enabled="featureEnabled"
                  feature-label="SQL 优化"
                />
                <div class="btn-group">
                  <el-button
                    type="primary"
                    :loading="loading"
                    :disabled="!featureEnabled"
                    @click="handleOptimize"
                  >
                    <el-icon><Sparkles /></el-icon>
                    开始优化
                  </el-button>
                </div>
              </div>

              <div v-if="optimizeHistory.length" class="history-section">
                <div class="history-header">
                  <span>历史记录</span>
                  <el-button link size="small" @click="clearHistory('optimize')">清空</el-button>
                </div>
                <div class="history-list">
                  <div
                    v-for="h in optimizeHistory"
                    :key="h.id"
                    class="history-item"
                    @click="restoreHistory('optimize', h)"
                  >
                    <div class="history-meta">
                      <span>{{ h.time }}</span>
                      <el-tag size="small" type="info">{{ h.dbType }}</el-tag>
                      <span class="history-summary">{{ h.summary }}</span>
                    </div>
                    <pre class="history-sql">{{ h.sql }}</pre>
                  </div>
                </div>
              </div>

              <div v-if="optimizeState.result" class="result-section">
                <div class="result-header">
                  <span class="result-title">优化结果</span>
                  <div
                    v-if="optimizeState.result.performanceImprovementPercent"
                    class="improvement-badge"
                  >
                    预计提升 {{ optimizeState.result.performanceImprovementPercent }}%
                  </div>
                </div>

                <div class="result-card">
                  <div class="card-header">
                    <span>优化后的 SQL</span>
                    <el-button
                      size="small"
                      @click="handleCopy(optimizeState.result.optimizedSql, 'SQL 已复制')"
                    >
                      复制
                    </el-button>
                  </div>
                  <pre class="sql-code">{{ optimizeState.result.optimizedSql }}</pre>
                </div>

                <div v-if="optimizeState.result.executionPlanAnalysis" class="result-card">
                  <div class="card-header">
                    <span>执行计划分析</span>
                  </div>
                  <div class="analysis-content">{{ optimizeState.result.executionPlanAnalysis }}</div>
                </div>

                <div
                  v-if="optimizeState.result.tips && optimizeState.result.tips.length > 0"
                  class="result-card"
                >
                  <div class="card-header">
                    <span>优化建议</span>
                    <span class="tip-count">{{ optimizeState.result.tips.length }} 条建议</span>
                  </div>
                  <div class="tips-list">
                    <div v-for="(tip, idx) in optimizeState.result.tips" :key="idx" class="tip-item">
                      <div class="tip-header">
                        <span class="tip-index">{{ idx + 1 }}</span>
                        <ElTag :type="levelColors[tip.level] || 'info'" size="small">
                          {{ getLevelText(tip.level) }}
                        </ElTag>
                        <span class="tip-title">{{ tip.title }}</span>
                      </div>
                      <p class="tip-desc">{{ tip.description }}</p>
                      <div v-if="tip.before || tip.after" class="tip-compare">
                        <div v-if="tip.before" class="compare-item">
                          <span class="compare-label">优化前</span>
                          <pre>{{ tip.before }}</pre>
                        </div>
                        <div v-if="tip.after" class="compare-item">
                          <span class="compare-label">优化后</span>
                          <pre>{{ tip.after }}</pre>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>

                <div
                  v-if="
                    optimizeState.result.indexSuggestions && optimizeState.result.indexSuggestions.length > 0
                  "
                  class="result-card"
                >
                  <div class="card-header">
                    <span>索引建议</span>
                    <span class="tip-count"
                      >{{ optimizeState.result.indexSuggestions.length }} 条建议</span
                    >
                  </div>
                  <div class="index-list">
                    <div
                      v-for="(idx, idxNum) in optimizeState.result.indexSuggestions"
                      :key="idxNum"
                      class="index-item"
                    >
                      <div class="index-header">
                        <span class="index-table">{{ idx.tableName }}</span>
                        <ElTag type="success" size="small">{{ idx.indexType }}</ElTag>
                      </div>
                      <div class="index-columns">索引列：{{ idx.columns }}</div>
                      <div class="index-reason">{{ idx.reason }}</div>
                      <div class="index-sql">
                        <span class="sql-label">建索引 SQL</span>
                        <pre>{{ idx.createIndexSql }}</pre>
                        <el-button size="small" @click="handleCopy(idx.createIndexSql)"
                          >复制</el-button
                        >
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane label="安全审计" name="audit">
            <div class="tool-content">
              <div class="input-section">
                <div class="input-header">
                  <span class="label">输入 SQL</span>
                  <el-select v-model="auditState.dbType" size="small" class="db-select">
                    <el-option label="MySQL" value="mysql" />
                    <el-option label="PostgreSQL" value="postgresql" />
                    <el-option label="Oracle" value="oracle" />
                    <el-option label="SQL Server" value="sqlserver" />
                  </el-select>
                </div>
                <textarea
                  v-model="auditState.sql"
                  class="sql-textarea"
                  placeholder="请输入需要审计的 SQL 语句..."
                  :rows="6"
                />
                <PointsEstimate
                  :balance="points ?? 0"
                  :cost="auditCost"
                  :enabled="auditEnabled"
                  feature-label="SQL 安全审计"
                />
                <div class="btn-group">
                  <el-button
                    type="primary"
                    :loading="loading"
                    :disabled="!auditEnabled"
                    @click="handleAudit"
                  >
                    <el-icon><Shield /></el-icon>
                    开始审计
                  </el-button>
                </div>
              </div>

              <div v-if="auditHistory.length" class="history-section">
                <div class="history-header">
                  <span>历史记录</span>
                  <el-button link size="small" @click="clearHistory('audit')">清空</el-button>
                </div>
                <div class="history-list">
                  <div
                    v-for="h in auditHistory"
                    :key="h.id"
                    class="history-item"
                    @click="restoreHistory('audit', h)"
                  >
                    <div class="history-meta">
                      <span>{{ h.time }}</span>
                      <el-tag size="small" type="info">{{ h.dbType }}</el-tag>
                      <span class="history-summary">{{ h.summary }}</span>
                    </div>
                    <pre class="history-sql">{{ h.sql }}</pre>
                  </div>
                </div>
              </div>

              <div v-if="auditState.result" class="result-section">
                <div class="result-header">
                  <span class="result-title">审计结果</span>
                  <div class="security-status">
                    <ElTag
                      :type="
                        auditState.result.isSafe ? 'success' : levelColors[auditState.result.riskLevel]
                      "
                      size="large"
                    >
                      {{ auditState.result.isSafe ? '安全' : getLevelText(auditState.result.riskLevel) }}
                    </ElTag>
                    <span class="risk-score">风险评分：{{ auditState.result.riskScore }}/100</span>
                  </div>
                </div>

                <div v-if="auditState.result.safeSql" class="result-card">
                  <div class="card-header">
                    <span>安全修复后的 SQL</span>
                    <el-button
                      size="small"
                      @click="handleCopy(auditState.result.safeSql, 'SQL 已复制')"
                    >
                      复制
                    </el-button>
                  </div>
                  <pre class="sql-code">{{ auditState.result.safeSql }}</pre>
                </div>

                <div
                  v-if="auditState.result.risks && auditState.result.risks.length > 0"
                  class="result-card"
                >
                  <div class="card-header">
                    <span>风险列表</span>
                    <span class="tip-count">{{ auditState.result.risks.length }} 个风险</span>
                  </div>
                  <div class="risks-list">
                    <div v-for="(risk, idx) in auditState.result.risks" :key="idx" class="risk-item">
                      <div class="risk-header">
                        <span class="risk-index">{{ idx + 1 }}</span>
                        <ElTag :type="levelColors[risk.level]" size="small">
                          {{ getLevelText(risk.level) }}
                        </ElTag>
                        <span class="risk-name">{{ risk.name }}</span>
                      </div>
                      <p class="risk-desc">{{ risk.description }}</p>
                      <div v-if="risk.location" class="risk-location">
                        <span class="location-label">风险位置：</span>
                        <code>{{ risk.location }}</code>
                      </div>
                      <div v-if="risk.fixSuggestion" class="risk-fix">
                        <span class="fix-label">修复建议：</span>
                        {{ risk.fixSuggestion }}
                      </div>
                    </div>
                  </div>
                </div>

                <div
                  v-if="auditState.result.suggestions && auditState.result.suggestions.length > 0"
                  class="result-card"
                >
                  <div class="card-header">
                    <span>安全建议</span>
                  </div>
                  <ul class="suggestions-list">
                    <li v-for="(s, idx) in auditState.result.suggestions" :key="idx">
                      <el-icon><CheckCircle /></el-icon>
                      {{ s }}
                    </li>
                  </ul>
                </div>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>
    </div>
  </div>
</template>

<style scoped>
.sql-tool-page {
  min-height: 100%;
  background: var(--ds-bg-page);
}
.page-inner {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .page-inner {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .page-inner {
    padding: 20px 16px 48px;
  }
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
}
.page-title {
  font-size: 24px;
  font-weight: 600;
  margin: 0 0 8px;
}
.page-subtitle {
  font-size: 14px;
  color: #909399;
  margin: 0;
}

.tool-tabs {
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.06);
}

.tool-content {
  padding: 24px;
}

.input-section {
  margin-bottom: 24px;
}
.input-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.label {
  font-weight: 500;
}
.db-select {
  width: 140px;
}
.sql-textarea {
  width: 100%;
  padding: 16px;
  border: 1px solid #dcdfe6;
  border-radius: 8px;
  font-family: 'Monaco', 'Menlo', monospace;
  font-size: 14px;
  line-height: 1.6;
  resize: vertical;
  transition: border-color 0.2s;
}
.sql-textarea:focus {
  outline: none;
  border-color: #409eff;
}
.btn-group {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.result-section {
  animation: fadeIn 0.3s ease;
}

/* ---------- 历史记录 ---------- */
.history-section {
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px dashed var(--ds-border);
}

.history-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin-bottom: 10px;
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 240px;
  overflow-y: auto;
}

.history-item {
  padding: 10px 12px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 8px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.history-item:hover {
  border-color: var(--ds-primary);
}

.history-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
}

.history-summary {
  margin-left: auto;
  color: var(--ds-text-secondary);
}

.history-sql {
  margin: 0;
  font-family: 'Monaco', 'Menlo', monospace;
  font-size: 12px;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 64px;
  overflow: auto;
}
@keyframes fadeIn {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.result-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.result-title {
  font-size: 18px;
  font-weight: 600;
}
.improvement-badge {
  background: linear-gradient(135deg, #67c23a 0%, #85ce61 100%);
  color: #fff;
  padding: 6px 16px;
  border-radius: 20px;
  font-weight: 500;
}
.security-status {
  display: flex;
  align-items: center;
  gap: 16px;
}
.risk-score {
  font-size: 14px;
  color: #606266;
}

.result-card {
  background: #fafafa;
  border-radius: 8px;
  padding: 20px;
  margin-bottom: 16px;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  font-weight: 500;
}
.tip-count {
  font-size: 12px;
  color: #909399;
}

.sql-code {
  background: #1e1e1e;
  color: #d4d4d4;
  padding: 16px;
  border-radius: 6px;
  overflow-x: auto;
  font-family: 'Monaco', 'Menlo', monospace;
  font-size: 13px;
  line-height: 1.6;
  margin: 0;
}

.analysis-content {
  font-size: 14px;
  line-height: 1.8;
  color: #606266;
}

.tips-list,
.risks-list,
.index-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.tip-item,
.risk-item,
.index-item {
  background: #fff;
  padding: 16px;
  border-radius: 6px;
  border-left: 4px solid #409eff;
}
.risk-item {
  border-left-color: #f56c6c;
}
.index-item {
  border-left-color: #67c23a;
}

.tip-header,
.risk-header,
.index-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.tip-index,
.risk-index {
  width: 24px;
  height: 24px;
  background: #409eff;
  color: #fff;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
}
.risk-index {
  background: #f56c6c;
}

.tip-title,
.risk-name {
  font-weight: 500;
  font-size: 15px;
}

.tip-desc,
.risk-desc {
  font-size: 14px;
  color: #606266;
  line-height: 1.6;
  margin: 0 0 12px;
}

.tip-compare {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.compare-item {
  background: #f5f7fa;
  padding: 12px;
  border-radius: 4px;
}
.compare-label {
  display: block;
  font-size: 12px;
  color: #909399;
  margin-bottom: 8px;
}
.compare-item pre {
  margin: 0;
  font-size: 12px;
  font-family: monospace;
  color: #303133;
}

.index-table {
  font-weight: 600;
  color: #303133;
}
.index-columns {
  font-size: 14px;
  color: #606266;
  margin-bottom: 4px;
}
.index-reason {
  font-size: 13px;
  color: #909399;
  margin-bottom: 12px;
}
.index-sql {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}
.sql-label {
  font-size: 12px;
  color: #909399;
  white-space: nowrap;
}
.index-sql pre {
  flex: 1;
  margin: 0;
  background: #f5f7fa;
  padding: 8px;
  border-radius: 4px;
  font-size: 12px;
  font-family: monospace;
  overflow-x: auto;
}

.risk-location,
.risk-fix {
  font-size: 13px;
  color: #606266;
  margin-bottom: 4px;
}
.location-label,
.fix-label {
  font-weight: 500;
}
.risk-location code {
  background: #f5f7fa;
  padding: 2px 6px;
  border-radius: 3px;
  font-size: 12px;
}

.suggestions-list {
  list-style: none;
  padding: 0;
  margin: 0;
}
.suggestions-list li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 8px 0;
  font-size: 14px;
  color: #606266;
}
.suggestions-list .el-icon {
  color: #67c23a;
  margin-top: 2px;
}
</style>
