<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { CircleCheckFilled } from '@element-plus/icons-vue'
import {
  createHelpTicket,
  getFaqs,
  getMyHelpTickets,
  getTutorials,
  searchHelp
} from '../../api/help'
import { useAuthStore } from '../../store/auth'
import SkeletonCard from '../../components/SkeletonCard.vue'

const router = useRouter()
const authStore = useAuthStore()

// 顶部搜索关键词
const keyword = ref('')
// 当前激活的 Tab
const activeTab = ref('faq')
// 加载状态
const loading = ref(false)
// FAQ 数据：按分类组织
const faqMap = ref({})
// 教程列表
const tutorials = ref([])
// 搜索结果
const searchResult = ref(null)
// 当前选中的分类（左侧导航）
const activeCategory = ref('')
// 折叠面板展开项
const activeNames = ref([])

// FAQ 分类列表
const categories = computed(() => Object.keys(faqMap.value))

// 当前 Tab 是否处于搜索结果展示
const isSearching = computed(() => !!searchResult.value && keyword.value.trim() !== '')

// 搜索结果中匹配到的 FAQ
const searchedFaqs = computed(() => {
  if (!searchResult.value) return []
  // 搜索结果返回扁平列表，重新按分类分组
  const list = searchResult.value.faqs || []
  const map = {}
  list.forEach((f) => {
    if (!map[f.category]) map[f.category] = []
    map[f.category].push(f)
  })
  return Object.entries(map).map(([category, items]) => ({ category, items }))
})

// 搜索结果中匹配到的教程
const searchedTutorials = computed(() =>
  searchResult.value ? searchResult.value.tutorials || [] : []
)

// 快速入门步骤（每步可直接进入对应功能）
const quickStartSteps = [
  {
    icon: '1',
    title: '注册与登录',
    desc: '完成账号注册并登录，进入工作台查看各模块入口。',
    path: '/profile'
  },
  {
    icon: '2',
    title: '配置大模型',
    desc: '在内容生成页选择可用大模型与图片模型，系统将按需调用。',
    path: '/generate'
  },
  {
    icon: '3',
    title: '生成第一篇内容',
    desc: '选择平台、填写品牌与热点，一键生成营销文案与配图。',
    path: '/generate'
  },
  {
    icon: '4',
    title: '查看任务历史',
    desc: '在任务中心查看生成结果、复用参数或提交反馈。',
    path: '/history'
  },
  {
    icon: '5',
    title: '搭建智能客服',
    desc: '上传知识库文档，配置专属 AI 客服，自动回答用户问题。',
    path: '/chatbot/kb'
  },
  {
    icon: '6',
    title: '数据分析与报表',
    desc: '用自然语言查询数据，自动生成图表与智能报表。',
    path: '/data/query'
  }
]

// 进入快速入门步骤对应功能
function goStep(step) {
  if (step && step.path) router.push(step.path)
}

// ========== 工单 ==========
const ticketVisible = ref(false)
const ticketSubmitting = ref(false)
const ticketResult = ref(null)
const ticketForm = reactive({ title: '', description: '', contact: '' })

const myTicketsVisible = ref(false)
const myTicketsLoading = ref(false)
const myTickets = ref([])
const myTicketsError = ref('')

const TICKET_STATUS = {
  pending: { text: '待处理', type: 'warning' },
  processing: { text: '处理中', type: 'primary' },
  resolved: { text: '已解决', type: 'success' }
}

function ticketStatusInfo(status) {
  return TICKET_STATUS[status] || { text: status || '-', type: 'info' }
}

// 打开提交工单弹窗：未登录先登录，避免填完才提示
function openTicketDialog() {
  if (!authStore.isLoggedIn) {
    ElMessage.warning('提交工单需要先登录')
    authStore.openAuthModal('login', '/help')
    return
  }
  ticketForm.title = ''
  ticketForm.description = ''
  ticketForm.contact = ''
  ticketResult.value = null
  ticketVisible.value = true
}

