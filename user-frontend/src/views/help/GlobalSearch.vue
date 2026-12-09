<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { globalSearch } from '../../api/search'
import SkeletonList from '../../components/SkeletonList.vue'
import { taskTitle } from '../../utils/taskLabels'

const router = useRouter()

// 搜索关键词
const keyword = ref('')
// 搜索范围筛选：all / task / document / template
const scope = ref('all')
// 加载状态
const loading = ref(false)
// 是否已执行过搜索
const hasSearched = ref(false)
// 搜索结果
const result = ref({ tasks: [], documents: [], templates: [] })

// 搜索历史记录（localStorage 存储）
const HISTORY_KEY = 'global_search_history'
const history = ref([])

// 范围选项
const scopeOptions = [
  { value: 'all', label: '全部' },
  { value: 'task', label: '任务' },
  { value: 'document', label: '文档' },
  { value: 'template', label: '模板' }
]

// 各分组是否展示
const showTasks = computed(() => scope.value === 'all' || scope.value === 'task')
const showDocuments = computed(() => scope.value === 'all' || scope.value === 'document')
const showTemplates = computed(() => scope.value === 'all' || scope.value === 'template')

// 结果总数
const totalCount = computed(
  () =>
    (showTasks.value ? result.value.tasks.length : 0) +
    (showDocuments.value ? result.value.documents.length : 0) +
    (showTemplates.value ? result.value.templates.length : 0)
)

// 任务状态映射
const STATUS_MAP = {
  pending: { text: '待处理', type: 'info' },
  running: { text: '处理中', type: 'warning' },
  success: { text: '成功', type: 'success' },
  failed: { text: '失败', type: 'danger' }
}

function statusInfo(status) {
  return STATUS_MAP[status] || { text: status || '-', type: 'info' }
}

// 文档类型映射
const DOC_TYPE_MAP = {
  pdf: 'PDF',
  word: 'Word',
  txt: 'TXT',
  markdown: 'Markdown',
  excel: 'Excel',
  webpage: '网页',
  manual: '手动'
}

function docTypeLabel(t) {
  return DOC_TYPE_MAP[t] || t || '文档'
}

// 加载搜索历史
function loadHistory() {
  try {
    const raw = localStorage.getItem(HISTORY_KEY)
    history.value = raw ? JSON.parse(raw) : []
  } catch (e) {
    history.value = []
  }
}

// 保存搜索历史
function saveHistory(kw) {
  const trimmed = kw.trim()
  if (!trimmed) return
  // 去重并置于首位，最多保留 8 条
  const next = [trimmed, ...history.value.filter((h) => h !== trimmed)].slice(0, 8)
  history.value = next
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(next))
  } catch (e) {}
}

// 删除单条历史
function removeHistory(idx) {
  history.value.splice(idx, 1)
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(history.value))
  } catch (e) {}
}

// 清空历史
function clearHistory() {
  history.value = []
  try {
    localStorage.removeItem(HISTORY_KEY)
  } catch (e) {}
}

// 执行搜索
async function handleSearch() {
  const kw = keyword.value.trim()
  if (!kw) {
    ElMessage.info('请输入搜索关键词')
    return
  }
  loading.value = true
  hasSearched.value = true
  try {
    const res = await globalSearch(kw)
    result.value = {
      tasks: res?.tasks || [],
      documents: res?.documents || [],
      templates: res?.templates || []
    }
    saveHistory(kw)
  } catch (e) {
    result.value = { tasks: [], documents: [], templates: [] }
  } finally {
    loading.value = false
  }
}

// 点击历史项搜索
function searchByHistory(kw) {
  keyword.value = kw
  handleSearch()
}

// 跳转到对应详情：携带 id，让列表页直接打开/定位对应项
function goTask(item) {
  if (!item || item.id == null) {
    router.push('/history')
    return
  }
  router.push({ path: '/history', query: { taskId: String(item.id) } })
}

function goDocument(item) {
  if (!item || item.id == null) {
    router.push('/chatbot/kb')
    return
  }
  router.push({ path: '/chatbot/kb', query: { docId: String(item.id) } })
}

