<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, MagicStick, Menu, Refresh, Promotion } from '@element-plus/icons-vue'
import { listAgentTasks, getAgentTask, executeAgentAction, streamCreateTask } from '../../api/agent'
import MarkdownRenderer from '../../components/MarkdownRenderer.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getPoints } from '../../api/generate'
import { getFeaturePoints } from '../../api/featurePoints'
import { estimatePointsByFeature } from '../../api/points'

/* ---------- 任务列表 ---------- */
const tasks = ref([])
const activeTaskId = ref(null)
/* 移动端任务列表抽屉开关 */
const taskDrawerOpen = ref(false)
const activeTask = computed(() => tasks.value.find((t) => t.id === activeTaskId.value) || null)

/* ---------- 动作状态本地持久化 ---------- */
const ACTION_STORE_KEY = 'agent_action_state_v1'
const ACTIVE_TASK_KEY = 'agent_active_task_id'
const rememberActiveTask = (taskId) => {
  try {
    if (taskId) localStorage.setItem(ACTIVE_TASK_KEY, String(taskId))
    else localStorage.removeItem(ACTIVE_TASK_KEY)
  } catch (e) {
    /* ignore */
  }
}
const loadActionStore = () => {
  try {
    return JSON.parse(localStorage.getItem(ACTION_STORE_KEY) || '{}')
  } catch (e) {
    return {}
  }
}
const actionStore = ref(loadActionStore())
const saveActionStore = () => {
  try {
    localStorage.setItem(ACTION_STORE_KEY, JSON.stringify(actionStore.value))
  } catch (e) {
    /* ignore */
  }
}
const getTaskActionState = (taskId) => actionStore.value[taskId] || {}
const setTaskActionState = (taskId, actionId, patch) => {
  if (!taskId || !actionId) return
  const taskState = actionStore.value[taskId] || {}
  taskState[actionId] = { ...(taskState[actionId] || {}), ...patch }
  actionStore.value = { ...actionStore.value, [taskId]: taskState }
  saveActionStore()
}

const fetchTasks = async () => {
  try {
    const res = await listAgentTasks({ page: 1, size: 20 })
    tasks.value = res?.records || []
  } catch (e) {
    tasks.value = []
  }
}

/* ---------- 消息列表 ---------- */
const messages = ref([])
const messagesScrollRef = ref(null)

