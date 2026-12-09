<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, ArrowDown } from '@element-plus/icons-vue'
import {
  listMarketTemplates,
  createMarketTemplate,
  updateMarketTemplate,
  deleteMarketTemplate,
  toggleTemplateRecommend,
  getMarketStats,
  getTemplateEffectRanking,
  getTemplateEffect,
  auditMarketTemplate,
  getTemplateVersions,
  rollbackTemplate
} from '../../api/market'
import PaginationBar from '../../components/PaginationBar.vue'

// 分类选项
const categoryOptions = [
  { value: '营销', label: '营销' },
  { value: '客服', label: '客服' },
  { value: '数据', label: '数据' },
  { value: '审核', label: '审核' },
  { value: '语音', label: '语音' },
  { value: '办公', label: '办公' },
  { value: '代码', label: '代码' },
  { value: '翻译', label: '翻译' },
  { value: '其他', label: '其他' }
]

// 状态选项
const statusOptions = [
  { value: '', label: '全部状态' },
  { value: 'draft', label: '草稿' },
  { value: 'pending', label: '待审核' },
  { value: 'published', label: '已发布' },
  { value: 'rejected', label: '已驳回' }
]

// 状态标签类型
function statusTagType(status) {
  switch (status) {
    case 'published':
      return 'success'
    case 'pending':
      return 'warning'
    case 'rejected':
      return 'danger'
    default:
      return 'info'
  }
}
function statusLabel(status) {
  switch (status) {
    case 'published':
      return '已发布'
    case 'pending':
      return '待审核'
    case 'rejected':
      return '已驳回'
    case 'draft':
      return '草稿'
    default:
      return status
  }
}

// 统计数据
const stats = reactive({
  total: 0,
  published: 0,
  pending: 0,
  recommended: 0
})

const effectRanking = ref([])

async function loadEffectRanking() {
  try {
    effectRanking.value = (await getTemplateEffectRanking(10)) || []
  } catch (e) {
    effectRanking.value = []
  }
}

const effectDetail = ref(null)
const effectDetailVisible = ref(false)
const effectDetailLoading = ref(false)
const effectDetailEntries = computed(() => {
  if (!effectDetail.value) return []
  return Object.entries(effectDetail.value)
})
async function openEffectDetail(row) {
  effectDetailVisible.value = true
  effectDetailLoading.value = true
  effectDetail.value = null
  try {
    const res = await getTemplateEffect(row.templateId)
    effectDetail.value = (res && res.data) || null
  } catch (e) {
    ElMessage.error(e && e.message ? e.message : '加载效果详情失败')
  } finally {
    effectDetailLoading.value = false
  }
}

// 列表
const loading = ref(false)
const list = ref([])
const filter = reactive({
  category: '',
  status: '',
  keyword: ''
})

const page = reactive({ current: 1, size: 10 })
const pagedList = computed(() => {
  const all = list.value
  const totalPages = Math.max(1, Math.ceil(all.length / page.size))
  const cur = Math.min(page.current, totalPages)
  const start = (cur - 1) * page.size
  return all.slice(start, start + page.size)
})

// 弹窗
const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  name: '',
  category: '其他',
  description: '',
  icon: '',
  author: '',
  tags: '',
  templateConfig: '',
  isRecommended: false
})

const rules = {
  name: [{ required: true, message: '请输入模板名称', trigger: 'blur' }],
  category: [{ required: true, message: '请选择分类', trigger: 'change' }]
}

function boolNum(val) {
  return val === true || Number(val) === 1
}

function formatTime(val) {
  if (!val) return '-'
  return String(val).replace('T', ' ').substring(0, 19)
}

function truncate(text, len = 60) {
  if (!text) return '-'
  return text.length > len ? text.slice(0, len) + '…' : text
}

// 默认模板参数示例
const defaultConfig = JSON.stringify(
  { module: 'generate', params: { platform: 'xiaohongshu', topic: '请输入主题' } },
  null,
  2
)

