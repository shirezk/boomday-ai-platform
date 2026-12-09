<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElNotification } from 'element-plus'
import {
  getUsage,
  getUsageSummary,
  exportUsage,
  getPlans,
  getInvoice,
  saveInvoice,
  saveBudget
} from '../../api/billing'
import { workspacePlanLabel } from '../../utils/workspacePlans'

const loading = ref(false)
const exporting = ref(false)
const summary = ref(null)
const usageList = ref([])
const plans = ref([])
const invoice = reactive({
  title: '',
  taxNo: '',
  address: '',
  phone: '',
  bankName: '',
  bankAccount: '',
  email: ''
})
const savingInvoice = ref(false)

const dateRange = ref([])

// 预算设置：优先服务端，接口不可用时回退到 localStorage
const BUDGET_KEY = 'billing_monthly_budget'
const budgetDialogVisible = ref(false)
const budgetInput = ref(null)
const savingBudget = ref(false)
const localBudget = ref(Number(localStorage.getItem(BUDGET_KEY)) || null)

const effectiveBudget = computed(() => {
  const serverBudget = summary.value?.monthlyBudget
  if (serverBudget != null) return Number(serverBudget)
  return localBudget.value
})

const monthCost = computed(() => Number(summary.value?.monthCost || 0))

// 空间套餐编码转为中文，避免与个人会员等级（Ultra 等）混淆
const currentPlanName = computed(() => workspacePlanLabel(summary.value?.planCode))

const budgetPercent = computed(() => {
  if (!effectiveBudget.value || effectiveBudget.value <= 0) return null
  return Math.min(100, Math.round((monthCost.value / effectiveBudget.value) * 100))
})

const budgetStatus = computed(() => {
  if (budgetPercent.value == null) return ''
  if (budgetPercent.value >= 100) return 'exception'
  if (budgetPercent.value >= 80) return 'warning'
  return 'success'
})

// 超过 80% 时每个自然月提醒一次
function maybeNotifyBudget() {
  if (budgetPercent.value == null || budgetPercent.value < 80) return
  const key = `billing-budget-alert-${new Date().toISOString().slice(0, 7)}`
  if (sessionStorage.getItem(key)) return
  sessionStorage.setItem(key, '1')
  ElNotification({
    title: budgetPercent.value >= 100 ? '预算已超支' : '预算使用提醒',
    message: `本月已使用 ¥${money(monthCost.value)}，占月度预算 ${budgetPercent.value}%`,
    type: 'warning',
    duration: 6000
  })
}

function openBudgetDialog() {
  budgetInput.value = effectiveBudget.value || null
  budgetDialogVisible.value = true
}

async function handleSaveBudget() {
  const value = Number(budgetInput.value)
  if (!value || value <= 0) {
    ElMessage.warning('请输入大于 0 的月度预算')
    return
  }
  savingBudget.value = true
  try {
    await saveBudget(value)
    ElMessage.success('月度预算已保存')
    localStorage.removeItem(BUDGET_KEY)
    localBudget.value = null
    budgetDialogVisible.value = false
    await fetchAll()
  } catch (e) {
    // 服务端接口不可用时本地保存，保证预算提醒可用
    localStorage.setItem(BUDGET_KEY, String(value))
    localBudget.value = value
    budgetDialogVisible.value = false
    ElMessage.warning('服务端保存失败，预算已暂存到本地')
    maybeNotifyBudget()
  } finally {
    savingBudget.value = false
  }
}

function rangeParams() {
  if (!dateRange.value || dateRange.value.length !== 2) return {}
  return { from: dateRange.value[0], to: dateRange.value[1] }
}

async function fetchAll() {
  loading.value = true
  try {
    const params = rangeParams()
    const [summaryRes, usageRes] = await Promise.all([getUsageSummary(params), getUsage(params)])
    summary.value = summaryRes
    usageList.value = usageRes || []
    maybeNotifyBudget()
  } catch (e) {
    usageList.value = []
  } finally {
    loading.value = false
  }
}

async function fetchPlans() {
  try {
    plans.value = (await getPlans()) || []
  } catch (e) {
    plans.value = []
  }
}

async function fetchInvoice() {
  try {
    const res = await getInvoice()
    if (res) Object.assign(invoice, res)
  } catch (e) {
    // ignore
  }
}

async function handleExport() {
  exporting.value = true
  try {
    const blob = await exportUsage(rangeParams())
    const url = window.URL.createObjectURL(new Blob([blob]))
    const link = document.createElement('a')
    link.href = url
    link.download = 'usage.csv'
    link.click()
    window.URL.revokeObjectURL(url)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('导出失败，请稍后再试')
    }
  } finally {
    exporting.value = false
  }
}

async function handleSaveInvoice() {
  if (!invoice.title) {
    ElMessage.warning('请填写发票抬头')
    return
  }
  savingInvoice.value = true
  try {
    await saveInvoice({ ...invoice })
    ElMessage.success('发票信息已保存')
  } finally {
    savingInvoice.value = false
  }
}

function money(value) {
  if (value == null) return '0.00'
  return Number(value).toFixed(2)
}

onMounted(() => {
  fetchAll()
  fetchPlans()
  fetchInvoice()
})
</script>

