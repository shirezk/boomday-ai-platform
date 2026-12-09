<script setup>
import { reactive, ref, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Loading } from '@element-plus/icons-vue'
import { runAdAgent, getAdAgentTask } from '../../api/video'
import { toHtml } from '../../utils/markdown'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import { downloadBlob, safeFileName } from '../../utils/download'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const router = useRouter()
const points = ref(null)
const agentLoading = ref(false)
const agentContent = ref('')
const agentStatusText = ref('')
// 失败/超时状态：保留最近一次成功结果，可一键重试
const agentError = ref('')
const currentTaskId = ref(null)
let pollTimer = null
// 刷新/离开页面后仍可恢复到任务轮询
const PENDING_TASK_KEY = 'ad_agent_pending_task'

const featureCost = ref(0)
const featureEnabled = ref(true)

const platformOptions = ['抖音', '快手', '小红书', '视频号', 'B站']
const marketingGoalOptions = ['提升转化', '品牌曝光', '新品推广', '清库存促销']
const durationOptions = [
  { label: '15 秒', value: 15 },
  { label: '30 秒', value: 30 },
  { label: '60 秒', value: 60 }
]

const agentForm = reactive({
  productName: '',
  category: '美妆个护',
  sellingPoints: '',
  targetAudience: '',
  price: '',
  platform: '抖音',
  marketingGoal: '提升转化',
  budget: '',
  duration: 30,
  extraRequirement: ''
})

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('video_ad_agent')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

onMounted(() => {
  fetchFeatureCost()
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
  // 恢复上次未完成的广告 Agent 任务
  try {
    const saved = JSON.parse(localStorage.getItem(PENDING_TASK_KEY) || 'null')
    if (saved && saved.taskId) {
      currentTaskId.value = saved.taskId
      agentLoading.value = true
      agentStatusText.value = 'Agent编排中...'
      pollTask(saved.taskId)
    }
  } catch (e) {}
})

useTemplatePrefill(agentForm, { fallbackField: 'extraRequirement' })

const clearPoll = () => {
  if (pollTimer) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

const extractContent = (task) => {
  if (!task || !task.results) return ''
  const textResult = task.results.find((r) => r.content)
  return textResult ? textResult.content : ''
}

const pollTask = (taskId, attempt = 0) => {
  const maxAttempts = 90
  pollTimer = setTimeout(async () => {
    if (currentTaskId.value !== taskId) return
    try {
      const task = await getAdAgentTask(taskId)
      if (task.status === 'SUCCESS') {
        agentContent.value = extractContent(task)
        agentLoading.value = false
        agentStatusText.value = ''
        agentError.value = ''
        try {
          localStorage.removeItem(PENDING_TASK_KEY)
        } catch (e) {}
        ElMessage.success('广告素材包生成完成，已保存到「任务历史」可随时回看')
        return
      }
      if (task.status === 'FAILED') {
        agentLoading.value = false
        agentStatusText.value = ''
        agentError.value = '生成失败：' + (task.errorMsg || '未知原因')
        try {
          localStorage.removeItem(PENDING_TASK_KEY)
        } catch (e) {}
        ElMessage.error(agentError.value)
        return
      }
      if (attempt >= maxAttempts) {
        // 超时收敛为失败态，保留最近一次成功结果
        agentLoading.value = false
        agentStatusText.value = ''
        agentError.value = '生成耗时较长，已停止等待，可到「任务历史」查看结果或重试'
        try {
          localStorage.removeItem(PENDING_TASK_KEY)
        } catch (e) {}
        ElMessage.warning(agentError.value)
        return
      }
      agentStatusText.value = `Agent编排中... (${attempt + 1})`
      pollTask(taskId, attempt + 1)
    } catch (e) {
      agentLoading.value = false
      agentStatusText.value = ''
      agentError.value = '查询任务状态失败，可到「任务历史」查看结果或重试'
      ElMessage.error(agentError.value)
    }
  }, 2000)
}

const onRunAdAgent = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!agentForm.productName.trim()) {
    ElMessage.warning('请输入产品名称')
    return
  }
  if (!agentForm.sellingPoints.trim()) {
    ElMessage.warning('请输入核心卖点')
    return
  }
  if (!agentForm.targetAudience.trim()) {
    ElMessage.warning('请输入目标人群')
    return
  }
  clearPoll()
  agentLoading.value = true
  // 生成前不清空旧结果，成功后替换，失败/超时保留上一版
  agentError.value = ''
  agentStatusText.value = '提交任务中...'
  try {
    const res = await runAdAgent({
      productName: agentForm.productName.trim(),
      category: agentForm.category.trim(),
      sellingPoints: agentForm.sellingPoints.trim(),
      targetAudience: agentForm.targetAudience.trim(),
      price: agentForm.price.trim(),
      platform: agentForm.platform,
      marketingGoal: agentForm.marketingGoal,
      budget: agentForm.budget.trim(),
      duration: agentForm.duration,
      extraRequirement: agentForm.extraRequirement.trim()
    })
    const taskId = res && res.taskId
    if (!taskId) {
      agentLoading.value = false
      agentStatusText.value = ''
      agentError.value = '任务提交失败，请重试'
      ElMessage.error(agentError.value)
      return
    }
    currentTaskId.value = taskId
    try {
      localStorage.setItem(PENDING_TASK_KEY, JSON.stringify({ taskId }))
    } catch (e) {}
    agentStatusText.value = 'Agent编排中...'
    pollTask(taskId)
  } catch (e) {
    agentLoading.value = false
    agentStatusText.value = ''
    agentError.value = e?.message || '提交失败'
    ElMessage.error(agentError.value)
  }
}

