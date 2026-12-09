<script setup>
import { computed, onMounted, reactive, ref, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Plus,
  Search,
  User,
  Check,
  Key,
  Refresh,
  Download,
  View,
  Wallet,
  Edit,
  GoldMedal,
  Delete,
  Cpu
} from '@element-plus/icons-vue'
import TotpVerifyDialog from '../components/TotpVerifyDialog.vue'
import {
  pageUsers,
  getUserById,
  createUser,
  updateUser,
  deleteUser,
  updateUserStatus,
  rechargePoints,
  exportUsers
} from '../api/user'
import {
  listUserSidePermissions,
  getUserPermissions,
  grantUserPermissions
} from '../api/permission'
import { getUserModels, grantUserModels } from '../api/userModels'
import { pageLlmModels } from '../api/llmModel'
import { upgradeMembership, listMemberships } from '../api/membership'
import PaginationBar from '../components/PaginationBar.vue'

const router = useRouter()

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  keyword: ''
})

const dataLoaded = ref(false)

const membershipLevels = ref([])

// 批量操作选中的行
const selectedRows = ref([])

function handleSelectionChange(rows) {
  selectedRows.value = rows || []
}

function clearSelection() {
  selectedRows.value = []
}

// 批量操作按钮未选中时禁用
const batchDisabled = computed(() => selectedRows.value.length === 0)

// 批量操作：对全部选中用户执行（充值 / 功能权限）
function openBatchRecharge() {
  if (!selectedRows.value.length) return
  rechargeBatchIds.value = selectedRows.value.map((r) => r.id)
  rechargeForm.userId = null
  rechargeForm.username = `已选 ${rechargeBatchIds.value.length} 位用户`
  rechargeForm.amount = 1
  rechargeForm.remark = ''
  rechargeDialogVisible.value = true
}

function openBatchUserPerms() {
  if (!selectedRows.value.length) return
  const ids = selectedRows.value.map((r) => r.id)
  permBatchIds.value = ids
  openUserPerms(selectedRows.value[0], ids)
}

// 导出当前筛选结果
const exporting = ref(false)

