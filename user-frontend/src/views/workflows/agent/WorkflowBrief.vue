<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createWorkflowRun,
  getLatestWorkflowInput,
  getWorkflowDefinition,
  quoteWorkflow
} from '../../../api/workflowAgent'
import { uploadMedia } from '../../../api/media'
import { getBrand, getBrands } from '../../../api/brand'
import { getVoiceModels } from '../../../api/voice'
import { listAccounts } from '../../../api/account'
import { assistField } from '../../../api/generate'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const definition = ref(null)
const form = reactive({})
const errors = reactive({})
const brands = ref([])
const voices = ref([])
const accounts = ref([])
const quality = ref('standard')
const optionalSteps = reactive({})
const withCheckpoint = ref(false)
const quote = ref(null)
const quoting = ref(false)
const submitting = ref(false)
const initialized = ref(false)
const uploadingField = ref('')
const aiHelpingField = ref('')
const brandHint = ref('')
const now = ref(Date.now())
let clockTimer = null
let draftTimer = null

const SENSITIVE_WORDS = ['最好', '第一', '绝对', '100%', '国家级', '顶级', '万能', '永久', '零风险', '史无前例']

const QUALITY_OPTIONS = [
  { value: 'fast', label: '快速', desc: '成本最低，适合先看效果' },
  { value: 'standard', label: '标准', desc: '默认档位，效果与成本均衡' },
  { value: 'fine', label: '精细', desc: '更多配图与更好模型，成本最高' }
]

const PLATFORM_BY_WORKFLOW = {
  xhs_note_pack: '小红书',
  douyin_product_video: '抖音',
  wechat_article_pack: '公众号',
  ecommerce_launch_pack: '淘宝',
  brand_weekly_pack: '小红书'
}

const optionalStepList = computed(() => {
  if (!definition.value) return []
  return (definition.value.steps || []).filter((step) => step.optional)
})

const hasCheckpoint = computed(() =>
  (definition.value?.steps || []).some((step) => step.checkpoint)
)

const quoteExpired = computed(() =>
  !!quote.value && !!quote.value.expiresAt && now.value > quote.value.expiresAt
)

const quoteRemain = computed(() => {
  if (!quote.value?.expiresAt) return 0
  return Math.max(0, Math.ceil((quote.value.expiresAt - now.value) / 1000))
})

const draftKey = computed(() => `workflow_brief_${route.params.code}`)

const load = async () => {
  loading.value = true
  try {
    definition.value = await getWorkflowDefinition(route.params.code)
    initForm()
    restoreReplay()
    restoreDraft()
  } catch (e) {
    ElMessage.error(e.message || '工作流加载失败')
  } finally {
    loading.value = false
  }
}

const initForm = () => {
  for (const field of definition.value.inputSchema || []) {
    if (field.defaultValue !== undefined && field.defaultValue !== null) {
      form[field.key] = field.defaultValue
    } else if (field.type === 'switch') {
      form[field.key] = false
    } else if (field.type === 'image-upload' || field.type === 'multi-select') {
      form[field.key] = []
    } else {
      form[field.key] = ''
    }
  }
  for (const step of definition.value.steps || []) {
    if (step.optional) {
      optionalSteps[step.key] = step.defaultEnabled
    }
  }
  initialized.value = true
}

const applyInput = (input, options) => {
  if (input) {
    for (const field of definition.value.inputSchema || []) {
      if (input[field.key] !== undefined && input[field.key] !== null) {
        form[field.key] = input[field.key]
      }
    }
  }
  if (options) {
    if (options.quality) quality.value = options.quality
    if (options.optionalSteps) {
      for (const key of Object.keys(optionalSteps)) {
        if (options.optionalSteps[key] !== undefined) {
          optionalSteps[key] = !!options.optionalSteps[key]
        }
      }
    }
    if (options.checkpoint !== undefined) withCheckpoint.value = !!options.checkpoint
  }
  quote.value = null
}

const restoreReplay = () => {
  try {
    const raw = sessionStorage.getItem('workflow_replay')
    if (!raw) return
    sessionStorage.removeItem('workflow_replay')
    const replay = JSON.parse(raw)
    if (replay.workflowCode && replay.workflowCode !== definition.value.code) return
    applyInput(replay.input, replay.options)
    ElMessage.info('已带入历史运行的输入，可修改后重新生成')
  } catch (e) {
    /* 回放数据损坏时忽略 */
  }
}

