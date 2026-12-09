<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Search, Loading } from '@element-plus/icons-vue'
import PromptCard from '../../components/PromptCard.vue'
import PageState from '../../components/PageState.vue'
import {
  getPromptGallery,
  getPromptCategories,
  usePrompt,
  ratePrompt
} from '../../api/promptGallery'

const router = useRouter()
const route = useRoute()

const loading = ref(false)
// 加载失败时展示可重试错误态，避免被误认为没有模板
const loadError = ref(false)
const usingId = ref(null)
const list = ref([])
const total = ref(0)
const categories = ref([])
// 全局搜索跳转后高亮的模板
const highlightId = ref('')

const query = reactive({
  page: 1,
  size: 12,
  category: '',
  keyword: ''
})

async function fetchCategories() {
  try {
    const data = await getPromptCategories()
    categories.value = Array.isArray(data) ? data : []
  } catch (e) {
    categories.value = []
  }
}

async function fetchList() {
  loading.value = true
  loadError.value = false
  try {
    const params = {
      page: query.page,
      size: query.size
    }
    if (query.category) params.category = query.category
    if (query.keyword) params.keyword = query.keyword
    const res = await getPromptGallery(params)
    list.value = (res && res.records) || []
    total.value = (res && res.total) || 0
    // 从全局搜索带 id 进入时，滚动并高亮对应模板
    const targetId = route.query.id ? String(route.query.id) : ''
    if (targetId && list.value.some((p) => String(p.id) === targetId)) {
      highlightId.value = targetId
      nextTick(() => {
        const el = document.querySelector(`.grid-item[data-id="${targetId}"]`)
        if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' })
      })
    }
  } catch (e) {
    list.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function selectCategory(cat) {
  query.category = cat === query.category ? '' : cat
  query.page = 1
  fetchList()
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function clearKeyword() {
  query.keyword = ''
  handleSearch()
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

// 解析模板预填参数（支持 JSON 字符串与对象）
function parseTargetParams(raw) {
  if (!raw) return {}
  let obj = raw
  if (typeof raw === 'string') {
    try {
      obj = JSON.parse(raw)
    } catch (e) {
      return {}
    }
  }
  if (!obj || typeof obj !== 'object') return {}
  const result = {}
  Object.entries(obj).forEach(([k, v]) => {
    if (v !== null && v !== undefined && v !== '') result[k] = String(v)
  })
  return result
}

async function handleUse(prompt) {
  if (!prompt || !prompt.id) return
  usingId.value = prompt.id
  try {
    const data = await usePrompt(prompt.id)
    const targetPath = (data && data.targetPath) || '/generate'
    const params = parseTargetParams(data && data.targetParams)
    // 变量填写值优先回填目标页同名字段（如主题、品牌、平台、画面比例等）；
    // 目标参数中没有的变量也作为独立参数下发，由目标页的字段映射/兜底字段承接。
    // 注意：不能把整段模板提示词写入内容字段，否则会覆盖用户刚填写的产品想法等字段。
    if (prompt.resolvedVariables && typeof prompt.resolvedVariables === 'object') {
      Object.entries(prompt.resolvedVariables).forEach(([key, value]) => {
        if (value === null || value === undefined || String(value).trim() === '') return
        params[key] = String(value)
      })
    }
    // 保存模板信息，供目标页面 useTemplatePrefill 预填与顶部提示条使用
    try {
      sessionStorage.setItem(
        'market_template_prefill',
        JSON.stringify({ id: prompt.id, name: prompt.name, params })
      )
    } catch (e) {}
    ElMessage.success('已应用模板：' + (prompt.name || ''))
    router.push({ path: targetPath, query: { ...params, template: prompt.id } })
    // 刷新当前列表以更新使用次数
    fetchList()
    return data
  } catch (e) {
    // request 拦截器已统一弹错
  } finally {
    usingId.value = null
  }
}

onMounted(() => {
  // 全局搜索会携带关键词与模板 id，进入后直接筛选并定位
  if (route.query.keyword) query.keyword = String(route.query.keyword)
  fetchCategories()
  fetchList()
})

/* ========== 提示词评分 ========== */
const ratingVisible = ref(false)
const ratingLoading = ref(false)
const ratingResult = ref(null)

const gradeColors = {
  S: '#67c23a',
  A: '#409eff',
  B: '#e6a23c',
  C: '#f56c6c',
  D: '#909399'
}

const handleRate = async (prompt) => {
  if (!prompt || !prompt.id) return
  ratingVisible.value = true
  ratingLoading.value = true
  ratingResult.value = null
  try {
    const res = await ratePrompt(prompt.id)
    ratingResult.value = res
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('评分失败，请重试')
    }
  } finally {
    ratingLoading.value = false
  }
}
</script>

<template>
  <div class="gallery-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">提示词模板库</h1>
        <p class="page-subtitle">精选营销场景提示词模板，一键复用，让创作更高效</p>
      </div>

      <div class="gallery-layout">
        <!-- 左侧：分类筛选 -->
        <aside class="sidebar">
          <div class="sidebar-title">分类</div>
          <div class="category-list">
            <button
              class="cat-item"
              :class="{ active: !query.category }"
              @click="selectCategory('')"
            >
              全部模板
            </button>
            <button
              v-for="cat in categories"
              :key="cat"
              class="cat-item"
              :class="{ active: query.category === cat }"
              @click="selectCategory(cat)"
            >
              {{ cat }}
            </button>
          </div>
        </aside>

        <!-- 右侧：搜索 + 卡片网格 + 分页 -->
        <section class="content">
          <div class="search-bar">
            <el-input
              v-model="query.keyword"
              placeholder="搜索模板名称或内容"
              clearable
              :prefix-icon="Search"
              class="search-input"
              @keyup.enter="handleSearch"
              @clear="clearKeyword"
            />
            <button class="search-btn" @click="handleSearch">搜索</button>
          </div>

          <PageState
            :loading="loading"
            :error="loadError"
            :empty="!list.length"
            @retry="fetchList"
          >
            <template #empty>
              <div class="empty-state">
                <div class="empty-icon">
                  <svg viewBox="0 0 120 120" width="84" height="84" fill="none">
                    <rect x="22" y="28" width="76" height="64" rx="10" fill="#eef1ff" />
                    <rect x="34" y="42" width="32" height="6" rx="3" fill="#c8d3fe" />
                    <rect x="34" y="56" width="52" height="6" rx="3" fill="#dbe2fe" />
                    <rect x="34" y="70" width="40" height="6" rx="3" fill="#dbe2fe" />
                    <circle cx="84" cy="42" r="8" fill="#4D6BFE" opacity="0.6" />
                  </svg>
                </div>
                <p class="empty-title">暂无模板</p>
                <p class="empty-desc">换个关键词或分类试试，更多模板正在持续上新</p>
              </div>
            </template>

            <div class="prompt-grid">
              <div
                v-for="prompt in list"
                :key="prompt.id"
                class="grid-item"
                :data-id="prompt.id"
                :class="{ 'is-highlight': highlightId === String(prompt.id) }"
              >
                <PromptCard :prompt="prompt" @use="handleUse" @rate="handleRate" />
              </div>
            </div>
          </PageState>

          <div v-if="total > 0" class="pagination">
            <el-pagination
              v-model:current-page="query.page"
              v-model:page-size="query.size"
              :total="total"
              :page-sizes="[12, 24, 48]"
              layout="total, sizes, prev, pager, next"
              @current-change="handlePageChange"
              @size-change="handleSizeChange"
            />
          </div>
        </section>
      </div>
    </div>

    <!-- AI 评分弹窗 -->
    <el-dialog
      v-model="ratingVisible"
      title="AI 提示词质量评分"
      width="min(640px, 94vw)"
      class="rating-dialog resizable-dialog"
    >
      <div v-if="ratingLoading" class="rating-loading">
        <el-icon class="is-loading"><Loading /></el-icon>
        <p>AI 正在分析提示词质量...</p>
      </div>

      <div v-else-if="ratingResult" class="rating-content">
        <div class="rating-header">
          <div
            class="rating-grade"
            :style="{ color: gradeColors[ratingResult.grade] || '#909399' }"
          >
            <span class="grade-letter">{{ ratingResult.grade }}</span>
            <span class="grade-score">{{ ratingResult.totalScore }}分</span>
          </div>
          <div class="rating-name">{{ ratingResult.promptName }}</div>
        </div>

        <div class="rating-dimensions">
          <div v-for="dim in ratingResult.dimensions" :key="dim.name" class="dim-item">
            <div class="dim-header">
              <span class="dim-label">{{ dim.label }}</span>
              <span
                class="dim-score"
                :style="{
                  color: dim.score >= 80 ? '#67c23a' : dim.score >= 60 ? '#e6a23c' : '#f56c6c'
                }"
                >{{ dim.score }}</span
              >
            </div>
            <el-progress
              :percentage="dim.score"
              :color="dim.score >= 80 ? '#67c23a' : dim.score >= 60 ? '#e6a23c' : '#f56c6c'"
              :show-text="false"
              :stroke-width="6"
            />
            <p class="dim-comment">{{ dim.comment }}</p>
          </div>
        </div>

        <div v-if="ratingResult.strengths && ratingResult.strengths.length" class="rating-section">
          <div class="section-title">
            <span style="color: #67c23a">优点</span>
          </div>
          <ul class="section-list">
            <li v-for="(s, i) in ratingResult.strengths" :key="i">{{ s }}</li>
          </ul>
        </div>

        <div
          v-if="ratingResult.weaknesses && ratingResult.weaknesses.length"
          class="rating-section"
        >
          <div class="section-title">
            <span style="color: #f56c6c">不足</span>
          </div>
          <ul class="section-list">
            <li v-for="(w, i) in ratingResult.weaknesses" :key="i">{{ w }}</li>
          </ul>
        </div>

        <div
          v-if="ratingResult.suggestions && ratingResult.suggestions.length"
          class="rating-section"
        >
          <div class="section-title">
            <span style="color: #409eff">优化建议</span>
          </div>
          <ul class="section-list">
            <li v-for="(s, i) in ratingResult.suggestions" :key="i">{{ s }}</li>
          </ul>
        </div>
      </div>

      <div v-else class="rating-empty">
        <p>评分结果为空，请重试</p>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.gallery-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .gallery-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .gallery-page {
    padding: 20px 16px 48px;
  }
}

.page-inner {
  max-width: 1280px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text, #111827);
  margin: 0 0 6px;
}

.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary, #4b5563);
  margin: 0;
}

