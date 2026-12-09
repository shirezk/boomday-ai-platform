<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import MarkdownRenderer from '../../../components/MarkdownRenderer.vue'
import {
  downloadWorkflowZip,
  executeWorkflowAction,
  favoriteWorkflowArtifact,
  getWorkflowArtifactVersions,
  publishWorkflowRun,
  regenerateWorkflowArtifact,
  restoreWorkflowArtifactVersion,
  saveWorkflowRunAsTemplate,
  setWorkflowArtifactCover,
  updateWorkflowArtifact
} from '../../../api/workflowAgent'
import { listAccounts } from '../../../api/account'
import { useWorkflowRun } from '../../../composables/useWorkflowRun'

const route = useRoute()
const router = useRouter()
const runId = route.params.runId
const {
  run, steps, artifacts, pendingAction, connected, stale, polling,
  lastError, progressMap, refresh, connect
} = useWorkflowRun()

const refreshing = ref(false)
const downloading = ref(false)
const publishing = ref(false)
const accounts = ref([])
const now = ref(Date.now())
let pollTimer = null
let clockTimer = null

const STATUS_META = {
  queued: { label: '已排队', type: 'info' },
  running: { label: '运行中', type: 'primary' },
  waiting_confirm: { label: '等待确认', type: 'warning' },
  success: { label: '全部完成', type: 'success' },
  partial_success: { label: '部分完成', type: 'warning' },
  failed: { label: '生成失败', type: 'danger' },
  cancelled: { label: '已取消', type: 'info' }
}

const STEP_META = {
  pending: { label: '等待', type: 'info' },
  blocked: { label: '已阻塞', type: 'info' },
  queued: { label: '排队中', type: 'info' },
  running: { label: '执行中', type: 'primary' },
  success: { label: '完成', type: 'success' },
  failed: { label: '失败', type: 'danger' },
  skipped: { label: '已跳过', type: 'info' },
  cancelled: { label: '已取消', type: 'info' }
}

const terminal = computed(() =>
  ['success', 'partial_success', 'failed', 'cancelled'].includes(run.value?.status)
)

const isRunning = computed(() => run.value && !terminal.value)

const statusMeta = computed(() => STATUS_META[run.value?.status] || { label: run.value?.status || '-', type: 'info' })

const textArtifacts = computed(() =>
  artifacts.value.filter((item) => item.type === 'text' || item.type === 'publish_draft')
)
const mediaArtifacts = computed(() =>
  artifacts.value.filter((item) => ['image', 'video', 'audio'].includes(item.type))
)

const checkpointRemain = computed(() => {
  if (!pendingAction.value?.expiresAt) return 0
  return Math.max(0, Math.floor((pendingAction.value.expiresAt - now.value) / 1000))
})

const checkpointText = computed(() => {
  const seconds = checkpointRemain.value
  const m = String(Math.floor(seconds / 60)).padStart(2, '0')
  const s = String(seconds % 60).padStart(2, '0')
  return `${m}:${s}`
})

const publishDialog = reactive({ visible: false })
const publishForm = reactive({
  platforms: [],
  title: '',
  body: '',
  scheduledAt: '',
  platformAccounts: {}
})

const editDialog = reactive({ visible: false, artifact: null, content: '' })
const versionsDialog = reactive({ visible: false, artifact: null, versions: [] })
const checkpointDialog = reactive({ visible: false, content: '' })

const PLATFORM_OPTIONS = [
  { value: 'xiaohongshu', label: '小红书' },
  { value: 'douyin', label: '抖音' },
  { value: 'wechat', label: '公众号' },
  { value: 'weibo', label: '微博' }
]

const load = async () => {
  refreshing.value = true
  try {
    await refresh(runId)
  } catch (e) {
    ElMessage.error(e.message || '运行加载失败')
  } finally {
    refreshing.value = false
  }
}

const startPolling = () => {
  if (pollTimer) return
  pollTimer = setInterval(async () => {
    if (!isRunning.value) {
      stopPolling()
      return
    }
    try {
      await refresh(runId)
    } catch (e) {
      /* 静默失败，继续轮询 */
    }
  }, 8000)
}

const stopPolling = () => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

const handleCancel = async () => {
  try {
    await ElMessageBox.confirm('取消后未开始的步骤不扣积分，已完成产物会保留。', '取消运行', {
      type: 'warning',
      confirmButtonText: '确认取消',
      cancelButtonText: '继续运行'
    })
  } catch (e) {
    return
  }
  try {
    await executeWorkflowAction(runId, { action: 'cancel' })
    ElMessage.success('已提交取消')
  } catch (e) {
    ElMessage.error(e.message || '取消失败')
  }
}

