<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Download, Plus } from '@element-plus/icons-vue'
import PaginationBar from '../components/PaginationBar.vue'
import {
  listUserSidePermissions,
  getUserPermissions,
  grantUserPermissions,
  pagePermissions,
  createPermission,
  updatePermission,
  deletePermission
} from '../api/permission'

const route = useRoute()
const router = useRouter()

const userId = computed(() => route.query.userId)
const username = computed(() => route.query.username || '当前用户')

const loading = ref(false)
const saving = ref(false)
const allPermissions = ref([])
const selectedCodes = ref([])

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
      allPermissions.value.length > 0 && selectedCodes.value.length === allPermissions.value.length
    )
  },
  set(val) {
    selectedCodes.value = val ? allPermissions.value.map((p) => p.code) : []
  }
})

const indeterminate = computed(
  () => selectedCodes.value.length > 0 && selectedCodes.value.length < allPermissions.value.length
)

function isPlatformAllChecked(items) {
  return items.every((p) => selectedCodes.value.includes(p.code))
}

function togglePlatform(items, val) {
  const codes = items.map((p) => p.code)
  if (val) {
    const set = new Set(selectedCodes.value)
    codes.forEach((c) => set.add(c))
    selectedCodes.value = Array.from(set)
  } else {
    selectedCodes.value = selectedCodes.value.filter((c) => !codes.includes(c))
  }
}

async function loadAll() {
  loading.value = true
  try {
    // 该页面用于配置 C 端用户功能权限，必须使用用户端平台权限
    const res = await listUserSidePermissions()
    allPermissions.value = res.data || []
  } finally {
    loading.value = false
  }
}

async function loadUserPermissions() {
  const res = await getUserPermissions(userId.value)
  selectedCodes.value = (res.data || []).map((p) => p.code)
}

async function onSave() {
  saving.value = true
  try {
    await grantUserPermissions(userId.value, selectedCodes.value)
    ElMessage.success('权限保存成功')
  } catch (e) {
    // ignore
  } finally {
    saving.value = false
  }
}

function goBack() {
  router.push('/users')
}

/* ============================================================
 * 权限点字典：搜索、分页与增删改
 * ========================================================== */
const platformOptions = ['用户端', '管理后台']
const dictLoading = ref(false)
const dictList = ref([])
const dictTotal = ref(0)
const dictQuery = reactive({ current: 1, size: 10, platform: '', keyword: '' })

async function loadDictionary() {
  dictLoading.value = true
  try {
    const params = { current: dictQuery.current, size: dictQuery.size }
    if (dictQuery.platform) params.platform = dictQuery.platform
    if (dictQuery.keyword) params.keyword = dictQuery.keyword
    const res = await pagePermissions(params)
    const page = res.data || {}
    dictList.value = page.records || []
    dictTotal.value = Number(page.total) || 0
  } catch (e) {
    dictList.value = []
    dictTotal.value = 0
  } finally {
    dictLoading.value = false
  }
}

function onDictSearch() {
  dictQuery.current = 1
  loadDictionary()
}

function onDictReset() {
  dictQuery.platform = ''
  dictQuery.keyword = ''
  dictQuery.current = 1
  loadDictionary()
}

const permDialogVisible = ref(false)
const permDialogMode = ref('create')
const permSaving = ref(false)
const permFormRef = ref()
const permForm = reactive({
  id: null,
  code: '',
  name: '',
  platform: '用户端',
  description: ''
})
const permRules = {
  code: [{ required: true, message: '请输入权限编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入权限名称', trigger: 'blur' }],
  platform: [{ required: true, message: '请选择所属平台', trigger: 'change' }]
}

function openCreatePermission() {
  permDialogMode.value = 'create'
  Object.assign(permForm, { id: null, code: '', name: '', platform: '用户端', description: '' })
  permDialogVisible.value = true
}

function openEditPermission(row) {
  permDialogMode.value = 'edit'
  Object.assign(permForm, {
    id: row.id,
    code: row.code,
    name: row.name,
    platform: row.platform || '用户端',
    description: row.description || ''
  })
  permDialogVisible.value = true
}

