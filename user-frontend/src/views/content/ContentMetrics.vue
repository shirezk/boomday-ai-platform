<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'
import { getContentMetricDashboard, importContentMetrics, getBestPublishHours, syncContentMetrics } from '../../api/contentMetric'
import { downloadBlob, safeFileName } from '../../utils/download'

const loading = ref(false)
const syncing = ref(false)
const importing = ref(false)
const dashboard = ref(null)
const selectedFile = ref(null)
const uploadRef = ref(null)
const bestHours = ref([])

const filters = reactive({
  range: [],
  platform: ''
})

const platformOptions = [
  { code: '', name: '全部平台' },
  { code: 'douyin', name: '抖音' },
  { code: 'rednote', name: '小红书' },
  { code: 'bilibili', name: 'B站' },
  { code: 'wechat_mp', name: '公众号' },
  { code: 'wechat_video', name: '视频号' },
  { code: 'kuaishou', name: '快手' },
  { code: 'tiktok', name: 'TikTok' },
  { code: 'youtube', name: 'YouTube' }
]

const totals = computed(() => dashboard.value?.totals || {})

const cards = computed(() => [
  { label: '已发布', value: formatInt(totals.value.publishCount), suffix: '条' },
  { label: '已回收', value: formatInt(dashboard.value?.recycledCount), suffix: '条' },
  { label: '曝光量', value: formatInt(totals.value.impressions), suffix: '' },
  { label: '互动量', value: formatInt(totals.value.engagement), suffix: '' },
  { label: '点击量', value: formatInt(totals.value.clicks), suffix: '' },
  { label: '转化数', value: formatInt(totals.value.conversions), suffix: '' },
  { label: '花费', value: formatMoney(totals.value.spend), suffix: '元' },
  { label: '收入', value: formatMoney(totals.value.revenue), suffix: '元' },
  { label: 'ROI', value: totals.value.roi == null ? '-' : totals.value.roi, suffix: '' }
])

const formatInt = (value) => (value == null ? 0 : Number(value).toLocaleString())
const formatMoney = (value) => (value == null ? '0.00' : Number(value).toFixed(2))
const platformName = (code) =>
  platformOptions.find((p) => p.code === code)?.name || code || '未知'
const formatTime = (value) => {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 16)
}
const lastSyncedAt = computed(() => dashboard.value?.lastSyncedAt || '')

// 手动触发后端指标同步，完成后刷新看板
const handleSync = async () => {
  syncing.value = true
  try {
    const result = await syncContentMetrics()
    ElMessage.success(`同步完成，更新 ${result?.synced ?? 0} 条指标`)
    await fetchDashboard()
  } catch (e) {
    /* 错误由拦截器提示 */
  } finally {
    syncing.value = false
  }
}

const fetchDashboard = async () => {
  loading.value = true
  try {
    const params = {}
    if (Array.isArray(filters.range) && filters.range.length === 2) {
      params.startDate = filters.range[0]
      params.endDate = filters.range[1]
    }
    if (filters.platform) {
      params.platform = filters.platform
    }
    dashboard.value = await getContentMetricDashboard(params)
  } catch (e) {
    dashboard.value = null
  } finally {
    loading.value = false
  }
}

const onFileChange = (uploadFile) => {
  selectedFile.value = uploadFile.raw || null
}

const onFileRemove = () => {
  selectedFile.value = null
}

const handleImport = async () => {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择 CSV 文件')
    return
  }
  importing.value = true
  try {
    const result = await importContentMetrics(selectedFile.value)
    if (result.failed > 0) {
      ElMessage.warning(`导入完成：成功 ${result.imported} 行，失败 ${result.failed} 行`)
    } else {
      ElMessage.success(`导入完成：共 ${result.imported} 行`)
    }
    if (result.errors && result.errors.length) {
      ElMessage.warning(result.errors.slice(0, 3).join('；'))
    }
    selectedFile.value = null
    if (uploadRef.value) uploadRef.value.clearFiles()
    await fetchDashboard()
  } catch (e) {
    // 错误由拦截器提示
  } finally {
    importing.value = false
  }
}

onMounted(fetchDashboard)

