<script setup>
import { ref, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import { generatePrd, generateUserStories } from '../../api/prd'
import { toHtml } from '../../utils/markdown'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useAuthStore } from '../../store/auth'
import { downloadBlob, safeFileName } from '../../utils/download'

const { hasFeature, requireFeature } = useFeaturePermission()
const authStore = useAuthStore()

// 项目权限目录暂未配置 PRD 细粒度权限码，已登录即放行；
// 未登录走统一登录弹窗，若后续后台补充权限码则自动按权限校验。
const ensurePrdPermission = (code, label) => {
  if (!authStore.isLoggedIn) {
    return requireFeature(code, label)
  }
  if (hasFeature(code)) return true
  const hasPrdPermission = authStore.allPermissions.some((item) => String(item).includes('prd'))
  if (hasPrdPermission) return requireFeature(code, label)
  return true
}

const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('prd_generate')
    featureCost.value = res?.cost || 0
    // 仅依据功能是否全局开放；权限由 ensurePrdPermission 统一校验，避免权限目录缺失时误拦截
    featureEnabled.value = res?.enabled !== false
  } catch (e) {
    // 预估接口失败时不拦截，交由生成前的登录/权限校验兜底
    featureCost.value = 0
  }
}

fetchPoints()
fetchFeatureCost()

const form = reactive({
  idea: '',
  productType: '',
  targetUser: '',
  coreFeatures: '',
  // 任务类型由历史/模板回填，不参与接口请求
  taskType: ''
})

// prompt/text 等参数回填产品想法，detail 回填核心功能
useTemplatePrefill(form, {
  mapping: {
    prompt: 'idea',
    userPrompt: 'idea',
    imagePrompt: 'idea',
    topic: 'idea',
    hotTopic: 'idea',
    brand: 'idea',
    text: 'idea',
    detail: 'coreFeatures',
    taskType: 'taskType',
    platform: '__ignore__'
  },
  fallbackField: 'coreFeatures'
})

const loading = ref(false)
const result = ref(null)
const activeTab = ref('content')

const handleGenerate = async () => {
  if (!ensurePrdPermission('prd_generate', 'PRD生成')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.idea.trim()) {
    ElMessage.warning('请输入产品想法')
    return
  }
  loading.value = true
  result.value = null
  try {
    const data = await generatePrd({
      idea: form.idea,
      productType: form.productType,
      targetUser: form.targetUser,
      coreFeatures: form.coreFeatures
    })
    result.value = data
    saveHistory()
    ElMessage.success('PRD生成完成')
    fetchPoints()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '生成失败，请重试')
    }
  } finally {
    loading.value = false
  }
}

const handleGenerateUserStories = async () => {
  if (!ensurePrdPermission('prd_user_stories', '用户故事生成')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.idea.trim()) {
    ElMessage.warning('请输入产品想法')
    return
  }
  loading.value = true
  try {
    const data = await generateUserStories({
      idea: form.idea
    })
    if (!result.value) result.value = {}
    result.value.userStories = data
    saveHistory()
    activeTab.value = 'userStories'
    ElMessage.success('用户故事生成完成')
    fetchPoints()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '生成失败，请重试')
    }
  } finally {
    loading.value = false
  }
}

const copyText = (text) => {
  if (!text) {
    ElMessage.warning('当前 Tab 暂无可复制内容')
    return
  }
  navigator.clipboard
    .writeText(text)
    .then(() => {
      ElMessage.success('已复制到剪贴板')
    })
    .catch(() => {})
}

// 拼接用户故事文本
const buildUserStoriesText = () => {
  return (result.value?.userStories || [])
    .map((story, index) => {
      const lines = [`${story.id || `US-${index + 1}`} ${story.title || ''}`.trim()]
      if (story.priority) lines.push(`优先级：${story.priority}`)
      if (story.description) lines.push(`描述：${story.description}`)
      if (story.acceptanceCriteria) lines.push(`验收标准：${story.acceptanceCriteria}`)
      return lines.join('\n')
    })
    .join('\n\n')
}

