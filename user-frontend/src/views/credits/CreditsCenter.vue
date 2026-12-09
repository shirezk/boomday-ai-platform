<script setup>
import { onMounted, onBeforeUnmount, ref, nextTick, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Check, Download } from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { TooltipComponent, LegendComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { getMembershipInfo, getUsageStats, getBill } from '../../api/membership'
import { getPointsLog } from '../../api/generate'
import { formatDateTime } from '../../utils/datetime'
import { membershipLevelShortName } from '../../utils/membershipLevels'

echarts.use([PieChart, TooltipComponent, LegendComponent, CanvasRenderer])

const router = useRouter()

const info = ref(null)
const usage = ref({ monthConsumed: 0, totalConsumed: 0, moduleStats: [] })
const balance = ref(0)

const logs = ref([])
const logTotal = ref(0)
const logQuery = ref({ current: 1, size: 10, type: '', module: '' })
const logDateRange = ref([])
const logLoading = ref(false)

const pieChartRef = ref(null)
let pieChart = null
const chartColors = ['#4d6bfe', '#10b981', '#f59e0b', '#8b5cf6', '#ec4899', '#06b6d4', '#ff7a45']

const billDateRange = ref([])
const billLoading = ref(false)

// 用量统计「查看详细分类」相关状态
const USAGE_THRESHOLD = 0.6 // 占比超过 60% 显示「查看详细分类」按钮
const usageDetailVisible = ref(false)

// 计算总消耗(用于判断占比)
const usageTotal = computed(() => {
  const stats = usage.value.moduleStats || []
  return stats.reduce((sum, s) => sum + (s.value || 0), 0)
})

// 占比超过阈值的统计项(有 subItems 的)
const overThresholdStats = computed(() => {
  const total = usageTotal.value
  if (!total) return []
  return (usage.value.moduleStats || []).filter((s) => {
    const ratio = (s.value || 0) / total
    return ratio > USAGE_THRESHOLD
  })
})

const hasOverThreshold = computed(() => overThresholdStats.value.length > 0)

function toggleUsageDetail() {
  usageDetailVisible.value = !usageDetailVisible.value
}

const formatTime = (val) => formatDateTime(val, '-')

const levelName = (lvl, name) => name || membershipLevelShortName(lvl)
const levelTagType = (lvl) => ({ 2: 'warning', 3: 'warning', 4: 'danger' })[lvl] || 'info'

// 积分流水模块码/功能码 -> 中文名，覆盖后端已使用的模块
const MODULE_LABELS = {
  marketing: '营销生成',
  xhs: '小红书工作台',
  wechat_article: '公众号工作台',
  chatbot: '智能客服',
  data: '数据分析',
  audit: '内容审核',
  voice: '语音服务',
  recharge: '积分充值',
  admin: '管理员调整',
  register: '注册赠送',
  task_market: '任务市场',
  image: 'AI配图',
  video: 'AI视频',
  video_agent: 'AI视频Agent',
  video_studio: 'AI短视频工作室',
  video_prompt: '视频脚本',
  ecommerce: '电商工具',
  office: '办公助手',
  code: '代码助手',
  document: '技术文档',
  db_design: '数据库设计',
  translate: '翻译',
  prd: 'PRD生成',
  canvas: 'Canvas动画',
  security: '安全审计',
  publish: '多平台发布',
  other: '其他'
}

// 部分流水记录的是功能编码，单独映射为可读名称
const FEATURE_LABELS = {
  'marketing:generate': '内容生成',
  'image:generate': 'AI配图',
  'video:generate': 'AI视频',
  'video:agent': 'AI短视频工作室',
  'video:compose': '短视频合成',
  prd_generate: 'PRD生成',
  xhs_generate: '小红书工作台',
  wechat_article: '公众号工作台'
}

const moduleName = (mod) => {
  if (!mod) return '其他'
  const key = String(mod)
  if (MODULE_LABELS[key]) return MODULE_LABELS[key]
  if (FEATURE_LABELS[key]) return FEATURE_LABELS[key]
  if (key.includes(':')) {
    const prefix = key.split(':')[0]
    if (MODULE_LABELS[prefix]) return MODULE_LABELS[prefix]
  }
  return MODULE_LABELS[key] || key
}

function goTask(taskId) {
  router.push({ path: '/history', query: { taskId } })
}

function goOrder(orderId) {
  router.push({ path: '/membership/orders', query: { orderId } })
}

async function fetchInfo() {
  try {
    const data = await getMembershipInfo()
    info.value = data
    balance.value = data ? data.balance : 0
  } catch (e) {
    /* ignore */
  }
}

async function fetchUsage() {
  try {
    const data = await getUsageStats()
    usage.value = data || { monthConsumed: 0, totalConsumed: 0, moduleStats: [] }
    await nextTick()
    renderPie()
  } catch (e) {
    /* ignore */
  }
}

async function fetchLogs() {
  logLoading.value = true
  try {
    const params = { current: logQuery.value.current, size: logQuery.value.size }
    if (logQuery.value.type) params.type = logQuery.value.type
    if (logQuery.value.module) params.module = logQuery.value.module
    if (Array.isArray(logDateRange.value) && logDateRange.value.length === 2) {
      params.startDate = logDateRange.value[0]
      params.endDate = logDateRange.value[1]
    }
    const res = await getPointsLog(params)
    logs.value = (res && res.records) || []
    logTotal.value = (res && res.total) || 0
  } finally {
    logLoading.value = false
  }
}

function onLogPageChange(p) {
  logQuery.value.current = p
  fetchLogs()
}

function onLogFilter() {
  logQuery.value.current = 1
  fetchLogs()
}

function onLogDateChange() {
  logQuery.value.current = 1
  fetchLogs()
}

function renderPie() {
  if (!pieChartRef.value) return
  const data = (usage.value.moduleStats || [])
    .filter((s) => Number(s.value) > 0)
    .map((s) => ({ name: moduleName(s.name || s.module), value: s.value }))
  if (!data.length) {
    // 无消耗数据时不渲染假占比，交给模板展示空态
    if (pieChart) {
      pieChart.clear()
    }
    return
  }
  if (!pieChart) {
    pieChart = echarts.init(pieChartRef.value)
  }
  pieChart.setOption({
    color: chartColors,
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: { bottom: 0, type: 'scroll', textStyle: { fontSize: 12 } },
    series: [
      {
        name: '模块消耗',
        type: 'pie',
        radius: ['42%', '70%'],
        center: ['50%', '46%'],
        avoidLabelOverlap: true,
        itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
        label: { show: true, formatter: '{b}: {c}' },
        labelLine: { show: true },
        data
      }
    ]
  })
}

function onResize() {
  pieChart && pieChart.resize()
}

async function exportBill() {
  if (!billDateRange.value || billDateRange.value.length !== 2) {
    ElMessage.warning('请选择日期范围')
    return
  }
  const [start, end] = billDateRange.value
  const fmt = (d) => {
    const dt = new Date(d)
    const pad = (n) => String(n).padStart(2, '0')
    return `${dt.getFullYear()}-${pad(dt.getMonth() + 1)}-${pad(dt.getDate())}`
  }
  billLoading.value = true
  try {
    const list = (await getBill({ startDate: fmt(start), endDate: fmt(end) })) || []
    downloadCsv(list)
    ElMessage.success(`已导出 ${list.length} 条明细`)
  } catch (e) {
    /* ignore */
  } finally {
    billLoading.value = false
  }
}

function downloadCsv(list) {
  const rows = [['时间', '类型', '变动金额', '余额', '模块', '备注']]
  list.forEach((r) => {
    rows.push([
      formatTime(r.createTime),
      r.changeAmount >= 0 ? '收入' : '支出',
      r.changeAmount,
      r.balanceAfter,
      moduleName(r.module),
      (r.remark || '').replace(/[\n,]/g, ' ')
    ])
  })
  const csv = '\ufeff' + rows.map((row) => row.join(',')).join('\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `积分账单_${Date.now()}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

function goUpgrade() {
  router.push('/membership/upgrade')
}

onMounted(async () => {
  fetchInfo()
  fetchUsage()
  fetchLogs()
  await nextTick()
  renderPie()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  pieChart && pieChart.dispose()
  pieChart = null
})
</script>

<template>
  <div class="center-page">
    <div class="page-inner">
      <!-- 顶部统计卡片 -->
      <div class="stat-cards">
        <div class="stat-card balance">
          <div class="stat-label">积分余额</div>
          <div class="stat-value">{{ Number(balance).toLocaleString() }}</div>
          <el-button
            class="stat-btn"
            size="small"
            type="primary"
            @click="router.push('/credits/recharge')"
          >
            去充值
          </el-button>
        </div>
        <div class="stat-card">
          <div class="stat-label">本月消耗</div>
          <div class="stat-value warn">{{ Number(usage.monthConsumed || 0).toLocaleString() }}</div>
          <div class="stat-sub">积分</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">累计消耗</div>
          <div class="stat-value">{{ Number(usage.totalConsumed || 0).toLocaleString() }}</div>
          <div class="stat-sub">积分</div>
        </div>
      </div>

      <div class="row">
        <!-- 用量统计饼图 -->
        <el-card shadow="never" class="chart-card">
          <template #header>
            <div class="card-header">
              <span>用量统计</span>
              <span class="card-sub">按模块分类</span>
            </div>
          </template>
          <div v-if="usageTotal > 0" ref="pieChartRef" class="pie-chart"></div>
          <el-empty v-else description="暂无用量数据" />
          <!-- 占比过大的分类(如 other)提供查看详细分类入口 -->
          <div v-if="hasOverThreshold" class="usage-detail-bar">
            <span class="usage-detail-tip">
              部分分类占比超过 60%, 可展开查看按模型细分的二级分类
            </span>
            <el-button type="primary" link @click="toggleUsageDetail">
              {{ usageDetailVisible ? '收起详细分类' : '查看详细分类' }}
            </el-button>
          </div>
          <transition name="el-fade-in">
            <div v-show="usageDetailVisible" class="usage-detail-list">
              <div v-for="stat in overThresholdStats" :key="stat.module" class="detail-group">
                <div class="detail-group-title">
                  {{ moduleName(stat.module || stat.name) }}
                  <span class="detail-group-total">{{ stat.value }} 积分</span>
                </div>
                <div v-if="stat.subItems && stat.subItems.length" class="detail-items">
                  <div v-for="sub in stat.subItems" :key="sub.key" class="detail-item">
                    <span class="detail-item-name">{{ sub.name || sub.key }}</span>
                    <span class="detail-item-value">{{ sub.value }} 积分</span>
                  </div>
                </div>
                <div v-else class="detail-empty">暂无细分数据</div>
              </div>
            </div>
          </transition>
        </el-card>

        <!-- 会员信息卡片 -->
        <el-card shadow="never" class="member-card">
          <template #header>
            <div class="card-header">
              <span>会员信息</span>
            </div>
          </template>
          <div v-if="info" class="member-info">
            <div class="member-level">
              <el-tag size="large" effect="dark" :type="levelTagType(info.level)">
                {{ levelName(info.level, info.levelName) }}
              </el-tag>
              <span v-if="info.expired && info.level > 1" class="expired-tip">已过期</span>
            </div>
            <div class="member-row">
              <span class="member-label">到期时间</span>
              <span class="member-value">{{ info.expire ? formatTime(info.expire) : '永久' }}</span>
            </div>
            <div class="member-row">
              <span class="member-label">月度额度</span>
              <span class="member-value">{{ info.monthlyCredits || 0 }} 积分</span>
            </div>
            <div class="member-row">
              <span class="member-label">积分折扣</span>
              <span class="member-value">{{
                info.discount ? (info.discount * 10).toFixed(1) + ' 折' : '无'
              }}</span>
            </div>
            <div v-if="info.features && info.features.length" class="member-features">
              <div v-for="f in info.features" :key="f" class="feature-item">
                <el-icon color="#10b981"><Check /></el-icon>
                <span>{{ f }}</span>
              </div>
            </div>
            <el-button type="primary" class="upgrade-btn" @click="goUpgrade">升级会员</el-button>
          </div>
        </el-card>
      </div>

      <!-- 账单导出 -->
      <el-card shadow="never" class="bill-card">
        <template #header>
          <div class="card-header">
            <span>账单导出</span>
          </div>
        </template>
        <div class="bill-bar">
          <el-date-picker
            v-model="billDateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            style="width: 320px"
          />
          <el-button type="primary" :loading="billLoading" @click="exportBill">
            <el-icon><Download /></el-icon>&nbsp;导出 CSV
          </el-button>
        </div>
      </el-card>

      <!-- 积分明细列表 -->
      <el-card shadow="never">
        <template #header>
          <div class="card-header">
            <span>积分明细</span>
            <div class="filter-bar">
              <el-select
                v-model="logQuery.type"
                placeholder="类型"
                clearable
                size="small"
                style="width: 110px"
                @change="onLogFilter"
              >
                <el-option label="充值" value="recharge" />
                <el-option label="消耗" value="consume" />
              </el-select>
              <el-select
                v-model="logQuery.module"
                placeholder="模块"
                clearable
                size="small"
                style="width: 130px"
                @change="onLogFilter"
              >
                <el-option label="营销生成" value="marketing" />
                <el-option label="智能客服" value="chatbot" />
                <el-option label="数据分析" value="data" />
                <el-option label="内容审核" value="audit" />
                <el-option label="语音服务" value="voice" />
                <el-option label="电商工具" value="ecommerce" />
                <el-option label="AI视频Agent" value="video_agent" />
                <el-option label="短视频工作室" value="video_studio" />
                <el-option label="办公助手" value="office" />
                <el-option label="代码助手" value="code" />
                <el-option label="翻译" value="translate" />
                <el-option label="PRD生成" value="prd" />
                <el-option label="数据库设计" value="db_design" />
                <el-option label="多平台发布" value="publish" />
                <el-option label="小红书工作台" value="xhs" />
                <el-option label="公众号工作台" value="wechat_article" />
                <el-option label="AI配图" value="image" />
                <el-option label="AI视频" value="video" />
                <el-option label="任务市场" value="task_market" />
                <el-option label="管理员调整" value="admin" />
              </el-select>
              <el-date-picker
                v-model="logDateRange"
                type="daterange"
                size="small"
                value-format="YYYY-MM-DD"
                start-placeholder="开始日期"
                end-placeholder="结束日期"
                style="width: 240px"
                @change="onLogDateChange"
              />
            </div>
          </div>
        </template>
        <el-table v-loading="logLoading" :data="logs" border stripe style="width: 100%">
          <el-table-column label="时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="类型" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.changeAmount >= 0 ? 'success' : 'warning'" size="small">
                {{ row.changeAmount >= 0 ? '收入' : '支出' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="变动金额" width="110" align="center">
            <template #default="{ row }">
              <span :class="row.changeAmount >= 0 ? 'amt-up' : 'amt-down'">
                {{ row.changeAmount >= 0 ? '+' : '' }}{{ row.changeAmount }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="balanceAfter" label="余额" width="100" align="center" />
          <el-table-column label="模块" width="120" align="center">
            <template #default="{ row }">{{ row.module ? moduleName(row.module) : '-' }}</template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <div class="log-actions">
                <el-button
                  v-if="row.refTaskId"
                  link
                  type="primary"
                  size="small"
                  @click="goTask(row.refTaskId)"
                >
                  查看任务
                </el-button>
                <el-button
                  v-if="row.orderId"
                  link
                  type="primary"
                  size="small"
                  @click="goOrder(row.orderId)"
                >
                  查看订单
                </el-button>
                <span v-if="!row.refTaskId && !row.orderId" class="log-muted">-</span>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination">
          <el-pagination
            v-model:current-page="logQuery.current"
            v-model:page-size="logQuery.size"
            background
            layout="prev, pager, next"
            :total="logTotal"
            @current-change="onLogPageChange"
          />
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.center-page {
  width: 100%;
  box-sizing: border-box;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.center-page .page-inner {
  max-width: 1180px;
  margin: 0 auto;
}

.stat-cards {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
  margin-bottom: 20px;
}

.stat-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 22px 24px;
  box-shadow: var(--ds-shadow);
}

.stat-card.balance {
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  color: #fff;
  border: none;
}

.stat-label {
  font-size: 13px;
  opacity: 0.9;
  margin-bottom: 8px;
}

.balance .stat-label {
  opacity: 0.9;
}

.stat-value {
  font-family: var(--ds-font-display);
  font-size: 32px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.stat-value.warn {
  color: #f59e0b;
}

.stat-sub {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 4px;
}

.balance .stat-sub {
  color: rgba(255, 255, 255, 0.8);
}

.stat-btn {
  margin-top: 12px;
}

.row {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 18px;
  margin-bottom: 20px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-family: var(--ds-font-display);
  font-weight: 700;
}

.card-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--ds-text-tertiary);
}

.pie-chart {
  height: 320px;
}

.usage-detail-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
  padding: 10px 12px;
  background: var(--ds-bg-page, #f5f7fa);
  border-radius: 6px;
  font-size: 12px;
}

.usage-detail-tip {
  color: var(--ds-text-secondary);
}

.usage-detail-list {
  margin-top: 12px;
  border-top: 1px dashed var(--ds-border);
  padding-top: 12px;
}

.detail-group {
  margin-bottom: 14px;
}

.detail-group:last-child {
  margin-bottom: 0;
}

.detail-group-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.detail-group-total {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-weight: 400;
}

.detail-items {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 6px 12px;
}

.detail-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 10px;
  background: var(--ds-bg-page, #f5f7fa);
  border-radius: 4px;
  font-size: 12px;
}

.detail-item-name {
  color: var(--ds-text-secondary);
}

.detail-item-value {
  color: var(--ds-text);
  font-weight: 600;
}

.detail-empty {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  padding: 6px 0;
}

.member-info {
  padding: 4px 0;
}

.member-level {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}

.expired-tip {
  color: #f5576c;
  font-size: 12px;
  font-weight: 600;
}

.member-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px dashed var(--ds-border);
  font-size: 13px;
}

.member-label {
  color: var(--ds-text-tertiary);
}

.member-value {
  color: var(--ds-text);
  font-weight: 600;
}

.member-features {
  margin: 14px 0;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.feature-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ds-text-secondary);
}

.upgrade-btn {
  width: 100%;
}

.bill-card {
  margin-bottom: 20px;
}

.bill-bar {
  display: flex;
  gap: 12px;
  align-items: center;
}

.filter-bar {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.amt-up {
  color: #10b981;
  font-weight: 600;
}

.amt-down {
  color: #f5576c;
  font-weight: 600;
}

.pagination {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.log-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.log-muted {
  color: var(--ds-text-tertiary);
}

@media (max-width: 920px) {
  .stat-cards {
    grid-template-columns: 1fr;
  }
  .row {
    grid-template-columns: 1fr;
  }
}
</style>
