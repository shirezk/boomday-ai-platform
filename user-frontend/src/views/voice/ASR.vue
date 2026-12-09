<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { recognizeSpeech } from '../../api/voice'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { downloadBlob, safeFileName } from '../../utils/download'

const { requireFeature } = useFeaturePermission()
// 后端 ASR 仅接收 mp3/wav，前端白名单与后端保持一致
const ACCEPT_EXT = ['mp3', 'wav']
const MAX_SIZE = 50 * 1024 * 1024

const audioFile = ref(null)
const audioUrl = ref('')
const fileName = ref('')
const fileSize = ref(0)
const isDragging = ref(false)

const loading = ref(false)
const uploadProgress = ref(0)
const result = ref(null)

const points = ref(null)
const featureCosts = ref({})

/* ---------- 识别历史（localStorage，最近 10 条） ---------- */
const HISTORY_KEY = 'asr_history_v1'
const HISTORY_LIMIT = 10
const history = ref([])

const loadHistory = () => {
  try {
    const arr = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
    history.value = Array.isArray(arr) ? arr.slice(0, HISTORY_LIMIT) : []
  } catch (e) {
    history.value = []
  }
}

const saveHistory = () => {
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(history.value.slice(0, HISTORY_LIMIT)))
  } catch (e) {
    /* ignore */
  }
}

const pushHistory = (text, timestamps) => {
  if (!text) return
  history.value.unshift({
    id: Date.now() + '-' + Math.random().toString(36).slice(2, 6),
    text,
    timestamps: timestamps || [],
    fileName: fileName.value || '语音识别',
    createdAt: new Date().toLocaleString()
  })
  history.value = history.value.slice(0, HISTORY_LIMIT)
  saveHistory()
}

// 回看历史识别结果
const viewHistory = (item) => {
  result.value = { text: item.text || '', timestamps: item.timestamps || [] }
}

const copyText = async (text) => {
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择内容')
    }
  }
}

// 下载为 txt 文件
const downloadTxt = (item) => {
  if (!item) return
  const blob = new Blob([item.text || ''], { type: 'text/plain;charset=utf-8' })
  downloadBlob(blob, safeFileName(`语音识别-${item.id}.txt`))
  ElMessage.success('txt 已下载')
}

const featureCost = ref(0)
const featureEnabled = ref(true)

const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('voice_asr')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

/* ---------- 录音 ---------- */
const recording = ref(false)
const mediaRecorder = ref(null)
const recordedChunks = ref([])
const recordStream = ref(null)
const recordSeconds = ref(0)
let recordTimer = null

const formatSize = (bytes) => {
  if (!bytes && bytes !== 0) return '-'
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / 1024 / 1024).toFixed(2) + ' MB'
}

const formatMs = (ms) => {
  if (ms == null) return '-'
  const total = Math.floor(ms / 1000)
  const m = String(Math.floor(total / 60)).padStart(2, '0')
  const s = String(total % 60).padStart(2, '0')
  return `${m}:${s}`
}

const validateFile = (file) => {
  if (!file) return false
  const ext = file.name.split('.').pop().toLowerCase()
  if (!ACCEPT_EXT.includes(ext)) {
    ElMessage.error('仅支持 mp3 / wav 格式（与后端识别接口保持一致）')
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
  if (audioUrl.value) URL.revokeObjectURL(audioUrl.value)
  audioFile.value = file
  fileName.value = file.name
  fileSize.value = file.size
  audioUrl.value = URL.createObjectURL(file)
  result.value = null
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

const handleRemove = () => {
  if (audioUrl.value) URL.revokeObjectURL(audioUrl.value)
  audioFile.value = null
  audioUrl.value = ''
  fileName.value = ''
  fileSize.value = 0
  result.value = null
  uploadProgress.value = 0
}

/* ---------- 录音 ---------- */
// 将录音产生的 webm/ogg/mp4 等格式转成后端支持的 16bit PCM WAV
const encodeWav = (samples, sampleRate) => {
  const buffer = new ArrayBuffer(44 + samples.length * 2)
  const view = new DataView(buffer)
  const writeString = (offset, str) => {
    for (let i = 0; i < str.length; i++) view.setUint8(offset + i, str.charCodeAt(i))
  }
  writeString(0, 'RIFF')
  view.setUint32(4, 36 + samples.length * 2, true)
  writeString(8, 'WAVE')
  writeString(12, 'fmt ')
  view.setUint32(16, 16, true)
  view.setUint16(20, 1, true)
  view.setUint16(22, 1, true)
  view.setUint32(24, sampleRate, true)
  view.setUint32(28, sampleRate * 2, true)
  view.setUint16(32, 2, true)
  view.setUint16(34, 16, true)
  writeString(36, 'data')
  view.setUint32(40, samples.length * 2, true)
  let offset = 44
  for (let i = 0; i < samples.length; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]))
    view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7fff, true)
    offset += 2
  }
  return buffer
}

