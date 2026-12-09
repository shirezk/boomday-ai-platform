<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  pageLlmModels,
  createLlmModel,
  updateLlmModel,
  deleteLlmModel,
  updateLlmModelStatus,
  testModelHealth,
  updateAutoFallback
} from '../api/llmModel'
import PaginationBar from '../components/PaginationBar.vue'
import {
  pageApiKeys,
  createApiKey,
  updateApiKey,
  deleteApiKey,
  updateApiKeyStatus
} from '../api/apiKey'

const providerOptions = ref([
  'deepseek',
  'deepseek_search',
  'minimax_llm',
  'xiaomi_mimo',
  'minimax_image',
  'minimax_video',
  'zhipu_embedding',
  'zhipu_search',
  'zhipu_video'
])

// 已存在的自定义服务商并入下拉，避免只能使用默认列表
function mergeProviderOption(provider) {
  if (provider && !providerOptions.value.includes(provider)) {
    providerOptions.value.push(provider)
  }
}

const modelTypeOptions = [
  { value: 'text', label: '文本对话' },
  { value: 'tts', label: '文字转语音' },
  { value: 'asr', label: '语音转文字' },
  { value: 'voice_clone', label: '声音克隆' },
  { value: 'voice_design', label: '音色设计' },
  { value: 'image', label: '图片生成' },
  { value: 'video', label: '视频生成' },
  { value: 'embedding', label: '向量嵌入' },
  { value: 'multimodal', label: '多模态' }
]

const MODEL_CATEGORIES = [
  { key: 'language', label: '语言模型', types: ['text'] },
  { key: 'voice', label: '语音模型', types: ['tts', 'asr', 'voice_clone', 'voice_design'] },
  { key: 'image', label: '图片模型', types: ['image'] },
  { key: 'video', label: '视频模型', types: ['video'] },
  { key: 'embedding', label: '向量模型', types: ['embedding'] },
  { key: 'multimodal', label: '多模态模型', types: ['multimodal'] }
]

function getCategoryByType(type) {
  return MODEL_CATEGORIES.find((c) => c.types.includes(type))
}

function categoryLabel(type) {
  const cat = getCategoryByType(type)
  return cat ? cat.label : '其他'
}

function modelTypeLabel(t) {
  const found = modelTypeOptions.find((o) => o.value === t)
  return found ? found.label : t
}

function modelTypeTagType(t) {
  const map = {
    text: '',
    tts: 'success',
    asr: 'warning',
    voice_clone: 'info',
    voice_design: 'info',
    image: 'danger',
    video: 'danger',
    embedding: 'success',
    multimodal: 'warning'
  }
  return map[t] || ''
}

const loading = ref(false)
const list = ref([])
const total = ref(0)
const FETCH_SIZE = 2000
const activeCategory = ref('')
const query = reactive({
  current: 1,
  size: 10,
  modelType: ''
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  code: '',
  name: '',
  provider: '',
  vendorName: '',
  modelName: '',
  modelType: 'text',
  endpoint: '',
  pointsCost: 1,
  fallbackModelId: 0,
  priceConfig: '',
  videoDuration: null,
  videoAspectRatio: '',
  videoI2vSupported: 1,
  videoLastFrameSupported: 0,
  videoMaxShots: null,
  videoCapabilitiesJson: '',
  pricePerSecond: null,
  videoQualityDefault: 'speed',
  videoQualityOptions: 'speed,quality',
  videoFpsDefault: 30,
  videoFpsOptions: '30,60',
  videoSizeDefault: '1920x1080',
  videoSizeOptions: '1280x720,720x1280,1024x1024,1920x1080,1080x1920,2048x1080,3840x2160',
  videoAudioDefault: 0,
  videoAudioSupported: 1,
  sort: 0,
  enabled: true,
  remark: ''
})