async function handleSubmitTicket() {
  if (!ticketForm.title.trim()) {
    ElMessage.warning('请填写问题标题')
    return
  }
  if (!ticketForm.description.trim()) {
    ElMessage.warning('请填写问题描述')
    return
  }
  ticketSubmitting.value = true
  try {
    const res = await createHelpTicket({
      title: ticketForm.title.trim(),
      description: ticketForm.description.trim(),
      contact: ticketForm.contact.trim()
    })
    ticketResult.value = res
    ElMessage.success(`工单已提交，工单号 ${res?.ticketNo || ''}`)
  } catch (e) {
    /* 错误提示由请求拦截器统一处理 */
  } finally {
    ticketSubmitting.value = false
  }
}

async function openMyTickets() {
  if (!authStore.isLoggedIn) {
    ElMessage.warning('查看工单需要先登录')
    authStore.openAuthModal('login', '/help')
    return
  }
  myTicketsVisible.value = true
  myTicketsLoading.value = true
  myTicketsError.value = ''
  try {
    const res = await getMyHelpTickets()
    myTickets.value = Array.isArray(res) ? res : []
  } catch (e) {
    myTickets.value = []
    myTicketsError.value = e?.message || '工单加载失败，请稍后重试'
  } finally {
    myTicketsLoading.value = false
  }
}

function formatTicketTime(val) {
  if (!val) return '-'
  return String(val).replace('T', ' ').slice(0, 16)
}

// 教程视频弹窗
const videoDialog = ref(false)
const currentVideo = ref(null)

// 加载 FAQ 与教程
async function loadData() {
  loading.value = true
  try {
    const [faqs, tuts] = await Promise.all([getFaqs(), getTutorials()])
    faqMap.value = faqs || {}
    tutorials.value = tuts || []
    // 默认选中第一个分类
    if (categories.value.length && !activeCategory.value) {
      activeCategory.value = categories.value[0]
    }
  } catch (e) {
    faqMap.value = {}
    tutorials.value = []
  } finally {
    loading.value = false
  }
}

// 执行搜索
async function handleSearch() {
  const kw = keyword.value.trim()
  if (!kw) {
    searchResult.value = null
    return
  }
  loading.value = true
  try {
    searchResult.value = await searchHelp(kw)
    // 若 FAQ 命中则自动切到 FAQ Tab
    if ((searchResult.value.faqs || []).length) {
      activeTab.value = 'faq'
    } else if ((searchResult.value.tutorials || []).length) {
      activeTab.value = 'tutorial'
    }
  } catch (e) {
    searchResult.value = null
  } finally {
    loading.value = false
  }
}

// 清除搜索
function clearSearch() {
  keyword.value = ''
  searchResult.value = null
}

// 选择分类（左侧导航跳转）
function selectCategory(cat) {
  activeCategory.value = cat
  activeTab.value = 'faq'
  // 滚动到对应折叠面板
  const idx = categories.value.indexOf(cat)
  if (idx >= 0) {
    activeNames.value = [cat]
    setTimeout(() => {
      const el = document.getElementById('faq-group-' + idx)
      if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }, 50)
  }
}

// 点击教程播放
function playTutorial(t) {
  currentVideo.value = t
  videoDialog.value = true
}

