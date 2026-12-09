<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  pptGenerate,
  pptTemplates,
  pptChartSuggest,
  pptDiagram,
  pptExportPptx
} from '../../api/office'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { buildPptHtml } from '../../utils/pptHtml'
import { downloadBlob, safeFileName } from '../../utils/download'

const { requireFeature } = useFeaturePermission()

// 步骤控制
const activeStep = ref(0)

// 输入参数
const topic = ref('')
const requirements = ref('')
const templates = ref([])
const selectedTemplate = ref('')

// 大纲数据
const outline = ref(null)
const loading = ref(false)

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
    const res = await estimatePointsByFeature('office_ppt')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

// 加载模板列表
const loadTemplates = async () => {
  try {
    const data = await pptTemplates()
    templates.value = data || []
    if (templates.value.length > 0) {
      selectedTemplate.value = templates.value[0].id
    }
  } catch (e) {
    // ignore
  }
}

onMounted(() => {
  loadTemplates()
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

useTemplatePrefill({ topic, requirements }, { fallbackField: 'requirements' })

const canGenerate = computed(
  () => topic.value.trim().length > 0 && !loading.value && featureEnabled.value
)

// 图表建议/图示均按 office_ppt 计费，用于按钮上标注本次积分消耗
const pptCost = computed(() => featureCosts.value['office_ppt'] ?? featureCost.value ?? 0)

// 生成大纲
const handleGenerate = async () => {
  if (!requireFeature('office_ppt')) return
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!topic.value.trim()) {
    ElMessage.warning('请输入PPT主题')
    return
  }
  loading.value = true
  outline.value = null
  try {
    const templateName = templates.value.find((t) => t.id === selectedTemplate.value)?.name || ''
    const data = await pptGenerate({
      text: topic.value,
      operation: 'generate',
      params: {
        requirements: requirements.value,
        template: templateName
      }
    })
    outline.value = {
      title: data.title || topic.value,
      slides: data.slides || []
    }
    activeStep.value = 1
    ElMessage.success('大纲生成完成')
    fetchPoints()
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

// 编辑大纲：更新幻灯片
const updateSlide = (index, field, value) => {
  if (!outline.value || !outline.value.slides[index]) return
  outline.value.slides[index][field] = value
}

// 删除幻灯片
const removeSlide = (index) => {
  if (!outline.value) return
  outline.value.slides.splice(index, 1)
}

// 添加内容页
const addContentSlide = () => {
  if (!outline.value) return
  outline.value.slides.push({
    type: 'content',
    title: '新页面',
    bullets: ['要点一', '要点二']
  })
}

// 预览
const goPreview = () => {
  activeStep.value = 2
}

// 返回编辑
const goEdit = () => {
  activeStep.value = 1
}

// 返回重新生成
const goRegenerate = () => {
  activeStep.value = 0
}

// 导出为 Markdown
const handleExportMarkdown = () => {
  if (!outline.value) return
  const o = outline.value
  let md = `# ${o.title}\n\n`
  o.slides.forEach((s, i) => {
    if (s.type === 'title') {
      md += `# ${s.title || ''}\n`
      if (s.subtitle) md += `> ${s.subtitle}\n`
    } else if (s.type === 'section') {
      md += `\n---\n\n## ${s.title || ''}\n`
    } else {
      md += `### ${s.title || '第' + (i + 1) + '页'}\n`
      if (s.bullets && s.bullets.length > 0) {
        s.bullets.forEach((b) => {
          md += `- ${b}\n`
        })
      }
    }
    if (s.diagram) {
      md += '\n```mermaid\n' + s.diagram + '\n```\n'
    }
    md += '\n'
  })
  const blob = new Blob([md], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${o.title || 'PPT大纲'}-${Date.now()}.md`
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('已导出为 Markdown')
}

// 生成单文件 HTML 演示稿
const buildDeckHtml = () => {
  if (!outline.value) return ''
  return buildPptHtml({
    title: outline.value.title || topic.value || '演示文稿',
    slides: outline.value.slides || [],
    styleId: selectedTemplate.value || 'business'
  })
}

// 新窗口预览演示（1280×720 自适应缩放）
const handlePreviewHtml = () => {
  const html = buildDeckHtml()
  if (!html) {
    ElMessage.warning('请先生成大纲')
    return
  }
  const win = window.open('', '_blank')
  if (!win) {
    ElMessage.error('浏览器拦截了新窗口，请允许弹窗后重试')
    return
  }
  win.document.open()
  win.document.write(html)
  win.document.close()
}

// 导出单文件 HTML（双击即可全屏演示）
const handleExportHtml = () => {
  const html = buildDeckHtml()
  if (!html) {
    ElMessage.warning('请先生成大纲')
    return
  }
  const blob = new Blob([html], { type: 'text/html;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${outline.value.title || '演示文稿'}-${Date.now()}.html`
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('已导出 HTML，双击文件即可演示')
}

// 导出可在 Office 中编辑的 PPTX
const exporting = ref(false)
const handleExportPptx = async () => {
  if (!outline.value) {
    ElMessage.warning('请先生成大纲')
    return
  }
  exporting.value = true
  try {
    const blob = await pptExportPptx({
      title: outline.value.title || topic.value || '演示文稿',
      slides: outline.value.slides || [],
      // 回传当前模板风格，后端据此应用标题/正文/背景主色
      styleId: selectedTemplate.value || 'business'
    })
    const name = `${safeFileName(outline.value.title || '演示文稿')}-${Date.now()}.pptx`
    downloadBlob(blob, name)
    ElMessage.success('已导出 PPTX')
  } catch (e) {
    if (!e.__notified) {
      ElMessage.error('导出失败，请稍后重试')
    }
  } finally {
    exporting.value = false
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

// 幻灯片类型标签
const slideTypeLabel = (type) => {
  const map = { title: '标题页', section: '章节页', content: '内容页' }
  return map[type] || '内容页'
}
const slideTypeColor = (type) => {
  const map = { title: 'primary', section: 'success', content: 'info' }
  return map[type] || 'info'
}

// 图表建议
const chartSuggestLoading = ref(false)
const chartSuggestResult = ref(null)
const chartSuggestError = ref('')
const chartSuggestVisible = ref(false)

const handleChartSuggest = async () => {
  if (!outline.value) {
    ElMessage.warning('请先生成PPT大纲')
    return
  }
  chartSuggestLoading.value = true
  chartSuggestVisible.value = true
  chartSuggestResult.value = null
  chartSuggestError.value = ''
  try {
    const content = outline.value.slides
      .map((s) => s.title + ': ' + (s.bullets || []).join(', '))
      .join('\n')
    // 后端 DocumentTaskRequest 仅识别 text，统一传 { text }
    const data = await pptChartSuggest({ text: content })
    // 兼容后端返回 chartSuggestions 与旧版 charts 两种字段
    const charts = data?.chartSuggestions || data?.charts || []
    chartSuggestResult.value = { ...data, charts }
  } catch (e) {
    chartSuggestError.value = '图表建议生成失败，请稍后重试'
  } finally {
    chartSuggestLoading.value = false
  }
}

const resetChartSuggest = () => {
  chartSuggestResult.value = null
  chartSuggestError.value = ''
}

// 图示生成
const diagramLoading = ref(false)
const diagramResult = ref(null)
const diagramError = ref('')
const diagramVisible = ref(false)
const diagramType = ref('flowchart')
// 图示应用目标页（默认选中第一个内容页）
const applySlideIndex = ref(0)

const handleGenerateDiagram = async () => {
  if (!outline.value) {
    ElMessage.warning('请先生成PPT大纲')
    return
  }
  diagramLoading.value = true
  diagramVisible.value = true
  diagramResult.value = null
  diagramError.value = ''
  const contentIndex = outline.value.slides.findIndex((s) => s.type === 'content')
  applySlideIndex.value = contentIndex >= 0 ? contentIndex : 0
  try {
    const content = outline.value.slides.map((s) => s.title).join(' -> ')
    // 统一传 { text, diagramType }，与后端 DTO 保持一致
    const data = await pptDiagram({
      text: content,
      diagramType: diagramType.value
    })
    diagramResult.value = data
  } catch (e) {
    diagramError.value = '图示生成失败，请稍后重试'
  } finally {
    diagramLoading.value = false
  }
}

const resetDiagram = () => {
  diagramResult.value = null
  diagramError.value = ''
}

// 将图示源写入当前页大纲的 diagram 字段
const applyDiagramToSlide = () => {
  const code = diagramResult.value?.mermaidCode || diagramResult.value?.asciiArt
  if (!outline.value || !code) {
    ElMessage.warning('暂无可应用的图示')
    return
  }
  const slide = outline.value.slides[applySlideIndex.value]
  if (!slide) {
    ElMessage.warning('请选择目标页')
    return
  }
  slide.diagram = code
  if (diagramResult.value?.title) {
    slide.diagramTitle = diagramResult.value.title
  }
  diagramVisible.value = false
  ElMessage.success(`已应用到第 ${applySlideIndex.value + 1} 页`)
}

// 移除当前页图示
const removeDiagram = (index) => {
  if (!outline.value || !outline.value.slides[index]) return
  delete outline.value.slides[index].diagram
  delete outline.value.slides[index].diagramTitle
}
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">PPT 大纲生成</h1>
        <p class="section-subtitle">输入主题与要求，AI 生成结构化 PPT 大纲，可编辑预览并导出</p>
      </div>

      <!-- 步骤条 -->
      <div class="steps-wrap">
        <el-steps :active="activeStep" align-center finish-status="success">
          <el-step title="输入主题" description="主题与模板" />
          <el-step title="编辑大纲" description="调整结构" />
          <el-step title="预览" description="卡片预览" />
        </el-steps>
      </div>

      <!-- 步骤1：输入主题 -->
      <div v-show="activeStep === 0" class="step-content">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <span class="card-title">步骤一：输入主题与要求</span>
          </template>

          <div class="step1-grid">
            <!-- 左栏：主题 + 要求 + 生成 -->
            <div class="step1-left">
              <el-form label-position="top">
                <el-form-item label="PPT 主题">
                  <el-input
                    v-model="topic"
                    placeholder="例如：2026年Q1市场营销策略汇报"
                    maxlength="100"
                    show-word-limit
                  />
                </el-form-item>

                <el-form-item label="大纲要求（可选）">
                  <el-input
                    v-model="requirements"
                    type="textarea"
                    :rows="6"
                    placeholder="例如：包含市场分析、竞品对比、目标规划、预算分配等章节，8-10页"
                  />
                </el-form-item>
              </el-form>

              <div v-if="loading" class="loading-inline">
                <div class="spinner"></div>
                <span>AI 正在生成大纲...</span>
              </div>

              <PointsEstimate
                :balance="points ?? 0"
                :cost="featureCosts['office_ppt'] || 0"
                feature-label="PPT生成"
                :enabled="featureEnabled"
              />

              <el-button
                type="primary"
                class="action-btn"
                :loading="loading"
                :disabled="!canGenerate"
                @click="handleGenerate"
              >
                {{ loading ? '生成中...' : '生成大纲' }}
              </el-button>
            </div>

            <!-- 右栏：模板风格选择 -->
            <div class="step1-right">
              <div class="template-section-label">
                <span>模板风格</span>
                <span class="template-count">{{ templates.length }} 款可选</span>
              </div>
              <div class="template-grid">
                <div
                  v-for="t in templates"
                  :key="t.id"
                  class="template-item"
                  :class="{ active: selectedTemplate === t.id }"
                  @click="selectedTemplate = t.id"
                >
                  <span class="template-color" :style="{ background: t.color }"></span>
                  <div class="template-info">
                    <div class="template-name">{{ t.name }}</div>
                    <div class="template-desc">{{ t.description }}</div>
                  </div>
                  <span v-if="selectedTemplate === t.id" class="check-mark">✓</span>
                </div>
              </div>
            </div>
          </div>
        </el-card>
      </div>

      <!-- 步骤2：编辑大纲 -->
      <div v-show="activeStep === 1" class="step-content">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="card-header">
              <span class="card-title">步骤二：编辑大纲</span>
              <div class="header-actions">
                <el-button size="small" plain @click="activeStep = 0">重新生成</el-button>
                <el-button size="small" @click="addContentSlide">+ 添加内容页</el-button>
              </div>
            </div>
          </template>

          <div v-if="outline" class="outline-edit">
            <el-input v-model="outline.title" size="large" class="title-input">
              <template #prepend>标题</template>
            </el-input>

            <div class="slides-edit-list">
              <div v-for="(slide, i) in outline.slides" :key="i" class="slide-edit-item">
                <div class="slide-header">
                  <el-tag :type="slideTypeColor(slide.type)" size="small" effect="light">
                    {{ slideTypeLabel(slide.type) }}
                  </el-tag>
                  <span class="slide-index">第 {{ i + 1 }} 页</span>
                  <el-button link type="danger" size="small" @click="removeSlide(i)"
                    >删除</el-button
                  >
                </div>
                <el-input
                  :model-value="slide.title"
                  placeholder="页面标题"
                  @update:model-value="(v) => updateSlide(i, 'title', v)"
                />
                <el-input
                  v-if="slide.type === 'title' && slide.subtitle !== undefined"
                  :model-value="slide.subtitle"
                  placeholder="副标题"
                  @update:model-value="(v) => updateSlide(i, 'subtitle', v)"
                />
                <div v-if="slide.type === 'content'" class="bullets-edit">
                  <div v-for="(b, bi) in slide.bullets" :key="bi" class="bullet-row">
                    <el-input
                      :model-value="b"
                      size="small"
                      @update:model-value="
                        (v) => {
                          slide.bullets[bi] = v
                        }
                      "
                    >
                      <template #prepend>•</template>
                    </el-input>
                    <el-button link type="danger" size="small" @click="slide.bullets.splice(bi, 1)"
                      >×</el-button
                    >
                  </div>
                  <el-button size="small" plain @click="slide.bullets.push('新要点')"
                    >+ 添加要点</el-button
                  >
                </div>
                <div v-if="slide.diagram" class="slide-diagram">
                  <div class="slide-diagram-head">
                    <span>图示（Mermaid 源）</span>
                    <el-button link type="danger" size="small" @click="removeDiagram(i)"
                      >移除</el-button
                    >
                  </div>
                  <pre class="slide-diagram-code">{{ slide.diagram }}</pre>
                </div>
              </div>
            </div>
          </div>

          <div class="action-row">
            <el-button type="primary" @click="goPreview">下一步：预览</el-button>
            <el-button plain @click="handleChartSuggest"
              >图表建议（{{ pptCost }} 积分）</el-button
            >
            <el-button plain @click="handleGenerateDiagram"
              >生成图示（{{ pptCost }} 积分）</el-button
            >
            <el-button type="primary" plain @click="handlePreviewHtml">预览演示</el-button>
            <el-button @click="handleExportHtml">导出 HTML</el-button>
            <el-button plain :loading="exporting" @click="handleExportPptx">导出 PPTX</el-button>
            <el-button plain @click="handleExportMarkdown">导出 Markdown</el-button>
          </div>
        </el-card>
      </div>

      <!-- 步骤3：预览 -->
      <div v-show="activeStep === 2" class="step-content">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="card-header">
              <span class="card-title"
                >步骤三：预览（共 {{ outline ? outline.slides.length : 0 }} 页）</span
              >
              <div class="header-actions">
                <el-button size="small" @click="goEdit">返回编辑</el-button>
                <el-button size="small" plain @click="goRegenerate">重新生成</el-button>
              </div>
            </div>
          </template>

          <div v-if="outline" class="preview-grid">
            <div
              v-for="(slide, i) in outline.slides"
              :key="i"
              class="preview-card"
              :class="'type-' + slide.type"
            >
              <div class="preview-card-header">
                <el-tag :type="slideTypeColor(slide.type)" size="small" effect="dark">
                  {{ slideTypeLabel(slide.type) }}
                </el-tag>
                <span class="preview-page-num">{{ i + 1 }} / {{ outline.slides.length }}</span>
              </div>
              <div class="preview-card-body">
                <template v-if="slide.type === 'title'">
                  <h2 class="preview-title">{{ slide.title }}</h2>
                  <p v-if="slide.subtitle" class="preview-subtitle">{{ slide.subtitle }}</p>
                </template>
                <template v-else-if="slide.type === 'section'">
                  <div class="preview-section-mark">§</div>
                  <h3 class="preview-section-title">{{ slide.title }}</h3>
                </template>
                <template v-else>
                  <h3 class="preview-content-title">{{ slide.title }}</h3>
                  <ul class="preview-bullets">
                    <li v-for="(b, bi) in slide.bullets" :key="bi">{{ b }}</li>
                  </ul>
                </template>
                <div v-if="slide.diagram" class="preview-diagram">
                  <div class="preview-diagram-label">图示（Mermaid 源）</div>
                  <pre>{{ slide.diagram }}</pre>
                </div>
              </div>
            </div>
          </div>

          <div class="action-row">
            <el-button @click="goEdit">返回编辑</el-button>
            <el-button type="primary" plain @click="handlePreviewHtml">预览演示</el-button>
            <el-button type="primary" @click="handleExportHtml">导出 HTML 演示稿</el-button>
            <el-button :loading="exporting" @click="handleExportPptx">导出 PPTX</el-button>
            <el-button plain @click="handleExportMarkdown">导出为 Markdown</el-button>
          </div>
        </el-card>
      </div>
    </div>

    <!-- 图表建议弹窗 -->
    <el-dialog
      v-model="chartSuggestVisible"
      title="PPT图表建议"
      width="min(640px, 94vw)"
      class="resizable-dialog"
      @closed="resetChartSuggest"
    >
      <div v-loading="chartSuggestLoading">
        <div v-if="chartSuggestResult" class="chart-result">
          <div
            v-if="chartSuggestResult.charts && chartSuggestResult.charts.length"
            class="charts-list"
          >
            <div v-for="(chart, i) in chartSuggestResult.charts" :key="i" class="chart-item">
              <!-- 兼容 chartType 与旧版 type 字段 -->
              <div class="chart-type">{{ chart.chartType || chart.type }}</div>
              <div class="chart-title">{{ chart.title }}</div>
              <div class="chart-desc">{{ chart.description }}</div>
              <div v-if="chart.dataStructure" class="chart-data">
                <span class="data-label">数据结构：</span>
                <code>{{ chart.dataStructure }}</code>
              </div>
              <div v-if="chart.designTip" class="chart-desc">设计建议：{{ chart.designTip }}</div>
            </div>
          </div>
          <div v-else class="empty-result">暂无图表建议</div>
        </div>
        <div v-else-if="chartSuggestError" class="empty-result error-result">
          <p>{{ chartSuggestError }}</p>
          <el-button size="small" type="primary" plain @click="handleChartSuggest"
            >重试</el-button
          >
        </div>
        <div v-else class="empty-result">加载中...</div>
      </div>
    </el-dialog>

    <!-- 图示生成弹窗 -->
    <el-dialog
      v-model="diagramVisible"
      title="PPT图示生成"
      width="min(720px, 94vw)"
      class="resizable-dialog"
      @closed="resetDiagram"
    >
      <div class="diagram-options">
        <el-radio-group v-model="diagramType" size="small">
          <el-radio-button value="flowchart">流程图</el-radio-button>
          <el-radio-button value="architecture">架构图</el-radio-button>
        </el-radio-group>
      </div>
      <div v-loading="diagramLoading">
        <div v-if="diagramResult" class="diagram-result">
          <div v-if="diagramResult.mermaidCode" class="mermaid-code">
            <div class="code-header">
              <span>Mermaid 代码</span>
              <el-button size="small" text @click="handleCopy(diagramResult.mermaidCode)"
                >复制</el-button
              >
            </div>
            <pre class="code-block">{{ diagramResult.mermaidCode }}</pre>
          </div>
          <div v-if="diagramResult.description" class="diagram-desc">
            {{ diagramResult.description }}
          </div>
          <div v-if="outline && outline.slides.length" class="diagram-apply-row">
            <span class="apply-label">应用到</span>
            <el-select v-model="applySlideIndex" size="small" style="width: 240px">
              <el-option
                v-for="(s, i) in outline.slides"
                :key="i"
                :value="i"
                :label="`第 ${i + 1} 页 · ${s.title || '未命名'}`"
              />
            </el-select>
            <el-button type="primary" size="small" @click="applyDiagramToSlide"
              >应用到当前页</el-button
            >
          </div>
        </div>
        <div v-else-if="diagramError" class="empty-result error-result">
          <p>{{ diagramError }}</p>
          <el-button size="small" type="primary" plain @click="handleGenerateDiagram"
            >重试</el-button
          >
        </div>
        <div v-else class="empty-result">加载中...</div>
      </div>
    </el-dialog>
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
  max-width: 1320px;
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
  padding: 24px;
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
.header-actions {
  display: flex;
  gap: 8px;
}
.template-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}
.template-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1.5px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
  background: var(--ds-bg-page);
}
.template-item:hover {
  border-color: var(--ds-primary);
}
.template-item.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.06);
}
.template-color {
  width: 8px;
  height: 36px;
  border-radius: 4px;
  flex-shrink: 0;
}
.template-info {
  flex: 1;
}
.template-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}
.template-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}
.check-mark {
  color: var(--ds-primary);
  font-weight: 700;
  font-size: 16px;
}
.step1-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 32px;
  align-items: start;
}
.step1-left {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.step1-right {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.template-section-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.template-count {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-text-tertiary);
}
.loading-inline {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 16px 0;
  color: var(--ds-text-tertiary);
  font-size: 14px;
}
.spinner {
  width: 20px;
  height: 20px;
  border: 2px solid rgba(77, 107, 254, 0.2);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.action-btn {
  width: 100%;
  height: 46px;
  margin-top: 16px;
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
.outline-edit {
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.title-input :deep(.el-input-group__prepend) {
  font-weight: 600;
}
.slides-edit-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.slide-edit-item {
  padding: 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  background: var(--ds-bg-page);
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.slide-header {
  display: flex;
  align-items: center;
  gap: 10px;
}
.slide-index {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  flex: 1;
}
.bullets-edit {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-left: 12px;
}
.bullet-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.action-row {
  display: flex;
  gap: 12px;
  margin-top: 24px;
  flex-wrap: wrap;
}
.preview-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
}
.preview-card {
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--ds-border);
  background: #fff;
  min-height: 200px;
  display: flex;
  flex-direction: column;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
  transition:
    transform 0.2s,
    box-shadow 0.2s;
}
.preview-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.08);
}
.preview-card.type-title {
  background: linear-gradient(135deg, #4d6bfe, #6c5ce7);
  color: #fff;
}
.preview-card.type-title .preview-page-num {
  color: rgba(255, 255, 255, 0.7);
}
.preview-card.type-title :deep(.el-tag) {
  --el-tag-bg-color: rgba(255, 255, 255, 0.2);
  --el-tag-border-color: rgba(255, 255, 255, 0.3);
  --el-tag-text-color: #fff;
}
.preview-card.type-section {
  background: linear-gradient(135deg, #f0f4ff, #e8edff);
}
.preview-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-bottom: 1px solid var(--ds-border);
}
.preview-card.type-title .preview-card-header {
  border-bottom-color: rgba(255, 255, 255, 0.15);
}
.preview-card.type-section .preview-card-header {
  border-bottom-color: rgba(77, 107, 254, 0.15);
}
.preview-page-num {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.preview-card-body {
  flex: 1;
  padding: 20px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.preview-title {
  font-size: 24px;
  font-weight: 700;
  margin: 0 0 8px;
  text-align: center;
}
.preview-subtitle {
  font-size: 14px;
  opacity: 0.85;
  text-align: center;
  margin: 0;
}
.preview-section-mark {
  font-size: 32px;
  font-weight: 700;
  color: var(--ds-primary);
  text-align: center;
  margin-bottom: 8px;
}
.preview-section-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-text);
  text-align: center;
  margin: 0;
}
.preview-content-title {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 12px;
}
.preview-bullets {
  list-style: none;
  padding: 0;
  margin: 0;
}
.preview-bullets li {
  position: relative;
  padding-left: 18px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text-secondary);
}
.preview-bullets li::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 10px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-primary);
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

