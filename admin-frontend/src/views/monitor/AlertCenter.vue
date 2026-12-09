<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { getAlertList, acknowledgeAlert, resolveAlert, getAlertStats, getAlertNotifyConfig, updateAlertNotifyConfig, testAlertNotify } from '../../api/alert'

const loading = ref(false)
const alertList = ref([])
const stats = ref({
  byStatus: { active: 0, acknowledged: 0, resolved: 0 },
  byLevel: { info: 0, warning: 0, critical: 0 },
  byType: {},
  total: 0,
  unresolvedCount: 0,
  todayCount: 0,
  avgProcessTime: '0h'
})

const filter = reactive({
  type: '',
  level: '',
  status: ''
})

// 通知设置
const notifyVisible = ref(false)
const notifyLoading = ref(false)
const notifyTesting = ref(false)
const notifyResult = ref(null)
const notifyForm = reactive({
  emailRecipients: '',
  webhookUrl: '',
  silenceMinutes: 0
})

async function openNotifyConfig() {
  notifyVisible.value = true
  notifyResult.value = null
  notifyLoading.value = true
  try {
    const res = await getAlertNotifyConfig()
    const data = res.data || {}
    notifyForm.emailRecipients = data.emailRecipients || ''
    notifyForm.webhookUrl = data.webhookUrl || ''
    notifyForm.silenceMinutes = Number(data.silenceMinutes || 0)
  } catch (e) {
    // 拦截器已提示
  } finally {
    notifyLoading.value = false
  }
}

async function saveNotifyConfig() {
  const minutes = Number(notifyForm.silenceMinutes || 0)
  if (!Number.isInteger(minutes) || minutes < 0 || minutes > 1440) {
    ElMessage.warning('静默窗口需为 0-1440 的整数分钟')
    return
  }
  notifyLoading.value = true
  try {
    await updateAlertNotifyConfig({
      emailRecipients: notifyForm.emailRecipients.trim(),
      webhookUrl: notifyForm.webhookUrl.trim(),
      silenceMinutes: minutes
    })
    ElMessage.success('通知配置已保存，立即生效')
  } catch (e) {
    // 拦截器已提示
  } finally {
    notifyLoading.value = false
  }
}