const copyAdCopy = async (text) => {
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动复制')
    }
  }
}

// 下载 Markdown 素材包，便于本地留存
const downloadAgentContent = () => {
  if (!agentContent.value) return
  const name = safeFileName(`${agentForm.productName || '广告'}-素材包`)
  downloadBlob(
    new Blob([agentContent.value], { type: 'text/markdown;charset=utf-8' }),
    `${name}.md`
  )
}

const goTaskHistory = () => {
  router.push('/history')
}

onBeforeUnmount(() => {
  currentTaskId.value = null
  clearPoll()
})
</script>

<template>
  <div class="ad-agent-page">
    <div class="page-header">
      <h1 class="page-title">🤖 广告素材生成 Agent</h1>
      <p class="page-subtitle">
        输入产品信息，AI自动完成 需求理解 → 创意策略 → 广告文案 → 脚本分镜 → 投放建议 全流程
      </p>
    </div>

    <el-row :gutter="20">
      <!-- 左侧表单 -->
      <el-col :xs="24" :lg="10">
        <el-card class="form-card" shadow="never">
          <el-form label-position="top" :model="agentForm">
            <el-form-item label="产品名称" required>
              <el-input v-model="agentForm.productName" placeholder="例如：玻尿酸精华水" />
            </el-form-item>
            <el-form-item label="品类">
              <el-input v-model="agentForm.category" placeholder="例如：美妆个护" />
            </el-form-item>
            <el-form-item label="核心卖点" required>
              <el-input
                v-model="agentForm.sellingPoints"
                type="textarea"
                :rows="2"
                placeholder="例如：深层补水,7天见效,敏感肌可用"
              />
            </el-form-item>
            <el-form-item label="目标人群" required>
              <el-input
                v-model="agentForm.targetAudience"
                placeholder="例如：18-30岁,追求性价比的年轻女性"
              />
            </el-form-item>
            <el-form-item label="价格（可选）">
              <el-input v-model="agentForm.price" placeholder="例如：129元" />
            </el-form-item>
            <div class="form-row">
              <el-form-item label="投放平台" class="flex-1">
                <el-select v-model="agentForm.platform" style="width: 100%">
                  <el-option v-for="p in platformOptions" :key="p" :label="p" :value="p" />
                </el-select>
              </el-form-item>
              <el-form-item label="营销目标" class="flex-1">
                <el-select v-model="agentForm.marketingGoal" style="width: 100%">
                  <el-option v-for="g in marketingGoalOptions" :key="g" :label="g" :value="g" />
                </el-select>
              </el-form-item>
            </div>
            <div class="form-row">
              <el-form-item label="投放预算（可选）" class="flex-1">
                <el-input v-model="agentForm.budget" placeholder="例如：日预算500元" />
              </el-form-item>
              <el-form-item label="视频时长" class="flex-1">
                <el-select v-model="agentForm.duration" style="width: 100%">
                  <el-option
                    v-for="d in durationOptions"
                    :key="d.value"
                    :label="d.label"
                    :value="d.value"
                  />
                </el-select>
              </el-form-item>
            </div>
            <el-form-item label="额外要求（可选）">
              <el-input
                v-model="agentForm.extraRequirement"
                type="textarea"
                :rows="2"
                placeholder="例如：突出限时优惠,风格年轻活泼"
              />
            </el-form-item>
            <el-form-item>
              <PointsEstimate
                :balance="points ?? 0"
                :cost="featureCost"
                :enabled="featureEnabled"
                feature-label="广告脚本"
              />
              <div style="display: flex; align-items: center; gap: 12px; width: 100%">
                <el-button
                  type="primary"
                  class="generate-btn"
                  size="large"
                  :loading="agentLoading"
                  :disabled="!featureEnabled"
                  @click="onRunAdAgent"
                >
                  {{ agentLoading ? 'Agent运行中...' : '🤖 启动广告Agent' }}
                </el-button>
              </div>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>

      <!-- 右侧结果 -->
      <el-col :xs="24" :lg="14">
        <div class="result-area">
          <!-- 失败/超时提示：保留最近一次成功结果，可直接重试 -->
          <div v-if="agentError" class="agent-error-card">
            <div class="agent-error-title">广告素材生成未完成</div>
            <div class="agent-error-msg">{{ agentError }}</div>
            <div v-if="currentTaskId" class="agent-task-line">任务 {{ currentTaskId }}</div>
            <div class="agent-error-actions">
              <el-button size="small" @click="goTaskHistory">去任务历史</el-button>
              <el-button type="primary" size="small" :loading="agentLoading" @click="onRunAdAgent"
                >重试</el-button
              >
            </div>
          </div>

          <div v-if="!agentContent && !agentLoading && !agentError" class="empty-wrap">
            <el-empty description="填写左侧产品信息，启动广告Agent" />
          </div>

          <div v-if="agentLoading" class="loading-wrap">
            <el-icon class="loading-icon is-loading"><Loading /></el-icon>
            <div class="loading-text">{{ agentStatusText || 'Agent编排中...' }}</div>
            <div class="loading-tip">
              Agent 正在串行完成：需求理解 → 创意策略 → 广告文案 → 脚本分镜 → 投放建议，约需 1-2
              分钟，请稍候
            </div>
          </div>

          <transition name="fade">
            <div v-if="agentContent && !agentLoading" class="agent-result-card">
              <div class="ag-header">
                <div class="ag-header-left">
                  <span class="ag-title">🤖 广告素材包</span>
                  <span v-if="currentTaskId" class="ag-task-id">任务 {{ currentTaskId }}</span>
                </div>
                <div class="ag-actions">
                  <el-button link type="primary" size="small" @click="copyAdCopy(agentContent)"
                    >复制全部</el-button
                  >
                  <el-button link type="primary" size="small" @click="downloadAgentContent"
                    >下载 Markdown</el-button
                  >
                  <el-button link size="small" @click="goTaskHistory">去任务历史</el-button>
                </div>
              </div>
              <div class="markdown-body" v-html="toHtml(agentContent)"></div>
            </div>
          </transition>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.ad-agent-page {
  max-width: 1280px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .ad-agent-page {
    padding: 24px 24px 60px;
  }
}

