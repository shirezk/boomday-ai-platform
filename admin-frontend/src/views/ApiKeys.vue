<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  pageApiKeys,
  createApiKey,
  updateApiKey,
  deleteApiKey,
  updateApiKeyStatus,
  getApiKeyStats
} from '../api/apiKey'
import PaginationBar from '../components/PaginationBar.vue'

const providerOptions = ref([
  'deepseek',
  'deepseek_search',
  'minimax_llm',
  'xiaomi_mimo',
  'zhipu_embedding',
  'zhipu_search',
  'minimax_video',
  'minimax_image',
  'zhipu_video',
  'volcengine'
])

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  provider: ''
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  provider: '',
  apiKey: '',
  purpose: '',
  enabled: true,
  isDefault: false,
  weight: 1,
  monthlyQuota: null,
  remark: ''
})

const rules = computed(() => {
  if (dialogMode.value === 'create') {
    return {
      provider: [{ required: true, message: '请选择或输入服务商', trigger: ['blur', 'change'] }],
      apiKey: [{ required: true, message: '请输入 API Key', trigger: 'blur' }]
    }
  }
  return {
    provider: [{ required: true, message: '请选择服务商', trigger: 'change' }]
  }
})

/**
 * 服务商输入框联想：既可点选已有服务商，也可直接输入新的标识。
 * 不使用 el-select 的 allow-create，避免不同 Element Plus 版本下
 * 必须按回车才创建选项、看起来像“只能选择”的问题。
 */
function fetchProviderSuggestions(keyword, callback) {
  const kw = (keyword || '').trim().toLowerCase()
  const items = providerOptions.value
    .filter((p) => !kw || p.toLowerCase().includes(kw))
    .map((p) => ({ value: p }))
  callback(items)
}

function enabledText(enabled) {
  return Number(enabled) === 1 ? '启用' : '禁用'
}

function enabledType(enabled) {
  return Number(enabled) === 1 ? 'success' : 'info'
}

function enabledBool(enabled) {
  return Number(enabled) === 1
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
    if (query.provider) params.provider = query.provider
    const res = await pageApiKeys(params)
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
    // 已存在的自定义服务商并入下拉，便于后续筛选与复用
    list.value.forEach((item) => {
      if (item.provider && !providerOptions.value.includes(item.provider)) {
        providerOptions.value.push(item.provider)
      }
    })
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.provider = ''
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
    provider: '',
    apiKey: '',
    purpose: '',
    enabled: true,
    isDefault: false,
    weight: 1,
    monthlyQuota: null,
    remark: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    provider: row.provider,
    apiKey: '',
    purpose: row.purpose,
    enabled: row.enabled,
    isDefault: Number(row.isDefault) === 1,
    weight: row.weight || 1,
    monthlyQuota: row.monthlyQuota || null,
    remark: row.remark
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogMode.value === 'create') {
        await createApiKey({
          provider: form.provider,
          apiKey: form.apiKey,
          purpose: form.purpose,
          enabled: form.enabled ? 1 : 0,
          isDefault: form.isDefault ? 1 : 0,
          weight: form.weight || 1,
          monthlyQuota: form.monthlyQuota || null,
          remark: form.remark
        })
        ElMessage.success('新增 API Key 成功')
      } else {
        const payload = {
          apiKey: form.apiKey,
          purpose: form.purpose,
          enabled: form.enabled ? 1 : 0,
          isDefault: form.isDefault ? 1 : 0,
          weight: form.weight || 1,
          monthlyQuota: form.monthlyQuota || 0,
          remark: form.remark
        }
        await updateApiKey(form.id, payload)
        ElMessage.success('更新 API Key 成功')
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
    await updateApiKeyStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {}
}

