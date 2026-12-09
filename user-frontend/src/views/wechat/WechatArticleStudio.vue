<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  planWechatArticleBrief,
  writeWechatArticle,
  reviewWechatArticle,
  createWechatArticleProject,
  listWechatArticleProjects,
  getWechatArticleProject,
  updateWechatArticleProject,
  deleteWechatArticleProject
} from '../../api/wechatArticle'
import { generate, getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import {
  renderWechatArticle,
  buildWechatChecklist,
  escapeHtml,
  WECHAT_THEMES,
  WECHAT_HEADING_STYLES
} from '../../utils/wechatArticle'
import WechatArticlePreview from '../../components/WechatArticlePreview.vue'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { downloadBlob, safeFileName } from '../../utils/download'

const router = useRouter()
const route = useRoute()

const CATEGORIES = [
  { value: '科技数码', desc: '活人感 + 一手实测 + 从产品升到时代坐标' },
  { value: '资讯政务', desc: '事实与判断分离 + 灰底事实卡 + 持续更新' },
  { value: '文化情感', desc: '一个具体的人 + 想被截图的一句话 + 一个姿态' },
  { value: '财经财富', desc: '一手数据 + 敢下判断 + 明说前提' },
  { value: '知识科普', desc: '一个贯穿全篇的类比 + 一层层再问一步' },
  { value: '时尚生活', desc: '主张 + 单品挂场景 + 材质级细节' },
  { value: '美食旅行', desc: '到场感官细节 + 暗知识 + 实用信息卡' },
  { value: '人物特稿', desc: '具体动作开场 + 私人细节 + 锋利原话' },
  { value: '影视剧评', desc: '反共识视角 + 镜头级细节 + 剧透边界' },
  { value: '活动营销', desc: '前三行讲清 + 门槛透明 + 明确 CTA' }
]

const ACCOUNT_TYPES = ['个人号', '官号']
const PERSONAS = ['理性冷静', '犀利', '老练', '温柔']
const EMOTION_LEVELS = ['低强度着色', '明显态度']
const WORD_COUNTS = [1200, 1800, 2500, 3500]
const MP_URL = 'https://mp.weixin.qq.com/'
const DRAFT_KEY = 'wechat_article_studio_draft_v1'

const activeStep = ref(0)
const form = reactive({
  brand: '',
  topic: '',
  targetUser: '',
  category: '科技数码',
  accountType: '个人号',
  persona: '理性冷静',
  emotionLevel: '低强度着色',
  hardInfo: '',
  wordCount: 1800,
  title: '',
  body: '',
  llmModel: ''
})

useTemplatePrefill(form, { fallbackField: 'topic' })

const brief = ref(null)
const outline = ref([])
const layoutTheme = ref('blue')
const headingStyle = ref('A')
const coverImages = ref([])
const coverPrompt = ref('')
const imageModels = ref([])
const imageModel = ref('image-01')
const coverGenerating = ref(false)

const points = ref(0)
const llmModels = ref([])
const briefLoading = ref(false)
const writing = ref(false)
const reviewing = ref(false)
const reviewResult = ref(null)

const featureCosts = reactive({ brief: 0, write: 0, review: 0, image: 0 })
const featureEnabled = reactive({ brief: true, write: true, review: true, image: true })

const projectId = ref(null)
const projectStatus = ref('DRAFT')
const projectSaving = ref(false)
// 自动保存失败时在页面标记，避免出现“已保存”的假象
const projectSaveFailed = ref(false)
const projectsVisible = ref(false)
const projectsLoading = ref(false)
const recentProjects = ref([])

const initialProjectId = Number(route.query.projectId)
if (Number.isFinite(initialProjectId) && initialProjectId > 0) {
  projectId.value = initialProjectId
}

/* ---------- 排版与预览 ---------- */
const rendered = computed(() =>
  renderWechatArticle({
    title: form.title,
    body: form.body,
    theme: layoutTheme.value,
    headingStyle: headingStyle.value
  })
)

const wordCount = computed(() => rendered.value.wordCount)
const articleHtml = computed(() => rendered.value.html)
const checklist = computed(() =>
  buildWechatChecklist({
    title: form.title,
    body: form.body,
    outline: outline.value,
    coverPrompt: coverPrompt.value,
    coverImages: coverImages.value
  })
)
const checklistPassed = computed(() => checklist.value.filter((item) => item.passed).length)

const positioning = computed(() => brief.value?.positioning || null)
const titleOptions = computed(() => brief.value?.titles || [])
const keySentences = computed(() => brief.value?.keySentences || [])
const materials = computed(() => brief.value?.materials || [])

const positioningFields = computed(() => {
  const p = positioning.value
  if (!p) return []
  return [
    { label: '谁在说话', value: p.speaker },
    { label: '品类', value: p.category },
    { label: '切入角度', value: p.angle },
    { label: '核心问题', value: p.coreQuestion },
    { label: '读者收获', value: p.readerTakeaway },
    { label: '语气', value: p.tone }
  ].filter((item) => item.value)
})

const fullMarkdown = computed(() => {
  const title = form.title.trim()
  return `${title ? `# ${title}\n\n` : ''}${form.body.trim()}`
})

const themeList = computed(() =>
  Object.entries(WECHAT_THEMES).map(([value, theme]) => ({ value, ...theme }))
)

/* ---------- 草稿暂存 ---------- */
const saveDraft = () => {
  try {
    sessionStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({
        form: { ...form },
        brief: brief.value,
        outline: outline.value,
        layoutTheme: layoutTheme.value,
        headingStyle: headingStyle.value,
        coverImages: coverImages.value,
        coverPrompt: coverPrompt.value,
        activeStep: activeStep.value,
        projectId: projectId.value,
        projectStatus: projectStatus.value,
        imageModel: imageModel.value
      })
    )
  } catch (e) {}
}

const restoreDraft = () => {
  if (route.query.template) return
  try {
    const raw = sessionStorage.getItem(DRAFT_KEY)
    if (!raw) return
    const draft = JSON.parse(raw)
    if (draft.form && typeof draft.form === 'object') Object.assign(form, draft.form)
    if (!projectId.value && draft.projectId) {
      const id = Number(draft.projectId)
      if (Number.isFinite(id) && id > 0) projectId.value = id
    }
    if (draft.projectStatus) projectStatus.value = draft.projectStatus
    if (draft.brief) brief.value = draft.brief
    if (Array.isArray(draft.outline)) outline.value = draft.outline
    if (draft.layoutTheme) layoutTheme.value = draft.layoutTheme
    if (draft.headingStyle) headingStyle.value = draft.headingStyle
    if (Array.isArray(draft.coverImages)) coverImages.value = draft.coverImages
    if (draft.coverPrompt) coverPrompt.value = draft.coverPrompt
    if (draft.imageModel) imageModel.value = draft.imageModel
    if (Number.isInteger(draft.activeStep)) {
      activeStep.value = Math.min(Math.max(draft.activeStep, 0), 3)
    }
  } catch (e) {}
}

