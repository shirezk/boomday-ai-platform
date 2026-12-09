<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { streamGenerate } from '../../api/streamGenerate'
import { getLlmModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { saveDraft } from '../../api/draft'
import { downloadBlob, safeFileName } from '../../utils/download'
import { useAuthStore } from '../../store/auth'
import PointsEstimate from '../../components/PointsEstimate.vue'
import PublishPanel from './PublishPanel.vue'

const authStore = useAuthStore()

const form = reactive({
  brand: '',
  platform: '',
  llmModel: '',
  hotTopic: '',
  userPrompt: '',
  enableBrandSearch: true
})

// 平台选项按账号实际权限动态生成，非内容平台（图片/视频）不计入
const NON_TEXT_PLATFORMS = ['AI图片生成', 'AI视频生成', 'AI视频Agent', 'AI短视频工作室']
const platformOptions = computed(() => {
  const set = new Set()
  for (const opt of authStore.platformPermissions || []) {
    if (opt && opt.platform && !NON_TEXT_PLATFORMS.includes(opt.platform)) {
      set.add(opt.platform)
    }
  }
  return Array.from(set)
})

watch(
  platformOptions,
  (list) => {
    if (!list.length) {
      form.platform = ''
      return
    }
    if (!list.includes(form.platform)) form.platform = list[0]
  },
  { immediate: true }
)

const modelOptions = ref([])
const modelsLoading = ref(false)
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

const running = ref(false)
const savingDraft = ref(false)
const content = ref('')
// 上一次成功生成的文案：本次失败时恢复展示
const lastSuccessContent = ref('')
const taskId = ref('')
const errorMessage = ref('')
const brandSearchSources = ref([])
const outputRef = ref(null)
let controller = null

const canStart = computed(
  () => form.brand.trim().length > 0 && !!form.platform && !!form.llmModel
)
const currentModel = computed(() => modelOptions.value.find((m) => m.code === form.llmModel))
const charCount = computed(() => content.value.length)

async function loadModels() {
  modelsLoading.value = true
  try {
    const list = await getLlmModels()
    modelOptions.value = Array.isArray(list) ? list : []
    if (!form.llmModel && modelOptions.value.length) {
      form.llmModel = modelOptions.value[0].code
    }
  } catch (e) {
    modelOptions.value = []
  } finally {
    modelsLoading.value = false
  }
}

async function fetchPoints() {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

async function loadFeatureCost() {
  try {
    const res = await estimatePointsByFeature('marketing:generate')
    featureCost.value = res && res.cost ? res.cost : 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

function scrollOutputToBottom() {
  nextTick(() => {
    const el = outputRef.value
    if (el) {
      el.scrollTop = el.scrollHeight
    }
  })
}

async function handleStart() {
  if (!form.brand.trim()) {
    ElMessage.warning('请输入品牌名称')
    return
  }
  if (!form.llmModel) {
    ElMessage.warning('请选择大模型')
    return
  }
  // 记录上一版成功文案，生成中先保留展示，收到新内容后再替换
  const previousContent = lastSuccessContent.value
  content.value = previousContent
  taskId.value = ''
  errorMessage.value = ''
  brandSearchSources.value = []
  running.value = true
  let succeeded = false
  let hasDelta = false
  controller = new AbortController()
  try {
    await streamGenerate(
      {
        brand: form.brand,
        platform: form.platform,
        llmModel: form.llmModel,
        hotTopic: form.hotTopic,
        userPrompt: form.userPrompt,
        enableBrandSearch: form.enableBrandSearch,
        module: 'marketing',
        taskType: 'content_generate'
      },
      {
        start: (data) => {
          if (data && data.taskId) taskId.value = data.taskId
        },
        delta: (data) => {
          if (data && data.content) {
            // 首个增量到达时清空旧文案，开始展示本次生成
            if (!hasDelta) {
              content.value = ''
              hasDelta = true
            }
            content.value += data.content
            scrollOutputToBottom()
          }
        },
        done: (data) => {
          if (data && data.content) content.value = data.content
          if (data && data.taskId) taskId.value = data.taskId
          if (data && Array.isArray(data.brandSearchSources)) {
            brandSearchSources.value = data.brandSearchSources
          }
          succeeded = true
          lastSuccessContent.value = content.value
          scrollOutputToBottom()
          // 生成成功后刷新积分余额
          fetchPoints()
        },
        error: (data) => {
          errorMessage.value = (data && data.message) || '生成失败'
        }
      },
      controller.signal
    )
  } catch (e) {
    if (e && e.name === 'AbortError') {
      ElMessage.info('已停止生成')
    } else {
      errorMessage.value = e && e.message ? e.message : '流式生成失败'
    }
  } finally {
    // 本次失败且存在上一版成功文案时，恢复上一版
    if (!succeeded && errorMessage.value && previousContent) {
      content.value = previousContent
    }
    running.value = false
    controller = null
  }
}

function handleStop() {
  if (controller) controller.abort()
}

async function copyContent() {
  if (!content.value) return
  try {
    await navigator.clipboard.writeText(content.value)
    ElMessage.success('已复制到剪贴板')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择文本复制')
    }
  }
}

function handleClear() {
  content.value = ''
  lastSuccessContent.value = ''
  taskId.value = ''
  errorMessage.value = ''
  brandSearchSources.value = []
}

// 将流式结果沉淀为草稿，便于后续在草稿箱继续编辑或发布
async function handleSaveDraft() {
  if (!content.value) return
  savingDraft.value = true
  try {
    await saveDraft({
      title: `${form.brand || '文案'} · ${form.platform} · ${new Date().toLocaleString('zh-CN')}`,
      platform: form.platform || null,
      content: JSON.stringify({
        platform: form.platform,
        brand: form.brand,
        hotTopic: form.hotTopic,
        userPrompt: form.userPrompt,
        llmModel: form.llmModel,
        taskId: taskId.value,
        content: content.value
      })
    })
    ElMessage.success('已保存到草稿箱')
  } catch (e) {
    /* request 层已提示 */
  } finally {
    savingDraft.value = false
  }
}

function handleDownload() {
  if (!content.value) return
  const name = safeFileName(`${form.brand || '文案'}-${form.platform}`, 'md')
  downloadBlob(new Blob([content.value], { type: 'text/markdown;charset=utf-8' }), name)
}

onMounted(async () => {
  // 平台选项依赖账号权限，先确保权限已加载
  if (!authStore.platformPermissions || authStore.platformPermissions.length === 0) {
    try {
      await authStore.fetchPlatformPermissions()
    } catch (e) {}
  }
  loadModels()
  fetchPoints()
  loadFeatureCost()
})

onUnmounted(() => {
  if (controller) controller.abort()
})
</script>

<template>
  <div class="stream-page">
    <div class="page-inner">
      <header class="page-head">
        <span class="page-eyebrow">AI COPYWRITING · STREAM</span>
        <h1 class="page-title">文案生成（AI）</h1>
        <p class="page-sub">填写品牌与创作要求，AI 流式生成营销文案，内容实时呈现</p>
      </header>

      <section class="form-card">
        <el-form :model="form" label-position="top" @submit.prevent>
          <div class="form-grid">
            <el-form-item label="品牌" required>
              <el-input
                v-model="form.brand"
                placeholder="请输入品牌名称"
                clearable
                maxlength="50"
              />
            </el-form-item>
            <el-form-item label="平台" required>
              <el-select v-model="form.platform" style="width: 100%">
                <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
              </el-select>
            </el-form-item>
            <el-form-item label="大模型" required>
              <el-select
                v-model="form.llmModel"
                filterable
                :loading="modelsLoading"
                placeholder="请选择大模型"
                no-data-text="暂无可用的文本模型，请联系管理员"
                style="width: 100%"
              >
                <el-option
                  v-for="m in modelOptions"
                  :key="m.code"
                  :label="m.name"
                  :value="m.code"
                >
                  <div class="model-option">
                    <span class="model-name">{{ m.name }}</span>
                    <span class="model-code">{{ m.code }}</span>
                  </div>
                </el-option>
              </el-select>
            </el-form-item>
            <el-form-item label="热点话题">
              <el-input
                v-model="form.hotTopic"
                placeholder="选填，如：夏日防晒"
                clearable
                maxlength="100"
              />
            </el-form-item>
          </div>

          <el-form-item label="补充要求">
            <el-input
              v-model="form.userPrompt"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="选填，补充语气、目标人群、核心卖点、篇幅等要求"
            />
          </el-form-item>

          <el-form-item label="品牌联网搜索">
            <div class="brand-search-row">
              <el-switch v-model="form.enableBrandSearch" />
              <span class="brand-search-hint"
                >生成前联网搜索品牌公开信息，关闭则仅用品牌信息生成</span
              >
            </div>
          </el-form-item>

          <PointsEstimate
            :balance="points ?? 0"
            :cost="featureCost"
            :enabled="featureEnabled"
            feature-label="文案生成"
          />

          <div class="form-footer">
            <div class="form-meta">
              <span v-if="currentModel" class="model-hint">
                当前模型：{{ currentModel.name }}
              </span>
            </div>
            <div class="form-actions">
              <el-button
                type="primary"
                :loading="running"
                :disabled="running || !canStart"
                @click="handleStart"
              >
                {{ running ? '生成中...' : '开始生成' }}
              </el-button>
              <el-button v-if="running" @click="handleStop">停止</el-button>
            </div>
          </div>
        </el-form>
      </section>

      <section class="output-card">
        <div class="output-head">
          <div class="output-head-left">
            <h3 class="output-title">生成结果</h3>
            <span v-if="taskId" class="task-id">任务 {{ taskId }}</span>
            <span v-if="content" class="char-count">{{ charCount }} 字</span>
          </div>
          <div class="output-actions">
            <el-button size="small" :disabled="!content" @click="copyContent">复制</el-button>
            <el-button
              size="small"
              :loading="savingDraft"
              :disabled="!content"
              @click="handleSaveDraft"
              >保存草稿</el-button
            >
            <el-button size="small" :disabled="!content" @click="handleDownload">下载</el-button>
            <el-button size="small" :disabled="!content && !errorMessage" @click="handleClear"
              >清空</el-button
            >
          </div>
        </div>

        <el-alert
          v-if="errorMessage"
          :title="errorMessage"
          type="error"
          show-icon
          :closable="false"
          class="output-alert"
        />

        <div v-if="brandSearchSources.length" class="search-sources">
          <div class="search-sources-title">
            已参考 {{ brandSearchSources.length }} 条网络信息
          </div>
          <ul class="search-sources-list">
            <li v-for="(s, i) in brandSearchSources" :key="i">
              <a :href="s.url" target="_blank" rel="noopener noreferrer">{{
                s.title || s.url
              }}</a>
              <span v-if="s.site" class="search-site">{{ s.site }}</span>
            </li>
          </ul>
        </div>

        <div ref="outputRef" class="output-body">
          <div v-if="!content && !running" class="output-empty">
            <svg viewBox="0 0 120 120" width="88" height="88" fill="none">
              <rect x="24" y="26" width="72" height="68" rx="10" fill="#f5f0e2" />
              <rect x="36" y="42" width="30" height="6" rx="3" fill="#e8d9b4" />
              <rect x="36" y="56" width="48" height="6" rx="3" fill="#efe3c8" />
              <rect x="36" y="70" width="40" height="6" rx="3" fill="#efe3c8" />
              <circle cx="90" cy="34" r="9" fill="#d4a857" opacity="0.9" />
              <path
                d="M86 34l2.5 2.5 4.5-5.5"
                stroke="#fff"
                stroke-width="2"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
            </svg>
            <p class="empty-title">还没有生成内容</p>
            <p class="empty-desc">填写品牌与创作要求，点击「开始生成」，文案会实时出现在这里</p>
          </div>
          <div v-else-if="running && !content" class="output-thinking">
            <span class="thinking-dot"></span>
            正在生成，请稍候…
          </div>
          <pre v-else class="output-text">{{ content }}<span v-if="running" class="cursor">▍</span></pre>
        </div>
      </section>

      <!-- 生成结果可直接进入发布面板 -->
      <PublishPanel
        v-if="content && !running"
        :title="`${form.brand} · ${form.platform}`"
        :body="content"
        :gen-task-id="taskId || null"
      />
    </div>
  </div>
</template>

<style scoped>
.stream-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1080px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 24px;
}

.page-eyebrow {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.18em;
  color: var(--ds-text-tertiary);
}

.page-title {
  margin: 8px 0 6px;
  font-family: var(--ds-font-display);
  font-size: 32px;
  font-weight: 600;
  letter-spacing: 0.3px;
  color: var(--ds-text);
}

.page-sub {
  margin: 0;
  font-size: 14px;
  color: var(--ds-text-tertiary);
}

.form-card,
.output-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  box-shadow: var(--ds-shadow);
}

.form-card {
  padding: 24px 28px 20px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
}

.model-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.model-code {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.form-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-top: 4px;
  padding-top: 16px;
  border-top: 1px solid var(--ds-border);
}

.form-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.model-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.form-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.output-card {
  margin-top: 20px;
  padding: 20px 24px 24px;
}

.output-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--ds-border);
}

