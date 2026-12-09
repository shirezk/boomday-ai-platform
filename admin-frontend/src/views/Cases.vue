<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { pageCases, createCase, updateCase, deleteCase, toggleCaseEnabled } from '../api/case'
import PaginationBar from '../components/PaginationBar.vue'

const platformOptions = ['小红书', '抖音', 'B站', '公众号', '微博', '知乎']

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  platform: ''
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  platform: '',
  brand: '',
  title: '',
  content: '',
  tags: '',
  imageUrl: '',
  enabled: true
})

const rules = {
  platform: [{ required: true, message: '请选择平台', trigger: 'change' }],
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }]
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

function truncate(text, len = 60) {
  if (!text) return '-'
  return text.length > len ? text.slice(0, len) + '…' : text
}

function parseTags(val) {
  if (!val) return []
  if (Array.isArray(val)) return val
  return String(val)
    .split(/[,，]/)
    .map((s) => s.trim())
    .filter(Boolean)
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.platform) params.platform = query.platform
    const res = await pageCases(params)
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

function onReset() {
  query.platform = ''
  query.current = 1
  loadData()
}

function resetForm() {
  Object.assign(form, {
    id: null,
    platform: '',
    brand: '',
    title: '',
    content: '',
    tags: '',
    imageUrl: '',
    enabled: true
  })
}

function openCreate() {
  dialogMode.value = 'create'
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  resetForm()
  Object.assign(form, {
    id: row.id,
    platform: row.platform || '',
    brand: row.brand || '',
    title: row.title || '',
    content: row.content || '',
    tags: parseTags(row.tags).join(', '),
    imageUrl: row.imageUrl || '',
    enabled: row.enabled !== false
  })
  dialogVisible.value = true
}

function buildPayload() {
  return {
    platform: form.platform,
    brand: form.brand,
    title: form.title,
    content: form.content,
    tags: parseTags(form.tags).join(','),
    imageUrl: form.imageUrl,
    enabled: form.enabled
  }
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogMode.value === 'create') {
        await createCase(buildPayload())
        ElMessage.success('新增案例成功')
      } else {
        await updateCase(form.id, buildPayload())
        ElMessage.success('更新案例成功')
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

async function onToggleEnabled(row, val) {
  try {
    await toggleCaseEnabled(row.id, val)
    row.enabled = val
    ElMessage.success(val ? '已上架展示' : '已下架')
  } catch (e) {
    row.enabled = !val
  }
}

async function onDelete(row) {
  try {
    await deleteCase(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // ignore
  }
}

onMounted(loadData)
</script>

<template>
  <div class="cases-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">CASE LIBRARY</span>
        <h1 class="std-page-title">案例库</h1>
        <p class="std-page-lede">管理应用市场案例展示</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增案例</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-select
            v-model="query.platform"
            placeholder="按平台筛选"
            clearable
            style="width: 180px"
            @change="onSearch"
          >
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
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
            <h3 class="std-table-title">案例列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="platform" label="平台" width="100" />
          <el-table-column prop="brand" label="品牌" width="140" show-overflow-tooltip />
          <el-table-column prop="title" label="标题" width="180" show-overflow-tooltip />
          <el-table-column label="内容" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">{{ truncate(row.content) }}</template>
          </el-table-column>
          <el-table-column label="标签" width="180">
            <template #default="{ row }">
              <div class="std-tags">
                <span v-for="t in parseTags(row.tags)" :key="t" class="std-tag">
                  {{ t }}
                </span>
                <span v-if="parseTags(row.tags).length === 0">-</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="row.enabled !== false"
                @change="(val) => onToggleEnabled(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="140" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button
                  v-permission="'admin:cases:edit'"
                  link
                  type="primary"
                  @click="openEdit(row)"
                  >编辑</el-button
                >
                <el-popconfirm title="确定删除该案例吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button v-permission="'admin:cases:delete'" link type="danger"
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
      :title="dialogMode === 'create' ? '新增案例' : '编辑案例'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" class="std-form">
        <el-form-item label="平台" prop="platform">
          <el-select v-model="form.platform" placeholder="请选择平台" style="width: 100%">
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
        </el-form-item>
        <el-form-item label="品牌" prop="brand">
          <el-input v-model="form.brand" placeholder="请输入品牌" />
        </el-form-item>
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" placeholder="请输入标题" />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <el-input v-model="form.content" type="textarea" :rows="6" placeholder="请输入案例内容" />
        </el-form-item>
        <el-form-item label="标签" prop="tags">
          <el-input v-model="form.tags" placeholder="多个标签用逗号分隔" />
        </el-form-item>
        <el-form-item label="配图URL" prop="imageUrl">
          <el-input v-model="form.imageUrl" placeholder="请输入配图URL" />
        </el-form-item>
        <el-form-item label="是否展示" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.cases-page {
  padding: 32px 8px 80px;
}
</style>
