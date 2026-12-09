<script setup>
import { onMounted, ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { meetingTranscribe, meetingSummary, meetingTodos } from '../../api/office'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { downloadBlob, safeFileName } from '../../utils/download'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const { requireFeature } = useFeaturePermission()
const ACCEPT_EXT = ['mp3', 'wav']
const MAX_SIZE = 50 * 1024 * 1024

// 步骤控制
const activeStep = ref(0)

// 音频上传
const audioFile = ref(null)
const fileName = ref('')
const fileSize = ref(0)
const isDragging = ref(false)
const uploadProgress = ref(0)
const transcribing = ref(false)

// 转写文本
const transcript = ref('')
// 是否已完成转写（用于保持编辑区常显，避免用户清空文本后编辑框消失）
const transcriptReady = ref(false)
const inputMode = ref('upload') // upload | paste
const asrLanguage = ref('auto') // auto | zh | en

// 任务历史/市场模板回填：把 prompt/topic/text 等参数写入转写文本框
useTemplatePrefill(
  { transcript },
  {
    mapping: {
      prompt: 'transcript',
      userPrompt: 'transcript',
      imagePrompt: 'transcript',
      topic: 'transcript',
      hotTopic: 'transcript',
      brand: 'transcript',
      text: 'transcript',
      platform: '__ignore__'
    }
  }
)

// 结果
const loading = ref(false)
const summaryResult = ref(null)
const todosResult = ref(null)

const points = ref(null)
const featureCosts = ref({})

const featureCost = ref(0)
const featureEnabled = ref(true)

const summaryCost = computed(() => featureCosts.value['office_meeting_summary'] || 0)
const todosCost = computed(() => featureCosts.value['office_meeting_todos'] || 0)
const currentCost = computed(() => {
  if (summaryResult.value || todosResult.value) {
    return Math.max(summaryCost.value, todosCost.value)
  }
  return summaryCost.value
})
const currentFeatureLabel = computed(() => {
  if (summaryResult.value && todosResult.value) return '会议纪要+待办提取'
  if (todosResult.value) return '待办提取'
  return '会议纪要'
})
const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('office_meeting_summary')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

onMounted(() => {
  fetchPoints()
  fetchFeatureCost()
  getFeaturePoints()
    .then((list) => {
      const map = {}
      const arr = list || []
      arr.forEach((f) => {
        map[f.featureCode] = f.pointsCost
      })
      featureCosts.value = map
    })
    .catch(() => {})
})

const formatSize = (bytes) => {
  if (!bytes && bytes !== 0) return '-'
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / 1024 / 1024).toFixed(2) + ' MB'
}

const validateFile = (file) => {
  if (!file) return false
  const ext = file.name.split('.').pop().toLowerCase()
  if (!ACCEPT_EXT.includes(ext)) {
    ElMessage.error('音频格式仅支持 wav 和 mp3，请转换后重试')
    return false
  }
  if (file.size > MAX_SIZE) {
    ElMessage.error('文件大小不能超过 50MB')
    return false
  }
  return true
}

const setFile = (file) => {
  if (!validateFile(file)) return
  audioFile.value = file
  fileName.value = file.name
  fileSize.value = file.size
  transcript.value = ''
  transcriptReady.value = false
  summaryResult.value = null
  todosResult.value = null
  uploadProgress.value = 0
}

const handleFileChange = (uploadFile) => {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (file) setFile(file)
}

const handleDrop = (e) => {
  e.preventDefault()
  isDragging.value = false
  const file = e.dataTransfer.files && e.dataTransfer.files[0]
  if (file) setFile(file)
}

const handleDragover = (e) => {
  e.preventDefault()
  isDragging.value = true
}

const handleDragleave = (e) => {
  e.preventDefault()
  isDragging.value = false
}

const handleRemoveFile = () => {
  audioFile.value = null
  fileName.value = ''
  fileSize.value = 0
  uploadProgress.value = 0
  transcriptReady.value = false
}

// 音频转写
const handleTranscribe = async () => {
  if (!requireFeature('office_meeting_summary')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!audioFile.value) {
    ElMessage.warning('请先上传音频文件')
    return
  }
  transcribing.value = true
  uploadProgress.value = 0
  transcript.value = ''
  transcriptReady.value = false
  try {
    const formData = new FormData()
    formData.append('audioFile', audioFile.value)
    formData.append('language', asrLanguage.value)
    const data = await meetingTranscribe(formData, (evt) => {
      if (evt.total) {
        uploadProgress.value = Math.round((evt.loaded / evt.total) * 100)
      }
    })
    transcript.value = data.text || ''
    transcriptReady.value = !!transcript.value
    activeStep.value = 1
    ElMessage.success('转写完成')
    fetchPoints()
  } catch (e) {
    // 错误已由拦截器提示
  } finally {
    transcribing.value = false
  }
}