function goTemplate(item) {
  const query = {}
  if (item && item.id != null) query.id = String(item.id)
  if (item && item.name) query.keyword = item.name
  router.push({ path: '/prompts-gallery', query })
}

// 格式化时间
function formatTime(t) {
  if (!t) return '-'
  const d = new Date(t)
  if (isNaN(d.getTime())) return '-'
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

onMounted(() => {
  loadHistory()
})
</script>

<template>
  <div class="search-page">
    <!-- 顶部搜索区 -->
    <section class="hero">
      <div class="hero-inner">
        <h1 class="hero-title">全局搜索</h1>
        <p class="hero-subtitle">一次搜索，跨任务历史、知识库文档与提示词模板</p>
        <div class="search-box">
          <el-input
            v-model="keyword"
            placeholder="输入关键词，如品牌名、平台、文档标题..."
            size="large"
            clearable
            @keyup.enter="handleSearch"
          >
            <template #prefix>
              <svg
                viewBox="0 0 24 24"
                width="18"
                height="18"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
              >
                <circle cx="11" cy="11" r="7" />
                <line x1="21" y1="21" x2="16.65" y2="16.65" />
              </svg>
            </template>
          </el-input>
          <el-button type="primary" size="large" @click="handleSearch">搜索</el-button>
        </div>

        <!-- 范围筛选 -->
        <div class="scope-bar">
          <button
            v-for="opt in scopeOptions"
            :key="opt.value"
            class="scope-item"
            :class="{ active: scope === opt.value }"
            @click="scope = opt.value"
          >
            {{ opt.label }}
          </button>
        </div>

        <!-- 搜索历史 -->
        <div v-if="history.length && !hasSearched" class="history-bar">
          <span class="history-label">最近搜索</span>
          <div class="history-tags">
            <span
              v-for="(h, i) in history"
              :key="i"
              class="history-tag"
              @click="searchByHistory(h)"
            >
              {{ h }}
              <i class="history-remove" @click.stop="removeHistory(i)">×</i>
            </span>
          </div>
          <span class="history-clear" @click="clearHistory">清空</span>
        </div>
      </div>
    </section>

    <!-- 结果区 -->
    <div class="result-wrap">
      <div v-if="loading" class="loading-area">
        <SkeletonList :count="3" :loading="true" />
        <SkeletonList :count="2" :loading="true" />
      </div>

      <template v-else-if="hasSearched">
        <!-- 结果统计 -->
        <div class="result-stat">
          共找到 <span class="stat-num">{{ totalCount }}</span> 条结果
        </div>

        <!-- 空状态 -->
        <div v-if="totalCount === 0" class="empty-state">
          <div class="empty-illustration">
            <svg viewBox="0 0 120 120" width="96" height="96" fill="none">
              <circle cx="52" cy="52" r="28" stroke="#dbe2fe" stroke-width="6" />
              <line
                x1="74"
                y1="74"
                x2="96"
                y2="96"
                stroke="#c8d3fe"
                stroke-width="6"
                stroke-linecap="round"
              />
              <rect x="40" y="46" width="24" height="5" rx="2.5" fill="#c8d3fe" />
              <rect x="40" y="56" width="16" height="5" rx="2.5" fill="#dbe2fe" />
            </svg>
          </div>
          <p class="empty-title">未找到相关结果</p>
          <p class="empty-desc">试试更换关键词，或调整搜索范围筛选条件</p>
        </div>

        <!-- 任务结果 -->
        <section v-if="showTasks && result.tasks.length" class="result-group">
          <div class="group-header">
            <span class="group-icon task">
              <svg
                viewBox="0 0 24 24"
                width="16"
                height="16"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
              >
                <rect x="3" y="4" width="18" height="16" rx="2" />
                <line x1="8" y1="9" x2="16" y2="9" />
                <line x1="8" y1="13" x2="13" y2="13" />
              </svg>
            </span>
            <h3 class="group-title">任务</h3>
            <span class="group-count">{{ result.tasks.length }}</span>
          </div>
          <div class="result-list">
            <div v-for="t in result.tasks" :key="'t' + t.id" class="result-item" @click="goTask(t)">
              <div class="item-main">
                <div class="item-title">
                  {{ taskTitle(t) }}
                </div>
                <div class="item-meta">
                  <el-tag v-if="t.platform" size="small" effect="plain" round>{{
                    t.platform
                  }}</el-tag>
                  <el-tag v-if="t.module" size="small" type="info" effect="plain" round>{{
                    t.module
                  }}</el-tag>
                  <el-tag :type="statusInfo(t.status).type" size="small" effect="dark" round>
                    {{ statusInfo(t.status).text }}
                  </el-tag>
                </div>
              </div>
              <div class="item-time">{{ formatTime(t.createTime) }}</div>
            </div>
          </div>
        </section>

        <!-- 文档结果 -->
        <section v-if="showDocuments && result.documents.length" class="result-group">
          <div class="group-header">
            <span class="group-icon doc">
              <svg
                viewBox="0 0 24 24"
                width="16"
                height="16"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
              >
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                <polyline points="14 2 14 8 20 8" />
              </svg>
            </span>
            <h3 class="group-title">知识库文档</h3>
            <span class="group-count">{{ result.documents.length }}</span>
          </div>
          <div class="result-list">
            <div
              v-for="d in result.documents"
              :key="'d' + d.id"
              class="result-item"
              @click="goDocument(d)"
            >
              <div class="item-main">
                <div class="item-title">{{ d.title }}</div>
                <div class="item-meta">
                  <el-tag size="small" type="success" effect="plain" round>{{
                    docTypeLabel(d.docType)
                  }}</el-tag>
                  <span v-if="d.sourceUrl" class="item-source">
                    来源：{{
                      d.sourceUrl.length > 40 ? d.sourceUrl.slice(0, 40) + '...' : d.sourceUrl
                    }}
                  </span>
                </div>
              </div>
              <div class="item-time">{{ formatTime(d.createTime) }}</div>
            </div>
          </div>
        </section>

        <!-- 模板结果 -->
        <section v-if="showTemplates && result.templates.length" class="result-group">
          <div class="group-header">
            <span class="group-icon tpl">
              <svg
                viewBox="0 0 24 24"
                width="16"
                height="16"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
              >
                <rect x="3" y="3" width="7" height="7" rx="1" />
                <rect x="14" y="3" width="7" height="7" rx="1" />
                <rect x="3" y="14" width="7" height="7" rx="1" />
                <rect x="14" y="14" width="7" height="7" rx="1" />
              </svg>
            </span>
            <h3 class="group-title">提示词模板</h3>
            <span class="group-count">{{ result.templates.length }}</span>
          </div>
          <div class="result-list">
            <div
              v-for="p in result.templates"
              :key="'p' + p.id"
              class="result-item"
              @click="goTemplate(p)"
            >
              <div class="item-main">
                <div class="item-title">{{ p.name }}</div>
                <div class="item-meta">
                  <el-tag v-if="p.platform" size="small" type="warning" effect="plain" round>{{
                    p.platform
                  }}</el-tag>
                  <el-tag v-if="p.module" size="small" type="info" effect="plain" round>{{
                    p.module
                  }}</el-tag>
                  <el-tag v-if="p.promptType" size="small" effect="plain" round>{{
                    p.promptType
                  }}</el-tag>
                </div>
              </div>
              <div class="item-code">{{ p.code }}</div>
            </div>
          </div>
        </section>
      </template>

      <!-- 初始引导态 -->
      <div v-else class="welcome-state">
        <div class="welcome-illustration">
          <svg viewBox="0 0 160 120" width="160" height="120" fill="none">
            <rect x="20" y="24" width="120" height="72" rx="14" fill="#eef1ff" />
            <circle cx="56" cy="60" r="14" stroke="#c8d3fe" stroke-width="5" />
            <line
              x1="68"
              y1="72"
              x2="84"
              y2="88"
              stroke="#a4b5fe"
              stroke-width="5"
              stroke-linecap="round"
            />
            <rect x="100" y="52" width="28" height="6" rx="3" fill="#c8d3fe" />
            <rect x="100" y="66" width="20" height="6" rx="3" fill="#dbe2fe" />
          </svg>
        </div>
        <h3 class="welcome-title">开始你的全局搜索</h3>
        <p class="welcome-desc">输入关键词，跨任务、文档与模板快速定位你需要的内容</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.search-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
}