// 拼接功能模块文本
const buildModulesText = () => {
  return (result.value?.modules || [])
    .map((module) => {
      const lines = [module.name || '']
      if (module.description) lines.push(module.description)
      if (module.features && module.features.length) {
        lines.push('核心功能：' + module.features.join('、'))
      }
      return lines.filter(Boolean).join('\n')
    })
    .join('\n\n')
}

// 复制当前 Tab 内容
const copyTab = (tab) => {
  const r = result.value || {}
  const textMap = {
    content: r.content || '',
    analysis: r.requirementAnalysis || '',
    userStories: buildUserStoriesText(),
    modules: buildModulesText(),
    flow: r.coreFlow || '',
    acceptance: r.acceptanceCriteria || ''
  }
  copyText(textMap[tab] || '')
}

const copyContent = () => copyTab('content')

// 拼接完整 PRD Markdown（用于下载）
const buildPrdMarkdown = () => {
  const r = result.value
  if (!r) return ''
  const parts = ['# ' + (r.title || '产品需求文档')]
  if (r.content) parts.push(r.content)
  if (r.requirementAnalysis) parts.push('## 需求分析\n' + r.requirementAnalysis)
  if (r.userStories && r.userStories.length) parts.push('## 用户故事\n' + buildUserStoriesText())
  if (r.modules && r.modules.length) parts.push('## 功能模块\n' + buildModulesText())
  if (r.coreFlow) parts.push('## 核心流程\n' + r.coreFlow)
  if (r.acceptanceCriteria) parts.push('## 验收标准\n' + r.acceptanceCriteria)
  return parts.join('\n\n')
}

const handleDownload = () => {
  const text = buildPrdMarkdown()
  if (!text) {
    ElMessage.warning('暂无可下载内容')
    return
  }
  const name = `${safeFileName(result.value?.title || 'PRD')}-${Date.now()}.md`
  downloadBlob(new Blob([text], { type: 'text/markdown;charset=utf-8' }), name)
  ElMessage.success('已下载 Markdown')
}

/* ---------- 本地历史（最近 5 次结果） ---------- */
const HISTORY_KEY = 'prd_generator_history'
const historyVisible = ref(false)
const historyList = ref([])

const readHistory = () => {
  try {
    const list = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
    return Array.isArray(list) ? list : []
  } catch (e) {
    return []
  }
}

const saveHistory = () => {
  if (!result.value) return
  const entry = { time: new Date().toLocaleString(), result: result.value }
  const list = [entry, ...readHistory()].slice(0, 5)
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(list))
  } catch (e) {
    /* localStorage 不可用时忽略 */
  }
  historyList.value = list
}

const openHistory = () => {
  historyList.value = readHistory()
  historyVisible.value = true
}

const restoreHistory = (item) => {
  result.value = item.result || null
  activeTab.value = 'content'
  historyVisible.value = false
  if (result.value) ElMessage.success('已恢复历史结果')
}