const convertRecordToWav = async (blob) => {
  const AudioCtx = window.AudioContext || window.webkitAudioContext
  if (!AudioCtx) throw new Error('当前浏览器不支持音频转换')
  const ctx = new AudioCtx()
  try {
    const arrayBuffer = await blob.arrayBuffer()
    const audioBuffer = await ctx.decodeAudioData(arrayBuffer.slice(0))
    const samples = audioBuffer.getChannelData(0)
    const wavBuffer = encodeWav(samples, audioBuffer.sampleRate)
    return new File([wavBuffer], `recording-${Date.now()}.wav`, { type: 'audio/wav' })
  } finally {
    try {
      await ctx.close()
    } catch (e) {
      /* ignore */
    }
  }
}

const startRecording = async () => {
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
    ElMessage.error('当前浏览器不支持录音功能')
    return
  }
  try {
    recordStream.value = await navigator.mediaDevices.getUserMedia({ audio: true })
    recordedChunks.value = []
    const mr = new MediaRecorder(recordStream.value)
    mediaRecorder.value = mr
    mr.ondataavailable = (e) => {
      if (e.data && e.data.size > 0) recordedChunks.value.push(e.data)
    }
    mr.onstop = async () => {
      const rawBlob = new Blob(recordedChunks.value, { type: mr.mimeType || 'audio/webm' })
      recordedChunks.value = []
      let file
      try {
        // 录音产物通常是 webm/ogg，需转成后端支持的 wav
        file = await convertRecordToWav(rawBlob)
      } catch (e) {
        // request.js 已统一提示，避免重复弹错
        if (!e || !e.__notified) {
          ElMessage.error('录音格式转换失败，请改用上传 wav/mp3 文件')
        }
        return
      }
      if (audioUrl.value) URL.revokeObjectURL(audioUrl.value)
      audioFile.value = file
      fileName.value = file.name
      fileSize.value = file.size
      audioUrl.value = URL.createObjectURL(file)
      result.value = null
    }
    mr.start()
    recording.value = true
    recordSeconds.value = 0
    recordTimer = setInterval(() => {
      recordSeconds.value++
    }, 1000)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('无法访问麦克风：' + (e.message || '请检查权限'))
    }
  }
}

const stopRecording = () => {
  if (mediaRecorder.value && mediaRecorder.value.state !== 'inactive') {
    mediaRecorder.value.stop()
  }
  if (recordStream.value) {
    recordStream.value.getTracks().forEach((t) => t.stop())
    recordStream.value = null
  }
  if (recordTimer) {
    clearInterval(recordTimer)
    recordTimer = null
  }
  recording.value = false
}

const recordTimeDisplay = computed(() => {
  const m = String(Math.floor(recordSeconds.value / 60)).padStart(2, '0')
  const s = String(recordSeconds.value % 60).padStart(2, '0')
  return `${m}:${s}`
})

