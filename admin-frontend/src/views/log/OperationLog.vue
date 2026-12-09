<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { getLogList, getLogDetail, exportLogs } from '../../api/log'

const loading = ref(false)
const logList = ref([])
const total = ref(0)

const filter = reactive({
  adminId: '',
  module: '',
  action: '',
  result: '',
  keyword: '',
  dateRange: []
})

const pagination = reactive({
  page: 1,
  size: 10
})

const moduleOptions = [
  { label: '全部', value: '' },
  { label: '用户管理', value: 'users' },
  { label: '任务管理', value: 'tasks' },
  { label: '财务中心', value: 'finance' },
  { label: '内容审核', value: 'audit' },
  { label: '内容安全', value: 'content-safety' },
  { label: '平台配置', value: 'config' },
  { label: '模型管理', value: 'llm-models' },
  { label: '权限角色', value: 'roles' }
]
const actionOptions = [
  { label: '全部', value: '' },
  { label: '新增', value: 'POST' },
  { label: '更新', value: 'PUT' },
  { label: '删除', value: 'DELETE' }
]
const resultOptions = [
  { label: '全部', value: '' },
  { label: '成功', value: 'success' },
  { label: '失败', value: 'failure' }
]

// 详情弹窗
const detailVisible = ref(false)
const detailData = ref(null)
const formattedDetail = ref('')

function buildParams() {
  const params = {
    page: pagination.page,
    size: pagination.size
  }
  if (filter.adminId) params.adminId = filter.adminId
  if (filter.module) params.module = filter.module
  if (filter.action) params.action = filter.action
  if (filter.result) params.result = filter.result
  if (filter.keyword) params.keyword = filter.keyword
  if (filter.dateRange && filter.dateRange.length === 2) {
    params.startDate = filter.dateRange[0]
    params.endDate = filter.dateRange[1]
  }
  return params
}

async function fetchList() {
  loading.value = true
  try {
    const res = await getLogList(buildParams())
    logList.value = (res.data && res.data.records) || []
    total.value = (res.data && res.data.total) || 0
  } catch (e) {
    console.error('获取日志列表失败', e)
  } finally {
    loading.value = false
  }
}

async function handleExport() {
  try {
    const blob = await exportLogs(buildParams())
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'operation-logs.csv'
    link.click()
    URL.revokeObjectURL(url)
    ElMessage.success('日志已导出')
  } catch (e) {
    ElMessage.error('导出失败')
  }
}

async function handleViewDetail(row) {
  try {
    const res = await getLogDetail(row.id)
    if (res.data) {
      detailData.value = res.data
      // 格式化 JSON 详情
      try {
        formattedDetail.value = res.data.detail
          ? JSON.stringify(JSON.parse(res.data.detail), null, 2)
          : '无详情数据'
      } catch (e) {
        formattedDetail.value = res.data.detail || '无详情数据'
      }
      detailVisible.value = true
    }
  } catch (e) {
    ElMessage.error('获取详情失败')
    console.error(e)
  }
}

function handleQuery() {
  pagination.page = 1
  fetchList()
}

function handleReset() {
  filter.adminId = ''
  filter.module = ''
  filter.action = ''
  filter.result = ''
  filter.keyword = ''
  filter.dateRange = []
  pagination.page = 1
  fetchList()
}

function handlePageChange(p) {
  pagination.page = p
  fetchList()
}

function handleSizeChange(s) {
  pagination.size = s
  pagination.page = 1
  fetchList()
}

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="operation-log-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Operation Log</span>
        <h1 class="std-page-title">操作日志</h1>
        <p class="std-page-lede">追踪后台管理员操作记录 — 审计关键行为与变更明细</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="handleExport">导出 CSV</el-button>
        <el-button type="primary" @click="fetchList">刷新</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-input
            v-model="filter.adminId"
            placeholder="管理员ID"
            clearable
            style="width: 140px"
          />
          <el-input
            v-model="filter.keyword"
            placeholder="用户名 / 路径 / 目标ID"
            clearable
            style="width: 200px"
            @keyup.enter="handleQuery"
          />
          <el-select v-model="filter.module" placeholder="模块" clearable style="width: 150px">
            <el-option
              v-for="o in moduleOptions"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
          <el-select v-model="filter.action" placeholder="请求方法" clearable style="width: 130px">
            <el-option
              v-for="o in actionOptions"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
          <el-select v-model="filter.result" placeholder="结果" clearable style="width: 120px">
            <el-option
              v-for="o in resultOptions"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
          <el-date-picker
            v-model="filter.dateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            style="width: 280px"
          />
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="handleReset">重置</el-button>
          <el-button type="primary" @click="handleQuery">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">日志列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="logList" stripe size="default">
          <el-table-column prop="adminUsername" label="管理员" width="130" show-overflow-tooltip />
          <el-table-column prop="module" label="模块" width="120" />
          <el-table-column prop="action" label="操作" width="180" show-overflow-tooltip />
          <el-table-column label="目标" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.targetType">{{ row.targetType }}: {{ row.targetId }}</span>
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.result === 'failure' ? 'danger' : 'success'" size="small">
                {{ row.result === 'failure' ? '失败' : '成功' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="ip" label="IP" width="140" />
          <el-table-column prop="createTime" label="时间" width="170" />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button size="small" type="primary" link @click="handleViewDetail(row)"
                  >详情</el-button
                >
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            :total="total"
            :current="pagination.page"
            :size="pagination.size"
            @update:current="handlePageChange"
            @update:size="handleSizeChange"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="detailVisible"
      title="操作日志详情"
      width="800px"
      class="std-dialog std-dialog--lg"
      destroy-on-close
    >
      <div v-if="detailData" class="detail-content">
        <div class="std-section detail-block">
          <div class="std-section-head">
            <span class="std-section-num">I.</span>
            <h3 class="std-section-title">基本信息</h3>
          </div>
          <div class="std-section-body">
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="日志ID">
                <span class="id-text">{{ detailData.id }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="管理员">{{
                detailData.adminUsername
              }}</el-descriptions-item>
              <el-descriptions-item label="模块">{{ detailData.module }}</el-descriptions-item>
              <el-descriptions-item label="操作">{{ detailData.action }}</el-descriptions-item>
              <el-descriptions-item label="目标类型">{{
                detailData.targetType || '-'
              }}</el-descriptions-item>
              <el-descriptions-item label="目标ID">
                <span v-if="detailData.targetId" class="id-text">{{ detailData.targetId }}</span>
                <span v-else>-</span>
              </el-descriptions-item>
              <el-descriptions-item label="IP">{{ detailData.ip || '-' }}</el-descriptions-item>
              <el-descriptions-item label="时间">{{ detailData.createTime }}</el-descriptions-item>
            </el-descriptions>
          </div>
        </div>

        <div class="std-section detail-block">
          <div class="std-section-head">
            <span class="std-section-num">II.</span>
            <h3 class="std-section-title">操作详情</h3>
          </div>
          <div class="std-section-body">
            <pre class="detail-json">{{ formattedDetail }}</pre>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.operation-log-page {
  max-width: 100%;
}

.muted {
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.detail-content {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.detail-block {
  margin-bottom: 0;
}

.detail-json {
  background: #1a1a1a;
  color: #e5e5e0;
  padding: 18px 20px;
  font-size: 13px;
  line-height: 1.7;
  overflow-x: auto;
  max-height: 360px;
  overflow-y: auto;
  font-family: var(--ds-font-mono);
  border-radius: var(--ds-radius-sm);
  border: none;
  margin: 0;
}

@media (max-width: 768px) {
  .detail-content {
    gap: 16px;
  }
}
</style>
