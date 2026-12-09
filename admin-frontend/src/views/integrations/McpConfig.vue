<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  saveMcpConfig,
  testMcpConnection,
  listMcpTools,
  getMcpConfig,
  saveMcpTools
} from '../../api/mcp'

const defaultMcpUrl = 'https://aitoearn.cn/api/unified/mcp'
const defaultSseUrl = 'https://aitoearn.cn/api/unified/sse'

const form = reactive({
  mcpUrl: defaultMcpUrl,
  sseUrl: defaultSseUrl,
  apiKey: ''
})

const configLoaded = ref(false)
const configExists = ref(false)
const saveLoading = ref(false)
const testLoading = ref(false)
const toolsLoading = ref(false)

const expectedCapabilities = ref([
  { name: 'list_platforms', description: '获取 AiToEarn 支持的发布平台列表', enabled: 1 },
  { name: 'create_flow', description: '创建内容生成与发布流程', enabled: 1 },
  { name: 'publish_flow', description: '将已生成的流程内容发布到目标平台', enabled: 1 },
  { name: 'generate_content', description: '生成营销文本内容', enabled: 1 },
  { name: 'generate_image', description: '生成营销配图', enabled: 1 },
  { name: 'generate_video', description: '生成营销短视频', enabled: 1 },
  { name: 'get_task_list', description: '查询当前用户的任务列表', enabled: 1 },
  { name: 'accept_task', description: '领取指定任务', enabled: 1 }
])

const remoteTools = ref([])
const savingTools = ref(false)

// 远端工具优先；未拉取成功时展示预置能力，启停状态仍可保存到平台配置
const toolRows = computed(() =>
  remoteTools.value.length ? remoteTools.value : expectedCapabilities.value
)

function onToolToggle(row, val) {
  row.enabled = val ? 1 : 0
}

async function onSaveTools() {
  if (!configExists.value) {
    ElMessage.warning('请先保存配置再维护工具启停')
    return
  }
  savingTools.value = true
  try {
    await saveMcpTools(
      toolRows.value.map((t) => ({ name: t.name, description: t.description, enabled: t.enabled }))
    )
    ElMessage.success('工具启停状态已保存')
    await loadTools()
  } catch (e) {
  } finally {
    savingTools.value = false
  }
}

async function loadConfig() {
  try {
    const res = await getMcpConfig()
    const cfg = res.data
    if (cfg) {
      configExists.value = true
      form.mcpUrl = cfg.mcpUrl || defaultMcpUrl
      form.sseUrl = cfg.sseUrl || defaultSseUrl
      form.apiKey = ''
    } else {
      configExists.value = false
    }
    configLoaded.value = true
  } catch (e) {
    configLoaded.value = true
  }
}

async function onSave() {
  if (!form.mcpUrl) {
    ElMessage.warning('请填写 MCP 服务地址')
    return
  }
  if (!form.apiKey && !configExists.value) {
    ElMessage.warning('首次配置请填写 API Key')
    return
  }
  saveLoading.value = true
  try {
    await saveMcpConfig({
      mcpUrl: form.mcpUrl,
      sseUrl: form.sseUrl,
      apiKey: form.apiKey
    })
    ElMessage.success('配置已保存')
    configExists.value = true
    form.apiKey = ''
    await loadConfig()
  } catch (e) {
  } finally {
    saveLoading.value = false
  }
}

async function onTest() {
  if (!configExists.value) {
    ElMessage.warning('请先保存配置再测试连接')
    return
  }
  testLoading.value = true
  try {
    const res = await testMcpConnection()
    const data = res.data
    if (data && data.ok) {
      ElMessage.success(data.message || '连接成功')
      if (data.tools && data.tools.length > 0) {
        remoteTools.value = data.tools
      }
    } else {
      ElMessage.error((data && data.message) || '连接失败')
    }
  } catch (e) {
  } finally {
    testLoading.value = false
  }
}

async function loadTools() {
  if (!configExists.value) {
    ElMessage.warning('请先保存配置再加载工具列表')
    return
  }
  toolsLoading.value = true
  try {
    const res = await listMcpTools()
    remoteTools.value = res.data || []
  } catch (e) {
  } finally {
    toolsLoading.value = false
  }
}

onMounted(async () => {
  await loadConfig()
  if (configExists.value) {
    loadTools()
  }
})
</script>