if (!projectId.value) {
  restoreDraft()
}

watch(
  [form, brief, outline, layoutTheme, headingStyle, coverImages, coverPrompt, activeStep, imageModel],
  saveDraft,
  { deep: true }
)

/* ---------- 文章项目 ---------- */
const formatProjectTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')

const buildProjectPayload = (extra = {}) => ({
  title: form.title || '',
  brand: form.brand || '',
  topic: form.topic || '',
  targetUser: form.targetUser || '',
  category: form.category || '',
  accountType: form.accountType || '',
  persona: form.persona || '',
  emotionLevel: form.emotionLevel || '',
  hardInfo: form.hardInfo || '',
  wordCount: Number(form.wordCount) || 0,
  body: form.body || '',
  brief: brief.value,
  outline: outline.value,
  layoutTheme: layoutTheme.value,
  headingStyle: headingStyle.value,
  coverImages: coverImages.value,
  coverPrompt: coverPrompt.value,
  llmModel: form.llmModel || '',
  activeStep: activeStep.value,
  status: projectStatus.value,
  ...extra
})

const applyProject = (data) => {
  if (!data) return
  projectId.value = Number(data.id)
  projectStatus.value = data.status || 'DRAFT'
  form.brand = data.brand || ''
  form.topic = data.topic || ''
  form.targetUser = data.targetUser || ''
  form.category = data.category || '科技数码'
  form.accountType = data.accountType || '个人号'
  form.persona = data.persona || '理性冷静'
  form.emotionLevel = data.emotionLevel || '低强度着色'
  form.hardInfo = data.hardInfo || ''
  form.wordCount = Number(data.wordCount) || 1800
  form.title = data.title || ''
  form.body = data.body || ''
  if (data.llmModel) form.llmModel = data.llmModel
  brief.value = data.brief || null
  outline.value = Array.isArray(data.outline) ? data.outline : []
  layoutTheme.value = data.layoutTheme || 'blue'
  headingStyle.value = data.headingStyle || 'A'
  coverImages.value = Array.isArray(data.coverImages) ? data.coverImages : []
  coverPrompt.value = data.coverPrompt || ''
  reviewResult.value = null
  const step = Number(data.activeStep)
  activeStep.value = Number.isFinite(step) ? Math.min(Math.max(step, 0), 3) : 0
}

const loadProjects = async () => {
  projectsLoading.value = true
  try {
    const list = await listWechatArticleProjects()
    recentProjects.value = Array.isArray(list) ? list : []
  } catch (e) {
    recentProjects.value = []
  } finally {
    projectsLoading.value = false
  }
}

const loadProject = async (id) => {
  try {
    const data = await getWechatArticleProject(id)
    applyProject(data)
    if (String(route.query.projectId || '') !== String(data.id)) {
      router.replace({ query: { ...route.query, projectId: String(data.id) } })
    }
    return true
  } catch (e) {
    if (e?.response?.status === 404) {
      projectId.value = null
      projectStatus.value = 'DRAFT'
      if (route.query.projectId) router.replace({ query: {} })
    }
    return false
  }
}

const hasProjectContent = () =>
  !!(
    form.brand.trim() ||
    form.topic.trim() ||
    form.title.trim() ||
    form.body.trim() ||
    brief.value ||
    outline.value.length ||
    coverImages.value.length
  )

const persistProject = async (extra = {}) => {
  if (!projectId.value && !hasProjectContent()) return null
  if (projectSaving.value) return projectId.value
  projectSaving.value = true
  const isNew = !projectId.value
  try {
    const payload = buildProjectPayload(extra)
    const data = isNew
      ? await createWechatArticleProject(payload)
      : await updateWechatArticleProject(projectId.value, payload)
    projectId.value = Number(data.id)
    projectStatus.value = data.status || projectStatus.value
    if (isNew) {
      router.replace({ query: { ...route.query, projectId: String(data.id) } })
    }
    projectSaveFailed.value = false
    loadProjects()
    return projectId.value
  } catch (e) {
    projectSaveFailed.value = true
    return null
  } finally {
    projectSaving.value = false
  }
}

const waitForProjectSave = async () => {
  let guard = 0
  while (projectSaving.value && guard < 20) {
    await new Promise((resolve) => setTimeout(resolve, 100))
    guard += 1
  }
}

const saveProjectManually = async () => {
  if (!hasProjectContent()) {
    ElMessage.warning('请先填写或生成内容再保存')
    return
  }
  await waitForProjectSave()
  const id = await persistProject()
  if (id) ElMessage.success('文章已保存到「我的文章」')
}

const resetArticleState = () => {
  form.brand = ''
  form.topic = ''
  form.targetUser = ''
  form.category = '科技数码'
  form.accountType = '个人号'
  form.persona = '理性冷静'
  form.emotionLevel = '低强度着色'
  form.hardInfo = ''
  form.wordCount = 1800
  form.title = ''
  form.body = ''
  form.llmModel = llmModels.value[0]?.code || ''
  brief.value = null
  outline.value = []
  reviewResult.value = null
  coverImages.value = []
  coverPrompt.value = ''
  layoutTheme.value = 'blue'
  headingStyle.value = 'A'
}

const startNewArticle = async (silent = false) => {
  if (!silent && (form.title.trim() || form.body.trim() || brief.value)) {
    try {
      await ElMessageBox.confirm(
        '当前页面内容将被清空，已保存的文章可在「我的文章」中重新打开。',
        '新建文章',
        { confirmButtonText: '新建', cancelButtonText: '取消', type: 'warning' }
      )
    } catch (e) {
      return false
    }
  }
  try {
    sessionStorage.removeItem(DRAFT_KEY)
  } catch (e) {}
  projectId.value = null
  projectStatus.value = 'DRAFT'
  resetArticleState()
  activeStep.value = 0
  router.replace({ query: {} })
  if (!silent) {
    ElMessage.success('已新建空白文章')
    loadProjects()
  }
  return true
}

const handleNewArticle = async () => {
  const ok = await startNewArticle()
  if (ok) projectsVisible.value = false
}

const openProject = async (item) => {
  if (!item || item.id == null) return
  const ok = await loadProject(item.id)
  if (ok) {
    projectsVisible.value = false
    ElMessage.success('已打开文章，可继续编辑')
  }
}

