<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, VideoPlay } from '@element-plus/icons-vue'
import {
  createWorkflowTemplate,
  getWorkflowTemplate,
  getWorkflowTemplateStats,
  listWorkflowTemplates,
  offlineWorkflowTemplate,
  publishWorkflowTemplate,
  rollbackWorkflowTemplate,
  saveWorkflowTemplate,
  toggleWorkflowTemplate,
  updateWorkflowTemplateGray
} from '../../api/workflowAgent'

const loading = ref(false)
const list = ref([])
const keyword = ref('')
const statusFilter = ref('')

const createVisible = ref(false)
const createLoading = ref(false)
const createForm = reactive({
  mode: 'base',
  code: '',
  name: '',
  category: 'content',
  goal: 'grow',
  description: '',
  estimatedSeconds: 120,
  baseCode: 'xhs_note_pack',
  definitionJson: '',
  remark: ''
})

const editVisible = ref(false)
const editLoading = ref(false)
const editCode = ref('')
const detail = ref(null)
const editForm = reactive({
  name: '',
  category: '',
  goal: '',
  description: '',
  estimatedSeconds: 120,
  definitionJson: '',
  remark: ''
})
const jsonError = ref('')

const definitionPreview = computed(() => {
  try {
    const def = JSON.parse(editForm.definitionJson || '{}')
    const fields = Array.isArray(def.inputSchema) ? def.inputSchema : []
    const steps = Array.isArray(def.steps) ? def.steps : []
    return {
      fields: fields.map((field) => ({
        key: field.key,
        label: field.label || field.key,
        type: field.type || 'text',
        required: !!field.required
      })),
      steps: steps.map((step, index) => ({
        seq: index + 1,
        key: step.key,
        name: step.name || step.key,
        type: step.type,
        optional: !!step.optional
      }))
    }
  } catch (e) {
    return null
  }
})

const grayVisible = ref(false)
const grayForm = reactive({ grayJson: '', sortWeight: 0 })

const statsVisible = ref(false)
const stats = ref(null)
const statsCode = ref('')

const BUILT_IN_CODES = [
  { value: 'xhs_note_pack', label: '小红书图文种草包' },
  { value: 'douyin_product_video', label: '抖音短视频带货包' },
  { value: 'wechat_article_pack', label: '公众号推文包' },
  { value: 'ecommerce_launch_pack', label: '电商上新包' },
  { value: 'brand_weekly_pack', label: '品牌周更包' }
]

const STATUS_META = {
  draft: { label: '草稿', type: 'info' },
  published: { label: '已发布', type: 'success' },
  offline: { label: '已下线', type: 'danger' }
}

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return list.value.filter((item) => {
    if (statusFilter.value && item.status !== statusFilter.value) return false
    if (!kw) return true
    return `${item.code} ${item.name}`.toLowerCase().includes(kw)
  })
})

const load = async () => {
  loading.value = true
  try {
    const res = await listWorkflowTemplates()
    list.value = res.data || []
  } catch (e) {
    ElMessage.error(e.message || '模板列表加载失败')
  } finally {
    loading.value = false
  }
}

const resetCreate = () => {
  Object.assign(createForm, {
    mode: 'base',
    code: '',
    name: '',
    category: 'content',
    goal: 'grow',
    description: '',
    estimatedSeconds: 120,
    baseCode: 'xhs_note_pack',
    definitionJson: '',
    remark: ''
  })
}

const openCreate = () => {
  resetCreate()
  createVisible.value = true
}

const submitCreate = async () => {
  if (!createForm.code || !createForm.name) {
    ElMessage.warning('请填写编码与名称')
    return
  }
  createLoading.value = true
  try {
    const payload = {
      code: createForm.code,
      name: createForm.name,
      category: createForm.category,
      goal: createForm.goal,
      description: createForm.description,
      estimatedSeconds: createForm.estimatedSeconds,
      remark: createForm.remark
    }
    if (createForm.mode === 'base') {
      payload.baseCode = createForm.baseCode
    } else {
      JSON.parse(createForm.definitionJson)
      payload.definitionJson = createForm.definitionJson
    }
    await createWorkflowTemplate(payload)
    ElMessage.success('模板草稿已创建')
    createVisible.value = false
    await load()
    await openEdit(createForm.code)
  } catch (e) {
    ElMessage.error(e.message || '创建失败')
  } finally {
    createLoading.value = false
  }
}