// 切换到粘贴模式时清空音频
const switchMode = (mode) => {
  inputMode.value = mode
  if (mode === 'paste') {
    handleRemoveFile()
  } else {
    transcript.value = ''
  }
  transcriptReady.value = false
  summaryResult.value = null
  todosResult.value = null
}

// 下一步：使用已有文本
const goNext = () => {
  if (!transcript.value.trim()) {
    ElMessage.warning('请输入转写文本或上传音频转写')
    return
  }
  activeStep.value = 1
}

// 生成会议纪要
const handleSummary = async () => {
  if (!requireFeature('office_meeting_summary')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!transcript.value.trim()) {
    ElMessage.warning('转写文本不能为空')
    return
  }
  loading.value = true
  summaryResult.value = null
  try {
    const data = await meetingSummary({ text: transcript.value, operation: 'summary' })
    summaryResult.value = {
      summary: data.summary || '',
      todos: data.todos || [],
      decisions: data.decisions || []
    }
    ElMessage.success('纪要生成完成')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

// 提取待办事项
const handleTodos = async () => {
  if (!requireFeature('office_meeting_summary')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!transcript.value.trim()) {
    ElMessage.warning('转写文本不能为空')
    return
  }
  loading.value = true
  todosResult.value = null
  try {
    const data = await meetingTodos({ text: transcript.value, operation: 'todos' })
    todosResult.value = data.todos || []
    ElMessage.success('待办提取完成')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

// 复制
const handleCopy = (content) => {
  if (!content) return
  navigator.clipboard
    .writeText(content)
    .then(() => {
      ElMessage.success('已复制到剪贴板')
    })
    .catch(() => {})
}

// 导出为文本
const handleExport = () => {
  if (!summaryResult.value) {
    ElMessage.warning('请先生成会议纪要')
    return
  }
  const r = summaryResult.value
  let text = '【会议纪要】\n\n'
  text += '一、会议摘要\n' + r.summary + '\n\n'
  text += '二、待办事项\n'
  if (r.todos.length > 0) {
    r.todos.forEach((t, i) => {
      text += `${i + 1}. ${t.task || ''}`
      if (t.assignee) text += `（负责人：${t.assignee}）`
      if (t.deadline) text += `（截止：${t.deadline}）`
      text += '\n'
    })
  } else {
    text += '暂无\n'
  }
  text += '\n三、关键决策\n'
  if (r.decisions.length > 0) {
    r.decisions.forEach((d, i) => {
      text += `${i + 1}. ${d}\n`
    })
  } else {
    text += '暂无\n'
  }
  const blob = new Blob([text], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `会议纪要-${Date.now()}.txt`
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('已导出')
}

// 导出待办事项：Markdown / CSV
const exportTodos = (format) => {
  const todos =
    todosResult.value && todosResult.value.length
      ? todosResult.value
      : summaryResult.value?.todos || []
  if (!todos.length) {
    ElMessage.warning('暂无待办事项可导出')
    return
  }
  const stamp = Date.now()
  if (format === 'csv') {
    const escapeCsv = (value) => '"' + String(value == null ? '' : value).replace(/"/g, '""') + '"'
    const rows = [['序号', '事项', '负责人', '截止时间']]
    todos.forEach((t, i) => {
      rows.push([String(i + 1), t.task || '', t.assignee || '', t.deadline || ''])
    })
    // 加 BOM，保证 Excel 打开中文不乱码
    const csv = '\ufeff' + rows.map((row) => row.map(escapeCsv).join(',')).join('\r\n')
    downloadBlob(
      new Blob([csv], { type: 'text/csv;charset=utf-8' }),
      `${safeFileName('会议待办')}-${stamp}.csv`
    )
    ElMessage.success('已导出待办 CSV')
    return
  }
  let md = '# 会议待办事项\n\n'
  md += '| 序号 | 事项 | 负责人 | 截止时间 |\n'
  md += '| --- | --- | --- | --- |\n'
  todos.forEach((t, i) => {
    const cell = (value) => String(value == null ? '' : value).replace(/\|/g, '\\|')
    md += `| ${i + 1} | ${cell(t.task)} | ${cell(t.assignee)} | ${cell(t.deadline)} |\n`
  })
  downloadBlob(
    new Blob([md], { type: 'text/markdown;charset=utf-8' }),
    `${safeFileName('会议待办')}-${stamp}.md`
  )
  ElMessage.success('已导出待办 Markdown')
}
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">会议纪要</h1>
        <p class="section-subtitle">上传录音自动转写，AI 一键生成会议纪要与待办事项</p>
      </div>

      <!-- 步骤条 -->
      <div class="steps-wrap">
        <el-steps :active="activeStep" align-center finish-status="success">
          <el-step title="音频转写" description="上传音频或粘贴文本" />
          <el-step title="生成纪要" description="生成摘要与待办" />
        </el-steps>
      </div>

      <!-- 步骤1：音频上传/转写 -->
      <div v-show="activeStep === 0" class="step-content">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="card-header">
              <span class="card-title">步骤一：获取转写文本</span>
              <el-radio-group v-model="inputMode" size="small" @change="switchMode">
                <el-radio-button label="upload">上传音频</el-radio-button>
                <el-radio-button label="paste">粘贴文本</el-radio-button>
              </el-radio-group>
            </div>
          </template>

          <!-- 上传音频 -->
          <template v-if="inputMode === 'upload'">
            <div
              v-if="!audioFile"
              class="drop-zone"
              :class="{ 'is-dragging': isDragging }"
              @drop="handleDrop"
              @dragover="handleDragover"
              @dragleave="handleDragleave"
            >
              <el-upload
                drag
                :auto-upload="false"
                :show-file-list="false"
                accept=".mp3,.wav"
                @change="handleFileChange"
              >
                <div class="drop-content">
                  <div class="drop-icon">
                    <svg viewBox="0 0 24 24" width="40" height="40" fill="none">
                      <path
                        d="M12 3a3 3 0 00-3 3v6a3 3 0 006 0V6a3 3 0 00-3-3z"
                        fill="currentColor"
                        opacity="0.4"
                      />
                      <path
                        d="M5 11a7 7 0 0014 0M12 18v3"
                        stroke="currentColor"
                        stroke-width="2"
                        stroke-linecap="round"
                        fill="none"
                      />
                    </svg>
                  </div>
                  <p class="drop-text">拖拽音频文件到此处，或点击上传</p>
                  <p class="drop-tip">仅支持 mp3 / wav 格式，最大 50MB</p>
                </div>
              </el-upload>
            </div>

            <div v-else class="file-card">
              <div class="file-info">
                <div class="file-icon">
                  <svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor">
                    <path d="M12 3v10.55A4 4 0 1014 17V7h4V3h-6z" opacity="0.8" />
                  </svg>
                </div>
                <div class="file-meta">
                  <div class="file-name">{{ fileName }}</div>
                  <div class="file-size">{{ formatSize(fileSize) }}</div>
                </div>
              </div>
              <el-button link type="danger" size="small" @click="handleRemoveFile">移除</el-button>
            </div>

            <div class="lang-row">
              <span class="lang-label">识别语种：</span>
              <el-radio-group v-model="asrLanguage" size="small">
                <el-radio-button value="auto">自动检测</el-radio-button>
                <el-radio-button value="zh">中文</el-radio-button>
                <el-radio-button value="en">英文</el-radio-button>
              </el-radio-group>
            </div>

            <div
              v-if="transcribing && uploadProgress > 0 && uploadProgress < 100"
              class="progress-block"
            >
              <div class="progress-label">上传中 {{ uploadProgress }}%</div>
              <el-progress :percentage="uploadProgress" :stroke-width="6" />
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="featureCosts['office_meeting_transcribe'] || 0"
              feature-label="音频转写"
              :enabled="featureEnabled"
            />

            <el-button
              type="primary"
              class="action-btn"
              :loading="transcribing"
              :disabled="!audioFile || !featureEnabled"
              @click="handleTranscribe"
            >
              {{ transcribing ? '转写中...' : '开始转写' }}
            </el-button>
          </template>

          <!-- 粘贴文本 -->
          <template v-else>
            <el-input
              v-model="transcript"
              type="textarea"
              :rows="10"
              placeholder="请粘贴会议转写文本..."
              maxlength="20000"
              show-word-limit
              resize="none"
            />
            <el-button
              type="primary"
              class="action-btn"
              :disabled="!transcript.trim()"
              @click="goNext"
            >
              下一步
            </el-button>
          </template>

          <!-- 转写结果（可直接编辑，后续纪要/待办使用编辑后的文本） -->
          <div v-if="transcriptReady && inputMode === 'upload'" class="transcript-block">
            <div class="result-toolbar">
              <span class="result-label">转写文本（可编辑）</span>
              <el-button text size="small" @click="handleCopy(transcript)">复制</el-button>
            </div>
            <el-input
              v-model="transcript"
              type="textarea"
              :rows="8"
              resize="vertical"
              maxlength="20000"
              show-word-limit
              placeholder="转写结果可直接编辑，修改后生成纪要与待办会使用最新文本"
            />
            <el-button type="primary" plain class="action-btn" @click="activeStep = 1"
              >下一步：生成纪要</el-button
            >
          </div>
        </el-card>
      </div>

      <!-- 步骤2：生成纪要 -->
      <div v-show="activeStep === 1" class="step-content">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="card-header">
              <span class="card-title">步骤二：生成会议纪要</span>
              <el-button text size="small" @click="activeStep = 0">返回修改文本</el-button>
            </div>
          </template>

          <!-- 转写文本预览（可继续编辑） -->
          <div class="transcript-preview">
            <span class="result-label">转写文本（可编辑）</span>
            <el-input
              v-model="transcript"
              type="textarea"
              :rows="6"
              resize="vertical"
              maxlength="20000"
              show-word-limit
              placeholder="可在此修正转写错字，生成纪要与待办会使用最新文本"
            />
          </div>

          <PointsEstimate
            :balance="points ?? 0"
            :cost="currentCost"
            :feature-label="currentFeatureLabel"
            :enabled="featureEnabled"
          />

          <!-- 操作按钮 -->
          <div class="action-row">
            <el-button
              type="primary"
              :loading="loading"
              :disabled="!featureEnabled"
              @click="handleSummary"
            >
              {{ loading ? '生成中...' : '生成会议纪要' }}
            </el-button>
            <el-button :loading="loading" :disabled="!featureEnabled" @click="handleTodos"
              >提取待办事项</el-button
            >
            <el-button v-if="summaryResult" plain @click="handleExport">导出为文本</el-button>
          </div>

          <div v-if="loading" class="loading-state">
            <div class="spinner"></div>
            <p>AI 正在分析会议内容...</p>
          </div>

          <!-- 纪要结果 -->
          <div v-if="summaryResult" class="result-block">
            <div class="result-section-item">
              <div class="result-toolbar">
                <span class="result-label">📌 会议摘要</span>
                <el-button text size="small" @click="handleCopy(summaryResult.summary)"
                  >复制</el-button
                >
              </div>
              <div class="result-text">{{ summaryResult.summary }}</div>
            </div>

            <div class="result-section-item">
              <div class="result-toolbar">
                <span class="result-label">✅ 待办事项</span>
                <div v-if="summaryResult.todos.length > 0" class="toolbar-actions">
                  <el-button text size="small" @click="exportTodos('md')">导出 Markdown</el-button>
                  <el-button text size="small" @click="exportTodos('csv')">导出 CSV</el-button>
                </div>
              </div>
              <div v-if="summaryResult.todos.length > 0" class="todo-list">
                <div v-for="(t, i) in summaryResult.todos" :key="i" class="todo-item">
                  <span class="todo-index">{{ i + 1 }}</span>
                  <div class="todo-content">
                    <div class="todo-task">{{ t.task }}</div>
                    <div class="todo-meta">
                      <el-tag v-if="t.assignee" size="small" type="info">{{ t.assignee }}</el-tag>
                      <el-tag v-if="t.deadline" size="small" type="warning">{{
                        t.deadline
                      }}</el-tag>
                    </div>
                  </div>
                </div>
              </div>
              <p v-else class="empty-line">暂无待办事项</p>
            </div>

            <div class="result-section-item">
              <span class="result-label">🎯 关键决策</span>
              <div v-if="summaryResult.decisions.length > 0" class="decision-list">
                <div v-for="(d, i) in summaryResult.decisions" :key="i" class="decision-item">
                  <span class="decision-dot"></span>
                  <span>{{ d }}</span>
                </div>
              </div>
              <p v-else class="empty-line">暂无关键决策</p>
            </div>
          </div>

          <!-- 待办提取结果 -->
          <div v-if="todosResult" class="result-block">
            <div class="result-toolbar">
              <span class="result-label">✅ 待办事项（独立提取）</span>
              <div v-if="todosResult.length > 0" class="toolbar-actions">
                <el-button text size="small" @click="exportTodos('md')">导出 Markdown</el-button>
                <el-button text size="small" @click="exportTodos('csv')">导出 CSV</el-button>
              </div>
            </div>
            <el-table
              :data="todosResult"
              border
              stripe
              size="small"
              style="width: 100%; margin-top: 8px"
            >
              <el-table-column label="序号" type="index" width="60" align="center" />
              <el-table-column label="事项" prop="task" show-overflow-tooltip />
              <el-table-column label="负责人" prop="assignee" width="120" />
              <el-table-column label="截止时间" prop="deadline" width="140" />
            </el-table>
          </div>
        </el-card>
      </div>
    </div>
  </div>
</template>

<style scoped>
.office-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}
.page-inner {
  max-width: 1000px;
  margin: 0 auto;
}
.section-header {
  margin-bottom: 24px;
  animation: fadeInUp 0.5s ease both;
}
.section-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.steps-wrap {
  margin-bottom: 28px;
  animation: fadeInUp 0.5s ease 0.08s both;
}
.step-content {
  animation: fadeInUp 0.5s ease 0.16s both;
}
.panel-card {
  border-radius: 16px;
  border: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow);
}
.panel-card :deep(.el-card__header) {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border);
}
.panel-card :deep(.el-card__body) {
  padding: 20px;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.drop-zone {
  border: 1.5px dashed var(--ds-border);
  border-radius: 12px;
  transition: border-color 0.2s;
  background: var(--ds-bg-page);
}
.drop-zone.is-dragging {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.06);
}
.drop-zone :deep(.el-upload-dragger) {
  background: transparent;
  border: none;
  width: 100%;
}
.drop-content {
  padding: 40px 20px;
  text-align: center;
}
.drop-icon {
  color: var(--ds-primary);
  margin-bottom: 12px;
}
.drop-text {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}
.drop-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.file-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  background: var(--ds-bg-page);
}
.file-info {
  display: flex;
  align-items: center;
  gap: 12px;
}
.file-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  display: flex;
  align-items: center;
  justify-content: center;
}
.file-meta {
  display: flex;
  flex-direction: column;
}
.file-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  word-break: break-all;
}
.file-size {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.progress-block {
  margin-top: 16px;
}
.lang-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
}
.lang-label {
  font-size: 13px;
  color: var(--ds-text-secondary);
  white-space: nowrap;
}
.progress-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
}
.action-btn {
  width: 100%;
  height: 44px;
  margin-top: 20px;
  font-size: 15px;
  font-weight: 600;
  border: none !important;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  box-shadow: 0 4px 14px rgba(77, 107, 254, 0.28);
}
.action-btn:hover:not(:disabled) {
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}
.transcript-block {
  margin-top: 20px;
}
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}
.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}
.transcript-preview .result-label {
  display: block;
  margin-bottom: 8px;
}
.result-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.transcript-text {
  padding: 14px 16px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 240px;
  overflow-y: auto;
}
.transcript-text.small {
  font-size: 13px;
  max-height: 160px;
}
.transcript-preview {
  margin-bottom: 16px;
}
.action-row {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
.loading-state {
  margin-top: 24px;
  padding: 40px 20px;
  text-align: center;
}
.spinner {
  width: 32px;
  height: 32px;
  border: 3px solid rgba(77, 107, 254, 0.2);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  margin: 0 auto 12px;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.loading-state p {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.result-block {
  margin-top: 24px;
}
.result-section-item {
  margin-bottom: 20px;
}
.result-text {
  padding: 14px 16px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
  white-space: pre-wrap;
  word-break: break-word;
}
.todo-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.todo-item {
  display: flex;
  gap: 12px;
  padding: 12px 14px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
}
.todo-index {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--ds-primary);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.todo-content {
  flex: 1;
}
.todo-task {
  font-size: 14px;
  color: var(--ds-text);
  margin-bottom: 6px;
}
.todo-meta {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.decision-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.decision-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  font-size: 14px;
  color: var(--ds-text);
  line-height: 1.6;
}
.decision-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-primary);
  margin-top: 8px;
  flex-shrink: 0;
}
.empty-line {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 8px 0 0;
}
@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
</style>