/* Hero 搜索区 */
.hero {
  padding: 48px 24px 36px;
  background: radial-gradient(60% 110% at 50% 0%, rgba(77, 107, 254, 0.15), transparent 70%),
    linear-gradient(180deg, rgba(255, 255, 255, 0.6), rgba(244, 246, 251, 0.2));
  border-bottom: 1px solid var(--ds-border);
}

.hero-inner {
  max-width: 760px;
  margin: 0 auto;
  text-align: center;
}

.hero-title {
  font-family: var(--ds-font-display);
  font-size: 32px;
  font-weight: 800;
  color: var(--ds-text);
  margin: 0 0 8px;
  letter-spacing: -0.02em;
}

.hero-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin: 0 0 24px;
}

.search-box {
  display: flex;
  gap: 10px;
  background: #fff;
  padding: 8px;
  border-radius: 16px;
  box-shadow: var(--ds-shadow-float);
  border: 1px solid var(--ds-border);
}

.search-box :deep(.el-input__wrapper) {
  box-shadow: none !important;
  background: transparent !important;
}

/* 范围筛选 */
.scope-bar {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-top: 18px;
  flex-wrap: wrap;
}

.scope-item {
  padding: 6px 18px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  background: rgba(255, 255, 255, 0.7);
  border: 1px solid var(--ds-border);
  border-radius: 999px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.scope-item:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
}

