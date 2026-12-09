<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  getMarketTemplates,
  getMarketCategories,
  getMarketTemplateDetail,
  useMarketTemplate,
  rateMarketTemplate,
  getTemplateEffectRanking
} from '../../api/market'
import { encodePrefill } from '../../utils/prefill'
import SkeletonCard from '../../components/SkeletonCard.vue'

const router = useRouter()

// 排序选项
const sortOptions = [
  { value: 'popular', label: '热门优先' },
  { value: 'rating', label: '评分优先' },
  { value: 'latest', label: '最新发布' }
]

const loading = ref(false)
const list = ref([])
const total = ref(0)
const categories = ref([])
const ranking = ref([])

const query = reactive({
  page: 1,
  size: 12,
  category: '',
  keyword: '',
  sort: 'popular'
})

// 当前选中的分类对象
const activeCategory = computed(() => {
  if (!query.category) return { name: '全部', icon: '🏷️' }
  return (
    categories.value.find((c) => c.name === query.category) || {
      name: query.category,
      icon: '📦'
    }
  )
})

// 详情弹窗
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const rateValue = ref(0)
const rateSubmitting = ref(false)

async function fetchCategories() {
  try {
    const res = await getMarketCategories()
    categories.value = res || []
  } catch (e) {
    categories.value = []
  }
}

