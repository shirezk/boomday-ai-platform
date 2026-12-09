<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Switch, InfoFilled } from '@element-plus/icons-vue'
import { getLanguages, translateText, matchGlossary } from '../../api/translate'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'

const { requireFeature } = useFeaturePermission()
const MAX_TEXT = 5000

// 风格选项
const STYLE_OPTIONS = [
  { value: 'formal', label: '正式' },
  { value: 'colloquial', label: '口语' },
  { value: 'academic', label: '学术' },
  { value: 'literary', label: '文学' }
]

const form = reactive({
  sourceLang: 'auto',
  targetLang: 'en',
  style: 'formal',
  text: ''
})

const languages = ref([])
const loading = ref(false)
const glossaryLoading = ref(false)
const result = ref(null)
const glossaryResult = ref(null)
// 双语对照模式开关
const bilingualMode = ref(true)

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
    const res = await estimatePointsByFeature('translate_text')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

const charCount = computed(() => form.text.length)

const sourceLangLabel = computed(() => {
  if (form.sourceLang === 'auto') return '自动检测'
  const lang = languages.value.find((l) => l.code === form.sourceLang)
  return lang ? lang.name : form.sourceLang
})

const targetLangLabel = computed(() => {
  const lang = languages.value.find((l) => l.code === form.targetLang)
  return lang ? lang.name : form.targetLang
})

async function loadLanguages() {
  try {
    const data = await getLanguages()
    languages.value = data || []
  } catch (e) {
    languages.value = []
  }
}

// 交换源语言与目标语言
const handleSwapLang = () => {
  // 自动检测时不允许交换为目标
  if (form.sourceLang === 'auto') {
    ElMessage.info('自动检测模式下无法交换，请先选择具体源语言')
    return
  }
  const tmp = form.sourceLang
  form.sourceLang = form.targetLang
  form.targetLang = tmp
  // 若已有结果，将译文回填到源文本框
  if (result.value && result.value.translatedText) {
    form.text = result.value.translatedText
    result.value = null
  }
}

