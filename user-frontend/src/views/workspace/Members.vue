<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getDefaultWorkspace,
  listWorkspaceMembers,
  searchWorkspaceUsers,
  addWorkspaceMember,
  updateWorkspaceMemberRole,
  removeWorkspaceMember
} from '../../api/workspace'
import { useAuthStore } from '../../store/auth'
import { useWorkspaceStore } from '../../store/workspace'
import { membershipLevelName } from '../../utils/membershipLevels'

const router = useRouter()
const authStore = useAuthStore()
const workspaceStore = useWorkspaceStore()

const workspace = ref(null)
const loading = ref(false)
const members = ref([])
// 当前用户在该空间的角色：owner/admin/member
const myRole = ref('member')
// 后端 403 时标记为无管理权限，避免误显示为空列表
const forbidden = ref(false)

const isAdmin = computed(() => !forbidden.value && ['owner', 'admin'].includes(myRole.value))

// 空间套餐与个人会员等级是两套体系，分别用中文展示避免混淆
const WORKSPACE_PLAN_NAMES = {
  free: '免费版',
  pro: '专业版',
  team: '团队版',
  enterprise: '企业版'
}
const workspacePlanName = computed(() => {
  const plan = workspace.value?.plan
  return WORKSPACE_PLAN_NAMES[plan] || plan || '-'
})
const membershipLevel = computed(() => authStore.userInfo?.membershipLevel || 1)
const membershipLevelText = computed(() => membershipLevelName(membershipLevel.value))

const addForm = reactive({ userId: '', role: 'member' })
const addVisible = ref(false)
const adding = ref(false)
const userOptions = ref([])
const searching = ref(false)

// 席位是否已满（停用成员不占席位）
const seatFull = computed(() => {
  if (!workspace.value) return false
  const limit = workspace.value.seatLimit || 1
  const activeCount = members.value.filter((m) => m.status === undefined || m.status === 1).length
  return activeCount >= limit
})

function userLabel(user) {
  const name = user.nickname || user.username || `用户${user.userId}`
  const account = user.email || user.username
  return account && account !== name ? `${name}（${account}）` : name
}

// 远程搜索邮箱/昵称/用户名
async function remoteSearchUsers(keyword) {
  if (!workspace.value) return
  const kw = (keyword || '').trim()
  if (!kw) {
    userOptions.value = []
    return
  }
  searching.value = true
  try {
    userOptions.value = (await searchWorkspaceUsers(workspace.value.id, kw)) || []
  } catch (e) {
    userOptions.value = []
  } finally {
    searching.value = false
  }
}

function goSeatPurchase() {
  // 携带当前套餐、席位与空间ID，订阅页据此预选
  router.push({
    path: '/billing/subscription',
    query: {
      planType: workspace.value?.plan || 'pro',
      seats: workspace.value?.seatLimit || 1,
      workspaceId: workspace.value?.id
    }
  })
}

const roleOptions = [
  { value: 'admin', label: '管理员' },
  { value: 'member', label: '成员' }
]

function roleLabel(role) {
  if (role === 'owner') return '所有者'
  if (role === 'admin') return '管理员'
  return '成员'
}

async function loadWorkspace() {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {
      /* ignore */
    }
  }
  await workspaceStore.load(true)
  // 优先使用本地选择的空间；没有则回退默认空间（后端不存在会自动创建）
  if (!workspaceStore.current) {
    try {
      const def = await getDefaultWorkspace()
      if (def && def.id != null) {
        workspaceStore.list = [def]
        workspaceStore.setCurrent(def.id)
      }
    } catch (e) {
      /* ignore */
    }
  }
  workspace.value = workspaceStore.current
  await loadMembers()
}

// 顶部空间下拉切换后重新加载成员
async function handleWorkspaceChange(id) {
  workspaceStore.switch(id)
  workspace.value = workspaceStore.current
  await loadMembers()
}

async function loadMembers() {
  if (!workspace.value) return
  loading.value = true
  try {
    members.value = (await listWorkspaceMembers(workspace.value.id)) || []
    forbidden.value = false
    const me = members.value.find((m) => String(m.userId) === String(authStore.userInfo?.id))
    // 列表可访问但无本人成员记录时视为空间所有者
    myRole.value = me ? me.role : 'owner'
  } catch (e) {
    members.value = []
    forbidden.value = e?.response?.status === 403
    myRole.value = 'member'
  } finally {
    loading.value = false
  }
}

function openAdd() {
  if (!isAdmin.value) return
  if (seatFull.value) {
    ElMessage.warning('席位已满，请先增购席位')
    return
  }
  addForm.userId = ''
  addForm.role = 'member'
  userOptions.value = []
  addVisible.value = true
}

