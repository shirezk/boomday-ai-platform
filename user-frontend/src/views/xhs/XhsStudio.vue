<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  planXhsTopic,
  planXhsCover,
  generatePinnedComment,
  createXhsProject,
  listXhsProjects,
  getXhsProject,
  updateXhsProject,
  deleteXhsProject
} from '../../api/xhs'
import { generate, getLlmModels, getImageModels, getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { parseXhsContent, splitTags, buildPublishChecklist } from '../../utils/xhsContent'
import { downloadUrl, safeFileName } from '../../utils/download'
import PointsEstimate from '../../components/PointsEstimate.vue'
import XhsNotePreview from '../../components/XhsNotePreview.vue'
import XhsReviewPanel from '../../components/XhsReviewPanel.vue'

const router = useRouter()
const route = useRoute()

const SCENES = [
  '美食探店',
  '美妆护肤',
  '穿搭时尚',
  '知识科普',
  '生活分享',
  '旅行出行',
  '情绪共鸣',
  '母婴亲子',
  '职场学习',
  '影视娱乐',
  '游戏',
  '健身运动'
]

const COVER_STYLES = ['浅色便签风', '实拍原图直出', '人物出镜', '前后对比', '截图卡', '清单九宫格']

const IMAGE_ASPECTS = [
  { label: '3:4 竖版', value: '3:4' },
  { label: '1:1 方图', value: '1:1' },
  { label: '16:9 横版', value: '16:9' }
]

const initialProjectId = Number(route.query.projectId)
const projectId = ref(Number.isFinite(initialProjectId) && initialProjectId > 0 ? initialProjectId : null)
const projectStatus = ref('DRAFT')
const projectSaving = ref(false)
// 自动保存失败时在页面标记，避免“看起来已保存”的假成功
const projectSaveFailed = ref(false)
const projectsVisible = ref(false)
const projectsLoading = ref(false)
const recentProjects = ref([])

const activeStep = ref(0)
const form = reactive({
  brand: '',
  topic: '',
  targetUser: '',
  scene: '美妆护肤',
  keyword: '',
  title: '',
  body: '',
  tagsText: '',
  llmModel: ''
})

useTemplatePrefill(form, { fallbackField: 'topic' })

const points = ref(0)
const llmModels = ref([])
const topicPlan = ref(null)
const coverPlan = ref(null)
const pinned = ref(null)
const generatedMeta = ref(null)

const topicLoading = ref(false)
const writing = ref(false)
const coverLoading = ref(false)
const pinnedLoading = ref(false)
const coverStyle = ref(COVER_STYLES[0])

// 封面生图
const coverGenerating = ref(false)
const coverImages = ref([])
const imageModels = ref([])
const imageModel = ref('image-01')
const coverAspect = ref('3:4')

const featureCosts = reactive({
  topic_plan: 0,
  cover_plan: 0,
  review: 0,
  pinned: 0,
  generate: 0,
  image: 0
})
const featureEnabled = reactive({
  topic_plan: true,
  cover_plan: true,
  review: true,
  pinned: true,
  generate: true,
  image: true
})

const DRAFT_KEY = 'xhs_studio_draft_v1'

const saveDraft = () => {
  try {
    sessionStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({
        form: { ...form },
        projectId: projectId.value,
        projectStatus: projectStatus.value,
        activeStep: activeStep.value,
        topicPlan: topicPlan.value,
        coverPlan: coverPlan.value,
        pinned: pinned.value,
        generatedMeta: generatedMeta.value,
        coverImages: coverImages.value,
        coverStyle: coverStyle.value,
        coverAspect: coverAspect.value,
        imageModel: imageModel.value
      })
    )
  } catch (e) {}
}

const restoreDraft = () => {
  // 从模板跳转视为新建笔记，模板预填优先
  if (route.query.template) return
  try {
    const raw = sessionStorage.getItem(DRAFT_KEY)
    if (!raw) return
    const draft = JSON.parse(raw)
    if (draft.form && typeof draft.form === 'object') Object.assign(form, draft.form)
    // 记住上次编辑的项目，避免从菜单返回后保存时重复创建项目
    if (!projectId.value && draft.projectId) {
      const id = Number(draft.projectId)
      if (Number.isFinite(id) && id > 0) projectId.value = id
    }
    if (draft.projectStatus) projectStatus.value = draft.projectStatus
    if (Number.isInteger(draft.activeStep)) {
      activeStep.value = Math.min(Math.max(draft.activeStep, 0), 4)
    }
    if (draft.topicPlan) topicPlan.value = draft.topicPlan
    if (draft.coverPlan) coverPlan.value = draft.coverPlan
    if (draft.pinned) pinned.value = draft.pinned
    if (draft.generatedMeta) generatedMeta.value = draft.generatedMeta
    if (Array.isArray(draft.coverImages)) coverImages.value = draft.coverImages
    if (draft.coverStyle) coverStyle.value = draft.coverStyle
    if (draft.coverAspect) coverAspect.value = draft.coverAspect
    if (draft.imageModel) imageModel.value = draft.imageModel
  } catch (e) {}
}

// 打开已有项目时不恢复本地暂存，避免旧草稿覆盖项目内容
if (!projectId.value) {
  restoreDraft()
}