const handleTranslate = async () => {
  if (!requireFeature('translate_text')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.text.trim()) {
    ElMessage.warning('请输入待翻译文本')
    return
  }
  if (!form.targetLang) {
    ElMessage.warning('请选择目标语言')
    return
  }
  loading.value = true
  result.value = null
  try {
    const payload = {
      text: form.text.trim(),
      sourceLang: form.sourceLang,
      targetLang: form.targetLang,
      style: form.style
    }
    const data = await translateText(payload)
    result.value = data
    ElMessage.success('翻译完成')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

// 术语匹配(可选)
const handleGlossary = async () => {
  if (!requireFeature('translate_text')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.text.trim()) {
    ElMessage.warning('请输入文本后再进行术语匹配')
    return
  }
  glossaryLoading.value = true
  glossaryResult.value = null
  try {
    const data = await matchGlossary({ text: form.text.trim() })
    glossaryResult.value = data
    ElMessage.success('术语匹配完成')
  } catch (e) {
    // ignore
  } finally {
    glossaryLoading.value = false
  }
}

// 复制译文
const handleCopy = async () => {
  if (!result.value || !result.value.translatedText) {
    ElMessage.warning('暂无译文可复制')
    return
  }
  try {
    await navigator.clipboard.writeText(result.value.translatedText)
    ElMessage.success('译文已复制到剪贴板')
  } catch (e) {
    // 兼容降级
    const textarea = document.createElement('textarea')
    textarea.value = result.value.translatedText
    document.body.appendChild(textarea)
    textarea.select()
    document.execCommand('copy')
    document.body.removeChild(textarea)
    ElMessage.success('译文已复制到剪贴板')
  }
}

// 清空内容
const handleClear = () => {
  form.text = ''
  result.value = null
  glossaryResult.value = null
}

onMounted(() => {
  loadLanguages()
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

// 应用市场/案例复用预填：写入原文、语言与风格
useTemplatePrefill(form)
</script>

<template>
  <div class="translate-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">AI 文本翻译</h1>
        <p class="section-subtitle">多语言互译，支持自动检测、风格切换与术语提示</p>
      </div>

      <!-- 顶部：语言与风格选择 -->
      <el-card class="config-card" shadow="never">
        <div class="config-bar">
          <div class="lang-group">
            <div class="lang-item">
              <span class="lang-label">源语言</span>
              <el-select v-model="form.sourceLang" placeholder="选择源语言" style="width: 160px">
                <el-option label="自动检测" value="auto" />
                <el-option
                  v-for="lang in languages"
                  :key="lang.code"
                  :label="lang.name"
                  :value="lang.code"
                />
              </el-select>
            </div>
            <el-button circle class="swap-btn" title="交换语言" @click="handleSwapLang">
              <el-icon><Switch /></el-icon>
            </el-button>
            <div class="lang-item">
              <span class="lang-label">目标语言</span>
              <el-select v-model="form.targetLang" placeholder="选择目标语言" style="width: 160px">
                <el-option
                  v-for="lang in languages"
                  :key="lang.code"
                  :label="lang.name"
                  :value="lang.code"
                />
              </el-select>
            </div>
          </div>
          <div class="lang-item">
            <span class="lang-label">翻译风格</span>
            <el-select v-model="form.style" style="width: 120px">
              <el-option
                v-for="opt in STYLE_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
          </div>
        </div>
      </el-card>

      <!-- 双语对照区 -->
      <el-card class="content-card" shadow="never">
        <div class="bilingual-toolbar">
          <span class="card-title">翻译内容</span>
          <el-switch v-model="bilingualMode" active-text="双语对照" inactive-text="仅译文" />
        </div>
        <el-row :gutter="16" class="bilingual-row">
          <!-- 输入框常显：仅译文模式下以整行展示，避免切换模式后输入区消失 -->
          <el-col
            :xs="24"
            :span="bilingualMode ? 12 : 24"
            :class="{ 'stacked-pane': !bilingualMode }"
          >
            <div class="text-pane source-pane">
              <div class="pane-header">
                <span class="pane-title">{{ sourceLangLabel }}</span>
                <span class="char-counter" :class="{ 'is-over': charCount > MAX_TEXT }">
                  {{ charCount }} / {{ MAX_TEXT }}
                </span>
              </div>
              <el-input
                v-model="form.text"
                type="textarea"
                :rows="14"
                placeholder="请输入待翻译的文本内容..."
                maxlength="5000"
                resize="vertical"
                class="text-input"
              />
            </div>
          </el-col>
          <el-col :xs="24" :span="bilingualMode ? 12 : 24">
            <div class="text-pane target-pane">
              <div class="pane-header">
                <span class="pane-title">{{ targetLangLabel }}</span>
                <span v-if="result && result.detectedLang" class="detected-tag">
                  检测: {{ result.detectedLang }}
                </span>
              </div>
              <div v-loading="loading" class="translated-box" element-loading-text="AI 翻译中...">
                <template v-if="result && result.translatedText">
                  <div class="translated-text">{{ result.translatedText }}</div>
                  <div
                    v-if="result.alternatives && result.alternatives.length"
                    class="alternatives"
                  >
                    <div class="alt-title">备选译文</div>
                    <div v-for="(alt, idx) in result.alternatives" :key="idx" class="alt-item">
                      <span class="alt-index">{{ idx + 1 }}</span>
                      <span class="alt-text">{{ alt }}</span>
                    </div>
                  </div>
                </template>
                <div v-else-if="!loading" class="empty-translated">
                  <p class="empty-tip">译文将在此处展示</p>
                </div>
              </div>
            </div>
          </el-col>
        </el-row>
      </el-card>

      <!-- 底部操作按钮 -->
      <el-card class="action-card" shadow="never">
        <PointsEstimate
          :balance="points ?? 0"
          :cost="featureCosts['translate_text'] || 0"
          feature-label="文本翻译"
          :enabled="featureEnabled"
        />

        <div class="action-bar">
          <div class="action-left">
            <el-button
              type="primary"
              :loading="loading"
              :disabled="!featureEnabled"
              @click="handleTranslate"
            >
              {{ loading ? '翻译中...' : '开始翻译' }}
            </el-button>
            <el-button :disabled="loading" @click="handleCopy">复制译文</el-button>
            <el-button :disabled="loading" @click="handleSwapLang">交换语言</el-button>
            <el-button :disabled="loading" @click="handleClear">清空</el-button>
            <el-button
              :loading="glossaryLoading"
              :disabled="loading || !featureEnabled"
              plain
              @click="handleGlossary"
            >
              术语提示
            </el-button>
          </div>
        </div>
        <!-- 后端文本翻译接口未提供 glossary 参数，术语库仅作参考 -->
        <div class="glossary-hint">
          <el-icon><InfoFilled /></el-icon>
          <span>术语库仅作参考：当前版本的翻译请求不会自动套用术语库结果</span>
        </div>
      </el-card>

      <!-- 术语匹配结果(可选) -->
      <el-card v-if="glossaryResult" class="glossary-card" shadow="never">
        <div class="card-title">术语匹配建议</div>
        <el-table :data="glossaryResult.matches" border stripe size="small">
          <el-table-column prop="term" label="术语" min-width="140" />
          <el-table-column prop="suggested" label="建议译法" min-width="160" />
          <el-table-column prop="type" label="类型" min-width="100" />
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.translate-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page, #f5f7fa);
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
  color: var(--ds-text, #1d2129);
  margin: 0 0 8px;
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary, #86909c);
  margin: 0;
}
.config-card,
.content-card,
.action-card,
.glossary-card {
  margin-bottom: 16px;
  border-radius: 16px;
  border: 1px solid var(--ds-border, #e5e6eb);
  animation: fadeInUp 0.5s ease 0.08s both;
}
.content-card {
  animation-delay: 0.16s;
}
.action-card {
  animation-delay: 0.24s;
}
.config-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
}
.lang-group {
  display: flex;
  align-items: center;
  gap: 12px;
}
.lang-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.lang-label {
  font-size: 12px;
  color: var(--ds-text-tertiary, #86909c);
  font-weight: 500;
}
.swap-btn {
  margin-top: 22px;
}
.bilingual-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.card-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text, #1d2129);
}
.bilingual-row {
  margin: 0 !important;
}
/* 仅译文模式下输入区独占一行，与译文区留出间距 */
.stacked-pane {
  margin-bottom: 16px;
}
.text-pane {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.pane-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  padding: 0 2px;
}
.pane-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4e5969);
}
.char-counter {
  font-size: 12px;
  color: var(--ds-text-tertiary, #86909c);
}
.char-counter.is-over {
  color: var(--ds-danger, #f53f3f);
}
.detected-tag {
  font-size: 12px;
  color: var(--ds-primary, #4d6bfe);
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
}
:deep(.text-input .el-textarea__inner) {
  font-size: 14px;
  line-height: 1.7;
  border-radius: 10px;
}
.translated-box {
  min-height: 320px;
  padding: 14px 16px;
  border: 1px solid var(--ds-border, #e5e6eb);
  border-radius: 10px;
  background: var(--ds-bg-page, #f7f8fa);
  overflow-y: auto;
}
.translated-text {
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text, #1d2129);
  white-space: pre-wrap;
  word-break: break-word;
}
.alternatives {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px dashed var(--ds-border, #e5e6eb);
}
.alt-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary, #86909c);
  margin-bottom: 8px;
}
.alt-item {
  display: flex;
  gap: 8px;
  font-size: 13px;
  line-height: 1.7;
  padding: 4px 0;
  color: var(--ds-text-secondary, #4e5969);
}
.alt-index {
  flex-shrink: 0;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--ds-primary, #4d6bfe);
  color: #fff;
  font-size: 11px;
  text-align: center;
  line-height: 18px;
  margin-top: 2px;
}
.empty-translated {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  min-height: 280px;
}
.empty-tip {
  font-size: 13px;
  color: var(--ds-text-tertiary, #c9cdd4);
  margin: 0;
}
.action-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}
.action-left {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.points-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-tertiary, #86909c);
}
.glossary-card {
  animation-delay: 0.32s;
}

.glossary-hint {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #86909c);
  background: var(--ds-bg-page, #f7f8fa);
  border-radius: 8px;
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
  .config-bar {
    flex-direction: column;
    align-items: flex-start;
  }
  .lang-group {
    flex-wrap: wrap;
  }
  .swap-btn {
    margin-top: 0;
  }
}
</style>