const restoreDraft = () => {
  try {
    const raw = localStorage.getItem(draftKey.value)
    if (!raw) return
    const draft = JSON.parse(raw)
    applyInput(draft.form, draft.options)
    ElMessage.info('已恢复上次未提交的内容')
  } catch (e) {
    /* 草稿损坏时忽略 */
  }
}

const saveDraft = () => {
  if (!initialized.value) return
  try {
    localStorage.setItem(draftKey.value, JSON.stringify({
      form,
      options: {
        quality: quality.value,
        optionalSteps,
        checkpoint: withCheckpoint.value
      }
    }))
  } catch (e) {
    /* 本地存储不可用时忽略 */
  }
}

const loadHistory = async () => {
  try {
    const data = await getLatestWorkflowInput(definition.value.code)
    if (!data || !data.input) {
      ElMessage.info('暂无历史运行记录')
      return
    }
    applyInput(data.input, data.options)
    ElMessage.success('已带入上次输入')
  } catch (e) {
    ElMessage.error(e.message || '历史输入加载失败')
  }
}

const loadOptions = async () => {
  try {
    brands.value = (await getBrands()) || []
  } catch (e) {
    brands.value = []
  }
  try {
    voices.value = (await getVoiceModels()) || []
  } catch (e) {
    voices.value = []
  }
  try {
    accounts.value = (await listAccounts()) || []
  } catch (e) {
    accounts.value = []
  }
}

watch(
  () => [form.withAudio, form.withCompose, form.withPublish, form.withLayout, form.withDetail],
  () => {
    if (!initialized.value) return
    if (optionalSteps.voice !== undefined) optionalSteps.voice = !!form.withAudio
    if (optionalSteps.compose !== undefined) optionalSteps.compose = !!form.withCompose
    if (optionalSteps.publish !== undefined) optionalSteps.publish = !!form.withPublish
    if (optionalSteps.layout !== undefined) optionalSteps.layout = !!form.withLayout
    if (optionalSteps.detail_page !== undefined) optionalSteps.detail_page = !!form.withDetail
    quote.value = null
  }
)

watch(
  () => JSON.stringify({ form, quality, optionalSteps, withCheckpoint }),
  () => {
    if (initialized.value) {
      quote.value = null
      Object.keys(errors).forEach((key) => delete errors[key])
      if (draftTimer) clearTimeout(draftTimer)
      draftTimer = setTimeout(saveDraft, 500)
    }
  }
)

const validate = () => {
  let first = null
  for (const field of definition.value.inputSchema || []) {
    delete errors[field.key]
    if (!field.required) continue
    const value = form[field.key]
    if (value === undefined || value === null || String(value).trim() === ''
      || (Array.isArray(value) && value.length === 0)) {
      errors[field.key] = `请填写${field.label}`
      if (!first) first = field.key
    }
  }
  if (first) {
    const el = document.getElementById(`field-${first}`)
    if (el && el.scrollIntoView) el.scrollIntoView({ behavior: 'smooth', block: 'center' })
    return false
  }
  return true
}

const checkSensitive = () => {
  const text = (definition.value.inputSchema || [])
    .filter((field) => ['text', 'textarea'].includes(field.type))
    .map((field) => form[field.key] || '')
    .join(' ')
  const hits = SENSITIVE_WORDS.filter((word) => text.includes(word))
  if (hits.length) {
    ElMessage.warning(`内容可能包含极限词：${hits.join('、')}，请确认后再提交`)
  }
}

const payload = () => ({
  workflowCode: definition.value.code,
  input: { ...form },
  options: {
    quality: quality.value,
    optionalSteps: { ...optionalSteps },
    checkpoint: withCheckpoint.value
  }
})

const handleQuote = async (silent = false) => {
  if (!validate()) return null
  quoting.value = true
  try {
    const result = await quoteWorkflow(payload())
    quote.value = result
    if (!silent && !result.sufficient) {
      ElMessage.warning(`积分不足，还差 ${result.estimatedPoints - result.balance} 积分`)
    }
    return result
  } catch (e) {
    if (!silent) ElMessage.error(e.message || '报价失败')
    return null
  } finally {
    quoting.value = false
  }
}

