<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Edit, Delete } from '@element-plus/icons-vue'
import {
  getFeaturePointsList,
  saveFeaturePoints,
  toggleFeaturePoints,
  deleteFeaturePoints
} from '../api/featurePoints'
import PaginationBar from '../components/PaginationBar.vue'

const categoryOptions = [
  { value: 'ai_create', label: 'AI创作' },
  { value: 'marketing', label: 'AI营销' },
  { value: 'voice', label: '语音服务' },
  { value: 'office', label: '办公工具' },
  { value: 'code', label: '代码助手' },
  { value: 'translate', label: '翻译' },
  { value: 'chatbot', label: '智能对话' },
  { value: 'data', label: '数据分析' },
  { value: 'document', label: '文档生成' },
  { value: 'prd', label: 'PRD生成' },
  { value: 'canvas', label: 'Canvas动画' },
  { value: 'db_design', label: '数据库设计' },
  { value: 'security', label: '安全审计' },
  { value: 'publish', label: '多平台发布' }
]

function categoryLabel(c) {
  const found = categoryOptions.find((o) => o.value === c)
  return found ? found.label : c
}

const loading = ref(false)
const list = ref([])
const filterCategory = ref('')

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  featureCode: '',
  featureName: '',
  module: 'ai_create',
  category: 'ai_create',
  pointsCost: 1,
  enabled: true,
  remark: ''
})

const rules = {
  featureCode: [{ required: true, message: '请输入功能编码', trigger: 'blur' }],
  featureName: [{ required: true, message: '请输入功能名称', trigger: 'blur' }],
  module: [{ required: true, message: '请选择模块', trigger: 'change' }],
  category: [{ required: true, message: '请选择分类', trigger: 'change' }],
  pointsCost: [{ required: true, message: '请输入消耗积分', trigger: 'blur' }]
}

function enabledBool(enabled) {
  return Number(enabled) === 1
}

async function loadData() {
  loading.value = true
  try {
    const res = await getFeaturePointsList()
    list.value = res.data || []
  } finally {
    loading.value = false
  }
}

const filteredList = computed(() => {
  if (!filterCategory.value) return list.value
  return list.value.filter((item) => (item.category || item.module) === filterCategory.value)
})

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
    featureCode: '',
    featureName: '',
    module: 'ai_create',
    category: 'ai_create',
    pointsCost: 1,
    enabled: true,
    remark: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  const cat = row.category || row.module
  Object.assign(form, {
    id: row.id,
    featureCode: row.featureCode,
    featureName: row.featureName,
    module: cat,
    category: cat,
    pointsCost: row.pointsCost,
    enabled: enabledBool(row.enabled),
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = {
        featureCode: form.featureCode,
        featureName: form.featureName,
        module: form.category,
        category: form.category,
        pointsCost: form.pointsCost,
        enabled: form.enabled ? 1 : 0,
        remark: form.remark
      }
      if (dialogMode.value === 'edit') {
        payload.id = form.id
      }
      await saveFeaturePoints(payload)
      ElMessage.success(dialogMode.value === 'create' ? '新增成功' : '更新成功')
      dialogVisible.value = false
      loadData()
    } catch (e) {
      // ignore
    } finally {
      submitLoading.value = false
    }
  })
}

async function onStatusChange(row) {
  try {
    await toggleFeaturePoints(row.id)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {
    // ignore
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm('确定删除该功能积分配置吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteFeaturePoints(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // ignore
  }
}

onMounted(loadData)
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Feature Points</span>
        <h1 class="std-page-title">功能积分配置</h1>
        <p class="std-page-lede">
          配置各功能模块的积分消耗与开关，控制用户端功能的可用性与定价策略
        </p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon style="margin-right: 6px"><Plus /></el-icon>
          新增功能
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">分类筛选</span>
          <el-select v-model="filterCategory" placeholder="全部分类" clearable style="width: 180px">
            <el-option
              v-for="o in categoryOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <span class="std-table-count">共 {{ filteredList.length }} 条配置</span>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">功能列表</h3>
          </div>
        </div>

        <el-table v-loading="loading" :data="pagedList" style="width: 100%">
          <el-table-column prop="featureCode" label="功能编码" width="200" show-overflow-tooltip />
          <el-table-column prop="featureName" label="功能名称" width="200" show-overflow-tooltip />
          <el-table-column label="分类" width="140" align="center">
            <template #default="{ row }">
              <span class="std-tag primary">{{ categoryLabel(row.category || row.module) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="消耗积分" width="120" align="center">
            <template #default="{ row }">
              <span
                style="font-weight: 600; font-family: var(--ds-font-display); font-size: 15px"
                >{{ row.pointsCost }}</span
              >
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="enabledBool(row.enabled)"
                @update:model-value="() => onStatusChange(row)"
              />
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
          <el-table-column label="操作" width="140" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <button class="std-action-btn" title="编辑" @click="openEdit(row)">
                  <el-icon><Edit /></el-icon>
                </button>
                <button class="std-action-btn danger" title="删除" @click="onDelete(row)">
                  <el-icon><Delete /></el-icon>
                </button>
              </div>
            </template>
          </el-table-column>
        </el-table>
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
      :title="dialogMode === 'create' ? '新增功能积分' : '编辑功能积分'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" class="std-form">
        <el-form-item label="功能编码" prop="featureCode">
          <el-input
            v-model="form.featureCode"
            :disabled="dialogMode === 'edit'"
            placeholder="请输入功能编码"
          />
        </el-form-item>
        <el-form-item label="功能名称" prop="featureName">
          <el-input v-model="form.featureName" placeholder="请输入功能名称" />
        </el-form-item>
        <el-form-item label="模块" prop="module">
          <el-select v-model="form.module" placeholder="请选择模块" style="width: 100%">
            <el-option
              v-for="o in categoryOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-select v-model="form.category" placeholder="请选择分类" style="width: 100%">
            <el-option
              v-for="o in categoryOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="消耗积分" prop="pointsCost">
          <el-input-number
            v-model="form.pointsCost"
            :min="0"
            controls-position="right"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped></style>