const scrollToBottom = () => {
  nextTick(() => {
    const el = messagesScrollRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

const nowStamp = () => Date.now()

/* 将后端 AgentMessage 数组转换为前端消息列表 */
const parseStoredMessages = (rawMessages, taskTitle, taskId) => {
  let arr = []
  if (rawMessages) {
    try {
      arr = typeof rawMessages === 'string' ? JSON.parse(rawMessages) : rawMessages
    } catch (e) {
      arr = []
    }
  }
  if (!Array.isArray(arr)) arr = []
  const persisted = getTaskActionState(taskId)
  const list = []
  // 用户首条消息（用标题还原）
  if (taskTitle) {
    list.push({
      id: 'u-' + Date.now(),
      role: 'user',
      content: taskTitle,
      timestamp: nowStamp()
    })
  }
  // Agent 消息
  for (const m of arr) {
    const actions = (m.actions || []).map((a) => ({
      ...a,
      customArgs: persisted[a.id]?.args || null
    }))
    list.push({
      id: 'a-' + Math.random().toString(36).slice(2),
      role: 'agent',
      type: m.type,
      content: m.content || '',
      steps: m.steps || [],
      actions,
      progress: m.progress || null,
      // 从 localStorage 恢复已执行状态
      executedActions: new Set(
        actions.filter((a) => persisted[a.id]?.executed).map((a) => a.id)
      ),
      timestamp: m.timestamp || nowStamp()
    })
  }
  return list
}

const loadTask = async (task) => {
  activeTaskId.value = task.id
  rememberActiveTask(task.id)
  waitingForAction.value = false
  sending.value = false
  taskDrawerOpen.value = false
  // 详情接口返回完整 messages JSON
  try {
    const detail = await getAgentTask(task.id)
    messages.value = parseStoredMessages(
      detail?.messages,
      detail?.title || task.title,
      task.id
    )
  } catch (e) {
    messages.value = parseStoredMessages(null, task.title, task.id)
  }
  scrollToBottom()
}

/* ---------- 新建对话 ---------- */
const startNewChat = () => {
  activeTaskId.value = null
  rememberActiveTask(null)
  messages.value = []
  inputText.value = ''
  sending.value = false
  waitingForAction.value = false
  taskDrawerOpen.value = false
}

/* ---------- 输入 / 发送 ---------- */
const inputText = ref('')
const sending = ref(false)
const waitingForAction = ref(false)
// 后端 Agent 为任务生成模式：每次生成创建一个新任务，已有结果后需新建任务再生成
const inputLocked = computed(() => !!activeTaskId.value && messages.value.length > 0)
const canSend = computed(
  () => inputText.value.trim().length > 0 && !sending.value && !inputLocked.value
)

const onInputKeydown = (e) => {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    if (canSend.value) handleSend()
  }
}

const handleSend = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!canSend.value) {
    if (inputLocked.value) {
      ElMessage.warning('当前为任务生成模式，每次生成会创建新任务；继续生成请先点击「新建任务」')
    }
    return
  }
  const prompt = inputText.value.trim()
  if (!prompt) return

  // 已有活动任务：后端不支持多轮，明确提示用户新建任务，避免伪装成可继续聊天
  if (activeTaskId.value) {
    ElMessage.warning('当前为任务生成模式，每次生成会创建新任务；继续生成请先点击「新建任务」')
    return
  }

  // 推入用户消息
  messages.value.push({
    id: 'u-' + Date.now(),
    role: 'user',
    content: prompt,
    timestamp: nowStamp()
  })

  inputText.value = ''
  sending.value = true
  scrollToBottom()

  let currentTaskId = null

  await streamCreateTask({
    prompt,
    onTask: (data) => {
      currentTaskId = data.taskId
      activeTaskId.value = data.taskId
      rememberActiveTask(data.taskId)
      // 把新任务加到列表头部
      tasks.value.unshift({
        id: data.taskId,
        title: data.title || prompt.slice(0, 30),
        status: 'running',
        createdAt: nowStamp()
      })
    },
    onMessage: (msg) => {
      // action 消息：标记等待用户操作
      if (msg.type === 'action') {
        waitingForAction.value = true
      } else {
        waitingForAction.value = false
      }
      // progress 消息带 phase：同 phase 合并更新上一条，避免气泡堆积
      if (msg.type === 'progress' && msg.progress && msg.progress.phase) {
        const lastMsg = messages.value[messages.value.length - 1]
        if (
          lastMsg &&
          lastMsg.role === 'agent' &&
          lastMsg.type === 'progress' &&
          lastMsg.progress &&
          lastMsg.progress.phase === msg.progress.phase
        ) {
          lastMsg.content = msg.content
          lastMsg.progress = msg.progress
          scrollToBottom()
          return
        }
      }
      messages.value.push({
        id: 'a-' + Math.random().toString(36).slice(2),
        role: 'agent',
        type: msg.type,
        content: msg.content || '',
        steps: msg.steps || [],
        actions: msg.actions || [],
        progress: msg.progress || null,
        executedActions: new Set(),
        timestamp: msg.timestamp || nowStamp()
      })
      scrollToBottom()
    },
    onDone: (data) => {
      sending.value = false
      waitingForAction.value = false
      // 刷新任务状态
      if (currentTaskId) {
        const t = tasks.value.find((x) => x.id === currentTaskId)
        if (t) t.status = data?.status || 'completed'
      }
      // 后台刷新完整列表
      fetchTasks()
    },
    onError: (err) => {
      sending.value = false
      waitingForAction.value = false
      messages.value.push({
        id: 'a-' + Date.now(),
        role: 'agent',
        type: 'error',
        content: '⚠️ 任务创建失败：' + (err?.message || '未知错误'),
        steps: [],
        actions: [],
        progress: null,
        executedActions: new Set(),
        timestamp: nowStamp()
      })
      ElMessage.error(err?.message || '任务创建失败')
      scrollToBottom()
    }
  })
}