const rules = {
  code: [{ required: true, message: '请输入编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  provider: [{ required: true, message: '请选择提供商', trigger: 'change' }],
  modelName: [{ required: true, message: '请输入实际模型名', trigger: 'blur' }],
  pointsCost: [{ required: true, message: '请输入积分消耗', trigger: 'blur' }]
}

function enabledBool(enabled) {
  return Number(enabled) === 1
}

async function loadData() {
  loading.value = true
  try {
    const res = await pageLlmModels({ current: 1, size: FETCH_SIZE })
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
    list.value.forEach((item) => mergeProviderOption(item.provider))
  } finally {
    loading.value = false
  }
}

const filteredList = computed(() => {
  let result = list.value
  if (activeCategory.value) {
    const cat = MODEL_CATEGORIES.find((c) => c.key === activeCategory.value)
    if (cat) {
      result = result.filter((item) => cat.types.includes(item.modelType))
    }
  }
  if (query.modelType) {
    result = result.filter((item) => item.modelType === query.modelType)
  }
  return result
})

const displayTotal = computed(() => filteredList.value.length)

const fallbackOptions = computed(() =>
  list.value
    .filter((m) => m.id !== form.id)
    .map((m) => ({ id: m.id, label: `${m.name}（${m.modelName || m.code}）` }))
)

const pagedList = computed(() => {
  const start = (query.current - 1) * query.size
  return filteredList.value.slice(start, start + query.size)
})

function onCategoryChange() {
  query.current = 1
}

function onSearch() {
  query.current = 1
}

function onReset() {
  query.modelType = ''
  activeCategory.value = ''
  query.current = 1
}

function onPageChange(page) {
  query.current = page
}

function onSizeChange(size) {
  query.size = size
  query.current = 1
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    code: '',
    name: '',
    provider: '',
    vendorName: '',
    modelName: '',
    modelType: 'text',
    endpoint: '',
    pointsCost: 1,
    fallbackModelId: 0,
    priceConfig: '',
    videoDuration: null,
    videoAspectRatio: '',
    videoI2vSupported: 1,
    videoLastFrameSupported: 0,
    videoMaxShots: null,
    videoCapabilitiesJson: '',
    pricePerSecond: null,
    videoQualityDefault: 'speed',
    videoQualityOptions: 'speed,quality',
    videoFpsDefault: 30,
    videoFpsOptions: '30,60',
    videoSizeDefault: '1920x1080',
    videoSizeOptions: '1280x720,720x1280,1024x1024,1920x1080,1080x1920,2048x1080,3840x2160',
    videoAudioDefault: 0,
    videoAudioSupported: 1,
    sort: 0,
    enabled: true,
    remark: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    provider: row.provider,
    vendorName: row.vendorName || '',
    modelName: row.modelName,
    modelType: row.modelType || 'text',
    endpoint: row.endpoint || '',
    pointsCost: row.pointsCost,
    fallbackModelId: row.fallbackModelId || 0,
    priceConfig: row.priceConfig || '',
    videoDuration: row.videoDuration || null,
    videoAspectRatio: row.videoAspectRatio || '',
    videoI2vSupported: row.videoI2vSupported !== null && row.videoI2vSupported !== undefined ? row.videoI2vSupported : 1,
    videoLastFrameSupported: row.videoLastFrameSupported !== null && row.videoLastFrameSupported !== undefined ? row.videoLastFrameSupported : 0,
    videoMaxShots: row.videoMaxShots || null,
    videoCapabilitiesJson: row.videoCapabilitiesJson || '',
    pricePerSecond: row.pricePerSecond !== null && row.pricePerSecond !== undefined ? row.pricePerSecond : null,
    videoQualityDefault: row.videoQualityDefault || 'speed',
    videoQualityOptions: row.videoQualityOptions || 'speed,quality',
    videoFpsDefault: row.videoFpsDefault || 30,
    videoFpsOptions: row.videoFpsOptions || '30,60',
    videoSizeDefault: row.videoSizeDefault || '1920x1080',
    videoSizeOptions:
      row.videoSizeOptions || '1280x720,720x1280,1024x1024,1920x1080,1080x1920,2048x1080,3840x2160',
    videoAudioDefault: row.videoAudioDefault !== null ? row.videoAudioDefault : 0,
    videoAudioSupported: row.videoAudioSupported !== null ? row.videoAudioSupported : 1,
    sort: row.sortOrder || 0,
    enabled: row.enabled,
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
        code: form.code,
        name: form.name,
        provider: form.provider,
        vendorName: form.vendorName,
        modelName: form.modelName,
        modelType: form.modelType,
        endpoint: form.endpoint,
        pointsCost: form.pointsCost,
        fallbackModelId: form.fallbackModelId || 0,
        priceConfig: form.priceConfig || '',
        videoDuration: form.modelType === 'video' ? form.videoDuration : null,
        videoAspectRatio: form.modelType === 'video' ? form.videoAspectRatio : null,
        videoI2vSupported: form.modelType === 'video' ? form.videoI2vSupported : null,
        videoLastFrameSupported: form.modelType === 'video' ? form.videoLastFrameSupported : null,
        videoMaxShots: form.modelType === 'video' ? form.videoMaxShots : null,
        videoCapabilitiesJson: form.modelType === 'video' ? form.videoCapabilitiesJson : null,
        pricePerSecond: form.modelType === 'video' ? form.pricePerSecond : null,
        videoQualityDefault: form.modelType === 'video' ? form.videoQualityDefault : null,
        videoQualityOptions: form.modelType === 'video' ? form.videoQualityOptions : null,
        videoFpsDefault: form.modelType === 'video' ? form.videoFpsDefault : null,
        videoFpsOptions: form.modelType === 'video' ? form.videoFpsOptions : null,
        videoSizeDefault: form.modelType === 'video' ? form.videoSizeDefault : null,
        videoSizeOptions: form.modelType === 'video' ? form.videoSizeOptions : null,
        videoAudioDefault: form.modelType === 'video' ? (form.videoAudioDefault ? 1 : 0) : null,
        videoAudioSupported: form.modelType === 'video' ? (form.videoAudioSupported ? 1 : 0) : null,
        sortOrder: form.sort,
        enabled: form.enabled ? 1 : 0,
        remark: form.remark
      }
      if (dialogMode.value === 'create') {
        await createLlmModel(payload)
        ElMessage.success('新增模型成功')
      } else {
        await updateLlmModel(form.id, payload)
        ElMessage.success('更新模型成功')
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
  try {
    await updateLlmModelStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {
    // ignore
  }
}

async function onDelete(row) {
  try {
    await deleteLlmModel(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // ignore
  }
}

/* ---------- API Key 管理：一个模型（Provider）可配置多个账号 Key ---------- */
const keySummary = reactive({})
const keyDrawerVisible = ref(false)
const keyDrawerModel = ref(null)
const keyList = ref([])
const keyListLoading = ref(false)

const keyDialogVisible = ref(false)
const keyDialogMode = ref('create')
const keySubmitLoading = ref(false)
const keyFormRef = ref()
const keyForm = reactive({
  id: null,
  apiKey: '',
  purpose: '',
  enabled: true,
  remark: ''
})

const keyRules = computed(() => {
  if (keyDialogMode.value === 'create') {
    return {
      apiKey: [{ required: true, message: '请输入 API Key', trigger: 'blur' }]
    }
  }
  return {}
})

const enabledKeyCount = computed(
  () => keyList.value.filter((item) => Number(item.enabled) === 1).length
)

const isStickyProvider = computed(() => {
  const provider = keyDrawerModel.value ? keyDrawerModel.value.provider : ''
  return provider === 'minimax_video' || provider === 'zhipu_video'
})

function keyCountText(provider) {
  const s = keySummary[provider]
  if (!s || s.total === 0) return '未配置'
  return `${s.enabled}/${s.total} 启用`
}

function keyCountClass(provider) {
  const s = keySummary[provider]
  return s && s.enabled > 0 ? 'success' : 'danger'
}

function formatKeyTime(val) {
  if (!val) return '-'
  return String(val).replace('T', ' ')
}

async function loadKeySummary() {
  try {
    const res = await pageApiKeys({ current: 1, size: 1000 })
    const records = (res.data && res.data.records) || []
    Object.keys(keySummary).forEach((k) => delete keySummary[k])
    records.forEach((item) => {
      mergeProviderOption(item.provider)
      const s = keySummary[item.provider] || (keySummary[item.provider] = { total: 0, enabled: 0 })
      s.total += 1
      if (Number(item.enabled) === 1) s.enabled += 1
    })
  } catch (e) {
    // Key 统计失败不影响模型列表
  }
}

async function openKeyDrawer(row) {
  keyDrawerModel.value = { provider: row.provider, name: row.name }
  keyDrawerVisible.value = true
  await loadProviderKeys()
}

async function loadProviderKeys() {
  if (!keyDrawerModel.value) return
  keyListLoading.value = true
  try {
    const res = await pageApiKeys({
      current: 1,
      size: 200,
      provider: keyDrawerModel.value.provider
    })
    keyList.value = (res.data && res.data.records) || []
  } finally {
    keyListLoading.value = false
  }
}

function openKeyCreate() {
  keyDialogMode.value = 'create'
  Object.assign(keyForm, { id: null, apiKey: '', purpose: '', enabled: true, remark: '' })
  keyDialogVisible.value = true
}

function openKeyEdit(row) {
  keyDialogMode.value = 'edit'
  Object.assign(keyForm, {
    id: row.id,
    apiKey: '',
    purpose: row.purpose || '',
    enabled: Number(row.enabled) === 1,
    remark: row.remark || ''
  })
  keyDialogVisible.value = true
}

function submitKeyForm() {
  keyFormRef.value.validate(async (valid) => {
    if (!valid || !keyDrawerModel.value) return
    keySubmitLoading.value = true
    try {
      if (keyDialogMode.value === 'create') {
        await createApiKey({
          provider: keyDrawerModel.value.provider,
          apiKey: keyForm.apiKey,
          purpose: keyForm.purpose,
          enabled: keyForm.enabled ? 1 : 0,
          remark: keyForm.remark
        })
        ElMessage.success('新增 Key 成功')
      } else {
        await updateApiKey(keyForm.id, {
          apiKey: keyForm.apiKey,
          purpose: keyForm.purpose,
          enabled: keyForm.enabled ? 1 : 0,
          remark: keyForm.remark
        })
        ElMessage.success('更新 Key 成功')
      }
      keyDialogVisible.value = false
      await loadProviderKeys()
      await loadKeySummary()
    } catch (e) {
      // ignore
    } finally {
      keySubmitLoading.value = false
    }
  })
}

async function onKeyStatusChange(row, newVal) {
  try {
    await updateApiKeyStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    await loadProviderKeys()
    await loadKeySummary()
  } catch (e) {
    // ignore
  }
}

async function onKeyDelete(row) {
  try {
    await deleteApiKey(row.id)
    ElMessage.success('删除成功')
    await loadProviderKeys()
    await loadKeySummary()
  } catch (e) {
    // ignore
  }
}

const healthTesting = reactive({})
const healthResult = reactive({})

function healthDot(row) {
  const s = row.lastHealthStatus || row.healthStatus || 'unknown'
  if (s === 'healthy') return { color: '#67c23a', label: 'healthy' }
  if (s === 'unhealthy') return { color: '#f56c6c', label: 'unhealthy' }
  return { color: '#909399', label: 'unknown' }
}

function fallbackBool(val) {
  return val === true || Number(val) === 1
}

async function onAutoFallbackChange(row, val) {
  try {
    await updateAutoFallback(row.id, val ? 1 : 0)
    ElMessage.success('自动降级已更新')
    loadData()
  } catch (e) {
    // ignore
  }
}

async function onTestHealth(row) {
  healthTesting[row.id] = true
  try {
    const res = await testModelHealth(row.id)
    const data = res.data || {}
    const success = data.healthy !== false
    const supported = data.probeSupported !== false
    const latency = data.responseMs ?? data.latency ?? data.responseTime ?? data.duration
    healthResult[row.id] = {
      success: supported && success,
      latency: typeof latency === 'number' ? latency : null,
      message: data.errorMsg || data.message || ''
    }
    if (!supported) {
      ElMessage.info(data.errorMsg || '该模型类型暂不支持一键探活')
    } else if (success) {
      ElMessage.success(`连通成功${typeof latency === 'number' ? `（${latency}ms）` : ''}`)
    } else {
      ElMessage.error(data.errorMsg || '连通失败')
    }
    loadData()
  } catch (e) {
    healthResult[row.id] = {
      success: false,
      latency: null,
      message: (e && e.message) || '连通失败'
    }
  } finally {
    healthTesting[row.id] = false
  }
}

onMounted(() => {
  loadData()
  loadKeySummary()
})
</script>

<template>
  <div class="llm-models-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Model Management</span>
        <h1 class="std-page-title">大模型管理</h1>
        <p class="std-page-lede">管理各类AI模型配置与接入 — 构建智能系统的基石</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">新增模型</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-select
            v-model="query.modelType"
            placeholder="模型类型"
            clearable
            style="width: 160px"
            @change="onSearch"
          >
            <el-option
              v-for="o in modelTypeOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="onReset">重置</el-button>
          <el-button type="primary" @click="onSearch">查询</el-button>
        </div>
      </div>

      <div class="category-tabs">
        <div class="category-tabs-inner">
          <button
            class="category-tab"
            :class="{ active: activeCategory === '' }"
            @click="(activeCategory = ''), onCategoryChange()"
          >
            全部
          </button>
          <button
            v-for="cat in MODEL_CATEGORIES"
            :key="cat.key"
            class="category-tab"
            :class="{ active: activeCategory === cat.key }"
            @click="(activeCategory = cat.key), onCategoryChange()"
          >
            {{ cat.label }}
          </button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">模型列表</h3>
            <span class="std-table-count">共 {{ displayTotal }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="pagedList" stripe style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="code" label="编码" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="mono-text">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="名称" width="180" show-overflow-tooltip />
          <el-table-column prop="provider" label="Provider" width="150">
            <template #default="{ row }">
              <span class="std-tag">{{ row.provider }}</span>
            </template>
          </el-table-column>
          <el-table-column label="API Key" width="120" align="center">
            <template #default="{ row }">
              <span class="std-tag" :class="keyCountClass(row.provider)">
                {{ keyCountText(row.provider) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="modelName" label="实际模型名" width="200" show-overflow-tooltip />
          <el-table-column label="类型" width="120" align="center">
            <template #default="{ row }">
              <span class="std-tag" :class="modelTypeTagType(row.modelType)">
                {{ modelTypeLabel(row.modelType) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="分类" width="110">
            <template #default="{ row }">
              <span class="type-category-label">{{ categoryLabel(row.modelType) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="pointsCost" label="积分" width="80" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="enabledBool(row.enabled)"
                @update:model-value="(val) => onStatusChange(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="健康" width="120" align="center">
            <template #default="{ row }">
              <span class="health-indicator">
                <span class="health-dot" :style="{ background: healthDot(row).color }"></span>
                <span class="health-text">{{ healthDot(row).label }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column label="降级" width="90" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="fallbackBool(row.autoFallback)"
                @update:model-value="(val) => onAutoFallbackChange(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="70" align="center" />
          <el-table-column label="操作" width="360" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button size="small" type="primary" link @click="openKeyDrawer(row)">
                  Key 管理
                </el-button>
                <el-button size="small" type="primary" link @click="openEdit(row)">编辑</el-button>
                <el-button
                  size="small"
                  type="success"
                  link
                  :disabled="!!healthTesting[row.id]"
                  @click="onTestHealth(row)"
                >
                  {{ healthTesting[row.id] ? '测试中...' : '测试连通' }}
                </el-button>
                <el-popconfirm title="确定删除该模型吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button size="small" type="danger" link>删除</el-button>
                  </template>
                </el-popconfirm>
              </div>
              <div
                v-if="healthResult[row.id]"
                class="health-result"
                :class="healthResult[row.id].success ? 'is-success' : 'is-fail'"
              >
                <template v-if="healthResult[row.id].success">
                  连通成功<span v-if="healthResult[row.id].latency !== null"
                    >（{{ healthResult[row.id].latency }}ms）</span
                  >
                </template>
                <template v-else>{{ healthResult[row.id].message || '连通失败' }}</template>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            v-model:current="query.current"
            v-model:size="query.size"
            :total="displayTotal"
            :page-sizes="[10, 20, 50]"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增模型' : '编辑模型'"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="编码" prop="code">
          <el-input
            v-model="form.code"
            :disabled="dialogMode === 'edit'"
            placeholder="请输入编码"
          />
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="如：CogVideoX 视频模型" />
          <span class="form-tip">该名称会展示给用户，请填写中文友好名称，避免 zhipu_video 这类技术标识</span>
        </el-form-item>
        <el-form-item label="Provider" prop="provider">
          <el-select
            v-model="form.provider"
            placeholder="选择或输入服务商标识"
            filterable
            allow-create
            default-first-option
            style="width: 100%"
          >
            <el-option v-for="p in providerOptions" :key="p" :value="p" :label="p" />
          </el-select>
          <span class="form-tip">
            没有需要的服务商可直接输入新标识（如 openai、volcengine），需与「API 密钥」中的服务商保持一致
          </span>
        </el-form-item>
        <el-form-item label="厂商展示名">
          <el-input v-model="form.vendorName" placeholder="如 MiniMax / 智谱 / 字节" />
          <span class="form-tip">用户端模型下拉按厂商分组展示，可留空</span>
        </el-form-item>
        <el-form-item label="实际模型名" prop="modelName">
          <el-input v-model="form.modelName" placeholder="请输入实际模型名" />
        </el-form-item>
        <el-form-item label="模型类型" prop="modelType">
          <el-select v-model="form.modelType" placeholder="请选择模型类型" style="width: 100%">
            <el-option
              v-for="o in modelTypeOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="API端点" prop="endpoint">
          <el-input v-model="form.endpoint" placeholder="可空" />
        </el-form-item>
        <el-form-item label="积分消耗" prop="pointsCost">
          <el-input-number v-model="form.pointsCost" :min="0" controls-position="right" />
        </el-form-item>
        <el-form-item label="降级模型">
          <el-select v-model="form.fallbackModelId" clearable placeholder="不设置" style="width: 100%">
            <el-option
              v-for="m in fallbackOptions"
              :key="m.id"
              :label="m.label"
              :value="m.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="价格配置">
          <el-input
            v-model="form.priceConfig"
            type="textarea"
            :rows="3"
            placeholder='计费 JSON，如 {"input":0.001,"output":0.002}'
          />
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="视频时长" prop="videoDuration">
          <el-input-number
            v-model="form.videoDuration"
            :min="1"
            :max="60"
            controls-position="right"
          />
          <span class="form-tip">该模型支持生成的最大视频时长(秒)</span>
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="宽高比" prop="videoAspectRatio">
          <el-select
            v-model="form.videoAspectRatio"
            placeholder="请选择宽高比"
            style="width: 200px"
          >
            <el-option value="9:16" label="9:16 (竖屏)" />
            <el-option value="16:9" label="16:9 (横屏)" />
            <el-option value="1:1" label="1:1 (正方形)" />
            <el-option value="4:3" label="4:3 (传统)" />
            <el-option value="3:4" label="3:4 (竖屏)" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="默认画质">
          <el-select v-model="form.videoQualityDefault" style="width: 200px">
            <el-option value="speed" label="speed (速度优先)" />
            <el-option value="quality" label="quality (质量优先)" />
          </el-select>
          <span class="form-tip">画质可选项</span>
          <el-input
            v-model="form.videoQualityOptions"
            style="width: 280px; margin-left: 12px"
            placeholder="逗号分隔，如 speed,quality"
          />
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="默认帧率">
          <el-select v-model="form.videoFpsDefault" style="width: 200px">
            <el-option :value="30" label="30 FPS" />
            <el-option :value="60" label="60 FPS" />
          </el-select>
          <span class="form-tip">帧率可选项</span>
          <el-input
            v-model="form.videoFpsOptions"
            style="width: 280px; margin-left: 12px"
            placeholder="逗号分隔，如 30,60"
          />
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="默认分辨率">
          <el-input
            v-model="form.videoSizeDefault"
            style="width: 200px"
            placeholder="如 1920x1080"
          />
          <span class="form-tip">分辨率可选项</span>
          <el-input
            v-model="form.videoSizeOptions"
            style="width: 480px; margin-left: 12px"
            placeholder="逗号分隔，如 1280x720,720x1280,1024x1024,1920x1080,1080x1920,2048x1080,3840x2160"
          />
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="AI音效">
          <div style="display: flex; gap: 24px; align-items: center">
            <el-checkbox v-model="form.videoAudioDefault">默认生成音效</el-checkbox>
            <el-checkbox v-model="form.videoAudioSupported">支持AI音效</el-checkbox>
          </div>
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="生成能力">
          <div style="display: flex; gap: 20px; align-items: center; flex-wrap: wrap">
            <el-checkbox v-model="form.videoI2vSupported" :true-value="1" :false-value="0">
              支持首帧图生视频
            </el-checkbox>
            <el-checkbox v-model="form.videoLastFrameSupported" :true-value="1" :false-value="0">
              支持尾帧
            </el-checkbox>
            <span class="form-tip">建议最大镜头数</span>
            <el-input-number
              v-model="form.videoMaxShots"
              :min="1"
              :max="20"
              controls-position="right"
            />
            <span class="form-tip">成本参考(元/秒)</span>
            <el-input-number
              v-model="form.pricePerSecond"
              :min="0"
              :precision="4"
              :step="0.01"
              controls-position="right"
            />
          </div>
        </el-form-item>
        <el-form-item v-if="form.modelType === 'video'" label="能力扩展JSON">
          <el-input
            v-model="form.videoCapabilitiesJson"
            placeholder='可选，如 {"nativeAudio":true}'
          />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" controls-position="right" />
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
        <el-button type="primary" :loading="submitLoading" @click="submitForm">
          {{ submitLoading ? '提交中...' : '确定' }}
        </el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="keyDrawerVisible"
      :title="keyDrawerModel ? `API Key 管理 · ${keyDrawerModel.provider}` : 'API Key 管理'"
      size="800px"
      class="key-drawer"
    >
      <div class="key-drawer-head">
        <div class="key-drawer-intro">
          <div class="key-drawer-meta">
            <span class="std-tag primary">{{ keyDrawerModel?.provider }}</span>
            <span class="key-drawer-model">{{ keyDrawerModel?.name }}</span>
            <span class="key-drawer-count">
              共 {{ keyList.length }} 个 Key，启用 {{ enabledKeyCount }} 个
            </span>
          </div>
          <p class="key-drawer-tip">
            同一模型可配置多个账号的 Key，启用后按轮询依次调用，合并多账号额度。
          </p>
          <p v-if="isStickyProvider" class="key-drawer-tip is-warning">
            视频类任务提交后需使用同一账号查询进度，该 Provider 固定使用第一个启用的 Key。
          </p>
        </div>
        <el-button type="primary" @click="openKeyCreate">新增 Key</el-button>
      </div>

      <el-table
        v-loading="keyListLoading"
        :data="keyList"
        size="small"
        empty-text="该服务商下暂未配置 Key"
        style="width: 100%"
      >
        <el-table-column prop="id" label="ID" width="80" align="center">
          <template #default="{ row }">
            <span class="id-text">{{ row.id }}</span>
          </template>
        </el-table-column>
        <el-table-column
          prop="apiKeyMasked"
          label="API Key"
          min-width="170"
          show-overflow-tooltip
        />
        <el-table-column prop="purpose" label="用途" width="120" show-overflow-tooltip />
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="enabledBool(row.enabled)"
              @update:model-value="(val) => onKeyStatusChange(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="130" show-overflow-tooltip />
        <el-table-column label="操作" width="110" align="center" fixed="right">
          <template #default="{ row }">
            <div class="std-actions">
              <el-button size="small" type="primary" link @click="openKeyEdit(row)">编辑</el-button>
              <el-popconfirm title="确定删除该 Key 吗？" @confirm="onKeyDelete(row)">
                <template #reference>
                  <el-button size="small" type="danger" link>删除</el-button>
                </template>
              </el-popconfirm>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <el-dialog
      v-model="keyDialogVisible"
      :title="keyDialogMode === 'create' ? '新增 API Key' : '编辑 API Key'"
      class="std-dialog std-dialog--md"
      append-to-body
      destroy-on-close
    >
      <el-form ref="keyFormRef" :model="keyForm" :rules="keyRules" label-width="90px">
        <el-form-item label="服务商">
          <span class="std-tag primary">{{ keyDrawerModel?.provider }}</span>
        </el-form-item>
        <el-form-item label="API Key" prop="apiKey">
          <el-input
            v-model="keyForm.apiKey"
            type="password"
            show-password
            :placeholder="keyDialogMode === 'edit' ? '留空则不修改' : '请输入 API Key 明文'"
          />
        </el-form-item>
        <el-form-item label="用途" prop="purpose">
          <el-input v-model="keyForm.purpose" placeholder="如：账号A / 主账号" />
        </el-form-item>
        <el-form-item label="启用" prop="enabled">
          <el-switch v-model="keyForm.enabled" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="keyForm.remark" type="textarea" :rows="2" placeholder="备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="keyDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="keySubmitLoading" @click="submitKeyForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.llm-models-page {
  max-width: 100%;
}

.id-text {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.mono-text {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-secondary);
}

.category-tabs {
  padding: 8px 0;
  border-bottom: 1px solid var(--ds-border-light);
}

.category-tabs-inner {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.category-tab {
  padding: 8px 16px;
  background: transparent;
  border: none;
  font-family: var(--ds-font-body);
  font-size: 13px;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  border-radius: var(--ds-radius-sm);
  transition: var(--ds-transition);
}

.category-tab:hover {
  color: var(--ds-text);
  background: rgba(212, 168, 87, 0.08);
}

.category-tab.active {
  color: var(--ds-text);
  font-weight: 600;
  background: rgba(212, 168, 87, 0.12);
}

.health-indicator {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

.health-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.health-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.type-category-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.health-result {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.4;
  font-style: normal;
  padding: 4px 8px;
  border-radius: 4px;
}

.health-result.is-success {
  color: var(--ds-success);
  background: rgba(45, 122, 79, 0.1);
}

.health-result.is-fail {
  color: var(--ds-danger);
  background: rgba(192, 74, 58, 0.1);
}

.form-tip {
  margin-left: 8px;
  color: var(--ds-text-tertiary);
  font-size: 12px;
}

.key-drawer-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.key-drawer-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.key-drawer-model {
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
}

.key-drawer-count {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.key-drawer-tip {
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.key-drawer-tip.is-warning {
  color: var(--ds-warning);
}
</style>