const handleDeleteProject = async (item) => {
  if (!item || item.id == null) return
  try {
    await ElMessageBox.confirm(
      `确定删除「${item.title || item.topic || '未命名文章'}」吗？`,
      '删除文章',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteWechatArticleProject(item.id)
    ElMessage.success('文章已删除')
    if (String(projectId.value) === String(item.id)) {
      await startNewArticle(true)
    }
    loadProjects()
  } catch (e) {}
}

const openProjects = () => {
  projectsVisible.value = true
  loadProjects()
}

const handleCompleteProject = async () => {
  await waitForProjectSave()
  const id = await persistProject({ status: 'COMPLETED', activeStep: 3 })
  if (id) ElMessage.success('已完成并保存到「我的文章」')
  await startNewArticle(true)
}

watch(
  () => route.query.projectId,
  (val) => {
    if (val && String(val) !== String(projectId.value)) {
      loadProject(Number(val))
    }
  }
)

/* ---------- 积分、模型 ---------- */
const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {
    points.value = 0
  }
}

const loadCosts = async () => {
  const map = {
    brief: 'wechat_article_brief',
    write: 'wechat_article_write',
    review: 'wechat_article_review',
    image: 'image:generate'
  }
  await Promise.all(
    Object.entries(map).map(async ([key, code]) => {
      try {
        const res = await estimatePointsByFeature(code)
        featureCosts[key] = res?.cost || 0
        featureEnabled[key] = res?.enabled !== false
      } catch (e) {
        featureEnabled[key] = false
      }
    })
  )
}

const loadModels = async () => {
  try {
    const list = await getLlmModels()
    llmModels.value = Array.isArray(list) ? list : []
    if (!form.llmModel && llmModels.value.length) {
      form.llmModel = llmModels.value[0].code
    }
  } catch (e) {
    llmModels.value = []
  }
}

const loadImageModels = async () => {
  try {
    const list = await getImageModels()
    imageModels.value = Array.isArray(list) ? list : []
    const names = imageModels.value.map((m) => m.modelName)
    if (names.length && !names.includes(imageModel.value)) {
      imageModel.value = names[0]
    }
  } catch (e) {
    imageModels.value = []
  }
}

/* ---------- 第一步：选题简报 ---------- */
const handleBrief = async () => {
  if (!form.topic.trim()) {
    ElMessage.warning('请先填写文章主题')
    return
  }
  if (!featureEnabled.brief) {
    ElMessage.warning('选题简报暂未开放')
    return
  }
  briefLoading.value = true
  try {
    const data = await planWechatArticleBrief({
      brand: form.brand,
      topic: form.topic,
      targetUser: form.targetUser,
      category: form.category,
      accountType: form.accountType,
      persona: form.persona,
      emotionLevel: form.emotionLevel,
      hardInfo: form.hardInfo,
      wordCount: form.wordCount,
      llmModel: form.llmModel
    })
    brief.value = data || null
    outline.value = Array.isArray(data?.outline) ? data.outline : []
    coverPrompt.value = data?.coverPrompt || ''
    const firstTitle = data?.titles?.[0]?.title
    if (firstTitle && !form.title.trim()) form.title = firstTitle
    ElMessage.success('选题简报已生成')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    briefLoading.value = false
  }
}

const useTitle = (item) => {
  if (!item?.title) return
  form.title = item.title
  activeStep.value = 1
  persistProject()
  ElMessage.success('已带入标题，继续生成正文')
}

/* ---------- 第二步：正文写作 ---------- */
const handleWrite = async () => {
  if (!form.topic.trim() && !form.title.trim()) {
    ElMessage.warning('请先填写主题或标题')
    return
  }
  if (!featureEnabled.write) {
    ElMessage.warning('正文写作暂未开放')
    return
  }
  writing.value = true
  try {
    const data = await writeWechatArticle({
      title: form.title,
      topic: form.topic,
      category: form.category,
      accountType: form.accountType,
      persona: form.persona,
      emotionLevel: form.emotionLevel,
      briefJson: brief.value ? JSON.stringify(brief.value) : '',
      outlineJson: outline.value.length ? JSON.stringify(outline.value) : '',
      hardInfo: form.hardInfo,
      wordCount: form.wordCount,
      llmModel: form.llmModel
    })
    if (data?.title) form.title = data.title
    form.body = data?.body || data?.markdown || ''
    ElMessage.success('正文已生成，可继续润色或进入排版')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    writing.value = false
  }
}

/* ---------- 排版与质检 ---------- */
const handleReview = async () => {
  if (!form.body.trim()) {
    ElMessage.warning('请先生成或填写正文')
    return
  }
  if (!featureEnabled.review) {
    ElMessage.warning('质检暂未开放')
    return
  }
  reviewing.value = true
  try {
    reviewResult.value = await reviewWechatArticle({
      title: form.title,
      body: form.body,
      category: form.category,
      accountType: form.accountType,
      llmModel: form.llmModel
    })
    ElMessage.success('质检完成')
    fetchPoints()
  } catch (e) {
    // 拦截器已提示
  } finally {
    reviewing.value = false
  }
}

const applyRewrite = () => {
  const rewritten = reviewResult.value?.rewrittenBody
  if (!rewritten || !rewritten.trim()) return
  form.body = rewritten.trim()
  reviewResult.value = null
  ElMessage.success('已应用改写版本，可再次质检')
  persistProject()
}

/* ---------- 封面图 ---------- */
const handleCoverImage = async () => {
  if (!coverPrompt.value.trim()) {
    ElMessage.warning('请先生成选题简报，拿到封面生图提示词')
    return
  }
  if (!featureEnabled.image) {
    ElMessage.warning('AI 生图暂未开放')
    return
  }
  coverGenerating.value = true
  try {
    const data = await generate({
      brand: form.brand || '公众号封面',
      platform: 'AI图片生成',
      withImage: true,
      imagePrompt: coverPrompt.value,
      imageParams: {
        model: imageModel.value,
        // 先按 16:9 生成，下载时再居中裁切为公众号推荐的 2.35:1
        aspectRatio: '16:9',
        n: 1
      }
    })
    const urls = Array.isArray(data?.imageUrls) ? data.imageUrls : []
    if (!urls.length) {
      ElMessage.warning('没有拿到封面图，请稍后重试')
      return
    }
    coverImages.value = urls
    ElMessage.success('封面图已生成')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    coverGenerating.value = false
  }
}

/* ---------- 封面下载：居中裁切为公众号 2.35:1 ---------- */
const COVER_RATIO = 2.35