/* ---------- 执行 Action ---------- */
const executing = ref(false)

/* ---------- 动作参数修改 ---------- */
const editVisible = ref(false)
const editTarget = reactive({ message: null, action: null })
const editArgsText = ref('{}')

const openActionEdit = (message, action) => {
  editTarget.message = message
  editTarget.action = action
  editArgsText.value = action.customArgs ? JSON.stringify(action.customArgs, null, 2) : '{}'
  editVisible.value = true
}

const submitActionEdit = async () => {
  if (!editTarget.action) return
  let args = {}
  try {
    args = editArgsText.value.trim() ? JSON.parse(editArgsText.value) : {}
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('参数需为合法的 JSON 格式')
    }
    return
  }
  editTarget.action.customArgs = args
  // 本地持久化动作参数，刷新后仍可恢复
  setTaskActionState(activeTaskId.value, editTarget.action.id, { args, updatedAt: Date.now() })
  editVisible.value = false
  // 仅「修改内容」动作有对应的后端 action 接口；其他动作参数只做本地更新，避免误触发执行
  if (editTarget.action.id !== 'modify') {
    ElMessage.success('已本地更新动作参数（后端暂不支持参数同步）')
    return
  }
  try {
    await executeAgentAction(activeTaskId.value, {
      actionId: editTarget.action.id,
      args
    })
    waitingForAction.value = false
    ElMessage.success('修改请求已提交')
  } catch (e) {
    ElMessage.warning('已本地更新动作参数（后端暂不支持参数同步）')
  }
}

const handleAction = async (message, action) => {
  if (!activeTaskId.value) {
    ElMessage.info('当前没有活动任务')
    return
  }
  // 「修改内容」动作先弹出参数表单
  if (action.id === 'modify') {
    openActionEdit(message, action)
    return
  }
  if (executing.value) return
  // 同一 action 防重
  if (message.executedActions && message.executedActions.has(action.id)) return

  executing.value = true
  try {
    await executeAgentAction(activeTaskId.value, {
      actionId: action.id,
      args: action.customArgs || {}
    })
    waitingForAction.value = false
    if (!message.executedActions) message.executedActions = new Set()
    message.executedActions.add(action.id)
    // 已执行状态持久化，刷新后恢复禁用态
    setTaskActionState(activeTaskId.value, action.id, {
      executed: true,
      args: action.customArgs || {},
      updatedAt: Date.now()
    })
    ElMessage.success('操作已执行：' + action.label)
    // publish 后刷新任务状态
    if (action.id === 'publish') {
      const t = tasks.value.find((x) => x.id === activeTaskId.value)
      if (t) t.status = 'completed'
    }
  } catch (e) {
    /* request.js 已提示 */
  } finally {
    executing.value = false
  }
}

/* ---------- 工具方法 ---------- */
const formatRelative = (t) => {
  if (!t) return ''
  const d = new Date(typeof t === 'number' ? t : String(t).replace(/-/g, '/').replace('T', ' '))
  if (isNaN(d.getTime())) return ''
  const diff = Date.now() - d.getTime()
  const min = 60 * 1000
  const hour = 60 * min
  const day = 24 * hour
  if (diff < min) return '刚刚'
  if (diff < hour) return Math.floor(diff / min) + ' 分钟前'
  if (diff < day) return Math.floor(diff / hour) + ' 小时前'
  if (diff < 7 * day) return Math.floor(diff / day) + ' 天前'
  return String(t).replace('T', ' ').slice(5, 16)
}

