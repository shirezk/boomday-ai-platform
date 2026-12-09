<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown } from '@element-plus/icons-vue'
import {
  pagePrompts,
  createPrompt,
  updatePrompt,
  deletePrompt,
  updatePromptStatus,
  updatePromptPublishStatus,
  getPromptVersions,
  diffPromptVersions,
  rollbackPromptVersion
} from '../api/prompt'
import PaginationBar from '../components/PaginationBar.vue'
import { listAllChannels } from '../api/channel'

const platformOptions = [
  '小红书',
  '抖音',
  'B站',
  '公众号',
  '微博',
  '知乎',
  '热点洞察',
  '视频脚本',
  'AI图片生成',
  'AI视频生成'
]

const promptTypeOptions = ['fallback', 'skill']

const promptTypeLabels = {
  fallback: '保底提示词',
  skill: '平台Skill'
}

const moduleOptions = ['marketing', 'chatbot', 'data', 'audit', 'voice', 'office', 'code', 'translate', 'system']

const promptStatusOptions = [
  { value: 'draft', label: '草稿', type: 'info' },
  { value: 'published', label: '已发布', type: 'success' },
  { value: 'offline', label: '已下线', type: 'warning' }
]

function promptStatusMeta(status) {
  return (
    promptStatusOptions.find((s) => s.value === status) || {
      value: status,
      label: status || '未设置',
      type: 'info'
    }
  )
}

const availableVars = ['{brand}', '{hot_topic}', '{formatted_hot}', '{hot_analysis}', '{cases}']

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  platform: '',
  promptType: '',
  channel: '',
  promptStatus: ''
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  code: '',
  name: '',
  platform: '',
  channel: '',
  module: 'marketing',
  promptStatus: 'draft',
  promptType: 'skill',
  model: '',
  enabled: true,
  remark: '',
  content: '',
  changeSummary: ''
})

const rules = {
  code: [{ required: true, message: '请输入编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }]
}

const allChannels = ref([])
const channelMap = computed(() => {
  const map = {}
  for (const c of allChannels.value) {
    map[c.channel] = c
  }
  return map
})
const filterChannelOptions = computed(() => {
  if (!query.platform) return []
  return allChannels.value.filter((c) => c.platform === query.platform)
})
const dialogChannelOptions = computed(() => {
  if (!form.platform) return []
  return allChannels.value.filter((c) => c.platform === form.platform)
})

function channelLabel(channel) {
  if (!channel) return ''
  const c = channelMap.value[channel]
  if (c && c.channelName) return `${c.channelName} (${c.channel})`
  return channel
}

async function loadAllChannels() {
  try {
    const res = await listAllChannels()
    allChannels.value = res.data || []
  } catch (e) {
    allChannels.value = []
  }
}

const contentDialogVisible = ref(false)
const currentContent = ref('')

function enabledBool(enabled) {
  return Number(enabled) === 1
}

function promptTypeTagType(t) {
  if (t === 'fallback') return 'warning'
  if (t === 'skill') return 'primary'
  if (t === 'system') return 'danger'
  if (t === 'user') return 'success'
  return 'info'
}

function insertVar(v) {
  form.content = (form.content || '') + v
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ')
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.platform) params.platform = query.platform
    if (query.promptType) params.promptType = query.promptType
    if (query.channel) params.channel = query.channel
    if (query.promptStatus) params.promptStatus = query.promptStatus
    const res = await pagePrompts(params)
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onPlatformFilterChange() {
  query.channel = ''
  onSearch()
}

function onReset() {
  query.platform = ''
  query.promptType = ''
  query.channel = ''
  query.promptStatus = ''
  query.current = 1
  loadData()
}

function onPageChange(page) {
  query.current = page
  loadData()
}

function onSizeChange(size) {
  query.size = size
  query.current = 1
  loadData()
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    code: '',
    name: '',
    platform: '',
    channel: '',
    module: 'marketing',
    promptStatus: 'draft',
    promptType: 'skill',
    model: '',
    enabled: true,
    remark: '',
    content: '',
    changeSummary: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    platform: row.platform,
    channel: row.channel || '',
    module: row.module || 'marketing',
    promptStatus: row.promptStatus || 'draft',
    promptType: row.promptType,
    model: row.model,
    enabled: row.enabled,
    remark: row.remark,
    content: row.content,
    changeSummary: ''
  })
  dialogVisible.value = true
}