<template>
  <div class="billing-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">用量账单</h1>
        <p class="page-subtitle">查看每日积分消耗、发布次数与成本，支持导出与预算提醒</p>
        <div class="header-actions">
          <router-link to="/billing/subscription" class="subscription-link">
            <el-button type="primary" plain size="small">订阅与发票</el-button>
          </router-link>
          <router-link to="/billing/subscription" class="subscription-link">
            <el-button type="primary" size="small">去开票</el-button>
          </router-link>
        </div>
      </div>

      <div class="toolbar">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          @change="fetchAll"
        />
        <el-button :loading="exporting" @click="handleExport">导出 CSV</el-button>
      </div>

      <div v-loading="loading" class="summary-grid">
        <el-card class="summary-card">
          <div class="summary-label">调用次数</div>
          <div class="summary-value">{{ summary?.calls ?? 0 }}</div>
        </el-card>
        <el-card class="summary-card">
          <div class="summary-label">消耗积分</div>
          <div class="summary-value">{{ summary?.points ?? 0 }}</div>
        </el-card>
        <el-card class="summary-card">
          <div class="summary-label">折算成本</div>
          <div class="summary-value">¥{{ money(summary?.cost) }}</div>
        </el-card>
        <el-card class="summary-card">
          <div class="summary-label">空间套餐</div>
          <div class="summary-value">{{ currentPlanName }}</div>
        </el-card>
      </div>

      <el-card class="budget-card">
        <div class="budget-head">
          <span>本月预算使用</span>
          <div class="budget-actions">
            <span v-if="effectiveBudget">
              ¥{{ money(monthCost) }} / ¥{{ money(effectiveBudget) }}
            </span>
            <span v-else class="budget-empty">未设置预算</span>
            <el-button link type="primary" @click="openBudgetDialog">设置预算</el-button>
          </div>
        </div>
        <el-progress v-if="budgetPercent != null" :percentage="budgetPercent" :status="budgetStatus" />
        <div v-else class="budget-tip">设置月度预算后，使用超过 80% 将自动提醒</div>
      </el-card>

      <el-card class="table-card">
        <template #header><span>用量明细</span></template>
        <el-table :data="usageList" empty-text="暂无用量数据">
          <el-table-column prop="usageDate" label="日期" width="130" />
          <el-table-column prop="feature" label="功能" min-width="140" />
          <el-table-column prop="calls" label="调用次数" width="110" />
          <el-table-column prop="points" label="消耗积分" width="110" />
          <el-table-column label="成本(元)" width="110">
            <template #default="{ row }">¥{{ money(row.cost) }}</template>
          </el-table-column>
        </el-table>
      </el-card>

      <div class="bottom-grid">
        <el-card>
          <template #header><span>套餐</span></template>
          <div v-for="plan in plans" :key="plan.code" class="plan-row">
            <div>
              <div class="plan-name">{{ plan.name }}</div>
              <div class="plan-desc">
                含 {{ plan.includedPoints }} 积分 / {{ plan.seatLimit }} 席位
              </div>
            </div>
            <div class="plan-price">¥{{ money(plan.monthlyPrice) }}/月</div>
          </div>
          <div v-if="plans.length === 0" class="empty-tip">暂无套餐</div>
        </el-card>

        <el-card>
          <template #header><span>发票信息</span></template>
          <el-form label-width="96px">
            <el-form-item label="发票抬头">
              <el-input v-model="invoice.title" placeholder="公司或个人名称" />
            </el-form-item>
            <el-form-item label="税号">
              <el-input v-model="invoice.taxNo" />
            </el-form-item>
            <el-form-item label="注册地址">
              <el-input v-model="invoice.address" placeholder="省 / 市 / 详细地址" />
            </el-form-item>
            <el-form-item label="电话">
              <el-input v-model="invoice.phone" placeholder="联系电话" />
            </el-form-item>
            <el-form-item label="开户行">
              <el-input v-model="invoice.bankName" placeholder="开户银行" />
            </el-form-item>
            <el-form-item label="银行账号">
              <el-input v-model="invoice.bankAccount" placeholder="对公银行账号" />
            </el-form-item>
            <el-form-item label="接收邮箱">
              <el-input v-model="invoice.email" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="savingInvoice" @click="handleSaveInvoice"
                >保存</el-button
              >
            </el-form-item>
          </el-form>
        </el-card>
      </div>

      <el-dialog v-model="budgetDialogVisible" title="设置月度预算" width="min(420px, 94vw)">
        <el-form label-width="96px">
          <el-form-item label="月度预算">
            <el-input-number
              v-model="budgetInput"
              :min="1"
              :precision="2"
              :step="100"
              style="width: 100%"
            />
          </el-form-item>
        </el-form>
        <div class="budget-tip">保存后按月统计成本，使用超过 80% 时将在页面内提醒。</div>
        <template #footer>
          <el-button @click="budgetDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="savingBudget" @click="handleSaveBudget"
            >保存</el-button
          >
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.billing-page {
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .billing-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .billing-page {
    padding: 20px 16px 48px;
  }
}
.page-inner {
  max-width: 1120px;
  margin: 0 auto;
}
.page-header {
  margin-bottom: 20px;
}
.header-actions {
  display: flex;
  gap: 8px;
  margin-top: 10px;
}
.page-title {
  font-size: 24px;
  margin: 0 0 6px;
}
.page-subtitle {
  color: var(--el-text-color-secondary);
  margin: 0;
}
.toolbar {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 20px;
  flex-wrap: wrap;
}
.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}
.summary-label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.summary-value {
  font-size: 24px;
  font-weight: 600;
  margin-top: 6px;
}
.budget-card {
  margin-bottom: 16px;
}
.budget-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
  color: var(--el-text-color-regular);
}
.budget-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.budget-empty {
  color: var(--el-text-color-secondary);
}
.budget-tip {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}
.table-card {
  margin-bottom: 16px;
}
.bottom-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.plan-row {
  display: flex;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.plan-name {
  font-weight: 600;
}
.plan-desc {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.plan-price {
  color: var(--el-color-primary);
  font-weight: 600;
}
.empty-tip {
  color: var(--el-text-color-secondary);
  padding: 12px 0;
}
@media (max-width: 900px) {
  .summary-grid,
  .bottom-grid {
    grid-template-columns: 1fr;
  }
}
</style>