const statusTagType = (status) => {
  switch (status) {
    case 'running':
      return 'warning'
    case 'completed':
      return 'success'
    case 'failed':
      return 'danger'
    default:
      return 'info'
  }
}

const statusLabel = (status) => {
  switch (status) {
    case 'running':
      return '执行中'
    case 'completed':
      return '已完成'
    case 'failed':
      return '失败'
    case 'pending':
      return '待处理'
    default:
      return status || '未知'
  }
}

const actionBtnType = (actionType) => {
  if (actionType === 'primary') return 'primary'
  if (actionType === 'success') return 'success'
  return 'default'
}

/* ---------- 积分 ---------- */
const points = ref(null)
const featureCosts = ref({})

const featureCost = ref(0)
const featureEnabled = ref(true)

const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const fetchFeatureCosts = () => {
  getFeaturePoints()
    .then((list) => {
      const map = {}
      ;(list || []).forEach((f) => {
        map[f.featureCode] = f.pointsCost
      })
      featureCosts.value = map
    })
    .catch(() => {})
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('ai_agent_chat')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

onMounted(() => {
  // 刷新后恢复上次活动任务，便于在同一 taskId 上继续对话
  fetchTasks().then(() => {
    let savedId = null
    try {
      savedId = Number(localStorage.getItem(ACTIVE_TASK_KEY)) || null
    } catch (e) {
      savedId = null
    }
    if (savedId) {
      const task = tasks.value.find((t) => t.id === savedId)
      if (task) loadTask(task)
    }
  })
  fetchPoints()
  fetchFeatureCosts()
  fetchFeatureCost()
})
</script>

<template>
  <div class="agent-page">
    <!-- 移动端任务抽屉遮罩 -->
    <div v-if="taskDrawerOpen" class="task-mask" @click="taskDrawerOpen = false"></div>
    <!-- 左侧任务列表（移动端为抽屉） -->
    <aside class="task-panel" :class="{ 'mobile-open': taskDrawerOpen }">
      <div class="section-header">
        <h1 class="section-title">AI Agent 工作台</h1>
        <p class="section-subtitle">智能任务编排与多步骤执行</p>
      </div>

      <div class="task-head">
        <el-button type="primary" class="new-chat-btn" @click="startNewChat">
          <el-icon><Plus /></el-icon>
          <span>新建对话</span>
        </el-button>
      </div>

      <div class="task-list">
        <div v-if="tasks.length === 0" class="task-empty">
          <el-empty description="暂无任务" :image-size="56" />
        </div>
        <div
          v-for="t in tasks"
          :key="t.id"
          class="task-item"
          :class="{ active: t.id === activeTaskId }"
          @click="loadTask(t)"
        >
          <div class="task-icon">
            <el-icon><MagicStick /></el-icon>
          </div>
          <div class="task-meta">
            <div class="task-title">{{ t.title || '未命名任务' }}</div>
            <div class="task-sub">
              <el-tag :type="statusTagType(t.status)" size="small" effect="plain">
                {{ statusLabel(t.status) }}
              </el-tag>
              <span class="dot">·</span>
              <span>{{ formatRelative(t.createdAt) }}</span>
            </div>
          </div>
        </div>
      </div>

      <div class="panel-footer">
        <PointsEstimate
          :balance="points ?? 0"
          :cost="featureCosts['ai_agent_chat'] || 0"
          feature-label="AI Agent"
          :enabled="featureEnabled"
        />
      </div>
    </aside>

    <!-- 右侧对话区 -->
    <section class="chat-panel">
      <!-- 顶部工具栏 -->
      <header class="chat-header">
        <el-button
          class="mobile-task-toggle"
          size="small"
          plain
          @click="taskDrawerOpen = !taskDrawerOpen"
        >
          <el-icon><Menu /></el-icon>
        </el-button>
        <div class="chat-title-area">
          <h3 class="chat-title">
            {{ activeTask ? activeTask.title || 'AI Agent 对话' : 'AI Agent 对话' }}
          </h3>
          <el-tag
            v-if="activeTask"
            :type="statusTagType(activeTask.status)"
            size="small"
            effect="plain"
          >
            {{ statusLabel(activeTask.status) }}
          </el-tag>
          <el-tag v-else type="info" size="small" effect="plain">新对话</el-tag>
        </div>
        <div class="chat-tools">
          <el-button size="small" plain @click="fetchTasks">
            <el-icon><Refresh /></el-icon>
            <span>刷新</span>
          </el-button>
        </div>
      </header>

      <!-- 消息列表 -->
      <div ref="messagesScrollRef" class="messages-area">
        <!-- 空状态 -->
        <div v-if="messages.length === 0" class="empty-state">
          <div class="empty-card">
            <div class="empty-icon">🤖</div>
            <h2 class="empty-title">AI Agent 工作台</h2>
            <p class="empty-desc">
              告诉 Agent 你的需求，它将按照 7 步工作流自动完成：<br />
              理解需求 → 加载技能 → 执行计划 → 元数据生成 → 媒体生成 → 异步处理 → 内容保存 → 发布
            </p>
            <div class="suggest-grid">
              <div
                class="suggest-card"
                @click="(inputText = '帮我生成一篇小红书夏季防晒种草文案'), $refs.inputRef?.focus()"
              >
                <span class="sg-icon">📕</span>
                <div>
                  <div class="sg-title">小红书种草文案</div>
                  <div class="sg-desc">夏季防晒好物推荐</div>
                </div>
              </div>
              <div
                class="suggest-card"
                @click="(inputText = '生成抖音新品发布60秒口播脚本'), $refs.inputRef?.focus()"
              >
                <span class="sg-icon">🎬</span>
                <div>
                  <div class="sg-title">抖音短视频脚本</div>
                  <div class="sg-desc">新品发布口播稿</div>
                </div>
              </div>
              <div
                class="suggest-card"
                @click="(inputText = '撰写一篇公众号行业趋势分析长文'), $refs.inputRef?.focus()"
              >
                <span class="sg-icon">📝</span>
                <div>
                  <div class="sg-title">公众号长文</div>
                  <div class="sg-desc">行业趋势深度分析</div>
                </div>
              </div>
              <div
                class="suggest-card"
                @click="
                  (inputText = '帮我策划一场品牌新品发布会的内容矩阵'), $refs.inputRef?.focus()
                "
              >
                <span class="sg-icon">🎯</span>
                <div>
                  <div class="sg-title">内容矩阵策划</div>
                  <div class="sg-desc">品牌发布会全平台</div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- 消息列表 -->
        <div v-else class="messages-inner">
          <template v-for="m in messages" :key="m.id">
            <!-- 用户消息 -->
            <div v-if="m.role === 'user'" class="msg-row user-row">
              <div class="msg-bubble user-bubble">
                {{ m.content }}
              </div>
              <div class="msg-avatar user-avatar">我</div>
            </div>

            <!-- Agent 消息 -->
            <div v-else class="msg-row agent-row">
              <div class="msg-avatar agent-avatar">
                <el-icon><MagicStick /></el-icon>
              </div>
              <div class="msg-content">
                <!-- text 类型 -->
                <div v-if="m.type === 'text'" class="msg-bubble agent-bubble">
                  <MarkdownRenderer :content="m.content" />
                </div>

                <!-- step 类型 -->
                <div v-else-if="m.type === 'step'" class="msg-bubble agent-bubble">
                  <div class="msg-text">{{ m.content }}</div>
                  <el-steps
                    v-if="m.steps && m.steps.length"
                    :active="m.steps.length"
                    finish-status="success"
                    direction="vertical"
                    class="agent-steps"
                  >
                    <el-step
                      v-for="s in m.steps"
                      :key="s.stepIndex"
                      :title="s.title"
                      :description="s.desc"
                    />
                  </el-steps>
                </div>

                <!-- action 类型 -->
                <div v-else-if="m.type === 'action'" class="msg-bubble agent-bubble">
                  <div class="msg-text">{{ m.content }}</div>
                  <div class="action-group">
                    <el-button
                      v-for="a in m.actions"
                      :key="a.id"
                      :type="actionBtnType(a.type)"
                      size="small"
                      :disabled="m.executedActions && m.executedActions.has(a.id)"
                      :loading="executing && a.id !== 'modify'"
                      @click="handleAction(m, a)"
                    >
                      {{ a.label }}
                    </el-button>
                    <el-button
                      v-for="a in m.actions"
                      :key="'edit-' + a.id"
                      link
                      size="small"
                      type="info"
                      @click="openActionEdit(m, a)"
                    >
                      编辑参数
                    </el-button>
                  </div>
                  <pre v-if="m.actions && m.actions.some((a) => a.customArgs)" class="action-args">{{
                    m.actions
                      .filter((a) => a.customArgs)
                      .map((a) => a.label + ': ' + JSON.stringify(a.customArgs))
                      .join('\n')
                  }}</pre>
                </div>

                <!-- error 类型 -->
                <div v-else-if="m.type === 'error'" class="msg-bubble agent-bubble">
                  <el-alert :title="m.content" type="error" :closable="false" show-icon />
                </div>

                <!-- progress 类型 -->
                <div v-else-if="m.type === 'progress'" class="msg-bubble agent-bubble">
                  <div class="progress-text">{{ m.content }}</div>
                  <el-progress
                    v-if="m.progress"
                    :percentage="m.progress.percent || 0"
                    :status="m.progress.percent >= 100 ? 'success' : ''"
                  />
                  <div v-if="m.progress" class="progress-meta">
                    {{ m.progress.current }} / {{ m.progress.total }}
                  </div>
                </div>

                <!-- 未知类型兜底 -->
                <div v-else class="msg-bubble agent-bubble">
                  <MarkdownRenderer :content="m.content" />
                </div>
              </div>
            </div>
          </template>

          <!-- 等待指示 -->
          <div v-if="sending && !waitingForAction" class="msg-row agent-row">
            <div class="msg-avatar agent-avatar">
              <el-icon><MagicStick /></el-icon>
            </div>
            <div class="msg-content">
              <div class="msg-bubble agent-bubble typing">
                <span class="dot"></span>
                <span class="dot"></span>
                <span class="dot"></span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 输入区 -->
      <footer class="input-area">
        <div class="input-wrap">
          <el-input
            ref="inputRef"
            v-model="inputText"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 5 }"
            :disabled="inputLocked"
            :placeholder="
              inputLocked
                ? '当前任务已生成结果，继续生成请先点击「新建任务」'
                : '描述你的需求，例如：帮我生成一篇小红书种草文案'
            "
            resize="none"
            @keydown="onInputKeydown"
          />
          <div class="input-actions">
            <el-button
              type="primary"
              :loading="sending"
              :disabled="!canSend || !featureEnabled || inputLocked"
              @click="handleSend"
            >
              <el-icon><Promotion /></el-icon>
              <span>发送</span>
            </el-button>
          </div>
        </div>
        <div class="input-tip">
          <template v-if="inputLocked">
            当前为任务生成模式，每次生成会创建新任务，可继续调整动作参数或点击
            <el-button link type="primary" size="small" @click="startNewChat">新建任务</el-button>
          </template>
          <template v-else>
            Agent 将按 7 步工作流执行：理解需求 → 加载技能 → 执行计划 → 元数据 → 媒体 → 异步处理 →
            保存 → 发布
          </template>
        </div>
      </footer>
    </section>

    <!-- 动作参数编辑弹窗 -->
    <el-dialog v-model="editVisible" title="修改动作参数" width="min(480px, 94vw)">
      <div class="edit-dialog-body">
        <div class="edit-label">动作：{{ editTarget.action?.label }}</div>
        <el-input
          v-model="editArgsText"
          type="textarea"
          :autosize="{ minRows: 6, maxRows: 12 }"
          placeholder='请输入 JSON 参数，例如 {"title": "新的标题"}'
        />
        <div class="edit-tip">参数会优先提交到现有 action 接口；后端不支持时仅保存在本地</div>
      </div>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="submitActionEdit">保存参数</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.agent-page {
  width: 100%;
  box-sizing: border-box;
  display: flex;
  height: calc(100vh - 68px);
  max-width: 1400px;
  margin: 0 auto;
  padding: 0 100px;
  background: var(--ds-bg-page);
  border-top: 1px solid rgba(0, 0, 0, 0.06);
}