/* 图表建议弹窗 */
.chart-result {
  padding: 16px 0;
}

.charts-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.chart-item {
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: 12px;
}

.chart-type {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  margin-bottom: 4px;
}

.chart-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.chart-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.chart-data {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--ds-border);
}

.data-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.chart-data code {
  font-size: 12px;
  background: var(--ds-bg-elevated);
  padding: 4px 8px;
  border-radius: 4px;
  margin-left: 8px;
}

/* 图示生成弹窗 */
.diagram-options {
  margin-bottom: 16px;
}

.diagram-result {
  padding: 16px 0;
}

.mermaid-code {
  margin-bottom: 16px;
}

.code-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.code-header span {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.code-block {
  background: #1a1a2e;
  color: #e6e8f0;
  padding: 16px;
  border-radius: 10px;
  font-size: 12px;
  overflow-x: auto;
  margin: 0;
}

.diagram-desc {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.slide-diagram {
  padding: 10px 12px;
  border: 1px dashed var(--ds-border);
  border-radius: 8px;
  background: var(--ds-bg-elevated, #fafbff);
}

.slide-diagram-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.slide-diagram-code,
.preview-diagram pre {
  margin: 0;
  padding: 10px;
  background: #1a1a2e;
  color: #e6e8f0;
  border-radius: 8px;
  font-size: 11px;
  line-height: 1.5;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

.preview-diagram {
  margin-top: 12px;
}

.preview-diagram-label {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-bottom: 4px;
}

.diagram-apply-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--ds-border);
}

.apply-label {
  font-size: 13px;
  color: var(--ds-text-secondary);
  white-space: nowrap;
}

.empty-result {
  text-align: center;
  padding: 32px;
  color: var(--ds-text-tertiary);
}

.error-result p {
  margin: 0 0 12px;
  color: var(--ds-danger, #f5576c);
}

@media (max-width: 900px) {
  .step1-grid {
    grid-template-columns: 1fr;
    gap: 24px;
  }
}
@media (max-width: 600px) {
  .template-grid {
    grid-template-columns: 1fr;
  }
  .preview-grid {
    grid-template-columns: 1fr;
  }
}
</style>