const handleRetry = async (step) => {
  try {
    await executeWorkflowAction(runId, { action: 'retry_step', stepKey: step.stepKey })
    ElMessage.success('已提交重试')
    await load()
    connect(runId, { resetRetry: true })
  } catch (e) {
    ElMessage.error(e.message || '重试失败')
  }
}

const handleRetryAll = async () => {
  try {
    await executeWorkflowAction(runId, { action: 'retry_all', args: { force: true } })
    ElMessage.success('已提交重试')
    await load()
    connect(runId, { resetRetry: true })
  } catch (e) {
    ElMessage.error(e.message || '重试失败')
  }
}

const handlePendingAction = async (action) => {
  try {
    await executeWorkflowAction(runId, { action, stepKey: pendingAction.value?.stepKey })
    pendingAction.value = null
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  }
}

const openCheckpointEdit = () => {
  const scriptStep = steps.value.find((step) => step.stepKey === 'script')
  const artifact = artifacts.value.find((item) =>
    scriptStep ? item.stepId === scriptStep.id && item.type === 'text' : false)
  checkpointDialog.content = artifact?.content || ''
  checkpointDialog.visible = true
}

const submitCheckpointEdit = async () => {
  if (!checkpointDialog.content.trim()) {
    ElMessage.warning('脚本内容不能为空')
    return
  }
  try {
    await executeWorkflowAction(runId, {
      action: 'modify',
      stepKey: 'script',
      args: { content: checkpointDialog.content }
    })
    checkpointDialog.visible = false
    pendingAction.value = null
    ElMessage.success('脚本已更新，继续执行')
    await load()
    connect(runId, { resetRetry: true })
  } catch (e) {
    ElMessage.error(e.message || '脚本修改失败')
  }
}