/* 移动端才显示的任务抽屉开关与遮罩 */
.mobile-task-toggle {
  display: none;
}

.task-mask {
  display: none;
}

/* ---------- 左侧任务列表 ---------- */
.task-panel {
  width: 28%;
  min-width: 260px;
  max-width: 340px;
  background: var(--ds-bg-elevated);
  border-right: 1px solid var(--ds-border);
  display: flex;
  flex-direction: column;
}

.section-header {
  padding: 12px 16px 0;
  margin-bottom: 16px;
}

.section-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px;
}

.section-subtitle {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.task-head {
  padding: 0 16px 8px;
}

.new-chat-btn {
  width: 100%;
  justify-content: center;
}

.task-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px 10px 16px;
}

.task-empty {
  padding: 40px 0;
  display: flex;
  justify-content: center;
}

.task-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  border-radius: 12px;
  cursor: pointer;
  transition: var(--ds-transition);
  margin-bottom: 4px;
}

.task-item:hover {
  background: rgba(26, 24, 20, 0.04);
}

.task-item.active {
  background: rgba(212, 168, 87, 0.12);
}

.task-item.active .task-title {
  color: var(--ds-primary-dark);
}

.task-icon {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: rgba(212, 168, 87, 0.14);
  color: var(--ds-primary-dark);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.task-meta {
  flex: 1;
  min-width: 0;
}

.task-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  margin-bottom: 4px;
}