const priorityColor = (p) => {
  return p === '高' ? 'danger' : p === '中' ? 'warning' : 'info'
}
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">PRD生成器</h1>
        <p class="section-subtitle">输入产品想法，AI自动生成完整的需求文档和产品设计方案</p>
      </div>

      <div class="row">
        <div class="col-left">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">产品需求输入</span>
                <el-button size="small" text @click="openHistory">历史</el-button>
              </div>
            </template>

            <el-form label-position="top">
              <el-form-item label="产品想法" required>
                <el-input
                  v-model="form.idea"
                  type="textarea"
                  :rows="4"
                  placeholder="例如：开发一个在线教育平台，支持视频课程、直播互动、作业批改等功能"
                  maxlength="500"
                  show-word-limit
                />
              </el-form-item>

              <el-form-item label="产品类型">
                <el-select v-model="form.productType" placeholder="选择产品类型" clearable>
                  <el-option label="SaaS平台" value="SaaS" />
                  <el-option label="电商平台" value="电商" />
                  <el-option label="社交应用" value="社交" />
                  <el-option label="工具类" value="工具" />
                  <el-option label="内容平台" value="内容" />
                  <el-option label="金融科技" value="金融" />
                  <el-option label="医疗健康" value="医疗" />
                </el-select>
              </el-form-item>

              <el-form-item label="目标用户">
                <el-input
                  v-model="form.targetUser"
                  placeholder="例如：企业管理者、普通消费者、学生等"
                />
              </el-form-item>

              <el-form-item label="核心功能点">
                <el-input
                  v-model="form.coreFeatures"
                  type="textarea"
                  :rows="3"
                  placeholder="例如：用户注册登录、课程浏览、在线支付、学习进度追踪"
                />
              </el-form-item>
            </el-form>

            <div v-if="loading" class="loading-inline">
              <div class="spinner"></div>
              <span>AI正在生成PRD...</span>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="featureCost"
              feature-label="PRD生成"
              :enabled="featureEnabled"
            />

            <div class="action-row">
              <el-button
                type="primary"
                :loading="loading"
                :disabled="!featureEnabled"
                @click="handleGenerate"
                >生成PRD文档</el-button
              >
              <el-button
                :loading="loading"
                :disabled="!featureEnabled"
                @click="handleGenerateUserStories"
                >仅生成用户故事</el-button
              >
            </div>
          </el-card>
        </div>

        <div class="col-right">
          <el-card v-if="result" shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">{{ result.title || '产品需求文档' }}</span>
                <div class="header-actions">
                  <el-button size="small" text @click="copyContent">复制内容</el-button>
                  <el-button size="small" text @click="handleDownload">下载</el-button>
                  <el-button size="small" text @click="openHistory">历史</el-button>
                </div>
              </div>
            </template>

            <el-tabs v-model="activeTab" type="card">
              <el-tab-pane label="完整文档" name="content">
                <div class="tab-copy-bar">
                  <el-button size="small" text @click="copyTab('content')">复制本页</el-button>
                </div>
                <div class="markdown-body" v-html="toHtml(result.content || '')"></div>
              </el-tab-pane>

              <el-tab-pane label="需求分析" name="analysis">
                <div class="tab-copy-bar">
                  <el-button size="small" text @click="copyTab('analysis')">复制本页</el-button>
                </div>
                <div
                  class="analysis-content"
                  v-html="toHtml(result.requirementAnalysis || '')"
                ></div>
              </el-tab-pane>

              <el-tab-pane label="用户故事" name="userStories">
                <div class="tab-copy-bar">
                  <el-button size="small" text @click="copyTab('userStories')">复制本页</el-button>
                </div>
                <div v-if="result.userStories && result.userStories.length" class="stories-list">
                  <div v-for="story in result.userStories" :key="story.id" class="story-item">
                    <div class="story-header">
                      <span class="story-id">{{ story.id }}</span>
                      <el-tag :type="priorityColor(story.priority)" size="small">{{
                        story.priority
                      }}</el-tag>
                    </div>
                    <div class="story-title">{{ story.title }}</div>
                    <div class="story-desc">{{ story.description }}</div>
                    <div v-if="story.acceptanceCriteria" class="story-ac">
                      <span class="ac-label">验收标准：</span>
                      <span>{{ story.acceptanceCriteria }}</span>
                    </div>
                  </div>
                </div>
                <div v-else class="empty-hint">暂无用户故事数据</div>
              </el-tab-pane>

              <el-tab-pane label="功能模块" name="modules">
                <div class="tab-copy-bar">
                  <el-button size="small" text @click="copyTab('modules')">复制本页</el-button>
                </div>
                <div v-if="result.modules && result.modules.length" class="modules-list">
                  <div v-for="module in result.modules" :key="module.name" class="module-item">
                    <div class="module-name">{{ module.name }}</div>
                    <div class="module-desc">{{ module.description }}</div>
                    <div v-if="module.features && module.features.length" class="module-features">
                      <span v-for="(f, i) in module.features" :key="i" class="feature-tag">{{
                        f
                      }}</span>
                    </div>
                  </div>
                </div>
                <div v-else class="empty-hint">暂无功能模块数据</div>
              </el-tab-pane>

              <el-tab-pane label="核心流程" name="flow">
                <div class="tab-copy-bar">
                  <el-button size="small" text @click="copyTab('flow')">复制本页</el-button>
                </div>
                <div class="flow-content" v-html="toHtml(result.coreFlow || '')"></div>
              </el-tab-pane>

              <el-tab-pane label="验收标准" name="acceptance">
                <div class="tab-copy-bar">
                  <el-button size="small" text @click="copyTab('acceptance')">复制本页</el-button>
                </div>
                <div
                  class="acceptance-content"
                  v-html="toHtml(result.acceptanceCriteria || '')"
                ></div>
              </el-tab-pane>
            </el-tabs>
          </el-card>

          <el-card v-else shadow="never" class="panel-card empty-card">
            <div class="empty-state">
              <div class="empty-icon">📝</div>
              <div class="empty-title">开始创建PRD</div>
              <div class="empty-desc">输入产品想法，AI将为您生成完整的需求文档</div>
            </div>
          </el-card>
        </div>
      </div>
    </div>

    <!-- 本地历史结果 -->
    <el-dialog v-model="historyVisible" title="最近结果（最多 5 条）" width="min(640px, 94vw)">
      <div v-if="!historyList.length" class="empty-hint">暂无历史记录</div>
      <div v-else class="stories-list">
        <div v-for="(item, i) in historyList" :key="i" class="story-item">
          <div class="story-header">
            <span class="story-id">#{{ i + 1 }}</span>
            <span class="story-desc">{{ item.time }}</span>
            <el-button link type="primary" size="small" @click="restoreHistory(item)"
              >恢复</el-button
            >
          </div>
          <div class="story-title">{{ item.result?.title || '产品需求文档' }}</div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.office-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}
