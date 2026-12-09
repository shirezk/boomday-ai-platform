<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getPromptDetail } from '../api/promptGallery'
import { variableLabel, translatePlaceholders, variableMeta, isVagueValue } from '../utils/promptVariables'

const props = defineProps({
  prompt: {
    type: Object,
    required: true
  }
})

const emit = defineEmits(['use', 'rate'])

const previewVisible = ref(false)
const previewLoading = ref(false)
const previewContent = ref('')
// {{变量}} 填写值
const varValues = reactive({})

const parseVars = (text) => {
  const set = new Set()
  if (!text) return []
  const re = /\{\{\s*([^{}]+?)\s*\}\}/g
  let m
  while ((m = re.exec(text))) {
    const name = m[1].trim()
    if (name) set.add(name)
  }
  return Array.from(set)
}

const previewVars = computed(() => {
  const set = new Set([...variables.value, ...parseVars(previewContent.value)])
  return Array.from(set)
})

// 用填写值替换内容里的 {{变量}}
const resolvedContent = computed(() => {
  const text = previewContent.value || ''
  return text.replace(/\{\{\s*([^{}]+?)\s*\}\}/g, (match, key) => {
    const name = String(key).trim()
    const value = varValues[name]
    return value !== undefined && String(value).trim() !== '' ? String(value) : match
  })
})

// 预览展示时把未填写的英文变量名翻译成中文，复制/使用时仍保留原始英文占位符
const displayContent = computed(() => translatePlaceholders(resolvedContent.value))

const ensureContent = async () => {
  if (previewContent.value) return previewContent.value
  if (props.prompt.content) {
    previewContent.value = props.prompt.content
    return previewContent.value
  }
  previewLoading.value = true
  try {
    const detail = await getPromptDetail(props.prompt.id)
    previewContent.value = (detail && detail.content) || ''
    return previewContent.value
  } catch (e) {
    // 请求层已提示
    return ''
  } finally {
    previewLoading.value = false
  }
}

const openPreview = async () => {
  previewVisible.value = true
  await ensureContent()
}

const copyPreview = async () => {
  if (!previewContent.value) return
  try {
    await navigator.clipboard.writeText(resolvedContent.value)
    ElMessage.success('提示词已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择文本复制')
    }
  }
}

const tags = computed(() => {
  const t = props.prompt && props.prompt.tags
  return Array.isArray(t) ? t : []
})

const variables = computed(() => {
  const v = props.prompt && props.prompt.variables
  return Array.isArray(v) ? v : []
})

watch(
  previewVars,
  (list) => {
    for (const name of list) {
      if (varValues[name] === undefined) varValues[name] = ''
    }
  },
  { immediate: true }
)

// 预渲染变量展示文本 {{ 中文名 }},避免在模板里直接写字符串 }} 导致 Vue 编译器误判插值
const varLabels = computed(() => {
  const open = '{' + '{ '
  const close = ' }' + '}'
  return variables.value.map((v) => open + variableLabel(v) + close)
})

const usageCount = computed(() => {
  const c = props.prompt && props.prompt.usageCount
  return typeof c === 'number' ? c : 0
})

const category = computed(() => (props.prompt && props.prompt.category) || '')

const description = computed(() => (props.prompt && props.prompt.description) || '')

const isParameterTemplate = computed(() => props.prompt && props.prompt.templateKind === 'parameter')

const templateHint = computed(() => {
  if (props.prompt && props.prompt.templateHint) return props.prompt.templateHint
  return isParameterTemplate.value
    ? '参数模板：使用后只预填目标页面字段'
    : '系统指令模板：使用后作为提示词内容，不会自动注入系统提示词'
})

const variablePlaceholder = (name) => {
  const meta = variableMeta(name)
  return meta.example ? `示例：${meta.example}` : `请输入${variableLabel(name)}`
}

const variableDescription = (name) => variableMeta(name).description || ''