// 格式化时长
function formatDuration(sec) {
  if (!sec && sec !== 0) return '--'
  const m = Math.floor(sec / 60)
  const s = sec % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

onMounted(() => {
  activeNames.value = ['账号与登录']
  loadData()
})
</script>

<template>
  <div class="help-page">
    <!-- 顶部 Hero 搜索区 -->
    <section class="hero">
      <div class="hero-inner">
        <h1 class="hero-title">帮助中心</h1>
        <p class="hero-subtitle">搜索常见问题、视频教程与快速入门指南，获取你需要的全部答案</p>
        <div class="search-box">
          <el-input
            v-model="keyword"
            placeholder="输入关键词搜索 FAQ 与教程，如：如何生成配图"
            size="large"
            clearable
            @keyup.enter="handleSearch"
            @clear="clearSearch"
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
        <div class="ticket-bar">
          <span class="ticket-tip">没有找到答案？</span>
          <el-button plain size="small" @click="openTicketDialog">提交工单</el-button>
          <el-button link size="small" @click="openMyTickets">我的工单</el-button>
        </div>
      </div>
    </section>

    <div class="body-wrap">
      <!-- 左侧分类导航 -->
      <aside class="side-nav">
        <div class="side-title">FAQ 分类</div>
        <ul class="side-list">
          <li
            v-for="cat in categories"
            :key="cat"
            class="side-item"
            :class="{ active: activeCategory === cat }"
            @click="selectCategory(cat)"
          >
            <span class="side-dot"></span>
            <span class="side-text">{{ cat }}</span>
            <span class="side-count">{{ (faqMap[cat] || []).length }}</span>
          </li>
        </ul>
      </aside>

      <!-- 右侧内容区 -->
      <main class="content">
        <el-tabs v-model="activeTab" class="help-tabs">
          <!-- Tab1: FAQ -->
          <el-tab-pane label="常见问题" name="faq">
            <div v-if="loading" class="skeleton-grid">
              <SkeletonCard v-for="i in 4" :key="i" :rows="3" :loading="true" />
            </div>

            <template v-else>
              <!-- 搜索结果 -->
              <div v-if="isSearching">
                <div v-if="searchedFaqs.length === 0" class="empty">
                  <p class="empty-title">未找到匹配的 FAQ</p>
                  <p class="empty-desc">试试更换关键词，或前往视频教程查看</p>
                </div>
                <el-collapse v-else v-model="activeNames" class="faq-collapse">
                  <el-collapse-item
                    v-for="(group, gi) in searchedFaqs"
                    :id="'faq-search-' + gi"
                    :key="group.category"
                    :name="group.category"
                  >
                    <template #title>
                      <span class="cat-badge">{{ group.category }}</span>
                      <span class="cat-count">{{ group.items.length }} 条</span>
                    </template>
                    <div v-for="(f, fi) in group.items" :key="fi" class="faq-item">
                      <div class="faq-q">
                        <span class="q-icon">Q</span>
                        <span>{{ f.question }}</span>
                      </div>
                      <div class="faq-a">{{ f.answer }}</div>
                    </div>
                  </el-collapse-item>
                </el-collapse>
              </div>

              <!-- 全量 FAQ -->
              <el-collapse v-else v-model="activeNames" class="faq-collapse">
                <el-collapse-item
                  v-for="(items, cat, gi) in faqMap"
                  :id="'faq-group-' + gi"
                  :key="cat"
                  :name="cat"
                >
                  <template #title>
                    <span class="cat-badge">{{ cat }}</span>
                    <span class="cat-count">{{ items.length }} 条</span>
                  </template>
                  <div v-for="(f, fi) in items" :key="fi" class="faq-item">
                    <div class="faq-q">
                      <span class="q-icon">Q</span>
                      <span>{{ f.question }}</span>
                    </div>
                    <div class="faq-a">{{ f.answer }}</div>
                  </div>
                </el-collapse-item>
              </el-collapse>
            </template>
          </el-tab-pane>

          <!-- Tab2: 视频教程 -->
          <el-tab-pane label="视频教程" name="tutorial">
            <div v-if="loading" class="skeleton-grid">
              <SkeletonCard v-for="i in 6" :key="i" :rows="2" :loading="true" />
            </div>

            <template v-else>
              <!-- 搜索结果 -->
              <div v-if="isSearching">
                <div v-if="searchedTutorials.length === 0" class="empty">
                  <p class="empty-title">未找到匹配的教程</p>
                  <p class="empty-desc">试试更换关键词</p>
                </div>
                <div v-else class="tutorial-grid">
                  <div
                    v-for="(t, i) in searchedTutorials"
                    :key="i"
                    class="tutorial-card"
                    @click="playTutorial(t)"
                  >
                    <div class="tutorial-cover">
                      <span class="play-btn">
                        <svg viewBox="0 0 24 24" width="28" height="28" fill="currentColor">
                          <path d="M8 5v14l11-7z" />
                        </svg>
                      </span>
                      <span class="duration">{{ formatDuration(t.duration) }}</span>
                    </div>
                    <div class="tutorial-body">
                      <div class="tutorial-cat">{{ t.category }}</div>
                      <div class="tutorial-title">{{ t.title }}</div>
                      <div class="tutorial-desc">{{ t.description }}</div>
                    </div>
                  </div>
                </div>
              </div>

              <!-- 全量教程 -->
              <div v-else class="tutorial-grid">
                <div
                  v-for="(t, i) in tutorials"
                  :key="i"
                  class="tutorial-card"
                  @click="playTutorial(t)"
                >
                  <div class="tutorial-cover">
                    <span class="play-btn">
                      <svg viewBox="0 0 24 24" width="28" height="28" fill="currentColor">
                        <path d="M8 5v14l11-7z" />
                      </svg>
                    </span>
                    <span class="duration">{{ formatDuration(t.duration) }}</span>
                  </div>
                  <div class="tutorial-body">
                    <div class="tutorial-cat">{{ t.category }}</div>
                    <div class="tutorial-title">{{ t.title }}</div>
                    <div class="tutorial-desc">{{ t.description }}</div>
                  </div>
                </div>
              </div>
            </template>
          </el-tab-pane>

          <!-- Tab3: 快速入门 -->
          <el-tab-pane label="快速入门" name="guide">
            <div class="guide-grid">
              <div
                v-for="(s, i) in quickStartSteps"
                :key="i"
                class="guide-card guide-card-link"
                @click="goStep(s)"
              >
                <div class="guide-step">
                  <span class="step-num">{{ s.icon }}</span>
                  <span v-if="i < quickStartSteps.length - 1" class="step-line"></span>
                </div>
                <div class="guide-content">
                  <div class="guide-title">{{ s.title }}</div>
                  <div class="guide-desc">{{ s.desc }}</div>
                  <span class="guide-link">前往功能 →</span>
                </div>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </main>
    </div>

    <!-- 提交工单弹窗 -->
    <el-dialog v-model="ticketVisible" title="提交工单" width="min(560px, 94vw)">
      <template v-if="!ticketResult">
        <el-form label-width="90px">
          <el-form-item label="问题标题" required>
            <el-input
              v-model="ticketForm.title"
              maxlength="100"
              show-word-limit
              placeholder="用一句话概括问题，例如：AI 图片生成失败"
            />
          </el-form-item>
          <el-form-item label="问题描述" required>
            <el-input
              v-model="ticketForm.description"
              type="textarea"
              :rows="5"
              maxlength="2000"
              show-word-limit
              placeholder="请描述操作步骤、报错信息与期望结果，便于快速定位"
            />
          </el-form-item>
          <el-form-item label="联系方式">
            <el-input
              v-model="ticketForm.contact"
              maxlength="100"
              placeholder="选填：邮箱或手机号，便于处理人联系你"
            />
          </el-form-item>
        </el-form>
      </template>
      <div v-else class="ticket-success">
        <el-icon class="success-icon"><CircleCheckFilled /></el-icon>
        <div class="success-title">工单提交成功</div>
        <div class="success-no">工单号：{{ ticketResult.ticketNo }}</div>
        <div class="success-desc">
          我们会在 1 个工作日内处理，可随时在「我的工单」查看进度与回复。
        </div>
      </div>
      <template #footer>
        <template v-if="!ticketResult">
          <el-button @click="ticketVisible = false">取消</el-button>
          <el-button type="primary" :loading="ticketSubmitting" @click="handleSubmitTicket"
            >提交工单</el-button
          >
        </template>
        <template v-else>
          <el-button @click="ticketVisible = false">关闭</el-button>
          <el-button type="primary" @click="ticketVisible = false; openMyTickets()"
            >查看我的工单</el-button
          >
        </template>
      </template>
    </el-dialog>

    <!-- 我的工单弹窗 -->
    <el-dialog v-model="myTicketsVisible" title="我的工单" width="min(680px, 94vw)">
      <el-alert
        v-if="myTicketsError"
        type="error"
        :closable="false"
        show-icon
        :title="myTicketsError"
      >
        <template #default>
          <el-button link type="primary" size="small" @click="openMyTickets">重新加载</el-button>
        </template>
      </el-alert>
      <div v-loading="myTicketsLoading">
        <el-empty
          v-if="!myTicketsLoading && !myTicketsError && myTickets.length === 0"
          description="还没有提交过工单"
        />
        <div v-for="t in myTickets" :key="t.id" class="ticket-item">
          <div class="ticket-item-head">
            <span class="ticket-item-title">{{ t.title }}</span>
            <el-tag :type="ticketStatusInfo(t.status).type" size="small">
              {{ ticketStatusInfo(t.status).text }}
            </el-tag>
          </div>
          <div class="ticket-item-meta">
            {{ t.ticketNo }} · 提交于 {{ formatTicketTime(t.createdAt) }}
          </div>
          <div class="ticket-item-desc">{{ t.description }}</div>
          <div v-if="t.reply" class="ticket-item-reply">
            <span class="reply-label">处理回复：</span>{{ t.reply }}
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="myTicketsVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 视频播放弹窗 -->
    <el-dialog v-model="videoDialog" :title="currentVideo?.title" width="min(720px, 94vw)" class="resizable-dialog" destroy-on-close>
      <div class="video-wrap">
        <video
          v-if="currentVideo"
          :src="currentVideo.videoUrl"
          controls
          autoplay
          class="video-player"
        ></video>
        <div class="video-meta">
          <span class="video-cat">{{ currentVideo?.category }}</span>
          <span class="video-dur">时长：{{ formatDuration(currentVideo?.duration) }}</span>
        </div>
        <p class="video-desc">{{ currentVideo?.description }}</p>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.help-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
}