/* 标题区 */
.page-header {
  margin-bottom: 24px;
  padding: 24px 28px;
  border-radius: 16px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.12), rgba(184, 144, 66, 0.04));
  border: 1px solid rgba(212, 168, 87, 0.25);
}

.page-title {
  margin: 0 0 8px;
  font-size: 26px;
  font-weight: 800;
  color: #7a5a1e;
}

.page-subtitle {
  margin: 0;
  font-size: 14px;
  color: #9c8355;
  line-height: 1.7;
}

/* 表单卡片 */
.form-card {
  border-radius: 16px;
  border: 1px solid rgba(212, 168, 87, 0.25);
}

.form-card :deep(.el-form-item__label) {
  font-weight: 600;
  color: #7a5a1e;
}

.form-row {
  display: flex;
  gap: 14px;
}

.form-row .flex-1 {
  flex: 1;
}

.generate-btn {
  width: 100%;
  background: linear-gradient(135deg, #d4a857, #b89042);
  border: none;
  font-weight: 700;
}

.generate-btn:hover {
  background: linear-gradient(135deg, #dcb268, #c49a4c);
}

/* 结果区 */
.result-area {
  min-height: 400px;
}

.empty-wrap {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 400px;
  border-radius: 16px;
  border: 1px dashed rgba(212, 168, 87, 0.4);
  background: rgba(212, 168, 87, 0.03);
}

.loading-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 400px;
  border-radius: 16px;
  border: 1px dashed rgba(212, 168, 87, 0.4);
  background: rgba(212, 168, 87, 0.03);
  padding: 24px;
  text-align: center;
}

.loading-icon {
  font-size: 40px;
  color: #d4a857;
  margin-bottom: 16px;
}

.loading-text {
  font-size: 16px;
  font-weight: 700;
  color: #7a5a1e;
  margin-bottom: 10px;
}

.loading-tip {
  font-size: 13px;
  color: #9c8355;
  line-height: 1.7;
  max-width: 360px;
}

.markdown-body {
  font-size: 14px;
  line-height: 1.8;
  color: #3a3226;
  word-break: break-word;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3) {
  color: #7a5a1e;
  margin: 16px 0 10px;
}

.markdown-body :deep(table) {
  border-collapse: collapse;
  width: 100%;
  margin: 12px 0;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid rgba(212, 168, 87, 0.3);
  padding: 6px 10px;
  text-align: left;
}

.markdown-body :deep(th) {
  background: rgba(212, 168, 87, 0.1);
}

.markdown-body :deep(pre) {
  background: rgba(212, 168, 87, 0.06);
  padding: 12px;
  border-radius: 8px;
  overflow-x: auto;
}

.markdown-body :deep(code) {
  font-family: 'Courier New', monospace;
  font-size: 13px;
}

/* 广告Agent 结果卡片 */
.agent-result-card {
  padding: 20px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.06), rgba(212, 168, 87, 0.01));
  border: 1px solid rgba(212, 168, 87, 0.25);
  border-radius: 16px;
}

