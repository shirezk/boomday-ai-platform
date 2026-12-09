<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getShowcases, generateShowcaseCover } from '../api/showcase'
import { useAuthStore } from '../store/auth'
import { encodePrefill } from '../utils/prefill'
import MarkdownRenderer from '../components/MarkdownRenderer.vue'
import {
  loadFavoriteIds,
  toggleFavoriteItem
} from '../utils/showcaseFavorites'

const router = useRouter()
const authStore = useAuthStore()

const platformTabs = [
  '全部',
  '小红书',
  '抖音',
  'B站',
  '微信公众号',
  '微博',
  'AI图片生成',
  'AI视频生成',
  '数字人播报稿',
  '其他'
]

const typeOptions = [
  { value: '', label: '全部类型' },
  { value: 'text', label: '文案' },
  { value: 'image', label: '图片' },
  { value: 'video', label: '视频' }
]

const PLATFORM_TYPE_MAP = {
  小红书: 'text',
  抖音: 'text',
  B站: 'text',
  微信公众号: 'text',
  微博: 'text',
  数字人播报稿: 'text',
  AI图片生成: 'image',
  AI视频生成: 'video',
  其他: 'text'
}

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 12,
  platform: '',
  type: '',
  onlyFavorites: false
})

// 收藏与「我的收藏」共用按用户隔离的存储键
const favoriteUserId = computed(() => authStore.userInfo?.id)
const favoriteIds = ref(loadFavoriteIds(favoriteUserId.value))

// 登录态/账号切换后重新加载对应收藏
watch(favoriteUserId, (uid) => {
  favoriteIds.value = loadFavoriteIds(uid)
  if (query.onlyFavorites) fetchList()
})

const isFavorite = (item) => favoriteIds.value.has(item.id)

const toggleFavorite = (item) => {
  // 收藏时补齐封面快照，供「我的收藏」直接展示
  const added = toggleFavoriteItem(favoriteUserId.value, {
    ...item,
    imageUrl: displayImage(item)
  })
  favoriteIds.value = loadFavoriteIds(favoriteUserId.value)
  if (added) {
    ElMessage.success('已收藏案例')
  } else {
    ElMessage.info('已取消收藏')
  }
  // 收藏视图下取消收藏后需要重新计算列表与数量
  if (query.onlyFavorites) fetchList()
}

const caseType = (item) => PLATFORM_TYPE_MAP[item.platform] || 'text'

// 类型与收藏筛选已由后端/请求参数处理，列表即为最终结果
const filteredList = computed(() => list.value)

function parseTags(val) {
  if (!val) return []
  if (Array.isArray(val)) return val
  return String(val)
    .split(/[,，]/)
    .map((s) => s.trim())
    .filter(Boolean)
}

function extractPlainText(md) {
  if (!md) return ''
  return md
    .replace(/<img[^>]*>/gi, '')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/[#*`>_-]/g, '')
    .replace(/\n+/g, '\n')
    .trim()
}

function extractFirstImage(md) {
  if (!md) return ''
  // Markdown image: ![alt](url)
  let m = md.match(/!\[[^\]]*\]\(([^)]+)\)/)
  if (m) return m[1].trim()
  // HTML image: <img src="url">
  m = md.match(/<img[^>]+src=["']([^"']+)["']/i)
  if (m) return m[1].trim()
  return ''
}