/* Hero 搜索区 */
.hero {
  padding: 56px 24px 40px;
  background: radial-gradient(70% 120% at 50% 0%, rgba(77, 107, 254, 0.16), transparent 70%),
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
  font-size: 34px;
  font-weight: 800;
  color: var(--ds-text);
  margin: 0 0 10px;
  letter-spacing: -0.02em;
}

.hero-subtitle {
  font-size: 15px;
  color: var(--ds-text-secondary);
  margin: 0 0 28px;
  line-height: 1.6;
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

.ticket-bar {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-top: 14px;
}

.ticket-tip {
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

/* 工单弹窗 */
.ticket-success {
  text-align: center;
  padding: 24px 8px;
}
.success-icon {
  font-size: 48px;
  color: #10b981;
}
.success-title {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 12px 0 6px;
}
.success-no {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-primary, #4d6bfe);
  margin-bottom: 8px;
}
.success-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}
.ticket-item {
  padding: 14px 0;
  border-bottom: 1px solid var(--ds-border);
}
.ticket-item:last-child {
  border-bottom: none;
}
.ticket-item-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.ticket-item-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}
.ticket-item-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin: 6px 0;
}
.ticket-item-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
  white-space: pre-wrap;
}
.ticket-item-reply {
  margin-top: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--ds-bg-page, #f9fafb);
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}
.reply-label {
  font-weight: 600;
  color: var(--ds-text);
}