.agent-error-card {
  margin-bottom: 16px;
  padding: 18px 20px;
  background: #fff;
  border: 1px solid rgba(245, 87, 108, 0.35);
  border-radius: 16px;
}

.agent-error-title {
  font-size: 15px;
  font-weight: 700;
  color: #d94a5f;
  margin-bottom: 6px;
}

.agent-error-msg {
  font-size: 13px;
  line-height: 1.7;
  color: #5f5647;
  margin-bottom: 12px;
}

.agent-error-actions {
  display: flex;
  gap: 10px;
}

.agent-task-line {
  font-size: 12px;
  color: #9c8355;
  margin-bottom: 10px;
}

.ag-header-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.ag-task-id {
  font-size: 12px;
  color: #9c8355;
}

.ag-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.ag-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
  flex-wrap: wrap;
  gap: 8px;
}

.ag-title {
  font-size: 16px;
  font-weight: 700;
  color: #7a5a1e;
}

.ag-tags {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.ag-block {
  margin-bottom: 24px;
}

.ag-block:last-child {
  margin-bottom: 0;
}

.ag-block-title {
  font-size: 15px;
  font-weight: 700;
  color: #7a5a1e;
  margin-bottom: 14px;
  padding-bottom: 8px;
  border-bottom: 1px solid rgba(212, 168, 87, 0.25);
}

.ag-section {
  margin-bottom: 14px;
}

.ag-section:last-child {
  margin-bottom: 0;
}

.ag-label {
  font-size: 12px;
  font-weight: 700;
  color: #b89042;
  margin-bottom: 8px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.ag-text {
  font-size: 13px;
  color: #5f5647;
  line-height: 1.75;
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.7);
  border-radius: 8px;
  word-break: break-word;
}

.ag-text-en {
  font-family: 'Consolas', 'Monaco', monospace;
}

.ag-tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ag-copy-item {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
  padding: 12px 14px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid rgba(212, 168, 87, 0.2);
  border-radius: 10px;
}

.ag-copy-item:last-child {
  margin-bottom: 0;
}

.ag-copy-text {
  flex: 1;
  font-size: 13px;
  color: #5f5647;
  line-height: 1.75;
  word-break: break-word;
}

.ag-script {
  font-size: 13px;
  color: #5f5647;
  line-height: 1.85;
  padding: 14px 16px;
  background: rgba(255, 255, 255, 0.8);
  border-radius: 10px;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 400px;
  overflow-y: auto;
}

.ag-table {
  width: 100%;
}

.ag-table :deep(.cell) {
  font-size: 12px;
  line-height: 1.6;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.3s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

@media (max-width: 992px) {
  .ad-agent-page {
    padding: 20px 14px 36px;
  }
  .result-area {
    margin-top: 20px;
  }
}

@media (max-width: 768px) {
  .form-row {
    flex-direction: column;
    gap: 0;
  }
  .page-title {
    font-size: 22px;
  }
}
</style>