function onDialogPlatformChange() {
  form.channel = ''
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = {
        code: form.code,
        name: form.name,
        platform: form.platform,
        channel: form.channel || '',
        module: form.module,
        promptStatus: form.promptStatus,
        promptType: form.promptType,
        model: form.model,
        enabled: form.enabled ? 1 : 0,
        remark: form.remark,
        content: form.content
      }
      if (dialogMode.value === 'edit') {
        payload.changeSummary = form.changeSummary
      }
      if (dialogMode.value === 'create') {
        await createPrompt(payload)
        ElMessage.success('新增提示词成功')
      } else {
        await updatePrompt(form.id, payload)
        ElMessage.success('更新提示词成功')
      }
      dialogVisible.value = false
      loadData()
    } catch (e) {
    } finally {
      submitLoading.value = false
    }
  })
}

async function onStatusChange(row, newVal) {
  try {
    await updatePromptStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {}
}

async function onDelete(row) {
  try {
    await deletePrompt(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

async function onPublishStatusChange(row, status) {
  try {
    await updatePromptPublishStatus(row.id, status)
    ElMessage.success(
      status === 'published' ? '已发布上线' : status === 'offline' ? '已下线' : '已转为草稿'
    )
    loadData()
  } catch (e) {}
}

function handleMore(cmd, row) {
  switch (cmd) {
    case 'publish':
      onPublishStatusChange(row, 'published')
      break
    case 'offline':
      onPublishStatusChange(row, 'offline')
      break
    case 'delete':
      ElMessageBox.confirm('确定删除该提示词吗？', '提示', { type: 'warning' })
        .then(() => onDelete(row))
        .catch(() => {})
      break
  }
}

function viewContent(row) {
  currentContent.value = row.content || ''
  contentDialogVisible.value = true
}

const versionDialogVisible = ref(false)
const versionLoading = ref(false)
const versionList = ref([])
const currentPromptId = ref(null)
const diffV1 = ref(null)
const diffV2 = ref(null)
const diffLoading = ref(false)
const diffDialogVisible = ref(false)
const diffData = ref({ left: [], right: [] })

const diffV1Label = computed(() => {
  const v = versionList.value.find((x) => x.id === diffV1.value)
  return v ? `v${versionNumber(v)}` : '版本1'
})
const diffV2Label = computed(() => {
  const v = versionList.value.find((x) => x.id === diffV2.value)
  return v ? `v${versionNumber(v)}` : '版本2'
})

function versionNumber(v) {
  return v.version ?? v.versionNo ?? v.id
}

function versionEditor(v) {
  return v.operator ?? v.updateBy ?? v.creator ?? v.editor ?? '-'
}

function versionTime(v) {
  return formatTime(v.createTime ?? v.updateTime)
}

async function openVersions(row) {
  currentPromptId.value = row.id
  diffV1.value = null
  diffV2.value = null
  diffData.value = { left: [], right: [] }
  versionDialogVisible.value = true
  await loadVersions()
}

async function loadVersions() {
  versionLoading.value = true
  try {
    const res = await getPromptVersions(currentPromptId.value)
    versionList.value = res.data || []
  } catch (e) {
    versionList.value = []
  } finally {
    versionLoading.value = false
  }
}

function viewVersion(row) {
  currentContent.value = row.content || ''
  contentDialogVisible.value = true
}

async function onRollbackVersion(row) {
  try {
    await rollbackPromptVersion(currentPromptId.value, row.id)
    ElMessage.success('回滚成功')
    await loadVersions()
    loadData()
  } catch (e) {}
}

function computeLineDiff(leftStr, rightStr) {
  const leftLines = (leftStr || '').split('\n')
  const rightLines = (rightStr || '').split('\n')
  const m = leftLines.length
  const n = rightLines.length
  const dp = Array.from({ length: m + 1 }, () => new Array(n + 1).fill(0))
  for (let i = m - 1; i >= 0; i--) {
    for (let j = n - 1; j >= 0; j--) {
      if (leftLines[i] === rightLines[j]) {
        dp[i][j] = dp[i + 1][j + 1] + 1
      } else {
        dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1])
      }
    }
  }
  const left = []
  const right = []
  let i = 0
  let j = 0
  while (i < m && j < n) {
    if (leftLines[i] === rightLines[j]) {
      left.push({ type: 'normal', text: leftLines[i] })
      right.push({ type: 'normal', text: rightLines[j] })
      i++
      j++
    } else if (dp[i + 1][j] >= dp[i][j + 1]) {
      left.push({ type: 'del', text: leftLines[i] })
      right.push({ type: 'empty', text: '' })
      i++
    } else {
      left.push({ type: 'empty', text: '' })
      right.push({ type: 'add', text: rightLines[j] })
      j++
    }
  }
  while (i < m) {
    left.push({ type: 'del', text: leftLines[i] })
    right.push({ type: 'empty', text: '' })
    i++
  }
  while (j < n) {
    left.push({ type: 'empty', text: '' })
    right.push({ type: 'add', text: rightLines[j] })
    j++
  }
  return { left, right }
}

async function onDiff() {
  if (!diffV1.value || !diffV2.value) {
    ElMessage.warning('请选择两个版本进行对比')
    return
  }
  if (diffV1.value === diffV2.value) {
    ElMessage.warning('请选择两个不同的版本')
    return
  }
  diffLoading.value = true
  try {
    let leftContent = ''
    let rightContent = ''
    try {
      const res = await diffPromptVersions(currentPromptId.value, diffV1.value, diffV2.value)
      const data = res.data || {}
      const l = data.left ?? data.leftContent
      const r = data.right ?? data.rightContent
      if (typeof l === 'string') leftContent = l
      if (typeof r === 'string') rightContent = r
    } catch (e) {}
    if (!leftContent) {
      const va = versionList.value.find((v) => v.id === diffV1.value)
      leftContent = va?.content || ''
    }
    if (!rightContent) {
      const vb = versionList.value.find((v) => v.id === diffV2.value)
      rightContent = vb?.content || ''
    }
    diffData.value = computeLineDiff(leftContent, rightContent)
    diffDialogVisible.value = true
  } finally {
    diffLoading.value = false
  }
}

onMounted(() => {
  loadData()
  loadAllChannels()
})
</script>

<template>
  <div class="prompts-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Prompt Library</span>
        <h1 class="std-page-title">提示词库</h1>
        <p class="std-page-lede">管理 AI 模型提示词模板</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">新增提示词</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">FILTER BY</span>
          <el-select
            v-model="query.platform"
            placeholder="平台"
            style="width: 140px"
            @change="onPlatformFilterChange"
          >
            <el-option label="全部" value="" />
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
          <el-select
            v-model="query.channel"
            placeholder="频道"
            style="width: 180px"
            :disabled="!query.platform"
            @change="onSearch"
          >
            <el-option label="全部" value="" />
            <el-option
              v-for="c in filterChannelOptions"
              :key="c.channel"
              :value="c.channel"
              :label="`${c.channelName} (${c.channel})`"
            />
          </el-select>
          <el-select
            v-model="query.promptType"
            placeholder="类型"
            style="width: 140px"
            @change="onSearch"
          >
            <el-option label="全部" value="" />
            <el-option v-for="t in promptTypeOptions" :key="t" :value="t" :label="t" />
          </el-select>
          <el-select
            v-model="query.promptStatus"
            placeholder="发布状态"
            style="width: 140px"
            @change="onSearch"
          >
            <el-option label="全部" value="" />
            <el-option v-for="s in promptStatusOptions" :key="s.value" :value="s.value" :label="s.label" />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">提示词列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #header>
              <span class="table-header-label">ID</span>
            </template>
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="code" label="编码" width="160" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">CODE</span>
            </template>
            <template #default="{ row }">
              <span class="mono-text">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="180" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">NAME</span>
            </template>
          </el-table-column>
          <el-table-column prop="platform" label="平台" width="120">
            <template #header>
              <span class="table-header-label">PLATFORM</span>
            </template>
          </el-table-column>
          <el-table-column label="频道" width="200" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">CHANNEL</span>
            </template>
            <template #default="{ row }">
              <span v-if="!row.channel" class="std-tag">平台通用</span>
              <span v-else>{{ channelLabel(row.channel) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="120" align="center">
            <template #header>
              <span class="table-header-label">TYPE</span>
            </template>
            <template #default="{ row }">
              <span class="std-tag" :class="promptTypeTagType(row.promptType)">
                {{ promptTypeLabels[row.promptType] || row.promptType }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="model" label="实际模型名" width="180" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">MODEL</span>
            </template>
          </el-table-column>
          <el-table-column label="发布状态" width="110" align="center">
            <template #header>
              <span class="table-header-label">PUBLISH</span>
            </template>
            <template #default="{ row }">
              <el-tag :type="promptStatusMeta(row.promptStatus).type" size="small" effect="plain">
                {{ promptStatusMeta(row.promptStatus).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #header>
              <span class="table-header-label">STATUS</span>
            </template>
            <template #default="{ row }">
              <el-switch
                :model-value="enabledBool(row.enabled)"
                @update:model-value="(val) => onStatusChange(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #header>
              <span class="table-header-label">UPDATED</span>
            </template>
            <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="240" fixed="right" align="center">
            <template #header>
              <span class="table-header-label">ACTIONS</span>
            </template>
            <template #default="{ row }">
              <div class="table-actions">
                <el-button link type="primary" @click="viewContent(row)">查看</el-button>
                <el-button
                  v-permission="'admin:prompts:edit'"
                  link
                  type="primary"
                  @click="openEdit(row)"
                  >编辑</el-button
                >
                <el-button
                  v-permission="'admin:prompts:version'"
                  link
                  type="primary"
                  @click="openVersions(row)"
                  >版本</el-button
                >
                <el-dropdown trigger="click" @command="(cmd) => handleMore(cmd, row)">
                  <el-button link type="primary">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item
                        v-if="row.promptStatus !== 'published'"
                        v-permission="'admin:prompts:edit'"
                        command="publish"
                        >发布上线</el-dropdown-item
                      >
                      <el-dropdown-item
                        v-if="row.promptStatus === 'published'"
                        v-permission="'admin:prompts:edit'"
                        command="offline"
                        >下线</el-dropdown-item
                      >
                      <el-dropdown-item v-permission="'admin:prompts:delete'" command="delete"
                        >删除</el-dropdown-item
                      >
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <div class="std-table-foot">
          <PaginationBar
            v-model:current="query.current"
            v-model:size="query.size"
            :total="total"
            :page-sizes="[10, 20, 50]"
            @change="loadData"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增提示词' : '编辑提示词'"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="编码" prop="code">
          <el-input
            v-model="form.code"
            :disabled="dialogMode === 'edit'"
            placeholder="请输入编码"
          />
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入名称" />
        </el-form-item>
        <el-form-item label="平台" prop="platform">
          <el-select
            v-model="form.platform"
            placeholder="请选择平台"
            style="width: 100%"
            @change="onDialogPlatformChange"
          >
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
        </el-form-item>
        <el-form-item label="频道" prop="channel">
          <el-select
            v-model="form.channel"
            placeholder="留空表示平台通用"
            style="width: 100%"
            clearable
            :disabled="!form.platform"
          >
            <el-option label="平台通用" value="" />
            <el-option
              v-for="c in dialogChannelOptions"
              :key="c.channel"
              :value="c.channel"
              :label="`${c.channelName} (${c.channel})`"
            />
          </el-select>
          <div class="form-tip">
            选择具体频道后该提示词仅对该频道生效，留空则作为平台通用提示词。
          </div>
        </el-form-item>
        <el-form-item label="模块" prop="module">
          <el-select v-model="form.module" placeholder="请选择模块" style="width: 100%">
            <el-option v-for="m in moduleOptions" :key="m" :value="m" :label="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="发布状态" prop="promptStatus">
          <el-select v-model="form.promptStatus" style="width: 100%">
            <el-option v-for="s in promptStatusOptions" :key="s.value" :value="s.value" :label="s.label" />
          </el-select>
          <div class="form-tip">
            仅「已发布」状态参与运行时拼装；草稿与已下线配置保存后不会影响线上。
          </div>
        </el-form-item>
        <el-form-item label="类型" prop="promptType">
          <el-select v-model="form.promptType" placeholder="请选择类型" style="width: 100%">
            <el-option
              v-for="t in promptTypeOptions"
              :key="t"
              :value="t"
              :label="promptTypeLabels[t] || t"
            />
          </el-select>
          <div v-if="form.promptType === 'fallback'" class="form-tip">
            保底提示词为全局通用规则，会自动拼接到所有平台 system 消息最前。无需选择平台。
          </div>
          <div v-else-if="form.promptType === 'skill'" class="form-tip">
            平台 Skill 提示词为该平台专属创作指令，拼接到保底提示词之后。请选择对应平台。
          </div>
        </el-form-item>
        <el-form-item label="模型" prop="model">
          <el-input v-model="form.model" placeholder="关联模型（可选，留空则由用户选择）" />
        </el-form-item>
        <el-form-item label="状态" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="备注" />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <div class="content-wrap">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="20"
              placeholder="请输入提示词内容"
            />
            <div class="var-hints">
              <span class="var-hints-label">可用变量（点击插入）：</span>
              <span v-for="v in availableVars" :key="v" class="var-chip" @click="insertVar(v)">{{
                v
              }}</span>
            </div>
          </div>
        </el-form-item>
        <el-form-item v-if="dialogMode === 'edit'" label="变更摘要" prop="changeSummary">
          <el-input v-model="form.changeSummary" placeholder="本次修改的变更摘要（可选）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="contentDialogVisible"
      title="提示词内容"
      fullscreen
      class="std-dialog prompt-content-dialog"
      destroy-on-close
    >
      <el-input
        :model-value="currentContent"
        type="textarea"
        :autosize="{ minRows: 20, maxRows: 40 }"
        readonly
        class="prompt-content-input"
      />
      <template #footer>
        <el-button @click="contentDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="versionDialogVisible"
      title="版本历史"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <div class="version-toolbar">
        <el-select v-model="diffV1" placeholder="版本1" style="width: 180px">
          <el-option
            v-for="v in versionList"
            :key="v.id"
            :value="v.id"
            :label="`v${versionNumber(v)}`"
          />
        </el-select>
        <span class="diff-sep">VS</span>
        <el-select v-model="diffV2" placeholder="版本2" style="width: 180px">
          <el-option
            v-for="v in versionList"
            :key="v.id"
            :value="v.id"
            :label="`v${versionNumber(v)}`"
          />
        </el-select>
        <el-button type="primary" :loading="diffLoading" @click="onDiff">版本对比</el-button>
      </div>
      <el-table v-loading="versionLoading" :data="versionList" style="width: 100%">
        <el-table-column label="版本号" width="100" align="center">
          <template #header>
            <span class="table-header-label">VERSION</span>
          </template>
          <template #default="{ row }">v{{ versionNumber(row) }}</template>
        </el-table-column>
        <el-table-column
          prop="changeSummary"
          label="变更摘要"
          min-width="180"
          show-overflow-tooltip
        >
          <template #header>
            <span class="table-header-label">SUMMARY</span>
          </template>
        </el-table-column>
        <el-table-column label="编辑人" width="120" align="center">
          <template #header>
            <span class="table-header-label">EDITOR</span>
          </template>
          <template #default="{ row }">{{ versionEditor(row) }}</template>
        </el-table-column>
        <el-table-column label="时间" width="180">
          <template #header>
            <span class="table-header-label">TIME</span>
          </template>
          <template #default="{ row }">{{ versionTime(row) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160" align="center">
          <template #header>
            <span class="table-header-label">ACTIONS</span>
          </template>
          <template #default="{ row }">
            <div class="table-actions">
              <el-button link type="primary" @click="viewVersion(row)">查看</el-button>
              <el-popconfirm title="确定回滚到该版本吗？" @confirm="onRollbackVersion(row)">
                <template #reference>
                  <el-button link type="warning">回滚</el-button>
                </template>
              </el-popconfirm>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="versionDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="diffDialogVisible"
      title="版本对比"
      width="800px"
      top="5vh"
      class="std-dialog"
      destroy-on-close
    >
      <div class="diff-container">
        <div class="diff-col">
          <div class="diff-col-title">{{ diffV1Label }}</div>
          <div class="diff-lines">
            <div
              v-for="(line, idx) in diffData.left"
              :key="'l' + idx"
              :class="['diff-line', line.type]"
            >
              {{ line.text || ' ' }}
            </div>
          </div>
        </div>
        <div class="diff-col">
          <div class="diff-col-title">{{ diffV2Label }}</div>
          <div class="diff-lines">
            <div
              v-for="(line, idx) in diffData.right"
              :key="'r' + idx"
              :class="['diff-line', line.type]"
            >
              {{ line.text || ' ' }}
            </div>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="diffDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.prompts-page {
  max-width: 100%;
  padding: 0;
}

.filter-label {
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.15em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.id-text {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.mono-text {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  color: var(--ds-text);
  letter-spacing: 0.01em;
}

.table-header-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: none;
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-body);
}

.table-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.form-tip {
  margin-top: 6px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.6;
}

.content-wrap {
  width: 100%;
}

.var-hints {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.var-hints-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.var-chip {
  font-family: var(--ds-font-mono, 'JetBrains Mono', monospace);
  font-size: 12px;
  color: var(--ds-primary);
  background: rgba(230, 0, 35, 0.08);
  padding: 3px 8px;
  border: 1px solid rgba(230, 0, 35, 0.2);
  cursor: pointer;
  transition: all 0.15s ease;
  user-select: none;
}

.var-chip:hover {
  background: rgba(230, 0, 35, 0.15);
  transform: translateY(-1px);
}

.prompt-content-dialog :deep(.el-dialog__body) {
  padding: 0 24px;
}

.prompt-content-input :deep(.el-textarea__inner) {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  line-height: 1.7;
  min-height: calc(100vh - 200px) !important;
}

.version-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.diff-sep {
  color: var(--ds-text-tertiary);
  font-size: 13px;
  font-style: normal;
}

.diff-container {
  display: flex;
  gap: 16px;
}

.diff-col {
  flex: 1;
  min-width: 0;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  overflow: hidden;
}

.diff-col-title {
  padding: 10px 14px;
  background: #fafaf7;
  font-weight: 600;
  border-bottom: 1px solid var(--ds-border-light);
  font-family: var(--ds-font-display);
  font-size: 14px;
}

.diff-lines {
  max-height: 60vh;
  overflow: auto;
  font-family: var(--ds-font-mono);
  font-size: 13px;
}

.diff-line {
  padding: 2px 12px;
  white-space: pre-wrap;
  word-break: break-all;
  line-height: 1.6;
}

.diff-line.del {
  background: #fff5f6;
  color: var(--ds-danger);
}

.diff-line.add {
  background: #f4faf7;
  color: var(--ds-success);
}

.diff-line.empty {
  background: #fafaf7;
  color: var(--ds-text-tertiary);
}

@media (max-width: 768px) {
  .diff-container {
    flex-direction: column;
  }

  .version-toolbar {
    flex-wrap: wrap;
  }
}
</style>