/* ---------- 识别 ---------- */
const handleRecognize = async () => {
  if (!requireFeature('voice_asr')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!audioFile.value) {
    ElMessage.warning('请先上传或录制音频')
    return
  }
  loading.value = true
  uploadProgress.value = 0
  result.value = null
  try {
    const formData = new FormData()
    formData.append('audioFile', audioFile.value)
    const data = await recognizeSpeech(formData, (evt) => {
      if (evt.total) {
        uploadProgress.value = Math.round((evt.loaded / evt.total) * 100)
      }
    })
    result.value = {
      text: data.text || '',
      timestamps: data.timestamps || []
    }
    // 识别成功写入本地历史，便于回看/复制/下载
    pushHistory(result.value.text, result.value.timestamps)
    ElMessage.success('识别完成')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

const handleCopy = () => {
  if (result.value && result.value.text) {
    navigator.clipboard
      .writeText(result.value.text)
      .then(() => {
        ElMessage.success('已复制到剪贴板')
      })
      .catch(() => {})
  }
}

onMounted(() => {
  loadHistory()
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

onBeforeUnmount(() => {
  if (audioUrl.value) URL.revokeObjectURL(audioUrl.value)
  stopRecording()
})
</script>

<template>
  <div class="asr-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">语音识别</h1>
        <p class="section-subtitle">
          上传 mp3/wav 或直接录音（录音会自动转为 wav 后识别）
        </p>
      </div>

      <div class="content-grid">
        <!-- 左侧：上传区 -->
        <section class="upload-section">
          <div class="form-card">
            <div class="card-title">音频上传</div>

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
                  <p class="drop-tip">仅支持 mp3 / wav（后端识别接口限制），最大 50MB</p>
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
              <el-button link type="danger" size="small" @click="handleRemove">移除</el-button>
            </div>

            <!-- 浏览器录音 -->
            <div class="record-block">
              <div class="record-divider"><span>或</span></div>
              <div class="record-area">
                <template v-if="!recording">
                  <el-button type="danger" plain @click="startRecording">
                    <span class="rec-dot"></span> 开始录音
                  </el-button>
                </template>
                <template v-else>
                  <div class="recording-info">
                    <span class="rec-pulse"></span>
                    <span class="rec-time">{{ recordTimeDisplay }}</span>
                  </div>
                  <el-button type="danger" @click="stopRecording">停止录音</el-button>
                </template>
              </div>
            </div>

            <!-- 音频预览 -->
            <div v-if="audioUrl" class="preview-block">
              <div class="preview-label">音频预览</div>
              <audio :src="audioUrl" controls preload="metadata"></audio>
            </div>

            <!-- 上传进度 -->
            <div
              v-if="loading && uploadProgress > 0 && uploadProgress < 100"
              class="progress-block"
            >
              <div class="progress-label">上传中 {{ uploadProgress }}%</div>
              <el-progress :percentage="uploadProgress" :stroke-width="6" />
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="featureCosts['voice_asr'] || 0"
              feature-label="语音识别"
              :enabled="featureEnabled"
            />

            <el-button
              type="primary"
              class="recognize-btn"
              :loading="loading"
              :disabled="!audioFile || !featureEnabled"
              @click="handleRecognize"
            >
              {{ loading ? '识别中...' : '开始识别' }}
            </el-button>
          </div>
        </section>

        <!-- 右侧：结果区 -->
        <section class="result-section">
          <div v-if="!result && !loading" class="empty-state">
            <div class="empty-illustration">
              <svg viewBox="0 0 120 120" width="96" height="96" fill="none">
                <rect x="20" y="30" width="80" height="60" rx="10" fill="#eef1ff" />
                <rect x="32" y="44" width="40" height="6" rx="3" fill="#c8d3fe" />
                <rect x="32" y="58" width="56" height="6" rx="3" fill="#dbe2fe" />
                <rect x="32" y="72" width="32" height="6" rx="3" fill="#dbe2fe" />
                <circle cx="86" cy="78" r="8" fill="#4D6BFE" opacity="0.85" />
                <path
                  d="M82 78l3 3 5-5"
                  stroke="#fff"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  fill="none"
                />
              </svg>
            </div>
            <p class="empty-title">尚未识别</p>
            <p class="empty-desc">上传音频后点击「开始识别」查看转写结果</p>
          </div>

          <div v-if="loading" class="loading-state">
            <div class="progress-spinner"></div>
            <p class="loading-text">正在识别语音...</p>
            <p class="loading-tip">识别需要一些时间，请耐心等待</p>
          </div>

          <div v-if="result && !loading" class="result-card">
            <div class="result-toolbar">
              <span class="result-title">识别结果</span>
              <div class="result-actions">
                <el-button text size="small" @click="handleCopy">复制全文</el-button>
              </div>
            </div>
            <div class="transcript-box">
              <div class="transcript-label">转写文本</div>
              <div class="transcript-text">{{ result.text }}</div>
            </div>
            <div class="timestamps-block">
              <div class="timestamps-title">时间戳分段</div>
              <el-table :data="result.timestamps" border stripe size="small" style="width: 100%">
                <el-table-column label="序号" type="index" width="60" align="center" />
                <el-table-column label="开始时间" width="110" align="center">
                  <template #default="{ row }">{{ formatMs(row.start) }}</template>
                </el-table-column>
                <el-table-column label="结束时间" width="110" align="center">
                  <template #default="{ row }">{{ formatMs(row.end) }}</template>
                </el-table-column>
                <el-table-column label="文本" prop="text" show-overflow-tooltip />
              </el-table>
            </div>
          </div>

          <!-- 最近识别历史：可回看、复制、下载 txt -->
          <div v-if="history.length" class="history-card">
            <div class="result-toolbar">
              <span class="result-title">最近识别</span>
              <el-tag size="small" type="info" effect="plain">本地保存</el-tag>
            </div>
            <div class="history-list">
              <div v-for="item in history" :key="item.id" class="history-item">
                <div class="history-info" @click="viewHistory(item)">
                  <div class="history-name">{{ item.fileName }}</div>
                  <div class="history-text text-ellipsis">{{ item.text }}</div>
                  <div class="history-time">{{ item.createdAt }}</div>
                </div>
                <div class="history-actions">
                  <el-button link type="primary" size="small" @click.stop="copyText(item.text)">
                    复制
                  </el-button>
                  <el-button link type="primary" size="small" @click.stop="downloadTxt(item)">
                    下载
                  </el-button>
                </div>
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.asr-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}
.page-inner {
  max-width: 1200px;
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
.content-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
  align-items: start;
}
.form-card,
.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
}
.form-card {
  animation: fadeInUp 0.5s ease 0.08s both;
}
.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin-bottom: 16px;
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
.record-block {
  margin-top: 20px;
}
.record-divider {
  display: flex;
  align-items: center;
  text-align: center;
  color: var(--ds-text-tertiary);
  font-size: 12px;
  margin-bottom: 14px;
}
.record-divider::before,
.record-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--ds-border);
}
.record-divider span {
  padding: 0 12px;
}
.record-area {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
}
.rec-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--ds-danger);
  margin-right: 6px;
  vertical-align: middle;
}
.recording-info {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-danger);
}
.rec-pulse {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--ds-danger);
  animation: recPulse 1s infinite ease-in-out;
}
@keyframes recPulse {
  0%,
  100% {
    opacity: 0.4;
    transform: scale(0.8);
  }
  50% {
    opacity: 1;
    transform: scale(1.2);
  }
}
.rec-time {
  font-family: 'SF Mono', 'Consolas', monospace;
}
.preview-block {
  margin-top: 18px;
}
.preview-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
}
.preview-block audio {
  width: 100%;
}
.progress-block {
  margin-top: 16px;
}
.progress-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
}
.recognize-btn {
  width: 100%;
  height: 48px;
  margin-top: 20px;
  font-size: 15px;
  font-weight: 600;
  border: none !important;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  box-shadow: 0 4px 14px rgba(77, 107, 254, 0.28);
}
.recognize-btn:hover:not(:disabled) {
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}
.result-section {
  animation: fadeInUp 0.5s ease 0.16s both;
}
.empty-state {
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 16px;
  padding: 56px 32px;
  text-align: center;
}
.empty-illustration {
  display: flex;
  justify-content: center;
  margin-bottom: 16px;
}
.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}
.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.loading-state {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 48px 32px;
  text-align: center;
}
.progress-spinner {
  width: 36px;
  height: 36px;
  border: 3px solid rgba(77, 107, 254, 0.2);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  margin: 0 auto 16px;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.loading-text {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0 0 6px;
}
.loading-tip {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.result-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.transcript-box {
  padding: 16px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  margin-bottom: 20px;
}
.transcript-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
}
.transcript-text {
  font-size: 14px;
  color: var(--ds-text);
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
}
.timestamps-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
}

/* ---------- 识别历史 ---------- */
.history-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 20px 24px;
  box-shadow: var(--ds-shadow);
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 320px;
  overflow-y: auto;
}

.history-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  transition: var(--ds-transition);
}

.history-item:hover {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.04);
}

.history-info {
  flex: 1;
  min-width: 0;
  cursor: pointer;
}

.history-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.history-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}

.history-time {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}

.history-actions {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
}

.text-ellipsis {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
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
@media (max-width: 880px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
}
</style>