async function loadStats() {
  try {
    const res = await getMarketStats()
    const data = res.data || {}
    stats.total = data.total || 0
    stats.published = data.published || 0
    stats.pending = data.pending || 0
    stats.recommended = data.recommended || 0
  } catch (e) {
    // ignore
  }
}

async function loadData() {
  loading.value = true
  try {
    const params = {}
    if (filter.category) params.category = filter.category
    if (filter.status) params.status = filter.status
    if (filter.keyword) params.keyword = filter.keyword
    const res = await listMarketTemplates(params)
    list.value = res.data || res || []
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

function handleFilter() {
  loadData()
}

function resetFilter() {
  filter.category = ''
  filter.status = ''
  filter.keyword = ''
  loadData()
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    name: '',
    category: '其他',
    description: '',
    icon: '',
    author: '',
    tags: '',
    templateConfig: defaultConfig,
    isRecommended: false
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    name: row.name,
    category: row.category || '其他',
    description: row.description || '',
    icon: row.icon || '',
    author: row.author || '',
    tags: row.tags || '',
    templateConfig: row.templateConfig || defaultConfig,
    isRecommended: boolNum(row.isRecommended)
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    // 校验模板参数 JSON 格式
    if (form.templateConfig && form.templateConfig.trim()) {
      try {
        JSON.parse(form.templateConfig)
      } catch (e) {
        ElMessage.error('模板参数 JSON 格式不正确')
        return
      }
    }
    submitLoading.value = true
    try {
      const payload = {
        name: form.name,
        category: form.category,
        description: form.description,
        icon: form.icon,
        author: form.author,
        tags: form.tags,
        templateConfig: form.templateConfig,
        isRecommended: form.isRecommended ? 1 : 0
      }
      if (dialogMode.value === 'create') {
        await createMarketTemplate(payload)
        ElMessage.success('新增模板成功')
      } else {
        await updateMarketTemplate(form.id, payload)
        ElMessage.success('更新模板成功')
      }
      dialogVisible.value = false
      loadData()
      loadStats()
    } catch (e) {
      // ignore
    } finally {
      submitLoading.value = false
    }
  })
}

async function onDelete(row) {
  try {
    await deleteMarketTemplate(row.id)
    ElMessage.success('删除成功')
    loadData()
    loadStats()
  } catch (e) {
    // ignore
  }
}

function handleMore(cmd, row) {
  switch (cmd) {
    case 'delete':
      ElMessageBox.confirm('确定删除该模板吗？', '提示', { type: 'warning' })
        .then(() => onDelete(row))
        .catch(() => {})
      break
  }
}

async function onToggleRecommend(row) {
  try {
    await toggleTemplateRecommend(row.id)
    ElMessage.success('推荐状态已更新')
    loadData()
    loadStats()
  } catch (e) {
    // ignore
  }
}

async function onAudit(row, status) {
  let note = ''
  try {
    const result = await ElMessageBox.prompt(
      status === 'published' ? '通过审核并上架，可填写审核备注' : '驳回该模板，可填写驳回原因',
      status === 'published' ? '审核通过' : '审核驳回',
      {
        inputPlaceholder: '审核备注（可选）',
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: status === 'published' ? 'success' : 'warning'
      }
    )
    note = result.value || ''
  } catch (e) {
    return
  }
  try {
    await auditMarketTemplate(row.id, status, note)
    ElMessage.success(status === 'published' ? '已通过审核并上架' : '已驳回')
    loadData()
    loadStats()
  } catch (e) {
    // ignore
  }
}

// 版本历史与回滚
const versionDialogVisible = ref(false)
const versionLoading = ref(false)
const versionList = ref([])
const versionTemplate = ref(null)

async function openVersions(row) {
  versionTemplate.value = row
  versionDialogVisible.value = true
  versionLoading.value = true
  versionList.value = []
  try {
    const res = await getTemplateVersions(row.id)
    versionList.value = res.data || []
  } catch (e) {
    versionList.value = []
  } finally {
    versionLoading.value = false
  }
}

