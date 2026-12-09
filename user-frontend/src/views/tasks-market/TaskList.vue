<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import SkeletonCard from '../../components/SkeletonCard.vue'
import { getTaskMarketList, acceptTaskMarketTask, getTaskMarketDetail } from '../../api/taskMarket'

const router = useRouter()

const platformOptions = [
  { value: '', label: '全部平台' },
  { value: 'douyin', label: '抖音' },
  { value: 'xiaohongshu', label: '小红书' },
  { value: 'wechat', label: '微信视频号' },
  { value: 'wechat_mp', label: '公众号' },
  { value: 'bilibili', label: '哔哩哔哩' },
  { value: 'kuaishou', label: '快手' },
  { value: 'weibo', label: '微博' }
]

const settlementOptions = [
  { value: '', label: '全部结算类型' },
  { value: 'CPS', label: 'CPS 按销售分成' },
  { value: 'CPE', label: 'CPE 按互动量' },
  { value: 'CPM', label: 'CPM 按曝光量' }
]

const statusMap = {
  open: { text: '可接取', type: 'success' },
  in_progress: { text: '进行中', type: 'warning' },
  completed: { text: '已完成', type: 'info' },
  cancelled: { text: '已取消', type: 'danger' }
}

const settlementTagType = {
  CPS: 'danger',
  CPE: 'warning',
  CPM: 'primary'
}

// 结算类型中文说明，避免只显示英文缩写
const SETTLEMENT_LABELS = {
  CPS: 'CPS 按成交单数',
  CPE: 'CPE 按互动量',
  CPM: 'CPM 按千次曝光'
}

function settlementLabel(code) {
  return SETTLEMENT_LABELS[code] || code || '-'
}

const loading = ref(false)
// 接口错误与空数据分开提示
const loadError = ref('')
const list = ref([])
const total = ref(0)

const query = reactive({
  platform: '',
  settlementType: '',
  keyword: '',
  page: 1,
  size: 10
})

const acceptingId = ref(null)
const acceptedTip = ref(false)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

async function fetchList() {
  loading.value = true
  loadError.value = ''
  try {
    const params = {
      page: query.page,
      size: query.size
    }
    if (query.platform) params.platform = query.platform
    if (query.settlementType) params.settlementType = query.settlementType
    if (query.keyword) params.keyword = query.keyword
    const res = await getTaskMarketList(params)
    list.value = (res && res.records) || []
    total.value = (res && res.total) || 0
  } catch (e) {
    list.value = []
    total.value = 0
    loadError.value = e?.message || '任务列表加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function onPageChange({ page, size }) {
  query.page = page
  query.size = size
  fetchList()
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ').slice(0, 16)
}

function platformLabel(code) {
  const o = platformOptions.find((p) => p.value === code)
  return o ? o.label : code || '-'
}

function canAccept(item) {
  return item.status === 'open' && item.remainingSlots > 0
}

async function onAccept(item) {
  try {
    await ElMessageBox.confirm(
      `确认接取任务「${item.title}」？\n单价：¥${item.pricePerUnit} / ${settlementLabel(item.settlementType)}`,
      '接取确认',
      { confirmButtonText: '确认接取', cancelButtonText: '取消', type: 'info' }
    )
  } catch (e) {
    return
  }
  acceptingId.value = item.id
  try {
    await acceptTaskMarketTask(item.id)
    ElMessage.success('接取成功，请尽快发布内容并提交链接')
    acceptedTip.value = true
    fetchList()
  } catch (e) {
    /* ignore */
  } finally {
    acceptingId.value = null
  }
}

async function viewDetail(item) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = item
  try {
    const res = await getTaskMarketDetail(item.id)
    if (res) detail.value = res
  } catch (e) {
    /* 详情失败时保留列表数据 */
  } finally {
    detailLoading.value = false
  }
}

function goAccepted() {
  router.push('/tasks-market/accepted')
}

