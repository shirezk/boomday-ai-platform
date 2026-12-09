<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteWorkflow, listWorkflows, runWorkflow } from '../../api/workflow'
import { formatDateTime } from '../../utils/datetime'

const loading = ref(false)
const runningId = ref(null)
const workflows = ref([])

const MODULE_LABELS = {
  marketing: '营销内容',
  video_agent: '视频 Agent',
  video_studio: '视频工作台',
  xhs_studio: '小红书工作台',
  wechat: '公众号'
}

const moduleLabel = (module) => MODULE_LABELS[module] || module || '通用'

const load = async () => {
  loading.value = true
  try {
    workflows.value = (await listWorkflows()) || []
  } catch (e) {
    workflows.value = []
  } finally {
    loading.value = false
  }
}

const handleRun = async (item) => {
  try {
    await ElMessageBox.confirm(
      '运行工作流会重新生成内容并重新扣费，确认继续？',
      '运行工作流',
      { type: 'warning', confirmButtonText: '运行', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  runningId.value = item.id
  try {
    await runWorkflow(item.id)
    ElMessage.success('已提交生成任务')
  } catch (e) {
    // 拦截器已提示
  } finally {
    runningId.value = null
  }
}

const handleDelete = async (item) => {
  try {
    await ElMessageBox.confirm(`确认删除工作流「${item.name}」？`, '删除工作流', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
    await deleteWorkflow(item.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    // 取消或失败
  }
}

onMounted(load)
</script>

<template>
  <div class="workflow-page">
    <div class="page-header">
      <div>
        <h1 class="page-title">工作流模板</h1>
        <p class="page-desc">从任务历史保存工作流，一键复用品牌、平台与生成参数</p>
      </div>
    </div>

    <el-alert
      class="page-tip"
      type="info"
      :closable="false"
      show-icon
      title="从任务历史保存工作流"
      description="在任务历史中选择一条已完成任务，即可将其生成参数保存为工作流模板。"
    />

    <div v-loading="loading" class="workflow-grid">
      <div v-for="item in workflows" :key="item.id" class="workflow-card">
        <div class="card-head">
          <div class="card-name">{{ item.name }}</div>
          <el-tag v-if="item.platform" size="small" effect="plain">{{ item.platform }}</el-tag>
        </div>
        <p v-if="item.description" class="card-desc">{{ item.description }}</p>
        <div class="card-meta">
          <span><span class="meta-label">模块</span>{{ moduleLabel(item.module) }}</span>
          <span><span class="meta-label">创建</span>{{ formatDateTime(item.createdAt, '-') }}</span>
        </div>
        <div class="card-actions">
          <el-button
            text
            size="small"
            type="danger"
            :disabled="runningId === item.id"
            @click="handleDelete(item)"
          >
            删除
          </el-button>
          <el-button
            type="primary"
            size="small"
            :loading="runningId === item.id"
            @click="handleRun(item)"
          >
            运行
          </el-button>
        </div>
      </div>

      <div v-if="!loading && !workflows.length" class="empty-card">
        <el-empty description="还没有工作流模板，去任务历史中保存一条吧" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.workflow-page {
  max-width: 1280px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .workflow-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .workflow-page {
    padding: 20px 16px 48px;
  }
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}

.page-title {
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  margin: 0 0 8px;
}

.page-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary, #9a9483);
  margin: 0;
}

.page-tip {
  margin-bottom: 20px;
}

.workflow-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
  min-height: 120px;
}

.workflow-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 14px;
  padding: 18px;
  box-shadow: var(--ds-shadow, 0 1px 2px rgba(26, 24, 20, 0.04));
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.card-name {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-desc {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b6456);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 13px;
  color: var(--ds-text-secondary, #6b6456);
}

.meta-label {
  display: inline-block;
  min-width: 36px;
  color: var(--ds-text-tertiary, #9a9483);
}

.card-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: auto;
}

.empty-card {
  grid-column: 1 / -1;
  padding: 24px;
  border: 1px dashed var(--ds-border, #ebe5d6);
  border-radius: 14px;
}
</style>