watch(
  [
    form,
    activeStep,
    topicPlan,
    coverPlan,
    pinned,
    generatedMeta,
    coverImages,
    coverStyle,
    coverAspect,
    imageModel
  ],
  saveDraft,
  { deep: true }
)

/* ---------- 笔记项目：保存 / 打开 / 新建 ---------- */
const formatProjectTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')

const buildProjectPayload = (extra = {}) => ({
  title: form.title || '',
  brand: form.brand || '',
  topic: form.topic || '',
  targetUser: form.targetUser || '',
  scene: form.scene || '',
  keyword: form.keyword || '',
  body: form.body || '',
  tagsText: form.tagsText || '',
  llmModel: form.llmModel || '',
  activeStep: activeStep.value,
  status: projectStatus.value,
  topicPlan: topicPlan.value,
  coverPlan: coverPlan.value,
  pinned: pinned.value,
  coverImages: coverImages.value,
  coverStyle: coverStyle.value,
  coverAspect: coverAspect.value,
  imageModel: imageModel.value,
  ...extra
})

const applyProject = (data) => {
  if (!data) return
  projectId.value = Number(data.id)
  projectStatus.value = data.status || 'DRAFT'
  form.brand = data.brand || ''
  form.topic = data.topic || ''
  form.targetUser = data.targetUser || ''
  form.scene = data.scene || '美妆护肤'
  form.keyword = data.keyword || ''
  form.title = data.title || ''
  form.body = data.body || ''
  form.tagsText = data.tagsText || ''
  if (data.llmModel) form.llmModel = data.llmModel
  topicPlan.value = data.topicPlan || null
  coverPlan.value = data.coverPlan || null
  pinned.value = data.pinned || null
  coverImages.value = Array.isArray(data.coverImages) ? data.coverImages : []
  coverStyle.value = data.coverStyle || COVER_STYLES[0]
  coverAspect.value = data.coverAspect || '3:4'
  if (data.imageModel) imageModel.value = data.imageModel
  generatedMeta.value = null
  const step = Number(data.activeStep)
  activeStep.value = Number.isFinite(step) ? Math.min(Math.max(step, 0), 4) : 0
}

const loadProjects = async () => {
  projectsLoading.value = true
  try {
    const list = await listXhsProjects()
    recentProjects.value = Array.isArray(list) ? list : []
  } catch (e) {
    recentProjects.value = []
  } finally {
    projectsLoading.value = false
  }
}

