<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getTtsModels, synthesizeSpeech, getVoiceLlmModels } from '../../api/voice'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const MAX_TEXT = 1000

const form = reactive({
  text: '',
  voiceId: '',
  model: 'mimo-v2.5-tts',
  voiceDescription: '',
  sampleAudioBase64: '',
  sampleAudioName: '',
  speed: 1.0,
  pitch: 1.0,
  volume: 80
})

useTemplatePrefill(form, { mapping: { type: '__ignore__' }, fallbackField: 'text' })

const ttsModels = ref([])
const activeTab = ref('mimo-v2.5-tts')
const loading = ref(false)
const result = ref(null)
const history = ref([])
const uploadingAudio = ref(false)
// 声音复刻授权确认
const voiceConsent = ref(false)

/* ---------- 合成历史（后端暂无 TTS 历史接口，使用 localStorage 持久化） ---------- */
const HISTORY_KEY = 'tts_history_v1'
const HISTORY_LIMIT = 10
const loadHistory = () => {
  try {
    const arr = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
    if (Array.isArray(arr)) history.value = arr.slice(0, HISTORY_LIMIT)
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

const { requireFeature } = useFeaturePermission()
const llmModels = ref([]) // 语音类大模型列表
const selectedLlmModel = ref('') // 选中的大模型 code

const points = ref(null)
const featureCosts = ref({})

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
    const res = await estimatePointsByFeature('voice_tts')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

// 当前 Tab 与后端 model_type 的映射
const TAB_TYPE_MAP = {
  'mimo-v2.5-tts': 'tts',
  'mimo-v2.5-tts-voicedesign': 'voice_design',
  'mimo-v2.5-tts-voiceclone': 'voice_clone'
}

const charCount = computed(() => form.text.length)

const currentModel = computed(() => ttsModels.value.find((m) => m.model === activeTab.value))

const presetVoices = computed(() => {
  const m = ttsModels.value.find((m) => m.model === 'mimo-v2.5-tts')
  return m ? m.voices || [] : []
})

const currentVoice = computed(() => presetVoices.value.find((v) => v.voiceId === form.voiceId))

async function loadModels() {
  try {
    const res = await getTtsModels()
    ttsModels.value = res || []
    if (ttsModels.value.length > 0) {
      activeTab.value = ttsModels.value[0].model
      form.model = activeTab.value
      // 预置音色默认选推荐
      const presetModel = ttsModels.value.find((m) => m.model === 'mimo-v2.5-tts')
      if (presetModel && presetModel.voices && presetModel.voices.length) {
        const recommended = presetModel.voices.find((v) => Number(v.isRecommended) === 1)
        form.voiceId = recommended ? recommended.voiceId : presetModel.voices[0].voiceId
      }
    }
  } catch (e) {
    ttsModels.value = []
  }
}

async function loadLlmModels() {
  const type = TAB_TYPE_MAP[activeTab.value]
  if (!type) {
    llmModels.value = []
    return
  }
  try {
    const data = await getVoiceLlmModels(type)
    llmModels.value = data || []
    // 默认选中第一个
    if (llmModels.value.length > 0 && !selectedLlmModel.value) {
      selectedLlmModel.value = llmModels.value[0].code
    }
  } catch (e) {
    llmModels.value = []
  }
}

function handleTabChange(tab) {
  activeTab.value = tab
  form.model = tab
  // 切换 Tab 时重新加载对应类型的模型
  selectedLlmModel.value = ''
  loadLlmModels()
}

// 使用案例
const useCases = [
  {
    id: 'preset-cs',
    model: 'mimo-v2.5-tts',
    title: '客服欢迎语',
    desc: '预置音色 · 冰糖',
    icon: 'headset',
    voiceId: '冰糖',
    text: '您好，欢迎致电 MarketGen 智能客服平台。我是您的专属助手，可以为您解答产品咨询、订单查询、售后等问题，请问有什么可以帮您？',
    speed: 1.0,
    pitch: 1.0,
    volume: 80
  },
  {
    id: 'preset-news',
    model: 'mimo-v2.5-tts',
    title: '新闻播报',
    desc: '预置音色 · 白桦',
    icon: 'news',
    voiceId: '白桦',
    text: '今日科技快讯：人工智能领域再迎突破，新一代多模态大模型正式发布，在语音合成、图像理解与代码生成等能力上实现全面跃升，标志着通用人工智能又向前迈进了一步。',
    speed: 1.0,
    pitch: 1.0,
    volume: 85
  },
  {
    id: 'preset-en',
    model: 'mimo-v2.5-tts',
    title: '英文配音',
    desc: '预置音色 · Chloe',
    icon: 'globe',
    voiceId: 'Chloe',
    text: 'Welcome to MarketGen AI Platform. We provide powerful tools for content creation, including text generation, image design, and voice synthesis. Start your creative journey today.',
    speed: 1.0,
    pitch: 1.1,
    volume: 80
  },
  {
    id: 'design-narrator',
    model: 'mimo-v2.5-tts-voicedesign',
    title: '纪录片旁白',
    desc: '文本设计 · 沉稳磁性',
    icon: 'microphone',
    voiceDescription:
      '一位四十多岁的中年男性，嗓音低沉醇厚、带有磁性，语速沉稳缓慢，像纪录片旁白般富有感染力与叙事感',
    text: '在这片广袤的土地上，每一粒沙都承载着千年的故事。风，是最古老的讲述者，它穿越时空，将文明的回响传递给每一个愿意倾听的人。',
    speed: 0.9,
    pitch: 1.0,
    volume: 75
  },
  {
    id: 'design-gentle',
    model: 'mimo-v2.5-tts-voicedesign',
    title: '温柔睡前故事',
    desc: '文本设计 · 温柔女声',
    icon: 'moon',
    voiceDescription:
      '一位二十多岁的年轻女性，声音温柔甜美、轻柔舒缓，像在耳边轻声细语，适合讲睡前故事',
    text: '夜深了，星星悄悄爬上了窗台。小兔子蜷缩在柔软的草窝里，听着风儿唱着摇篮曲。月亮微笑着，把银色的光洒向大地，愿每一个美好的梦都如约而至。',
    speed: 0.8,
    pitch: 1.0,
    volume: 60
  },
  {
    id: 'clone-custom',
    model: 'mimo-v2.5-tts-voiceclone',
    title: '复刻专属音色',
    desc: '音频复刻 · 上传参考',
    icon: 'copy',
    voiceId: '',
    text: '用你复刻的音色，合成任意文字。无论是产品讲解、有声读物，还是个性化问候语，都能用你熟悉的声音来表达。',
    speed: 1.0,
    pitch: 1.0,
    volume: 80
  }
]

const availableCases = computed(() => {
  const allowedModels = new Set(ttsModels.value.map((m) => m.model))
  return useCases.filter((c) => allowedModels.has(c.model))
})

function applyCase(c) {
  handleTabChange(c.model)
  form.text = c.text
  form.speed = c.speed
  form.pitch = c.pitch
  form.volume = c.volume
  if (c.model === 'mimo-v2.5-tts' && c.voiceId) {
    form.voiceId = c.voiceId
  }
  if (c.model === 'mimo-v2.5-tts-voicedesign') {
    form.voiceDescription = c.voiceDescription
  }
  ElMessage.success('案例已加载，点击「开始合成」即可试听')
}

const genderLabel = (g) => {
  const map = { male: '男声', female: '女声', neutral: '中性' }
  return map[g] || g || '-'
}

const langLabel = (l) => {
  const map = { zh: '中文', en: '英语', mixed: '中英混合' }
  return map[l] || l || '-'
}

function handleAudioUpload(file) {
  if (!file) return
  const maxSize = 10 * 1024 * 1024 // 10MB
  if (file.size > maxSize) {
    ElMessage.warning('参考音频不能超过 10MB')
    return false
  }
  uploadingAudio.value = true
  const reader = new FileReader()
  reader.onload = (e) => {
    const base64 = e.target.result
    const commaIdx = base64.indexOf(',')
    form.sampleAudioBase64 = commaIdx >= 0 ? base64.substring(commaIdx + 1) : base64
    form.sampleAudioName = file.name
    uploadingAudio.value = false
    ElMessage.success('参考音频已加载: ' + file.name)
  }
  reader.onerror = () => {
    uploadingAudio.value = false
    ElMessage.error('音频读取失败')
  }
  reader.readAsDataURL(file)
  return false
}

// auto-upload=false 时 before-upload 不会触发，改用 on-change 读取所选文件
function handleAudioUploadChange(uploadFile) {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (file) handleAudioUpload(file)
}

function clearAudio() {
  form.sampleAudioBase64 = ''
  form.sampleAudioName = ''
}

const handleSynthesize = async () => {
  const permCode = 'voice_tts'
  if (!requireFeature(permCode)) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.text.trim()) {
    ElMessage.warning('请输入合成文本')
    return
  }
  if (activeTab.value === 'mimo-v2.5-tts' && !form.voiceId) {
    ElMessage.warning('请选择音色')
    return
  }
  if (activeTab.value === 'mimo-v2.5-tts-voicedesign' && !form.voiceDescription.trim()) {
    ElMessage.warning('请输入音色描述')
    return
  }
  if (activeTab.value === 'mimo-v2.5-tts-voiceclone' && !form.sampleAudioBase64) {
    ElMessage.warning('请上传参考音频')
    return
  }
  if (activeTab.value === 'mimo-v2.5-tts-voiceclone' && !voiceConsent.value) {
    ElMessage.warning('请先勾选「已获得声音授权」后再合成')
    return
  }

  loading.value = true
  result.value = null
  try {
    const payload = {
      text: form.text.trim(),
      model: selectedLlmModel.value || form.model, // 优先用下拉选中的模型
      speed: form.speed,
      pitch: form.pitch,
      volume: form.volume
    }
    if (activeTab.value === 'mimo-v2.5-tts') {
      payload.voiceId = form.voiceId
    }
    if (activeTab.value === 'mimo-v2.5-tts-voicedesign') {
      payload.voiceDescription = form.voiceDescription.trim()
    }
    if (activeTab.value === 'mimo-v2.5-tts-voiceclone') {
      payload.sampleAudioBase64 = form.sampleAudioBase64
    }

    const data = await synthesizeSpeech(payload)
    let voiceLabel = form.voiceId
    if (activeTab.value === 'mimo-v2.5-tts-voicedesign') voiceLabel = '文本设计音色'
    if (activeTab.value === 'mimo-v2.5-tts-voiceclone') voiceLabel = '复刻音色'
    else if (currentVoice.value) voiceLabel = currentVoice.value.name

    result.value = {
      audioUrl: data.audioUrl,
      pointsCost: data.pointsCost,
      text: form.text.trim(),
      voiceName: voiceLabel,
      model: activeTab.value,
      createdAt: new Date().toLocaleString()
    }
    history.value.unshift({ ...result.value })
    if (history.value.length > HISTORY_LIMIT) history.value = history.value.slice(0, HISTORY_LIMIT)
    saveHistory()
    ElMessage.success('合成成功，音频已保存到本地历史记录，也可直接下载保存')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

const handleDownload = (item) => {
  if (!item || !item.audioUrl) return
  const a = document.createElement('a')
  a.href = item.audioUrl
  a.download = `tts-${Date.now()}.wav`
  a.target = '_blank'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
}

const handlePlayHistory = (item) => {
  result.value = item
}

// 删除单条历史记录
const handleDeleteHistory = (idx) => {
  const removed = history.value[idx]
  history.value.splice(idx, 1)
  if (removed && result.value && result.value.audioUrl === removed.audioUrl) {
    result.value = null
  }
  saveHistory()
  ElMessage.success('已删除历史记录')
}

const formatTime = (t) => t || ''

const modelLabel = (m) => {
  const map = {
    'mimo-v2.5-tts': '预置音色',
    'mimo-v2.5-tts-voicedesign': '文本设计',
    'mimo-v2.5-tts-voiceclone': '音频复刻'
  }
  return map[m] || m
}

onMounted(() => {
  loadHistory()
  loadModels()
  loadLlmModels()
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
</script>

<template>
  <div class="tts-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">语音合成</h1>
        <p class="section-subtitle">支持预置音色、文本设计音色、音频复刻音色三种模型</p>
      </div>

      <div v-if="ttsModels.length === 0" class="no-perm-state">
        <p class="no-perm-title">暂无可用语音合成模型</p>
        <p class="no-perm-desc">请联系管理员开通语音合成模型权限</p>
      </div>

      <div v-else class="content-grid">
        <!-- 左侧：文本输入 -->
        <section class="form-section">
          <div class="form-card">
            <!-- 模型选择 Tabs -->
            <div class="model-tabs">
              <div
                v-for="m in ttsModels"
                :key="m.model"
                class="model-tab"
                :class="{ active: activeTab === m.model }"
                @click="handleTabChange(m.model)"
              >
                <span class="tab-name">{{ m.name }}</span>
                <span class="tab-desc">{{ m.description }}</span>
              </div>
            </div>

            <!-- 大模型选择 -->
            <div v-if="llmModels.length > 0" class="llm-model-select">
              <label class="field-label">大模型</label>
              <el-select v-model="selectedLlmModel" placeholder="选择大模型" style="width: 100%">
                <el-option v-for="m in llmModels" :key="m.code" :label="m.name" :value="m.code" />
              </el-select>
            </div>

            <!-- 使用案例 -->
            <div v-if="availableCases.length" class="cases-block">
              <div class="cases-title">
                <svg
                  class="cases-icon"
                  viewBox="0 0 24 24"
                  width="16"
                  height="16"
                  fill="currentColor"
                >
                  <path d="M12 2L2 7l10 5 10-5-10-5zM2 17l10 5 10-5M2 12l10 5 10-5" />
                </svg>
                <span>使用案例</span>
                <span class="cases-hint">点击快速填充表单</span>
              </div>
              <div class="cases-list">
                <div
                  v-for="c in availableCases"
                  :key="c.id"
                  class="case-card"
                  :class="{ active: activeTab === c.model }"
                  @click="applyCase(c)"
                >
                  <div class="case-icon">
                    <span v-if="c.icon === 'headset'" class="emoji-icon">🎧</span>
                    <span v-else-if="c.icon === 'news'" class="emoji-icon">📰</span>
                    <span v-else-if="c.icon === 'globe'" class="emoji-icon">🌐</span>
                    <span v-else-if="c.icon === 'microphone'" class="emoji-icon">🎙️</span>
                    <span v-else-if="c.icon === 'moon'" class="emoji-icon">🌙</span>
                    <span v-else-if="c.icon === 'copy'" class="emoji-icon">🔁</span>
                    <span v-else class="emoji-icon">💡</span>
                  </div>
                  <div class="case-content">
                    <div class="case-name">{{ c.title }}</div>
                    <div class="case-desc">{{ c.desc }}</div>
                  </div>
                </div>
              </div>
            </div>

            <!-- 合成文本 -->
            <div class="card-title">
              <span>合成文本</span>
              <span class="char-counter" :class="{ 'is-over': charCount > MAX_TEXT }">
                {{ charCount }} / {{ MAX_TEXT }}
              </span>
            </div>
            <el-input
              v-model="form.text"
              type="textarea"
              :rows="6"
              placeholder="请输入要合成语音的文本内容"
              maxlength="1000"
              show-word-limit
              resize="vertical"
            />

            <!-- 预置音色：音色选择 -->
            <div v-if="activeTab === 'mimo-v2.5-tts'" class="param-block">
              <div class="param-title">选择音色</div>
              <el-select v-model="form.voiceId" placeholder="选择预置音色" style="width: 100%">
                <el-option
                  v-for="v in presetVoices"
                  :key="v.voiceId"
                  :value="v.voiceId"
                  :label="`${v.name} · ${genderLabel(v.gender)} · ${langLabel(v.language)}`"
                >
                  <div class="voice-option">
                    <span class="voice-name">{{ v.name }}</span>
                    <span class="voice-meta"
                      >{{ genderLabel(v.gender) }} · {{ langLabel(v.language) }}</span
                    >
                    <el-tag
                      v-if="Number(v.isRecommended) === 1"
                      type="success"
                      size="small"
                      effect="plain"
                      >推荐</el-tag
                    >
                  </div>
                </el-option>
              </el-select>
            </div>

            <!-- 文本设计音色：音色描述 -->
            <div v-if="activeTab === 'mimo-v2.5-tts-voicedesign'" class="param-block">
              <div class="param-title">音色描述</div>
              <el-input
                v-model="form.voiceDescription"
                type="textarea"
                :rows="4"
                placeholder="用自然语言描述目标音色特征，例如：一位年迈的老先生，说带北方口音的普通话，语速缓慢而沉稳，嗓音略带沙哑和沧桑感"
              />
              <div class="param-hint">
                建议涵盖：性别年龄、音色质感、情绪语气、语速节奏等维度（1-4句即可）
              </div>
            </div>

            <!-- 音频复刻音色：参考音频上传 -->
            <div v-if="activeTab === 'mimo-v2.5-tts-voiceclone'" class="param-block">
              <div class="param-title">参考音频</div>
              <el-upload
                :auto-upload="false"
                :show-file-list="false"
                accept=".mp3,.wav,.m4a,.aac,.ogg,.flac"
                :on-change="handleAudioUploadChange"
              >
                <el-button type="primary" plain :loading="uploadingAudio">
                  {{ uploadingAudio ? '加载中...' : '上传参考音频' }}
                </el-button>
              </el-upload>
              <div v-if="form.sampleAudioName" class="audio-file-info">
                <el-tag type="success" size="small" closable @close="clearAudio">
                  {{ form.sampleAudioName }}
                </el-tag>
              </div>
              <div class="param-hint">
                上传几秒钟的参考音频（mp3/wav），模型将复刻该音色进行合成
              </div>
              <el-checkbox v-model="voiceConsent" class="consent-check">
                我已获得该声音的合法授权，并承诺不用于侵权或违法用途
              </el-checkbox>
              <div v-if="!voiceConsent" class="param-hint consent-hint">
                未勾选授权声明前，无法使用声音复刻合成
              </div>
            </div>

            <!-- 合成参数 -->
            <div class="param-block">
              <div class="param-title">合成参数</div>
              <el-form label-position="top">
                <div class="slider-row">
                  <el-form-item :label="`语速 ${form.speed.toFixed(1)}x`">
                    <el-slider v-model="form.speed" :min="0.5" :max="2.0" :step="0.1" show-stops />
                  </el-form-item>
                  <el-form-item :label="`语调 ${form.pitch.toFixed(1)}x`">
                    <el-slider v-model="form.pitch" :min="0.5" :max="2.0" :step="0.1" show-stops />
                  </el-form-item>
                </div>
                <el-form-item :label="`音量 ${form.volume}`">
                  <el-slider v-model="form.volume" :min="0" :max="100" :step="1" />
                </el-form-item>
              </el-form>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="featureCosts['voice_tts'] || 0"
              feature-label="语音合成"
              :enabled="featureEnabled"
            />

            <el-button
              type="primary"
              class="synthesize-btn"
              :loading="loading"
              :disabled="
                !featureEnabled ||
                (activeTab === 'mimo-v2.5-tts-voiceclone' && !voiceConsent)
              "
              @click="handleSynthesize"
            >
              {{ loading ? '合成中...' : '开始合成' }}
            </el-button>
          </div>
        </section>

        <!-- 右侧：结果区 -->
        <section class="result-section">
          <div v-if="!result && !loading" class="empty-state">
            <div class="empty-illustration">
              <svg viewBox="0 0 120 120" width="96" height="96" fill="none">
                <rect x="14" y="44" width="92" height="40" rx="20" fill="#eef1ff" />
                <circle cx="34" cy="64" r="6" fill="#4D6BFE" opacity="0.85" />
                <rect x="48" y="58" width="4" height="12" rx="2" fill="#c8d3fe" />
                <rect x="56" y="54" width="4" height="20" rx="2" fill="#c8d3fe" />
                <rect x="64" y="50" width="4" height="28" rx="2" fill="#4D6BFE" opacity="0.85" />
                <rect x="72" y="54" width="4" height="20" rx="2" fill="#c8d3fe" />
                <rect x="80" y="58" width="4" height="12" rx="2" fill="#c8d3fe" />
              </svg>
            </div>
            <p class="empty-title">尚未生成语音</p>
            <p class="empty-desc">输入文本并选择模型后，点击「开始合成」</p>
          </div>

          <div v-if="loading" class="loading-state">
            <div class="progress-spinner"></div>
            <p class="loading-text">AI 正在合成语音...</p>
            <p class="loading-tip">合成需要几秒钟，请耐心等待</p>
          </div>

          <div v-if="result && !loading" class="result-card">
            <div class="result-toolbar">
              <span class="result-title">合成结果</span>
              <div class="result-actions">
                <el-button text size="small" @click="handleDownload(result)">下载音频</el-button>
              </div>
            </div>
            <div class="audio-player">
              <audio :src="result.audioUrl" controls preload="metadata"></audio>
            </div>
            <div class="result-meta">
              <div class="meta-row">
                <span class="meta-label">模型</span>
                <span class="meta-value">{{ modelLabel(result.model) }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">音色</span>
                <span class="meta-value">{{ result.voiceName }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">文本</span>
                <span class="meta-value text-ellipsis">{{ result.text }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">生成时间</span>
                <span class="meta-value">{{ formatTime(result.createdAt) }}</span>
              </div>
              <div v-if="result.pointsCost" class="meta-row">
                <span class="meta-label">消耗积分</span>
                <span class="meta-value">{{ result.pointsCost }} 积分</span>
              </div>
            </div>
          </div>

          <!-- 历史记录 -->
          <div v-if="history.length" class="history-card">
            <div class="history-title">
              历史记录
              <el-tag size="small" type="info" effect="plain">本地保存</el-tag>
            </div>
            <div class="history-list">
              <div
                v-for="(item, idx) in history"
                :key="idx"
                class="history-item"
                :class="{ active: result && result.audioUrl === item.audioUrl }"
                @click="handlePlayHistory(item)"
              >
                <div class="history-info">
                  <div class="history-name">
                    <el-tag size="small" effect="plain" type="info">{{
                      modelLabel(item.model)
                    }}</el-tag>
                    {{ item.voiceName }}
                  </div>
                  <div class="history-text text-ellipsis">{{ item.text }}</div>
                  <div class="history-time">{{ formatTime(item.createdAt) }}</div>
                </div>
                <el-button link type="primary" size="small" @click.stop="handleDownload(item)"
                  >下载</el-button
                >
                <el-button link type="danger" size="small" @click.stop="handleDeleteHistory(idx)"
                  >删除</el-button
                >
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.tts-page {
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
.result-card,
.history-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
}
.form-card {
  animation: fadeInUp 0.5s ease 0.08s both;
}
.model-tabs {
  display: flex;
  gap: 10px;
  margin-bottom: 20px;
}
.model-tab {
  flex: 1;
  padding: 12px 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.model-tab:hover {
  border-color: var(--ds-primary-light);
  background: var(--el-color-primary-light-9);
}
.model-tab.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.06);
}
.tab-name {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
}
.model-tab.active .tab-name {
  color: var(--ds-primary);
}
.tab-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  line-height: 1.4;
}
.llm-model-select {
  margin: 16px 0;
}
.llm-model-select .field-label {
  display: block;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text, #1a1a1a);
  margin-bottom: 8px;
}
.cases-block {
  margin-bottom: 20px;
  padding: 16px;
  background: linear-gradient(135deg, #f6f8ff, #f0f4ff);
  border: 1px solid #e0e7ff;
  border-radius: 12px;
}
.cases-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
}
.cases-icon {
  color: var(--ds-primary);
}
.cases-hint {
  font-size: 11px;
  font-weight: 400;
  color: var(--ds-text-tertiary);
  margin-left: 4px;
}
.cases-list {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}
.case-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
}
.case-card:hover {
  border-color: var(--ds-primary);
  box-shadow: 0 2px 8px rgba(77, 107, 254, 0.15);
  transform: translateY(-1px);
}
.case-card.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.04);
}
.case-icon {
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f0f4ff;
  border-radius: 8px;
}
.emoji-icon {
  font-size: 16px;
  line-height: 1;
}
.case-content {
  flex: 1;
  min-width: 0;
}
.case-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.case-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}
@media (max-width: 880px) {
  .cases-list {
    grid-template-columns: repeat(2, 1fr);
  }
}
.card-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
}
.char-counter {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-weight: 400;
}
.char-counter.is-over {
  color: var(--ds-danger);
}
.param-block {
  margin-top: 20px;
  padding: 18px 20px 2px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
}
.param-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 16px;
}
.param-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 8px;
  line-height: 1.5;
}
.audio-file-info {
  margin-top: 10px;
}
.consent-check {
  display: flex;
  margin-top: 14px;
  white-space: normal;
}
.consent-hint {
  color: #e6a23c;
}
.slider-row {
  display: flex;
  gap: 20px;
}
.slider-row .el-form-item {
  flex: 1;
}
.voice-option {
  display: flex;
  align-items: center;
  gap: 8px;
}
.voice-name {
  font-weight: 600;
}
.voice-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.synthesize-btn {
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
.synthesize-btn:hover {
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}
.result-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
  animation: fadeInUp 0.5s ease 0.16s both;
}
.no-perm-state {
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 16px;
  padding: 56px 32px;
  text-align: center;
}
.no-perm-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}
.no-perm-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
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
.audio-player {
  margin-bottom: 18px;
}
.audio-player audio {
  width: 100%;
}
.result-meta {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-top: 16px;
  border-top: 1px dashed var(--ds-border);
}
.meta-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  font-size: 13px;
}
.meta-label {
  min-width: 70px;
  color: var(--ds-text-tertiary);
  flex-shrink: 0;
}
.meta-value {
  color: var(--ds-text);
  word-break: break-word;
}
.text-ellipsis {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.history-card {
  padding: 20px 24px;
}
.history-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 14px;
}
.history-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 360px;
  overflow-y: auto;
}
.history-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
}
.history-item:hover {
  border-color: var(--ds-primary-light);
  background: var(--el-color-primary-light-9);
}
.history-item.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.06);
}
.history-info {
  flex: 1;
  min-width: 0;
}
.history-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  display: flex;
  align-items: center;
  gap: 6px;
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
  .slider-row {
    flex-direction: column;
    gap: 0;
  }
  .model-tabs {
    flex-direction: column;
  }
}
</style>