const downloadCover = async (url) => {
  if (!url) return
  try {
    const response = await fetch(url, { mode: 'cors' })
    if (!response.ok) throw new Error('封面下载失败')
    const blob = await response.blob()
    const bitmap = await createImageBitmap(blob)
    const sourceRatio = bitmap.width / bitmap.height
    let cropW = bitmap.width
    let cropH = bitmap.height
    if (sourceRatio > COVER_RATIO) {
      cropW = Math.round(bitmap.height * COVER_RATIO)
    } else {
      cropH = Math.round(bitmap.width / COVER_RATIO)
    }
    const dx = Math.round((bitmap.width - cropW) / 2)
    const dy = Math.round((bitmap.height - cropH) / 2)
    const canvas = document.createElement('canvas')
    canvas.width = 1175
    canvas.height = 500
    const ctx = canvas.getContext('2d')
    ctx.drawImage(bitmap, dx, dy, cropW, cropH, 0, 0, canvas.width, canvas.height)
    const outBlob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/png'))
    if (!outBlob) throw new Error('封面裁切失败')
    downloadBlob(outBlob, safeFileName(`${form.brand || '公众号'}-封面2.35`, 'png'))
    ElMessage.success('封面已裁切为 2.35:1 并下载')
  } catch (e) {
    // 跨域图片无法裁切时退回原图下载，保证用户能拿到封面
    window.open(url, '_blank', 'noopener')
    ElMessage.warning('图片跨域无法自动裁切，已打开原图，请手动裁切为 2.35:1')
  }
}

const copyText = async (text, tip = '已复制') => {
  const value = String(text || '')
  if (!value.trim()) {
    ElMessage.warning('没有可复制的内容')
    return false
  }
  try {
    await navigator.clipboard.writeText(value)
    ElMessage.success(tip)
    return true
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择内容复制')
    }
    return false
  }
}

const fallbackCopyHtml = (html) => {
  const holder = document.createElement('div')
  holder.innerHTML = html
  holder.style.position = 'fixed'
  holder.style.left = '-9999px'
  holder.style.top = '0'
  document.body.appendChild(holder)
  const range = document.createRange()
  range.selectNodeContents(holder)
  const selection = window.getSelection()
  selection.removeAllRanges()
  selection.addRange(range)
  let ok = false
  try {
    ok = document.execCommand('copy')
  } catch (e) {
    ok = false
  }
  selection.removeAllRanges()
  document.body.removeChild(holder)
  if (ok) {
    ElMessage.success('排版稿已复制，去公众号后台粘贴即可')
  } else {
    ElMessage.error('复制失败，可下载 HTML 后手动复制')
  }
}

const copyRichHtml = async () => {
  if (!articleHtml.value.trim()) {
    ElMessage.warning('请先完成正文')
    return
  }
  try {
    const htmlBlob = new Blob([articleHtml.value], { type: 'text/html' })
    const textBlob = new Blob([form.body], { type: 'text/plain' })
    await navigator.clipboard.write([
      new ClipboardItem({ 'text/html': htmlBlob, 'text/plain': textBlob })
    ])
    ElMessage.success('排版稿已复制，去公众号后台粘贴即可')
  } catch (e) {
    fallbackCopyHtml(articleHtml.value)
  }
}