const start = async () => {
  if (!validate() || submitting.value) return
  checkSensitive()
  submitting.value = true
  try {
    let result = quote.value
    if (!result || quoteExpired.value) {
      result = await handleQuote(true)
    }
    if (!result) return
    if (!result.sufficient) {
      ElMessage.error(`积分不足，还差 ${result.estimatedPoints - result.balance} 积分`)
      return
    }
    if (result.estimatedPoints > 2000) {
      try {
        await ElMessageBox.confirm(
          `本次运行预计消耗 ${result.estimatedPoints} 积分，是否继续？`,
          '高积分确认',
          { type: 'warning', confirmButtonText: '继续生成', cancelButtonText: '返回修改' }
        )
      } catch (e) {
        return
      }
    }
    const idempotencyKey =
      typeof crypto !== 'undefined' && crypto.randomUUID
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(36).slice(2)}`
    const options = {
      ...payload().options,
      confirmHighPoints: result.estimatedPoints > 2000
    }
    const run = await createWorkflowRun({ ...payload(), options, idempotencyKey })
    try {
      localStorage.removeItem(draftKey.value)
    } catch (e) {
      /* 忽略 */
    }
    ElMessage.success('已开始生成')
    router.push(`/workflows/agent/runs/${run.runId}`)
  } catch (e) {
    ElMessage.error(e.message || '创建运行失败')
  } finally {
    submitting.value = false
  }
}

const compressImage = (file) => new Promise((resolve, reject) => {
  const url = URL.createObjectURL(file)
  const image = new Image()
  image.onload = () => {
    const maxSide = 2048
    const scale = Math.min(1, maxSide / Math.max(image.width, image.height))
    if (scale >= 1 && file.size <= 8 * 1024 * 1024) {
      URL.revokeObjectURL(url)
      resolve(file)
      return
    }
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(image.width * scale)
    canvas.height = Math.round(image.height * scale)
    const context = canvas.getContext('2d')
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    canvas.toBlob((blob) => {
      URL.revokeObjectURL(url)
      if (!blob) {
        reject(new Error('图片压缩失败'))
        return
      }
      resolve(new File([blob], file.name.replace(/\.\w+$/, '.jpg'), { type: 'image/jpeg' }))
    }, 'image/jpeg', 0.86)
  }
  image.onerror = () => {
    URL.revokeObjectURL(url)
    reject(new Error('图片读取失败'))
  }
  image.src = url
})

const handleImageChange = async (field, uploadFile) => {
  const raw = uploadFile?.raw
  if (!raw) return
  if (!/^image\/(jpeg|png|webp)$/.test(raw.type)) {
    ElMessage.warning('仅支持 jpg/png/webp 图片')
    return
  }
  const list = form[field.key] || []
  if (field.maxCount && list.length >= field.maxCount) {
    ElMessage.warning(`最多上传 ${field.maxCount} 张`)
    return
  }
  uploadingField.value = field.key
  try {
    const file = await compressImage(raw)
    if (file.size > 8 * 1024 * 1024) {
      ElMessage.warning('压缩后仍超过 8MB，请换一张图片')
      return
    }
    const url = await uploadMedia(file)
    form[field.key] = [...list, url]
  } catch (e) {
    if (!e || !e.__notified) ElMessage.error(e.message || '图片上传失败')
  } finally {
    uploadingField.value = ''
  }
}

const removeImage = (field, index) => {
  const list = form[field.key] || []
  form[field.key] = list.filter((_, i) => i !== index)
}

const aiHelp = async (field) => {
  if (aiHelpingField.value) return
  aiHelpingField.value = field.key
  try {
    const selectedBrand = brands.value.find((brand) => brand.id === form.brandId)
    const brandName = (selectedBrand?.name || '').trim()
    const contextFields = (definition.value.inputSchema || [])
      .filter((item) => item.key !== field.key
        && ['text', 'textarea', 'select', 'radio'].includes(item.type)
        && form[item.key])
      .map((item) => `${item.label}：${form[item.key]}`)
    const searchTerms = (definition.value.inputSchema || [])
      .filter((item) => ['text', 'textarea', 'select'].includes(item.type) && form[item.key])
      .map((item) => String(form[item.key]).trim())
      .filter(Boolean)
    const searchQuery = [brandName, ...searchTerms].filter(Boolean).join(' ').slice(0, 80)
    const result = await assistField({
      workflowName: definition.value.name,
      fieldLabel: field.label,
      fieldType: field.type,
      maxLength: field.maxLength || undefined,
      options: field.options || [],
      context: contextFields.join('\n'),
      brand: brandName || undefined,
      brandId: brandName ? form.brandId : undefined,
      enableBrandSearch: true,
      searchQuery: searchQuery || undefined,
      platform: PLATFORM_BY_WORKFLOW[definition.value.code] || '小红书'
    })
    const content = result?.content || ''
    if (!content) {
      ElMessage.warning('AI 未返回内容，请稍后重试')
      return
    }
    form[field.key] = content.length > (field.maxLength || 1000)
      ? content.slice(0, field.maxLength || 1000)
      : content
    const sourceCount = result?.brandSearchSources?.length || 0
    ElMessage.success(sourceCount
      ? `已参考 ${sourceCount} 条联网检索信息并填入内容`
      : '已填入 AI 生成内容')
  } catch (e) {
    ElMessage.error(e.message || 'AI 帮写失败')
  } finally {
    aiHelpingField.value = ''
  }
}

const handleBrandChange = async (value) => {
  brandHint.value = ''
  if (!value) return
  try {
    const brand = await getBrand(value)
    if (!brand) return
    if (brand.tone && form.tone !== undefined) {
      form.tone = brand.tone
    }
    if (brand.bannedWords) {
      brandHint.value = `品牌禁用词：${brand.bannedWords}`
    }
    if (brand.toneGuidelines) {
      brandHint.value = `${brandHint.value ? brandHint.value + '；' : ''}品牌语气：${brand.toneGuidelines}`
    }
  } catch (e) {
    /* 品牌详情加载失败不影响填写 */
  }
}

const voiceLabel = (voice) => `${voice.name}（${voice.gender || '通用'}）`

const totalSeconds = computed(() => definition.value?.estimatedSeconds || 0)

onMounted(async () => {
  await load()
  await loadOptions()
  clockTimer = setInterval(() => {
    now.value = Date.now()
  }, 1000)
})

onBeforeUnmount(() => {
  if (clockTimer) clearInterval(clockTimer)
  if (draftTimer) clearTimeout(draftTimer)
})
</script>

<template>
  <div v-loading="loading" class="workflow-brief">
    <header class="header">
      <div>
        <el-button text @click="router.push(`/workflows/agent/${route.params.code}`)">返回详情</el-button>
        <h1>{{ definition?.name || '填写需求' }}</h1>
        <p>只需填写一次，后续步骤会自动带入</p>
      </div>
      <el-button plain @click="loadHistory">带入上次输入</el-button>
    </header>

    <div v-if="definition" class="layout">
      <section class="form-panel">
        <el-form label-position="top">
          <el-form-item
            v-for="field in definition.inputSchema"
            :id="`field-${field.key}`"
            :key="field.key"
            :label="field.label"
            :required="field.required"
            :error="errors[field.key]"
          >
            <div
              v-if="field.type === 'text' || field.type === 'textarea'"
              class="field-row"
              :class="{ 'textarea-row': field.type === 'textarea' }"
            >
              <el-input
                v-if="field.type === 'text'"
                v-model="form[field.key]"
                :maxlength="field.maxLength || 100"
                show-word-limit
                :placeholder="field.placeholder || `请输入${field.label}`"
              />
              <el-input
                v-else
                v-model="form[field.key]"
                type="textarea"
                :rows="4"
                :maxlength="field.maxLength || 500"
                show-word-limit
                :placeholder="field.placeholder || `请输入${field.label}`"
              />
              <el-button
                class="ai-button"
                size="small"
                plain
                :loading="aiHelpingField === field.key"
                @click="aiHelp(field)"
              >
                AI 帮我写
              </el-button>
            </div>

            <el-select
              v-else-if="field.type === 'select'"
              v-model="form[field.key]"
              clearable
              style="width: 100%"
              :placeholder="`请选择${field.label}`"
            >
              <el-option v-for="opt in field.options" :key="opt" :label="opt" :value="opt" />
            </el-select>

            <el-select
              v-else-if="field.type === 'multi-select'"
              v-model="form[field.key]"
              multiple
              clearable
              style="width: 100%"
              :placeholder="`请选择${field.label}`"
            >
              <el-option v-for="opt in field.options" :key="opt" :label="opt" :value="opt" />
            </el-select>

            <el-radio-group v-else-if="field.type === 'radio'" v-model="form[field.key]">
              <el-radio-button v-for="opt in field.options" :key="opt" :value="opt">
                {{ opt }}
              </el-radio-button>
            </el-radio-group>

            <el-switch v-else-if="field.type === 'switch'" v-model="form[field.key]" />

            <template v-else-if="field.type === 'brand'">
              <el-select
                v-model="form[field.key]"
                clearable
                filterable
                style="width: 100%"
                :placeholder="brands.length ? '选择品牌（可选）' : '暂无可选品牌'"
                @change="handleBrandChange"
              >
                <el-option v-for="brand in brands" :key="brand.id" :label="brand.name" :value="brand.id" />
              </el-select>
              <p v-if="brandHint" class="brand-hint">{{ brandHint }}</p>
            </template>

            <el-select
              v-else-if="field.type === 'voice'"
              v-model="form[field.key]"
              clearable
              filterable
              allow-create
              default-first-option
              style="width: 100%"
              placeholder="默认音色"
            >
              <el-option
                v-for="voice in voices"
                :key="voice.voiceId"
                :label="voiceLabel(voice)"
                :value="voice.voiceId"
              />
            </el-select>

            <el-select
              v-else-if="field.type === 'platform-account'"
              v-model="form[field.key]"
              clearable
              filterable
              style="width: 100%"
              :placeholder="accounts.length ? '选择发布账号（可选）' : '暂无已授权账号'"
            >
              <el-option
                v-for="account in accounts"
                :key="account.id"
                :label="`${account.platform || ''} ${account.nickname || account.accountName || account.id}`"
                :value="account.id"
              />
            </el-select>

            <div v-else-if="field.type === 'image-upload'" class="image-field">
              <div class="image-list">
                <div v-for="(url, index) in form[field.key] || []" :key="url" class="image-item">
                  <img :src="url" alt="上传图片" />
                  <button type="button" class="remove" @click="removeImage(field, index)">×</button>
                </div>
                <el-upload
                  v-if="!field.maxCount || (form[field.key] || []).length < field.maxCount"
                  :auto-upload="false"
                  :show-file-list="false"
                  accept="image/jpeg,image/png,image/webp"
                  :disabled="uploadingField === field.key"
                  @change="(file) => handleImageChange(field, file)"
                >
                  <div class="upload-box">
                    <span class="plus">+</span>
                    <span>{{ uploadingField === field.key ? '上传中' : '上传图片' }}</span>
                  </div>
                </el-upload>
              </div>
              <p class="field-tip">
                支持 jpg/png/webp，自动压缩到长边 2048px 以内，单张不超过 8MB{{
                  field.maxCount ? `，最多 ${field.maxCount} 张` : ''
                }}
              </p>
            </div>

            <el-input
              v-else
              v-model="form[field.key]"
              :placeholder="field.placeholder || `请输入${field.label}`"
            />
          </el-form-item>
        </el-form>

        <div class="section">
          <h3>质量档位</h3>
          <div class="quality-list">
            <button
              v-for="option in QUALITY_OPTIONS"
              :key="option.value"
              type="button"
              class="quality-card"
              :class="{ active: quality === option.value }"
              @click="quality = option.value"
            >
              <strong>{{ option.label }}</strong>
              <span>{{ option.desc }}</span>
            </button>
          </div>
        </div>

        <div v-if="optionalStepList.length || hasCheckpoint" class="section">
          <h3>执行选项</h3>
          <div v-for="step in optionalStepList" :key="step.key" class="optional-row">
            <div>
              <strong>{{ step.name }}</strong>
              <span class="step-cost">按实际生成数量计费</span>
            </div>
            <el-switch v-model="optionalSteps[step.key]" />
          </div>
          <div v-if="hasCheckpoint" class="optional-row">
            <div>
              <strong>关键节点确认</strong>
              <span class="step-cost">高成本步骤执行前暂停，5 分钟未操作按默认策略继续</span>
            </div>
            <el-switch v-model="withCheckpoint" />
          </div>
        </div>
      </section>

      <aside class="quote-panel">
        <div class="quote-card">
          <h3>本次方案</h3>
          <p class="muted">预计耗时约 {{ Math.max(1, Math.ceil(totalSeconds / 60)) }} 分钟</p>
          <el-button :loading="quoting" plain style="width: 100%" @click="handleQuote(false)">
            计算积分
          </el-button>

          <template v-if="quote">
            <div class="quote-total">
              <span>预计积分</span>
              <strong>{{ quote.estimatedPoints }}</strong>
            </div>
            <div v-if="quote.originalPoints !== quote.estimatedPoints" class="quote-row">
              <span>原价 / 会员折扣</span>
              <span>{{ quote.originalPoints }} → {{ Math.round(quote.discount * 100) / 10 }} 折</span>
            </div>
            <div class="quote-row">
              <span>当前余额</span>
              <span :class="{ danger: !quote.sufficient }">{{ quote.balance }}</span>
            </div>
            <div class="quote-row">
              <span>报价有效期</span>
              <span :class="{ danger: quoteExpired }">
                {{ quoteExpired ? '已过期，请重新计算' : `${quoteRemain} 秒` }}
              </span>
            </div>
            <ul class="breakdown">
              <li v-for="item in quote.breakdown" :key="item.stepKey">
                <span>{{ item.name }}</span>
                <span v-if="!item.permitted" class="danger">需升级会员</span>
                <span v-else-if="!item.available" class="danger">暂不可用</span>
                <span v-else>{{ item.enabled ? `${item.points} 积分` : '已关闭' }}</span>
              </li>
            </ul>
            <el-alert
              v-for="warning in quote.warnings"
              :key="`${warning.code}-${warning.stepKey}`"
              class="warning"
              :type="warning.code === 'POINTS_INSUFFICIENT' ? 'error' : 'warning'"
              :title="warning.message"
              :closable="false"
              show-icon
            />
          </template>

          <el-button
            type="primary"
            size="large"
            style="width: 100%; margin-top: 16px"
            :loading="submitting"
            :disabled="quote ? !quote.sufficient : false"
            @click="start"
          >
            开始生成
          </el-button>
          <el-button
            v-if="quote && !quote.sufficient"
            text
            type="primary"
            style="width: 100%"
            @click="router.push('/credits/recharge')"
          >
            去充值
          </el-button>
          <p class="fine-print">开始后按步骤扣费，失败步骤自动退款；取消后未开始步骤不扣费。</p>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.workflow-brief {
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px;
}
.header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.header h1 {
  margin: 8px 0;
  font-size: 26px;
}
.header p {
  margin: 0;
  color: #6b7280;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 20px;
  margin-top: 20px;
}
.form-panel {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  padding: 20px;
}
.field-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}
.field-row.textarea-row {
  align-items: flex-start;
}
.ai-button {
  flex-shrink: 0;
}
.brand-hint {
  margin: 6px 0 0;
  color: #d97706;
  font-size: 12px;
}
.section {
  margin-top: 12px;
  padding-top: 16px;
  border-top: 1px solid #f3f4f6;
}
.section h3 {
  margin: 0 0 12px;
  font-size: 15px;
}
.quality-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}
.quality-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  background: #fff;
  text-align: left;
  cursor: pointer;
}
.quality-card.active {
  border-color: #2563eb;
  background: #eff6ff;
}
.quality-card strong {
  font-size: 14px;
}
.quality-card span {
  color: #6b7280;
  font-size: 12px;
  line-height: 1.4;
}
.optional-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px dashed #f3f4f6;
}
.optional-row:last-child {
  border-bottom: none;
}
.optional-row strong {
  display: block;
  font-size: 14px;
}
.step-cost {
  color: #9ca3af;
  font-size: 12px;
}
.image-field {
  width: 100%;
}
.image-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.image-item {
  position: relative;
  width: 96px;
  height: 96px;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid #e5e7eb;
}
.image-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.remove {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  cursor: pointer;
}
.upload-box {
  width: 96px;
  height: 96px;
  border: 1px dashed #d1d5db;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  color: #6b7280;
  font-size: 12px;
}
.plus {
  font-size: 22px;
  line-height: 1;
}
.field-tip {
  margin: 6px 0 0;
  color: #9ca3af;
  font-size: 12px;
}
.quote-panel {
  position: sticky;
  top: 20px;
  align-self: start;
}
.quote-card {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  padding: 18px;
}
.quote-card h3 {
  margin: 0 0 4px;
}
.muted {
  color: #9ca3af;
  font-size: 12px;
  margin: 0 0 12px;
}
.quote-total,
.quote-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
  font-size: 13px;
}
.quote-total strong {
  font-size: 24px;
  color: #2563eb;
}
.danger {
  color: #dc2626;
}
.breakdown {
  list-style: none;
  margin: 14px 0 0;
  padding: 12px 0 0;
  border-top: 1px solid #f3f4f6;
  color: #4b5563;
  font-size: 12px;
}
.breakdown li {
  display: flex;
  justify-content: space-between;
  margin-bottom: 6px;
}
.warning {
  margin-top: 8px;
}
.fine-print {
  margin: 8px 0 0;
  color: #9ca3af;
  font-size: 11px;
  text-align: center;
}
@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }
  .quote-panel {
    position: static;
  }
}
@media (max-width: 640px) {
  .workflow-brief {
    padding: 16px;
  }
  .quality-list {
    grid-template-columns: 1fr;
  }
}
</style>