function goCreate() {
  router.push('/tasks-market/create')
}

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="task-list-page">
    <div class="page-inner">
      <!-- 页头 -->
      <div class="page-header">
        <div class="header-row">
          <div>
            <h1 class="page-title">任务市场</h1>
            <p class="page-subtitle">
              接单赚积分，按效果结算；收益按 1 元 = 1 积分发放到积分账户
            </p>
          </div>
          <el-button type="primary" @click="goCreate">发布任务</el-button>
        </div>
      </div>

      <el-alert
        v-if="acceptedTip"
        class="accepted-tip"
        type="success"
        :closable="true"
        show-icon
        title="任务已接取，发布内容后请回到「我接取的任务」提交链接"
        @close="acceptedTip = false"
      >
        <template #default>
          <el-button link type="primary" size="small" @click="goAccepted"
            >去提交内容</el-button
          >
        </template>
      </el-alert>

      <!-- 筛选区 -->
      <div class="filter-bar">
        <el-select v-model="query.platform" placeholder="平台" clearable class="filter-item">
          <el-option
            v-for="o in platformOptions"
            :key="o.value"
            :value="o.value"
            :label="o.label"
          />
        </el-select>
        <el-select
          v-model="query.settlementType"
          placeholder="结算类型"
          clearable
          class="filter-item"
        >
          <el-option
            v-for="o in settlementOptions"
            :key="o.value"
            :value="o.value"
            :label="o.label"
          />
        </el-select>
        <el-input
          v-model="query.keyword"
          placeholder="搜索任务标题或描述"
          clearable
          class="filter-search"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        />
        <el-button type="primary" @click="handleSearch">查询</el-button>
      </div>

      <!-- 任务卡片网格 -->
      <div class="task-grid">
        <div v-if="loading" class="skeleton-grid">
          <SkeletonCard v-for="i in 6" :key="i" :rows="3" />
        </div>
        <template v-else>
          <el-alert
            v-if="loadError"
            class="load-error"
            type="error"
            :closable="false"
            show-icon
            :title="loadError"
          >
            <template #default>
              <el-button link type="primary" size="small" @click="fetchList">重新加载</el-button>
            </template>
          </el-alert>
          <div v-else-if="list.length === 0" class="empty-state">
            <div class="empty-illustration">📭</div>
            <p class="empty-title">暂无任务</p>
            <p class="empty-desc">换个筛选条件，或来发布一个新任务吧</p>
          </div>

          <el-row v-if="!loadError && list.length" :gutter="18">
          <el-col v-for="item in list" :key="item.id" :xs="24" :sm="24" :md="12" :lg="12" :xl="8">
            <el-card shadow="hover" class="task-card">
              <div class="card-head">
                <div class="card-title">{{ item.title }}</div>
                <el-tag
                  :type="(statusMap[item.status] || {}).type || 'info'"
                  size="small"
                  effect="dark"
                >
                  {{ (statusMap[item.status] || {}).text || item.status }}
                </el-tag>
              </div>
              <div class="card-desc">{{ item.description || '暂无描述' }}</div>
              <div class="card-tags">
                <el-tag size="small" type="info">{{ platformLabel(item.platform) }}</el-tag>
                <el-tag size="small" :type="settlementTagType[item.settlementType] || 'info'">
                  {{ settlementLabel(item.settlementType) }}
                </el-tag>
              </div>
              <div class="card-meta">
                <div class="meta-item">
                  <span class="meta-label">单价</span>
                  <span class="meta-value">¥{{ item.pricePerUnit }}</span>
                </div>
                <div class="meta-item">
                  <span class="meta-label">总预算</span>
                  <span class="meta-value">¥{{ item.totalBudget }}</span>
                </div>
                <div class="meta-item">
                  <span class="meta-label">剩余名额</span>
                  <span class="meta-value strong" :class="{ disabled: item.remainingSlots <= 0 }">
                    {{ item.remainingSlots }} / {{ item.totalSlots }}
                  </span>
                </div>
              </div>
              <div class="card-footer">
                <span class="deadline">截止：{{ formatTime(item.deadline) }}</span>
                <div class="footer-actions">
                  <el-button link type="primary" size="small" @click="viewDetail(item)"
                    >详情</el-button
                  >
                  <el-button
                    type="primary"
                    size="small"
                    :loading="acceptingId === item.id"
                    :disabled="!canAccept(item)"
                    @click="onAccept(item)"
                  >
                    接取
                  </el-button>
                </div>
              </div>
            </el-card>
          </el-col>
        </el-row>
        </template>
      </div>

      <!-- 分页 -->
      <PaginationBar
        v-model:page="query.page"
        v-model:size="query.size"
        :total="total"
        @change="onPageChange"
      />

      <!-- 任务详情 -->
      <el-dialog v-model="detailVisible" title="任务详情" width="min(600px, 94vw)">
        <div v-loading="detailLoading">
          <template v-if="detail">
            <div class="detail-title">{{ detail.title }}</div>
            <div class="detail-desc">{{ detail.description || '暂无描述' }}</div>
            <div class="detail-grid">
              <div class="detail-item"><span class="dl">平台</span><span>{{ platformLabel(detail.platform) }}</span></div>
              <div class="detail-item"><span class="dl">结算类型</span><span>{{ settlementLabel(detail.settlementType) }}</span></div>
              <div class="detail-item"><span class="dl">单价</span><span>¥{{ detail.pricePerUnit }}</span></div>
              <div class="detail-item"><span class="dl">总预算</span><span>¥{{ detail.totalBudget }}</span></div>
              <div class="detail-item"><span class="dl">总名额</span><span>{{ detail.totalSlots }}</span></div>
              <div class="detail-item"><span class="dl">剩余名额</span><span>{{ detail.remainingSlots }}</span></div>
              <div class="detail-item"><span class="dl">每人限接</span><span>{{ detail.maxPerUser }}</span></div>
              <div class="detail-item">
                <span class="dl">粉丝限制</span>
                <span>
                  <template v-if="detail.fanLimitMin != null || detail.fanLimitMax != null">
                    {{ detail.fanLimitMin ?? 0 }} ~ {{ detail.fanLimitMax ?? '不限' }}
                  </template>
                  <template v-else>不限</template>
                </span>
              </div>
              <div class="detail-item"><span class="dl">截止日期</span><span>{{ formatTime(detail.deadline) }}</span></div>
              <div class="detail-item">
                <span class="dl">状态</span>
                <el-tag :type="(statusMap[detail.status] || {}).type || 'info'" size="small">
                  {{ (statusMap[detail.status] || {}).text || detail.status }}
                </el-tag>
              </div>
            </div>
          </template>
        </div>
        <template #footer>
          <el-button @click="detailVisible = false">关闭</el-button>
          <el-button
            v-if="detail && canAccept(detail)"
            type="primary"
            @click="detailVisible = false; onAccept(detail)"
            >立即接取</el-button
          >
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.task-list-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .task-list-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .task-list-page {
    padding: 20px 16px 48px;
  }
}
.page-inner {
  max-width: 1240px;
  margin: 0 auto;
}
.page-header {
  margin-bottom: 20px;
}
.header-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}
.page-title {
  font-size: 26px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin: 0 0 8px;
}
.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0;
}
.filter-bar {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 20px;
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 12px;
  padding: 14px 16px;
}
.filter-item {
  width: 170px;
}
.filter-search {
  flex: 1;
  min-width: 220px;
}
.task-grid {
  min-height: 240px;
}
/* 加载态骨架卡片网格 */
.skeleton-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 18px;
}
.empty-state {
  text-align: center;
  padding: 70px 24px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.empty-illustration {
  font-size: 56px;
  margin-bottom: 12px;
}
.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0 0 6px;
}
.empty-desc {
  font-size: 13px;
  margin: 0;
}
.task-card {
  margin-bottom: 18px;
  border-radius: 14px;
  border: 1px solid var(--ds-border, #e5e7eb);
  transition: all 0.22s;
}
.task-card:hover {
  border-color: var(--ds-primary, #4d6bfe);
  transform: translateY(-2px);
  box-shadow: 0 12px 28px -14px rgba(77, 107, 254, 0.5);
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 10px;
}
.card-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  line-height: 1.4;
  flex: 1;
}
.card-desc {
  font-size: 13px;
  line-height: 1.6;
  color: var(--ds-text-secondary, #6b7280);
  margin-bottom: 10px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 42px;
}
.card-tags {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.card-meta {
  display: flex;
  gap: 20px;
  padding: 12px 0;
  border-top: 1px dashed var(--ds-border, #f0f0f0);
  border-bottom: 1px dashed var(--ds-border, #f0f0f0);
  font-size: 13px;
}
.meta-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.meta-label {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.meta-value {
  font-weight: 600;
  color: var(--ds-text, #1f2937);
}
.meta-value.strong {
  color: var(--ds-primary, #4d6bfe);
}
.meta-value.disabled {
  color: var(--ds-text-tertiary, #9ca3af);
}
.card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 12px;
}
.deadline {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.accepted-tip {
  margin-bottom: 16px;
}
.load-error {
  margin-bottom: 16px;
}
.footer-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.detail-title {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin-bottom: 8px;
}
.detail-desc {
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  margin-bottom: 16px;
  line-height: 1.6;
  white-space: pre-wrap;
}
.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 16px;
  font-size: 13px;
}
.detail-item {
  display: flex;
  gap: 8px;
}
.dl {
  flex: 0 0 70px;
  color: var(--ds-text-tertiary, #9ca3af);
}
</style>
