<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useAuthStore } from '../../store/auth'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { submitDetailPage, getDetailPage, aiWriteSellingPoints } from '../../api/ecommerce'
import {
  useEcommerceTask,
  useResultStats,
  scrollToForm,
  readCompressedImage,
  validateImageFile
} from '../../composables/useEcommerceTask'
import EcommerceResultPanel from '../../components/ecommerce/EcommerceResultPanel.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'

const authStore = useAuthStore()
const { requireFeature } = useFeaturePermission()

const FEATURE_CODE = 'ecommerce:detail_page'
const SCENE_CODE = 'detail_page'
const MAX_IMAGES = 10
const MAX_TOTAL_IMAGES = 12

const MODULE_OPTIONS = [
  { value: 'hero_main', label: '首屏主视觉', desc: '商品一眼可辨' },
  { value: 'selling_point', label: '核心卖点图', desc: '突出差异优势' },
  { value: 'usage_scene', label: '使用场景图', desc: '真实使用场景' },
  { value: 'multi_angle', label: '多角度图', desc: '多角度呈现外观' },
  { value: 'ambience', label: '场景氛围图', desc: '生活氛围' },
  { value: 'detail', label: '商品细节图', desc: '材质与工艺' },
  { value: 'brand_story', label: '品牌故事图', desc: '传达品牌理念' },
  { value: 'size', label: '尺寸/尺码图', desc: '规格信息' },
  { value: 'comparison', label: '效果对比图', desc: '使用前后对比' },
  { value: 'spec_table', label: '规格参数表', desc: '详细商品数据' },
  { value: 'craft', label: '工艺制作图', desc: '工艺制作过程' },
  { value: 'accessories', label: '配件/赠品图', desc: '收货物品清单' },
  { value: 'series', label: '系列展示图', desc: '多色多 SKU' },
  { value: 'ingredients', label: '商品成分图', desc: '配方/材质/成分' },
  { value: 'after_sales', label: '售后保障图', desc: '质保退换政策' },
  { value: 'usage_tips', label: '使用建议图', desc: '使用注意事项' },
  { value: 'structure', label: '结构剖析图', desc: '引线看结构' },
  { value: 'reviews', label: '用户评价图', desc: '口碑版式示意' },
  { value: 'ranking', label: '数据/榜单图', desc: '真实数据展示' },
  { value: 'steps', label: '使用步骤图', desc: '1→2→3→4 流程' },
  { value: 'pain_points', label: '痛点场景图', desc: '痛点与解决' },
  { value: 'fashion', label: '时尚大片图', desc: '杂志风大片' },
  { value: 'purchase_notes', label: '购买须知', desc: '物流退换说明' },
  { value: 'honors', label: '资质荣誉模块', desc: '奖项与荣誉' },
  { value: 'quality', label: '品质保障模块', desc: '质检与承诺' }
]

const STYLE_OPTIONS = [
  { value: 'minimal', label: '极简白底' },
  { value: 'premium', label: '高级质感' },
  { value: 'natural', label: '自然清新' },
  { value: 'warm_home', label: '温馨家居' },
  { value: 'tech', label: '科技未来' },
  { value: 'festive', label: '节日促销' },
  { value: 'fashion', label: '时尚杂志' },
  { value: 'outdoor', label: '户外生活' }
]

const ASPECT_RATIO_OPTIONS = ['1:1', '3:4', '4:3', '16:9']

const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)
const llmModelOptions = ref([])
const imageModelOptions = ref([])
const writingPoints = ref(false)

const form = reactive({
  images: [],
  brandName: '',
  sellingPoints: '',
  designNotes: '',
  avoidContent: '',
  selectedModules: {
    hero_main: 1,
    selling_point: 1,
    usage_scene: 1,
    multi_angle: 1,
    detail: 1
  },
  styleCodes: ['minimal'],
  customStyles: ['', ''],
  aspectRatio: '3:4',
  audienceFit: false,
  noText: false,
  noPeople: false,
  noEfficacy: false,
  llmModelCode: '',
  imageModelCode: ''
})

// 任务历史/最近使用回到原工具时回填品牌与卖点
useTemplatePrefill(form, {
  ignore: ['userPrompt', 'prompt', 'imagePrompt'],
  fallbackField: 'sellingPoints'
})