function extractTitle(md, fallback) {
  if (!md) return fallback || ''
  const lines = md
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean)
  // Prefer first Markdown heading
  for (const line of lines) {
    const titleMatch = line.match(/^#{1,3}\s+(.+)/)
    if (titleMatch) return titleMatch[1].trim()
  }
  // Fallback: first non-image line (avoid using image markdown as title)
  for (const line of lines) {
    if (/^!\[/.test(line) || /^<img/i.test(line)) continue
    const clean = line.replace(/[#*`>_-]/g, '').trim()
    if (clean) return clean
  }
  return fallback || ''
}

// Strip the leading title heading so the summary does not repeat the title
function stripTitleHeading(md) {
  if (!md) return ''
  return md.replace(/^#{1,3}\s+.+\n?/m, '')
}

function summary(text, len = 140) {
  if (!text) return ''
  const body = stripTitleHeading(text)
  const plain = extractPlainText(body)
  if (!plain) return ''
  if (plain.length <= len) return plain
  const head = plain.slice(0, len)
  const minLen = Math.floor(len * 0.4)
  const enders = ['。', '！', '？', '!', '?']
  const clauses = ['，', '、', '；', ',', ';']
  let cut = -1
  // 1. Sentence enders (include punctuation -> complete sentence)
  for (const e of enders) {
    const idx = head.lastIndexOf(e)
    if (idx >= minLen) {
      cut = idx + 1
      break
    }
  }
  // 2. Paragraph break
  if (cut < 0) {
    const idx = head.lastIndexOf('\n')
    if (idx >= minLen) cut = idx
  }
  // 3. Clause punctuation (exclude it for a cleaner ending)
  if (cut < 0) {
    for (const e of clauses) {
      const idx = head.lastIndexOf(e)
      if (idx >= minLen) {
        cut = idx
        break
      }
    }
  }
  // 4. Space (English word boundary)
  if (cut < 0) {
    const idx = head.lastIndexOf(' ')
    if (idx >= minLen) cut = idx
  }
  // Relax: fall back to the last boundary anywhere in the head
  if (cut < 0) {
    for (const e of [...enders, '\n', ...clauses, ' ']) {
      const idx = head.lastIndexOf(e)
      if (idx > 0) {
        cut = enders.includes(e) ? idx + 1 : idx
        break
      }
    }
  }
  // Last resort: hard cut
  if (cut <= 0) cut = len
  return plain.slice(0, cut).trim() + '…'
}

function dedupBrand(brand) {
  if (!brand) return ''
  const s = String(brand).trim()
  if (s.length <= 2) return s
  // Detect a repeated unit (e.g. "耐克耐克" -> "耐克", "ABCABC" -> "ABC")
  for (let unitLen = 1; unitLen <= Math.floor(s.length / 2); unitLen++) {
    if (s.length % unitLen === 0) {
      const unit = s.slice(0, unitLen)
      if (unit.repeat(s.length / unitLen) === s) return unit
    }
  }
  return s
}

// Hide the brand chip when the brand already appears in the title (avoid duplicate display)
function displayBrand(item) {
  const brand = dedupBrand(item.brand)
  if (!brand) return ''
  const title = extractTitle(item.content, item.title)
  if (title && title.includes(brand)) return ''
  return brand
}

function displayImage(item) {
  return item.imageUrl || extractFirstImage(item.content)
}

/* ---------- 案例封面生成（调用后台已配置的图片模型） ---------- */
const coverBusy = reactive({})
const coverError = reactive({})
const coverTried = reactive({})
const coverQueue = []
let coverRunning = 0
const COVER_CONCURRENCY = 2

async function generateCover(item, force = false) {
  coverError[item.id] = ''
  try {
    const url = await generateShowcaseCover(item.id, force)
    if (url) {
      item.imageUrl = url
      coverTried[item.id] = true
    }
  } catch (e) {
    coverError[item.id] = e?.message || '配图生成失败'
  } finally {
    coverBusy[item.id] = false
  }
}

function drainCoverQueue() {
  while (coverRunning < COVER_CONCURRENCY && coverQueue.length > 0) {
    const job = coverQueue.shift()
    coverRunning++
    generateCover(job.item, job.force).finally(() => {
      coverRunning--
      drainCoverQueue()
    })
  }
}

function requestCover(item, force = false) {
  if (!item || coverBusy[item.id]) return
  if (!authStore.isLoggedIn) {
    ElMessage.info('登录后可使用已配置的图片模型生成配图')
    return
  }
  coverBusy[item.id] = true
  coverQueue.push({ item, force })
  drainCoverQueue()
}

// 外部图片加载失败时，自动回退到后台模型生成
function onCoverError(item) {
  if (!authStore.isLoggedIn || coverTried[item.id] || coverBusy[item.id]) return
  coverTried[item.id] = true
  requestCover(item, true)
}

// 列表加载后，为前 6 个无图案例自动生成配图
function autoGenerateCovers(items) {
  if (!authStore.isLoggedIn) return
  items
    .filter((i) => !displayImage(i))
    .slice(0, 6)
    .forEach((item) => requestCover(item))
}

async function fetchList() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.platform) params.platform = query.platform
    if (query.type) params.type = query.type
    if (query.onlyFavorites) {
      // 收藏数据仅存在本地：拉取当前筛选下的全量案例后过滤收藏，再本地分页
      const res = await getShowcases({ ...params, current: 1, size: 500 })
      const all = (res.records || []).filter((item) => favoriteIds.value.has(item.id))
      // 取消收藏后当前页可能越界，自动回退到最后一页
      const maxPage = Math.max(1, Math.ceil(all.length / query.size))
      if (query.current > maxPage) query.current = maxPage
      const start = (query.current - 1) * query.size
      list.value = all.slice(start, start + query.size)
      total.value = all.length
    } else {
      const res = await getShowcases(params)
      list.value = res.records || []
      total.value = res.total || 0
    }
    autoGenerateCovers(list.value)
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function selectPlatform(p) {
  query.platform = p === '全部' ? '' : p
  query.current = 1
  query.type = ''
  query.onlyFavorites = false
  fetchList()
}

function handleTypeChange() {
  query.current = 1
  fetchList()
}

function toggleOnlyFavorites() {
  query.current = 1
  fetchList()
}

function handlePageChange(page) {
  query.current = page
  fetchList()
}

function handleSizeChange(size) {
  query.size = size
  query.current = 1
  fetchList()
}

// 按平台构造目标页面与最小必要预填参数，确保目标页表单可直接使用
function buildReuseTarget(item) {
  const title = extractTitle(item.content, item.title) || '案例复用'
  const tags = parseTags(item.tags)
  const hotTopic = tags[0] || title
  const plain = extractPlainText(item.content)
  if (item.platform === 'AI图片生成') {
    const imagePrompt = [
      title,
      hotTopic !== title ? `主题：${hotTopic}` : '',
      item.brand ? `品牌：${item.brand}` : ''
    ]
      .filter(Boolean)
      .join('，')
    return { path: '/ai-image', params: { imagePrompt } }
  }
  if (item.platform === 'AI视频生成') {
    const prompt = (plain ? plain.slice(0, 500) : title) + (item.brand ? `，品牌：${item.brand}` : '')
    return { path: '/ai-video', params: { prompt } }
  }
  if (item.platform === '数字人播报稿') {
    return { path: '/voice/tts', params: { text: plain ? plain.slice(0, 1000) : title } }
  }
  if (item.platform === '抖音' || item.platform === '快手') {
    return {
      path: '/video-script',
      params: { topic: title, platform: item.platform, hotTopic }
    }
  }
  return {
    path: '/generate',
    params: {
      platform: item.platform || '',
      brand: item.brand || '',
      hotTopic,
      userPrompt: plain.slice(0, 1000)
    }
  }
}

function reuseCase(item) {
  if (!item) return
  const target = buildReuseTarget(item)
  const prefill = encodePrefill({
    id: item.id,
    name: extractTitle(item.content, item.title) || '案例',
    source: 'showcase',
    params: target.params
  })
  router.push({ path: target.path, query: { prefill } })
  ElMessage.success('已复用案例参数，请前往创作页查看')
}

// 案例指标时间格式化
function formatMetricTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ').slice(0, 16)
}

// 案例详情弹窗
const detailVisible = ref(false)
const activeCase = ref(null)

function openDetail(item) {
  activeCase.value = item
  detailVisible.value = true
}

onMounted(fetchList)
</script>

<template>
  <div class="showcases-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">案例展示</h1>
        <p class="page-subtitle">真实案例拆解，从平台、品牌到创作参数，一键复用</p>
      </div>

      <div class="platform-tabs">
        <button
          v-for="p in platformTabs"
          :key="p"
          class="tab-item"
          :class="{ active: (p === '全部' && !query.platform) || query.platform === p }"
          @click="selectPlatform(p)"
        >
          {{ p }}
        </button>
      </div>

      <div class="filter-bar">
        <el-select
          v-model="query.type"
          placeholder="按类型筛选"
          clearable
          class="type-select"
          @change="handleTypeChange"
        >
          <el-option
            v-for="opt in typeOptions"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
        <button
          class="fav-toggle"
          :class="{ active: query.onlyFavorites }"
          @click="(query.onlyFavorites = !query.onlyFavorites), toggleOnlyFavorites()"
        >
          <svg
            viewBox="0 0 24 24"
            width="14"
            height="14"
            :fill="query.onlyFavorites ? 'currentColor' : 'none'"
            stroke="currentColor"
            stroke-width="2"
          >
            <path
              d="M20.84 4.61a5.5 5.5 0 00-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 00-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 000-7.78z"
            />
          </svg>
          <span>我的收藏</span>
        </button>
        <span class="result-count">共 {{ total }} 个案例</span>
      </div>

      <div v-loading="loading" class="case-grid">
        <div v-if="filteredList.length === 0 && !loading" class="empty-state">
          <div class="empty-illustration">
            <svg viewBox="0 0 120 120" width="88" height="88" fill="none">
              <rect x="22" y="30" width="76" height="60" rx="10" fill="#eef1ff" />
              <rect x="34" y="44" width="28" height="6" rx="3" fill="#c8d3fe" />
              <rect x="34" y="58" width="52" height="6" rx="3" fill="#dbe2fe" />
              <rect x="34" y="72" width="40" height="6" rx="3" fill="#dbe2fe" />
              <circle cx="86" cy="44" r="8" fill="#4D6BFE" opacity="0.6" />
            </svg>
          </div>
          <p class="empty-title">{{ query.onlyFavorites ? '暂无收藏案例' : '暂无案例' }}</p>
          <p class="empty-desc">
            {{
              query.onlyFavorites
                ? '点击卡片上的心形图标即可收藏案例'
                : query.type
                  ? '当前类型暂无案例，可切换其他类型'
                  : '请稍后再来查看，更多精彩案例正在路上'
            }}
          </p>
        </div>
        <div
          v-for="item in filteredList"
          :key="item.id"
          class="case-card"
          @click="openDetail(item)"
        >
          <div v-if="displayImage(item)" class="card-cover">
            <el-image
              :src="displayImage(item)"
              fit="cover"
              class="cover-img"
              @error="onCoverError(item)"
            >
              <!-- 封面加载失败时展示友好占位，避免直接暴露「加载失败」 -->
              <template #error>
                <div class="cover-error">
                  <div v-if="coverBusy[item.id]" class="cover-loading">
                    <span class="cover-spinner"></span>
                    <span>正在生成配图…</span>
                  </div>
                  <template v-else>
                    <span class="cover-error-text">封面暂不可用</span>
                    <button class="cover-gen-btn" @click.stop="requestCover(item, true)">
                      {{ coverError[item.id] ? '重新生成配图' : '生成配图' }}
                    </button>
                  </template>
                </div>
              </template>
            </el-image>
            <span class="type-badge">{{
              caseType(item) === 'image' ? '图片' : caseType(item) === 'video' ? '视频' : '文案'
            }}</span>
            <button
              class="cover-regen"
              title="重新生成配图"
              @click.stop="requestCover(item, true)"
            >
              {{ coverBusy[item.id] ? '生成中…' : '换图' }}
            </button>
          </div>
          <div v-else class="card-cover cover-placeholder">
            <div v-if="coverBusy[item.id]" class="cover-loading">
              <span class="cover-spinner"></span>
              <span>正在生成配图…</span>
            </div>
            <template v-else>
              <button class="cover-gen-btn" @click.stop="requestCover(item, true)">
                {{ coverError[item.id] ? '重新生成配图' : '生成配图' }}
              </button>
              <span class="cover-tip">
                {{ authStore.isLoggedIn ? '调用已配置的图片模型生成' : '登录后可生成配图' }}
              </span>
            </template>
          </div>
          <div class="card-body">
            <div class="card-top">
              <span class="card-platform">{{ item.platform }}</span>
              <span v-if="!displayImage(item)" class="type-badge type-badge-inline">{{
                caseType(item) === 'image' ? '图片' : caseType(item) === 'video' ? '视频' : '文案'
              }}</span>
              <span v-if="displayBrand(item)" class="card-brand">{{ displayBrand(item) }}</span>
            </div>
            <div class="card-title">{{ extractTitle(item.content, item.title) }}</div>
            <div class="card-summary">{{ summary(item.content) }}</div>
            <div v-if="parseTags(item.tags).length" class="card-tags">
              <span v-for="t in parseTags(item.tags)" :key="t" class="tag-chip">{{ t }}</span>
            </div>
            <div class="card-actions">
              <button class="reuse-btn" @click.stop="reuseCase(item)">一键复用参数 →</button>
              <button class="read-btn" @click.stop="openDetail(item)">阅读全文</button>
              <button
                class="fav-btn"
                :class="{ active: isFavorite(item) }"
                :title="isFavorite(item) ? '取消收藏' : '收藏案例'"
                @click.stop="toggleFavorite(item)"
              >
                <svg
                  viewBox="0 0 24 24"
                  width="16"
                  height="16"
                  :fill="isFavorite(item) ? 'currentColor' : 'none'"
                  stroke="currentColor"
                  stroke-width="2"
                >
                  <path
                    d="M20.84 4.61a5.5 5.5 0 00-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 00-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 000-7.78z"
                  />
                </svg>
              </button>
            </div>
          </div>
        </div>
      </div>

      <div v-if="total > 0" class="pagination">
        <el-pagination
          v-model:current-page="query.current"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[12, 24, 48]"
          layout="total, sizes, prev, pager, next"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <!-- 案例详情 -->
    <el-dialog
      v-model="detailVisible"
      title="案例详情"
      width="min(760px, 94vw)"
      class="case-detail-dialog resizable-dialog"
      top="6vh"
    >
      <template v-if="activeCase">
        <div class="detail-head">
          <div class="detail-platform">{{ activeCase.platform }}</div>
          <h2 class="detail-title">{{ extractTitle(activeCase.content, activeCase.title) }}</h2>
          <div class="detail-meta">
            <span v-if="displayBrand(activeCase)">品牌：{{ displayBrand(activeCase) }}</span>
            <span v-for="t in parseTags(activeCase.tags)" :key="t" class="detail-tag">{{ t }}</span>
          </div>
        </div>
        <!-- 案例真实指标：均来自现有案例字段，不做效果承诺 -->
        <div class="detail-metrics">
          <div class="metric-card">
            <span class="metric-label">案例平台</span>
            <span class="metric-value">{{ activeCase.platform || '-' }}</span>
          </div>
          <div class="metric-card">
            <span class="metric-label">品牌</span>
            <span class="metric-value">{{
              displayBrand(activeCase) || activeCase.brand || '-'
            }}</span>
          </div>
          <div class="metric-card">
            <span class="metric-label">内容字数</span>
            <span class="metric-value">{{ (activeCase.content || '').length }}</span>
          </div>
          <div class="metric-card">
            <span class="metric-label">发布时间</span>
            <span class="metric-value">{{ formatMetricTime(activeCase.createTime) }}</span>
          </div>
        </div>
        <div class="detail-body">
          <MarkdownRenderer :content="activeCase.content" />
        </div>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button
          type="primary"
          @click="reuseCase(activeCase); detailVisible = false"
          >复用该案例参数</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.showcases-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1200px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0;
}

.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin: 6px 0 0;
}

