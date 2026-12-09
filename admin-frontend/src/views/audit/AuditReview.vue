<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  pageAuditRecords,
  getAuditRecordDetail,
  reviewAuditRecord,
  batchReviewAuditRecords,
  getAuditRules,
  updateAuditRule,
  createAuditRule,
  toggleAuditRule,
  deleteAuditRule
} from '../../api/audit'
import PaginationBar from '../../components/PaginationBar.vue'

const RISK_META = {
  pass: { label: '通过', type: 'success', color: '#67c23a' },
  suspicious: { label: '可疑', type: 'warning', color: '#e6a23c' },
  violation: { label: '违规', type: 'danger', color: '#f56c6c' }
}

const STATUS_OPTIONS = [
  { value: '', label: '全部' },
  { value: 'pending_review', label: '待复核' },
  { value: 'auto_passed', label: '自动通过' },
  { value: 'auto_violation', label: '自动违规' },
  { value: 'review_passed', label: '复核通过' },
  { value: 'review_violated', label: '复核违规' },
  { value: 'false_alarm', label: '误报' }
]

const STATUS_MAP = {
  auto_passed: { label: '自动通过', type: 'success' },
  auto_violation: { label: '自动违规', type: 'danger' },
  pending_review: { label: '待复核', type: 'warning' },
  review_passed: { label: '复核通过', type: 'success' },
  review_violated: { label: '复核违规', type: 'danger' },
  false_alarm: { label: '误报', type: 'info' }
}

const TYPE_OPTIONS = [
  { value: '', label: '全部' },
  { value: 'text', label: '文本' },
  { value: 'image', label: '图像' }
]

const DIMENSION_META = [
  { key: 'politics', label: '涉政', color: '#f56c6c' },
  { key: 'porn', label: '色情', color: '#e6a23c' },
  { key: 'violence', label: '暴力', color: '#e6317b' },
  { key: 'ad', label: '广告', color: '#409eff' },
  { key: 'abuse', label: '辱骂', color: '#909399' }
]

const REVIEW_OPTIONS = [
  { value: 'review_passed', label: '复核通过' },
  { value: 'review_violated', label: '复核违规' },
  { value: 'false_alarm', label: '误报' }
]

const loading = ref(false)
const list = ref([])
const total = ref(0)
const selection = ref([])
const query = reactive({
  current: 1,
  size: 10,
  status: 'pending_review',
  auditType: '',
  riskLevel: '',
  dateRange: []
})

const dateRangeText = computed(() => {
  if (Array.isArray(query.dateRange) && query.dateRange.length === 2) {
    return {
      startTime: query.dateRange[0] + ' 00:00:00',
      endTime: query.dateRange[1] + ' 23:59:59'
    }
  }
  return { startTime: '', endTime: '' }
})

// 复核弹窗
const reviewVisible = ref(false)
const reviewLoading = ref(false)
const reviewForm = reactive({
  id: null,
  result: 'review_passed',
  remark: ''
})
const currentRecord = ref(null)

// 详情弹窗
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

// 批量复核弹窗
const batchVisible = ref(false)
const batchLoading = ref(false)
const batchForm = reactive({ result: 'review_passed', remark: '' })

// 规则面板
const rulesVisible = ref(false)
const rulesLoading = ref(false)
const ruleList = ref([])
const ruleAuditType = ref('text')
const ruleEditId = ref(null)
const ruleEditForm = reactive({
  thresholdPass: 0,
  thresholdSuspicious: 0,
  thresholdViolation: 0,
  action: 'manual_review',
  enabled: 1
})
// 新增规则弹窗
const ruleCreateVisible = ref(false)
const ruleCreateLoading = ref(false)
const ruleCreateForm = reactive({
  name: '',
  dimension: 'politics',
  thresholdPass: 30,
  thresholdSuspicious: 60,
  thresholdViolation: 80,
  action: 'manual_review',
  enabled: 1
})

function statusLabel(s) {
  return (STATUS_MAP[s] || {}).label || s
}

function statusType(s) {
  return (STATUS_MAP[s] || {}).type || 'info'
}

function riskLabel(r) {
  return (RISK_META[r] || {}).label || r
}

function riskType(r) {
  return (RISK_META[r] || {}).type || 'info'
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ')
}