const moduleList = computed(() =>
  MODULE_OPTIONS.filter((m) => form.selectedModules[m.value]).map((m) => ({
    ...m,
    count: form.selectedModules[m.value]
  }))
)

const totalPerStyle = computed(() => moduleList.value.reduce((sum, m) => sum + m.count, 0))

const styleCount = computed(() => {
  const presets = form.styleCodes.length
  const customs = form.customStyles.filter((s) => s && s.trim()).length
  return Math.max(1, presets + customs)
})

const totalImages = computed(() => totalPerStyle.value * styleCount.value)
const overLimit = computed(() => totalImages.value > MAX_TOTAL_IMAGES)
const styleOverLimit = computed(() => styleCount.value > 3)
// 后端每次提交只扣一次 featureCost，不按张数累加
const estimatedCost = computed(() => featureCost.value)
const isLowPoints = computed(
  () => points.value !== null && points.value < estimatedCost.value
)

const {
  taskId,
  subTasks,
  submitting,
  retrying,
  begin,
  handleRetry,
  retryAllFailed,
  handleDownload,
  downloadAll,
  statusText,
  statusType
} = useEcommerceTask({ fetchDetail: getDetailPage, onFinished: () => fetchPoints() })
const { doneCount, failedCount, isGenerating } = useResultStats(subTasks, submitting)

const groups = computed(() => {
  const map = new Map()
  for (const sub of subTasks.value) {
    const key = sub.moduleType || 'other'
    if (!map.has(key)) {
      map.set(key, { key, name: sub.moduleName || '其他模块', items: [] })
    }
    map.get(key).items.push(sub)
  }
  return Array.from(map.values())
})

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature(FEATURE_CODE)
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureEnabled.value = false
    featureCost.value = 0
  }
}

// AI 帮写卖点按次扣费，点击前展示价格
const aiWriteCost = ref(0)
const loadAiWriteCost = async () => {
  try {
    const res = await estimatePointsByFeature('ecommerce:ai_write')
    aiWriteCost.value = res?.cost || 0
  } catch (e) {
    aiWriteCost.value = 0
  }
}

const handleImageChange = async (uploadFile) => {
  const file = uploadFile?.raw
  if (form.images.length >= MAX_IMAGES) {
    ElMessage.warning(`最多上传 ${MAX_IMAGES} 张商品图`)
    return
  }
  const error = validateImageFile(file)
  if (error) {
    ElMessage.error(error)
    return
  }
  try {
    const dataUrl = await readCompressedImage(file)
    form.images.push(dataUrl)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e.message || '图片读取失败')
    }
  }
}

const handleImageRemove = (index) => {
  form.images.splice(index, 1)
}

const toggleModule = (module) => {
  if (form.selectedModules[module.value]) {
    delete form.selectedModules[module.value]
  } else {
    form.selectedModules[module.value] = 1
  }
}

const applyPreset = () => {
  Object.keys(form.selectedModules).forEach((key) => delete form.selectedModules[key])
  ;['hero_main', 'selling_point', 'usage_scene', 'multi_angle', 'detail'].forEach((key) => {
    form.selectedModules[key] = 1
  })
  ElMessage.success('已选择智能推荐模块')
}

const clearModules = () => {
  Object.keys(form.selectedModules).forEach((key) => delete form.selectedModules[key])
}

const handleAiWrite = async () => {
  if (writingPoints.value) return
  if (form.images.length === 0) {
    ElMessage.warning('请先上传商品图')
    return
  }
  if (!form.llmModelCode) {
    ElMessage.warning('请先选择 LLM 模型')
    return
  }
  writingPoints.value = true
  try {
    const text = await aiWriteSellingPoints({
      images: form.images,
      productName: form.brandName,
      targetPlatform: '电商详情页',
      featureCode: FEATURE_CODE,
      llmModelCode: form.llmModelCode
    })
    form.sellingPoints = typeof text === 'string' ? text : text?.sellingPoints || ''
    ElMessage.success('卖点已生成')
    fetchPoints()
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || 'AI帮写失败')
    }
  } finally {
    writingPoints.value = false
  }
}