const openEdit = async (rowOrCode) => {
  const code = typeof rowOrCode === 'string' ? rowOrCode : rowOrCode.code
  editVisible.value = true
  editLoading.value = true
  editCode.value = code
  detail.value = null
  jsonError.value = ''
  try {
    const res = await getWorkflowTemplate(code)
    detail.value = res.data
    const template = detail.value.template || {}
    Object.assign(editForm, {
      name: template.name || '',
      category: template.category || '',
      goal: template.goal || '',
      description: template.description || '',
      estimatedSeconds: template.estimatedSeconds || 120,
      definitionJson: detail.value.definitionJson || '',
      remark: ''
    })
  } catch (e) {
    ElMessage.error(e.message || '模板详情加载失败')
    editVisible.value = false
  } finally {
    editLoading.value = false
  }
}

const validateJson = () => {
  try {
    JSON.parse(editForm.definitionJson)
    jsonError.value = ''
    ElMessage.success('JSON 格式正确')
    return true
  } catch (e) {
    jsonError.value = e.message
    return false
  }
}

const saveDraft = async () => {
  if (!validateJson()) return
  editLoading.value = true
  try {
    const res = await saveWorkflowTemplate(editCode.value, {
      name: editForm.name,
      category: editForm.category,
      goal: editForm.goal,
      description: editForm.description,
      estimatedSeconds: editForm.estimatedSeconds,
      definitionJson: editForm.definitionJson,
      remark: editForm.remark
    })
    detail.value = res.data
    ElMessage.success('草稿已保存为新版本')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    editLoading.value = false
  }
}

const publish = async (version) => {
  try {
    await ElMessageBox.confirm(`确认发布版本 v${version}？发布后新运行将使用该版本。`, '发布模板', {
      type: 'warning',
      confirmButtonText: '发布',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    const res = await publishWorkflowTemplate(editCode.value, version)
    detail.value = res.data
    ElMessage.success('已发布')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '发布失败')
  }
}

const online = async (row) => {
  try {
    await publishWorkflowTemplate(row.code, row.publishedVersion)
    ElMessage.success('已重新上线')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '上线失败')
  }
}

