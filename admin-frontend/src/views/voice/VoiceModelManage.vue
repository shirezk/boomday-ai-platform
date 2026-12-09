<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown } from '@element-plus/icons-vue'
import {
  listVoiceModels,
  createVoiceModel,
  updateVoiceModel,
  deleteVoiceModel,
  toggleVoiceRecommend,
  previewVoiceModel
} from '../../api/voice'
import PaginationBar from '../../components/PaginationBar.vue'

const providerOptions = [
  { value: 'mimo', label: '小米 MiMo' },
  { value: 'alibaba', label: '阿里云' },
  { value: 'tencent', label: '腾讯云' }
]
const genderOptions = [
  { value: 'male', label: '男声' },
  { value: 'female', label: '女声' },
  { value: 'neutral', label: '中性' }
]
const languageOptions = [
  { value: 'zh', label: '中文' },
  { value: 'en', label: '英语' },
  { value: 'mixed', label: '中英混合' }
]

function providerLabel(p) {
  const found = providerOptions.find((o) => o.value === p)
  return found ? found.label : p
}
function genderLabel(g) {
  const found = genderOptions.find((o) => o.value === g)
  return found ? found.label : g
}
function languageLabel(l) {
  const found = languageOptions.find((o) => o.value === l)
  return found ? found.label : l
}
function providerTagType(p) {
  if (p === 'mimo') return ''
  if (p === 'alibaba') return 'warning'
  if (p === 'tencent') return 'success'
  return 'info'
}

const loading = ref(false)
const list = ref([])

const page = reactive({ current: 1, size: 10 })
const pagedList = computed(() => {
  const all = list.value
  const totalPages = Math.max(1, Math.ceil(all.length / page.size))
  const cur = Math.min(page.current, totalPages)
  const start = (cur - 1) * page.size
  return all.slice(start, start + page.size)
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  name: '',
  provider: 'mimo',
  voiceId: '',
  gender: 'female',
  language: 'zh',
  description: '',
  sampleAudioUrl: '',
  isRecommended: false,
  sortOrder: 0,
  enabled: true
})

const rules = {
  name: [{ required: true, message: '请输入音色名称', trigger: 'blur' }],
  provider: [{ required: true, message: '请选择提供商', trigger: 'change' }],
  voiceId: [{ required: true, message: '请输入音色ID', trigger: 'blur' }],
  gender: [{ required: true, message: '请选择性别', trigger: 'change' }],
  language: [{ required: true, message: '请选择语言', trigger: 'change' }]
}

function boolNum(val) {
  return val === true || Number(val) === 1
}

async function loadData() {
  loading.value = true
  try {
    const res = await listVoiceModels()
    list.value = res.data || res || []
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    name: '',
    provider: 'mimo',
    voiceId: '',
    gender: 'female',
    language: 'zh',
    description: '',
    sampleAudioUrl: '',
    isRecommended: false,
    sortOrder: 0,
    enabled: true
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    name: row.name,
    provider: row.provider,
    voiceId: row.voiceId,
    gender: row.gender,
    language: row.language,
    description: row.description || '',
    sampleAudioUrl: row.sampleAudioUrl || '',
    isRecommended: boolNum(row.isRecommended),
    sortOrder: row.sortOrder,
    enabled: boolNum(row.enabled)
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = {
        name: form.name,
        provider: form.provider,
        voiceId: form.voiceId,
        gender: form.gender,
        language: form.language,
        description: form.description,
        sampleAudioUrl: form.sampleAudioUrl,
        isRecommended: form.isRecommended ? 1 : 0,
        sortOrder: form.sortOrder,
        enabled: form.enabled ? 1 : 0
      }
      if (dialogMode.value === 'create') {
        await createVoiceModel(payload)
        ElMessage.success('新增音色成功')
      } else {
        await updateVoiceModel(form.id, payload)
        ElMessage.success('更新音色成功')
      }
      dialogVisible.value = false
      loadData()
    } catch (e) {
    } finally {
      submitLoading.value = false
    }
  })
}