// 使用前先校验并替换 {{变量}}，再交给目标页面注入
const handleUse = async () => {
  const content = await ensureContent()
  const names = Array.from(
    new Set([...variables.value, ...parseVars(content || props.prompt.content || '')])
  )
  if (!names.length) {
    emit('use', props.prompt)
    return
  }
  const missing = names.filter((name) => !String(varValues[name] ?? '').trim())
  if (missing.length) {
    previewVisible.value = true
    ElMessage.warning(`请先填写变量：${missing.map(variableLabel).join('、')}`)
    return
  }
  const vague = names.filter((name) => isVagueValue(name, varValues[name]))
  if (vague.length) {
    previewVisible.value = true
    ElMessage.warning(`这些变量过于空泛，建议写得更具体：${vague.map(variableLabel).join('、')}`)
    return
  }
  // resolvedVariables 保留英文变量名与填写值的对应关系，供目标页面回填表单字段
  emit('use', { ...props.prompt, resolvedVariables: { ...varValues } })
}
const handleRate = () => emit('rate', props.prompt)

// 变量展示文本，避免模板中直接写双大括号
const varLabel = (name) => '{' + '{ ' + variableLabel(name) + ' }' + '}'
</script>

<template>
  <div class="prompt-card">
    <div class="card-top">
      <span v-if="category" class="card-category">{{ category }}</span>
      <span class="template-kind" :class="isParameterTemplate ? 'kind-param' : 'kind-system'">
        {{ isParameterTemplate ? '参数模板' : '系统指令模板' }}
      </span>
      <span class="card-usage">
        <svg
          viewBox="0 0 24 24"
          width="13"
          height="13"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
        >
          <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
          <circle cx="12" cy="12" r="3" />
        </svg>
        {{ usageCount }} 次使用
      </span>
    </div>

    <div class="card-title" title="点击查看完整提示词" @click="openPreview">
      {{ prompt.name }}
    </div>

    <div v-if="description" class="card-desc">{{ description }}</div>
    <div class="template-hint">{{ templateHint }}</div>

    <div v-if="tags.length" class="card-tags">
      <span v-for="t in tags" :key="t" class="tag-chip">{{ t }}</span>
    </div>

    <div v-if="varLabels.length" class="card-vars">
      <span class="vars-label">变量：</span>
      <span v-for="(label, idx) in varLabels" :key="idx" class="var-chip">{{ label }}</span>
    </div>

    <div class="card-actions">
      <button class="preview-btn" @click="openPreview">预览</button>
      <button class="use-btn" @click="handleUse">
        使用此模板
        <svg
          viewBox="0 0 24 24"
          width="14"
          height="14"
          fill="none"
          stroke="currentColor"
          stroke-width="2.2"
        >
          <path d="M5 12h14M13 5l7 7-7 7" />
        </svg>
      </button>
      <button class="rate-btn" title="AI 质量评分" @click="handleRate">
        <svg
          viewBox="0 0 24 24"
          width="14"
          height="14"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
        >
          <path
            d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z"
          />
        </svg>
        AI 评分
      </button>
    </div>

    <!-- 弹窗挂载到 body：卡片 hover 的 transform 会成为 fixed 定位容器，导致弹窗被限制在卡片内并闪烁 -->
    <el-dialog
      v-model="previewVisible"
      :title="prompt.name"
      width="min(640px, 94vw)"
      append-to-body
    >
      <div v-loading="previewLoading" class="preview-body">
        <!-- 有变量时支持在弹窗内填写，使用前自动替换 -->
        <div v-if="previewVars.length" class="preview-vars">
          <div class="preview-vars-title">填写变量</div>
          <div v-for="name in previewVars" :key="name" class="preview-var-row">
            <span class="preview-var-label" :title="name">{{ varLabel(name) }}</span>
            <div class="preview-var-input">
              <el-input
                v-model="varValues[name]"
                size="small"
                clearable
                :placeholder="variablePlaceholder(name)"
              />
              <span v-if="variableDescription(name)" class="var-desc">{{ variableDescription(name) }}</span>
            </div>
          </div>
        </div>
        <pre v-if="previewContent" class="preview-content">{{ displayContent }}</pre>
        <el-empty v-else description="暂无提示词内容" :image-size="80" />
      </div>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button :disabled="!previewContent" @click="copyPreview">复制提示词</el-button>
        <el-button
          type="primary"
          @click="
            previewVisible = false;
            handleUse()
          "
          >使用此模板</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.prompt-card {
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 14px;
  padding: 18px 18px 16px;
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 220px;
  transition: all 0.25s;
}