const handleRegenerate = async (artifact) => {
  try {
    await ElMessageBox.confirm('重新生成会按该步骤重新扣费，旧版本会保留。', '重新生成', {
      type: 'warning',
      confirmButtonText: '重新生成',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    await regenerateWorkflowArtifact(runId, artifact.id)
    ElMessage.success('已提交重新生成')
    await load()
    connect(runId, { resetRetry: true })
  } catch (e) {
    ElMessage.error(e.message || '重新生成失败')
  }
}

const openEdit = (artifact) => {
  editDialog.artifact = artifact
  editDialog.content = artifact.content || ''
  editDialog.visible = true
}

const submitEdit = async () => {
  if (!editDialog.content.trim()) {
    ElMessage.warning('内容不能为空')
    return
  }
  try {
    await updateWorkflowArtifact(runId, editDialog.artifact.id, editDialog.content)
    editDialog.visible = false
    ElMessage.success('已保存新版本')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  }
}

const openVersions = async (artifact) => {
  try {
    versionsDialog.artifact = artifact
    versionsDialog.versions = (await getWorkflowArtifactVersions(runId, artifact.id)) || []
    versionsDialog.visible = true
  } catch (e) {
    ElMessage.error(e.message || '版本加载失败')
  }
}

const restoreVersion = async (version) => {
  try {
    await restoreWorkflowArtifactVersion(runId, versionsDialog.artifact.id, version.id)
    ElMessage.success(`已回滚到 v${version.version}`)
    versionsDialog.visible = false
    await load()
  } catch (e) {
    ElMessage.error(e.message || '回滚失败')
  }
}

const handleFavorite = async (artifact) => {
  try {
    await favoriteWorkflowArtifact(runId, artifact.id)
    ElMessage.success('已收藏到资产中心')
  } catch (e) {
    ElMessage.error(e.message || '收藏失败')
  }
}

const handleSetCover = async (artifact) => {
  try {
    await setWorkflowArtifactCover(runId, artifact.id)
    await load()
    ElMessage.success('已设为封面，发布时将优先使用')
  } catch (e) {
    ElMessage.error(e.message || '设置封面失败')
  }
}

const copyText = async (content) => {
  try {
    await navigator.clipboard.writeText(content || '')
    ElMessage.success('已复制')
  } catch (e) {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}

const copyAs = async (artifact, platform) => {
  if (!artifact.content) return
  let content = artifact.content
  if (platform === 'xhs') {
    content = content.replace(/\n{3,}/g, '\n\n')
  } else if (platform === 'wechat') {
    content = content.replace(/^#{1,6}\s+/gm, '').replace(/\n{3,}/g, '\n\n')
  }
  try {
    await navigator.clipboard.writeText(content)
    ElMessage.success(platform === 'xhs' ? '已复制为小红书格式' : '已复制为公众号格式')
  } catch (e) {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}

const openInTool = (artifact) => {
  if (artifact.type === 'text') {
    router.push({ path: '/generate', query: { prefillText: artifact.content || '' } })
    return
  }
  if (artifact.type === 'image') {
    router.push({ path: '/ai-image', query: { prompt: artifact.meta?.prompt || '' } })
    return
  }
  if (artifact.type === 'video') {
    router.push({ path: '/ai-video', query: { prompt: artifact.meta?.prompt || '' } })
    return
  }
  if (artifact.type === 'audio') {
    router.push({ path: '/voice/tts', query: { text: artifact.meta?.text || '' } })
  }
}

const handleDownloadAll = async () => {
  const urls = mediaArtifacts.value.map((item) => item.url).filter(Boolean)
  if (!urls.length) {
    ElMessage.warning('暂无可下载的媒体文件')
    return
  }
  downloading.value = true
  try {
    const blob = await downloadWorkflowZip(urls.slice(0, 30))
    const link = document.createElement('a')
    link.href = URL.createObjectURL(blob)
    link.download = `workflow-${runId}.zip`
    link.click()
    URL.revokeObjectURL(link.href)
  } catch (e) {
    ElMessage.error(e.message || '打包下载失败')
  } finally {
    downloading.value = false
  }
}

const defaultTitle = () => {
  const titleArtifact = textArtifacts.value.find((item) => (item.title || '').includes('标题'))
  const content = titleArtifact?.content || textArtifacts.value[0]?.content || ''
  return content.replace(/\s+/g, ' ').slice(0, 40) || run.value?.title || ''
}

const defaultBody = () => {
  const bodyArtifact = textArtifacts.value.find((item) => (item.title || '').includes('正文'))
  if (bodyArtifact?.content) return bodyArtifact.content
  return textArtifacts.value.filter((item) => item.type === 'text')
    .map((item) => item.content).filter(Boolean).join('\n\n---\n\n')
}

const openPublish = async () => {
  publishForm.platforms = [defaultPlatform()]
  publishForm.title = defaultTitle()
  publishForm.body = defaultBody()
  publishForm.scheduledAt = ''
  publishForm.platformAccounts = {}
  if (!accounts.value.length) {
    try {
      accounts.value = (await listAccounts()) || []
    } catch (e) {
      accounts.value = []
    }
  }
  publishDialog.visible = true
}

const defaultPlatform = () => {
  const code = run.value?.workflowCode
  if (code === 'douyin_product_video') return 'douyin'
  if (code === 'wechat_article_pack') return 'wechat'
  return 'xiaohongshu'
}

const accountsFor = (platform) => {
  const label = PLATFORM_OPTIONS.find((item) => item.value === platform)?.label || platform
  return accounts.value.filter((account) => {
    const text = `${account.platform || ''} ${account.platformName || ''}`
    return !text.trim() || text.includes(label) || account.platform === platform
  })
}

const handlePublish = async () => {
  if (!publishForm.platforms.length) {
    ElMessage.warning('请选择发布平台')
    return
  }
  publishing.value = true
  try {
    const platformAccounts = {}
    for (const platform of publishForm.platforms) {
      if (publishForm.platformAccounts[platform]) {
        platformAccounts[platform] = publishForm.platformAccounts[platform]
      }
    }
    const flowId = await publishWorkflowRun(runId, {
      platforms: publishForm.platforms,
      platformAccounts,
      title: publishForm.title,
      body: publishForm.body,
      scheduledAt: publishForm.scheduledAt || null
    })
    publishDialog.visible = false
    if (flowId) {
      ElMessage.success(publishForm.scheduledAt
        ? `已创建定时发布（发布流 ${flowId}）`
        : `发布草稿已创建（发布流 ${flowId}），请前往发布中心查看`)
    } else {
      ElMessage.success('发布草稿已创建')
    }
    await load()
  } catch (e) {
    ElMessage.error(e.message || '发布失败')
  } finally {
    publishing.value = false
  }
}

const handleSaveTemplate = async () => {
  try {
    const { value } = await ElMessageBox.prompt('给这个工作流起个名字', '另存为我的工作流', {
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      inputValue: run.value?.title || '我的工作流'
    })
    await saveWorkflowRunAsTemplate(runId, { name: value })
    ElMessage.success('已保存到「工作流模板」')
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '保存失败')
  }
}

const isExternalUrl = (url) => {
  if (!url) return false
  try {
    return /^https?:/i.test(url) && new URL(url, window.location.href).origin !== window.location.origin
  } catch (e) {
    return false
  }
}

const timeText = (value) => {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 19)
}

onMounted(async () => {
  await load()
  if (isRunning.value) {
    connect(runId, { resetRetry: true })
    startPolling()
  }
  clockTimer = setInterval(() => {
    now.value = Date.now()
  }, 1000)
})

onBeforeUnmount(() => {
  stopPolling()
  if (clockTimer) clearInterval(clockTimer)
})
</script>

<template>
  <div v-loading="refreshing" class="workflow-run">
    <header class="header">
      <div>
        <el-button text @click="router.push('/workflows/agent')">返回工作流</el-button>
        <h1>{{ run?.title || '工作流运行' }}</h1>
        <p class="sub">
          <el-tag :type="statusMeta.type" effect="dark">{{ statusMeta.label }}</el-tag>
          <span>运行编号：{{ run?.runNo || runId }}</span>
          <span v-if="run?.createdAt">开始：{{ timeText(run.createdAt) }}</span>
          <span v-if="run">积分：{{ run.actualPoints || run.estimatedPoints }} / 预估 {{ run.estimatedPoints }}</span>
          <span v-if="run?.publishFlowId" class="publish-flow">
            发布流 {{ run.publishFlowId }}
            <el-button link type="primary" size="small" @click="router.push('/publish')">查看发布中心</el-button>
          </span>
          <span v-if="stale" class="reconnect">连接不稳定，正在恢复</span>
          <span v-else-if="polling" class="reconnect">已降级为轮询</span>
          <span v-else-if="!connected && isRunning" class="reconnect">连接中断，正在重连</span>
        </p>
      </div>
      <div class="actions">
        <el-button v-if="isRunning" plain type="danger" @click="handleCancel">取消运行</el-button>
        <el-button v-if="terminal" plain @click="handleRetryAll">重试失败步骤</el-button>
        <el-button plain :loading="downloading" @click="handleDownloadAll">下载全部</el-button>
        <el-button plain @click="handleSaveTemplate">另存工作流</el-button>
        <el-button v-if="run?.parentTaskId" plain @click="router.push(`/history?taskId=${run.parentTaskId}`)">
          任务记录
        </el-button>
        <el-button v-if="terminal && artifacts.length" type="primary" @click="openPublish">发布</el-button>
      </div>
    </header>

    <el-alert
      v-if="lastError"
      class="error"
      type="error"
      :title="lastError"
      :closable="false"
      show-icon
    />

    <div v-if="pendingAction" class="checkpoint">
      <div>
        <strong>需要你确认：{{ pendingAction.name }}</strong>
        <p>
          确认后继续执行，跳过则不执行该步骤；{{ checkpointText }} 后按默认策略处理。
        </p>
      </div>
      <div class="checkpoint-actions">
        <el-button type="primary" @click="handlePendingAction('confirm')">确认继续</el-button>
        <el-button v-if="run?.workflowCode === 'douyin_product_video'" @click="openCheckpointEdit">
          修改脚本
        </el-button>
        <el-button @click="handlePendingAction('skip')">跳过</el-button>
        <el-button type="danger" plain @click="handlePendingAction('cancel')">取消运行</el-button>
      </div>
    </div>

    <div class="layout">
      <section class="timeline-panel">
        <h2>执行进度</h2>
        <div class="timeline">
          <div v-for="step in steps" :key="step.stepKey" class="step" :class="step.status">
            <div class="dot"></div>
            <div class="step-body">
              <div class="step-head">
                <strong>{{ step.seq }}. {{ step.name }}</strong>
                <el-tag size="small" :type="(STEP_META[step.status] || {}).type || 'info'">
                  {{ (STEP_META[step.status] || {}).label || step.status }}
                </el-tag>
              </div>
              <p v-if="progressMap[step.stepKey] && step.status === 'running'" class="progress-text">
                {{ progressMap[step.stepKey].message || '执行中' }}
              </p>
              <p v-if="step.errorMsg" class="step-error">{{ step.errorMsg }}</p>
              <div class="step-meta">
                <span v-if="step.pointsCost">{{ step.pointsCost }} 积分</span>
                <span v-if="step.optional">可选</span>
                <el-button
                  v-if="terminal && ['failed', 'blocked', 'skipped'].includes(step.status)"
                  size="small"
                  text
                  type="primary"
                  @click="handleRetry(step)"
                >
                  {{ step.status === 'skipped' ? '重新执行此步' : '重试此步' }}
                </el-button>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="artifact-panel">
        <h2>产物</h2>
        <el-empty v-if="artifacts.length === 0" description="产物会随着步骤完成逐步出现" />

        <div v-for="artifact in textArtifacts" :key="artifact.id" class="artifact-card text-card">
          <div class="artifact-head">
            <strong>
              {{ artifact.title }}
              <el-tag v-if="artifact.version > 1" size="small" effect="plain">v{{ artifact.version }}</el-tag>
            </strong>
            <div class="artifact-actions">
              <el-button v-if="artifact.type === 'text'" text size="small" @click="copyText(artifact.content)">
                复制
              </el-button>
              <el-dropdown v-if="artifact.type === 'text'" trigger="click">
                <el-button text size="small">复制为…</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item @click="copyAs(artifact, 'xhs')">小红书格式</el-dropdown-item>
                    <el-dropdown-item @click="copyAs(artifact, 'wechat')">公众号格式</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <el-button v-if="artifact.type === 'text'" text size="small" @click="openEdit(artifact)">编辑</el-button>
              <el-button v-if="artifact.type === 'text'" text size="small" @click="openVersions(artifact)">版本</el-button>
              <el-button v-if="artifact.type === 'text'" text size="small" @click="openInTool(artifact)">去工具</el-button>
              <el-button v-if="artifact.type === 'text'" text size="small" @click="handleRegenerate(artifact)">
                重新生成
              </el-button>
            </div>
          </div>
          <MarkdownRenderer v-if="artifact.type === 'text'" :content="artifact.content || ''" />
          <p v-else class="draft-content">{{ artifact.content }}</p>
        </div>

        <div v-if="mediaArtifacts.length" class="media-grid">
          <div v-for="artifact in mediaArtifacts" :key="artifact.id" class="artifact-card media-card">
            <div class="artifact-head">
              <strong>
                {{ artifact.title }}
                <el-tag v-if="artifact.version > 1" size="small" effect="plain">v{{ artifact.version }}</el-tag>
                <el-tag v-if="run?.coverArtifactId === artifact.id" size="small" type="success">封面</el-tag>
              </strong>
              <div class="artifact-actions">
                <a v-if="artifact.url" :href="artifact.url" target="_blank" rel="noopener" class="download-link">
                  下载
                </a>
                <el-button
                  v-if="artifact.type === 'image'"
                  text
                  size="small"
                  :disabled="run?.coverArtifactId === artifact.id"
                  @click="handleSetCover(artifact)"
                >
                  设为封面
                </el-button>
                <el-button text size="small" @click="handleFavorite(artifact)">收藏</el-button>
                <el-button text size="small" @click="openVersions(artifact)">版本</el-button>
                <el-button text size="small" @click="handleRegenerate(artifact)">重新生成</el-button>
              </div>
            </div>
            <img v-if="artifact.type === 'image'" :src="artifact.url" :alt="artifact.title" />
            <video v-else-if="artifact.type === 'video'" :src="artifact.url" controls />
            <audio v-else-if="artifact.type === 'audio'" :src="artifact.url" controls />
            <p v-if="isExternalUrl(artifact.url)" class="url-tip">
              第三方临时地址，可能过期；如失效请重新生成或收藏到资产中心。
            </p>
          </div>
        </div>
      </section>
    </div>

    <el-dialog v-model="editDialog.visible" title="编辑文本产物" width="640px">
      <el-input v-model="editDialog.content" type="textarea" :rows="14" />
      <template #footer>
        <el-button @click="editDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitEdit">保存为新版本</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="versionsDialog.visible" title="版本记录" width="720px">
      <el-table :data="versionsDialog.versions" max-height="420">
        <el-table-column prop="version" label="版本" width="80">
          <template #default="{ row }">v{{ row.version }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column label="创建时间" width="180">
          <template #default="{ row }">{{ timeText(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="内容预览">
          <template #default="{ row }">
            <span class="version-preview">{{ (row.content || row.url || '').slice(0, 60) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button
              v-if="row.id !== versionsDialog.artifact?.id"
              text
              type="primary"
              @click="restoreVersion(row)"
            >
              回滚
            </el-button>
            <span v-else class="muted">当前</span>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="checkpointDialog.visible" title="修改分镜脚本" width="680px">
      <el-input v-model="checkpointDialog.content" type="textarea" :rows="16" />
      <template #footer>
        <el-button @click="checkpointDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitCheckpointEdit">保存并继续</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="publishDialog.visible" title="发布产物" width="620px">
      <el-form label-position="top">
        <el-form-item label="发布平台">
          <el-select v-model="publishForm.platforms" multiple style="width: 100%">
            <el-option
              v-for="option in PLATFORM_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-for="platform in publishForm.platforms" :key="platform" :label="`${platform} 发布账号`">
          <el-select
            v-model="publishForm.platformAccounts[platform]"
            clearable
            style="width: 100%"
            :placeholder="accountsFor(platform).length ? '默认账号' : '暂无已授权账号，可先去账号管理授权'"
          >
            <el-option
              v-for="account in accountsFor(platform)"
              :key="account.id"
              :label="`${account.nickname || account.accountName || account.id}`"
              :value="account.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="publishForm.title" maxlength="80" show-word-limit />
        </el-form-item>
        <el-form-item label="正文">
          <el-input v-model="publishForm.body" type="textarea" :rows="6" />
        </el-form-item>
        <el-form-item label="发布时间">
          <el-date-picker
            v-model="publishForm.scheduledAt"
            type="datetime"
            placeholder="留空表示立即发布"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="publishDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="publishing" @click="handlePublish">创建发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.workflow-run {
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px;
}
.header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}
.header h1 {
  margin: 8px 0;
  font-size: 26px;
}
.sub {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin: 0;
  color: #6b7280;
  font-size: 12px;
}
.reconnect {
  color: #d97706;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.error {
  margin-bottom: 16px;
}
.checkpoint {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 18px;
  border: 1px solid #fde68a;
  background: #fffbeb;
  border-radius: 12px;
  margin-bottom: 16px;
}
.checkpoint p {
  margin: 4px 0 0;
  color: #92400e;
  font-size: 12px;
}
.checkpoint-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  flex-shrink: 0;
}
.layout {
  display: grid;
  grid-template-columns: 380px minmax(0, 1fr);
  gap: 20px;
}
.timeline-panel,
.artifact-panel {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  padding: 18px;
}
.timeline-panel h2,
.artifact-panel h2 {
  margin: 0 0 16px;
  font-size: 17px;
}
.timeline {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.step {
  display: flex;
  gap: 12px;
  padding: 10px 0;
}
.dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #d1d5db;
  margin-top: 6px;
  flex-shrink: 0;
}
.step.running .dot {
  background: #2563eb;
  box-shadow: 0 0 0 4px #dbeafe;
}
.step.success .dot {
  background: #16a34a;
}
.step.failed .dot {
  background: #dc2626;
}
.step.skipped .dot,
.step.cancelled .dot,
.step.blocked .dot {
  background: #9ca3af;
}
.step-body {
  flex: 1;
}
.step-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.step-head strong {
  font-size: 14px;
}
.progress-text {
  margin: 6px 0 0;
  color: #2563eb;
  font-size: 12px;
}
.step-error {
  margin: 6px 0 0;
  color: #dc2626;
  font-size: 12px;
}
.step-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 6px;
  color: #9ca3af;
  font-size: 12px;
}
.artifact-card {
  border: 1px solid #f3f4f6;
  border-radius: 12px;
  padding: 14px;
  margin-bottom: 12px;
}
.artifact-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}
.artifact-head strong {
  font-size: 14px;
  display: flex;
  align-items: center;
  gap: 6px;
}
.artifact-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 2px;
}
.download-link {
  color: #2563eb;
  font-size: 12px;
  text-decoration: none;
  margin-right: 8px;
}
.media-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.media-card img,
.media-card video {
  width: 100%;
  border-radius: 8px;
  background: #f9fafb;
}
.media-card audio {
  width: 100%;
}
.url-tip {
  margin: 8px 0 0;
  color: #d97706;
  font-size: 12px;
}
.draft-content {
  margin: 0;
  white-space: pre-wrap;
  color: #374151;
  font-size: 13px;
}
.version-preview {
  color: #6b7280;
  font-size: 12px;
}
.muted {
  color: #9ca3af;
  font-size: 12px;
}
@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 640px) {
  .workflow-run {
    padding: 16px;
  }
  .header {
    flex-direction: column;
  }
  .media-grid {
    grid-template-columns: 1fr;
  }
  .checkpoint {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