async function testNotify() {
  notifyTesting.value = true
  notifyResult.value = null
  try {
    const res = await testAlertNotify()
    notifyResult.value = res.data || null
    const emailOk = res.data && res.data.email && res.data.email.success
    const webhookOk = res.data && res.data.webhook && res.data.webhook.success
    if (emailOk || webhookOk) {
      ElMessage.success('测试通知已完成，请查看下方各通道结果')
    } else {
      ElMessage.warning('测试通知未成功，请检查配置')
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    notifyTesting.value = false
  }
}

// 前端分页（API 一次性返回全部，分页栏常驻展示）
const pagination = reactive({
  page: 1,
  size: 10
})

const pagedList = computed(() => {
  const start = (pagination.page - 1) * pagination.size
  return alertList.value.slice(start, start + pagination.size)
})

const typeOptions = [
  { label: '全部', value: '' },
  { label: '模型健康', value: 'model_health' },
  { label: '接口延迟', value: 'api_latency' },
  { label: '队列积压', value: 'queue_backlog' },
  { label: '错误率', value: 'error_rate' },
  { label: '阈值告警', value: 'threshold' }
]
const levelOptions = [
  { label: '全部', value: '' },
  { label: '提示', value: 'info' },
  { label: '警告', value: 'warning' },
  { label: '严重', value: 'critical' }
]
const statusOptions = [
  { label: '全部', value: '' },
  { label: '活跃', value: 'active' },
  { label: '已确认', value: 'acknowledged' },
  { label: '已解决', value: 'resolved' }
]

const levelTagType = { critical: 'danger', warning: 'warning', info: 'info' }
const levelText = { critical: '严重', warning: '警告', info: '提示' }
const statusTagType = { active: 'danger', acknowledged: 'warning', resolved: 'success' }
const statusText = { active: '活跃', acknowledged: '已确认', resolved: '已解决' }

// 顶部统计卡片
const statCards = [
  { key: 'active', label: '活跃告警', color: 'red' },
  { key: 'acknowledged', label: '已确认', color: 'orange' },
  { key: 'resolved', label: '已解决', color: 'green' },
  { key: 'critical', label: '严重告警', color: 'darkred' }
]

function getStatValue(key) {
  if (key === 'critical') return stats.value.byLevel.critical || 0
  return stats.value.byStatus[key] || 0
}

async function fetchStats() {
  try {
    const res = await getAlertStats()
    if (res.data) stats.value = { ...stats.value, ...res.data }
  } catch (e) {
    console.error('获取告警统计失败', e)
  }
}

async function fetchList() {
  loading.value = true
  try {
    const params = {}
    if (filter.type) params.type = filter.type
    if (filter.level) params.level = filter.level
    if (filter.status) params.status = filter.status
    const res = await getAlertList(params)
    if (res.data) alertList.value = res.data
    pagination.page = 1
    fetchStats()
  } catch (e) {
    console.error('获取告警列表失败', e)
  } finally {
    loading.value = false
  }
}

async function handleAcknowledge(row) {
  try {
    const { value } = await ElMessageBox.prompt(`确认告警 "${row.title}" ?`, '确认操作', {
      type: 'warning',
      inputPlaceholder: '处理备注（可选）',
      inputValue: ''
    })
    await acknowledgeAlert(row.id, value)
    ElMessage.success('已确认')
    fetchList()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') console.error(e)
  }
}

async function handleResolve(row) {
  try {
    const { value } = await ElMessageBox.prompt(`解决告警 "${row.title}" ?`, '解决操作', {
      type: 'warning',
      inputPlaceholder: '处理说明（可选）',
      inputValue: ''
    })
    await resolveAlert(row.id, value)
    ElMessage.success('已解决')
    fetchList()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') console.error(e)
  }
}

function handleQuery() {
  fetchList()
}

function handleReset() {
  filter.type = ''
  filter.level = ''
  filter.status = ''
  fetchList()
}

function handlePageChange(p) {
  pagination.page = p
}

function handleSizeChange(s) {
  pagination.size = s
  pagination.page = 1
}

onMounted(() => {
  fetchStats()
  fetchList()
})
</script>

<template>
  <div class="alert-center-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Alert Center</span>
        <h1 class="std-page-title">告警中心</h1>
        <p class="std-page-lede">查看系统告警与异常事件 — 及时确认与解决，保障系统稳定运行</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="openNotifyConfig">通知设置</el-button>
        <el-button @click="fetchStats">刷新统计</el-button>
        <el-button type="primary" @click="fetchList">刷新列表</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <section class="std-stats-grid">
        <div class="std-stat-card">
          <span class="std-stat-label">未处理告警</span>
          <span class="std-stat-value std-stat-accent">{{ stats.unresolvedCount }}</span>
          <span class="std-stat-caption">待确认或解决</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">今日告警</span>
          <span class="std-stat-value">{{ stats.todayCount }}</span>
          <span class="std-stat-caption">本日新增告警</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">平均处理时长</span>
          <span class="std-stat-value">{{ stats.avgProcessTime }}</span>
          <span class="std-stat-caption">告警平均处置耗时</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">严重告警</span>
          <span class="std-stat-value std-stat-accent">{{ getStatValue('critical') }}</span>
          <span class="std-stat-caption">需优先处理</span>
        </div>
      </section>

      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-select v-model="filter.type" placeholder="告警类型" clearable style="width: 160px">
            <el-option v-for="o in typeOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-select v-model="filter.level" placeholder="级别" clearable style="width: 120px">
            <el-option v-for="o in levelOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-select v-model="filter.status" placeholder="状态" clearable style="width: 120px">
            <el-option
              v-for="o in statusOptions"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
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
            <h3 class="std-table-title">告警列表</h3>
            <span class="std-table-count">共 {{ alertList.length }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="pagedList" stripe size="default">
          <el-table-column prop="id" label="ID" min-width="120" align="center" class-name="id-text">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
          <el-table-column prop="type" label="类型" width="130" />
          <el-table-column label="级别" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="levelTagType[row.level] || 'info'">
                {{ levelText[row.level] || row.level }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="source" label="来源" width="110" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType[row.status] || 'info'">
                {{ statusText[row.status] || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="创建时间" width="170" />
          <el-table-column prop="handlerName" label="处理人" width="110" />
          <el-table-column
            prop="handleRemark"
            label="处理备注"
            min-width="140"
            show-overflow-tooltip
          />
          <el-table-column prop="handledAt" label="处理时间" width="170" />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button
                  v-if="row.status === 'active'"
                  size="small"
                  type="warning"
                  link
                  @click="handleAcknowledge(row)"
                  >确认</el-button
                >
                <el-button
                  v-if="row.status !== 'resolved'"
                  size="small"
                  type="success"
                  link
                  @click="handleResolve(row)"
                  >解决</el-button
                >
                <span v-else class="resolved-text">已处理</span>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            :total="alertList.length"
            :current="pagination.page"
            :size="pagination.size"
            @update:current="handlePageChange"
            @update:size="handleSizeChange"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="notifyVisible"
      title="告警通知设置"
      width="560px"
      destroy-on-close
      class="std-dialog"
    >
      <div v-loading="notifyLoading" class="notify-form">
        <el-form label-width="110px" class="std-form">
          <el-form-item label="邮件收件人">
            <el-input
              v-model="notifyForm.emailRecipients"
              type="textarea"
              :rows="2"
              placeholder="多个邮箱用英文逗号分隔，留空则不发送邮件"
            />
          </el-form-item>
          <el-form-item label="Webhook 地址">
            <el-input v-model="notifyForm.webhookUrl" placeholder="留空则不推送 Webhook" />
          </el-form-item>
          <el-form-item label="静默窗口">
            <el-input-number v-model="notifyForm.silenceMinutes" :min="0" :max="1440" :step="5" />
            <span class="notify-hint">分钟；相同时段内相同类型+标题告警只记一次，0 表示不去重</span>
          </el-form-item>
        </el-form>

        <div v-if="notifyResult" class="notify-result">
          <div class="notify-result-row">
            <span class="notify-channel">邮件</span>
            <el-tag size="small" :type="notifyResult.email && notifyResult.email.success ? 'success' : 'info'">
              {{ notifyResult.email && notifyResult.email.success ? '成功' : '未成功' }}
            </el-tag>
            <span class="notify-message">{{ notifyResult.email && notifyResult.email.message }}</span>
          </div>
          <div class="notify-result-row">
            <span class="notify-channel">Webhook</span>
            <el-tag size="small" :type="notifyResult.webhook && notifyResult.webhook.success ? 'success' : 'info'">
              {{ notifyResult.webhook && notifyResult.webhook.success ? '成功' : '未成功' }}
            </el-tag>
            <span class="notify-message">{{ notifyResult.webhook && notifyResult.webhook.message }}</span>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="notifyVisible = false">关闭</el-button>
        <el-button :loading="notifyTesting" @click="testNotify">测试发送</el-button>
        <el-button type="primary" :loading="notifyLoading" @click="saveNotifyConfig">保存配置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.alert-center-page {
  max-width: 100%;
}

.std-stat-accent {
  color: var(--ds-danger);
}

.resolved-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.notify-form {
  min-height: 160px;
}

.notify-hint {
  margin-left: 10px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.4;
}

.notify-result {
  margin-top: 8px;
  border: 1px solid var(--ds-border-light);
  padding: 12px 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.notify-result-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.notify-channel {
  font-size: 13px;
  font-weight: 600;
  min-width: 64px;
}

.notify-message {
  font-size: 12px;
  color: var(--ds-text-secondary);
}
</style>