<template>
  <div class="mcp-config-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">MCP Integration</span>
        <h1 class="std-page-title">MCP 集成</h1>
        <p class="std-page-lede">
          平台级 AiToEarn MCP 配置，所有管理员共享；工具启停状态保存后立即生效
        </p>
      </div>
      <div class="std-page-head-right">
        <span class="std-tag" :class="configExists ? 'success' : 'warning'">
          {{ configExists ? '已配置' : '未配置' }}
        </span>
      </div>
    </header>

    <section class="std-section">
      <div class="std-section-head">
        <span class="std-section-num">01</span>
        <h2 class="std-section-title">服务配置</h2>
        <span class="std-section-sub">Service Configuration</span>
      </div>
      <div class="config-form-card">
        <el-form :model="form" class="std-form">
          <div class="form-item-row">
            <div class="form-item-label">
              <span class="form-item-name">MCP 服务地址</span>
              <span class="form-item-en">MCP SERVICE URL</span>
            </div>
            <div class="form-item-control">
              <el-input v-model="form.mcpUrl" placeholder="请输入 MCP 服务地址" clearable />
            </div>
          </div>
          <div class="form-item-row">
            <div class="form-item-label">
              <span class="form-item-name">SSE 服务地址</span>
              <span class="form-item-en">SSE SERVICE URL</span>
            </div>
            <div class="form-item-control">
              <el-input v-model="form.sseUrl" placeholder="请输入 SSE 服务地址（可空）" clearable />
            </div>
          </div>
          <div class="form-item-row">
            <div class="form-item-label">
              <span class="form-item-name">API Key</span>
              <span class="form-item-en">API KEY</span>
            </div>
            <div class="form-item-control">
              <el-input
                v-model="form.apiKey"
                type="password"
                show-password
                :placeholder="configExists ? '留空则不修改' : '请输入 AiToEarn API Key'"
              />
            </div>
          </div>
          <div class="form-item-actions">
            <el-button type="primary" :loading="saveLoading" @click="onSave"> 保存配置 </el-button>
            <el-button :loading="testLoading" @click="onTest"> 测试连接 </el-button>
          </div>
        </el-form>
      </div>
    </section>

    <section class="std-section">
      <div class="std-section-head">
        <span class="std-section-num">02</span>
        <h2 class="std-section-title">已支持的能力</h2>
        <span class="std-section-sub">
          <el-button link type="primary" :loading="toolsLoading" @click="loadTools">
            刷新工具列表
          </el-button>
          <el-button
            link
            type="primary"
            :loading="savingTools"
            :disabled="!configExists"
            @click="onSaveTools"
            >保存启停</el-button
          >
        </span>
      </div>
      <div class="std-table-card">
        <el-table v-loading="toolsLoading" :data="toolRows" style="width: 100%">
          <el-table-column prop="name" label="能力名称" width="240">
            <template #default="{ row }">
              <span class="cap-name">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="description" label="能力描述" />
          <el-table-column label="启用" width="120" align="center">
            <template #header>
              <span class="table-header-label">ENABLED</span>
            </template>
            <template #default="{ row }">
              <el-switch
                :model-value="Number(row.enabled) === 1"
                :disabled="!configExists"
                @change="(val) => onToolToggle(row, val)"
              />
            </template>
          </el-table-column>
        </el-table>
      </div>
    </section>
  </div>
</template>

<style scoped>
.mcp-config-page {
  max-width: 100%;
  padding: 0;
}

.config-form-card {
  background: #fff;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  overflow: hidden;
}

.std-form {
  padding: 0;
}

.form-item-row {
  display: flex;
  align-items: center;
  padding: 18px 24px;
  border-bottom: 1px solid var(--ds-border-light);
  gap: 24px;
}

.form-item-row:last-of-type {
  border-bottom: none;
}

.form-item-label {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 180px;
  flex-shrink: 0;
}

.form-item-name {
  font-size: 14px;
  font-weight: 500;
  color: var(--ds-text);
  font-family: var(--ds-font-body);
}

.form-item-en {
  font-size: 10px;
  letter-spacing: 0.15em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.form-item-control {
  flex: 1;
  min-width: 0;
}

.form-item-control :deep(.el-input) {
  max-width: 480px;
}

.form-item-actions {
  display: flex;
  gap: 12px;
  padding: 20px 24px;
  border-top: 1px solid var(--ds-border-light);
  background: #fafaf7;
}

.cap-name {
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

@media (max-width: 768px) {
  .form-item-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
    padding: 16px;
  }

  .form-item-label {
    min-width: 0;
  }

  .form-item-control {
    width: 100%;
  }

  .form-item-control :deep(.el-input) {
    max-width: 100%;
  }

  .form-item-actions {
    padding: 16px;
  }

  .form-item-actions .el-button {
    flex: 1;
  }
}
</style>