const downloadHtml = () => {
  if (!form.body.trim()) {
    ElMessage.warning('请先完成正文')
    return
  }
  const title = form.title.trim() || '公众号文章'
  const doc = `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>${escapeHtml(title)}</title>
</head>
<body style="margin:0;padding:24px 18px;background:#ffffff;">
<p style="margin:0 0 26px;font-size:24px;line-height:1.45;font-weight:bold;color:#1a1a1a;">${escapeHtml(title)}</p>
${articleHtml.value}
</body>
</html>`
  const blob = new Blob([doc], { type: 'text/html;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${title}.html`
  link.click()
  URL.revokeObjectURL(url)
  ElMessage.success('HTML 已下载，可打开后手动复制正文')
}

const openMp = () => {
  window.open(MP_URL, '_blank', 'noopener')
}

const publishWithCopy = async () => {
  window.open(MP_URL, '_blank', 'noopener')
  await copyRichHtml()
}

/* ---------- 步骤 ---------- */
const nextStep = () => {
  if (activeStep.value === 0 && !form.topic.trim() && !brief.value) {
    ElMessage.warning('请先填写主题或生成选题简报')
    return
  }
  if (activeStep.value === 1 && (!form.title.trim() || !form.body.trim())) {
    ElMessage.warning('请先完成标题和正文')
    return
  }
  if (activeStep.value < 3) {
    activeStep.value += 1
    persistProject()
  }
}

const prevStep = () => {
  if (activeStep.value > 0) activeStep.value -= 1
}

onMounted(async () => {
  fetchPoints()
  loadCosts()
  loadModels()
  loadImageModels()
  loadProjects()
  if (projectId.value) {
    await loadProject(projectId.value)
  }
})
</script>

<template>
  <div class="studio-page">
    <div class="page-inner">
      <div class="studio-header">
        <div>
          <h1 class="studio-title">公众号工作台</h1>
          <p class="studio-sub">
            定位 → 写作 → 排版 → 发布，一条链路做完一篇可直接粘贴到公众号后台的推文
          </p>
        </div>
        <div class="studio-head-actions">
          <el-tag
            v-if="projectId"
            size="small"
            :type="projectStatus === 'COMPLETED' ? 'success' : 'info'"
          >
            {{ projectStatus === 'COMPLETED' ? '已完成' : '进行中' }}
          </el-tag>
          <el-tag v-if="projectSaveFailed" size="small" type="danger">未保存</el-tag>
          <el-button size="small" :loading="projectSaving" @click="saveProjectManually">保存</el-button>
          <el-button size="small" @click="openProjects">我的文章</el-button>
          <el-button size="small" @click="handleNewArticle">新建文章</el-button>
          <el-button text @click="router.push('/generate')">去内容生成 →</el-button>
        </div>
      </div>

      <el-card shadow="never" class="steps-card">
        <el-steps :active="activeStep" finish-status="success" align-center>
          <el-step title="定位" description="品类与选题" />
          <el-step title="写作" description="标题与正文" />
          <el-step title="排版" description="样式与质检" />
          <el-step title="发布" description="自查与复制" />
        </el-steps>
      </el-card>

      <!-- 第一步：定位选题 -->
      <el-card v-show="activeStep === 0" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第一步：定位与选题</span>
            <span class="card-hint">先确定谁在说话、写给谁、这篇能带走什么</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <el-form label-position="top">
              <el-form-item label="内容品类">
                <el-select v-model="form.category" style="width: 100%">
                  <el-option
                    v-for="item in CATEGORIES"
                    :key="item.value"
                    :label="item.value"
                    :value="item.value"
                  >
                    <span>{{ item.value }}</span>
                    <span class="option-desc">{{ item.desc }}</span>
                  </el-option>
                </el-select>
                <div class="field-meta">
                  {{ CATEGORIES.find((c) => c.value === form.category)?.desc }}
                </div>
              </el-form-item>

              <div class="form-row">
                <el-form-item label="账号类型">
                  <el-radio-group v-model="form.accountType">
                    <el-radio-button v-for="t in ACCOUNT_TYPES" :key="t" :value="t">{{ t }}</el-radio-button>
                  </el-radio-group>
                </el-form-item>
                <el-form-item label="情绪强度">
                  <el-select v-model="form.emotionLevel" style="width: 100%">
                    <el-option v-for="e in EMOTION_LEVELS" :key="e" :label="e" :value="e" />
                  </el-select>
                </el-form-item>
              </div>

              <div class="form-row">
                <el-form-item label="人设锚点">
                  <el-select v-model="form.persona" style="width: 100%">
                    <el-option v-for="p in PERSONAS" :key="p" :label="p" :value="p" />
                  </el-select>
                </el-form-item>
                <el-form-item label="目标字数">
                  <el-select v-model="form.wordCount" style="width: 100%">
                    <el-option v-for="w in WORD_COUNTS" :key="w" :label="`约 ${w} 字`" :value="w" />
                  </el-select>
                </el-form-item>
              </div>

              <el-form-item label="公众号 / 品牌（可选）">
                <el-input v-model="form.brand" maxlength="255" placeholder="例如：MarketGen AI" clearable />
              </el-form-item>

              <el-form-item label="文章主题">
                <el-input
                  v-model="form.topic"
                  type="textarea"
                  :rows="3"
                  maxlength="500"
                  show-word-limit
                  placeholder="例如：AI 产品功能越做越多，为什么用户反而不会用了"
                />
              </el-form-item>

              <el-form-item label="目标读者（可选）">
                <el-input
                  v-model="form.targetUser"
                  maxlength="255"
                  placeholder="例如：关注 AI 工具的产品经理"
                  clearable
                />
              </el-form-item>

              <el-form-item label="硬信息与素材（可选，建议填）">
                <el-input
                  v-model="form.hardInfo"
                  type="textarea"
                  :rows="3"
                  placeholder="具体数字、时间、案例、亲历细节、采访原话；有这些就不会写成空泛通稿"
                />
              </el-form-item>

              <el-form-item label="大模型">
                <el-select v-model="form.llmModel" style="width: 100%" placeholder="选择大模型">
                  <el-option
                    v-for="model in llmModels"
                    :key="model.code"
                    :label="model.name"
                    :value="model.code"
                  />
                </el-select>
              </el-form-item>
            </el-form>

            <PointsEstimate
              :balance="points"
              :cost="featureCosts.brief"
              feature-label="选题简报"
              :enabled="featureEnabled.brief"
            />

            <el-button
              type="primary"
              class="action-btn"
              :loading="briefLoading"
              :disabled="!featureEnabled.brief"
              @click="handleBrief"
            >
              {{ briefLoading ? '生成中…' : '生成选题简报' }}
            </el-button>
          </div>

          <div class="col-result">
            <template v-if="brief">
              <div v-if="positioningFields.length" class="result-block">
                <div class="block-title">账号定位</div>
                <div class="brief-grid">
                  <div v-for="field in positioningFields" :key="field.label" class="brief-item">
                    <span class="brief-label">{{ field.label }}</span>
                    <span class="brief-value">{{ field.value }}</span>
                  </div>
                </div>
              </div>

              <div v-if="titleOptions.length" class="result-block">
                <div class="block-title">标题方案</div>
                <div class="topic-list">
                  <div v-for="(item, i) in titleOptions" :key="i" class="topic-card">
                    <div class="topic-top">
                      <span class="topic-index">{{ String(i + 1).padStart(2, '0') }}</span>
                      <el-tag size="small" effect="plain">{{ item.style || '标题' }}</el-tag>
                    </div>
                    <div class="topic-title">{{ item.title }}</div>
                    <div v-if="item.why" class="topic-why">{{ item.why }}</div>
                    <el-button size="small" text type="primary" @click="useTitle(item)">
                      用这个标题 →
                    </el-button>
                  </div>
                </div>
              </div>

              <div v-if="outline.length" class="result-block">
                <div class="block-title">文章大纲</div>
                <div class="topic-list">
                  <div v-for="(section, i) in outline" :key="i" class="outline-card">
                    <div class="outline-head">
                      <span class="topic-index">{{ String(i + 1).padStart(2, '0') }}</span>
                      <span class="outline-title">{{ section.heading }}</span>
                      <el-tag v-if="section.words" size="small" effect="plain">
                        约 {{ section.words }} 字
                      </el-tag>
                    </div>
                    <div v-if="section.points?.length" class="outline-points">
                      <div v-for="(point, j) in section.points" :key="j" class="outline-point">
                        · {{ point }}
                      </div>
                    </div>
                    <div v-if="section.visual" class="outline-visual">配图：{{ section.visual }}</div>
                    <div v-if="section.emphasis" class="outline-emphasis">
                      重点：{{ section.emphasis }}
                    </div>
                  </div>
                </div>
              </div>

              <div v-if="keySentences.length" class="result-block">
                <div class="block-title">金句候选</div>
                <div class="sentence-list">
                  <div v-for="(sentence, i) in keySentences" :key="i" class="sentence-item">
                    {{ sentence }}
                  </div>
                </div>
              </div>

              <div v-if="materials.length" class="result-block">
                <div class="block-title">素材清单</div>
                <div class="sentence-list">
                  <div v-for="(item, i) in materials" :key="i" class="material-item">
                    {{ i + 1 }}. {{ item }}
                  </div>
                </div>
              </div>

              <div v-if="coverPrompt" class="prompt-box">
                <div class="prompt-head">
                  <span>封面生图 Prompt</span>
                  <el-button size="small" text @click="copyText(coverPrompt, '提示词已复制')">复制</el-button>
                </div>
                <div class="prompt-text">{{ coverPrompt }}</div>
              </div>
            </template>

            <template v-else>
              <div class="empty-card">
                <div class="empty-icon">📐</div>
                <p>
                  填写品类与主题后，生成账号定位、3 个标题、文章大纲、金句与素材清单。
                  图文穿插是硬要求，大纲会给出每章可执行的配图建议。
                </p>
              </div>
              <div v-if="recentProjects.length" class="recent-articles">
                <div class="recent-head">
                  <span class="block-title">最近文章</span>
                  <el-button size="small" text type="primary" @click="openProjects">查看全部</el-button>
                </div>
                <div
                  v-for="item in recentProjects.slice(0, 3)"
                  :key="item.id"
                  class="recent-item"
                  @click="openProject(item)"
                >
                  <div class="recent-title">{{ item.title || item.topic || '未命名文章' }}</div>
                  <div class="recent-meta">
                    <el-tag size="small" :type="item.status === 'COMPLETED' ? 'success' : 'info'">
                      {{ item.status === 'COMPLETED' ? '已完成' : '进行中' }}
                    </el-tag>
                    <span>第 {{ (item.activeStep || 0) + 1 }} 步</span>
                    <span>{{ formatProjectTime(item.updateTime) }}</span>
                  </div>
                </div>
              </div>
            </template>
          </div>
        </div>
      </el-card>

      <!-- 第二步：写作 -->
      <el-card v-show="activeStep === 1" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第二步：标题与正文</span>
            <span class="card-hint">一到两句一段，事实优先，重点句用 **加粗** 标出</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <el-form label-position="top">
              <el-form-item label="文章标题">
                <el-input
                  v-model="form.title"
                  maxlength="64"
                  show-word-limit
                  placeholder="标题不超过 64 字，保留具体信息"
                />
              </el-form-item>

              <el-form-item label="正文（Markdown）">
                <el-input
                  v-model="form.body"
                  type="textarea"
                  :rows="18"
                  placeholder="可以点击下方 AI 生成，也可以直接粘贴自己的初稿；## 为章节标题，> 为引用，**重点** 为强调"
                />
                <div class="field-meta">正文 {{ wordCount }} 字 · {{ rendered.headings }} 个章节</div>
              </el-form-item>

              <el-form-item label="大模型">
                <el-select v-model="form.llmModel" style="width: 100%" placeholder="选择大模型">
                  <el-option
                    v-for="model in llmModels"
                    :key="model.code"
                    :label="model.name"
                    :value="model.code"
                  />
                </el-select>
              </el-form-item>
            </el-form>

            <PointsEstimate
              :balance="points"
              :cost="featureCosts.write"
              feature-label="正文写作"
              :enabled="featureEnabled.write"
            />

            <el-button
              type="primary"
              class="action-btn"
              :loading="writing"
              :disabled="!featureEnabled.write"
              @click="handleWrite"
            >
              {{ writing ? '生成中…' : 'AI 生成正文' }}
            </el-button>

            <div v-if="outline.length" class="outline-reference">
              <div class="block-title">大纲参考</div>
              <div v-for="(section, i) in outline" :key="i" class="outline-ref-item">
                <span class="topic-index">{{ String(i + 1).padStart(2, '0') }}</span>
                <span>{{ section.heading }}</span>
              </div>
            </div>
          </div>

          <div class="col-result">
            <WechatArticlePreview
              :title="form.title"
              :html="articleHtml"
              :account-name="form.brand || '我的公众号'"
              :category="form.category"
              :word-count="wordCount"
              :cover-image="coverImages[0] || ''"
            />
          </div>
        </div>
      </el-card>

      <!-- 第三步：排版与质检 -->
      <el-card v-show="activeStep === 2" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第三步：排版与质检</span>
            <span class="card-hint">全篇只用一种章节标题样式，配色与品类调性一致</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <div class="result-block">
              <div class="block-title">配色主题</div>
              <div class="theme-list">
                <div
                  v-for="theme in themeList"
                  :key="theme.value"
                  class="theme-item"
                  :class="{ active: layoutTheme === theme.value }"
                  @click="layoutTheme = theme.value"
                >
                  <span class="theme-dot" :style="{ background: theme.primary }"></span>
                  <span>{{ theme.name }}</span>
                </div>
              </div>
            </div>

            <div class="result-block">
              <div class="block-title">章节标题样式</div>
              <div class="heading-list">
                <div
                  v-for="style in WECHAT_HEADING_STYLES"
                  :key="style.value"
                  class="heading-item"
                  :class="{ active: headingStyle === style.value }"
                  @click="headingStyle = style.value"
                >
                  <span class="heading-badge">{{ style.value }}</span>
                  <div class="heading-info">
                    <span class="heading-name">{{ style.name }}</span>
                    <span class="heading-hint">{{ style.hint }}</span>
                  </div>
                </div>
              </div>
            </div>

            <div class="result-block review-block">
              <div class="review-head">
                <span class="block-title">发布前质检 / 去 AI 味</span>
                <el-button
                  size="small"
                  type="primary"
                  plain
                  :loading="reviewing"
                  :disabled="!featureEnabled.review"
                  @click="handleReview"
                >
                  {{ reviewing ? '检查中…' : '开始质检' }}
                </el-button>
              </div>
              <PointsEstimate
                :balance="points"
                :cost="featureCosts.review"
                feature-label="去 AI 味质检"
                :enabled="featureEnabled.review"
              />

              <template v-if="reviewResult">
                <div class="review-score">
                  <span class="review-score-value">{{ reviewResult.score ?? 0 }}</span>
                  <span class="review-score-label">/ 100</span>
                  <span class="review-summary">{{ reviewResult.summary }}</span>
                </div>
                <div v-if="reviewResult.issues?.length" class="review-issues">
                  <div v-for="(issue, i) in reviewResult.issues" :key="i" class="review-issue">
                    <div class="review-issue-type">{{ issue.type || '问题' }}</div>
                    <div v-if="issue.quote" class="review-issue-quote">「{{ issue.quote }}」</div>
                    <div class="review-issue-tip">{{ issue.suggestion }}</div>
                  </div>
                </div>
                <div v-if="reviewResult.suggestions?.length" class="review-suggestions">
                  <div v-for="(tip, i) in reviewResult.suggestions" :key="i">· {{ tip }}</div>
                </div>
                <el-button
                  v-if="reviewResult.rewrittenBody"
                  size="small"
                  type="success"
                  plain
                  @click="applyRewrite"
                >
                  应用改写版本
                </el-button>
              </template>
              <div v-else class="review-empty">
                检查段落节奏、AI 缝合词、强调数量、事实密度与开头结尾，给出可执行的修改建议。
              </div>
            </div>

            <div class="publish-actions">
              <el-button type="primary" @click="copyRichHtml">复制排版正文</el-button>
              <el-button @click="copyText(fullMarkdown, 'Markdown 已复制')">复制 Markdown</el-button>
              <el-button @click="downloadHtml">下载 HTML</el-button>
            </div>
            <div class="publish-hint">
              复制的是带行内样式的富文本，粘贴到公众号后台编辑器即可保留排版；标题单独复制后填入标题栏。
            </div>
          </div>

          <div class="col-result">
            <WechatArticlePreview
              :title="form.title"
              :html="articleHtml"
              :account-name="form.brand || '我的公众号'"
              :category="form.category"
              :word-count="wordCount"
              :cover-image="coverImages[0] || ''"
            />
          </div>
        </div>
      </el-card>

      <!-- 第四步：发布 -->
      <el-card v-show="activeStep === 3" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第四步：发布与自查</span>
            <span class="card-hint">复制排版稿 → 粘贴公众号后台 → 上传图片 → 发布</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <div class="checklist-head">
              <span class="block-title">发布前自查</span>
              <el-tag :type="checklistPassed === checklist.length ? 'success' : 'warning'" size="small">
                {{ checklistPassed }}/{{ checklist.length }} 通过
              </el-tag>
            </div>
            <div class="checklist">
              <div v-for="item in checklist" :key="item.name" class="checklist-item">
                <span class="check-icon" :class="item.passed ? 'ok' : 'fail'">
                  {{ item.passed ? '✓' : '✕' }}
                </span>
                <div class="check-main">
                  <div class="check-name">{{ item.name }}</div>
                  <div v-if="!item.passed" class="check-tip">{{ item.tip }}</div>
                </div>
              </div>
            </div>

            <div class="publish-section">
              <div class="checklist-head">
                <span class="block-title">发布内容</span>
                <el-tag v-if="coverImages.length" size="small" effect="plain">封面 1 张</el-tag>
              </div>
              <div class="publish-preview">
                <div class="publish-title">{{ form.title || '未填写标题' }}</div>
                <div class="publish-body">{{ form.body || '未填写正文' }}</div>
              </div>
              <div class="publish-actions">
                <el-button size="small" @click="copyText(form.title, '标题已复制')">复制标题</el-button>
                <el-button size="small" @click="copyText(form.body, '正文已复制')">复制纯文本</el-button>
                <el-button size="small" type="primary" @click="copyRichHtml">复制排版正文</el-button>
              </div>
              <div class="publish-actions">
                <el-button type="danger" plain @click="publishWithCopy">复制并打开公众号后台</el-button>
                <el-button plain @click="downloadHtml">下载 HTML</el-button>
                <el-button plain @click="openMp">打开 mp.weixin.qq.com</el-button>
              </div>
              <div class="publish-hint">
                公众号后台会剥离 style 标签与 class，本页复制的是逐元素行内样式，粘贴后排版可保留；
                正文图片需在后台手动上传，图注与来源已在素材清单中给出。
              </div>
            </div>

            <div class="cover-section">
              <div class="checklist-head">
                <span class="block-title">封面 / 首图</span>
                <el-button size="small" text type="primary" @click="copyText(coverPrompt, '提示词已复制')">
                  复制生图提示词
                </el-button>
              </div>
              <div class="cover-options">
                <div v-if="imageModels.length" class="cover-kv">
                  <span class="brief-label">生图模型</span>
                  <el-select v-model="imageModel" size="small" style="width: 160px">
                    <el-option
                      v-for="m in imageModels"
                      :key="m.modelName"
                      :label="m.name || m.modelName"
                      :value="m.modelName"
                    />
                  </el-select>
                </div>
              </div>
              <PointsEstimate
                :balance="points"
                :cost="featureCosts.image"
                feature-label="封面生图"
                :enabled="featureEnabled.image"
              />
              <el-button
                size="small"
                type="primary"
                :loading="coverGenerating"
                :disabled="!featureEnabled.image || !coverPrompt"
                @click="handleCoverImage"
              >
                {{ coverGenerating ? '生成中…' : '生成封面图' }}
              </el-button>
              <div v-if="coverImages.length" class="cover-image-result">
                <div v-for="(url, i) in coverImages" :key="i" class="cover-image-wrap">
                  <el-image
                    :src="url"
                    :preview-src-list="coverImages"
                    fit="cover"
                    class="cover-image-item"
                  />
                  <el-button size="small" type="primary" plain @click="downloadCover(url)"
                    >下载 2.35:1 封面</el-button
                  >
                </div>
                <div class="cover-image-hint">
                  点击下载会居中裁切为公众号推荐的 2.35:1；正文首图优先真实照片或可溯源截图。
                </div>
              </div>
              <div v-else-if="coverPrompt" class="cover-prompt-preview">{{ coverPrompt }}</div>
            </div>
          </div>

          <div class="col-result">
            <WechatArticlePreview
              :title="form.title"
              :html="articleHtml"
              :account-name="form.brand || '我的公众号'"
              :category="form.category"
              :word-count="wordCount"
              :cover-image="coverImages[0] || ''"
            />
          </div>
        </div>
      </el-card>

      <div class="step-nav">
        <el-button :disabled="activeStep === 0" @click="prevStep">上一步</el-button>
        <el-button v-if="activeStep < 3" type="primary" @click="nextStep">下一步</el-button>
        <template v-else>
          <el-button @click="copyRichHtml">复制排版正文</el-button>
          <el-button type="primary" @click="publishWithCopy">复制并打开公众号后台</el-button>
          <el-button type="warning" plain @click="handleCompleteProject">
            完成并新建下一篇
          </el-button>
        </template>
      </div>
    </div>

    <el-drawer
      v-model="projectsVisible"
      class="resizable-drawer"
      title="我的文章"
      size="min(440px, 94vw)"
      direction="rtl"
      resizable
    >
      <div class="project-drawer">
        <el-button type="primary" plain class="project-new" @click="handleNewArticle">
          + 新建文章
        </el-button>
        <div v-loading="projectsLoading" class="project-list">
          <div v-if="!projectsLoading && !recentProjects.length" class="project-empty">
            还没有文章项目。生成任意一步内容后会自动保存，也可以在右上角手动保存。
          </div>
          <div
            v-for="item in recentProjects"
            :key="item.id"
            class="project-item"
            :class="{ active: String(item.id) === String(projectId) }"
          >
            <div class="project-main" @click="openProject(item)">
              <div class="project-cover">
                <el-image v-if="item.coverUrl" :src="item.coverUrl" fit="cover" />
                <span v-else>📝</span>
              </div>
              <div class="project-info">
                <div class="project-title">{{ item.title || item.topic || '未命名文章' }}</div>
                <div class="project-meta">
                  <el-tag size="small" :type="item.status === 'COMPLETED' ? 'success' : 'info'">
                    {{ item.status === 'COMPLETED' ? '已完成' : '进行中' }}
                  </el-tag>
                  <span>{{ item.category || '通用' }}</span>
                  <span>{{ formatProjectTime(item.updateTime) }}</span>
                </div>
              </div>
            </div>
            <el-button text type="danger" size="small" @click.stop="handleDeleteProject(item)">
              删除
            </el-button>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.studio-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1320px;
  margin: 0 auto;
}

.studio-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.studio-title {
  margin: 0 0 8px;
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
}

.studio-sub {
  margin: 0;
  font-size: 14px;
  color: var(--ds-text-tertiary);
}

.studio-head-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
}