.prompt-card:hover {
  border-color: var(--ds-primary, #4d6bfe);
  box-shadow: var(--ds-shadow-hover, 0 12px 28px -10px rgba(77, 107, 254, 0.28));
  transform: translateY(-4px);
}

.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.card-category {
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-primary, #4d6bfe);
  background: rgba(77, 107, 254, 0.1);
  padding: 3px 10px;
  border-radius: 999px;
}

.card-usage {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.card-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text, #111827);
  line-height: 1.4;
  margin-bottom: 8px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  cursor: pointer;
}

.card-title:hover {
  color: var(--ds-primary, #4d6bfe);
}

.preview-btn {
  height: 38px;
  padding: 0 14px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4b5563);
  background: #fff;
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 9px;
  cursor: pointer;
  white-space: nowrap;
}

.preview-btn:hover {
  border-color: var(--ds-primary, #4d6bfe);
  color: var(--ds-primary, #4d6bfe);
}

.preview-content {
  margin: 0;
  max-height: 420px;
  overflow: auto;
  padding: 14px;
  font-family: 'JetBrains Mono', 'Fira Code', Consolas, monospace;
  font-size: 12px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--ds-text, #111827);
  background: var(--ds-bg-page, #f5f7fb);
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 10px;
}

.preview-vars {
  margin-bottom: 14px;
  padding: 12px 14px;
  background: rgba(77, 107, 254, 0.04);
  border: 1px solid rgba(77, 107, 254, 0.16);
  border-radius: 10px;
}

.preview-vars-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4b5563);
  margin-bottom: 8px;
}

.preview-var-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.preview-var-row:last-child {
  margin-bottom: 0;
}

.preview-var-label {
  min-width: 110px;
  font-family: 'JetBrains Mono', 'Fira Code', Consolas, monospace;
  font-size: 12px;
  color: #c2410c;
}

.card-desc {
  font-size: 13px;
  line-height: 1.65;
  color: var(--ds-text-secondary, #4b5563);
  flex: 1;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 10px;
}

.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.tag-chip {
  font-size: 11px;
  color: var(--ds-text-secondary, #4b5563);
  background: var(--ds-bg-page, #f5f7fb);
  padding: 3px 9px;
  border-radius: 6px;
}

.card-vars {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
}

.vars-label {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.var-chip {
  font-size: 11px;
  font-family: 'JetBrains Mono', 'Fira Code', Consolas, monospace;
  color: #c2410c;
  background: rgba(251, 146, 60, 0.12);
  padding: 2px 7px;
  border-radius: 5px;
}

.card-actions {
  margin-top: auto;
  display: flex;
  gap: 8px;
}

.use-btn {
  flex: 1;
  height: 38px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary, #4d6bfe), var(--ds-primary-dark, #3b54d4));
  border: none;
  border-radius: 9px;
  cursor: pointer;
  transition: all 0.2s;
}

.rate-btn {
  height: 38px;
  padding: 0 14px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-secondary, #4b5563);
  background: var(--ds-bg-page, #f5f7fb);
  border: 1px solid var(--ds-border, #e5e7eb);
  border-radius: 9px;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
}

.rate-btn:hover {
  border-color: var(--ds-primary, #4d6bfe);
  color: var(--ds-primary, #4d6bfe);
  background: rgba(77, 107, 254, 0.06);
}

.use-btn:hover {
  filter: brightness(1.05);
  box-shadow: 0 10px 22px -10px rgba(77, 107, 254, 0.65);
}

.use-btn:active {
  transform: translateY(1px);
}

.template-kind {
  font-size: 11px;
  font-weight: 600;
  padding: 3px 8px;
  border-radius: 999px;
  margin-left: auto;
}

.kind-param {
  color: #047857;
  background: rgba(16, 185, 129, 0.12);
}

.kind-system {
  color: #b45309;
  background: rgba(245, 158, 11, 0.14);
}

.template-hint {
  font-size: 11px;
  line-height: 1.5;
  color: var(--ds-text-tertiary, #9ca3af);
  margin: -4px 0 10px;
}

.preview-var-input {
  flex: 1;
  min-width: 0;
}

.var-desc {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  color: var(--ds-text-tertiary, #9ca3af);
}
</style>
