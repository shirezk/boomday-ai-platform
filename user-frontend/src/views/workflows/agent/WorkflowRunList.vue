<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteWorkflowRun,
  getWorkflowCatalog,
  getWorkflowRunInput,
  listWorkflowRuns
} from '../../../api/workflowAgent'

const router = useRouter()
const loading = ref(false)
const records = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const catalog = ref([])

const filters = reactive({
  status: '',
  workflowCode: '',
  keyword: '',
  dateRange: []
})

const STATUS_OPTIONS = [
  { value: 'queued', label: '已排队' },
  { value: 'running', label: '运行中' },
  { value: 'waiting_confirm', label: '等待确认' },
  { value: 'success', label: '已完成' },
  { value: 'partial_success', label: '部分完成' },
  { value: 'failed', label: '失败' },
  { value: 'cancelled', label: '已取消' }
]

const STATUS_META = {
  queued: { label: '已排队', type: 'info' },
  running: { label: '运行中', type: 'primary' },
  waiting_confirm: { label: '等待确认', type: 'warning' },
  success: { label: '已完成', type: 'success' },
  partial_success: { label: '部分完成', type: 'warning' },
  failed: { label: '失败', type: 'danger' },
  cancelled: { label: '已取消', type: 'info' }
}

const load = async () => {
  loading.value = true
  try {
    const params = {
      page: page.value,
      size: size.value,
      status: filters.status || undefined,
      workflowCode: filters.workflowCode || undefined,
      keyword: filters.keyword || undefined,
      startDate: filters.dateRange?.[0] || undefined,
      endDate: filters.dateRange?.[1] || undefined
    }
    const result = await listWorkflowRuns(params)
    records.value = result?.records || []
    total.value = result?.total || 0
  } catch (e) {
    records.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const search = () => {
  page.value = 1
  load()
}

const reset = () => {
  filters.status = ''
  filters.workflowCode = ''
  filters.keyword = ''
  filters.dateRange = []
  page.value = 1
  load()
}

const open = (row) => {
  router.push(`/workflows/agent/runs/${row.id}`)
}

const replay = async (row) => {
  try {
    const data = await getWorkflowRunInput(row.id)
    sessionStorage.setItem('workflow_replay', JSON.stringify(data))
    router.push(`/workflows/agent/${row.workflowCode}/run`)
  } catch (e) {
    ElMessage.error(e.message || '历史输入加载失败')
  }
}

const remove = async (row) => {
  try {
    await ElMessageBox.confirm('删除后仅移除运行展示记录，任务与积分流水仍会保留。', '删除运行记录', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    await deleteWorkflowRun(row.id)
    ElMessage.success('已删除')
    load()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

const timeText = (value) => (value ? String(value).replace('T', ' ').slice(0, 19) : '-')

const durationText = (ms) => {
  if (!ms) return '-'
  const seconds = Math.round(ms / 1000)
  if (seconds < 60) return `${seconds} 秒`
  return `${Math.floor(seconds / 60)} 分 ${seconds % 60} 秒`
}

onMounted(async () => {
  await load()
  try {
    catalog.value = (await getWorkflowCatalog()) || []
  } catch (e) {
    catalog.value = []
  }
})
</script>

<template>
  <div class="run-list">
    <header class="header">
      <div>
        <el-button text @click="router.push('/workflows/agent')">返回工作流</el-button>
        <h1>运行历史</h1>
        <p>查看每次工作流的步骤、产物与积分消耗</p>
      </div>
    </header>

    <div class="filters">
      <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 130px">
        <el-option v-for="item in STATUS_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="filters.workflowCode" placeholder="全部模板" clearable style="width: 180px">
        <el-option v-for="item in catalog" :key="item.code" :label="item.name" :value="item.code" />
      </el-select>
      <el-date-picker
        v-model="filters.dateRange"
        type="daterange"
        value-format="YYYY-MM-DD"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        style="width: 240px"
      />
      <el-input
        v-model="filters.keyword"
        placeholder="搜索标题或运行编号"
        clearable
        style="width: 200px"
        @keyup.enter="search"
      />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button plain @click="reset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="records" stripe @row-click="open">
      <el-table-column prop="title" label="任务" min-width="180" />
      <el-table-column label="模板" min-width="140">
        <template #default="{ row }">
          {{ (catalog.find((item) => item.code === row.workflowCode) || {}).name || row.workflowCode }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag size="small" :type="(STATUS_META[row.status] || {}).type || 'info'">
            {{ (STATUS_META[row.status] || {}).label || row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="产物" width="80">
        <template #default="{ row }">{{ row.artifactCount || 0 }}</template>
      </el-table-column>
      <el-table-column label="积分" width="100">
        <template #default="{ row }">{{ row.actualPoints || row.estimatedPoints }}</template>
      </el-table-column>
      <el-table-column label="耗时" width="120">
        <template #default="{ row }">{{ durationText(row.durationMs) }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">{{ timeText(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button text type="primary" @click.stop="open(row)">查看</el-button>
          <el-button text @click.stop="replay(row)">再来一版</el-button>
          <el-button text type="danger" @click.stop="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        layout="prev, pager, next, total"
        :total="total"
        @current-change="load"
      />
    </div>
  </div>
</template>

<style scoped>
.run-list {
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px;
}
.header h1 {
  margin: 8px 0;
  font-size: 26px;
}
.header p {
  margin: 0 0 16px;
  color: #6b7280;
}
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
:deep(.el-table__row) {
  cursor: pointer;
}
@media (max-width: 640px) {
  .run-list {
    padding: 16px;
  }
}
</style>
