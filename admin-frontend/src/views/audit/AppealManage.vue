<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { pageAuditAppeals, handleAuditAppeal } from '../../api/audit'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, status: 'pending' })
const detailVisible = ref(false)
const detailRow = ref(null)

const statusOptions = [
  { value: '', label: '全部状态' },
  { value: 'pending', label: '待处理' },
  { value: 'approved', label: '已通过' },
  { value: 'rejected', label: '已驳回' }
]

const RISK_META = {
  pass: { label: '通过', type: 'success' },
  suspicious: { label: '可疑', type: 'warning' },
  violation: { label: '违规', type: 'danger' }
}

function riskLabel(r) {
  return (RISK_META[r] || {}).label || r || '-'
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

function openDetail(row) {
  detailRow.value = row
  detailVisible.value = true
}

function statusTagType(status) {
  if (status === 'approved') return 'success'
  if (status === 'rejected') return 'danger'
  return 'warning'
}
function statusLabel(status) {
  if (status === 'approved') return '已通过'
  if (status === 'rejected') return '已驳回'
  return '待处理'
}

async function loadList() {
  loading.value = true
  try {
    const res = await pageAuditAppeals(query)
    const p = (res && res.data) || {}
    list.value = p.records || []
    total.value = p.total || 0
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  query.current = 1
  loadList()
}

function handleReset() {
  query.status = 'pending'
  query.current = 1
  loadList()
}

function handlePageChange(page) {
  query.current = page
  loadList()
}

function handleSizeChange(size) {
  query.size = size
  query.current = 1
}

async function doHandle(row, approve) {
  let note = ''
  try {
    const result = await ElMessageBox.prompt(
      approve ? '确认该记录为误杀，将标记为 false_alarm 并通知用户' : '请填写驳回原因（必填，将通知用户）',
      approve ? '通过申诉' : '驳回申诉',
      {
        inputType: 'textarea',
        inputPlaceholder: approve ? '处理备注（可选，最多1000字）' : '驳回原因（必填）',
        inputValue: '',
        inputValidator: (value) => {
          if (!approve && (!value || !value.trim())) return '驳回申诉必须填写处理原因'
          if (value && value.length > 1000) return '处理备注最多 1000 字'
          return true
        }
      }
    )
    note = ((result && result.value) || '').trim()
  } catch (e) {
    return
  }
  try {
    await handleAuditAppeal(row.id, { approve, note })
    ElMessage.success(approve ? '已通过申诉' : '已驳回申诉')
    loadList()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(loadList)
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">审核申诉</span>
        <h1 class="std-page-title">审核申诉处理</h1>
        <p class="std-page-lede">处理用户对审核结果的申诉 — 通过后标记为误杀并通知用户</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="loadList">刷新列表</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-select v-model="query.status" placeholder="全部状态" style="width: 160px">
            <el-option v-for="o in statusOptions" :key="o.value" :value="o.value" :label="o.label" />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="handleReset">重置</el-button>
          <el-button type="primary" @click="handleQuery">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">申诉列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="list" empty-text="暂无申诉记录">
          <el-table-column
            prop="id"
            label="申诉ID"
            min-width="120"
            align="center"
            class-name="id-text"
          >
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="userId" label="用户ID" width="110" />
          <el-table-column prop="auditRecordId" label="审核记录" width="120" />
          <el-table-column label="原审核内容" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.auditType === 'image'" style="color: var(--ds-primary)">
                {{ row.inputImageUrl || '-' }}
              </span>
              <span v-else>{{ row.inputContent || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="风险等级" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="riskType(row.riskLevel)" size="small">{{ riskLabel(row.riskLevel) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="申诉理由" min-width="200" show-overflow-tooltip />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusTagType(row.status)" size="small">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="处理时限" width="170">
            <template #default="{ row }">
              <div class="deadline-cell">
                <span>{{ formatTime(row.deadline) }}</span>
                <el-tag v-if="row.overdue" type="danger" size="small">已超时</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            prop="handleNote"
            label="处理备注"
            min-width="160"
            show-overflow-tooltip
          />
          <el-table-column label="提交时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
                <template v-if="row.status === 'pending'">
                  <el-button link type="success" size="small" @click="doHandle(row, true)"
                    >通过</el-button
                  >
                  <el-button link type="danger" size="small" @click="doHandle(row, false)"
                    >驳回</el-button
                  >
                </template>
                <span v-else class="done-text">已处理</span>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            :total="total"
            :current="query.current"
            :size="query.size"
            @update:current="handlePageChange"
            @update:size="handleSizeChange"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="detailVisible"
      title="申诉详情"
      width="720px"
      destroy-on-close
      class="std-dialog"
    >
      <template v-if="detailRow">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="申诉ID">{{ detailRow.id }}</el-descriptions-item>
          <el-descriptions-item label="用户ID">{{ detailRow.userId }}</el-descriptions-item>
          <el-descriptions-item label="审核记录">{{ detailRow.auditRecordId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="风险等级">
            <el-tag :type="riskType(detailRow.riskLevel)" size="small">
              {{ riskLabel(detailRow.riskLevel) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="原审核状态">{{ detailRow.auditStatus || '-' }}</el-descriptions-item>
          <el-descriptions-item label="综合分">
            {{ detailRow.overallScore != null ? Number(detailRow.overallScore).toFixed(2) : '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="审核时间">{{ formatTime(detailRow.auditTime) }}</el-descriptions-item>
          <el-descriptions-item label="处理时限">
            {{ formatTime(detailRow.deadline) }}
            <el-tag v-if="detailRow.overdue" type="danger" size="small" style="margin-left: 6px">已超时</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="申诉状态">
            <el-tag :type="statusTagType(detailRow.status)" size="small">
              {{ statusLabel(detailRow.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ formatTime(detailRow.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{ detailRow.handlerId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="处理时间">{{ formatTime(detailRow.handledAt) }}</el-descriptions-item>
        </el-descriptions>
        <div class="detail-block">
          <div class="detail-block-title">申诉理由</div>
          <div class="detail-block-body">{{ detailRow.reason || '-' }}</div>
        </div>
        <div class="detail-block">
          <div class="detail-block-title">原审核内容</div>
          <div class="detail-block-body">
            <template v-if="detailRow.auditType === 'image'">
              <span v-if="detailRow.inputImageUrl">
                <a :href="detailRow.inputImageUrl" target="_blank" rel="noopener">{{ detailRow.inputImageUrl }}</a>
              </span>
              <span v-else>-</span>
            </template>
            <template v-else>{{ detailRow.inputContent || '-' }}</template>
          </div>
        </div>
        <div v-if="detailRow.handleNote" class="detail-block">
          <div class="detail-block-title">处理备注</div>
          <div class="detail-block-body">{{ detailRow.handleNote }}</div>
        </div>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.done-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.deadline-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.detail-block {
  margin-top: 16px;
}

.detail-block-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
}

.detail-block-body {
  padding: 10px 12px;
  border: 1px solid var(--ds-border-light);
  background: var(--ds-bg);
  font-size: 13px;
  color: var(--ds-text);
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