.task-sub {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  display: flex;
  align-items: center;
  gap: 6px;
}

.task-sub .dot {
  color: var(--ds-border-strong);
}

.panel-footer {
  padding: 12px 16px 16px;
  border-top: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
}

.panel-footer :deep(.points-pill) {
  margin-bottom: 12px;
}

.panel-footer :deep(.points-estimate) {
  margin-bottom: 0;
}

/* ---------- 右侧对话区 ---------- */
.chat-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: var(--ds-bg);
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 24px;
  border-bottom: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
  gap: 12px;
  flex-wrap: wrap;
}

.chat-title-area {
  display: flex;
  align-items: center;
  gap: 10px;
}

.chat-title {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0;
  max-width: 360px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chat-tools {
  display: flex;
  gap: 6px;
}

.messages-area {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
}

.messages-inner {
  max-width: 880px;
  margin: 0 auto;
}

/* ---------- 空状态 ---------- */
.empty-state {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  min-height: 460px;
}

.empty-card {
  text-align: center;
  max-width: 680px;
  padding: 30px 24px;
}

.empty-icon {
  font-size: 56px;
  margin-bottom: 16px;
  animation: floatY 2.6s ease-in-out infinite;
}

@keyframes floatY {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-8px);
  }
}

.empty-title {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 10px;
}