const offline = async (row) => {
  try {
    await ElMessageBox.confirm('下线后新运行会被阻断，已创建的运行会继续使用快照执行。', '下线模板', {
      type: 'warning',
      confirmButtonText: '下线',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    await offlineWorkflowTemplate(row.code)
    ElMessage.success('已下线')
    await load()
    if (editVisible.value && editCode.value === row.code) {
      await openEdit(row.code)
    }
  } catch (e) {
    ElMessage.error(e.message || '下线失败')
  }
}

const rollback = async (version) => {
  try {
    await ElMessageBox.confirm(`确认回滚到 v${version.version}？`, '版本回滚', {
      type: 'warning',
      confirmButtonText: '回滚',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    const res = await rollbackWorkflowTemplate(editCode.value, version.version)
    detail.value = res.data
    ElMessage.success(`已回滚到 v${version.version}`)
    await load()
  } catch (e) {
    ElMessage.error(e.message || '回滚失败')
  }
}

const toggleEnabled = async (row, enabled) => {
  try {
    await toggleWorkflowTemplate(row.code, enabled)
    row.enabled = enabled
    ElMessage.success(enabled ? '已开启' : '已熔断停用')
  } catch (e) {
    row.enabled = !enabled
    ElMessage.error(e.message || '操作失败')
  }
}

const openGray = (row) => {
  grayForm.grayJson = row.grayJson || ''
  grayForm.sortWeight = row.sortWeight || 0
  editCode.value = row.code
  grayVisible.value = true
}

const saveGray = async () => {
  if (grayForm.grayJson) {
    try {
      JSON.parse(grayForm.grayJson)
    } catch (e) {
      ElMessage.error('灰度规则必须是合法 JSON')
      return
    }
  }
  try {
    await updateWorkflowTemplateGray(editCode.value, {
      grayJson: grayForm.grayJson,
      sortWeight: grayForm.sortWeight
    })
    ElMessage.success('灰度与排序已更新')
    grayVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  }
}

const openStats = async (row) => {
  statsCode.value = row.code
  try {
    const res = await getWorkflowTemplateStats(row.code)
    stats.value = res.data
    statsVisible.value = true
  } catch (e) {
    ElMessage.error(e.message || '监控数据加载失败')
  }
}

const timeText = (value) => (value ? String(value).replace('T', ' ').slice(0, 19) : '-')

onMounted(load)
</script>

<template>
  <div class="workflow-admin">
    <header class="page-header">
      <div>
        <h1>一站式工作流模板</h1>
        <p>配置模板、发布版本、灰度与运行监控，无需发版即可上线新工作流</p>
      </div>
      <div class="header-actions">
        <el-button :icon="Refresh" plain @click="load">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openCreate">新建模板</el-button>
      </div>
    </header>

    <div class="filters">
      <el-input v-model="keyword" placeholder="搜索编码或名称" clearable style="width: 220px" />
      <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 140px">
        <el-option label="草稿" value="draft" />
        <el-option label="已发布" value="published" />
        <el-option label="已下线" value="offline" />
      </el-select>
    </div>

    <el-table v-loading="loading" :data="filtered" stripe>
      <el-table-column prop="code" label="模板编码" min-width="170" />
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="(STATUS_META[row.status] || {}).type || 'info'">
            {{ (STATUS_META[row.status] || {}).label || row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="版本" width="90">
        <template #default="{ row }">v{{ row.publishedVersion || '-' }}</template>
      </el-table-column>
      <el-table-column label="来源" width="90">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.builtIn ? '内置' : '自定义' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="熔断" width="90">
        <template #default="{ row }">
          <el-switch
            :model-value="row.enabled"
            @change="(value) => toggleEnabled(row, value)"
          />
        </template>
      </el-table-column>
      <el-table-column prop="runCount" label="运行数" width="90" />
      <el-table-column label="成功率" width="100">
        <template #default="{ row }">{{ row.successRate || 0 }}%</template>
      </el-table-column>
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">{{ timeText(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button text @click="openStats(row)">监控</el-button>
          <el-button text @click="openGray(row)">灰度</el-button>
          <el-button
            v-if="row.status !== 'offline'"
            text
            type="danger"
            @click="offline(row)"
          >
            下线
          </el-button>
          <el-button
            v-else
            text
            type="success"
            @click="online(row)"
          >
            重新上线
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="createVisible" title="新建工作流模板" width="720px">
      <el-form label-position="top">
        <div class="form-grid">
          <el-form-item label="模板编码" required>
            <el-input v-model="createForm.code" placeholder="小写字母开头，如 my_workflow" />
          </el-form-item>
          <el-form-item label="模板名称" required>
            <el-input v-model="createForm.name" placeholder="展示给用户的名称" />
          </el-form-item>
          <el-form-item label="分类">
            <el-select v-model="createForm.category" style="width: 100%">
              <el-option label="图文内容" value="content" />
              <el-option label="短视频" value="video" />
              <el-option label="电商" value="ecommerce" />
            </el-select>
          </el-form-item>
          <el-form-item label="目标">
            <el-select v-model="createForm.goal" style="width: 100%">
              <el-option label="涨粉" value="grow" />
              <el-option label="带货" value="sell" />
              <el-option label="发文" value="publish" />
              <el-option label="上新" value="launch" />
              <el-option label="做视频" value="video" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="一句话价值主张">
          <el-input v-model="createForm.description" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="参考耗时（秒）">
          <el-input-number v-model="createForm.estimatedSeconds" :min="30" :step="30" />
        </el-form-item>
        <el-form-item label="定义来源">
          <el-radio-group v-model="createForm.mode">
            <el-radio-button value="base">复制内置模板</el-radio-button>
            <el-radio-button value="json">粘贴 JSON 定义</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="createForm.mode === 'base'" label="基础模板">
          <el-select v-model="createForm.baseCode" style="width: 100%">
            <el-option v-for="item in BUILT_IN_CODES" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="模板定义 JSON">
          <el-input v-model="createForm.definitionJson" type="textarea" :rows="12" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="submitCreate">创建草稿</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑工作流模板" width="960px" top="5vh">
      <div v-loading="editLoading">
        <div class="edit-head">
          <div>
            <strong>{{ editCode }}</strong>
            <el-tag v-if="detail?.template" size="small" :type="(STATUS_META[detail.template.status] || {}).type">
              {{ (STATUS_META[detail.template.status] || {}).label || detail.template.status }}
            </el-tag>
          </div>
          <el-button :icon="VideoPlay" type="primary" plain @click="openStats(detail.template)">运行监控</el-button>
        </div>

        <div class="form-grid">
          <el-form-item label="名称">
            <el-input v-model="editForm.name" />
          </el-form-item>
          <el-form-item label="分类">
            <el-input v-model="editForm.category" />
          </el-form-item>
          <el-form-item label="目标">
            <el-input v-model="editForm.goal" />
          </el-form-item>
          <el-form-item label="参考耗时（秒）">
            <el-input-number v-model="editForm.estimatedSeconds" :min="30" :step="30" />
          </el-form-item>
        </div>
        <el-form-item label="价值主张">
          <el-input v-model="editForm.description" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="模板定义 JSON">
          <el-input v-model="editForm.definitionJson" type="textarea" :rows="14" class="json-editor" />
          <p v-if="jsonError" class="json-error">{{ jsonError }}</p>
        </el-form-item>
        <div v-if="definitionPreview" class="definition-preview">
          <div class="preview-block">
            <h4>输入字段（{{ definitionPreview.fields.length }}）</h4>
            <div v-if="definitionPreview.fields.length" class="preview-tags">
              <el-tag
                v-for="field in definitionPreview.fields"
                :key="field.key"
                size="small"
                effect="plain"
              >
                {{ field.label }}{{ field.required ? ' *' : '' }} · {{ field.type }}
              </el-tag>
            </div>
            <p v-else class="preview-empty">未声明输入字段</p>
          </div>
          <div class="preview-block">
            <h4>步骤预览（{{ definitionPreview.steps.length }}）</h4>
            <div v-if="definitionPreview.steps.length" class="preview-steps">
              <div v-for="step in definitionPreview.steps" :key="step.key" class="preview-step">
                <span class="preview-seq">{{ step.seq }}</span>
                <span class="preview-name">{{ step.name }}</span>
                <el-tag size="small" effect="plain">{{ step.type }}</el-tag>
                <el-tag v-if="step.optional" size="small" type="info">可选</el-tag>
              </div>
            </div>
            <p v-else class="preview-empty">未声明执行步骤</p>
          </div>
        </div>
        <el-form-item label="版本说明">
          <el-input v-model="editForm.remark" placeholder="本次修改内容" />
        </el-form-item>

        <div class="version-head">
          <h3>版本记录</h3>
          <div>
            <el-button size="small" @click="validateJson">校验 JSON</el-button>
            <el-button size="small" type="primary" @click="saveDraft">保存草稿</el-button>
            <el-button
              size="small"
              type="success"
              :disabled="!detail?.versions?.length"
              @click="publish(detail?.versions?.[0]?.version)"
            >
              发布最新版本
            </el-button>
          </div>
        </div>
        <el-table :data="detail?.versions || []" size="small" max-height="220">
          <el-table-column prop="version" label="版本" width="80">
            <template #default="{ row }">v{{ row.version }}</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column prop="remark" label="说明" />
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ row.createdAt || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="160">
            <template #default="{ row }">
              <el-button v-if="row.status === 'draft'" text type="primary" @click="publish(row.version)">
                发布
              </el-button>
              <el-button
                v-if="row.status === 'archived'"
                text
                type="warning"
                @click="rollback(row)"
              >
                回滚
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-dialog>

    <el-dialog v-model="grayVisible" title="灰度与排序" width="620px">
      <el-form label-position="top">
        <el-form-item label="灰度规则 JSON">
          <el-input
            v-model="grayForm.grayJson"
            type="textarea"
            :rows="7"
            placeholder='例如：{"userTail":["0","1"],"memberLevels":["gold"],"channels":["app"]}'
          />
        </el-form-item>
        <el-form-item label="推荐排序权重（越大越靠前）">
          <el-input-number v-model="grayForm.sortWeight" :min="0" :max="10000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="grayVisible = false">取消</el-button>
        <el-button type="primary" @click="saveGray">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="statsVisible" title="运行监控" width="760px">
      <template v-if="stats">
        <div class="stats-grid">
          <div class="stat-card"><span>运行数</span><strong>{{ stats.runCount }}</strong></div>
          <div class="stat-card"><span>成功率</span><strong>{{ stats.successRate }}%</strong></div>
          <div class="stat-card"><span>步骤失败率</span><strong>{{ stats.stepFailureRate }}%</strong></div>
          <div class="stat-card"><span>平均耗时</span><strong>{{ Math.round((stats.avgDurationMs || 0) / 1000) }}s</strong></div>
          <div class="stat-card"><span>P95 耗时</span><strong>{{ Math.round((stats.p95DurationMs || 0) / 1000) }}s</strong></div>
          <div class="stat-card"><span>积分消耗</span><strong>{{ stats.pointsConsumed }}</strong></div>
        </div>
        <el-table :data="stats.stepStats" size="small" max-height="260">
          <el-table-column prop="stepKey" label="步骤" />
          <el-table-column prop="total" label="次数" width="100" />
          <el-table-column prop="failed" label="失败" width="100" />
          <el-table-column label="失败率" width="120">
            <template #default="{ row }">{{ row.failureRate }}%</template>
          </el-table-column>
        </el-table>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.workflow-admin {
  padding: 24px;
}
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.page-header h1 {
  margin: 0 0 6px;
  font-size: 24px;
}
.page-header p {
  margin: 0;
  color: #6b7280;
  font-size: 13px;
}
.header-actions {
  display: flex;
  gap: 8px;
}
.filters {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}
.edit-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.edit-head strong {
  margin-right: 8px;
}
.json-editor :deep(textarea) {
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
}
.json-error {
  margin: 4px 0 0;
  color: #dc2626;
  font-size: 12px;
}
.definition-preview {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 8px;
}
.preview-block {
  padding: 10px 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fafafa;
}
.preview-block h4 {
  margin: 0 0 8px;
  font-size: 13px;
}
.preview-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.preview-steps {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 180px;
  overflow: auto;
}
.preview-step {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}
.preview-seq {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: #e5e7eb;
  color: #4b5563;
  font-size: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.preview-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.preview-empty {
  margin: 0;
  color: #9ca3af;
  font-size: 12px;
}
.version-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 16px 0 8px;
}
.version-head h3 {
  margin: 0;
  font-size: 15px;
}
.stats-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}
.stat-card {
  padding: 14px;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.stat-card span {
  color: #9ca3af;
  font-size: 12px;
}
.stat-card strong {
  font-size: 20px;
}
@media (max-width: 720px) {
  .page-header {
    flex-direction: column;
  }
  .form-grid,
  .stats-grid {
    grid-template-columns: 1fr;
  }
}
</style>