async function handleAdd() {
  if (!addForm.userId) {
    ElMessage.warning('请选择要邀请的用户')
    return
  }
  adding.value = true
  try {
    await addWorkspaceMember(workspace.value.id, {
      userId: Number(addForm.userId),
      role: addForm.role
    })
    ElMessage.success('成员已添加')
    addVisible.value = false
    loadMembers()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '添加失败')
    }
  } finally {
    adding.value = false
  }
}

async function handleRoleChange(row, role) {
  if (!isAdmin.value) return
  try {
    await updateWorkspaceMemberRole(workspace.value.id, row.id, role)
    ElMessage.success('角色已更新')
    loadMembers()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '更新失败')
    }
  }
}

async function handleRemove(row) {
  if (!isAdmin.value) return
  try {
    await ElMessageBox.confirm(`确认移除成员「${row.nickname || row.username || row.userId}」？`, '移除成员', {
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    await removeWorkspaceMember(workspace.value.id, row.id)
    ElMessage.success('已移除')
    loadMembers()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '移除失败')
    }
  }
}

onMounted(loadWorkspace)
</script>

<template>
  <div class="members-page">
    <div class="page-head">
      <div>
        <h2 class="page-title">工作空间成员</h2>
        <p class="page-sub" v-if="workspace">
          {{ workspace.name }} · 空间套餐 {{ workspacePlanName }}（席位上限
          {{ workspace.seatLimit }}）
          <span v-if="membershipLevel > 1"> · 我的会员等级 {{ membershipLevelText }}</span>
        </p>
      </div>
      <div class="page-actions">
        <el-select
          v-if="workspaceStore.list.length"
          :model-value="workspaceStore.currentId"
          class="workspace-switch"
          size="small"
          placeholder="切换空间"
          @change="handleWorkspaceChange"
        >
          <el-option v-for="w in workspaceStore.list" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
        <el-tag v-if="seatFull && isAdmin" type="warning" size="small">席位已满</el-tag>
        <el-button v-if="seatFull && isAdmin" @click="goSeatPurchase">增购席位</el-button>
        <el-button v-if="isAdmin" type="primary" @click="openAdd">添加成员</el-button>
      </div>
    </div>

    <el-alert
      v-if="forbidden"
      class="role-alert"
      type="warning"
      show-icon
      :closable="false"
      title="仅管理员可管理成员"
      description="当前账号为普通成员，可查看成员列表但无法添加、移除成员或增购席位。"
    />

    <el-card shadow="never">
      <el-table
        v-loading="loading"
        :data="members"
        size="small"
        :empty-text="forbidden ? '仅管理员可管理成员' : '暂无成员'"
      >
        <el-table-column prop="userId" label="用户ID" width="100" />
        <el-table-column prop="username" label="用户名" min-width="140" />
        <el-table-column prop="nickname" label="昵称" min-width="140" />
        <el-table-column label="角色" width="180">
          <template #default="{ row }">
            <el-tag v-if="row.role === 'owner'" type="warning" size="small">所有者</el-tag>
            <el-select
              v-else-if="isAdmin"
              :model-value="row.role"
              size="small"
              style="width: 120px"
              @change="(val) => handleRoleChange(row, val)"
            >
              <el-option v-for="o in roleOptions" :key="o.value" :value="o.value" :label="o.label" />
            </el-select>
            <el-tag v-else :type="row.role === 'admin' ? 'warning' : 'info'" size="small">
              {{ roleLabel(row.role) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button
              v-if="isAdmin && row.role !== 'owner'"
              link
              type="danger"
              size="small"
              @click="handleRemove(row)"
            >
              移除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="addVisible" title="添加成员" width="min(420px, 94vw)">
      <el-form label-position="top">
        <el-form-item label="邀请用户">
          <el-select
            v-model="addForm.userId"
            filterable
            remote
            reserve-keyword
            clearable
            :remote-method="remoteSearchUsers"
            :loading="searching"
            placeholder="输入邮箱、昵称或用户名搜索"
            style="width: 100%"
            no-data-text="未找到匹配用户，请确认邮箱已注册"
          >
            <el-option
              v-for="user in userOptions"
              :key="user.userId"
              :label="userLabel(user)"
              :value="user.userId"
            />
          </el-select>
          <div class="field-tip">支持邮箱 / 昵称 / 用户名搜索，已是成员的用户不会重复出现</div>
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="addForm.role" style="width: 100%">
            <el-option v-for="o in roleOptions" :key="o.value" :value="o.value" :label="o.label" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="adding" @click="handleAdd">确认添加</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.members-page {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .members-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .members-page {
    padding: 20px 16px 48px;
  }
}
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}
.page-title {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 600;
}
.page-sub {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-secondary, #909399);
}
.page-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.workspace-switch {
  width: 180px;
}
.field-tip {
  margin-top: 6px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #909399);
}
.role-alert {
  margin-bottom: 12px;
}
</style>
