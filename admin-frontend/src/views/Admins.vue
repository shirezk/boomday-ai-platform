<script setup>
import { computed, onMounted, reactive, ref, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  pageAdmins,
  createAdmin,
  updateAdmin,
  deleteAdmin,
  updateAdminStatus,
  getAdminRoles,
  assignAdminRoles
} from '../api/admin'
import { getRoles } from '../api/role'
import PaginationBar from '../components/PaginationBar.vue'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  keyword: ''
})

const dataLoaded = ref(false)

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  username: '',
  password: '',
  nickname: '',
  status: 1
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
      status: [{ required: true, message: '请选择状态', trigger: 'change' }]
    }
  }
  return {
    nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
    status: [{ required: true, message: '请选择状态', trigger: 'change' }]
  }
})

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
    const res = await pageAdmins({
      current: query.current,
      size: query.size,
      keyword: query.keyword
    })
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
    nextTick(() => {
      dataLoaded.value = true
    })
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
    status: 1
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
    status: row.status
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogMode.value === 'create') {
        await createAdmin({
          username: form.username,
          password: form.password,
          nickname: form.nickname,
          status: form.status
        })
        ElMessage.success('新增管理员成功')
      } else {
        const payload = { nickname: form.nickname, status: form.status }
        if (form.password) payload.password = form.password
        await updateAdmin(form.id, payload)
        ElMessage.success('更新管理员成功')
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
    await updateAdminStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    const item = list.value.find((r) => r.id === row.id)
    if (item) item.status = newVal ? 1 : 0
  } catch (e) {
    // ignore
  }
}

async function onDelete(row) {
  try {
    await deleteAdmin(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // ignore
  }
}

const roleDialogVisible = ref(false)
const roleLoading = ref(false)
const roleSaving = ref(false)
const allRoles = ref([])
const selectedRoleIds = ref([])
const currentAdminId = ref(null)
const currentAdminName = ref('')

async function openRoles(row) {
  currentAdminId.value = row.id
  currentAdminName.value = row.nickname || row.username
  roleDialogVisible.value = true
  roleLoading.value = true
  selectedRoleIds.value = []
  allRoles.value = []
  try {
    const [allRes, adminRes] = await Promise.all([getRoles(), getAdminRoles(row.id)])
    allRoles.value = (allRes.data || []).map((r) => ({ ...r, id: Number(r.id) }))
    const data = adminRes.data || []
    selectedRoleIds.value = data.map((item) =>
      typeof item === 'object' ? Number(item.id) : Number(item)
    )
  } catch (e) {
    // ignore
  } finally {
    roleLoading.value = false
  }
}

async function submitRoles() {
  roleSaving.value = true
  try {
    const ids = selectedRoleIds.value.filter((id) => id != null).map((id) => Number(id))
    await assignAdminRoles(currentAdminId.value, ids)
    ElMessage.success('角色保存成功')
    roleDialogVisible.value = false
    loadData()
  } catch (e) {
    // ignore
  } finally {
    roleSaving.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <div class="admins-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Admin Management</span>
        <h1 class="std-page-title">管理员管理</h1>
        <p class="std-page-lede">管理后台操作员账号与权限</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增管理员</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-input
            v-model="query.keyword"
            placeholder="搜索用户名/昵称"
            clearable
            style="max-width: 320px; flex: 1"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </div>
        <div class="std-filter-bar-actions">
          <span class="std-meta-item"
            >共 <b>{{ total }}</b> 条记录</span
          >
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">管理员列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="list" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="username" label="用户名" min-width="140" />
          <el-table-column prop="nickname" label="昵称" min-width="140" />
          <el-table-column label="角色" min-width="200">
            <template #default="{ row }">
              <template v-if="row.roles && row.roles.length">
                <el-tag
                  v-for="r in row.roles"
                  :key="r.id"
                  type="primary"
                  size="small"
                  effect="light"
                  class="role-tag"
                >
                  {{ r.name }}
                </el-tag>
              </template>
              <span v-else class="empty-text">-</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="120" align="center">
            <template #default="{ row }">
              <el-switch
                v-model="row.status"
                :active-value="1"
                :inactive-value="0"
                :disabled="!dataLoaded"
                @change="onStatusChange(row, row.status === 1)"
              />
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="180">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="280" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button
                  v-permission="'admin:admins:role'"
                  size="small"
                  type="primary"
                  link
                  @click="openRoles(row)"
                  >分配角色</el-button
                >
                <el-button
                  v-permission="'admin:admins:edit'"
                  size="small"
                  type="primary"
                  link
                  @click="openEdit(row)"
                  >编辑</el-button
                >
                <el-popconfirm title="确定删除该管理员吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button v-permission="'admin:admins:delete'" size="small" type="danger" link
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
      :title="dialogMode === 'create' ? '新增管理员' : '编辑管理员'"
      width="480px"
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
        <el-form-item label="状态" prop="status">
          <el-select v-model="form.status" style="width: 100%">
            <el-option :value="1" label="启用" />
            <el-option :value="0" label="禁用" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="roleDialogVisible"
      :title="`分配角色 - ${currentAdminName}`"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <div v-loading="roleLoading">
        <div class="std-summary-box">
          已分配 <b>{{ selectedRoleIds.length }}</b> / 共 {{ allRoles.length }} 个角色
        </div>
        <el-checkbox-group v-model="selectedRoleIds" class="role-group">
          <div
            v-for="r in allRoles"
            :key="r.id"
            class="role-item"
            :class="{ assigned: selectedRoleIds.includes(r.id) }"
          >
            <el-checkbox :value="r.id">
              <span class="role-name">{{ r.name }}</span>
              <span class="role-code">{{ r.code }}</span>
            </el-checkbox>
          </div>
        </el-checkbox-group>
        <el-empty v-if="!roleLoading && allRoles.length === 0" description="暂无角色数据" />
      </div>
      <template #footer>
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleSaving" @click="submitRoles">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.id-text {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-variant-numeric: tabular-nums;
}

.role-tag {
  margin-right: 6px;
  margin-bottom: 4px;
}

.empty-text {
  color: var(--ds-text-tertiary);
}

.role-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.role-item {
  padding: 12px 16px;
  border: 1px solid var(--ds-border-light);
  background: #fff;
  border-radius: 6px;
  transition: all 0.2s ease;
}

.role-item:hover {
  border-color: var(--ds-border);
  background: var(--ds-bg);
}

.role-item.assigned {
  border-color: var(--ds-primary);
  background: rgba(230, 0, 35, 0.05);
  border-left: 3px solid var(--ds-primary);
}

.role-item :deep(.el-checkbox) {
  width: 100%;
  height: auto;
}

.role-name {
  font-weight: 600;
  color: var(--ds-text);
  font-size: 14px;
}

.role-code {
  display: block;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-mono);
  margin-top: 2px;
}
</style>