.output-head-left {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;
  flex-wrap: wrap;
}

.output-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
}

.task-id,
.char-count {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.output-actions {
  display: flex;
  gap: 8px;
}

.output-alert {
  margin-top: 14px;
}

.brand-search-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.brand-search-hint {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.search-sources {
  margin-top: 14px;
  padding: 12px 16px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
}

.search-sources-title {
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
}

.search-sources-list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.search-sources-list li {
  font-size: 13px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
}

.search-sources-list a {
  color: var(--ds-primary-dark);
  text-decoration: none;
  word-break: break-all;
}

.search-sources-list a:hover {
  text-decoration: underline;
}

.search-site {
  margin-left: 8px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.output-body {
  margin-top: 16px;
  min-height: 320px;
  max-height: 560px;
  overflow: auto;
  padding: 20px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
}

.output-text {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: var(--ds-font-body);
  font-size: 15px;
  line-height: 1.9;
  color: var(--ds-text);
}

.cursor {
  color: var(--ds-primary);
  animation: cursor-blink 1s steps(1) infinite;
}

.output-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 280px;
  text-align: center;
}

.empty-title {
  margin: 12px 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.empty-desc {
  margin: 0;
  max-width: 360px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text-tertiary);
}

.output-thinking {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 0;
  font-size: 14px;
  color: var(--ds-text-secondary);
}

.thinking-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--ds-primary);
  animation: thinking-pulse 1.1s ease-in-out infinite;
}

@keyframes cursor-blink {
  0%,
  50% {
    opacity: 1;
  }
  50.01%,
  100% {
    opacity: 0;
  }
}

@keyframes thinking-pulse {
  0%,
  100% {
    opacity: 0.35;
    transform: scale(0.85);
  }
  50% {
    opacity: 1;
    transform: scale(1);
  }
}

@media (min-width: 1401px) {
  .stream-page {
    padding-right: 320px;
  }
}

@media (max-width: 1200px) {
  .stream-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .stream-page {
    padding: 20px 16px 48px;
  }

  .page-title {
    font-size: 26px;
  }

  .form-grid {
    grid-template-columns: 1fr;
  }

  .form-card {
    padding: 20px;
  }

  .output-head {
    flex-direction: column;
    align-items: flex-start;
  }

  .output-body {
    min-height: 240px;
    padding: 16px;
  }
}
</style>
