// 任务类型/模块的中文展示映射，避免最近任务与任务历史出现「未命名任务」

// 需要 module + taskType 联合判断的通用类型
const TASK_KEY_LABELS = {
  'db_design:generate': '数据库设计',
  'db_design:optimize': 'SQL优化',
  'db_design:security_review': 'SQL安全审查'
}

const TASK_TYPE_LABELS = {
  // 通用
  content_generate: '内容生成',
  // 内容审核
  text_audit: '文本审核',
  image_audit: '图像审核',
  // 翻译
  text_translate: '文本翻译',
  document_translate: '文档翻译',
  // 语音
  tts: '语音合成',
  asr: '语音识别',
  asr_stream: '实时语音识别',
  // 一站式工作流
  workflow_run: '一键工作流',
  workflow_text_generate: '工作流文案',
  workflow_image_generate: '工作流配图',
  workflow_video_script: '工作流分镜',
  workflow_video_generate: '工作流视频',
  workflow_tts: '工作流配音',
  workflow_compose: '工作流合成',
  workflow_audit: '工作流质检',
  workflow_publish: '工作流发布',
  chat: '智能对话',
  // Canvas 与代码
  canvas_animate: 'Canvas动画',
  code_generate: '代码生成',
  code_explain: '代码解释',
  code_optimize: '代码优化',
  code_comment: '添加注释',
  code_review: '代码审查',
  code_test: '生成测试用例',
  code_refactor: '代码重构',
  code_audit: '代码安全审计',
  // 文档/办公
  document_generate: '技术文档生成',
  document_summarize: '文档摘要',
  document_extract: '信息提取',
  document_rewrite: '文本改写',
  meeting_transcribe: '音频转写',
  meeting_summary: '会议纪要',
  meeting_todos: '待办提取',
  ppt_generate: 'PPT大纲生成',
  ppt_chart_suggest: 'PPT图表建议',
  ppt_diagram: 'PPT图示生成',
  // 数据分析
  natural_language_query: '自然语言查询',
  sql_optimize: 'SQL优化',
  sql_security_audit: 'SQL安全审计',
  // PRD 与发布
  prd_generate: 'PRD生成',
  prd_user_stories: '用户故事生成',
  multi_platform_publish: '多平台发布',
  // 视频
  video_script: '视频脚本',
  video_generate: 'AI视频生成',
  video_generation: 'AI视频生成',
  douyin_video: '抖音视频',
  video_agent_script: '分镜脚本',
  video_agent_image: '脚本图片',
  video_agent_video: '分镜视频',
  ad_creative_agent: '广告创意',
  // 公众号
  wechat_article_brief: '公众号选题',
  wechat_article_write: '公众号写作',
  wechat_article_review: '公众号质检',
  // 电商
  ecommerce_product_set: '商品套图',
  ecommerce_aplus_detail: 'A+详情',
  ecommerce_wearing: '服饰穿搭',
  ecommerce_hit_replica: '爆款复刻',
  ecommerce_detail_page: '电商详情页',
  ecommerce_change_bg: '商品换背景',
  ecommerce_white_bg: '商品白底图',
  ecommerce_multi_view: '商品多视角图',
  // 电商子任务
  ecommerce_image_main: '主图',
  ecommerce_image_white_bg: '白底图',
  ecommerce_image_scene: '场景图',
  ecommerce_image_detail: '细节图',
  ecommerce_image_selling_point: '卖点图',
  ecommerce_aplus_module: 'A+模块',
  ecommerce_wearing_image: '穿搭图',
  ecommerce_replica_image: '复刻图',
  ecommerce_detail_module: '详情页模块',
  ecommerce_change_bg_image: '换背景图',
  ecommerce_white_bg_image: '白底图',
  ecommerce_multi_view_image: '多视角图'
}

const MODULE_LABELS = {
  marketing: '营销内容',
  audit: '内容审核',
  translate: '翻译',
  voice: '语音',
  chatbot: '智能对话',
  canvas: 'Canvas',
  code: '编程助手',
  office: '办公助手',
  document: '文档生成',
  db_design: '数据库',
  data: '数据分析',
  prd: 'PRD',
  security: '安全审计',
  publish: '发布',
  image: 'AI配图',
  video: 'AI视频',
  video_agent: 'AI视频Agent',
  video_studio: '短视频工作室',
  ecommerce: '电商工具',
  ad_agent: '广告Agent',
  xhs: '小红书',
  wechat_article: '公众号工作台'
}

/**
 * 获取任务类型中文名，兼容传入任务对象或 taskType 字符串
 */
export function taskTypeLabel(taskOrType) {
  if (!taskOrType) return ''
  if (typeof taskOrType === 'string') {
    return TASK_TYPE_LABELS[taskOrType] || ''
  }
  const key = `${taskOrType.module || ''}:${taskOrType.taskType || ''}`
  return TASK_KEY_LABELS[key] || TASK_TYPE_LABELS[taskOrType.taskType] || ''
}

/**
 * 最近任务/历史列表的标题：任务类型 + 关键信息，避免同类任务全部同名。
 * 例如「AI配图 · 咖啡杯产品图」「小红书 · 品牌A」。
 */
export function taskTitle(task) {
  if (!task) return '未命名任务'
  const type = taskTypeLabel(task)
  // 优先使用提示词/主题，其次品牌，避免同类任务都显示成固定品牌名
  const detail = task.userPrompt || task.hotTopic || task.brand || ''
  const moduleLabel = MODULE_LABELS[task.module] || ''
  // 详情与类型重复时不再拼接（如 AI 配图的 brand 固定为「AI配图」）
  if (type && detail && detail !== type) return `${type} · ${detail}`
  return type || detail || moduleLabel || '未命名任务'
}

/**
 * 任务副标题：优先展示平台，否则展示所属模块
 */
export function taskSubtitle(task) {
  if (!task) return ''
  if (task.platform) return task.platform
  return MODULE_LABELS[task.module] || task.module || ''
}