/* 主体布局 */
.body-wrap {
  max-width: 1200px;
  margin: 0 auto;
  padding: 28px 24px 64px;
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 28px;
  align-items: start;
}

/* 左侧导航 */
.side-nav {
  position: sticky;
  top: 88px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 18px 14px;
  box-shadow: var(--ds-shadow);
}

.side-title {
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-text-tertiary);
  text-transform: uppercase;
  letter-spacing: 0.08em;
  padding: 0 8px 12px;
  border-bottom: 1px solid var(--ds-border);
}

.side-list {
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
}

.side-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
  font-size: 13px;
  color: var(--ds-text-secondary);
}

.side-item:hover {
  background: rgba(77, 107, 254, 0.06);
  color: var(--ds-primary);
}

.side-item.active {
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.12), rgba(18, 194, 194, 0.08));
  color: var(--ds-primary);
  font-weight: 600;
}

.side-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-border-strong);
  flex-shrink: 0;
}

.side-item.active .side-dot {
  background: var(--ds-primary);
  box-shadow: 0 0 0 3px rgba(77, 107, 254, 0.18);
}

.side-text {
  flex: 1;
}

.side-count {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  background: var(--ds-bg-page);
  padding: 1px 7px;
  border-radius: 8px;
}

/* 内容区 */
.help-tabs :deep(.el-tabs__header) {
  margin-bottom: 20px;
}