const fetchBestHours = async () => {
  try {
    bestHours.value = (await getBestPublishHours(30)) || []
  } catch (e) {
    bestHours.value = []
  }
}

onMounted(fetchBestHours)

/* ---------- 看板导出 ---------- */
const csvCell = (value) => {
  const text = value == null ? '' : String(value)
  return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
}

const todayStamp = () => {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}`
}

// 导出当前筛选下的看板数据，方便运营在 Excel 中二次分析
const handleExport = () => {
  const data = dashboard.value
  if (!data) {
    ElMessage.warning('暂无数据可导出')
    return
  }
  const rows = []
  rows.push(['总览'])
  rows.push(['指标', '数值'])
  cards.value.forEach((c) => rows.push([c.label, `${c.value}${c.suffix || ''}`]))
  rows.push([])

  rows.push(['内容明细'])
  rows.push(['标题', '平台', '发布时间', '阅读', '互动', '原帖'])
  ;(data.byContent || []).forEach((row) =>
    rows.push([
      row.title || '未命名内容',
      platformName(row.platform),
      formatTime(row.publishedAt),
      row.impressions || 0,
      row.engagement || 0,
      row.postUrl || ''
    ])
  )
  rows.push([])

  rows.push(['按日期'])
  rows.push(['日期', '回收内容数', '曝光', '点赞', '评论', '分享', '点击', '转化', 'ROI'])
  ;(data.byDate || []).forEach((row) =>
    rows.push([
      row.key,
      row.publishCount,
      row.impressions,
      row.likes,
      row.comments,
      row.shares,
      row.clicks,
      row.conversions,
      row.roi == null ? '' : row.roi
    ])
  )
  rows.push([])

  rows.push(['按平台'])
  rows.push(['平台', '回收内容数', '曝光', '互动', '点击', '转化', 'ROI'])
  ;(data.byPlatform || []).forEach((row) =>
    rows.push([
      row.key === 'unknown' ? row.label || '未关联' : platformName(row.key),
      row.publishCount,
      row.impressions,
      row.engagement,
      row.clicks,
      row.conversions,
      row.roi == null ? '' : row.roi
    ])
  )
  rows.push([])

  rows.push(['按模板'])
  rows.push(['模板ID', '内容数', '曝光', '互动', '转化'])
  ;(data.byTemplate || []).forEach((row) =>
    rows.push([row.label, row.publishCount, row.impressions, row.engagement, row.conversions])
  )
  rows.push([])

  rows.push(['按品牌'])
  rows.push(['品牌ID', '内容数', '曝光', '互动', '转化'])
  ;(data.byBrand || []).forEach((row) =>
    rows.push([row.label, row.publishCount, row.impressions, row.engagement, row.conversions])
  )

  const csv = rows.map((row) => row.map(csvCell).join(',')).join('\n')
  downloadBlob(
    new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8;' }),
    safeFileName(`内容效果-${todayStamp()}`, '内容效果') + '.csv'
  )
}
</script>

<template>
  <div class="content-metrics">
    <div class="page-header">
      <div>
        <h1 class="page-title">内容效果</h1>
        <p class="page-desc">导入平台数据，按平台 / 模板 / 品牌查看曝光、互动、转化与 ROI</p>
      </div>
      <div class="header-actions">
        <span class="sync-tip">上次同步：{{ lastSyncedAt ? formatTime(lastSyncedAt) : '暂无同步记录' }}</span>
        <el-button :loading="syncing" @click="handleSync">手动同步</el-button>
        <el-button :disabled="!dashboard" @click="handleExport">导出看板 CSV</el-button>
        <el-button type="primary" :loading="loading" @click="fetchDashboard">刷新</el-button>
      </div>
    </div>

    <!-- 导入 -->
    <div class="panel">
      <div class="panel-head">
        <h3 class="panel-title">导入效果数据</h3>
        <span class="panel-hint">
          CSV 表头需包含 metric_date 与 post_id（或 post_url），可选 impressions / likes / comments
          / shares / clicks / conversions / spend / revenue
        </span>
      </div>
      <div class="import-row">
        <el-upload
          ref="uploadRef"
          class="upload-box"
          drag
          accept=".csv"
          :auto-upload="false"
          :limit="1"
          :on-change="onFileChange"
          :on-remove="onFileRemove"
        >
          <el-icon class="upload-icon"><UploadFilled /></el-icon>
          <div class="upload-text">拖拽 CSV 到此处，或点击选择文件</div>
        </el-upload>
        <el-button type="primary" :loading="importing" @click="handleImport">开始导入</el-button>
      </div>
    </div>

    <!-- 筛选 -->
    <div class="panel filter-panel">
      <el-date-picker
        v-model="filters.range"
        type="daterange"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        style="width: 280px"
        @change="fetchDashboard"
      />
      <el-select v-model="filters.platform" style="width: 160px" @change="fetchDashboard">
        <el-option v-for="p in platformOptions" :key="p.code" :label="p.name" :value="p.code" />
      </el-select>
    </div>

    <!-- A11 最佳发布时间 -->
    <div v-if="bestHours.length" class="panel">
      <div class="panel-head">
        <h3 class="panel-title">最佳发布时间建议</h3>
        <span class="panel-hint">按近 30 天小时效果加权排序（曝光×0.1 + 点击×2 + 转化×5）</span>
      </div>
      <div class="best-hours">
        <div v-for="(item, idx) in bestHours.slice(0, 6)" :key="item.hour" class="hour-chip">
          <span class="hour-rank">#{{ idx + 1 }}</span>
          <span class="hour-value">{{ item.hour }}:00</span>
          <span class="hour-score">得分 {{ Number(item.score).toFixed(1) }}</span>
        </div>
      </div>
    </div>

    <!-- 指标卡 -->
    <div v-loading="loading" class="stat-grid">
      <div v-for="card in cards" :key="card.label" class="stat-card">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value">
          {{ card.value }}<span v-if="card.suffix" class="stat-suffix">{{ card.suffix }}</span>
        </div>
      </div>
    </div>

    <!-- 内容级明细 -->
    <div class="panel">
      <div class="panel-head">
        <h3 class="panel-title">内容明细</h3>
        <span class="panel-hint">逐条展示已回收指标的发布记录，可点击「原帖」查看平台作品</span>
      </div>
      <el-table
        :data="dashboard?.byContent || []"
        border
        stripe
        size="small"
        empty-text="暂无内容级数据，发布后等待指标回收或导入 CSV"
      >
        <el-table-column label="标题" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.title || '未命名内容' }}</template>
        </el-table-column>
        <el-table-column label="平台" width="110">
          <template #default="{ row }">{{ platformName(row.platform) }}</template>
        </el-table-column>
        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">{{ formatTime(row.publishedAt) }}</template>
        </el-table-column>
        <el-table-column prop="impressions" label="阅读" width="100" />
        <el-table-column prop="engagement" label="互动" width="100" />
        <el-table-column label="原帖" width="90" align="center">
          <template #default="{ row }">
            <a
              v-if="row.postUrl"
              :href="row.postUrl"
              target="_blank"
              rel="noopener"
              class="post-link"
              >查看</a
            >
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 明细 -->
    <div class="panel">
      <h3 class="panel-title">按日期</h3>
      <el-table :data="dashboard?.byDate || []" border stripe size="small" empty-text="暂无数据">
        <el-table-column prop="key" label="日期" width="130" />
        <el-table-column prop="publishCount" label="回收内容数" width="110" />
        <el-table-column prop="impressions" label="曝光" min-width="100" />
        <el-table-column prop="likes" label="点赞" width="90" />
        <el-table-column prop="comments" label="评论" width="90" />
        <el-table-column prop="shares" label="分享" width="90" />
        <el-table-column prop="clicks" label="点击" width="90" />
        <el-table-column prop="conversions" label="转化" width="90" />
        <el-table-column label="ROI" width="90">
          <template #default="{ row }">{{ row.roi == null ? '-' : row.roi }}</template>
        </el-table-column>
      </el-table>
    </div>

    <div class="panel">
      <h3 class="panel-title">按平台</h3>
      <el-table
        :data="dashboard?.byPlatform || []"
        border
        stripe
        size="small"
        empty-text="暂无数据"
      >
        <el-table-column label="平台" min-width="120">
          <template #default="{ row }">
            {{ row.key === 'unknown' ? row.label || '未关联' : platformName(row.key) }}
          </template>
        </el-table-column>
        <el-table-column prop="publishCount" label="回收内容数" width="110" />
        <el-table-column prop="impressions" label="曝光" min-width="100" />
        <el-table-column prop="engagement" label="互动" min-width="100" />
        <el-table-column prop="clicks" label="点击" width="90" />
        <el-table-column prop="conversions" label="转化" width="90" />
        <el-table-column label="ROI" width="90">
          <template #default="{ row }">{{ row.roi == null ? '-' : row.roi }}</template>
        </el-table-column>
      </el-table>
    </div>

    <div class="split-panels">
      <div class="panel">
        <h3 class="panel-title">按模板</h3>
        <el-table
          :data="dashboard?.byTemplate || []"
          border
          stripe
          size="small"
          empty-text="暂无数据"
        >
          <el-table-column prop="label" label="模板ID" min-width="100" />
          <el-table-column prop="publishCount" label="内容数" width="90" />
          <el-table-column prop="impressions" label="曝光" min-width="100" />
          <el-table-column prop="engagement" label="互动" min-width="100" />
          <el-table-column prop="conversions" label="转化" width="90" />
        </el-table>
      </div>
      <div class="panel">
        <h3 class="panel-title">按品牌</h3>
        <el-table :data="dashboard?.byBrand || []" border stripe size="small" empty-text="暂无数据">
          <el-table-column prop="label" label="品牌ID" min-width="100" />
          <el-table-column prop="publishCount" label="内容数" width="90" />
          <el-table-column prop="impressions" label="曝光" min-width="100" />
          <el-table-column prop="engagement" label="互动" min-width="100" />
          <el-table-column prop="conversions" label="转化" width="90" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.content-metrics {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .content-metrics {
    padding: 24px 24px 60px;
  }
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 24px;
}

.page-title {
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  letter-spacing: -0.02em;
  margin: 0 0 8px;
}

.page-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary, #9a9483);
  margin: 0;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.sync-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
}

.panel {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 14px;
  padding: 18px 20px;
  margin-bottom: 16px;
  box-shadow: var(--ds-shadow, 0 1px 2px rgba(26, 24, 20, 0.04));
}

/* A11 最佳发布时间 */
.best-hours {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.hour-chip {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 16px;
  border-radius: 10px;
  background: var(--ds-bg-page, #f6f3ee);
  border: 1px solid var(--ds-border, #ebe5d6);
}

.hour-rank {
  font-size: 12px;
  color: var(--ds-text-secondary, #909399);
}

.hour-value {
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-primary, #c8a063);
}

.hour-score {
  font-size: 12px;
  color: var(--ds-text-secondary, #909399);
}

.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}

.panel-title {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
}

.panel-head .panel-title {
  margin: 0;
}

.panel-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
}

.import-row {
  display: flex;
  align-items: center;
  gap: 16px;
}

.upload-box {
  flex: 1;
}

.upload-box :deep(.el-upload-dragger) {
  padding: 18px;
  border-radius: 12px;
}

.upload-icon {
  font-size: 26px;
  color: var(--ds-primary, #d4a857);
}

.upload-text {
  margin-top: 6px;
  font-size: 13px;
  color: var(--ds-text-tertiary, #9a9483);
}

.filter-panel {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 14px;
  padding: 16px 18px;
  box-shadow: var(--ds-shadow, 0 1px 2px rgba(26, 24, 20, 0.04));
}

.stat-label {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
  margin-bottom: 6px;
}

.stat-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  font-variant-numeric: tabular-nums;
}

.stat-suffix {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-text-tertiary, #9a9483);
  margin-left: 4px;
}

.post-link {
  color: var(--ds-primary-dark, #b89042);
  text-decoration: none;
}

.post-link:hover {
  text-decoration: underline;
}

.muted {
  color: var(--ds-text-tertiary, #9a9483);
}

.split-panels {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

@media (max-width: 960px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .split-panels {
    grid-template-columns: 1fr;
  }
  .import-row {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
