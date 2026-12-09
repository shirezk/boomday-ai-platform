<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  getSensitiveWords,
  addSensitiveWord,
  updateSensitiveWord,
  toggleSensitiveWord,
  batchImportSensitiveWords,
  deleteSensitiveWord,
  getReports,
  getReportStats,
  handleReport
} from '../../api/safety'
import { pageAuditRecords } from '../../api/audit'
import PaginationBar from '../../components/PaginationBar.vue'

const activeTab = ref('keywords')
const loading = ref(false)

// 敏感词管理
const wordList = ref([])
const wordFilter = reactive({ category: '', keyword: '', enabled: '' })
const addDialogVisible = ref(false)
const addDialogMode = ref('create')
const editingWordId = ref(null)
const wordSubmitLoading = ref(false)
const addForm = reactive({ word: '', category: 'general', level: 'warning', enabled: 1 })

// 批量导入
const batchDialogVisible = ref(false)
const batchSubmitting = ref(false)
const batchForm = reactive({ words: '', category: 'general', level: 'warning' })

const categoryOptions = [
  { label: '全部', value: '' },
  { label: '通用', value: 'general' },
  { label: '涉政', value: 'politics' },
  { label: '色情', value: 'porn' },
  { label: '暴力', value: 'violence' },
  { label: '广告', value: 'ad' },
  { label: '辱骂', value: 'abuse' }
]
const levelOptions = [
  { label: '阻断', value: 'block' },
  { label: '警告', value: 'warning' },
  { label: '一般', value: 'general' }
]
const categoryText = {
  general: '通用',
  politics: '涉政',
  porn: '色情',
  violence: '暴力',
  ad: '广告',
  abuse: '辱骂'
}
const levelTagType = { block: 'danger', warning: 'warning', general: 'info' }
const levelText = { block: '阻断', warning: '警告', general: '一般' }

// 生成内容审核
const auditList = ref([])
const auditLoading = ref(false)

// 举报处理（服务端分页）
const reportList = ref([])
const reportTotal = ref(0)
const reportLoading = ref(false)
const reportStats = ref({ pending: 0, resolved: 0, rejected: 0, total: 0 })
const reportFilter = reactive({ status: '', keyword: '' })
const handleDialogVisible = ref(false)
const currentReport = ref(null)
const handleSubmitting = ref(false)
const handleForm = reactive({ status: 'resolved', handleRemark: '' })

// 前端分页
const wordPage = reactive({ current: 1, size: 10 })
const pagedWordList = computed(() => {
  const all = wordList.value
  const totalPages = Math.max(1, Math.ceil(all.length / wordPage.size))
  const cur = Math.min(wordPage.current, totalPages)
  const start = (cur - 1) * wordPage.size
  return all.slice(start, start + wordPage.size)
})
const auditPage = reactive({ current: 1, size: 10 })
const pagedAuditList = computed(() => {
  const all = auditList.value
  const totalPages = Math.max(1, Math.ceil(all.length / auditPage.size))
  const cur = Math.min(auditPage.current, totalPages)
  const start = (cur - 1) * auditPage.size
  return all.slice(start, start + auditPage.size)
})
const reportPage = reactive({ current: 1, size: 10 })