.platform-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 16px;
}

.tab-item {
  height: 34px;
  padding: 0 18px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-text-secondary);
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
}

.tab-item:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
}

.tab-item.active {
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
  border-color: var(--ds-primary);
  box-shadow: 0 8px 20px -8px rgba(77, 107, 254, 0.6);
}

.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 28px;
}

.type-select {
  width: 160px;
}

.result-count {
  margin-left: auto;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.fav-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 16px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-text-secondary);
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
}

.fav-toggle:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
}

.fav-toggle.active {
  color: #fff;
  background: linear-gradient(135deg, #f5576c, #ff7e8a);
  border-color: #f5576c;
  box-shadow: 0 8px 20px -8px rgba(245, 87, 108, 0.6);
}

.case-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 20px;
  min-height: 240px;
}

.empty-state {
  grid-column: 1 / -1;
  text-align: center;
  padding: 64px 24px;
  color: var(--ds-text-tertiary);
  font-size: 14px;
}

.empty-illustration {
  display: flex;
  justify-content: center;
  margin-bottom: 16px;
}

.empty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}

.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
  line-height: 1.6;
}

.case-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  transition: all 0.25s;
  cursor: pointer;
}

.case-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-3px);
}

.card-cover {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  background: var(--ds-bg-page);
  overflow: hidden;
}