async function loadData() {
  loading.value = true
  try {
    const params = {
      current: query.current,
      size: query.size
    }
    if (query.status) params.status = query.status
    if (query.auditType) params.auditType = query.auditType
    if (query.riskLevel) params.riskLevel = query.riskLevel
    if (dateRangeText.value.startTime) params.startTime = dateRangeText.value.startTime
    if (dateRangeText.value.endTime) params.endTime = dateRangeText.value.endTime
    const res = await pageAuditRecords(params)
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.status = 'pending_review'
  query.auditType = ''
  query.riskLevel = ''
  query.dateRange = []
  query.current = 1
  loadData()
}

function onPageChange(p) {
  query.current = p
  loadData()
}

function onSizeChange(s) {
  query.size = s
  query.current = 1
  loadData()
}

function onSelectionChange(rows) {
  selection.value = rows
}

function parseDimensions(record) {
  if (!record || !record.dimensions) return []
  let obj = record.dimensions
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

function parseRiskWords(record) {
  if (!record || !record.riskWords) return []
  let v = record.riskWords
  if (typeof v === 'string') {
    try {
      v = JSON.parse(v)
    } catch (e) {
      v = []
    }
  }
  return Array.isArray(v) ? v : []
}

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const res = await getAuditRecordDetail(row.id)
    detail.value = res.data
  } finally {
    detailLoading.value = false
  }
}

function openReview(row) {
  reviewForm.id = row.id
  reviewForm.result = 'review_passed'
  reviewForm.remark = ''
  currentRecord.value = row
  reviewVisible.value = true
}

async function submitReview() {
  reviewLoading.value = true
  try {
    await reviewAuditRecord(reviewForm.id, {
      result: reviewForm.result,
      remark: reviewForm.remark
    })
    ElMessage.success('复核完成')
    reviewVisible.value = false
    loadData()
  } finally {
    reviewLoading.value = false
  }
}

function openBatch() {
  if (selection.value.length === 0) {
    ElMessage.warning('请先勾选要批量复核的记录')
    return
  }
  batchForm.result = 'review_passed'
  batchForm.remark = ''
  batchVisible.value = true
}

async function submitBatch() {
  const ids = selection.value.map((r) => r.id)
  batchLoading.value = true
  try {
    await batchReviewAuditRecords({ ids, result: batchForm.result, remark: batchForm.remark })
    ElMessage.success(`已批量复核 ${ids.length} 条记录`)
    batchVisible.value = false
    loadData()
  } finally {
    batchLoading.value = false
  }
}

async function openRules() {
  rulesVisible.value = true
  ruleEditId.value = null
  await loadRules()
}

async function loadRules() {
  rulesLoading.value = true
  try {
    const res = await getAuditRules({ auditType: ruleAuditType.value })
    ruleList.value = res.data || []
  } finally {
    rulesLoading.value = false
  }
}

function startEditRule(rule) {
  ruleEditId.value = rule.id
  ruleEditForm.thresholdPass = Number(rule.thresholdPass ?? 0)
  ruleEditForm.thresholdSuspicious = Number(rule.thresholdSuspicious ?? 0)
  ruleEditForm.thresholdViolation = Number(rule.thresholdViolation ?? 0)
  ruleEditForm.action = rule.action
  ruleEditForm.enabled = Number(rule.enabled ?? 1)
}

function cancelEditRule() {
  ruleEditId.value = null
}

async function saveRule(rule) {
  try {
    await updateAuditRule(rule.id, {
      thresholdPass: ruleEditForm.thresholdPass,
      thresholdSuspicious: ruleEditForm.thresholdSuspicious,
      thresholdViolation: ruleEditForm.thresholdViolation,
      action: ruleEditForm.action,
      enabled: ruleEditForm.enabled
    })
    ElMessage.success('规则已更新,实时生效')
    ruleEditId.value = null
    loadRules()
  } catch (e) {
    // ignore
  }
}

function openCreateRule() {
  ruleCreateForm.name = ''
  ruleCreateForm.dimension = 'politics'
  ruleCreateForm.thresholdPass = 30
  ruleCreateForm.thresholdSuspicious = 60
  ruleCreateForm.thresholdViolation = 80
  ruleCreateForm.action = 'manual_review'
  ruleCreateForm.enabled = 1
  ruleCreateVisible.value = true
}