function submitPermission() {
  permFormRef.value.validate(async (valid) => {
    if (!valid) return
    permSaving.value = true
    try {
      const payload = {
        code: permForm.code,
        name: permForm.name,
        platform: permForm.platform,
        description: permForm.description
      }
      if (permDialogMode.value === 'create') {
        await createPermission(payload)
        ElMessage.success('权限点已新增')
      } else {
        await updatePermission(permForm.id, payload)
        ElMessage.success('权限点已更新')
      }
      permDialogVisible.value = false
      loadDictionary()
    } catch (e) {
      // 拦截器已提示
    } finally {
      permSaving.value = false
    }
  })
}

async function removePermission(row) {
  try {
    await ElMessageBox.confirm(`确认删除权限点「${row.name}」？`, '删除权限点', {
      type: 'warning'
    })
    await deletePermission(row.id)
    ElMessage.success('权限点已删除')
    loadDictionary()
  } catch (e) {
    // 取消或失败
  }
}

onMounted(async () => {
  if (userId.value) {
    await loadAll()
    await loadUserPermissions()
  } else {
    await loadDictionary()
  }
})
</script>

<template>
  <div class="permissions-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Permission Management</span>
        <h1 class="std-page-title">权限管理</h1>
        <p class="std-page-lede">
          <template v-if="userId"
            >为用户 <strong>{{ username }}</strong> 配置系统功能权限点</template
          >
          <template v-else>管理系统功能权限点 — 构建细粒度访问控制体系</template>
        </p>
      </div>
      <div class="std-page-head-right">
        <el-button v-if="userId" type="primary" :loading="saving" @click="onSave">
          <el-icon><Download /></el-icon>
          <span>保存配置</span>
        </el-button>
        <el-button v-else type="primary" @click="openCreatePermission">
          <el-icon><Plus /></el-icon>
          <span>新增权限点</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <template v-if="userId">
        <div class="std-filter-bar">
          <div class="std-filter-bar-fields">
            <el-button type="text" @click="goBack">
              <el-icon><ArrowLeft /></el-icon>
              <span>返回</span>
            </el-button>
            <span class="std-tag"
              >当前用户：<strong>{{ username }}</strong></span
            >
          </div>
          <div class="std-filter-bar-actions">
            <span class="std-meta-item"
              >已选 <b>{{ selectedCodes.length }}</b> / {{ allPermissions.length }} 项</span
            >
          </div>
        </div>

        <div v-loading="loading" class="std-section">
          <div class="std-section-head">
            <h3 class="std-section-title">权限配置</h3>
            <el-checkbox v-model="isAllChecked" :indeterminate="indeterminate"
              >全选所有权限</el-checkbox
            >
          </div>

          <div class="perm-groups">
            <div v-for="group in groupedPermissions" :key="group.platform" class="perm-group">
              <div class="perm-group-header">
                <div class="group-title-wrap">
                  <el-checkbox
                    :model-value="isPlatformAllChecked(group.items)"
                    @change="(val) => togglePlatform(group.items, val)"
                  >
                    <span class="group-title-text">{{ group.platform }}</span>
                  </el-checkbox>
                </div>
                <span class="group-count">{{ group.items.length }} 项权限</span>
              </div>
              <div class="perm-group-body">
                <el-checkbox-group v-model="selectedCodes" class="perm-group-items">
                  <div class="perm-grid">
                    <div v-for="item in group.items" :key="item.code" class="perm-card">
                      <el-checkbox :value="item.code" class="perm-checkbox">
                        <div class="perm-info">
                          <span class="perm-name">{{ item.name }}</span>
                          <span class="perm-code">{{ item.code }}</span>
                          <span v-if="item.description" class="perm-desc">{{
                            item.description
                          }}</span>
                        </div>
                      </el-checkbox>
                    </div>
                  </div>
                </el-checkbox-group>
              </div>
            </div>
          </div>

          <el-empty v-if="!loading && allPermissions.length === 0" description="暂无权限数据" />
        </div>
      </template>

      <template v-else>
        <div class="std-filter-bar">
          <div class="std-filter-bar-fields">
            <span class="std-filter-label">筛选</span>
            <el-input
              v-model="dictQuery.keyword"
              placeholder="编码 / 名称 / 描述"
              clearable
              style="width: 220px"
              @keyup.enter="onDictSearch"
            />
            <el-select v-model="dictQuery.platform" placeholder="所属平台" clearable style="width: 160px">
              <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
            </el-select>
            <el-button type="primary" @click="onDictSearch">查询</el-button>
            <el-button @click="onDictReset">重置</el-button>
          </div>
          <div class="std-filter-bar-actions">
            <span class="std-meta-item">共 <b>{{ dictTotal }}</b> 个权限点</span>
          </div>
        </div>

        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">权限列表</h3>
              <span class="std-table-count">共 {{ dictTotal }} 条</span>
            </div>
          </div>

          <el-table v-loading="dictLoading" :data="dictList" style="width: 100%">
            <el-table-column prop="id" label="ID" min-width="100" align="center">
              <template #default="{ row }">
                <span class="id-text">{{ row.id }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="code" label="权限编码" min-width="200">
              <template #default="{ row }">
                <span class="code-text">{{ row.code }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="name" label="权限名称" min-width="160">
              <template #default="{ row }">
                <span class="name-text">{{ row.name }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="description" label="描述" min-width="240">
              <template #default="{ row }">
                <span class="desc-text">{{ row.description || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="platform" label="平台" width="120" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ row.platform || '通用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right" align="center">
              <template #default="{ row }">
                <div class="std-actions">
                  <el-button size="small" link type="primary" @click="openEditPermission(row)"
                    >编辑</el-button
                  >
                  <el-button size="small" link type="danger" @click="removePermission(row)"
                    >删除</el-button
                  >
                </div>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="!dictLoading && dictList.length === 0" class="std-empty">
            <el-empty description="暂无权限数据" />
          </div>
          <div v-if="dictTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="dictQuery.current"
              v-model:size="dictQuery.size"
              :total="dictTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadDictionary"
            />
          </div>
        </div>
      </template>
    </div>

    <el-dialog
      v-model="permDialogVisible"
      :title="permDialogMode === 'create' ? '新增权限点' : '编辑权限点'"
      width="520px"
    >
      <el-form ref="permFormRef" :model="permForm" :rules="permRules" label-width="90px">
        <el-form-item label="权限编码" prop="code">
          <el-input v-model="permForm.code" placeholder="例如 xhs_text" />
        </el-form-item>
        <el-form-item label="权限名称" prop="name">
          <el-input v-model="permForm.name" placeholder="例如 小红书图文" />
        </el-form-item>
        <el-form-item label="所属平台" prop="platform">
          <el-select v-model="permForm.platform" placeholder="请选择平台" style="width: 100%">
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="permForm.description"
            type="textarea"
            :rows="2"
            placeholder="权限说明"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="permDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="permSaving" @click="submitPermission">确定</el-button>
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

.perm-groups {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.perm-group {
  background: #fff;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  overflow: hidden;
}

.perm-group-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 20px;
  border-bottom: 1px solid var(--ds-border-light);
  background: var(--ds-bg);
}

.group-title-wrap {
  display: flex;
  align-items: center;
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

.perm-group-body {
  padding: 20px;
}

.perm-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px;
}

.perm-card {
  padding: 12px 14px;
  border: 1px solid var(--ds-border-light);
  background: var(--ds-bg);
  border-radius: 6px;
  transition: all 0.2s ease;
}

.perm-card:hover {
  border-color: var(--ds-border);
}

.perm-card:deep(.el-checkbox__input.is-checked) + & {
  border-color: var(--ds-primary);
  background: rgba(230, 0, 35, 0.03);
}

.perm-checkbox {
  display: flex;
  align-items: flex-start;
  width: 100%;
}

.perm-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.perm-name {
  font-weight: 500;
  color: var(--ds-text);
  font-size: 13px;
}

.perm-code {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.3px;
}

.perm-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
</style>