.steps-card {
  margin-bottom: 20px;
  border-radius: 16px;
  border: 1px solid var(--ds-border);
}

.steps-card :deep(.el-card__body) {
  padding: 20px 24px;
}

.step-card {
  border-radius: 16px;
  border: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow);
}

.step-card :deep(.el-card__header) {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border);
}

.step-card :deep(.el-card__body) {
  padding: 24px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.card-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
}

.card-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: 28px;
  align-items: start;
}

.col-form,
.col-result {
  min-width: 0;
}

.form-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.action-btn {
  width: 100%;
}

.option-desc {
  float: right;
  margin-left: 18px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.field-meta {
  width: 100%;
  margin-top: 4px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  text-align: right;
}

.empty-card {
  min-height: 360px;
  padding: 40px 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  color: var(--ds-text-tertiary);
  background: #fafbfe;
  border: 1px dashed #dce3f3;
  border-radius: 14px;
}

.empty-icon {
  font-size: 36px;
  margin-bottom: 12px;
}

.empty-card p {
  max-width: 380px;
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
}

.recent-articles {
  margin-top: 16px;
  padding: 14px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
}

.recent-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.recent-item {
  padding: 10px 12px;
  border: 1px solid #eef1f8;
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.recent-item + .recent-item {
  margin-top: 8px;
}

.recent-item:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.recent-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recent-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  flex-wrap: wrap;
}

.result-block {
  margin-bottom: 22px;
}

.block-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 10px;
}