async function handleExport() {
  exporting.value = true
  try {
    const blob = await exportUsers({ keyword: query.keyword })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'users.csv'
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) {
    ElMessage.error(e && e.message ? e.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  username: '',
  password: '',
  nickname: '',
  email: '',
  status: 1,
  experienceUnlimited: 0
})

const rules = computed(() => {
  if (dialogMode.value === 'create') {
    return {
      username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
      password: [
        { required: true, message: '请输入密码', trigger: 'blur' },
        { min: 6, message: '密码至少 6 位', trigger: 'blur' }
      ],
      nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
      email: [{ type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' }],
      status: [{ required: true, message: '请选择状态', trigger: 'change' }]
    }
  }
  return {
    nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
    email: [{ type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' }],
    status: [{ required: true, message: '请选择状态', trigger: 'change' }]
  }
})

function statusText(status) {
  return status === 1 ? '启用' : '禁用'
}

function statusType(status) {
  return status === 1 ? 'success' : 'danger'
}

function levelText(level) {
  if (level === null || level === undefined) return '免费'
  const item = membershipLevels.value.find((m) => m.level === level)
  return item ? item.name : '未知'
}

function levelTagType(level) {
  if (level === null || level === undefined) return 'info'
  if (level === 1) return 'info'
  if (level === 2) return ''
  if (level === 3) return 'warning'
  if (level === 4) return 'success'
  return 'danger'
}

function enabledBool(val) {
  return Number(val) === 1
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
  dataLoaded.value = false
  try {
    const res = await pageUsers({
      current: query.current,
      size: query.size,
      keyword: query.keyword
    })
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
    // 数据刷新后清空选中状态
    clearSelection()
  } finally {
    loading.value = false
    nextTick(() => {
      dataLoaded.value = true
    })
  }
}

async function loadMembershipLevels() {
  try {
    const res = await listMemberships()
    membershipLevels.value = res.data || []
  } catch (e) {
    // ignore
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.keyword = ''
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
    username: '',
    password: '',
    nickname: '',
    email: '',
    status: 1,
    experienceUnlimited: 0
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    username: row.username,
    password: '',
    nickname: row.nickname,
    email: row.email || '',
    status: row.status,
    experienceUnlimited: Number(row.experienceUnlimited) === 1 ? 1 : 0
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogMode.value === 'create') {
        await createUser({
          username: form.username,
          password: form.password,
          nickname: form.nickname,
          email: form.email,
          status: form.status
        })
        ElMessage.success('新增用户成功')
      } else {
        const payload = {
          nickname: form.nickname,
          email: form.email,
          status: form.status,
          experienceUnlimited: form.experienceUnlimited
        }
        if (form.password) payload.password = form.password
        await updateUser(form.id, payload)
        ElMessage.success('更新用户成功')
      }
      dialogVisible.value = false
      loadData()
    } catch (e) {
      // ignore
    } finally {
      submitLoading.value = false
    }
  })
}

async function onStatusChange(row, newVal) {
  if (!dataLoaded.value) return
  try {
    await updateUserStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    const item = list.value.find((r) => r.id === row.id)
    if (item) item.status = newVal ? 1 : 0
  } catch (e) {
    // ignore
  }
}

async function onExperienceUnlimitedChange(row, unlimited) {
  if (!dataLoaded.value) return
  try {
    await updateUser(row.id, { experienceUnlimited: unlimited ? 1 : 0 })
    ElMessage.success(
      unlimited ? '已取消该用户的体验模式限次' : '已恢复该用户的体验模式限次'
    )
  } catch (e) {
    // 保存失败时回滚开关状态
    row.experienceUnlimited = unlimited ? 0 : 1
  }
}

async function onDelete(row) {
  try {
    await deleteUser(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // ignore
  }
}

const rechargeDialogVisible = ref(false)
const rechargeLoading = ref(false)
const rechargeBatchIds = ref([])
const rechargeForm = reactive({
  userId: null,
  username: '',
  amount: 1,
  remark: ''
})

function openRecharge(row) {
  rechargeBatchIds.value = []
  rechargeForm.userId = row.id
  rechargeForm.username = row.username
  rechargeForm.amount = 1
  rechargeForm.remark = ''
  rechargeDialogVisible.value = true
}

async function submitRecharge() {
  if (!rechargeForm.amount || rechargeForm.amount < 1) {
    ElMessage.warning('请输入有效的充值金额')
    return
  }
  totpDialogVisible.value = true
}

const totpDialogVisible = ref(false)

async function onTotpVerified(totpCode) {
  rechargeLoading.value = true
  try {
    const ids = rechargeBatchIds.value.length
      ? rechargeBatchIds.value
      : [rechargeForm.userId]
    let success = 0
    const failed = []
    for (const id of ids) {
      try {
        await rechargePoints(id, {
          amount: rechargeForm.amount,
          remark: rechargeForm.remark,
          totpCode
        })
        success++
      } catch (e) {
        failed.push(id)
      }
    }
    if (failed.length) {
      ElMessage.warning(`充值完成：成功 ${success} 个，失败 ${failed.length} 个`)
    } else {
      ElMessage.success(`充值成功（${success} 个用户）`)
    }
    rechargeDialogVisible.value = false
    rechargeBatchIds.value = []
    loadData()
  } finally {
    rechargeLoading.value = false
  }
}

// ---- 用户端功能权限(TTS等) ----
const permDialogVisible = ref(false)
const permLoading = ref(false)
const permUserId = ref(null)
const permUsername = ref('')
const permBatchIds = ref([])
const allUserPerms = ref([])
const grantedPermCodes = ref([])

async function openUserPerms(row, batchIds = []) {
  permUserId.value = row.id
  permUsername.value = batchIds.length > 1 ? `已选 ${batchIds.length} 位用户` : row.username
  permBatchIds.value = batchIds.length ? batchIds : [row.id]
  permDialogVisible.value = true
  permLoading.value = true
  grantedPermCodes.value = []
  allUserPerms.value = []
  try {
    const [allRes, userRes] = await Promise.all([
      listUserSidePermissions(),
      getUserPermissions(row.id)
    ])
    // 加载全量用户端权限，不再过滤 voice 前缀
    allUserPerms.value = allRes.data || []
    grantedPermCodes.value = (userRes.data || []).map((p) => p.code)
  } catch (e) {
    // ignore
  } finally {
    permLoading.value = false
  }
}

async function submitUserPerms() {
  permLoading.value = true
  try {
    // 批量模式下把同一权限集合应用到所有选中用户
    for (const id of permBatchIds.value) {
      await grantUserPermissions(id, grantedPermCodes.value)
    }
    ElMessage.success(
      permBatchIds.value.length > 1
        ? `已更新 ${permBatchIds.value.length} 位用户的功能权限`
        : '功能权限更新成功'
    )
    permDialogVisible.value = false
  } catch (e) {
    // ignore
  } finally {
    permLoading.value = false
  }
}

// 计算属性：按模块分组权限
const groupedPerms = computed(() => {
  const groups = {}
  allUserPerms.value.forEach((p) => {
    // 根据 code 前缀分组
    const prefix = p.code.split(':')[1] || 'other'
    if (!groups[prefix]) groups[prefix] = []
    groups[prefix].push(p)
  })
  return groups
})

// ---- 大模型权限管理 ----
const modelDialogVisible = ref(false)
const modelLoading = ref(false)
const modelUserId = ref(null)
const modelUsername = ref('')
const allModels = ref([]) // 所有启用的模型列表
const membershipModelIds = ref([]) // 会员等级已有的模型ID
const userModelIds = ref([]) // 手动分配的模型ID（可勾选/取消）
const selectedModelIds = ref([]) // 当前勾选的手动分配模型ID

async function openUserModels(row) {
  modelUserId.value = row.id
  modelUsername.value = row.username
  modelDialogVisible.value = true
  modelLoading.value = true
  try {
    // 并行加载：全部模型 + 用户模型详情
    const [modelsRes, userModelsRes] = await Promise.all([
      pageLlmModels({ current: 1, size: 1000 }),
      getUserModels(row.id)
    ])
    allModels.value = (modelsRes.data?.records || []).filter((m) => m.enabled === 1)
    const detail = userModelsRes.data || {}
    membershipModelIds.value = (detail.membershipModels || []).map((m) => m.id)
    userModelIds.value = (detail.userModels || []).map((m) => m.id)
    selectedModelIds.value = [...userModelIds.value]
  } catch (e) {
    // ignore
  } finally {
    modelLoading.value = false
  }
}

async function submitUserModels() {
  modelLoading.value = true
  try {
    await grantUserModels(modelUserId.value, selectedModelIds.value)
    ElMessage.success('模型权限更新成功')
    modelDialogVisible.value = false
  } catch (e) {
    // ignore
  } finally {
    modelLoading.value = false
  }
}

// 判断模型是否为会员权益（不可取消）
function isMembershipModel(modelId) {
  return membershipModelIds.value.includes(modelId)
}

// 按模型类型分组
const groupedModels = computed(() => {
  const groups = {}
  allModels.value.forEach((m) => {
    const type = m.modelType || 'other'
    if (!groups[type]) groups[type] = []
    groups[type].push(m)
  })
  return groups
})

const modelTypeLabels = {
  text: '语言模型',
  tts: '语音合成',
  asr: '语音识别',
  voice_clone: '声音复刻',
  voice_design: '声音设计',
  image: '图片模型',
  video: '视频模型',
  embedding: '向量模型',
  multimodal: '多模态'
}

function onModelCheck(modelId, checked) {
  if (isMembershipModel(modelId)) return
  if (checked) {
    if (!selectedModelIds.value.includes(modelId)) {
      selectedModelIds.value.push(modelId)
    }
  } else {
    selectedModelIds.value = selectedModelIds.value.filter((id) => id !== modelId)
  }
}

// ---- 会员等级快捷调整 ----
const membershipDialogVisible = ref(false)
const currentUser = ref(null)
const membershipLoading = ref(false)
const membershipForm = reactive({
  targetLevel: 1,
  expireAt: null
})

function openMembershipDialog(row) {
  currentUser.value = row
  membershipForm.targetLevel = row.membershipLevel || 1
  membershipForm.expireAt = row.membershipExpire || null
  membershipDialogVisible.value = true
}

async function handleMembershipSubmit() {
  membershipLoading.value = true
  try {
    await upgradeMembership({
      userId: currentUser.value.id,
      targetLevel: membershipForm.targetLevel,
      planType: 'manual',
      expireAt: membershipForm.expireAt
    })
    ElMessage.success('会员等级调整成功')
    membershipDialogVisible.value = false
    await loadData()
  } catch (e) {
    // 错误由拦截器处理
  } finally {
    membershipLoading.value = false
  }
}

function openDetail(row) {
  router.push(`/users/${row.id}`)
}

onMounted(() => {
  loadData()
  loadMembershipLevels()
})
</script>

<template>
  <div class="users-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">User Management</span>
        <h1 class="std-page-title">用户管理</h1>
        <p class="std-page-lede">管理平台注册用户信息与状态 — 浏览、编辑与配置用户权限</p>
      </div>
      <div class="std-page-head-right">
        <el-button
          v-permission="'admin:users:recharge'"
          :disabled="batchDisabled"
          @click="openBatchRecharge"
        >
          <el-icon><Wallet /></el-icon>
          <span>批量充值</span>
        </el-button>
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增用户</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-input
            v-model="query.keyword"
            placeholder="搜索用户名、昵称、邮箱..."
            clearable
            style="max-width: 420px; min-width: 200px; flex: 1"
            @keyup.enter="onSearch"
            @clear="onSearch"
          >
            <template #prefix>
              <el-icon class="search-icon"><Search /></el-icon>
            </template>
          </el-input>
          <el-button type="primary" @click="onSearch">搜索</el-button>
          <el-button @click="onReset">重置</el-button>
        </div>
        <div class="std-filter-bar-actions">
          <span class="std-meta-item">
            <el-icon><User /></el-icon>
            共 <b>{{ total }}</b> 位用户
          </span>
          <span v-if="selectedRows.length > 0" class="std-meta-item">
            <el-icon><Check /></el-icon>
            已选 <b>{{ selectedRows.length }}</b> 项
          </span>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">用户列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
          <div class="std-table-head-right">
            <div v-if="selectedRows.length > 0" class="std-batch-actions">
              <span class="std-batch-label">批量操作</span>
              <el-button
                v-permission="'admin:users:recharge'"
                size="small"
                @click="openBatchRecharge"
              >
                <el-icon><Wallet /></el-icon>
                充值
              </el-button>
              <el-button
                v-permission="'admin:users:edit'"
                size="small"
                type="primary"
                plain
                @click="openBatchUserPerms"
              >
                <el-icon><Key /></el-icon>
                功能权限
              </el-button>
              <el-button size="small" text @click="clearSelection">取消选择</el-button>
            </div>
            <div v-else class="std-table-tools">
              <el-button size="small" text @click="loadData">
                <el-icon><Refresh /></el-icon>
                刷新
              </el-button>
              <el-button size="small" text :loading="exporting" @click="handleExport">
                <el-icon><Download /></el-icon>
                导出
              </el-button>
            </div>
          </div>
        </div>

        <el-table
          v-loading="loading"
          :data="list"
          style="width: 100%"
          @selection-change="handleSelectionChange"
        >
          <el-table-column type="selection" width="52" />
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column label="用户信息" min-width="220">
            <template #default="{ row }">
              <div class="user-cell">
                <div class="user-avatar">
                  {{ (row.nickname || row.username || 'U').charAt(0).toUpperCase() }}
                </div>
                <div class="user-info">
                  <div class="user-name">{{ row.nickname || row.username }}</div>
                  <div class="user-handle">@{{ row.username }}</div>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="email" label="邮箱" min-width="200" />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-switch
                v-model="row.status"
                :active-value="1"
                :inactive-value="0"
                :disabled="!dataLoaded"
                size="small"
                @change="onStatusChange(row, row.status === 1)"
              />
            </template>
          </el-table-column>
          <el-table-column label="体验限次" width="120" align="center">
            <template #default="{ row }">
              <el-switch
                v-model="row.experienceUnlimited"
                :active-value="1"
                :inactive-value="0"
                :disabled="!dataLoaded"
                size="small"
                inline-prompt
                active-text="不限"
                inactive-text="限次"
                @change="(val) => onExperienceUnlimitedChange(row, val === 1)"
              />
            </template>
          </el-table-column>
          <el-table-column label="会员等级" width="130" align="center">
            <template #default="{ row }">
              <el-tag :type="levelTagType(row.membershipLevel)" size="small">
                {{ levelText(row.membershipLevel) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="积分余额" width="130" align="center">
            <template #default="{ row }">
              <span class="points-text">{{
                row.points != null ? Number(row.points).toLocaleString() : '0'
              }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="320" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button size="small" type="primary" link @click="openDetail(row)"
                  >查看</el-button
                >
                <el-button
                  v-permission="'admin:users:recharge'"
                  size="small"
                  type="primary"
                  link
                  @click="openRecharge(row)"
                  >充值</el-button
                >
                <el-button
                  v-permission="'admin:users:edit'"
                  size="small"
                  type="primary"
                  link
                  @click="openEdit(row)"
                  >编辑</el-button
                >
                <el-button
                  v-permission="'admin:users:edit'"
                  size="small"
                  type="warning"
                  link
                  @click="openMembershipDialog(row)"
                  >会员</el-button
                >
                <el-button
                  v-permission="'admin:users:edit'"
                  size="small"
                  type="primary"
                  link
                  @click="openUserPerms(row)"
                  >功能权限</el-button
                >
                <el-button
                  v-permission="'admin:users:edit'"
                  size="small"
                  type="success"
                  link
                  @click="openUserModels(row)"
                  >模型权限</el-button
                >
                <el-popconfirm title="确定删除该用户吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button v-permission="'admin:users:delete'" size="small" type="danger" link
                      >删除</el-button
                    >
                  </template>
                </el-popconfirm>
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
      :title="dialogMode === 'create' ? '新增用户' : '编辑用户'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入用户名"
            :disabled="dialogMode === 'edit'"
          />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="dialogMode === 'edit' ? '留空则不修改密码' : '请输入密码'"
          />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="请输入昵称" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="form.status" style="width: 100%">
            <el-option :value="1" label="启用" />
            <el-option :value="0" label="禁用" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="dialogMode === 'edit'" label="体验限次">
          <el-switch
            v-model="form.experienceUnlimited"
            :active-value="1"
            :inactive-value="0"
            active-text="不限次"
            inactive-text="受限"
          />
          <div class="form-tip">
            开启后该用户在体验模式下不受每日文本/图片/视频生成次数限制
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="rechargeDialogVisible"
      title="充值积分"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form label-width="80px">
        <el-form-item label="用户">
          <span>{{ rechargeForm.username }}</span>
        </el-form-item>
        <el-form-item label="金额">
          <el-input-number v-model="rechargeForm.amount" :min="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="rechargeForm.remark" placeholder="请输入备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rechargeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="rechargeLoading" @click="submitRecharge"
          >确定</el-button
        >
      </template>
    </el-dialog>

    <el-dialog
      v-model="permDialogVisible"
      :title="`功能权限管理 - ${permUsername}`"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <div v-loading="permLoading">
        <div class="std-assign-summary">
          已授权 <b>{{ grantedPermCodes.length }}</b> / 共 {{ allUserPerms.length }} 项功能权限
        </div>
        <el-checkbox-group v-model="grantedPermCodes">
          <div v-for="(perms, prefix) in groupedPerms" :key="prefix" class="std-model-group">
            <div class="std-model-group-title">{{ prefix }}</div>
            <div
              v-for="p in perms"
              :key="p.code"
              class="std-assign-item"
              :class="{ assigned: grantedPermCodes.includes(p.code) }"
            >
              <el-checkbox :value="p.code">
                <span class="std-assign-name">{{ p.name }}</span>
                <span class="std-assign-meta">{{ p.code }}</span>
              </el-checkbox>
              <el-tag
                v-if="grantedPermCodes.includes(p.code)"
                type="success"
                size="small"
                effect="plain"
                class="std-assign-tag"
              >
                已授权
              </el-tag>
              <el-tag v-else type="info" size="small" effect="plain" class="std-assign-tag">
                未授权
              </el-tag>
            </div>
          </div>
        </el-checkbox-group>
        <el-empty v-if="!permLoading && allUserPerms.length === 0" description="暂无用户端权限" />
      </div>
      <template #footer>
        <el-button @click="permDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="permLoading" @click="submitUserPerms">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="membershipDialogVisible"
      title="调整会员等级"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <div class="std-membership-dialog">
        <div class="std-dialog-user-info">
          <span class="std-dialog-label">用户：</span>
          <span>{{ currentUser?.nickname }} ({{ currentUser?.username }})</span>
        </div>
        <div class="std-dialog-current-level">
          <span class="std-dialog-label">当前等级：</span>
          <el-tag :type="levelTagType(currentUser?.membershipLevel)" size="small" effect="plain">
            {{ levelText(currentUser?.membershipLevel) }}
          </el-tag>
        </div>
        <div class="std-dialog-form-item">
          <label class="std-dialog-form-label">目标等级</label>
          <el-select
            v-model="membershipForm.targetLevel"
            placeholder="选择目标等级"
            style="width: 100%"
          >
            <el-option
              v-for="m in membershipLevels"
              :key="m.level"
              :value="m.level"
              :label="m.name"
            />
          </el-select>
        </div>
        <div class="std-dialog-form-item">
          <label class="std-dialog-form-label">到期时间</label>
          <el-date-picker
            v-model="membershipForm.expireAt"
            type="datetime"
            placeholder="选择到期时间（留空则永久）"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="membershipDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="membershipLoading" @click="handleMembershipSubmit"
          >确认调整</el-button
        >
      </template>
    </el-dialog>

    <el-dialog
      v-model="modelDialogVisible"
      :title="`模型权限管理 - ${modelUsername}`"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <div v-loading="modelLoading">
        <div class="std-assign-summary">
          会员权益模型 <b>{{ membershipModelIds.length }}</b> 个 · 手动分配
          <b>{{ selectedModelIds.length }}</b> 个 · 总计可用
          <b>{{ Array.from(new Set([...membershipModelIds, ...selectedModelIds])).length }}</b> 个
        </div>
        <div v-for="(models, type) in groupedModels" :key="type" class="std-model-group">
          <div class="std-model-group-title">{{ modelTypeLabels[type] || type }}</div>
          <div
            v-for="m in models"
            :key="m.id"
            class="std-assign-item"
            :class="{ assigned: isMembershipModel(m.id) || selectedModelIds.includes(m.id) }"
          >
            <el-checkbox
              :model-value="isMembershipModel(m.id) || selectedModelIds.includes(m.id)"
              :disabled="isMembershipModel(m.id)"
              @change="(val) => onModelCheck(m.id, val)"
            >
              <span class="std-assign-name">{{ m.name }}</span>
              <span class="std-assign-meta">{{ m.code }}</span>
            </el-checkbox>
            <el-tag
              v-if="isMembershipModel(m.id)"
              type="warning"
              size="small"
              effect="plain"
              class="std-assign-tag"
            >
              会员权益
            </el-tag>
            <el-tag
              v-else-if="selectedModelIds.includes(m.id)"
              type="success"
              size="small"
              effect="plain"
              class="std-assign-tag"
            >
              手动分配
            </el-tag>
            <el-tag v-else type="info" size="small" effect="plain" class="std-assign-tag">
              未分配
            </el-tag>
          </div>
        </div>
        <el-empty v-if="!modelLoading && allModels.length === 0" description="暂无可用模型" />
      </div>
      <template #footer>
        <el-button @click="modelDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="modelLoading" @click="submitUserModels">确定</el-button>
      </template>
    </el-dialog>

    <TotpVerifyDialog v-model:visible="totpDialogVisible" @verified="onTotpVerified" />
  </div>
</template>

<style scoped>
.search-icon {
  color: var(--ds-text-tertiary);
}

.form-tip {
  width: 100%;
  margin-top: 6px;
  color: var(--ds-text-tertiary);
  font-size: 12px;
  line-height: 1.5;
}

.std-meta-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.std-meta-item b {
  color: var(--ds-text);
  font-weight: 600;
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  font-family: var(--ds-font-display);
}

.std-batch-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.std-batch-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: none;
  color: var(--ds-primary);
  padding: 4px 10px;
  border: 1px solid var(--ds-primary);
  border-radius: 4px;
  font-family: var(--ds-font-body);
}

.std-table-tools {
  display: flex;
  align-items: center;
  gap: 4px;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user-avatar {
  width: 40px;
  height: 40px;
  border-radius: var(--ds-radius-sm);
  background: var(--ds-text);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  font-weight: 600;
  flex-shrink: 0;
  font-family: var(--ds-font-display);
  letter-spacing: 0.02em;
}

.user-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.user-name {
  font-size: 14.5px;
  font-weight: 600;
  color: var(--ds-text);
  line-height: 1.3;
  font-family: var(--ds-font-body);
}

.user-handle {
  font-size: 12.5px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.points-text {
  font-family: var(--ds-font-display);
  font-weight: 600;
  font-size: 15px;
  color: var(--ds-text);
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.01em;
}

.std-assign-summary {
  margin-bottom: 20px;
  padding: 16px 20px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
  border-left: 3px solid var(--ds-primary);
  font-size: 14px;
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-body);
  border-radius: var(--ds-radius-sm);
}

.std-assign-summary b {
  color: var(--ds-primary);
  font-size: 18px;
  font-weight: 700;
  font-family: var(--ds-font-display);
}

.std-assign-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  margin-bottom: 8px;
  border: 1px solid var(--ds-border-light);
  background: #fff;
  transition: all 0.15s ease;
  border-radius: var(--ds-radius-sm);
}

.std-assign-item:hover {
  border-color: var(--ds-border);
  background: var(--ds-bg);
}

.std-assign-item.assigned {
  border-color: var(--ds-success);
  background: rgba(45, 122, 79, 0.03);
  border-left: 3px solid var(--ds-success);
}

.std-assign-item :deep(.el-checkbox) {
  width: 100%;
  height: auto;
}

.std-assign-item :deep(.el-checkbox__label) {
  white-space: normal;
  line-height: 1.5;
}

.std-assign-name {
  font-weight: 600;
  color: var(--ds-text);
  font-size: 14.5px;
  font-family: var(--ds-font-body);
}

.std-assign-meta {
  display: block;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 3px;
  font-family: var(--ds-font-mono);
  font-style: normal;
}

.std-assign-tag {
  flex-shrink: 0;
  margin-left: 16px;
}

.std-model-group {
  margin-bottom: 24px;
}

.std-model-group-title {
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.05em;
  text-transform: none;
  color: var(--ds-primary);
  margin-bottom: 12px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border-light);
  font-family: var(--ds-font-body);
}

.std-membership-dialog {
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding: 4px 0;
}

.std-dialog-user-info,
.std-dialog-current-level {
  font-size: 14px;
  display: flex;
  align-items: center;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--ds-border-light);
}

.std-dialog-current-level {
  padding-bottom: 0;
  border-bottom: none;
}

.std-dialog-label {
  color: var(--ds-text-tertiary);
  margin-right: 10px;
  font-weight: 500;
  font-style: normal;
  font-family: var(--ds-font-body);
}

.std-dialog-form-item {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.std-dialog-form-label {
  font-weight: 600;
  color: var(--ds-text);
  margin: 0;
  font-size: 13px;
  letter-spacing: 0.05em;
  text-transform: none;
  font-family: var(--ds-font-display);
}

@media (max-width: 768px) {
  .user-avatar {
    width: 36px;
    height: 36px;
    font-size: 14px;
  }

  .user-name {
    font-size: 13.5px;
  }
}
</style>
