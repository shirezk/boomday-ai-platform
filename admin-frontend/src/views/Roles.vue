<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  getRoles,
  createRole,
  updateRole,
  deleteRole,
  getRolePermissions,
  assignRolePermissions
} from '../api/role'
import { listAllPermissions } from '../api/permission'
import PaginationBar from '../components/PaginationBar.vue'

const loading = ref(false)
const list = ref([])

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  code: '',
  name: '',
  description: ''
})
const rules = {
  code: [{ required: true, message: '请输入角色编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
}

const permDialogVisible = ref(false)
const permLoading = ref(false)
const permSaving = ref(false)
const allPermissions = ref([])
const selectedIds = ref([])
const currentRoleId = ref(null)
const currentRoleName = ref('')

const groupedPermissions = computed(() => {
  const map = new Map()
  for (const p of allPermissions.value) {
    const key = p.platform || '通用'
    if (!map.has(key)) map.set(key, [])
    map.get(key).push(p)
  }
  return Array.from(map, ([platform, items]) => ({ platform, items }))
})

const isAllChecked = computed({
  get() {
    return (
      allPermissions.value.length > 0 && selectedIds.value.length === allPermissions.value.length
    )
  },
  set(val) {
    selectedIds.value = val ? allPermissions.value.map((p) => p.id) : []
  }
})

const indeterminate = computed(
  () => selectedIds.value.length > 0 && selectedIds.value.length < allPermissions.value.length
)

function isPlatformAllChecked(items) {
  return items.every((p) => selectedIds.value.includes(p.id))
}

function togglePlatform(items, val) {
  const ids = items.map((p) => p.id)
  if (val) {
    const set = new Set(selectedIds.value)
    ids.forEach((id) => set.add(id))
    selectedIds.value = Array.from(set)
  } else {
    selectedIds.value = selectedIds.value.filter((id) => !ids.includes(id))
  }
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
    const res = await getRoles()
    list.value = res.data || []
  } finally {
    loading.value = false
  }
}

const isTestRole = (r) => {
  const name = (r && r.name ? r.name : '').toLowerCase()
  const code = (r && r.code ? r.code : '').toLowerCase()
  return name.includes('测试') || name.includes('test') || code.includes('test')
}

const filteredList = computed(() => list.value.filter((r) => !isTestRole(r)))

const page = reactive({ current: 1, size: 10 })
const pagedList = computed(() => {
  const all = filteredList.value
  const totalPages = Math.max(1, Math.ceil(all.length / page.size))
  const cur = Math.min(page.current, totalPages)
  const start = (cur - 1) * page.size
  return all.slice(start, start + page.size)
})

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    code: '',
    name: '',
    description: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    description: row.description || ''
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = {
        code: form.code,
        name: form.name,
        description: form.description
      }
      if (dialogMode.value === 'create') {
        await createRole(payload)
        ElMessage.success('新增角色成功')
      } else {
        await updateRole(form.id, payload)
        ElMessage.success('更新角色成功')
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

async function onDelete(row) {
  try {
    await deleteRole(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // ignore
  }
}

async function openPermissions(row) {
  currentRoleId.value = row.id
  currentRoleName.value = row.name
  permDialogVisible.value = true
  permLoading.value = true
  selectedIds.value = []
  allPermissions.value = []
  try {
    const [allRes, roleRes] = await Promise.all([listAllPermissions(), getRolePermissions(row.id)])
    allPermissions.value = (allRes.data || []).map((p) => ({ ...p, id: Number(p.id) }))
    selectedIds.value = (roleRes.data || []).map((id) => Number(id))
  } catch (e) {
    // ignore
  } finally {
    permLoading.value = false
  }
}

async function submitPermissions() {
  permSaving.value = true
  try {
    const ids = selectedIds.value.filter((id) => id != null).map((id) => Number(id))
    await assignRolePermissions(currentRoleId.value, ids)
    ElMessage.success('权限保存成功')
    permDialogVisible.value = false
    loadData()
  } catch (e) {
    // ignore
  } finally {
    permSaving.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <div class="roles-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Role Management</span>
        <h1 class="std-page-title">角色管理</h1>
        <p class="std-page-lede">配置用户角色与对应权限 — 定义系统访问控制的边界</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增角色</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-meta-item"
            >共 <b>{{ filteredList.length }}</b> 个角色</span
          >
          <span class="std-meta-item" style="color: var(--ds-text-tertiary)">隐藏测试角色</span>
        </div>
        <div class="std-filter-bar-actions"></div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">角色列表</h3>
            <span class="std-table-count">共 {{ filteredList.length }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="pagedList" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="code" label="编码" min-width="160">
            <template #default="{ row }">
              <span class="code-text">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" min-width="140">
            <template #default="{ row }">
              <span class="name-text">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="description" label="描述" min-width="220">
            <template #default="{ row }">
              <span class="desc-text">{{ row.description || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="权限数量" width="120" align="center">
            <template #default="{ row }">
              <span class="perm-count">{{
                row.permissionCount != null ? row.permissionCount : 0
              }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="180">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="280" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button
                  v-permission="'admin:roles:perm'"
                  size="small"
                  type="primary"
                  link
                  @click="openPermissions(row)"
                  >分配权限</el-button
                >
                <el-button
                  v-permission="'admin:roles:edit'"
                  size="small"
                  type="primary"
                  link
                  @click="openEdit(row)"
                  >编辑</el-button
                >
                <el-popconfirm title="确定删除该角色吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button v-permission="'admin:roles:delete'" size="small" type="danger" link
                      >删除</el-button
                    >
                  </template>
                </el-popconfirm>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="!loading && filteredList.length === 0" class="std-empty">
          <el-empty description="暂无角色，点击右上角按钮创建" />
        </div>

        <div class="std-table-foot">
          <PaginationBar
            v-model:current="page.current"
            v-model:size="page.size"
            :total="filteredList.length"
            :page-sizes="[10, 20, 50]"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增角色' : '编辑角色'"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="编码" prop="code">
          <el-input v-model="form.code" placeholder="请输入角色编码" />
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入描述" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="permDialogVisible"
      :title="`分配权限 — ${currentRoleName}`"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <div v-loading="permLoading" class="perm-dialog-body">
        <div class="std-summary-box">
          <span>全选</span>
          <el-checkbox
            v-model="isAllChecked"
            :indeterminate="indeterminate"
            style="margin-left: 12px"
          />
          <span class="float-right"
            ><em>{{ selectedIds.length }} / {{ allPermissions.length }}</em></span
          >
        </div>

        <div v-for="group in groupedPermissions" :key="group.platform" class="perm-group">
          <div class="perm-group-header">
            <el-checkbox
              :model-value="isPlatformAllChecked(group.items)"
              @change="(val) => togglePlatform(group.items, val)"
            >
              <span class="group-title-text">{{ group.platform }}</span>
            </el-checkbox>
            <span class="group-count">{{ group.items.length }} 项</span>
          </div>
          <div class="perm-group-items">
            <el-checkbox-group v-model="selectedIds">
              <div class="perm-grid">
                <el-checkbox
                  v-for="item in group.items"
                  :key="item.id"
                  :value="item.id"
                  class="perm-item-checkbox"
                >
                  <span class="perm-item-name">{{ item.name }}</span>
                  <span class="perm-item-code">{{ item.code }}</span>
                </el-checkbox>
              </div>
            </el-checkbox-group>
          </div>
        </div>

        <el-empty v-if="!permLoading && allPermissions.length === 0" description="暂无权限数据" />
      </div>
      <template #footer>
        <el-button @click="permDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="permSaving" @click="submitPermissions">保存</el-button>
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

.code-text {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  color: var(--ds-text);
  letter-spacing: 0.3px;
}

.name-text {
  font-weight: 600;
  color: var(--ds-text);
  font-size: 14px;
}

.desc-text {
  color: var(--ds-text-tertiary);
  font-size: 13px;
  line-height: 1.5;
}

.perm-count {
  font-family: var(--ds-font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
  font-variant-numeric: tabular-nums;
}

.perm-dialog-body {
  max-height: 60vh;
  overflow-y: auto;
}

.float-right {
  float: right;
}

.perm-group {
  margin-bottom: 24px;
}

.perm-group-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border-light);
}

.group-title-text {
  font-weight: 600;
  color: var(--ds-text);
  font-size: 14px;
}

.group-count {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.perm-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px 20px;
  padding-left: 8px;
}

.perm-item-checkbox {
  margin: 0;
  display: flex;
  align-items: flex-start;
}

.perm-item-name {
  font-weight: 500;
  color: var(--ds-text);
  font-size: 13px;
}

.perm-item-code {
  display: block;
  font-family: var(--ds-font-mono);
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}
</style>