.empty-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  line-height: 1.8;
  margin: 0 0 24px;
}

.suggest-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
  text-align: left;
}

.suggest-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.suggest-card:hover {
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.06);
  transform: translateY(-1px);
}

.sg-icon {
  font-size: 22px;
  flex-shrink: 0;
}

.sg-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.sg-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}

/* ---------- 消息气泡 ---------- */
.msg-row {
  display: flex;
  gap: 10px;
  margin-bottom: 18px;
  align-items: flex-start;
}

.user-row {
  flex-direction: row-reverse;
}

.msg-avatar {
  flex-shrink: 0;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: 700;
}

.user-avatar {
  background: #1a1814;
  color: var(--ds-primary);
  font-family: var(--ds-font-display);
}

.agent-avatar {
  background: rgba(212, 168, 87, 0.16);
  color: var(--ds-primary-dark);
}

.msg-content {
  flex: 1;
  min-width: 0;
  max-width: calc(100% - 50px);
}

.msg-bubble {
  padding: 12px 16px;
  border-radius: 14px;
  font-size: 14px;
  line-height: 1.7;
  word-break: break-word;
}

.user-bubble {
  background: #1a1814;
  color: #fdfcf8;
  border-top-right-radius: 4px;
  max-width: 80%;
  margin-left: auto;
}