.gallery-layout {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 24px;
  align-items: start;
}

.sidebar {
  position: sticky;
  top: 16px;
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 14px;
  padding: 16px 14px;
}

.sidebar-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-tertiary, #9ca3af);
  letter-spacing: 0.04em;
  margin-bottom: 10px;
  padding: 0 6px;
}

.category-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.cat-item {
  text-align: left;
  padding: 9px 12px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-text-secondary, #4b5563);
  background: transparent;
  border: none;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.18s;
}

.cat-item:hover {
  background: var(--ds-bg-page, #f5f7fb);
  color: var(--ds-text, #111827);
}

.cat-item.active {
  background: linear-gradient(135deg, var(--ds-primary, #4d6bfe), var(--ds-primary-dark, #3b54d4));
  color: #fff;
  box-shadow: 0 8px 18px -8px rgba(77, 107, 254, 0.6);
}

.content {
  min-width: 0;
}

.search-bar {
  display: flex;
  gap: 10px;
  margin-bottom: 20px;
}

.search-input {
  flex: 1;
}

.search-input :deep(.el-input__wrapper) {
  border-radius: 10px;
}

.search-btn {
  height: 32px;
  padding: 0 22px;
  font-size: 13px;
  font-weight: 600;
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary, #4d6bfe), var(--ds-primary-dark, #3b54d4));
  border: none;
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
}

.search-btn:hover {
  filter: brightness(1.05);
  box-shadow: 0 8px 18px -8px rgba(77, 107, 254, 0.6);
}

.prompt-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
  min-height: 240px;
}

.grid-item {
  display: flex;
}

.grid-item.is-highlight > :deep(.prompt-card) {
  border-color: var(--ds-primary, #4d6bfe);
  box-shadow: 0 0 0 3px rgba(77, 107, 254, 0.18);
}

.grid-item > :deep(.prompt-card) {
  width: 100%;
}

.empty-state {
  grid-column: 1 / -1;
  text-align: center;
  padding: 64px 24px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.empty-icon {
  display: flex;
  justify-content: center;
  margin-bottom: 14px;
}

.empty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4b5563);
  margin: 0 0 6px;
}

.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary, #9ca3af);
  margin: 0;
}

.pagination {
  margin-top: 28px;
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 1100px) {
  .gallery-layout {
    grid-template-columns: 1fr;
  }
  .sidebar {
    position: static;
  }
  .category-list {
    flex-direction: row;
    flex-wrap: wrap;
  }
  .cat-item {
    flex: 0 0 auto;
  }
}

@media (max-width: 900px) {
  .prompt-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 600px) {
  .prompt-grid {
    grid-template-columns: 1fr;
  }
}

/* 评分弹窗样式 */
.rating-dialog :deep(.el-dialog__body) {
  padding: 20px 24px;
}

.rating-loading {
  text-align: center;
  padding: 48px 0;
  color: var(--ds-text-tertiary, #9ca3af);
}

.rating-loading .el-icon {
  font-size: 32px;
  margin-bottom: 12px;
}

.rating-content {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.rating-header {
  display: flex;
  align-items: center;
  gap: 16px;
  padding-bottom: 16px;
  border-bottom: 1px solid #ebeef5;
}

.rating-grade {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 80px;
}

.grade-letter {
  font-size: 36px;
  font-weight: 800;
  line-height: 1;
}

.grade-score {
  font-size: 14px;
  margin-top: 4px;
}

.rating-name {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.rating-dimensions {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.dim-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.dim-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.dim-label {
  font-size: 14px;
  font-weight: 500;
  color: #303133;
}

.dim-score {
  font-size: 14px;
  font-weight: 700;
}

.dim-comment {
  font-size: 12px;
  color: #909399;
  margin: 2px 0 0;
  line-height: 1.5;
}

.rating-section {
  background: #f5f7fa;
  border-radius: 8px;
  padding: 12px 16px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 8px;
}

.section-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.section-list li {
  font-size: 13px;
  color: #606266;
  line-height: 1.8;
  padding-left: 16px;
  position: relative;
}

.section-list li::before {
  content: '•';
  position: absolute;
  left: 0;
  color: #c0c4cc;
}

.rating-empty {
  text-align: center;
  padding: 32px;
  color: #909399;
}
</style>