const loadProject = async (id) => {
  try {
    const data = await getXhsProject(id)
    applyProject(data)
    if (String(route.query.projectId || '') !== String(data.id)) {
      router.replace({ query: { ...route.query, projectId: String(data.id) } })
    }
    return true
  } catch (e) {
    // 项目已被删除时解除绑定，保留本地内容，后续保存会重新创建项目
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
    topicPlan.value ||
    coverPlan.value ||
    pinned.value ||
    coverImages.value.length
  )

const persistProject = async (extra = {}) => {
  // 空白页面不创建项目，避免产生无意义的「未命名笔记」
  if (!projectId.value && !hasProjectContent()) return null
  if (projectSaving.value) return projectId.value
  projectSaving.value = true
  const isNew = !projectId.value
  try {
    const payload = buildProjectPayload(extra)
    const data = isNew
      ? await createXhsProject(payload)
      : await updateXhsProject(projectId.value, payload)
    projectId.value = Number(data.id)
    projectStatus.value = data.status || projectStatus.value
    if (isNew) {
      router.replace({ query: { ...route.query, projectId: String(data.id) } })
      ElMessage.success('已保存到「我的笔记项目」')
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
  if (id) ElMessage.success('项目已保存')
}

const resetNoteState = () => {
  form.brand = ''
  form.topic = ''
  form.targetUser = ''
  form.scene = '美妆护肤'
  form.keyword = ''
  form.title = ''
  form.body = ''
  form.tagsText = ''
  form.llmModel = llmModels.value[0]?.code || ''
  topicPlan.value = null
  coverPlan.value = null
  pinned.value = null
  generatedMeta.value = null
  coverImages.value = []
  coverStyle.value = COVER_STYLES[0]
  coverAspect.value = '3:4'
}

const startNewNote = async (silent = false) => {
  if (!silent && (form.title.trim() || form.body.trim() || topicPlan.value)) {
    try {
      await ElMessageBox.confirm(
        '当前页面内容将被清空，已保存的项目可在「我的项目」中重新打开。',
        '新建笔记',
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
  resetNoteState()
  activeStep.value = 0
  router.replace({ query: {} })
  if (!silent) {
    ElMessage.success('已新建空白笔记')
    loadProjects()
  }
  return true
}

const handleNewNote = async () => {
  const ok = await startNewNote()
  if (ok) projectsVisible.value = false
}

const openProject = async (item) => {
  if (!item || item.id == null) return
  const ok = await loadProject(item.id)
  if (ok) {
    projectsVisible.value = false
    ElMessage.success('已打开项目，可继续编辑')
  }
}

const handleDeleteProject = async (item) => {
  if (!item || item.id == null) return
  try {
    await ElMessageBox.confirm(
      `确定删除「${item.title || item.topic || '未命名笔记'}」吗？`,
      '删除项目',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteXhsProject(item.id)
    ElMessage.success('项目已删除')
    if (String(projectId.value) === String(item.id)) {
      await startNewNote(true)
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
  const id = await persistProject({ status: 'COMPLETED', activeStep: 4 })
  if (id) ElMessage.success('已完成并保存到「我的笔记项目」')
  await startNewNote(true)
}

watch(
  () => route.query.projectId,
  (val) => {
    if (val && String(val) !== String(projectId.value)) {
      loadProject(Number(val))
    }
  }
)

const tagList = computed(() => splitTags(form.tagsText))
const wordCount = computed(() => (form.body || '').length)
const noteImages = computed(() =>
  coverImages.value.length ? coverImages.value : generatedMeta.value?.imageUrls || []
)

const briefFields = computed(() => {
  const brief = topicPlan.value?.brief || {}
  return [
    { label: '核心问题', value: brief.coreQuestion },
    { label: '目标读者', value: brief.targetAudience },
    { label: '主关键词', value: brief.mainKeyword },
    { label: '辅助关键词', value: (brief.auxKeywords || []).join('、') },
    { label: '硬信息点', value: (brief.hardInfoPoints || []).join('；') },
    { label: '情绪转折', value: brief.emotionTurn },
    { label: '素材需求', value: (brief.materialNeeds || []).join('、') },
    { label: '差异化', value: brief.differentiation }
  ].filter((item) => item.value)
})

const topics = computed(() => topicPlan.value?.topics || [])
const matrix = computed(() => topicPlan.value?.matrix || [])

const checklist = computed(() =>
  buildPublishChecklist({
    title: form.title,
    body: form.body,
    tags: tagList.value,
    keyword: form.keyword,
    pinnedComment: pinned.value?.comment || ''
  })
)
const checklistPassed = computed(() => checklist.value.filter((item) => item.passed).length)

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {
    points.value = 0
  }
}

const loadCosts = async () => {
  const map = {
    topic_plan: 'xhs_topic_plan',
    cover_plan: 'xhs_cover_plan',
    review: 'xhs_review',
    pinned: 'xhs_pinned_comment',
    generate: 'marketing:generate',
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

const handleTopicPlan = async () => {
  if (!form.brand.trim() || !form.topic.trim()) {
    ElMessage.warning('请先填写品牌和产品/主题')
    return
  }
  if (!featureEnabled.topic_plan) {
    ElMessage.warning('选题简报暂未开放')
    return
  }
  topicLoading.value = true
  try {
    topicPlan.value = await planXhsTopic({
      brand: form.brand,
      product: form.topic,
      targetUser: form.targetUser,
      scene: form.scene,
      keyword: form.keyword
    })
    const first = topicPlan.value?.topics?.[0]
    if (first?.title && !form.title) {
      form.title = first.title
    }
    ElMessage.success('选题简报已生成')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    topicLoading.value = false
  }
}

const useTopic = (topic) => {
  if (!topic) return
  form.title = topic.title || form.title
  activeStep.value = 1
  persistProject()
  ElMessage.success('已带入标题，继续生成正文')
}

const handleWrite = async () => {
  if (!form.brand.trim()) {
    ElMessage.warning('请先填写品牌')
    return
  }
  if (!form.topic.trim() && !form.title.trim()) {
    ElMessage.warning('请先填写产品/主题或标题')
    return
  }
  if (!form.llmModel) {
    ElMessage.warning('请选择大模型')
    return
  }
  if (!featureEnabled.generate) {
    ElMessage.warning('内容生成暂未开放')
    return
  }
  writing.value = true
  try {
    const brief = topicPlan.value?.brief
    const userPrompt = [
      '请只输出 1 篇完整的小红书笔记，不要输出 3 篇。',
      form.title ? `标题方向：${form.title}` : '',
      `内容场景：${form.scene}`,
      form.keyword ? `核心搜索词：${form.keyword}` : '',
      brief ? `选题简报：${JSON.stringify(brief)}` : '',
      '要求：标题不超过 20 字；前 40 字给具体场景/人物/数字；正文口语化；结尾用开放讨论式提问；标签 6-10 个并包含 #AI辅助创作。'
    ]
      .filter(Boolean)
      .join('\n')

    const data = await generate({
      brand: form.brand,
      platform: '小红书',
      hotTopic: form.topic,
      userPrompt,
      llmModel: form.llmModel,
      enableBrandSearch: true
    })
    const parsed = parseXhsContent(data?.content || '')
    if (parsed.title) form.title = parsed.title
    form.body = parsed.body || data?.content || ''
    const tags = (data?.tags && data.tags.length ? data.tags : parsed.tags).map((t) =>
      String(t).replace(/^#/, '')
    )
    form.tagsText = tags.join(',')
    generatedMeta.value = data
    ElMessage.success('正文已生成')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    writing.value = false
  }
}

const handleCoverPlan = async () => {
  if (!form.title.trim() && !form.body.trim()) {
    ElMessage.warning('请先完成标题或正文')
    return
  }
  if (!featureEnabled.cover_plan) {
    ElMessage.warning('封面策划暂未开放')
    return
  }
  coverLoading.value = true
  try {
    coverPlan.value = await planXhsCover({
      title: form.title,
      body: form.body,
      scene: form.scene,
      style: coverStyle.value
    })
    coverImages.value = []
    ElMessage.success('封面方案已生成')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    coverLoading.value = false
  }
}

const copyText = (text) => {
  if (!text) return
  navigator.clipboard
    .writeText(String(text))
    .then(() => ElMessage.success('已复制'))
    .catch(() => ElMessage.error('复制失败'))
}

/* ---------- 发布：复制内容 + 手动发布 / 多平台发布 ---------- */
const XHS_CREATOR_URL = 'https://creator.xiaohongshu.com/publish/publish'
const XHS_PUBLISH_PREFILL_KEY = 'xhs_publish_prefill_v1'
// 质检命中红线后禁止进入发布步骤，需修改后重新质检
const reviewBlocked = ref(false)
const onReviewResult = (result) => {
  // 质检失败时保持原有拦截状态，避免误放行
  if (!result) return
  reviewBlocked.value = !!result.blocked
}

const tagLine = computed(() => tagList.value.map((t) => `#${t}`).join(' '))
const fullNoteText = computed(() => {
  const parts = []
  if (form.title.trim()) parts.push(`# ${form.title.trim()}`)
  if (form.body.trim()) parts.push(form.body.trim())
  if (tagLine.value) parts.push(tagLine.value)
  return parts.join('\n\n')
})
const hasNoteContent = computed(() => !!(form.title.trim() || form.body.trim()))

const copyFullNote = async () => {
  if (!hasNoteContent.value) {
    ElMessage.warning('请先完成标题和正文')
    return false
  }
  try {
    await navigator.clipboard.writeText(fullNoteText.value)
    ElMessage.success('完整笔记已复制，可直接粘贴到小红书')
    return true
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择正文复制')
    }
    return false
  }
}

const openXhsCreator = () => {
  window.open(XHS_CREATOR_URL, '_blank', 'noopener')
}

const publishToXhs = async () => {
  if (!hasNoteContent.value) {
    ElMessage.warning('请先完成标题和正文')
    return
  }
  if (reviewBlocked.value) {
    ElMessage.warning('质检命中平台红线，请修改并通过质检后再发布')
    return
  }
  // 先打开窗口，避免异步复制后触发浏览器弹窗拦截
  openXhsCreator()
  await copyFullNote()
}

// 封面下载真正落盘，而不是新窗口打开
const downloadCoverImage = async (url, index = 0) => {
  if (!url) return
  const name = safeFileName(`${form.title || form.topic || '小红书封面'}-${index + 1}`)
  await downloadUrl(url, `${name}.png`)
}

// 把当前笔记交给内容生成页的多平台发布面板
const goMultiPlatformPublish = () => {
  if (!hasNoteContent.value) {
    ElMessage.warning('请先完成标题和正文')
    return
  }
  if (reviewBlocked.value) {
    ElMessage.warning('质检命中平台红线，请修改并通过质检后再发布')
    return
  }
  try {
    sessionStorage.setItem(
      XHS_PUBLISH_PREFILL_KEY,
      JSON.stringify({
        brand: form.brand,
        title: form.title,
        body: form.body,
        tags: tagList.value,
        mediaUrls: noteImages.value
      })
    )
  } catch (e) {}
  router.push({ path: '/generate', query: { from: 'xhs' } })
}

const handleCoverImage = async () => {
  const prompt = coverPlan.value?.imagePrompt
  if (!prompt) {
    ElMessage.warning('请先生成封面方案')
    return
  }
  if (!featureEnabled.image) {
    ElMessage.warning('AI 生图暂未开放')
    return
  }
  coverGenerating.value = true
  try {
    const data = await generate({
      brand: form.brand || '小红书封面',
      platform: 'AI图片生成',
      withImage: true,
      imagePrompt: prompt,
      imageParams: {
        model: imageModel.value,
        aspectRatio: coverAspect.value,
        n: 1
      }
    })
    const urls = Array.isArray(data?.imageUrls) ? data.imageUrls : []
    if (!urls.length) {
      ElMessage.warning('没有拿到封面图，请稍后重试')
      return
    }
    coverImages.value = urls
    ElMessage.success('封面图已生成，已设为笔记封面')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    coverGenerating.value = false
  }
}

const handlePinnedComment = async () => {
  if (!form.title.trim() && !form.body.trim()) {
    ElMessage.warning('请先完成标题或正文')
    return
  }
  if (!featureEnabled.pinned) {
    ElMessage.warning('置顶评论暂未开放')
    return
  }
  pinnedLoading.value = true
  try {
    pinned.value = await generatePinnedComment({
      title: form.title,
      body: form.body,
      scene: form.scene,
      city: ''
    })
    ElMessage.success('置顶评论已生成')
    fetchPoints()
    persistProject()
  } catch (e) {
    // 拦截器已提示
  } finally {
    pinnedLoading.value = false
  }
}

const applyNote = (payload) => {
  if (!payload) return
  if (payload.title) form.title = payload.title
  if (payload.body) form.body = payload.body
  if (payload.tags) form.tagsText = payload.tags.join(',')
  persistProject()
}

const nextStep = () => {
  if (activeStep.value === 1 && (!form.title.trim() || !form.body.trim())) {
    ElMessage.warning('请先完成标题和正文')
    return
  }
  if (activeStep.value === 3 && reviewBlocked.value) {
    ElMessage.warning('质检命中平台红线，请修改并通过质检后再发布')
    return
  }
  if (activeStep.value < 4) {
    activeStep.value += 1
    persistProject()
  }
}

const prevStep = () => {
  if (activeStep.value > 0) {
    activeStep.value -= 1
  }
}

onMounted(async () => {
  fetchPoints()
  loadCosts()
  loadModels()
  loadImageModels()
  loadProjects()
  // 带 projectId 进入时直接打开对应项目，否则沿用本地暂存继续写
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
          <h1 class="studio-title">小红书工作台</h1>
          <p class="studio-sub">选题 → 写作 → 封面 → 质检 → 发布，一条链路做完一篇可发布的笔记</p>
        </div>
        <div class="studio-head-actions">
          <el-tag v-if="projectId" size="small" :type="projectStatus === 'COMPLETED' ? 'success' : 'info'">
            {{ projectStatus === 'COMPLETED' ? '已完成' : '进行中' }}
          </el-tag>
          <el-tag v-if="projectSaveFailed" size="small" type="danger">未保存</el-tag>
          <el-button size="small" :loading="projectSaving" @click="saveProjectManually">保存</el-button>
          <el-button size="small" @click="openProjects">我的项目</el-button>
          <el-button size="small" @click="handleNewNote">新建笔记</el-button>
          <el-button text @click="router.push('/generate')">去内容生成 →</el-button>
        </div>
      </div>

      <el-card shadow="never" class="steps-card">
        <el-steps :active="activeStep" finish-status="success" align-center>
          <el-step title="选题" description="简报与矩阵" />
          <el-step title="写作" description="标题与正文" />
          <el-step title="封面" description="文案与生图" />
          <el-step title="质检" description="红线与评分" />
          <el-step title="发布" description="自查与置顶" />
        </el-steps>
      </el-card>

      <!-- 步骤 1：选题 -->
      <el-card v-show="activeStep === 0" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第一步：选题简报</span>
            <span class="card-hint">先确定写给谁、TA 在搜什么、看完能带走什么</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <el-form label-position="top">
              <el-form-item label="品牌">
                <el-input v-model="form.brand" placeholder="例如：花西子" clearable />
              </el-form-item>
              <el-form-item label="产品 / 主题">
                <el-input v-model="form.topic" placeholder="例如：秋冬通勤穿搭" clearable />
              </el-form-item>
              <el-form-item label="目标用户（可选）">
                <el-input v-model="form.targetUser" placeholder="例如：上海早八上班族" clearable />
              </el-form-item>
              <el-form-item label="内容场景">
                <el-select v-model="form.scene" style="width: 100%">
                  <el-option v-for="scene in SCENES" :key="scene" :label="scene" :value="scene" />
                </el-select>
              </el-form-item>
              <el-form-item label="核心搜索词（可选）">
                <el-input v-model="form.keyword" placeholder="例如：通勤穿搭" clearable />
              </el-form-item>
            </el-form>

            <PointsEstimate
              :balance="points"
              :cost="featureCosts.topic_plan"
              feature-label="选题简报"
              :enabled="featureEnabled.topic_plan"
            />

            <el-button
              type="primary"
              class="action-btn"
              :loading="topicLoading"
              :disabled="!featureEnabled.topic_plan"
              @click="handleTopicPlan"
            >
              {{ topicLoading ? '生成中…' : '生成选题简报' }}
            </el-button>
          </div>

          <div class="col-result">
            <template v-if="!topicPlan">
              <div class="empty-card">
                <div class="empty-icon">📋</div>
                <p>填写品牌与主题后，生成笔记简报、5 个选题方向和 10 天选题矩阵。</p>
              </div>
              <div v-if="recentProjects.length" class="recent-notes">
                <div class="recent-notes-head">
                  <span class="block-title">最近笔记</span>
                  <el-button size="small" text type="primary" @click="openProjects">查看全部</el-button>
                </div>
                <div
                  v-for="item in recentProjects.slice(0, 3)"
                  :key="item.id"
                  class="recent-note-item"
                  @click="openProject(item)"
                >
                  <div class="recent-note-title">{{ item.title || item.topic || '未命名笔记' }}</div>
                  <div class="recent-note-meta">
                    <el-tag size="small" :type="item.status === 'COMPLETED' ? 'success' : 'info'">
                      {{ item.status === 'COMPLETED' ? '已完成' : '进行中' }}
                    </el-tag>
                    <span>第 {{ (item.activeStep || 0) + 1 }} 步</span>
                    <span>{{ formatProjectTime(item.updateTime) }}</span>
                  </div>
                </div>
              </div>
            </template>
            <template v-else>
              <div class="result-block">
                <div class="block-title">笔记简报</div>
                <div class="brief-grid">
                  <div v-for="field in briefFields" :key="field.label" class="brief-item">
                    <span class="brief-label">{{ field.label }}</span>
                    <span class="brief-value">{{ field.value }}</span>
                  </div>
                </div>
              </div>

              <div class="result-block">
                <div class="block-title">选题方向</div>
                <div class="topic-list">
                  <div v-for="(topic, i) in topics" :key="i" class="topic-card">
                    <div class="topic-top">
                      <span class="topic-index">{{ String(i + 1).padStart(2, '0') }}</span>
                      <el-tag size="small" effect="plain">{{ topic.format }}</el-tag>
                    </div>
                    <div class="topic-title">{{ topic.title }}</div>
                    <div class="topic-angle">{{ topic.angle }}</div>
                    <div v-if="topic.why" class="topic-why">{{ topic.why }}</div>
                    <el-button size="small" text type="primary" @click="useTopic(topic)">
                      用这个选题 →
                    </el-button>
                  </div>
                </div>
              </div>

              <div v-if="matrix.length" class="result-block">
                <div class="block-title">10 天选题矩阵</div>
                <div class="matrix-list">
                  <div v-for="(row, i) in matrix" :key="i" class="matrix-row">
                    <span class="matrix-day">{{ row.day }}</span>
                    <span class="matrix-type">{{ row.type }}</span>
                    <span class="matrix-topic">{{ row.topic }}</span>
                  </div>
                </div>
              </div>
            </template>
          </div>
        </div>
      </el-card>

      <!-- 步骤 2：写作 -->
      <el-card v-show="activeStep === 1" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第二步：标题与正文</span>
            <span class="card-hint">标题 ≤20 字，前 40 字给具体场景</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <el-form label-position="top">
              <el-form-item label="品牌">
                <el-input v-model="form.brand" placeholder="例如：花西子" clearable />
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
              <el-form-item label="标题">
                <el-input
                  v-model="form.title"
                  maxlength="20"
                  show-word-limit
                  placeholder="例如：早八人5分钟通勤妆，终于不卡粉了"
                />
              </el-form-item>
              <el-form-item label="正文">
                <el-input
                  v-model="form.body"
                  type="textarea"
                  :rows="12"
                  placeholder="可以点击下方 AI 生成，也可以直接粘贴自己的初稿"
                />
                <div class="field-meta">正文 {{ wordCount }} 字，建议 550-650 字</div>
              </el-form-item>
              <el-form-item label="标签（逗号分隔）">
                <el-input v-model="form.tagsText" placeholder="通勤妆,早八妆,底妆,美妆,打工人,AI辅助创作" />
              </el-form-item>
            </el-form>

            <PointsEstimate
              :balance="points"
              :cost="featureCosts.generate"
              feature-label="正文生成"
              :enabled="featureEnabled.generate"
            />

            <el-button
              type="primary"
              class="action-btn"
              :loading="writing"
              :disabled="!featureEnabled.generate"
              @click="handleWrite"
            >
              {{ writing ? '生成中…' : 'AI 生成正文' }}
            </el-button>
          </div>

          <div class="col-result">
            <XhsNotePreview
              :title="form.title"
              :body="form.body"
              :tags="tagList"
              :images="noteImages"
              author="我的小红书账号"
            />
          </div>
        </div>
      </el-card>

      <!-- 步骤 3：封面 -->
      <el-card v-show="activeStep === 2" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第三步：封面策划</span>
            <span class="card-hint">封面决定停不停下滑，优先浅色便签或实拍感</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <el-form label-position="top">
              <el-form-item label="封面风格偏好">
                <el-select v-model="coverStyle" style="width: 100%">
                  <el-option v-for="style in COVER_STYLES" :key="style" :label="style" :value="style" />
                </el-select>
              </el-form-item>
            </el-form>

            <PointsEstimate
              :balance="points"
              :cost="featureCosts.cover_plan"
              feature-label="封面策划"
              :enabled="featureEnabled.cover_plan"
            />

            <el-button
              type="primary"
              class="action-btn"
              :loading="coverLoading"
              :disabled="!featureEnabled.cover_plan"
              @click="handleCoverPlan"
            >
              {{ coverLoading ? '生成中…' : '生成封面方案' }}
            </el-button>

            <div v-if="coverPlan" class="cover-result">
              <div class="block-title">封面方案</div>
              <div class="cover-kv">
                <span class="brief-label">封面类型</span>
                <el-tag size="small" effect="plain">{{ coverPlan.coverType }}</el-tag>
              </div>
              <div class="cover-main-text">{{ coverPlan.mainText }}</div>
              <div class="cover-sub-text">{{ coverPlan.subText }}</div>
              <div class="cover-kv">
                <span class="brief-label">构图</span>
                <span class="brief-value">{{ coverPlan.composition }}</span>
              </div>
              <div class="cover-kv">
                <span class="brief-label">配色</span>
                <span class="brief-value">{{ coverPlan.colors }}</span>
              </div>
              <div class="prompt-box">
                <div class="prompt-head">
                  <span>生图 Prompt</span>
                  <el-button size="small" text @click="copyText(coverPlan.imagePrompt)">复制</el-button>
                </div>
                <div class="prompt-text">{{ coverPlan.imagePrompt }}</div>
              </div>
              <div v-if="coverPlan.tips?.length" class="tips-list">
                <div v-for="(tip, i) in coverPlan.tips" :key="i">• {{ tip }}</div>
              </div>

              <div class="cover-gen">
                <div class="cover-gen-head">
                  <span class="block-title">AI 生成封面图</span>
                  <span class="cover-gen-hint">无需跳转，直接在当前工作台完成</span>
                </div>
                <div class="cover-gen-options">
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
                  <div class="cover-kv">
                    <span class="brief-label">图片比例</span>
                    <el-select v-model="coverAspect" size="small" style="width: 120px">
                      <el-option
                        v-for="a in IMAGE_ASPECTS"
                        :key="a.value"
                        :label="a.label"
                        :value="a.value"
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
                  :disabled="!featureEnabled.image"
                  @click="handleCoverImage"
                >
                  {{ coverGenerating ? '生成中…' : '生成封面图' }}
                </el-button>

                <div v-if="coverImages.length" class="cover-image-result">
                  <div class="cover-image-grid">
                    <el-image
                      v-for="(url, i) in coverImages"
                      :key="i"
                      :src="url"
                      :preview-src-list="coverImages"
                      fit="cover"
                      class="cover-image-item"
                    />
                  </div>
                  <div class="cover-image-hint">已自动设为笔记封面，可在右侧预览效果</div>
                </div>
              </div>
            </div>
          </div>

          <div class="col-result">
            <XhsNotePreview
              :title="form.title"
              :body="form.body"
              :tags="tagList"
              :images="noteImages"
              author="我的小红书账号"
            />
          </div>
        </div>
      </el-card>

      <!-- 步骤 4：质检 -->
      <el-card v-show="activeStep === 3" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第四步：发布前质检</span>
            <span class="card-hint">命中红线会直接拦截，修改后再进入发布</span>
          </div>
        </template>

        <div class="two-col">
          <div class="col-form">
            <PointsEstimate
              :balance="points"
              :cost="featureCosts.review"
              feature-label="发布前质检"
              :enabled="featureEnabled.review"
            />
            <XhsReviewPanel
              :title="form.title"
              :body="form.body"
              :tags="tagList"
              :scene="form.scene"
              :keyword="form.keyword"
              :auto="false"
              :show-cost="false"
              @apply="applyNote"
              @result="onReviewResult"
            />
          </div>
          <div class="col-result">
            <XhsNotePreview
              :title="form.title"
              :body="form.body"
              :tags="tagList"
              :images="noteImages"
              author="我的小红书账号"
            />
          </div>
        </div>
      </el-card>

      <!-- 步骤 5：发布 -->
      <el-card v-show="activeStep === 4" shadow="never" class="step-card">
        <template #header>
          <div class="card-head">
            <span class="card-title">第五步：发布与冷启动</span>
            <span class="card-hint">10 项自查 + 置顶评论，发布后 30 分钟完成冷启动</span>
          </div>
        </template>

        <el-alert
          v-if="reviewBlocked"
          type="error"
          show-icon
          :closable="false"
          title="质检命中平台红线，发布已禁用"
          description="请返回第四步修改标题或正文，并重新质检通过后再发布。"
          style="margin-bottom: 14px"
        />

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
                <el-tag v-if="noteImages.length" size="small" effect="plain">
                  封面 {{ noteImages.length }} 张
                </el-tag>
              </div>
              <div class="publish-preview">
                <div class="publish-note-title">{{ form.title || '未填写标题' }}</div>
                <div class="publish-note-body">{{ form.body || '未填写正文' }}</div>
                <div v-if="tagList.length" class="publish-tags">
                  <el-tag v-for="t in tagList" :key="t" size="small" effect="plain">#{{ t }}</el-tag>
                </div>
              </div>
              <div v-if="noteImages.length" class="publish-covers">
                <div v-for="(url, i) in noteImages" :key="i" class="publish-cover-item">
                  <el-image
                    :src="url"
                    fit="cover"
                    :preview-src-list="noteImages"
                    class="publish-cover-img"
                  />
                  <el-button size="small" text type="primary" @click="downloadCoverImage(url, i)">
                    下载封面
                  </el-button>
                </div>
              </div>
              <div class="publish-actions">
                <el-button size="small" @click="copyText(form.title)">复制标题</el-button>
                <el-button size="small" @click="copyText(form.body)">复制正文</el-button>
                <el-button size="small" :disabled="!tagList.length" @click="copyText(tagLine)">
                  复制标签
                </el-button>
                <el-button size="small" type="primary" @click="copyFullNote">
                  复制完整笔记
                </el-button>
              </div>
              <div class="publish-actions">
                <el-button type="danger" plain @click="publishToXhs">复制并去小红书发布</el-button>
                <el-button plain @click="goMultiPlatformPublish">去多平台发布</el-button>
              </div>
              <div class="publish-hint">
                小红书网页版不支持自动发布：会先复制标题、正文和标签，打开创作中心粘贴即可；封面图可先下载上传。
              </div>
            </div>

            <div class="pinned-section">
              <div class="checklist-head">
                <span class="block-title">置顶评论</span>
                <el-button size="small" text type="primary" @click="handlePinnedComment">
                  {{ pinned ? '重新生成' : '生成置顶评论' }}
                </el-button>
              </div>
              <PointsEstimate
                :balance="points"
                :cost="featureCosts.pinned"
                feature-label="置顶评论"
                :enabled="featureEnabled.pinned"
              />
              <div v-if="pinnedLoading" class="pinned-loading">正在生成置顶评论…</div>
              <div v-else-if="pinned" class="pinned-card">
                <div class="pinned-comment">{{ pinned.comment }}</div>
                <div class="pinned-actions">
                  <el-button size="small" plain @click="copyText(pinned.comment)">复制评论</el-button>
                </div>
                <div v-if="pinned.tips?.length" class="tips-list">
                  <div v-for="(tip, i) in pinned.tips" :key="i">• {{ tip }}</div>
                </div>
              </div>
              <div v-else class="pinned-empty">发布后立即发一条 30 字以上置顶评论，补充正文没说的信息。</div>
            </div>
          </div>

          <div class="col-result">
            <XhsNotePreview
              :title="form.title"
              :body="form.body"
              :tags="tagList"
              :images="noteImages"
              author="我的小红书账号"
            />
          </div>
        </div>
      </el-card>

      <div class="step-nav">
        <el-button :disabled="activeStep === 0" @click="prevStep">上一步</el-button>
        <el-button v-if="activeStep < 4" type="primary" @click="nextStep">下一步</el-button>
        <template v-else>
          <el-button @click="copyFullNote">复制完整笔记</el-button>
          <el-button type="primary" @click="goMultiPlatformPublish">去多平台发布</el-button>
          <el-button type="success" @click="publishToXhs">复制并去小红书发布</el-button>
          <el-button type="warning" plain @click="handleCompleteProject">完成并新建下一篇</el-button>
        </template>
      </div>
    </div>

    <el-drawer
      v-model="projectsVisible"
      class="resizable-drawer"
      title="我的笔记项目"
      size="min(440px, 94vw)"
      direction="rtl"
      resizable
    >
      <div class="project-drawer">
        <el-button type="primary" plain class="project-new" @click="handleNewNote">
          + 新建笔记
        </el-button>
        <div v-loading="projectsLoading" class="project-list">
          <div v-if="!projectsLoading && !recentProjects.length" class="project-empty">
            还没有笔记项目。生成任意一步内容后会自动保存，也可以在右上角手动保存。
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
                <div class="project-title">{{ item.title || item.topic || '未命名笔记' }}</div>
                <div class="project-meta">
                  <el-tag size="small" :type="item.status === 'COMPLETED' ? 'success' : 'info'">
                    {{ item.status === 'COMPLETED' ? '已完成' : '进行中' }}
                  </el-tag>
                  <span>第 {{ (item.activeStep || 0) + 1 }} 步</span>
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

/* ---------- 我的笔记项目抽屉 ---------- */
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

/* ---------- 第一步右侧：最近笔记 ---------- */
.recent-notes {
  margin-top: 16px;
  padding: 14px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
}

.recent-notes-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.recent-note-item {
  padding: 10px 12px;
  border: 1px solid #eef1f8;
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.recent-note-item + .recent-note-item {
  margin-top: 8px;
}

.recent-note-item:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow);
}

.recent-note-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recent-note-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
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
  grid-template-columns: minmax(0, 1.12fr) minmax(0, 0.88fr);
  gap: 28px;
  align-items: start;
}

.col-form,
.col-result {
  min-width: 0;
}

.action-btn {
  width: 100%;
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
  max-width: 360px;
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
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
}

.topic-angle {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
}

.topic-why {
  margin-top: 4px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.matrix-list {
  border: 1px solid #eef1f8;
  border-radius: 12px;
  overflow: hidden;
}

.matrix-row {
  display: grid;
  grid-template-columns: 64px 84px 1fr;
  gap: 10px;
  padding: 9px 12px;
  font-size: 12px;
  color: var(--ds-text-secondary);
  border-bottom: 1px solid #f2f4f9;
}

.matrix-row:last-child {
  border-bottom: none;
}

.matrix-day {
  color: var(--ds-primary);
  font-weight: 600;
}

.matrix-type {
  color: var(--ds-text-tertiary);
}

.field-meta {
  width: 100%;
  margin-top: 4px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  text-align: right;
}

.cover-result {
  margin-top: 18px;
  padding: 16px;
  background: #f8faff;
  border: 1px solid #eef1f8;
  border-radius: 14px;
}

.cover-kv {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  margin-bottom: 8px;
  font-size: 12px;
}

.cover-main-text {
  margin: 10px 0 4px;
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
}

.cover-sub-text {
  margin-bottom: 12px;
  font-size: 13px;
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

.tips-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 10px 0;
  font-size: 11px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

.cover-gen {
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px dashed #e3e8f5;
}

.cover-gen-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.cover-gen-hint {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.cover-gen-options {
  margin-bottom: 10px;
}

.cover-image-result {
  margin-top: 14px;
}

.cover-image-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.cover-image-item {
  width: 132px;
  height: 132px;
  border: 1px solid #e6e9f0;
  border-radius: 10px;
  overflow: hidden;
  cursor: zoom-in;
}

.cover-image-hint {
  margin-top: 8px;
  font-size: 11px;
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

.publish-note-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
  word-break: break-word;
}

.publish-note-body {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  max-height: 160px;
  overflow-y: auto;
}

.publish-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.publish-covers {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 12px;
}

.publish-cover-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.publish-cover-img {
  width: 88px;
  height: 88px;
  border: 1px solid #e6e9f0;
  border-radius: 10px;
  overflow: hidden;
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

.pinned-section {
  padding-top: 18px;
  border-top: 1px solid var(--ds-border);
}

.pinned-loading,
.pinned-empty {
  padding: 14px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  background: #fafbfe;
  border: 1px dashed #dce3f3;
  border-radius: 10px;
}

.pinned-card {
  padding: 14px;
  background: #fff;
  border: 1px solid #eef1f8;
  border-radius: 12px;
}

.pinned-comment {
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text);
  white-space: pre-wrap;
}

.pinned-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}

.step-nav {
  display: flex;
  justify-content: center;
  gap: 12px;
  margin-top: 24px;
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

  .brief-grid {
    grid-template-columns: 1fr;
  }

  .matrix-row {
    grid-template-columns: 52px 72px 1fr;
  }
}
</style>