.scope-item.active {
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
  border-color: var(--ds-primary);
  box-shadow: 0 6px 16px -6px rgba(77, 107, 254, 0.6);
}

/* 搜索历史 */
.history-bar {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-top: 18px;
  flex-wrap: wrap;
}

.history-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.history-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.history-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  font-size: 12px;
  color: var(--ds-text-secondary);
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid var(--ds-border);
  border-radius: 999px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.history-tag:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
}

.history-remove {
  font-style: normal;
  font-size: 14px;
  line-height: 1;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  padding: 0 2px;
}

.history-remove:hover {
  color: #f5576c;
}

.history-clear {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  transition: var(--ds-transition);
}

.history-clear:hover {
  color: #f5576c;
}

/* 结果区 */
.result-wrap {
  max-width: 880px;
  margin: 0 auto;
  padding: 28px 24px 64px;
}

.result-stat {
  font-size: 13px;
  color: var(--ds-text-secondary);
  margin-bottom: 18px;
}

.stat-num {
  color: var(--ds-primary);
  font-weight: 700;
}

/* 结果分组 */
.result-group {
  margin-bottom: 32px;
}

.group-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.group-icon {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
}

.group-icon.task {
  background: linear-gradient(135deg, #4d6bfe, #3a52d8);
}

.group-icon.doc {
  background: linear-gradient(135deg, #12c2c2, #0a9d9d);
}

.group-icon.tpl {
  background: linear-gradient(135deg, #f5576c, #e6445a);
}

.group-title {
  font-family: var(--ds-font-display);
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0;
}

.group-count {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  background: var(--ds-bg-page);
  padding: 2px 9px;
  border-radius: 8px;
}

/* 结果列表 */
.result-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.result-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 18px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.result-item:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateX(2px);
}

.item-main {
  flex: 1;
  min-width: 0;
}

.item-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.item-source,
.item-time,
.item-code {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  flex-shrink: 0;
}

.item-code {
  font-family: var(--ds-font-mono);
  background: var(--ds-bg-page);
  padding: 3px 8px;
  border-radius: 6px;
}

/* 加载区 */
.loading-area {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

/* 空状态 */
.empty-state,
.welcome-state {
  text-align: center;
  padding: 56px 24px;
}

.empty-illustration,
.welcome-illustration {
  display: flex;
  justify-content: center;
  margin-bottom: 16px;
}

.empty-title,
.welcome-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}

.empty-desc,
.welcome-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
  line-height: 1.6;
}

.welcome-title {
  font-family: var(--ds-font-display);
  font-size: 18px;
  color: var(--ds-text);
}

/* 响应式 */
@media (max-width: 640px) {
  .result-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }
}
</style>
