// 提示词模板变量中文映射：仅用于界面展示，实际替换与回填仍使用英文变量名
export const PROMPT_VARIABLE_LABELS = {
  brand: '品牌名称',
  brandName: '品牌名称',
  product: '产品名称',
  productName: '产品名称',
  productType: '产品类型',
  category: '商品品类',
  topic: '内容主题',
  hotTopic: '热点话题',
  title: '内容标题',
  idea: '产品想法',
  sellingPoints: '核心卖点',
  targetUser: '目标用户',
  targetAudience: '目标受众',
  coreFeatures: '核心功能',
  style: '内容风格',
  imageStyle: '图片风格',
  designStyle: '设计风格',
  scene: '使用场景',
  customScene: '自定义场景',
  duration: '视频时长',
  totalDuration: '视频总时长',
  aspectRatio: '画面比例',
  platform: '发布平台',
  targetPlatform: '目标平台',
  imagePrompt: '图片提示词',
  prompt: '提示词内容',
  userPrompt: '创作要求',
  description: '内容描述',
  requirement: '需求描述',
  requirements: '具体要求',
  type: '内容类型',
  docType: '文档类型',
  language: '输出语言',
  sourceLang: '源语言',
  targetLang: '目标语言',
  source: '原文内容',
  target: '目标内容',
  databaseType: '数据库类型',
  text: '文本内容',
  width: '画面宽度',
  height: '画面高度',
  pages: '页数',
  pageCount: '页数',
  budget: '预算',
  keyword: '核心关键词',
  body: '正文内容',
  tags: '话题标签',
  city: '城市',
  accountType: '账号类型',
  persona: '账号人设',
  hardInfo: '硬信息'
}

// 高频变量的语义说明与示例值，帮助首次使用者填写正确粒度
export const PROMPT_VARIABLE_META = {
  brand: { description: '用于确定品牌语气、定位与禁用词', example: '花西子' },
  brandName: { description: '出现在文案与画面中的品牌名', example: '花西子' },
  product: { description: '具体商品名，越具体越好', example: '空气蜜粉' },
  productName: { description: '具体商品名，越具体越好', example: '空气蜜粉' },
  sellingPoints: { description: '1-3 个可验证的差异点，不要写口号', example: '控油 8 小时、不卡粉' },
  targetUser: { description: '具体人群画像，避免「所有人」', example: '22-30 岁通勤女性' },
  targetAudience: { description: '具体人群画像，避免「所有人」', example: '22-30 岁通勤女性' },
  coreFeatures: { description: '本期必须实现的功能，按优先级排列', example: '一键生成、模板库、导出' },
  topic: { description: '内容主题要包含对象与场景', example: '夏天油皮通勤补妆' },
  hotTopic: { description: '与品牌相关且可验证的热点', example: '多巴胺穿搭' },
  idea: { description: '一句话说明为谁解决什么问题', example: '给独立咖啡店做会员小程序' },
  scene: { description: '具体使用场景，包含时间与地点', example: '早上 8 点地铁通勤' },
  platform: { description: '决定内容格式与合规要求', example: '小红书' },
  targetPlatform: { description: '决定内容格式与合规要求', example: '小红书' },
  aspectRatio: { description: '画面比例，如 3:4、9:16、1:1', example: '3:4' },
  duration: { description: '视频时长，单位秒', example: '30' },
  totalDuration: { description: '视频总时长，单位秒', example: '30' },
  language: { description: '人类阅读内容的输出语言', example: '中文' },
  targetLang: { description: '目标语言代码或名称', example: '英语' },
  databaseType: { description: '决定 SQL 方言与标识符写法', example: 'MySQL' },
  requirement: { description: '业务需求，包含角色、流程与约束', example: '用户下单后 30 分钟未支付自动取消' },
  requirements: { description: '额外要求，写清优先级与禁止项', example: '必须支持移动端，不要第三方登录' },
  hardInfo: { description: '可核对的价格、时间、步骤或数字', example: '人均 80 元，营业到 22:00' }
}

// 空泛词校验：这些值会让生成结果泛化，提交前给出提示
const VAGUE_VALUES = ['所有人', '全部人', '大家', '通用', '随便', '不限', '都可以', 'any', 'all']

// 获取变量对应的中文名称，未收录时回退为原始变量名
export function variableLabel(name) {
  const key = String(name || '').trim()
  if (!key) return ''
  return PROMPT_VARIABLE_LABELS[key] || PROMPT_VARIABLE_LABELS[key.toLowerCase()] || key
}

// 获取变量说明与示例，未收录时返回空对象
export function variableMeta(name) {
  const key = String(name || '').trim()
  if (!key) return {}
  return PROMPT_VARIABLE_META[key] || PROMPT_VARIABLE_META[key.toLowerCase()] || {}
}

// 判断变量值是否过于空泛
export function isVagueValue(name, value) {
  const text = String(value || '').trim()
  if (!text) return false
  const lower = text.toLowerCase()
  if (VAGUE_VALUES.some((v) => lower === v.toLowerCase())) return true
  // 目标人群/受众类变量额外拦截「所有」「任何」开头
  const key = String(name || '').toLowerCase()
  if ((key.includes('user') || key.includes('audience')) && /^(所有|任何|全体)/.test(text)) {
    return true
  }
  return false
}

// 将文本中的 {{英文变量}} 替换为 {{中文变量}}，仅用于预览展示
export function translatePlaceholders(text) {
  return String(text || '').replace(/\{\{\s*([^{}]+?)\s*\}\}/g, (match, key) => {
    const name = String(key).trim()
    const label = PROMPT_VARIABLE_LABELS[name] || PROMPT_VARIABLE_LABELS[name.toLowerCase()]
    return label ? '{{ ' + label + ' }}' : match
  })
}