.help-tabs :deep(.el-tabs__item) {
  font-size: 15px;
  font-weight: 600;
}

/* FAQ 折叠面板 */
.faq-collapse {
  border: none;
}

.faq-collapse :deep(.el-collapse-item__header) {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 0 16px;
  margin-bottom: 10px;
  font-weight: 600;
  height: 52px;
}

.faq-collapse :deep(.el-collapse-item__wrap) {
  border: none;
}

.faq-collapse :deep(.el-collapse-item__content) {
  padding-bottom: 8px;
}

.cat-badge {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
}

.cat-count {
  margin-left: 10px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  background: var(--ds-bg-page);
  padding: 2px 9px;
  border-radius: 8px;
}

.faq-item {
  padding: 14px 16px;
  margin: 0 0 10px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  transition: var(--ds-transition);
}

.faq-item:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.faq-q {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.q-icon {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: 7px;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.faq-a {
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
  padding-left: 32px;
}

/* 教程网格 */
.tutorial-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
}

.tutorial-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  overflow: hidden;
  cursor: pointer;
  transition: var(--ds-transition);
}

.tutorial-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-3px);
}

.tutorial-cover {
  position: relative;
  aspect-ratio: 16 / 9;
  background: linear-gradient(135deg, #1a1f3a, #2d3561);
  display: flex;
  align-items: center;
  justify-content: center;
}

.play-btn {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.92);
  color: var(--ds-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  transition: var(--ds-transition);
  box-shadow: 0 8px 24px -6px rgba(0, 0, 0, 0.4);
}

.tutorial-card:hover .play-btn {
  transform: scale(1.1);
  background: var(--ds-primary);
  color: #fff;
}

.duration {
  position: absolute;
  bottom: 10px;
  right: 10px;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
  background: rgba(15, 18, 34, 0.7);
  backdrop-filter: blur(8px);
  padding: 3px 8px;
  border-radius: 6px;
}

.tutorial-body {
  padding: 14px 16px 16px;
}

.tutorial-cat {
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  display: inline-block;
  padding: 2px 8px;
  border-radius: 6px;
  margin-bottom: 8px;
}

.tutorial-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 6px;
  line-height: 1.4;
}

.tutorial-desc {
  font-size: 12px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 快速入门 */
.guide-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
}

.guide-card {
  display: flex;
  gap: 16px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 18px;
  transition: var(--ds-transition);
}

.guide-card-link {
  cursor: pointer;
}

.guide-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.guide-step {
  position: relative;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.step-num {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-accent));
  color: #fff;
  font-size: 15px;
  font-weight: 800;
  font-family: var(--ds-font-display);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 16px -6px rgba(77, 107, 254, 0.6);
}

.step-line {
  width: 2px;
  flex: 1;
  margin-top: 8px;
  background: linear-gradient(180deg, var(--ds-primary-light), transparent);
  min-height: 24px;
}

.guide-content {
  padding-top: 4px;
}

.guide-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 6px;
}

.guide-desc {
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
}

.guide-link {
  display: inline-block;
  margin-top: 8px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
}

/* 骨架网格 */
.skeleton-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
}

/* 空状态 */
.empty {
  text-align: center;
  padding: 56px 24px;
  color: var(--ds-text-tertiary);
}

.empty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}

.empty-desc {
  font-size: 13px;
  margin: 0;
}

/* 视频弹窗 */
.video-wrap {
  padding: 0 4px;
}

.video-player {
  width: 100%;
  border-radius: 12px;
  background: #000;
  aspect-ratio: 16 / 9;
}

.video-meta {
  display: flex;
  gap: 12px;
  margin-top: 14px;
  font-size: 12px;
}

.video-cat {
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 600;
}

.video-dur {
  color: var(--ds-text-tertiary);
}

.video-desc {
  margin: 12px 0 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
}

/* 响应式 */
@media (max-width: 960px) {
  .body-wrap {
    grid-template-columns: 1fr;
  }
  .side-nav {
    position: static;
  }
  .tutorial-grid,
  .guide-grid,
  .skeleton-grid {
    grid-template-columns: 1fr;
  }
}
</style>
