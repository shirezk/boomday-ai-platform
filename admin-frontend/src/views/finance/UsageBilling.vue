<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { getAdminUsage, updateWorkspaceBudget } from '../../api/finance'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const filter = reactive({
  workspaceId: '',
  from: '',
  to: ''
})

const pagination = reactive({ page: 1, size: 10 })

const budgetForm = reactive({
  workspaceId: '',
  budget: ''
})
const budgetSaving = ref(false)

function buildParams() {
  const params = {}
  if (filter.workspaceId) params.workspaceId = Number(filter.workspaceId)
  if (filter.from) params.from = filter.from
  if (filter.to) params.to = filter.to
  return params
}

async function loadUsage() {
  loading.value = true
  try {
    const params = {
      ...buildParams(),
      current: pagination.page,
      size: pagination.size
    }
    const res = await getAdminUsage(params)
    const page = (res && res.data) || {}
    list.value = page.records || []
    total.value = Number(page.total || 0)
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.error(e && e.message ? e.message : '加载用量失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  loadUsage()
}

function handleReset() {
  filter.workspaceId = ''
  filter.from = ''
  filter.to = ''
  handleSearch()
}

async function saveBudget() {
  if (!budgetForm.workspaceId) {
    ElMessage.warning('请填写工作空间ID')
    return
  }
  budgetSaving.value = true
  try {
    const budget = budgetForm.budget === '' ? undefined : Number(budgetForm.budget)
    await updateWorkspaceBudget(Number(budgetForm.workspaceId), budget)
    ElMessage.success(budget === undefined ? '已取消该工作空间预算' : '预算已更新')
  } catch (e) {
    ElMessage.error(e && e.message ? e.message : '保存预算失败')
  } finally {
    budgetSaving.value = false
  }
}

function formatCost(v) {
  if (v === null || v === undefined) return '-'
  return Number(v).toFixed(4)
}

onMounted(loadUsage)
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">用量与预算</span>
        <h1 class="std-page-title">用量账单 / 预算</h1>
        <p class="std-page-lede">
          按工作空间查看近 30 天模型调用与积分消耗 — 可设置月度预算用于超额告警
        </p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="loadUsage">刷新数据</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-input
            v-model="filter.workspaceId"
            placeholder="工作空间ID(空=全部)"
            style="width: 180px"
            clearable
          />
          <el-date-picker
            v-model="filter.from"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="起始日期"
            style="width: 160px"
          />
          <el-date-picker
            v-model="filter.to"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="结束日期"
            style="width: 160px"
          />
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="handleReset">重置</el-button>
          <el-button type="primary" @click="handleSearch">查询</el-button>
        </div>
      </div>

      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">I</span>
          <h2 class="std-section-title">工作空间月度预算</h2>
        </div>
        <div class="std-section-body">
          <div class="budget-row">
            <el-input v-model="budgetForm.workspaceId" placeholder="工作空间ID" style="width: 180px" />
            <el-input
              v-model="budgetForm.budget"
              placeholder="月度预算(元), 留空=取消告警"
              style="width: 260px"
            />
            <el-button type="primary" :loading="budgetSaving" @click="saveBudget">保存预算</el-button>
          </div>
        </div>
      </section>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">用量明细</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="list" empty-text="暂无用量数据">
          <el-table-column prop="workspaceId" label="工作空间ID" width="130" />
          <el-table-column prop="usageDate" label="日期" width="130" />
          <el-table-column prop="feature" label="功能" min-width="140" />
          <el-table-column prop="calls" label="调用次数" width="110" />
          <el-table-column prop="points" label="消耗积分" width="110" />
          <el-table-column label="成本(元)" width="130">
            <template #default="{ row }">{{ formatCost(row.cost) }}</template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            v-model:current="pagination.page"
            v-model:size="pagination.size"
            :total="total"
            @change="loadUsage"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.budget-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
</style>