.brief-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.brief-item {
  padding: 10px 12px;
  background: #f8faff;
  border: 1px solid #eef1f8;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.brief-label {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.brief-value {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text);
  word-break: break-word;
}

.topic-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.topic-card {
  padding: 12px 14px;
  background: #fff;
  border: 1px solid #eef1f8;
  border-radius: 12px;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.topic-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.topic-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.topic-index {
  font-family: monospace;
  font-size: 11px;
  color: var(--ds-primary);
}

.topic-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 4px;
  line-height: 1.5;
}

.topic-why {
  margin-top: 4px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.outline-card {
  padding: 12px 14px;
  background: #f8faff;
  border: 1px solid #eef1f8;
  border-radius: 12px;
}

.outline-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.outline-title {
  flex: 1;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.outline-points {
  margin-top: 8px;
}

.outline-point {
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
}

.outline-visual,
.outline-emphasis {
  margin-top: 6px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.sentence-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.sentence-item {
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text);
  background: #fafbfe;
  border-left: 3px solid var(--ds-primary);
  border-radius: 8px;
}

.material-item {
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
}

.prompt-box {
  margin: 12px 0;
  padding: 10px 12px;
  background: #fff;
  border: 1px solid #e6e9f0;
  border-radius: 10px;
}

.prompt-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
}

.prompt-text {
  font-family: monospace;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
  word-break: break-word;
}

.outline-reference {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed #e3e8f5;
}

.outline-ref-item {
  display: flex;
  gap: 10px;
  padding: 6px 0;
  font-size: 12px;
  color: var(--ds-text-secondary);
  border-bottom: 1px solid #f2f4f9;
}

.outline-ref-item:last-child {
  border-bottom: none;
}

.theme-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.theme-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--ds-text-secondary);
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 20px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.theme-item.active {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
  color: var(--ds-text);
}