async function fetchWords() {
  loading.value = true
  try {
    const params = {}
    if (wordFilter.category) params.category = wordFilter.category
    if (wordFilter.keyword) params.keyword = wordFilter.keyword
    if (wordFilter.enabled !== '') params.enabled = wordFilter.enabled
    const res = await getSensitiveWords(params)
    if (res.data) wordList.value = res.data
  } catch (e) {
    console.error('获取敏感词失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchAudits() {
  auditLoading.value = true
  try {
    const res = await pageAuditRecords({ page: 1, size: 20 })
    if (res.data && res.data.records) auditList.value = res.data.records
  } catch (e) {
    console.error('获取审核记录失败', e)
  } finally {
    auditLoading.value = false
  }
}

async function fetchReports() {
  reportLoading.value = true
  try {
    const params = { page: reportPage.current, size: reportPage.size }
    if (reportFilter.status) params.status = reportFilter.status
    if (reportFilter.keyword) params.keyword = reportFilter.keyword
    const res = await getReports(params)
    const page = res.data || {}
    reportList.value = page.records || []
    reportTotal.value = page.total || 0
  } catch (e) {
    console.error('获取举报失败', e)
  } finally {
    reportLoading.value = false
  }
}

async function fetchReportStats() {
  try {
    const res = await getReportStats()
    if (res.data) reportStats.value = res.data
  } catch (e) {
    console.error('获取举报统计失败', e)
  }
}

function onReportSearch() {
  reportPage.current = 1
  fetchReports()
}

function onReportPageChange(p) {
  reportPage.current = p
  fetchReports()
}

function onReportSizeChange(s) {
  reportPage.size = s
  reportPage.current = 1
  fetchReports()
}

function openAddDialog() {
  addDialogMode.value = 'create'
  editingWordId.value = null
  addForm.word = ''
  addForm.category = 'general'
  addForm.level = 'warning'
  addForm.enabled = 1
  addDialogVisible.value = true
}

function openEditDialog(row) {
  addDialogMode.value = 'edit'
  editingWordId.value = row.id
  addForm.word = row.word || ''
  addForm.category = row.category || 'general'
  addForm.level = row.level || 'warning'
  addForm.enabled = row.enabled === 0 ? 0 : 1
  addDialogVisible.value = true
}

async function handleAddWord() {
  if (!addForm.word.trim()) {
    ElMessage.warning('请输入敏感词')
    return
  }
  wordSubmitLoading.value = true
  try {
    if (addDialogMode.value === 'edit' && editingWordId.value) {
      await updateSensitiveWord(editingWordId.value, { ...addForm })
      ElMessage.success('已保存')
    } else {
      await addSensitiveWord({ ...addForm })
      ElMessage.success('添加成功')
    }
    addDialogVisible.value = false
    fetchWords()
  } catch (e) {
    console.error(e)
  } finally {
    wordSubmitLoading.value = false
  }
}

async function onToggleWord(row, val) {
  try {
    await toggleSensitiveWord(row.id, val ? 1 : 0)
    row.enabled = val ? 1 : 0
    ElMessage.success(val ? '已启用' : '已禁用')
  } catch (e) {
    row.enabled = val ? 0 : 1
  }
}

function openBatchDialog() {
  batchForm.words = ''
  batchForm.category = 'general'
  batchForm.level = 'warning'
  batchDialogVisible.value = true
}

async function handleBatchImport() {
  if (!batchForm.words.trim()) {
    ElMessage.warning('请填写需要导入的敏感词')
    return
  }
  batchSubmitting.value = true
  try {
    const res = await batchImportSensitiveWords({ ...batchForm })
    const data = res.data || {}
    ElMessage.success(`导入完成：新增 ${data.imported || 0} 条，跳过 ${data.skipped || 0} 条`)
    batchDialogVisible.value = false
    fetchWords()
  } catch (e) {
    console.error(e)
  } finally {
    batchSubmitting.value = false
  }
}

async function handleDeleteWord(row) {
  try {
    await ElMessageBox.confirm(`删除敏感词 "${row.word}" ?`, '删除确认', { type: 'warning' })
    await deleteSensitiveWord(row.id)
    ElMessage.success('已删除')
    fetchWords()
  } catch (e) {
    if (e !== 'cancel') console.error(e)
  }
}

function openHandleDialog(row) {
  currentReport.value = row
  handleForm.status = 'resolved'
  handleForm.handleRemark = ''
  handleDialogVisible.value = true
}

async function handleHandleReport() {
  if (!currentReport.value) return
  handleSubmitting.value = true
  try {
    await handleReport(currentReport.value.id, { ...handleForm })
    ElMessage.success('处理成功')
    handleDialogVisible.value = false
    fetchReports()
    fetchReportStats()
  } catch (e) {
    console.error(e)
  } finally {
    handleSubmitting.value = false
  }
}

const reportStatusText = { pending: '待处理', resolved: '已处理', rejected: '已驳回' }
const reportStatusType = { pending: 'warning', resolved: 'success', rejected: 'info' }
const auditStatusText = {
  auto_passed: '自动通过',
  auto_violation: '自动违规',
  pending_review: '待复核',
  review_passed: '复核通过',
  review_violated: '复核违规',
  false_alarm: '误报'
}
const auditStatusType = {
  auto_passed: 'success',
  auto_violation: 'danger',
  pending_review: 'warning',
  review_passed: 'success',
  review_violated: 'danger',
  false_alarm: 'info'
}
const riskLevelText = { pass: '通过', suspicious: '可疑', violation: '违规' }
const riskLevelType = { pass: 'success', suspicious: 'warning', violation: 'danger' }

function handleTabChange(name) {
  if (name === 'rules' && !auditList.value.length) fetchAudits()
  if (name === 'blocklist') {
    fetchReports()
    fetchReportStats()
  }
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

onMounted(() => {
  fetchWords()
})
</script>

<template>
  <div class="content-safety-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">CONTENT SAFETY</span>
        <h1 class="std-page-title">内容安全</h1>
        <p class="std-page-lede">管理内容安全策略与审核规则</p>
      </div>
      <div class="std-page-head-right">
        <template v-if="activeTab === 'keywords'">
          <el-button @click="openBatchDialog">批量导入</el-button>
          <el-button type="primary" @click="openAddDialog">
            <el-icon><Plus /></el-icon>
            <span>添加敏感词</span>
          </el-button>
        </template>
      </div>
    </header>

    <div class="std-page-body">
      <el-tabs v-model="activeTab" class="std-tabs" @tab-change="handleTabChange">
        <el-tab-pane label="敏感词库" name="keywords">
          <div class="std-filter-bar">
            <div class="std-filter-bar-fields">
              <el-select
                v-model="wordFilter.category"
                placeholder="分类筛选"
                clearable
                style="width: 160px"
                @change="fetchWords"
              >
                <el-option
                  v-for="o in categoryOptions.filter((o) => o.value)"
                  :key="o.value"
                  :label="o.label"
                  :value="o.value"
                />
              </el-select>
              <el-input
                v-model="wordFilter.keyword"
                placeholder="敏感词关键字"
                clearable
                style="width: 220px"
                @keyup.enter="fetchWords"
                @clear="fetchWords"
              />
              <el-select
                v-model="wordFilter.enabled"
                placeholder="启用状态"
                clearable
                style="width: 140px"
                @change="fetchWords"
              >
                <el-option label="已启用" :value="1" />
                <el-option label="已禁用" :value="0" />
              </el-select>
            </div>
            <div class="std-filter-bar-actions">
              <el-button type="primary" @click="fetchWords">查询</el-button>
            </div>
          </div>

          <div class="std-table-card">
            <div class="std-table-head">
              <div class="std-table-head-left">
                <h3 class="std-table-title">敏感词列表</h3>
                <span class="std-table-count">共 {{ wordList.length }} 条</span>
              </div>
            </div>
            <el-table v-loading="loading" :data="pagedWordList" stripe style="width: 100%">
              <el-table-column prop="id" label="ID" min-width="120" align="center">
                <template #default="{ row }">
                  <span class="id-text">{{ row.id }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="word" label="敏感词" min-width="180" />
              <el-table-column label="分类" width="120" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="info">{{
                    categoryText[row.category] || row.category
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="级别" width="120" align="center">
                <template #default="{ row }">
                  <el-tag size="small" :type="levelTagType[row.level] || 'info'">
                    {{ levelText[row.level] || row.level }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="启用" width="100" align="center">
                <template #default="{ row }">
                  <el-switch
                    :model-value="row.enabled === 1"
                    @change="(val) => onToggleWord(row, val)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="创建时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="140" fixed="right">
                <template #default="{ row }">
                  <div class="std-actions">
                    <el-button link type="primary" @click="openEditDialog(row)">编辑</el-button>
                    <el-button link type="danger" @click="handleDeleteWord(row)">删除</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
            <div class="std-table-foot">
              <PaginationBar
                v-model:current="wordPage.current"
                v-model:size="wordPage.size"
                :total="wordList.length"
                :page-sizes="[10, 20, 50]"
              />
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="审核规则" name="rules">
          <div class="std-table-card">
            <div class="std-table-head">
              <div class="std-table-head-left">
                <h3 class="std-table-title">审核记录</h3>
                <span class="std-table-count">共 {{ auditList.length }} 条</span>
              </div>
            </div>
            <el-table v-loading="auditLoading" :data="pagedAuditList" stripe style="width: 100%">
              <el-table-column prop="id" label="ID" min-width="120" align="center">
                <template #default="{ row }">
                  <span class="id-text">{{ row.id }}</span>
                </template>
              </el-table-column>
              <el-table-column label="类型" width="100" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="info">{{
                    row.auditType === 'text' ? '文本' : '图像'
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="风险等级" width="120" align="center">
                <template #default="{ row }">
                  <el-tag size="small" :type="riskLevelType[row.riskLevel] || 'info'">
                    {{ riskLevelText[row.riskLevel] || row.riskLevel }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="overallScore" label="风险评分" width="120" align="center" />
              <el-table-column label="状态" width="130" align="center">
                <template #default="{ row }">
                  <el-tag size="small" :type="auditStatusType[row.status] || 'info'">
                    {{ auditStatusText[row.status] || row.status }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column
                prop="inputContent"
                label="内容"
                min-width="220"
                show-overflow-tooltip
              />
              <el-table-column label="时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
            </el-table>
            <div class="std-table-foot">
              <PaginationBar
                v-model:current="auditPage.current"
                v-model:size="auditPage.size"
                :total="auditList.length"
                :page-sizes="[10, 20, 50]"
              />
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="黑白名单" name="blocklist">
          <section class="std-stat-row report-stat-row">
            <div class="std-stat-card">
              <span class="std-stat-label">待处理</span>
              <span class="std-stat-value">{{ reportStats.pending }}</span>
              <span class="std-stat-caption">需要人工核实</span>
            </div>
            <div class="std-stat-card">
              <span class="std-stat-label">已处理</span>
              <span class="std-stat-value">{{ reportStats.resolved }}</span>
              <span class="std-stat-caption">举报成立</span>
            </div>
            <div class="std-stat-card">
              <span class="std-stat-label">已驳回</span>
              <span class="std-stat-value">{{ reportStats.rejected }}</span>
              <span class="std-stat-caption">举报不成立</span>
            </div>
            <div class="std-stat-card">
              <span class="std-stat-label">举报总数</span>
              <span class="std-stat-value">{{ reportStats.total }}</span>
              <span class="std-stat-caption">累计收到</span>
            </div>
          </section>

          <div class="std-filter-bar">
            <div class="std-filter-bar-fields">
              <el-select
                v-model="reportFilter.status"
                placeholder="状态筛选"
                clearable
                style="width: 150px"
                @change="onReportSearch"
              >
                <el-option label="待处理" value="pending" />
                <el-option label="已处理" value="resolved" />
                <el-option label="已驳回" value="rejected" />
              </el-select>
              <el-input
                v-model="reportFilter.keyword"
                placeholder="举报人 / 原因 / 目标ID"
                clearable
                style="width: 240px"
                @keyup.enter="onReportSearch"
                @clear="onReportSearch"
              />
            </div>
            <div class="std-filter-bar-actions">
              <el-button type="primary" @click="onReportSearch">查询</el-button>
            </div>
          </div>

          <div class="std-table-card">
            <div class="std-table-head">
              <div class="std-table-head-left">
                <h3 class="std-table-title">举报列表</h3>
                <span class="std-table-count">共 {{ reportTotal }} 条</span>
              </div>
            </div>
            <el-table v-loading="reportLoading" :data="reportList" stripe style="width: 100%">
              <el-table-column prop="id" label="ID" min-width="100" align="center">
                <template #default="{ row }">
                  <span class="id-text">{{ row.id }}</span>
                </template>
              </el-table-column>
              <el-table-column label="举报类型" width="110" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="info">{{
                    row.reportType === 'image' ? '图片' : '内容'
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="目标" min-width="150">
                <template #default="{ row }"> {{ row.targetType }}: {{ row.targetId }} </template>
              </el-table-column>
              <el-table-column prop="reporter" label="举报人" width="130" />
              <el-table-column
                prop="reason"
                label="举报原因"
                min-width="180"
                show-overflow-tooltip
              />
              <el-table-column label="状态" width="110" align="center">
                <template #default="{ row }">
                  <el-tag size="small" :type="reportStatusType[row.status] || 'info'">
                    {{ reportStatusText[row.status] || row.status }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="handlerName" label="处理人" width="120">
                <template #default="{ row }">{{ row.handlerName || '-' }}</template>
              </el-table-column>
              <el-table-column label="处理备注" min-width="160" show-overflow-tooltip>
                <template #default="{ row }">{{ row.handleRemark || '-' }}</template>
              </el-table-column>
              <el-table-column label="处理时间" width="170">
                <template #default="{ row }">{{ formatTime(row.handledAt) }}</template>
              </el-table-column>
              <el-table-column label="举报时间" width="170">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="100" fixed="right">
                <template #default="{ row }">
                  <div class="std-actions">
                    <el-button
                      v-if="row.status === 'pending'"
                      link
                      type="primary"
                      @click="openHandleDialog(row)"
                      >处理</el-button
                    >
                    <span v-else class="muted-text">已处理</span>
                  </div>
                </template>
              </el-table-column>
            </el-table>
            <div class="std-table-foot">
              <PaginationBar
                :current="reportPage.current"
                :size="reportPage.size"
                :total="reportTotal"
                :page-sizes="[10, 20, 50]"
                @update:current="onReportPageChange"
                @update:size="onReportSizeChange"
                @change="fetchReports"
              />
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog
      v-model="addDialogVisible"
      :title="addDialogMode === 'edit' ? '编辑敏感词' : '添加敏感词'"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form :model="addForm" label-width="80px" class="std-form">
        <el-form-item label="敏感词">
          <el-input v-model="addForm.word" placeholder="请输入敏感词" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="addForm.category" style="width: 100%">
            <el-option
              v-for="o in categoryOptions.filter((o) => o.value)"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-select v-model="addForm.level" style="width: 100%">
            <el-option v-for="o in levelOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch
            :model-value="addForm.enabled === 1"
            @change="(val) => (addForm.enabled = val ? 1 : 0)"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="wordSubmitLoading" @click="handleAddWord"
          >确定</el-button
        >
      </template>
    </el-dialog>

    <el-dialog
      v-model="batchDialogVisible"
      title="批量导入敏感词"
      width="560px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form :model="batchForm" label-width="80px" class="std-form">
        <el-form-item label="敏感词">
          <el-input
            v-model="batchForm.words"
            type="textarea"
            :rows="8"
            placeholder="每行一个，或用逗号分隔；重复词会自动跳过"
          />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="batchForm.category" style="width: 100%">
            <el-option
              v-for="o in categoryOptions.filter((o) => o.value)"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-select v-model="batchForm.level" style="width: 100%">
            <el-option v-for="o in levelOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchSubmitting" @click="handleBatchImport"
          >开始导入</el-button
        >
      </template>
    </el-dialog>

    <el-dialog
      v-model="handleDialogVisible"
      title="处理举报"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form :model="handleForm" label-width="80px" class="std-form">
        <el-form-item label="处理结果">
          <el-select v-model="handleForm.status" style="width: 100%">
            <el-option label="已处理(成立)" value="resolved" />
            <el-option label="驳回(不成立)" value="rejected" />
          </el-select>
        </el-form-item>
        <el-form-item label="处理备注">
          <el-input
            v-model="handleForm.handleRemark"
            type="textarea"
            :rows="3"
            placeholder="处理说明"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="handleSubmitting" @click="handleHandleReport"
          >确定</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.content-safety-page {
  padding: 32px 8px 80px;
}

.muted-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.report-stat-row {
  margin-bottom: 16px;
}
</style>