async function onRollback(version) {
  try {
    await ElMessageBox.confirm(
      `确认将模板回滚到版本 v${version.version} 吗？当前配置会自动保存为新版本快照。`,
      '版本回滚',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await rollbackTemplate(versionTemplate.value.id, version.version)
    ElMessage.success(`已回滚到版本 v${version.version}`)
    versionDialogVisible.value = false
    loadData()
    loadStats()
  } catch (e) {
    // ignore
  }
}

onMounted(() => {
  loadData()
  loadStats()
  loadEffectRanking()
})
</script>

<template>
  <div class="market-manage-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">MARKET TEMPLATES</span>
        <h1 class="std-page-title">营销模板管理</h1>
        <p class="std-page-lede">管理应用市场模板上架与审核</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增模板</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-stats-grid">
        <div class="std-stat-card">
          <span class="std-stat-label">模板总数</span>
          <span class="std-stat-value">{{ stats.total }}</span>
          <span class="std-stat-caption">Total</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">已发布</span>
          <span class="std-stat-value">{{ stats.published }}</span>
          <span class="std-stat-caption">Published</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">待审核</span>
          <span class="std-stat-value">{{ stats.pending }}</span>
          <span class="std-stat-caption">Pending</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">推荐数</span>
          <span class="std-stat-value">{{ stats.recommended }}</span>
          <span class="std-stat-caption">Recommended</span>
        </div>
      </div>

      <el-card v-if="effectRanking.length" class="effect-ranking-card" shadow="never">
        <template #header>
          <div class="effect-ranking-head">
            <span>模板效果榜</span>
            <span class="effect-ranking-sub">按真实内容转化/曝光排序</span>
          </div>
        </template>
        <el-table :data="effectRanking" size="small">
          <el-table-column type="index" label="#" width="50" />
          <el-table-column prop="templateName" label="模板" min-width="160" />
          <el-table-column prop="category" label="分类" width="100" />
          <el-table-column prop="contentCount" label="内容数" width="90" />
          <el-table-column prop="conversions" label="转化" width="90" />
          <el-table-column prop="impressions" label="曝光" width="100" />
          <el-table-column prop="useCount" label="使用次数" width="100" />
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openEffectDetail(row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-dialog v-model="effectDetailVisible" title="模板效果详情" width="560px">
        <el-descriptions
          v-if="effectDetail"
          v-loading="effectDetailLoading"
          :column="1"
          border
          size="small"
        >
          <el-descriptions-item v-for="[k, v] in effectDetailEntries" :key="k" :label="k">
            {{ v }}
          </el-descriptions-item>
        </el-descriptions>
      </el-dialog>

      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-select
            v-model="filter.category"
            placeholder="全部分类"
            clearable
            style="width: 160px"
            @change="handleFilter"
          >
            <el-option
              v-for="o in categoryOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
          <el-select
            v-model="filter.status"
            placeholder="全部状态"
            clearable
            style="width: 160px"
            @change="handleFilter"
          >
            <el-option
              v-for="o in statusOptions"
              :key="o.value"
              :value="o.value"
              :label="o.label"
            />
          </el-select>
          <el-input
            v-model="filter.keyword"
            placeholder="搜索名称或标签"
            clearable
            style="width: 240px"
            @keyup.enter="handleFilter"
            @clear="handleFilter"
          />
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="resetFilter">重置</el-button>
          <el-button type="primary" @click="handleFilter">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">模板列表</h3>
            <span class="std-table-count">共 {{ list.length }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="pagedList" stripe style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column label="模板名称" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="tpl-icon">{{ row.icon || '📦' }}</span>
              <span>{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="category" label="分类" width="100" align="center" />
          <el-table-column prop="author" label="作者" width="120" show-overflow-tooltip />
          <el-table-column label="状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType(row.status)">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="使用次数" width="110" align="center">
            <template #default="{ row }">
              <span class="num-cell">{{ row.useCount || 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column label="评分" width="100" align="center">
            <template #default="{ row }">
              <span class="num-cell">{{ Number(row.rating || 0).toFixed(1) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="推荐" width="90" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="boolNum(row.isRecommended)"
                @update:model-value="() => onToggleRecommend(row)"
              />
            </template>
          </el-table-column>
          <el-table-column prop="tags" label="标签" width="180" show-overflow-tooltip />
          <el-table-column label="操作" width="280" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button
                  v-if="row.status === 'published'"
                  link
                  type="warning"
                  @click="onAudit(row, 'rejected')"
                  >下架</el-button
                >
                <el-button v-else link type="success" @click="onAudit(row, 'published')"
                  >上架</el-button
                >
                <el-button link type="primary" @click="openVersions(row)">版本</el-button>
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
      v-model="versionDialogVisible"
      :title="`版本历史 · ${versionTemplate ? versionTemplate.name : ''}`"
      width="720px"
      class="std-dialog"
      destroy-on-close
    >
      <el-table v-loading="versionLoading" :data="versionList" size="small" stripe>
        <el-table-column prop="version" label="版本" width="80" align="center">
          <template #default="{ row }">v{{ row.version }}</template>
        </el-table-column>
        <el-table-column label="更新时间" width="180">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="updatedBy" label="操作人ID" width="110" align="center">
          <template #default="{ row }">{{ row.updatedBy || '-' }}</template>
        </el-table-column>
        <el-table-column prop="templateConfig" label="配置快照" min-width="220">
          <template #default="{ row }">{{ truncate(row.templateConfig, 80) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="onRollback(row)">回滚</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!versionLoading && !versionList.length" class="version-empty">
        暂无版本快照，编辑保存模板后会自动生成
      </div>
    </el-dialog>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增模板' : '编辑模板'"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px" class="std-form">
        <el-form-item label="模板名称" prop="name">
          <el-input
            v-model="form.name"
            placeholder="请输入模板名称"
            maxlength="128"
            show-word-limit
          />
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
        <el-form-item label="图标" prop="icon">
          <el-input v-model="form.icon" placeholder="输入 emoji 或图标名称，如 📕" maxlength="64" />
        </el-form-item>
        <el-form-item label="作者" prop="author">
          <el-input v-model="form.author" placeholder="作者名称" maxlength="64" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            placeholder="模板描述"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="标签" prop="tags">
          <el-input
            v-model="form.tags"
            placeholder="多个标签用逗号分隔，如: 小红书,种草,文案"
            maxlength="256"
          />
        </el-form-item>
        <el-form-item label="模板参数JSON" prop="templateConfig">
          <el-input
            v-model="form.templateConfig"
            type="textarea"
            :rows="8"
            placeholder='格式: {"module":"generate","params":{"platform":"xiaohongshu","topic":"..."}}'
          />
          <div class="form-tip">
            格式示例: {"module":"generate","params":{"platform":"xiaohongshu","topic":"..."}}
          </div>
        </el-form-item>
        <div class="form-tip" style="margin-bottom: 16px">
          新建模板默认进入待审核；上架或驳回请在列表中通过「审核」操作完成。
        </div>
        <el-form-item label="是否推荐" prop="isRecommended">
          <el-switch v-model="form.isRecommended" />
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
.market-manage-page {
  padding: 32px 8px 80px;
}

.tpl-icon {
  margin-right: 8px;
  font-size: 16px;
}

.num-cell {
  font-family: var(--ds-font-mono);
  font-weight: 600;
  color: var(--ds-text);
  font-variant-numeric: tabular-nums;
}

.form-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 4px;
  line-height: 1.5;
}

.effect-ranking-card {
  margin-bottom: 16px;
}
.effect-ranking-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  font-weight: 600;
}
.effect-ranking-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--ds-text-tertiary);
}

.version-empty {
  padding: 24px;
  text-align: center;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}
</style>