async function onDelete(row) {
  try {
    await deleteApiKey(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

/* ============================================================
 * 调用统计
 * ========================================================== */
const statsVisible = ref(false)
const statsLoading = ref(false)
const statsKey = ref(null)
const stats = ref({
  todayCount: 0,
  monthCount: 0,
  todayFailed: 0,
  monthFailed: 0,
  todayFailRate: 0,
  monthFailRate: 0,
  avgResponseMs: 0
})

async function openStats(row) {
  statsKey.value = row
  statsVisible.value = true
  statsLoading.value = true
  try {
    const res = await getApiKeyStats(row.id)
    stats.value = res.data || stats.value
  } catch (e) {
    stats.value = {
      todayCount: 0,
      monthCount: 0,
      todayFailed: 0,
      monthFailed: 0,
      todayFailRate: 0,
      monthFailRate: 0,
      avgResponseMs: 0
    }
  } finally {
    statsLoading.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <div class="apikeys-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">API Keys</span>
        <h1 class="std-page-title">API 密钥</h1>
        <p class="std-page-lede">管理 API 密钥的创建与分配</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增 API Key</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-select
            v-model="query.provider"
            placeholder="按服务商筛选"
            clearable
            filterable
            style="width: 200px"
            @change="onSearch"
          >
            <el-option v-for="p in providerOptions" :key="p" :value="p" :label="p" />
          </el-select>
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
            <h3 class="std-table-title">API Key 列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="provider" label="服务商" min-width="160">
            <template #default="{ row }">
              <span class="provider-text">{{ row.provider }}</span>
            </template>
          </el-table-column>
          <el-table-column
            prop="apiKeyMasked"
            label="API Key"
            min-width="220"
            show-overflow-tooltip
          />
          <el-table-column prop="purpose" label="用途" min-width="140" />
          <el-table-column label="状态" width="120" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="enabledBool(row.enabled)"
                @update:model-value="(val) => onStatusChange(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="默认" width="80" align="center">
            <template #default="{ row }">
              <el-tag v-if="Number(row.isDefault) === 1" type="warning" size="small">默认</el-tag>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="权重" width="80" align="center">
            <template #default="{ row }">{{ row.weight || 1 }}</template>
          </el-table-column>
          <el-table-column label="月度额度" width="100" align="center">
            <template #default="{ row }">
              {{ row.monthlyQuota ? Number(row.monthlyQuota).toLocaleString() : '不限' }}
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
          <el-table-column label="创建时间" width="180">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="260" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button size="small" link @click="openStats(row)">统计</el-button>
                <el-button
                  v-permission="'admin:apiKeys:edit'"
                  size="small"
                  type="primary"
                  link
                  @click="openEdit(row)"
                  >编辑</el-button
                >
                <el-popconfirm title="确定删除该 API Key 吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button v-permission="'admin:apiKeys:delete'" size="small" type="danger" link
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
      :title="dialogMode === 'create' ? '新增 API Key' : '编辑 API Key'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="服务商" prop="provider">
          <el-autocomplete
            v-model="form.provider"
            :fetch-suggestions="fetchProviderSuggestions"
            :disabled="dialogMode === 'edit'"
            placeholder="选择已有服务商，或直接输入新标识"
            clearable
            style="width: 100%"
          />
          <div class="form-tip">
            可直接输入新的服务商标识（如 volcengine），保存后即可在该服务商下管理 Key，无需改代码。
          </div>
        </el-form-item>
        <el-form-item label="API Key" prop="apiKey">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            :placeholder="dialogMode === 'edit' ? '留空则不修改' : '请输入 API Key 明文'"
          />
        </el-form-item>
        <el-form-item label="用途" prop="purpose">
          <el-input v-model="form.purpose" placeholder="请输入用途" />
        </el-form-item>
        <el-form-item label="启用" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="默认 Key">
          <el-switch v-model="form.isDefault" />
          <div class="form-tip">
            设为默认后同一服务商下其他 Key 会自动取消默认；视频等任务型服务商固定使用默认 Key。
          </div>
        </el-form-item>
        <el-form-item label="轮询权重">
          <el-input-number v-model="form.weight" :min="1" :max="100" />
          <div class="form-tip">权重越高被轮询到的概率越大（1-100）。</div>
        </el-form-item>
        <el-form-item label="月度额度">
          <el-input-number v-model="form.monthlyQuota" :min="0" :step="1000" :controls="false" />
          <div class="form-tip">达到额度后该 Key 自动退出轮询；0 或留空表示不限制。</div>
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

    <el-dialog
      v-model="statsVisible"
      :title="`调用统计 · ${statsKey ? statsKey.provider : ''}`"
      width="520px"
      class="std-dialog"
    >
      <div v-loading="statsLoading" class="stats-grid">
        <div class="stats-item">
          <span class="stats-label">今日调用</span>
          <span class="stats-value">{{ stats.todayCount || 0 }}</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">本月调用</span>
          <span class="stats-value">{{ stats.monthCount || 0 }}</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">今日失败</span>
          <span class="stats-value">{{ stats.todayFailed || 0 }}</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">本月失败</span>
          <span class="stats-value">{{ stats.monthFailed || 0 }}</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">今日失败率</span>
          <span class="stats-value">{{ stats.todayFailRate || 0 }}%</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">本月失败率</span>
          <span class="stats-value">{{ stats.monthFailRate || 0 }}%</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">平均响应</span>
          <span class="stats-value">{{ stats.avgResponseMs || 0 }} ms</span>
        </div>
        <div class="stats-item">
          <span class="stats-label">月度额度</span>
          <span class="stats-value">
            {{ statsKey && statsKey.monthlyQuota ? Number(statsKey.monthlyQuota).toLocaleString() : '不限' }}
          </span>
        </div>
      </div>
      <template #footer>
        <el-button @click="statsVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.apikeys-page {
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

.provider-text {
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
  color: var(--ds-text-tertiary);
  font-size: 12px;
  line-height: 1.5;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  min-height: 120px;
}

.stats-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  background: var(--ds-bg);
}

.stats-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.stats-value {
  font-size: 18px;
  font-weight: 600;
  font-family: var(--ds-font-mono);
  color: var(--ds-text);
}
</style>