.page-inner {
  max-width: 1100px;
  margin: 0 auto;
}
.section-header {
  margin-bottom: 24px;
  animation: fadeInUp 0.5s ease both;
}
.section-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.panel-card {
  border-radius: 16px;
  border: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow);
}
.panel-card :deep(.el-card__header) {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border);
}
.panel-card :deep(.el-card__body) {
  padding: 24px;
}
.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.loading-inline {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 0;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}
.spinner {
  width: 16px;
  height: 16px;
  border: 2px solid var(--ds-border);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.action-row {
  display: flex;
  gap: 8px;
  margin-top: 16px;
}
@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}

.col-left,
.col-right {
  min-width: 0;
}

@media (max-width: 1024px) {
  .row {
    grid-template-columns: 1fr;
  }
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.tab-copy-bar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 8px;
}

.markdown-body {
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
}

.markdown-body h1,
.markdown-body h2,
.markdown-body h3,
.markdown-body h4 {
  margin: 16px 0 8px;
  font-weight: 600;
}

.markdown-body h1 {
  font-size: 20px;
}
.markdown-body h2 {
  font-size: 18px;
}
.markdown-body h3 {
  font-size: 16px;
}

.markdown-body p {
  margin: 8px 0;
}
.markdown-body ul,
.markdown-body ol {
  padding-left: 20px;
  margin: 8px 0;
}
.markdown-body li {
  margin: 4px 0;
}

.analysis-content,
.flow-content,
.acceptance-content {
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text-secondary);
}

.stories-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.story-item {
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: 10px;
}

.story-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.story-id {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
}

.story-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 4px;
}

.story-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.story-ac {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--ds-border);
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.ac-label {
  font-weight: 600;
}

.modules-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.module-item {
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: 10px;
}

.module-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 4px;
}

.module-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  margin-bottom: 8px;
}

.module-features {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.feature-tag {
  font-size: 12px;
  padding: 2px 8px;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  border-radius: 4px;
}

.empty-hint {
  text-align: center;
  padding: 32px;
  color: var(--ds-text-tertiary);
}

.empty-card {
  border-style: dashed;
}

.empty-state {
  text-align: center;
  padding: 60px 20px;
}

.empty-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.empty-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary);
}
</style>