.theme-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
}

.heading-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.heading-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.heading-item.active {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.heading-badge {
  width: 26px;
  height: 26px;
  border-radius: 6px;
  background: var(--ds-primary-soft, #eef6ff);
  color: var(--ds-primary);
  font-size: 13px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.heading-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.heading-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text);
}

.heading-hint {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.review-block {
  padding: 14px;
  background: #fafbfe;
  border: 1px solid #eef1f8;
  border-radius: 14px;
}

.review-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.review-empty {
  padding: 12px 0 2px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-tertiary);
}

.review-score {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 10px 0;
  flex-wrap: wrap;
}

.review-score-value {
  font-size: 30px;
  font-weight: 800;
  color: var(--ds-primary);
}

.review-score-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.review-summary {
  flex: 1;
  min-width: 180px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
}

.review-issues {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 10px;
}

.review-issue {
  padding: 10px 12px;
  background: #fff;
  border: 1px solid #f0e4e4;
  border-radius: 10px;
}

.review-issue-type {
  font-size: 11px;
  font-weight: 600;
  color: #b23a48;
}

.review-issue-quote {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text);
}

.review-issue-tip {
  margin-top: 4px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.review-suggestions {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
  font-size: 11px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
}

.publish-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.publish-hint {
  margin-top: 10px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.checklist-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.checklist {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 22px;
}

.checklist-item {
  display: flex;
  gap: 8px;
}

.check-icon {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  font-size: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.check-icon.ok {
  color: #3f8f4f;
  background: #eef8f0;
}

.check-icon.fail {
  color: #d9534f;
  background: #fdeeee;
}

.check-name {
  font-size: 12px;
  color: var(--ds-text);
}

.check-tip {
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.5;
  color: var(--ds-text-tertiary);
}

.publish-section {
  margin-bottom: 22px;
  padding-top: 18px;
  border-top: 1px solid var(--ds-border);
}

.publish-preview {
  padding: 14px;
  background: #fafbfe;
  border: 1px solid #eef1f8;
  border-radius: 12px;
}

.publish-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
  word-break: break-word;
}

.publish-body {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  max-height: 180px;
  overflow-y: auto;
}

.cover-section {
  padding-top: 18px;
  border-top: 1px solid var(--ds-border);
}

.cover-options {
  margin-bottom: 10px;
}

.cover-kv {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 8px;
  font-size: 12px;
}

.cover-image-result {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cover-image-wrap {
  display: flex;
  align-items: center;
  gap: 12px;
}

.cover-image-item {
  width: 200px;
  height: 112px;
  border: 1px solid #e6e9f0;
  border-radius: 10px;
  overflow: hidden;
}

.cover-image-hint {
  margin-top: 8px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.cover-prompt-preview {
  margin-top: 12px;
  padding: 10px 12px;
  font-family: monospace;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
  background: #fafbfe;
  border: 1px dashed #dce3f3;
  border-radius: 10px;
  word-break: break-word;
}

.step-nav {
  display: flex;
  justify-content: center;
  gap: 12px;
  margin-top: 24px;
}

.project-drawer {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.project-new {
  width: 100%;
}

.project-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 120px;
}

.project-empty {
  padding: 24px 12px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-tertiary);
  text-align: center;
  background: #fafbfe;
  border: 1px dashed #dce3f3;
  border-radius: 12px;
}

.project-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  transition: var(--ds-transition);
}

.project-item:hover,
.project-item.active {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.project-main {
  display: flex;
  align-items: center;
  gap: 12px;
  flex: 1;
  min-width: 0;
  cursor: pointer;
}

.project-cover {
  width: 56px;
  height: 56px;
  border-radius: 10px;
  overflow: hidden;
  background: #f2f5ff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  flex-shrink: 0;
}

.project-cover :deep(.el-image) {
  width: 100%;
  height: 100%;
}

.project-info {
  flex: 1;
  min-width: 0;
}

.project-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  flex-wrap: wrap;
}

@media (max-width: 1100px) {
  .studio-page {
    padding: 24px 32px 64px;
  }

  .two-col {
    grid-template-columns: 1fr;
  }

  .col-result {
    display: flex;
    justify-content: center;
  }
}

@media (max-width: 640px) {
  .studio-page {
    padding: 20px 16px 56px;
  }

  .studio-header {
    flex-direction: column;
  }

  .studio-head-actions {
    justify-content: flex-start;
  }

  .form-row,
  .brief-grid {
    grid-template-columns: 1fr;
  }
}
</style>
