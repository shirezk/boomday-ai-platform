<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import {
  getInvoiceList,
  getInvoiceStats,
  issueInvoice,
  rejectInvoice
} from '../../api/support'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const stats = reactive({ pending: 0, issued: 0, rejected: 0, total: 0 })
const query = reactive({ current: 1, size: 10, status: '', keyword: '' })

const statusText = { pending: '待处理', issued: '已开票', rejected: '已驳回' }
const statusTag = { pending: 'warning', issued: 'success', rejected: 'danger' }

async function loadStats() {
  try {
    const res = await getInvoiceStats()
    if (res.data) Object.assign(stats, res.data)
  } catch (e) {
    // ignore
  }
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.status) params.status = query.status
    if (query.keyword) params.keyword = query.keyword
    const res = await getInvoiceList(params)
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
  query.status = ''
  query.keyword = ''
  query.current = 1
  loadData()
}

async function handleIssue(row) {
  try {
    const { value: invoiceNo } = await ElMessageBox.prompt('请输入发票号（可留空后仅上传文件地址）', '开票', {
      inputPlaceholder: '发票号码'
    })
    const { value: fileUrl } = await ElMessageBox.prompt('请输入发票文件地址（可选）', '开票', {
      inputPlaceholder: 'https://...'
    })
    await issueInvoice(row.id, { invoiceNo, fileUrl })
    ElMessage.success('已开票')
    loadData()
    loadStats()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') console.error(e)
  }
}

async function handleReject(row) {
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回申请', {
      inputPlaceholder: '例如：抬头信息不完整',
      inputValidator: (v) => (v && v.trim() ? true : '驳回原因不能为空')
    })
    await rejectInvoice(row.id, { rejectReason: value })
    ElMessage.success('已驳回')
    loadData()
    loadStats()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') console.error(e)
  }
}

onMounted(() => {
  loadData()
  loadStats()
})
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Invoice Management</span>
        <h1 class="std-page-title">发票管理</h1>
        <p class="std-page-lede">处理用户提交的开票申请 — 开票或驳回并通知用户</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="loadData">刷新</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <section class="std-stats-grid">
        <div class="std-stat-card">
          <span class="std-stat-label">待处理</span>
          <span class="std-stat-value std-stat-accent">{{ stats.pending }}</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">已开票</span>
          <span class="std-stat-value">{{ stats.issued }}</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">已驳回</span>
          <span class="std-stat-value">{{ stats.rejected }}</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">申请总数</span>
          <span class="std-stat-value">{{ stats.total }}</span>
        </div>
      </section>

      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-input
            v-model="query.keyword"
            placeholder="搜索抬头 / 税号 / 邮箱 / 发票号"
            clearable
            style="width: 260px"
            @keyup.enter="onSearch"
          />
          <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px">
            <el-option label="待处理" value="pending" />
            <el-option label="已开票" value="issued" />
            <el-option label="已驳回" value="rejected" />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="onReset">重置</el-button>
          <el-button type="primary" @click="onSearch">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">开票申请</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" empty-text="暂无发票申请">
          <el-table-column prop="id" label="ID" width="90" />
          <el-table-column prop="title" label="发票抬头" min-width="180" show-overflow-tooltip />
          <el-table-column prop="taxNo" label="税号" min-width="180" show-overflow-tooltip />
          <el-table-column prop="amount" label="金额(元)" width="120" />
          <el-table-column prop="email" label="接收邮箱" min-width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTag[row.status] || 'info'">
                {{ statusText[row.status] || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="invoiceNo" label="发票号" width="160" show-overflow-tooltip />
          <el-table-column prop="rejectReason" label="驳回原因" min-width="160" show-overflow-tooltip />
          <el-table-column prop="createdAt" label="申请时间" width="170" />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'pending'">
                <el-button size="small" type="primary" link @click="handleIssue(row)">开票</el-button>
                <el-button size="small" type="danger" link @click="handleReject(row)">驳回</el-button>
              </template>
              <span v-else class="resolved-text">已处理</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="std-table-foot">
          <PaginationBar
            :total="total"
            :current="query.current"
            :size="query.size"
            @update:current="(p) => { query.current = p; loadData() }"
            @update:size="(s) => { query.size = s; query.current = 1; loadData() }"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.std-stat-accent {
  color: var(--ds-danger);
}

.resolved-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
</style>