async function onDelete(row) {
  try {
    await deleteVoiceModel(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

function handleMore(cmd, row) {
  switch (cmd) {
    case 'delete':
      ElMessageBox.confirm('确定删除该音色吗？', '提示', { type: 'warning' })
        .then(() => onDelete(row))
        .catch(() => {})
      break
  }
}

const auditionLoading = reactive({})

/** 优先调用 TTS 生成试听，失败时回退到配置的试听音频 */
async function resolveAudioUrl(row) {
  try {
    const res = await previewVoiceModel(row.id)
    const url = res.data && res.data.audioUrl
    if (url) return url
  } catch (e) {
    // 生成失败时走回退逻辑
  }
  return row.sampleAudioUrl || ''
}

async function handleAudition(row) {
  if (auditionLoading[row.id]) return
  auditionLoading[row.id] = true
  try {
    const url = await resolveAudioUrl(row)
    if (url) {
      new Audio(url).play()
    } else {
      ElMessage.info('试听生成失败，且该音色未配置试听音频')
    }
  } finally {
    auditionLoading[row.id] = false
  }
}

async function onToggleRecommend(row) {
  try {
    await toggleVoiceRecommend(row.id)
    ElMessage.success('推荐状态已更新')
    loadData()
  } catch (e) {}
}

const previewVisible = ref(false)
const previewUrl = ref('')
const previewName = ref('')

async function openPreview(row) {
  const url = await resolveAudioUrl(row)
  if (!url) {
    ElMessage.warning('试听生成失败，且该音色未配置试听音频')
    return
  }
  previewName.value = row.name
  previewUrl.value = url
  previewVisible.value = true
}

onMounted(loadData)
</script>

<template>
  <div class="voice-manage-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Voice Models</span>
        <h1 class="std-page-title">音色模型</h1>
        <p class="std-page-lede">管理 TTS 语音合成音色</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">新增音色</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">音色列表</h3>
            <span class="std-table-count">共 {{ list.length }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="pagedList" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #header>
              <span class="table-header-label">ID</span>
            </template>
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="音色名称" width="160" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">NAME</span>
            </template>
          </el-table-column>
          <el-table-column label="提供商" width="140" align="center">
            <template #header>
              <span class="table-header-label">PROVIDER</span>
            </template>
            <template #default="{ row }">
              <span class="std-tag" :class="providerTagType(row.provider)">
                {{ providerLabel(row.provider) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="voiceId" label="音色ID" width="200" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">VOICE ID</span>
            </template>
            <template #default="{ row }">
              <span class="mono-text">{{ row.voiceId }}</span>
            </template>
          </el-table-column>
          <el-table-column label="性别" width="80" align="center">
            <template #header>
              <span class="table-header-label">GENDER</span>
            </template>
            <template #default="{ row }">{{ genderLabel(row.gender) }}</template>
          </el-table-column>
          <el-table-column label="语言" width="100" align="center">
            <template #header>
              <span class="table-header-label">LANGUAGE</span>
            </template>
            <template #default="{ row }">{{ languageLabel(row.language) }}</template>
          </el-table-column>
          <el-table-column prop="description" label="描述" min-width="180" show-overflow-tooltip>
            <template #header>
              <span class="table-header-label">DESCRIPTION</span>
            </template>
          </el-table-column>
          <el-table-column label="推荐" width="90" align="center">
            <template #header>
              <span class="table-header-label">FEATURED</span>
            </template>
            <template #default="{ row }">
              <el-switch
                :model-value="boolNum(row.isRecommended)"
                @update:model-value="() => onToggleRecommend(row)"
              />
            </template>
          </el-table-column>
          <el-table-column label="启用" width="90" align="center">
            <template #header>
              <span class="table-header-label">STATUS</span>
            </template>
            <template #default="{ row }">
              <span class="std-tag" :class="boolNum(row.enabled) ? 'success' : ''">
                {{ boolNum(row.enabled) ? '启用' : '禁用' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="70" align="center">
            <template #header>
              <span class="table-header-label">ORDER</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right" align="center">
            <template #header>
              <span class="table-header-label">ACTIONS</span>
            </template>
            <template #default="{ row }">
              <div class="table-actions">
                <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button
                  link
                  type="primary"
                  :loading="auditionLoading[row.id]"
                  @click="handleAudition(row)"
                  >试听</el-button
                >
                <el-dropdown trigger="click" @command="(cmd) => handleMore(cmd, row)">
                  <el-button link type="primary">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="delete">删除</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <div class="std-table-foot">
          <PaginationBar
            v-model:current="page.current"
            v-model:size="page.size"
            :total="list.length"
            :page-sizes="[10, 20, 50]"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增音色' : '编辑音色'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="音色名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入音色名称" maxlength="64" />
        </el-form-item>
        <el-form-item label="提供商" prop="provider">
          <el-select v-model="form.provider" placeholder="请选择提供商" style="width: 100%">
            <el-option
              v-for="o in providerOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="音色ID" prop="voiceId">
          <el-input v-model="form.voiceId" placeholder="提供商对应的音色ID" maxlength="128" />
        </el-form-item>
        <el-form-item label="性别" prop="gender">
          <el-select v-model="form.gender" placeholder="请选择性别" style="width: 100%">
            <el-option
              v-for="o in genderOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="语言" prop="language">
          <el-select v-model="form.language" placeholder="请选择语言" style="width: 100%">
            <el-option
              v-for="o in languageOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            placeholder="音色描述"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="试听音频URL" prop="sampleAudioUrl">
          <el-input v-model="form.sampleAudioUrl" placeholder="如 /files/voice/sample/xxx.mp3" />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" controls-position="right" />
        </el-form-item>
        <el-form-item label="推荐" prop="isRecommended">
          <el-switch v-model="form.isRecommended" />
        </el-form-item>
        <el-form-item label="启用" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="previewVisible"
      :title="`试听 - ${previewName}`"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <div class="preview-container">
        <audio :src="previewUrl" controls autoplay style="width: 100%"></audio>
        <p class="preview-url">{{ previewUrl }}</p>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.voice-manage-page {
  max-width: 100%;
  padding: 0;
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

.preview-container {
  text-align: center;
}

.preview-url {
  margin-top: 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  word-break: break-all;
  font-family: var(--ds-font-mono);
}
</style>