.type-badge {
  position: absolute;
  top: 10px;
  left: 10px;
  padding: 2px 8px;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
  background: rgba(15, 18, 34, 0.6);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
  border-radius: 6px;
  pointer-events: none;
}

.type-badge-inline {
  position: static;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.cover-img {
  width: 100%;
  height: 100%;
  display: block;
}

.cover-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background:
    radial-gradient(circle at 20% 20%, rgba(212, 168, 87, 0.18), transparent 60%),
    linear-gradient(135deg, #faf6ea, #f3ece0);
  border-bottom: 1px dashed var(--ds-border);
}

.cover-error {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  background:
    radial-gradient(circle at 20% 20%, rgba(212, 168, 87, 0.18), transparent 60%),
    linear-gradient(135deg, #faf6ea, #f3ece0);
}

.cover-error-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.cover-gen-btn {
  padding: 7px 18px;
  border: 1px solid var(--ds-primary, #d4a857);
  border-radius: 999px;
  background: #fff;
  color: var(--ds-primary-dark, #8a5a2b);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.cover-gen-btn:hover {
  background: var(--ds-primary, #d4a857);
  color: #fff;
}

.cover-tip {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.cover-loading {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--ds-text-secondary);
}

.cover-spinner {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(212, 168, 87, 0.3);
  border-top-color: var(--ds-primary, #d4a857);
  border-radius: 50%;
  animation: cover-spin 0.8s linear infinite;
}

@keyframes cover-spin {
  to {
    transform: rotate(360deg);
  }
}

.cover-regen {
  position: absolute;
  top: 10px;
  right: 10px;
  padding: 3px 10px;
  border: none;
  border-radius: 6px;
  background: rgba(15, 18, 34, 0.6);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.2s;
}

.card-cover:hover .cover-regen {
  opacity: 1;
}

.card-body {
  padding: 16px 18px 18px;
  display: flex;
  flex-direction: column;
  flex: 1;
}

.card-top {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.card-platform {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
}

.card-brand {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.card-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-summary {
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
  flex: 1;
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 12px;
}

.tag-chip {
  font-size: 11px;
  color: var(--ds-text-secondary);
  background: var(--ds-bg-page);
  padding: 3px 8px;
  border-radius: 6px;
}

.card-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
}

.reuse-btn {
  flex: 1;
  padding: 8px 12px;
  border: 1px solid var(--ds-primary, #4d6bfe);
  border-radius: 8px;
  background: rgba(77, 107, 254, 0.06);
  color: var(--ds-primary, #4d6bfe);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.reuse-btn:hover {
  background: var(--ds-primary, #4d6bfe);
  color: #fff;
}

.read-btn {
  flex-shrink: 0;
  padding: 8px 10px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--ds-text-secondary);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.read-btn:hover {
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.08);
}

.fav-btn {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--ds-border);
  border-radius: 8px;
  background: #fff;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  transition: all 0.2s;
}

.fav-btn:hover {
  border-color: #f5576c;
  color: #f5576c;
}

.fav-btn.active {
  border-color: #f5576c;
  background: rgba(245, 87, 108, 0.1);
  color: #f5576c;
}

.pagination {
  margin-top: 32px;
  display: flex;
  justify-content: flex-end;
}

/* 案例详情弹窗 */
.detail-head {
  padding-bottom: 16px;
  border-bottom: 1px solid var(--ds-border);
  margin-bottom: 16px;
}

.detail-metrics {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-bottom: 16px;
}

.metric-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
}

.metric-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.metric-value {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 600px) {
  .detail-metrics {
    grid-template-columns: repeat(2, 1fr);
  }
}

.detail-platform {
  display: inline-block;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  padding: 3px 10px;
  border-radius: 6px;
  margin-bottom: 10px;
}

.detail-title {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 10px;
  line-height: 1.4;
}

.detail-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.detail-tag {
  padding: 2px 8px;
  border-radius: 6px;
  background: var(--ds-bg-page);
  color: var(--ds-text-secondary);
}

.detail-body {
  max-height: 62vh;
  overflow-y: auto;
  padding-right: 4px;
}

:global(.case-detail-dialog .el-dialog) {
  max-width: 94vw;
}

@media (max-width: 600px) {
  .card-actions {
    flex-wrap: wrap;
  }
  .reuse-btn {
    flex: 1 0 100%;
  }
}

@media (max-width: 960px) {
  .case-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 600px) {
  .case-grid {
    grid-template-columns: 1fr;
  }
}
</style>