async function submitCreateRule() {
  if (!ruleCreateForm.name.trim()) {
    ElMessage.warning('请填写规则名称')
    return
  }
  ruleCreateLoading.value = true
  try {
    await createAuditRule({ ...ruleCreateForm, name: ruleCreateForm.name.trim(), auditType: ruleAuditType.value })
    ElMessage.success('规则已新增,实时生效')
    ruleCreateVisible.value = false
    loadRules()
  } finally {
    ruleCreateLoading.value = false
  }
}

async function toggleRule(row) {
  const target = row.enabled === 1 ? 0 : 1
  try {
    await toggleAuditRule(row.id, target)
    ElMessage.success(target === 1 ? '规则已启用' : '规则已禁用')
    loadRules()
  } catch (e) {
    // ignore
  }
}

async function removeRule(row) {
  try {
    await ElMessageBox.confirm(`确认删除规则「${row.name}」？删除后该维度将不再参与阈值判定。`, '删除审核规则', {
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    await deleteAuditRule(row.id)
    ElMessage.success('规则已删除')
    loadRules()
  } catch (e) {
    // ignore
  }
}

onMounted(loadData)
</script>

<template>
  <div class="audit-review-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">AUDIT REVIEW</span>
        <h1 class="std-page-title">内容审核</h1>
        <p class="std-page-lede">内容审核与复核管理</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="warning" :disabled="selection.length === 0" @click="openBatch">
          批量复核 ({{ selection.length }})
        </el-button>
        <el-button type="primary" @click="openRules">规则配置</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-select
            v-model="query.status"
            placeholder="状态"
            clearable
            style="width: 140px"
            @change="onSearch"
          >
            <el-option
              v-for="s in STATUS_OPTIONS"
              :key="s.value"
              :value="s.value"
              :label="s.label"
            />
          </el-select>
          <el-select
            v-model="query.auditType"
            placeholder="类型"
            clearable
            style="width: 110px"
            @change="onSearch"
          >
            <el-option v-for="t in TYPE_OPTIONS" :key="t.value" :value="t.value" :label="t.label" />
          </el-select>
          <el-select
            v-model="query.riskLevel"
            placeholder="风险等级"
            clearable
            style="width: 130px"
            @change="onSearch"
          >
            <el-option value="pass" label="通过" />
            <el-option value="suspicious" label="可疑" />
            <el-option value="violation" label="违规" />
          </el-select>
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 280px"
            @change="onSearch"
          />
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="onReset">重置</el-button>
          <el-button type="primary" @click="onSearch">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">审核记录</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table
          v-loading="loading"
          :data="list"
          stripe
          style="width: 100%"
          @selection-change="onSelectionChange"
        >
          <el-table-column type="selection" width="50" />
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="row.auditType === 'image' ? 'warning' : 'primary'" size="small">
                {{ row.auditType === 'image' ? '图像' : '文本' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="风险等级" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="riskType(row.riskLevel)" size="small">
                {{ riskLabel(row.riskLevel) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="综合分" width="90" align="center">
            <template #default="{ row }">
              <span
                :style="{
                  color: (RISK_META[row.riskLevel] || {}).color || '#606266',
                  fontWeight: 700
                }"
              >
                {{ Number(row.overallScore ?? 0).toFixed(1) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="120" align="center">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="内容摘要" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.auditType === 'text'">
                {{ (row.inputContent || '').slice(0, 100)
                }}{{ (row.inputContent || '').length > 100 ? '...' : '' }}
              </span>
              <span v-else style="color: var(--ds-primary)">{{ row.inputImageUrl || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="userId" label="用户" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.userId }}</span>
            </template>
          </el-table-column>
          <el-table-column label="提交时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="复核时间" width="160">
            <template #default="{ row }">{{ formatTime(row.reviewTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button link type="primary" @click="openDetail(row)">详情</el-button>
                <el-button
                  v-if="row.status === 'pending_review' || row.status === 'auto_violation'"
                  link
                  type="warning"
                  @click="openReview(row)"
                  >复核</el-button
                >
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            v-model:current="query.current"
            v-model:size="query.size"
            :total="total"
            :page-sizes="[10, 20, 50]"
            @change="loadData"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="detailVisible"
      title="审核记录详情"
      width="800px"
      destroy-on-close
      class="std-dialog"
    >
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">I.</span>
              <h3 class="std-section-title">概览</h3>
            </div>
            <div class="std-section-body">
              <div class="detail-header">
                <el-tag :type="riskType(detail.riskLevel)">
                  风险: {{ riskLabel(detail.riskLevel) }}
                </el-tag>
                <el-tag :type="statusType(detail.status)">
                  状态: {{ statusLabel(detail.status) }}
                </el-tag>
                <span class="detail-score">
                  综合分: <strong>{{ Number(detail.overallScore ?? 0).toFixed(2) }}</strong>
                </span>
              </div>
              <div class="detail-row">
                <span class="label">类型:</span>
                <span>{{ detail.auditType === 'image' ? '图像' : '文本' }}</span>
                <span class="label" style="margin-left: 20px">用户ID:</span>
                <span>{{ detail.userId }}</span>
                <span class="label" style="margin-left: 20px">提交时间:</span>
                <span>{{ formatTime(detail.createTime) }}</span>
              </div>
            </div>
          </div>

          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">II.</span>
              <h3 class="std-section-title">风险维度</h3>
            </div>
            <div class="std-section-body">
              <div class="dim-grid">
                <div
                  v-for="dim in parseDimensions(detail)"
                  :key="dim.key"
                  class="dim-card"
                  :style="{ borderTopColor: dim.color }"
                >
                  <div class="dim-label">{{ dim.label }}</div>
                  <div class="dim-score" :style="{ color: dim.color }">
                    {{ Number(dim.score || 0).toFixed(1) }}
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div v-if="parseRiskWords(detail).length" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">III.</span>
              <h3 class="std-section-title">风险词</h3>
            </div>
            <div class="std-section-body">
              <div class="risk-words-list">
                <span v-for="(w, i) in parseRiskWords(detail)" :key="i" class="risk-word-chip">{{
                  w
                }}</span>
              </div>
            </div>
          </div>

          <div v-if="detail.auditType === 'image' && detail.inputImageUrl" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">IV.</span>
              <h3 class="std-section-title">图像内容</h3>
            </div>
            <div class="std-section-body">
              <img :src="detail.inputImageUrl" alt="待审核图像" class="detail-image" />
            </div>
          </div>

          <div v-if="detail.inputContent" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">V.</span>
              <h3 class="std-section-title">原始内容</h3>
            </div>
            <div class="std-section-body">
              <div class="detail-content">{{ detail.inputContent }}</div>
            </div>
          </div>

          <div v-if="detail.ocrText" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">VI.</span>
              <h3 class="std-section-title">OCR 文本</h3>
            </div>
            <div class="std-section-body">
              <div class="detail-content">{{ detail.ocrText }}</div>
            </div>
          </div>

          <div v-if="detail.reviewTime" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">VII.</span>
              <h3 class="std-section-title">复核信息</h3>
            </div>
            <div class="std-section-body">
              <div class="detail-row">
                <span class="label">复核人:</span>
                <span>{{ detail.reviewerId }}</span>
                <span class="label" style="margin-left: 20px">复核时间:</span>
                <span>{{ formatTime(detail.reviewTime) }}</span>
              </div>
              <div v-if="detail.reviewRemark" class="detail-row">
                <span class="label">备注:</span>
                <span>{{ detail.reviewRemark }}</span>
              </div>
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button
          v-if="
            detail && (detail.status === 'pending_review' || detail.status === 'auto_violation')
          "
          type="warning"
          @click="(detailVisible = false), openReview(detail)"
          >复核</el-button
        >
      </template>
    </el-dialog>

    <el-dialog
      v-model="reviewVisible"
      title="人工复核"
      width="480px"
      destroy-on-close
      class="std-dialog"
    >
      <el-form :model="reviewForm" label-width="80px" class="std-form">
        <el-form-item label="复核结果">
          <el-radio-group v-model="reviewForm.result">
            <el-radio v-for="r in REVIEW_OPTIONS" :key="r.value" :value="r.value">{{
              r.label
            }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="reviewForm.remark"
            type="textarea"
            :rows="3"
            placeholder="复核备注(可选)"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="reviewLoading" @click="submitReview">确认</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="batchVisible"
      title="批量复核"
      width="480px"
      destroy-on-close
      class="std-dialog"
    >
      <div class="batch-tip">将批量复核 {{ selection.length }} 条记录</div>
      <el-form :model="batchForm" label-width="80px" class="std-form">
        <el-form-item label="复核结果">
          <el-radio-group v-model="batchForm.result">
            <el-radio v-for="r in REVIEW_OPTIONS" :key="r.value" :value="r.value">{{
              r.label
            }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="batchForm.remark"
            type="textarea"
            :rows="3"
            placeholder="批量复核备注（可选，将写入所选记录）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchLoading" @click="submitBatch">确认</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="rulesVisible"
      title="审核规则配置"
      width="800px"
      destroy-on-close
      class="std-dialog"
    >
      <div class="rules-toolbar">
        <el-radio-group v-model="ruleAuditType" @change="loadRules">
          <el-radio-button value="text">文本审核规则</el-radio-button>
          <el-radio-button value="image">图像审核规则</el-radio-button>
        </el-radio-group>
        <div>
          <el-button type="primary" size="small" @click="openCreateRule">新增规则</el-button>
          <el-button link type="primary" @click="loadRules">刷新</el-button>
        </div>
      </div>
      <el-table v-loading="rulesLoading" :data="ruleList" border stripe size="small">
        <el-table-column prop="name" label="规则" width="120" />
        <el-table-column prop="dimension" label="维度" width="100" />
        <el-table-column label="通过阈值" width="120">
          <template #default="{ row }">
            <template v-if="ruleEditId === row.id">
              <el-input-number
                v-model="ruleEditForm.thresholdPass"
                :min="0"
                :max="100"
                :precision="2"
                size="small"
                controls-position="right"
                style="width: 110px"
              />
            </template>
            <span v-else>{{ Number(row.thresholdPass ?? 0).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="可疑阈值" width="120">
          <template #default="{ row }">
            <template v-if="ruleEditId === row.id">
              <el-input-number
                v-model="ruleEditForm.thresholdSuspicious"
                :min="0"
                :max="100"
                :precision="2"
                size="small"
                controls-position="right"
                style="width: 110px"
              />
            </template>
            <span v-else>{{ Number(row.thresholdSuspicious ?? 0).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="违规阈值" width="120">
          <template #default="{ row }">
            <template v-if="ruleEditId === row.id">
              <el-input-number
                v-model="ruleEditForm.thresholdViolation"
                :min="0"
                :max="100"
                :precision="2"
                size="small"
                controls-position="right"
                style="width: 110px"
              />
            </template>
            <span v-else>{{ Number(row.thresholdViolation ?? 0).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="处置策略" width="160">
          <template #default="{ row }">
            <template v-if="ruleEditId === row.id">
              <el-select v-model="ruleEditForm.action" size="small" style="width: 130px">
                <el-option value="auto_pass" label="自动通过" />
                <el-option value="auto_violate" label="自动违规" />
                <el-option value="manual_review" label="人工复核" />
              </el-select>
            </template>
            <template v-else>
              <el-tag
                size="small"
                :type="
                  row.action === 'auto_pass'
                    ? 'success'
                    : row.action === 'auto_violate'
                      ? 'danger'
                      : 'warning'
                "
              >
                {{
                  row.action === 'auto_pass'
                    ? '自动通过'
                    : row.action === 'auto_violate'
                      ? '自动违规'
                      : '人工复核'
                }}
              </el-tag>
            </template>
          </template>
        </el-table-column>
        <el-table-column label="启用" width="80" align="center">
          <template #default="{ row }">
            <template v-if="ruleEditId === row.id">
              <el-switch
                v-model="ruleEditForm.enabled"
                :active-value="1"
                :inactive-value="0"
                size="small"
              />
            </template>
            <template v-else>
              <el-tag size="small" :type="row.enabled === 1 ? 'success' : 'info'">
                {{ row.enabled === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <template v-if="ruleEditId === row.id">
              <el-button link type="primary" size="small" @click="saveRule(row)">保存</el-button>
              <el-button link size="small" @click="cancelEditRule">取消</el-button>
            </template>
            <template v-else>
              <el-button link type="primary" size="small" @click="startEditRule(row)">编辑</el-button>
              <el-button link size="small" @click="toggleRule(row)">
                {{ row.enabled === 1 ? '禁用' : '启用' }}
              </el-button>
              <el-button link type="danger" size="small" @click="removeRule(row)">删除</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="rulesVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="ruleCreateVisible"
      title="新增审核规则"
      width="520px"
      destroy-on-close
      class="std-dialog"
    >
      <el-form :model="ruleCreateForm" label-width="100px" class="std-form">
        <el-form-item label="规则名称" required>
          <el-input v-model="ruleCreateForm.name" placeholder="如：涉政敏感内容" maxlength="50" />
        </el-form-item>
        <el-form-item label="审核类型">
          <el-tag size="small">{{ ruleAuditType === 'image' ? '图像' : '文本' }}</el-tag>
        </el-form-item>
        <el-form-item label="审核维度" required>
          <el-select v-model="ruleCreateForm.dimension" style="width: 100%">
            <el-option value="politics" label="涉政" />
            <el-option value="porn" label="色情" />
            <el-option value="violence" label="暴力" />
            <el-option value="ad" label="广告" />
            <el-option value="abuse" label="辱骂" />
          </el-select>
        </el-form-item>
        <el-form-item label="通过阈值">
          <el-input-number v-model="ruleCreateForm.thresholdPass" :min="0" :max="100" :precision="2" />
        </el-form-item>
        <el-form-item label="可疑阈值">
          <el-input-number
            v-model="ruleCreateForm.thresholdSuspicious"
            :min="0"
            :max="100"
            :precision="2"
          />
        </el-form-item>
        <el-form-item label="违规阈值">
          <el-input-number
            v-model="ruleCreateForm.thresholdViolation"
            :min="0"
            :max="100"
            :precision="2"
          />
        </el-form-item>
        <el-form-item label="处置策略">
          <el-select v-model="ruleCreateForm.action" style="width: 100%">
            <el-option value="auto_pass" label="自动通过" />
            <el-option value="auto_violate" label="自动违规" />
            <el-option value="manual_review" label="人工复核" />
          </el-select>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="ruleCreateForm.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleCreateVisible = false">取消</el-button>
        <el-button type="primary" :loading="ruleCreateLoading" @click="submitCreateRule"
          >保存</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.audit-review-page {
  padding: 32px 8px 80px;
}

.detail-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 0;
  flex-wrap: wrap;
}

.detail-score {
  margin-left: auto;
  font-size: 14px;
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-body);
}

.detail-score strong {
  color: var(--ds-primary);
  font-size: 18px;
  font-family: var(--ds-font-display);
}

.detail-row {
  font-size: 13px;
  color: var(--ds-text);
  margin-top: 10px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  font-family: var(--ds-font-body);
}

.detail-row .label {
  color: var(--ds-text-tertiary);
  font-size: 12px;
  letter-spacing: 0.05em;
  text-transform: none;
  font-weight: 600;
}

.dim-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 0;
  border-left: 1px solid var(--ds-border-light);
  border-top: 1px solid var(--ds-border-light);
}

.dim-card {
  border-right: 1px solid var(--ds-border-light);
  border-bottom: 1px solid var(--ds-border-light);
  padding: 16px 8px;
  text-align: center;
  background: var(--ds-bg);
  border-top: 2px solid #67c23a;
}

.dim-label {
  font-size: 12px;
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-body);
  letter-spacing: 0.05em;
  text-transform: none;
  font-weight: 600;
}

.dim-score {
  font-size: 24px;
  font-weight: 700;
  margin-top: 6px;
  font-family: var(--ds-font-display);
}

.risk-words-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.risk-word-chip {
  font-size: 13px;
  color: var(--ds-primary);
  background: transparent;
  padding: 4px 12px;
  border: 1px solid var(--ds-primary);
  font-weight: 600;
  font-family: var(--ds-font-body);
  border-radius: 6px;
}

.detail-image {
  max-width: 100%;
  max-height: 320px;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius-sm);
}

.detail-content {
  font-size: 14px;
  color: var(--ds-text);
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
  padding: 16px 20px;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
  font-family: var(--ds-font-body);
  border-radius: var(--ds-radius-sm);
}

.batch-tip {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
  font-family: var(--ds-font-body);
  font-style: normal;
}

.rules-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.std-section + .std-section {
  margin-top: 16px;
}

@media (max-width: 768px) {
  .dim-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 480px) {
  .dim-grid {
    grid-template-columns: 1fr;
  }
}
</style>