async function fetchList() {
  loading.value = true
  try {
    const params = {
      page: query.page,
      size: query.size,
      sort: query.sort
    }
    if (query.category) params.category = query.category
    if (query.keyword) params.keyword = query.keyword
    const res = await getMarketTemplates(params)
    list.value = res.records || []
    total.value = res.total || 0
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function selectCategory(name) {
  query.category = name
  query.page = 1
  fetchList()
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function handleSortChange() {
  query.page = 1
  fetchList()
}

function handlePageChange(p) {
  query.page = p
  fetchList()
}

function handleSizeChange(s) {
  query.size = s
  query.page = 1
  fetchList()
}

// 解析标签为数组
function parseTags(tags) {
  if (!tags) return []
  return String(tags)
    .split(/[,，]/)
    .map((s) => s.trim())
    .filter(Boolean)
}

// 解析预填参数 JSON 字符串
function parseConfig(config) {
  if (!config) return null
  if (typeof config === 'object') return config
  try {
    return JSON.parse(config)
  } catch (e) {
    return null
  }
}

// 打开详情弹窗
async function openDetail(item) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  rateValue.value = 0
  try {
    const res = await getMarketTemplateDetail(item.id)
    detail.value = res
    // 详情中预填参数
    if (res && res.templateConfig) {
      detail.value._parsedConfig = parseConfig(res.templateConfig)
    }
  } catch (e) {
    detail.value = item
    detail.value._parsedConfig = parseConfig(item.templateConfig)
  } finally {
    detailLoading.value = false
  }
}

// 从效果榜打开模板详情（榜单只带模板 ID 与名称）
function openRankingDetail(item) {
  if (!item || !item.templateId) return
  openDetail({ id: item.templateId, name: item.templateName })
}

// 一键使用模板
async function useTemplate(item) {
  try {
    const res = await useMarketTemplate(item.id)
    ElMessage.success({
      message: `已应用模板「${item.name}」的预填参数`,
      duration: 2400,
      grouping: true,
      customClass: 'template-applied-toast'
    })
    const config = parseConfig(res.templateConfig)
    // 根据 module 跳转到对应生成页
    const module = config && config.module ? config.module : 'generate'
    const params = config && config.params ? config.params : {}
    // 保存模板信息，供顶部提示条与旧版页面兼容使用
    try {
      sessionStorage.setItem(
        'market_template_prefill',
        JSON.stringify({ id: item.id, name: item.name, params })
      )
    } catch (e) {}
    const routeMap = {
      generate: '/generate',
      chatbot: '/chatbot/chat',
      data: '/data/query',
      audit: '/audit/text',
      voice: '/voice/tts',
      translate: '/translate/text'
    }
    // 模板可直接声明目标页面，未声明时按模块兜底
    const path = (config && config.path) || routeMap[module] || '/generate'
    // 统一预填契约：URL 安全 base64 携带参数，目标页读取后写入表单
    const prefill = encodePrefill({
      id: item.id,
      name: item.name,
      module,
      source: 'market',
      params
    })
    router.push({ path, query: { prefill, template: item.id } })
  } catch (e) {
    // ignore
  }
}

// 提交评分
async function submitRate() {
  if (!detail.value) return
  if (!rateValue.value || rateValue.value <= 0) {
    ElMessage.warning('请先选择评分')
    return
  }
  rateSubmitting.value = true
  try {
    await rateMarketTemplate(detail.value.id, rateValue.value)
    ElMessage.success('评分成功，感谢您的反馈')
    fetchList()
    // 评分会影响效果榜排序与均值，同步刷新
    fetchRanking()
  } catch (e) {
    // ignore
  } finally {
    rateSubmitting.value = false
  }
}

async function fetchRanking() {
  try {
    ranking.value = (await getTemplateEffectRanking(5)) || []
  } catch (e) {
    ranking.value = []
  }
}

onMounted(() => {
  fetchCategories()
  fetchRanking()
  fetchList()
})
</script>

<template>
  <div class="market-page">
    <div class="page-inner">
      <!-- 页头 -->
      <div class="page-header">
        <h1 class="page-title">应用市场</h1>
        <p class="page-subtitle">精选模板，一键复用，让创作更高效</p>
      </div>

      <!-- 搜索与排序栏 -->
      <div class="toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="搜索模板名称、描述或标签"
          clearable
          class="search-input"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix>
            <span class="search-icon">🔍</span>
          </template>
        </el-input>
        <el-select v-model="query.sort" class="sort-select" @change="handleSortChange">
          <el-option v-for="o in sortOptions" :key="o.value" :value="o.value" :label="o.label" />
        </el-select>
      </div>

      <!-- 模板效果榜 -->
      <div v-if="ranking.length" class="ranking-panel">
        <div class="ranking-head">
          <span class="ranking-title">🏆 模板效果榜</span>
          <span class="ranking-sub">按真实内容的转化与曝光排序</span>
        </div>
        <div class="ranking-list">
          <div
            v-for="(item, index) in ranking"
            :key="item.templateId"
            class="ranking-item"
            @click="openRankingDetail(item)"
          >
            <span class="ranking-index">#{{ index + 1 }}</span>
            <span class="ranking-name">{{ item.templateName }}</span>
            <span class="ranking-metric">转化 {{ item.conversions || 0 }}</span>
            <span class="ranking-metric">曝光 {{ item.impressions || 0 }}</span>
          </div>
        </div>
      </div>

      <div class="market-body">
        <!-- 左侧分类筛选 -->
        <aside class="category-sidebar">
          <div class="sidebar-title">分类筛选</div>
          <ul class="category-list">
            <li
              class="category-item"
              :class="{ active: !query.category }"
              @click="selectCategory('')"
            >
              <span class="cat-icon">🏷️</span>
              <span class="cat-name">全部</span>
            </li>
            <li
              v-for="c in categories"
              :key="c.id"
              class="category-item"
              :class="{ active: query.category === c.name }"
              @click="selectCategory(c.name)"
            >
              <span class="cat-icon">{{ c.icon || '📦' }}</span>
              <span class="cat-name">{{ c.name }}</span>
            </li>
          </ul>
        </aside>

        <!-- 右侧模板卡片网格 -->
        <div class="content-area">
          <div class="content-header">
            <span class="current-cat"> {{ activeCategory.icon }} {{ activeCategory.name }} </span>
            <span class="result-count">共 {{ total }} 个模板</span>
          </div>

          <div class="template-grid">
            <div v-if="loading" class="skeleton-grid">
              <SkeletonCard v-for="i in 8" :key="i" :rows="3" />
            </div>
            <template v-else>
              <div v-if="list.length === 0" class="empty-state">
                <div class="empty-illustration">📭</div>
                <p class="empty-title">暂无模板</p>
                <p class="empty-desc">换个分类或关键词试试吧</p>
              </div>

              <el-row :gutter="20">
              <el-col v-for="item in list" :key="item.id" :xs="24" :sm="12" :md="8" :lg="8" :xl="6">
                <el-card shadow="hover" class="template-card" @click="openDetail(item)">
                  <div class="card-head">
                    <div class="card-icon">{{ item.icon || '📦' }}</div>
                    <div class="card-title-wrap">
                      <div class="card-title">{{ item.name }}</div>
                      <div class="card-author">作者: {{ item.author || '匿名' }}</div>
                    </div>
                    <el-tag
                      v-if="item.isRecommended === 1"
                      type="warning"
                      size="small"
                      effect="dark"
                      class="rec-tag"
                      >推荐</el-tag
                    >
                  </div>
                  <div class="card-desc">{{ item.description || '暂无描述' }}</div>
                  <div v-if="parseTags(item.tags).length" class="card-tags">
                    <span v-for="t in parseTags(item.tags)" :key="t" class="tag-chip">{{ t }}</span>
                  </div>
                  <div class="card-stats">
                    <span class="stat-item">
                      <span class="stat-icon">🔥</span>
                      <span>{{ item.useCount || 0 }}</span>
                    </span>
                    <span class="stat-item">
                      <span class="stat-icon">⭐</span>
                      <span>{{ Number(item.rating || 0).toFixed(1) }}</span>
                    </span>
                    <span class="stat-item cat-badge">{{ item.category }}</span>
                  </div>
                  <div class="card-footer">
                    <el-button type="primary" class="use-btn" @click.stop="useTemplate(item)">
                      一键使用
                    </el-button>
                    <el-button text @click.stop="openDetail(item)">查看详情</el-button>
                  </div>
                </el-card>
              </el-col>
            </el-row>
            </template>
          </div>

          <!-- 分页 -->
          <div v-if="total > 0" class="pagination">
            <el-pagination
              v-model:current-page="query.page"
              v-model:page-size="query.size"
              :total="total"
              :page-sizes="[12, 24, 48]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="handlePageChange"
              @size-change="handleSizeChange"
            />
          </div>
        </div>
      </div>
    </div>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="模板详情" width="min(640px, 94vw)" class="detail-dialog resizable-dialog">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="detail-head">
            <div class="detail-icon">{{ detail.icon || '📦' }}</div>
            <div class="detail-title-wrap">
              <h3 class="detail-title">{{ detail.name }}</h3>
              <div class="detail-meta">
                <span>作者: {{ detail.author || '匿名' }}</span>
                <span class="dot">·</span>
                <span>{{ detail.category }}</span>
                <span class="dot">·</span>
                <span>使用 {{ detail.useCount || 0 }} 次</span>
                <span class="dot">·</span>
                <span>⭐ {{ Number(detail.rating || 0).toFixed(1) }}</span>
              </div>
            </div>
          </div>

          <div class="detail-section">
            <div class="section-label">模板描述</div>
            <p class="section-content">{{ detail.description || '暂无描述' }}</p>
          </div>

          <div v-if="parseTags(detail.tags).length" class="detail-section">
            <div class="section-label">标签</div>
            <div class="section-content">
              <span v-for="t in parseTags(detail.tags)" :key="t" class="tag-chip">{{ t }}</span>
            </div>
          </div>

          <div class="detail-section">
            <div class="section-label">预填参数</div>
            <div class="section-content config-box">
              <template v-if="detail._parsedConfig">
                <div v-if="detail._parsedConfig.module" class="config-line">
                  <span class="config-key">模块:</span>
                  <span class="config-val">{{ detail._parsedConfig.module }}</span>
                </div>
                <div v-if="detail._parsedConfig.params" class="config-params">
                  <div
                    v-for="(val, key) in detail._parsedConfig.params"
                    :key="key"
                    class="config-line"
                  >
                    <span class="config-key">{{ key }}:</span>
                    <span class="config-val">{{ val }}</span>
                  </div>
                </div>
              </template>
              <pre v-else class="config-raw">{{ detail.templateConfig || '无预填参数' }}</pre>
            </div>
          </div>

          <div class="detail-section">
            <div class="section-label">使用说明</div>
            <p class="section-content tip-text">
              点击「使用此模板」将自动应用预填参数，并跳转到对应功能页面，您可在该页面进一步调整后生成。
            </p>
          </div>

          <div class="detail-section">
            <div class="section-label">为该模板评分</div>
            <div class="rate-row">
              <el-rate v-model="rateValue" :max="5" />
              <span class="rate-tip">{{ rateValue > 0 ? rateValue + ' 分' : '点击星星评分' }}</span>
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button :loading="rateSubmitting" type="info" :disabled="!rateValue" @click="submitRate"
          >提交评分</el-button
        >
        <el-button
          v-if="detail"
          type="primary"
          @click="useTemplate(detail), (detailVisible = false)"
          >使用此模板</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.market-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}
.page-inner {
  max-width: 1280px;
  margin: 0 auto;
}
.page-header {
  margin-bottom: 24px;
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
.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 24px;
}
.search-input {
  flex: 1;
}
.search-input :deep(.el-input__wrapper) {
  border-radius: 10px;
}
.search-icon {
  font-size: 14px;
}
.sort-select {
  width: 160px;
}
.market-body {
  display: flex;
  gap: 20px;
  align-items: flex-start;
}
.category-sidebar {
  flex: 0 0 200px;
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 12px;
  padding: 16px 12px;
  position: sticky;
  top: 16px;
}
.sidebar-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-tertiary, #9ca3af);
  padding: 4px 8px 12px;
  border-bottom: 1px solid var(--ds-border, #f0f0f0);
  margin-bottom: 8px;
}
.category-list {
  list-style: none;
  margin: 0;
  padding: 0;
}
.category-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  font-size: 14px;
  color: var(--ds-text-secondary, #4b5563);
  transition: all 0.18s;
}
.category-item:hover {
  background: var(--ds-bg-page, #f5f7ff);
  color: var(--ds-primary, #4d6bfe);
}
.category-item.active {
  background: linear-gradient(135deg, var(--ds-primary, #4d6bfe), var(--ds-primary-dark, #3b5bdb));
  color: #fff;
  font-weight: 600;
  box-shadow: 0 6px 16px -8px rgba(77, 107, 254, 0.6);
}
.cat-icon {
  font-size: 18px;
}
.content-area {
  flex: 1;
  min-width: 0;
}
.content-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.current-cat {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text, #1f2937);
}
.result-count {
  font-size: 13px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.template-grid {
  min-height: 240px;
}
/* 加载态骨架卡片网格 */
.skeleton-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 20px;
}
.empty-state {
  text-align: center;
  padding: 80px 24px;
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
.template-card {
  margin-bottom: 20px;
  border-radius: 14px;
  border: 1px solid var(--ds-border, #e5e7eb);
  cursor: pointer;
  transition: all 0.22s;
}
.template-card:hover {
  border-color: var(--ds-primary, #4d6bfe);
  transform: translateY(-3px);
  box-shadow: 0 12px 28px -14px rgba(77, 107, 254, 0.5);
}
.card-head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  position: relative;
}
.card-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: linear-gradient(135deg, #eef1ff, #e0e7ff);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  flex-shrink: 0;
}
.card-title-wrap {
  flex: 1;
  min-width: 0;
}
.card-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text, #1f2937);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.card-author {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  margin-top: 4px;
}
.rec-tag {
  position: absolute;
  top: -4px;
  right: 0;
}
.card-desc {
  font-size: 13px;
  line-height: 1.6;
  color: var(--ds-text-secondary, #6b7280);
  margin: 12px 0 10px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 42px;
}
.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 12px;
}
.tag-chip {
  font-size: 11px;
  color: var(--ds-text-secondary, #6b7280);
  background: var(--ds-bg-page, #f3f4f6);
  padding: 2px 8px;
  border-radius: 6px;
}
.card-stats {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 0;
  border-top: 1px dashed var(--ds-border, #f0f0f0);
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
}
.stat-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.stat-icon {
  font-size: 14px;
}
.cat-badge {
  margin-left: auto;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary, #4d6bfe);
  padding: 2px 8px;
  border-radius: 6px;
  font-size: 11px;
  font-weight: 600;
}
.card-footer {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
}
.use-btn {
  flex: 1;
  border-radius: 8px;
}
.pagination {
  margin-top: 32px;
  display: flex;
  justify-content: flex-end;
}

/* 详情弹窗 */
.detail-head {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--ds-border, #f0f0f0);
}
.detail-icon {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  background: linear-gradient(135deg, #eef1ff, #e0e7ff);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30px;
  flex-shrink: 0;
}
.detail-title-wrap {
  flex: 1;
}
.detail-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin: 0 0 8px;
}
.detail-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.dot {
  color: var(--ds-border, #d1d5db);
}
.detail-section {
  margin-top: 18px;
}
.section-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4b5563);
  margin-bottom: 8px;
}
.section-content {
  font-size: 14px;
  line-height: 1.7;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0;
}
.config-box {
  background: var(--ds-bg-page, #f9fafb);
  border: 1px solid var(--ds-border, #f0f0f0);
  border-radius: 10px;
  padding: 14px;
}
.config-line {
  display: flex;
  font-size: 13px;
  margin-bottom: 6px;
}
.config-line:last-child {
  margin-bottom: 0;
}
.config-key {
  flex: 0 0 100px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.config-val {
  color: var(--ds-text, #1f2937);
  word-break: break-all;
}
.config-raw {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  color: var(--ds-text-secondary, #6b7280);
}
.tip-text {
  color: var(--ds-text-tertiary, #9ca3af);
  font-size: 13px;
}
.rate-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.rate-tip {
  font-size: 13px;
  color: var(--ds-text-tertiary, #9ca3af);
}

@media (max-width: 992px) {
  .market-body {
    flex-direction: column;
  }
  .category-sidebar {
    flex: none;
    width: 100%;
    position: static;
  }
  .category-list {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
  }
  .category-item {
    padding: 6px 12px;
  }
}

.ranking-panel {
  margin-bottom: 20px;
  padding: 16px 20px;
  border-radius: 14px;
  background: linear-gradient(135deg, rgba(255, 214, 102, 0.18), rgba(255, 255, 255, 0.9));
  border: 1px solid rgba(255, 196, 0, 0.25);
}
.ranking-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}
.ranking-title {
  font-weight: 700;
  font-size: 16px;
}
.ranking-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.ranking-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.ranking-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 14px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.ranking-item:hover {
  border-color: var(--ds-primary, #4d6bfe);
  box-shadow: 0 4px 12px rgba(77, 107, 254, 0.12);
}
.ranking-index {
  font-weight: 700;
  color: #e6a23c;
}
.ranking-name {
  font-weight: 600;
}
.ranking-metric {
  color: var(--el-text-color-secondary);
}
</style>
