// 任务历史 / 最近使用回到原工具的映射与参数回填
// 目标页通过 useTemplatePrefill 读取 query 中的 prefill 或 sessionStorage 中的 task_prefill
import { encodePrefill } from './prefill'

// module 与工具页面的一一对应
const MODULE_ROUTE = {
  marketing: '/generate',
  workflow_agent: '/workflows/agent/runs',
  xhs: '/xhs/studio',
  wechat_article: '/wechat/studio',
  prd: '/product/prd',
  video_agent: '/video-agent',
  video_studio: '/video-agent',
  video_prompt: '/video-script',
  ecommerce: '/ecommerce-product-set',
  office: '/office/document',
  document: '/document/generator',
  code: '/code/generator',
  data: '/data/query',
  db_design: '/data/db-design',
  translate: '/translate/text',
  voice: '/voice/tts',
  audit: '/audit/text',
  canvas: '/canvas/animate',
  security: '/security/audit',
  chatbot: '/chatbot/chat',
  ad_agent: '/ad-agent',
  publish: '/generate'
}

// 需要按 taskType 细分页面时覆盖 module 默认路由
const TASK_TYPE_ROUTE = {
  video_agent_script: '/video-agent',
  video_agent_image: '/video-agent',
  video_agent_video: '/video-agent',
  ppt_generate: '/office/ppt',
  ppt_chart_suggest: '/office/ppt',
  ppt_diagram: '/office/ppt',
  meeting_transcribe: '/office/meeting',
  meeting_summary: '/office/meeting',
  meeting_todos: '/office/meeting',
  document_generate: '/document/generator',
  document_summarize: '/office/document',
  document_extract: '/office/document',
  document_rewrite: '/office/document',
  ad_creative_agent: '/ad-agent',
  prd_generate: '/product/prd',
  prd_user_stories: '/product/prd',
  code_generate: '/code/generator',
  code_explain: '/code/generator',
  code_optimize: '/code/generator',
  code_comment: '/code/generator',
  code_refactor: '/code/generator',
  code_review: '/code/reviewer',
  code_audit: '/security/audit',
  code_test: '/code/generator',
  text_translate: '/translate/text',
  document_translate: '/translate/document',
  tts: '/voice/tts',
  asr: '/voice/asr',
  asr_stream: '/voice/realtime',
  workflow_run: '/workflows/agent/runs',
  text_audit: '/audit/text',
  image_audit: '/audit/image',
  canvas_animate: '/canvas/animate',
  sql_optimize: '/data/sql-tool',
  sql_security_audit: '/data/sql-tool',
  natural_language_query: '/data/query',
  'db_design:generate': '/data/db-design',
  'db_design:optimize': '/data/sql-tool',
  'db_design:security_review': '/data/sql-tool',
  ecommerce_product_set: '/ecommerce-product-set',
  ecommerce_aplus_detail: '/ecommerce-aplus',
  ecommerce_wearing: '/ecommerce-wearing',
  ecommerce_hit_replica: '/ecommerce-hit-replica',
  ecommerce_detail_page: '/ecommerce-detail-page',
  ecommerce_change_bg: '/ecommerce-change-bg',
  ecommerce_white_bg: '/ecommerce-white-bg',
  ecommerce_multi_view: '/ecommerce-multi-view',
  ecommerce_image_main: '/ecommerce-product-set',
  ecommerce_image_white_bg: '/ecommerce-white-bg',
  ecommerce_image_scene: '/ecommerce-change-bg',
  ecommerce_image_detail: '/ecommerce-detail-page',
  ecommerce_image_selling_point: '/ecommerce-product-set',
  ecommerce_aplus_module: '/ecommerce-aplus',
  ecommerce_wearing_image: '/ecommerce-wearing',
  ecommerce_replica_image: '/ecommerce-hit-replica',
  ecommerce_detail_module: '/ecommerce-detail-page',
  ecommerce_change_bg_image: '/ecommerce-change-bg',
  ecommerce_white_bg_image: '/ecommerce-white-bg',
  ecommerce_multi_view_image: '/ecommerce-multi-view',
  multi_platform_publish: '/generate'
}