.agent-bubble {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-top-left-radius: 4px;
  box-shadow: var(--ds-shadow);
}

.msg-text {
  color: var(--ds-text);
}

/* ---------- 步骤展示 ---------- */
.agent-steps {
  margin-top: 12px;
}

.agent-steps :deep(.el-step__title) {
  font-size: 13px;
}

.agent-steps :deep(.el-step__description) {
  font-size: 12px;
}

/* ---------- Action 按钮组 ---------- */
.action-group {
  display: flex;
  gap: 8px;
  margin-top: 12px;
  flex-wrap: wrap;
  align-items: center;
}

.action-args {
  margin: 8px 0 0;
  padding: 8px 10px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 8px;
  font-size: 12px;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  word-break: break-all;
}

.edit-dialog-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.edit-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.edit-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

/* ---------- Progress ---------- */
.progress-text {
  color: var(--ds-text);
  margin-bottom: 8px;
}

.progress-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 4px;
  text-align: right;
}

/* ---------- 输入指示器 ---------- */
.typing {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 14px 18px;
}

.typing .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ds-text-tertiary);
  animation: typing 1.2s infinite ease-in-out;
}

.typing .dot:nth-child(2) {
  animation-delay: 0.2s;
}

.typing .dot:nth-child(3) {
  animation-delay: 0.4s;
}

@keyframes typing {
  0%,
  60%,
  100% {
    transform: translateY(0);
    opacity: 0.4;
  }
  30% {
    transform: translateY(-5px);
    opacity: 1;
  }
}

/* ---------- 输入区 ---------- */
.input-area {
  border-top: 1px solid var(--ds-border);
  padding: 14px 24px 12px;
  background: var(--ds-bg-elevated);
}

.input-wrap {
  max-width: 880px;
  margin: 0 auto;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 10px 12px;
  transition: var(--ds-transition);
}

.input-wrap:focus-within {
  border-color: var(--ds-primary);
  box-shadow: 0 0 0 4px rgba(212, 168, 87, 0.12);
}

.input-wrap :deep(.el-textarea__inner) {
  box-shadow: none !important;
  background: transparent !important;
  border: none !important;
  padding: 0;
  font-size: 14px;
  line-height: 1.6;
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  margin-top: 8px;
}

.input-tip {
  max-width: 880px;
  margin: 6px auto 0;
  text-align: center;
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  /* 移动端左右留白收窄，避免内容被挤占 */
  .agent-page {
    padding: 0 12px;
  }
  /* 任务侧栏改为可折叠抽屉，输入区保持可用 */
  .task-panel {
    position: fixed;
    top: 68px;
    left: 0;
    bottom: 0;
    z-index: 120;
    width: 82%;
    min-width: 0;
    max-width: 320px;
    transform: translateX(-100%);
    transition: transform 0.25s ease;
  }
  .task-panel.mobile-open {
    transform: translateX(0);
    box-shadow: 0 8px 30px rgba(0, 0, 0, 0.18);
  }
  .task-mask {
    display: block;
    position: fixed;
    top: 68px;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 110;
    background: rgba(0, 0, 0, 0.35);
  }
  .chat-header {
    justify-content: flex-start;
  }
  .mobile-task-toggle {
    display: inline-flex;
  }
  .suggest-grid {
    grid-template-columns: 1fr;
  }
  .chat-tools .el-button span {
    display: none;
  }
}
</style>