const buildPlaceholders = () => {
  const styleDefs = []
  form.styleCodes.forEach((code) => {
    const style = STYLE_OPTIONS.find((s) => s.value === code)
    if (style) styleDefs.push({ key: code, label: style.label })
  })
  form.customStyles.forEach((text, index) => {
    if (text && text.trim()) styleDefs.push({ key: `custom_${index + 1}`, label: `自定义风格${index + 1}` })
  })
  if (styleDefs.length === 0) styleDefs.push({ key: 'minimal', label: '极简白底' })

  const placeholders = []
  for (const style of styleDefs) {
    for (const module of moduleList.value) {
      for (let i = 0; i < module.count; i++) {
        placeholders.push({
          subTaskId: null,
          slotKey: `${module.value}_${style.key}_${i + 1}`,
          title:
            module.label +
            (module.count > 1 ? ` ${i + 1}` : '') +
            (styleDefs.length > 1 ? ` · ${style.label}` : ''),
          moduleType: module.value,
          moduleName: module.label,
          status: 'PENDING',
          imageUrl: '',
          errorMsg: ''
        })
      }
    }
  }
  return placeholders
}

const handleSubmit = async () => {
  if (!requireFeature(FEATURE_CODE)) return
  if (form.images.length === 0) {
    ElMessage.error('请至少上传 1 张商品图')
    return
  }
  if (!form.sellingPoints.trim()) {
    ElMessage.error('请填写商品卖点')
    return
  }
  if (moduleList.value.length === 0) {
    ElMessage.error('请至少选择 1 个详情页模块')
    return
  }
  if (styleOverLimit.value) {
    ElMessage.error('最多选择 3 种风格')
    return
  }
  if (overLimit.value) {
    ElMessage.error(`单次生成总张数不能超过 ${MAX_TOTAL_IMAGES} 张`)
    return
  }
  if (isLowPoints.value) {
    ElMessage.error('积分余额不足，请充值后再提交')
    return
  }
  submitting.value = true
  try {
    const data = await submitDetailPage({
      images: form.images,
      brandName: form.brandName,
      sellingPoints: form.sellingPoints,
      designNotes: form.designNotes,
      avoidContent: form.avoidContent,
      modules: moduleList.value.map((m) => ({ type: m.value, count: m.count })),
      styleCodes: form.styleCodes,
      customStyles: form.customStyles.filter((s) => s && s.trim()),
      aspectRatio: form.aspectRatio,
      audienceFit: form.audienceFit,
      noText: form.noText,
      noPeople: form.noPeople,
      noEfficacy: form.noEfficacy,
      llmModelCode: form.llmModelCode,
      imageModelCode: form.imageModelCode
    })
    const id = data?.taskId || data?.id
    if (!id) {
      ElMessage.error('提交失败：未返回任务ID')
      return
    }
    begin(id, buildPlaceholders())
    ElMessage.success('已提交，正在生成详情页...')
    fetchPoints()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '提交失败')
    }
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  try {
    const [llmModels, imgModels] = await Promise.all([getLlmModels(), getImageModels()])
    llmModelOptions.value = (llmModels || []).map((m) => ({ code: m.code, name: m.name }))
    imageModelOptions.value = (imgModels || []).map((m) => ({ code: m.code, name: m.name }))
    if (llmModelOptions.value.length > 0) form.llmModelCode = llmModelOptions.value[0].code
    if (imageModelOptions.value.length > 0) form.imageModelCode = imageModelOptions.value[0].code
  } catch (e) {}
  fetchPoints()
  fetchFeatureCost()
  loadAiWriteCost()
})
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">电商详情页</h1>
        <p class="section-subtitle">上传商品多视角图，勾选模块，一键生成整套图文详情页</p>
      </div>

      <div v-if="!featureEnabled" class="feature-disabled">功能暂未开放</div>
      <template v-else>
        <PointsEstimate
          :balance="points ?? 0"
          :cost="estimatedCost"
          :enabled="featureEnabled"
          :feature-label="`电商详情页（按次扣费，本次最多生成 ${totalImages} 张）`"
        />
        <div class="images-count" :class="{ 'count-over': overLimit }">
          本次 {{ totalImages }} 张 / 上限 {{ MAX_TOTAL_IMAGES }} 张
        </div>

        <div class="content-grid">
          <section class="form-section">
            <div class="form-card">
              <el-form label-position="top">
                <el-form-item :label="`商品多视角图（1-${MAX_IMAGES}张）`" required>
                  <div class="image-list">
                    <el-upload
                      v-if="form.images.length < MAX_IMAGES"
                      :auto-upload="false"
                      :show-file-list="false"
                      accept="image/jpeg,image/jpg,image/png,image/webp"
                      @change="handleImageChange"
                    >
                      <div class="upload-placeholder">
                        <span class="upload-plus">+</span>
                        <span class="upload-text">上传商品图</span>
                      </div>
                    </el-upload>
                    <div v-for="(img, i) in form.images" :key="i" class="image-item">
                      <img :src="img" alt="商品图" />
                      <span v-if="i === 0" class="image-main-badge">首图</span>
                      <span class="image-remove" @click="handleImageRemove(i)">×</span>
                    </div>
                  </div>
                  <p class="upload-tip">
                    请上传同一款商品的不同角度 / 细节图，支持 jpg/png/webp，单张不超过 10MB。当前生成使用第一张图作为主参考，其他图片仅作留档。
                  </p>
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="品牌名称（可选）" class="flex-1">
                    <el-input v-model="form.brandName" maxlength="30" placeholder="例如：小米耳机" />
                  </el-form-item>
                  <el-form-item label="LLM 模型" class="flex-1">
                    <el-select v-model="form.llmModelCode" style="width: 100%">
                      <el-option v-for="m in llmModelOptions" :key="m.code" :label="m.name" :value="m.code" />
                    </el-select>
                  </el-form-item>
                </div>

                <el-form-item label="商品卖点 & 要求" required>
                  <div class="selling-wrap">
                    <el-input
                      v-model="form.sellingPoints"
                      type="textarea"
                      :rows="4"
                      maxlength="5000"
                      show-word-limit
                      placeholder="建议包含：产品名称、核心卖点、适用人群、期望场景、具体参数"
                    />
                    <el-button
                      type="primary"
                      plain
                      :loading="writingPoints"
                      :disabled="writingPoints || submitting"
                      class="ai-write-btn"
                      @click="handleAiWrite"
                      >✨ AI 帮写{{ aiWriteCost > 0 ? `（${aiWriteCost} 积分）` : '' }}</el-button
                    >
                  </div>
                </el-form-item>

                <el-form-item label="设计额外要求（可选）">
                  <el-input
                    v-model="form.designNotes"
                    type="textarea"
                    :rows="2"
                    maxlength="5000"
                    placeholder="例如：某个模块想怎么拍、放什么文案、构图与演示流程等"
                  />
                </el-form-item>

                <el-form-item label="规避内容（可选）">
                  <el-input
                    v-model="form.avoidContent"
                    type="textarea"
                    :rows="2"
                    maxlength="500"
                    placeholder="例如：不要出现竞品 logo、夸大或绝对化用语、真人脸部特写"
                  />
                </el-form-item>

                <el-form-item label="包含模块（至少选择 1 个）" required>
                  <div class="module-toolbar">
                    <span class="module-summary"
                      >已选 {{ moduleList.length }} 个模块，共 {{ totalPerStyle }} 张 / 每种风格</span
                    >
                    <div class="module-actions">
                      <el-button size="small" plain @click="applyPreset">智能推荐</el-button>
                      <el-button size="small" plain @click="clearModules">清空</el-button>
                    </div>
                  </div>
                  <div class="module-grid">
                    <div
                      v-for="m in MODULE_OPTIONS"
                      :key="m.value"
                      class="module-card"
                      :class="{ active: !!form.selectedModules[m.value] }"
                      @click="toggleModule(m)"
                    >
                      <div class="module-head">
                        <el-checkbox
                          :model-value="!!form.selectedModules[m.value]"
                          @click.stop
                          @change="toggleModule(m)"
                        />
                        <span class="module-label">{{ m.label }}</span>
                      </div>
                      <span class="module-desc">{{ m.desc }}</span>
                      <el-input-number
                        v-if="form.selectedModules[m.value]"
                        v-model="form.selectedModules[m.value]"
                        :min="1"
                        :max="8"
                        size="small"
                        controls-position="right"
                        class="module-count"
                        @click.stop
                      />
                    </div>
                  </div>
                </el-form-item>

                <el-form-item label="整体风格（多选，最多 3 种）">
                  <el-checkbox-group v-model="form.styleCodes" class="style-group">
                    <el-checkbox v-for="s in STYLE_OPTIONS" :key="s.value" :value="s.value" :label="s.value">
                      {{ s.label }}
                    </el-checkbox>
                  </el-checkbox-group>
                  <div class="custom-styles">
                    <el-input
                      v-for="(_, index) in form.customStyles"
                      :key="index"
                      v-model="form.customStyles[index]"
                      maxlength="200"
                      :placeholder="`自定义风格${index + 1}（可选）：如暖色木纹台面，柔光，留白多`"
                    />
                  </div>
                  <p class="upload-tip">
                    多选风格时，每种风格各出一整套（{{ totalPerStyle }} 张 × {{ styleCount }} 种 =
                    {{ totalImages }} 张）
                  </p>
                </el-form-item>

                <div class="form-row">
                  <el-form-item label="生成比例" class="flex-1">
                    <el-select v-model="form.aspectRatio" style="width: 100%">
                      <el-option v-for="r in ASPECT_RATIO_OPTIONS" :key="r" :label="r" :value="r" />
                    </el-select>
                  </el-form-item>
                </div>

                <el-form-item label="附加功能">
                  <div class="switch-row">
                    <el-checkbox v-model="form.audienceFit">适用人群</el-checkbox>
                    <el-checkbox v-model="form.noText">无文字</el-checkbox>
                    <el-checkbox v-model="form.noPeople">不出现人物</el-checkbox>
                    <el-checkbox v-model="form.noEfficacy">不显示功效</el-checkbox>
                  </div>
                </el-form-item>

                <el-form-item label="图片模型">
                  <el-select v-model="form.imageModelCode" style="width: 100%">
                    <el-option v-for="m in imageModelOptions" :key="m.code" :label="m.name" :value="m.code" />
                  </el-select>
                </el-form-item>

                <el-form-item>
                  <el-button
                    type="primary"
                    class="generate-btn"
                    :loading="submitting"
                    :disabled="isLowPoints || overLimit || styleOverLimit"
                    @click="handleSubmit"
                    >{{ submitting ? '提交中...' : `生成详情页（${totalImages} 张）` }}</el-button
                  >
                </el-form-item>
              </el-form>
            </div>
          </section>

          <section class="result-section">
            <EcommerceResultPanel
              :scene="SCENE_CODE"
              :has-result="subTasks.length > 0"
              :generating="isGenerating"
              :done-count="doneCount"
              :total-count="subTasks.length"
              :failed-count="failedCount"
              @retry-failed="retryAllFailed"
              @start-create="scrollToForm"
            >
              <template #result>
                <div class="result-card">
                  <div class="result-toolbar">
                    <span class="result-title">详情页结果</span>
                    <div class="toolbar-right">
                      <span v-if="taskId" class="task-id">任务ID：{{ taskId }}</span>
                      <el-button
                        v-if="subTasks.some((s) => s.imageUrl)"
                        size="small"
                        plain
                        @click="downloadAll('电商详情页.zip')"
                        >下载全部</el-button
                      >
                    </div>
                  </div>
                  <div v-for="group in groups" :key="group.key" class="module-group">
                    <div class="module-group-title">{{ group.name }}</div>
                    <div class="image-grid">
                      <div v-for="sub in group.items" :key="sub.slotKey" class="image-card">
                        <div class="card-header">
                          <span class="card-label">{{ sub.title }}</span>
                          <el-tag :type="statusType(sub.status)" size="small">{{ statusText(sub.status) }}</el-tag>
                        </div>
                        <div class="card-body">
                          <img v-if="sub.imageUrl" :src="sub.imageUrl" :alt="sub.title" />
                          <div v-else-if="sub.status === 'FAILED'" class="card-failed">
                            {{ sub.errorMsg || '生成失败' }}
                          </div>
                          <div v-else class="card-loading"><div class="spinner"></div><span>生成中...</span></div>
                        </div>
                        <div class="card-actions">
                          <el-button
                            v-if="sub.status === 'FAILED'"
                            size="small"
                            type="primary"
                            plain
                            :loading="retrying.has(sub.subTaskId)"
                            @click="handleRetry(sub)"
                            >重试</el-button
                          >
                          <el-button v-if="sub.imageUrl" size="small" plain @click="handleDownload(sub)"
                            >下载</el-button
                          >
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              </template>
            </EcommerceResultPanel>
          </section>
        </div>
      </template>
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
  max-width: 1280px;
  margin: 0 auto;
}
.section-header {
  margin-bottom: 20px;
}
.section-title {
  font-size: 28px;
  font-weight: 700;
  margin: 0 0 8px;
  color: var(--ds-text);
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.feature-disabled {
  padding: 60px 24px;
  text-align: center;
  color: var(--ds-text-tertiary);
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
}
.points-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 20px;
  padding: 8px 16px;
  background: rgba(212, 168, 87, 0.08);
  border-radius: 999px;
  font-size: 13px;
  color: var(--ds-primary-dark);
}
.points-pill.points-low {
  background: rgba(245, 87, 108, 0.1);
  border: 1px solid rgba(245, 87, 108, 0.35);
  color: #f5576c;
}
.points-value {
  font-weight: 700;
}
.points-cost {
  margin-left: 8px;
  opacity: 0.8;
}
.images-count {
  margin: 0 0 16px;
  font-size: 13px;
  color: var(--ds-text-secondary);
}
.images-count.count-over {
  color: #f5576c;
  font-weight: 700;
}
.content-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 24px;
  align-items: start;
}
.form-section,
.result-section {
  min-width: 0;
}
.form-card,
.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
}
.form-card :deep(.el-form-item) {
  margin-bottom: 18px;
}
.form-card :deep(.el-form-item__label) {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  padding-bottom: 6px;
}
.form-row {
  display: flex;
  gap: 16px;
}
.form-row .flex-1 {
  flex: 1;
}
.image-list {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.upload-placeholder {
  width: 110px;
  height: 110px;
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--ds-text-secondary);
  cursor: pointer;
  transition: border-color 0.2s;
}
.upload-placeholder:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
}
.upload-plus {
  font-size: 26px;
  line-height: 1;
}
.upload-text {
  font-size: 12px;
}
.image-item {
  position: relative;
  width: 110px;
  height: 110px;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--ds-border);
}
.image-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.image-remove {
  position: absolute;
  top: 4px;
  right: 6px;
  width: 20px;
  height: 20px;
  line-height: 18px;
  text-align: center;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  border-radius: 50%;
  cursor: pointer;
  font-size: 14px;
}
.image-main-badge {
  position: absolute;
  left: 6px;
  bottom: 6px;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--ds-primary);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
}
.upload-tip {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.5;
}
.selling-wrap {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ai-write-btn {
  align-self: flex-end;
}
.module-toolbar {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}
.module-summary {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.module-actions {
  display: flex;
  gap: 8px;
}
.module-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  max-height: 360px;
  overflow-y: auto;
  padding-right: 4px;
}
.module-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 10px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;
}
.module-card:hover {
  border-color: rgba(212, 168, 87, 0.5);
}
.module-card.active {
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.06);
}
.module-head {
  display: flex;
  align-items: center;
  gap: 6px;
}
.module-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}
.module-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  padding-left: 24px;
}
.module-count {
  width: 96px;
  margin-left: 24px;
  margin-top: 4px;
}
.style-group {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
}
.custom-styles {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 10px;
}
.switch-row {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
}
.generate-btn {
  width: 100%;
  height: 46px;
  font-size: 15px;
  font-weight: 600;
  border-radius: 12px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  border: none !important;
  box-shadow: 0 4px 14px rgba(212, 168, 87, 0.28);
}
.empty-state {
  background: #fff;
  border: 1px dashed var(--ds-border);
  border-radius: 16px;
  padding: 56px 32px;
  text-align: center;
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
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  gap: 12px;
}
.result-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.task-id {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-mono);
}
.module-group {
  margin-bottom: 20px;
}
.module-group-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 10px;
  padding-left: 8px;
  border-left: 3px solid var(--ds-primary);
}
.image-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px;
}
.image-card {
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  border-bottom: 1px solid var(--ds-border);
  gap: 8px;
}
.card-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.card-body {
  aspect-ratio: 3 / 4;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}
.card-body img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.card-loading {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  color: var(--ds-text-tertiary);
  font-size: 12px;
}
.card-failed {
  color: #f5576c;
  font-size: 13px;
}
.spinner {
  width: 22px;
  height: 22px;
  border: 2px solid rgba(212, 168, 87, 0.2);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.card-actions {
  display: flex;
  gap: 8px;
  padding: 8px 10px;
  border-top: 1px solid var(--ds-border);
}
@media (max-width: 1200px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 768px) {
  .office-page {
    padding: 24px 16px 60px;
  }
  .form-row {
    flex-direction: column;
    gap: 0;
  }
  .module-grid {
    grid-template-columns: 1fr;
  }
  .image-grid {
    grid-template-columns: 1fr;
  }
}
</style>