// 平台名称可反推工具页面（任务缺少 module 时的兜底）
const PLATFORM_ROUTE = {
  AI图片生成: '/ai-image',
  AI视频生成: '/ai-video',
  AI视频Agent: '/video-agent',
  AI短视频工作室: '/video-agent'
}

/**
 * 解析任务对应的工具路由，无法识别时返回空字符串
 */
export function resolveTaskToolRoute(task) {
  if (!task) return ''
  const key = `${task.module || ''}:${task.taskType || ''}`
  if (TASK_TYPE_ROUTE[key]) return TASK_TYPE_ROUTE[key]
  if (task.taskType && TASK_TYPE_ROUTE[task.taskType]) return TASK_TYPE_ROUTE[task.taskType]
  if (task.platform && PLATFORM_ROUTE[task.platform]) return PLATFORM_ROUTE[task.platform]
  if (task.module && MODULE_ROUTE[task.module]) return MODULE_ROUTE[task.module]
  return ''
}

/**
 * 提取回填参数，尽量兼容各工具页面已有的字段名
 * @param {object} task 任务对象
 * @param {string} path 目标工具路由，用于补充该页面专属字段
 */
export function buildTaskPrefill(task, path = '') {
  if (!task) return {}
  const params = {}
  const setIf = (key, value) => {
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      params[key] = String(value)
    }
  }
  setIf('platform', task.platform)
  setIf('brand', task.brand)
  setIf('hotTopic', task.hotTopic)
  // 电商父任务的 userPrompt 是整段请求 JSON（含 base64 图片），回填会污染输入框和 URL
  const prompt = task.userPrompt && String(task.userPrompt).trim().startsWith('{')
    ? ''
    : task.userPrompt
  const safePrompt = prompt && String(prompt).length <= 500 ? prompt : ''
  setIf('prompt', safePrompt)
  setIf('userPrompt', safePrompt)
  setIf('imagePrompt', safePrompt)
  setIf('topic', task.hotTopic || task.brand)
  setIf('taskType', task.taskType)

  // 目标页专属字段映射：不同页面读取的字段名不一致，跳转时一并带上
  const fallbackText = safePrompt || task.hotTopic || task.brand || ''
  if (path.startsWith('/ecommerce')) {
    // 电商页只认 sellingPoints / productName / targetPlatform
    setIf('sellingPoints', fallbackText)
    if (task.brand && task.brand !== '电商') setIf('productName', task.brand)
    setIf('targetPlatform', task.platform)
  } else if (path === '/product/prd') {
    setIf('idea', fallbackText)
    setIf('coreFeatures', task.hotTopic || fallbackText)
    setIf('detail', fallbackText)
  } else if (path.startsWith('/office')) {
    setIf('description', fallbackText)
    setIf('content', fallbackText)
  } else if (path === '/document/generator' || path === '/data/db-design') {
    setIf('description', fallbackText)
    setIf('requirement', fallbackText)
  } else if (path === '/translate/text' || path === '/translate/document') {
    setIf('text', fallbackText)
  } else if (path === '/audit/text') {
    setIf('text', fallbackText)
  } else if (path === '/voice/tts') {
    setIf('text', fallbackText)
  } else if (path === '/canvas/animate') {
    setIf('description', fallbackText)
  } else if (path === '/video-script') {
    setIf('topic', task.hotTopic || task.brand || fallbackText)
  }
  return params
}

/**
 * 跳转到任务对应的工具页，并把参数暂存到 sessionStorage 供目标页读取
 */
export function navigateToTaskTool(router, task) {
  const path = resolveTaskToolRoute(task)
  if (!path || !router) return false
  const prefill = { taskId: task.id, params: buildTaskPrefill(task, path) }
  try {
    sessionStorage.setItem('task_prefill', JSON.stringify(prefill))
  } catch (e) {
    /* sessionStorage 不可用时仅丢失回填参数 */
  }
  const query = { taskId: task.id }
  if (task.platform) query.platform = task.platform
  if (task.brand) query.brand = task.brand
  // 同时用 URL 安全 base64 携带参数，避免目标页刷新后 sessionStorage 失效
  const encoded = encodePrefill({ id: task.id, module: task.module, source: 'task', params: prefill.params })
  if (encoded) query.prefill = encoded
  router.push({ path, query })
  return true
}
