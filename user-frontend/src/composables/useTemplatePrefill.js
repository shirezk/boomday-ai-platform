import { onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { getPrefillParams } from '../utils/prefill'

// 应用市场/案例复用预填：读取统一 prefill 参数并写入目标页面表单

const PLATFORM_NAMES = {
  xiaohongshu: '小红书',
  douyin: '抖音',
  wechat: '微信公众号',
  // 兼容历史链接/草稿中的旧写法
  公众号: '微信公众号',
  weibo: '微博',
  bilibili: 'B站',
  kuaishou: '快手',
  shipinhao: '视频号'
}

const FIELD_ALIASES = {
  topic: ['topic', 'hotTopic', 'idea', 'description', 'userPrompt', 'prompt', 'text', 'title'],
  brand: ['brand', 'brandName', 'productName'],
  platform: ['platform', 'targetPlatform'],
  style: ['style', 'imageStyle', 'designStyle'],
  aspectRatio: ['aspectRatio'],
  duration: ['duration', 'totalDuration'],
  prompt: ['imagePrompt', 'userPrompt', 'prompt', 'idea', 'description', 'text'],
  userPrompt: ['idea', 'userPrompt', 'prompt', 'imagePrompt', 'topic', 'text', 'description', 'requirement', 'requirements', 'coreFeatures'],
  imagePrompt: ['imagePrompt', 'prompt'],
  docType: ['type', 'docType'],
  category: ['category', 'productType'],
  sellingPoints: ['sellingPoints'],
  scene: ['scene'],
  targetUser: ['targetUser'],
  coreFeatures: ['coreFeatures'],
  pages: ['pages', 'pageCount'],
  language: ['language'],
  source: ['sourceLang'],
  target: ['targetLang']
}

// 未匹配到表单字段的参数，追加到兜底字段时使用中文名，避免把英文 key 直接展示给用户
const PARAM_LABELS = {
  topic: '内容主题',
  hotTopic: '热点话题',
  brand: '品牌',
  title: '内容标题',
  idea: '产品想法',
  productName: '产品名称',
  productType: '产品类型',
  sellingPoints: '核心卖点',
  targetUser: '目标用户',
  targetAudience: '目标受众',
  duration: '视频时长',
  totalDuration: '视频总时长',
  aspectRatio: '画面比例',
  platform: '发布平台',
  userPrompt: '创作要求',
  prompt: '提示词',
  imagePrompt: '图片提示词',
  scene: '使用场景',
  sceneType: '场景类型',
  category: '商品品类',
  style: '风格',
  standard: '规范要求',
  viewCount: '视图数量',
  moduleCount: '模块数量',
  usage: '用途',
  tone: '语气',
  format: '格式',
  dataSource: '数据源',
  period: '统计周期',
  metric: '统计指标',
  task: '任务',
  dialect: '数据库方言',
  check: '检查项',
  pages: '页数',
  attendees: '参会人数',
  output: '输出内容',
  docType: '文档类型',
  detail: '详细程度',
  language: '语言',
  focus: '关注点',
  framework: '技术框架',
  source: '源语言',
  target: '目标语言',
  type: '类型',
  rules: '审核规则',
  strict: '严格程度',
  speed: '语速',
  timeline: '时间轴'
}

function getValue(target, field) {
  const value = target[field]
  return value && typeof value === 'object' && 'value' in value ? value.value : value
}

function setValue(target, field, value) {
  const current = target[field]
  if (current && typeof current === 'object' && 'value' in current) {
    current.value = value
  } else {
    target[field] = value
  }
}

function normalizeValue(raw, current, field) {
  let value = raw
  if (field === 'platform' && PLATFORM_NAMES[value]) {
    value = PLATFORM_NAMES[value]
  }
  if (
    field === 'duration' &&
    typeof current === 'string' &&
    current.endsWith('s') &&
    /^\d+$/.test(String(value))
  ) {
    value = `${value}s`
  }
  if (field === 'aspectRatio' && typeof value === 'string' && /^\d+x\d+$/.test(value)) {
    value = value.replace('x', ':')
  }
  if (typeof current === 'number' && value !== '' && !Number.isNaN(Number(value))) {
    value = Number(value)
  }
  return value
}

/**
 * 将市场模板参数写入目标页面表单。
 * @param {object} target 响应式表单对象，或由 ref 组成的对象
 * @param {object} options { mapping: 参数名 -> 表单字段, fallbackField: 未匹配参数的追加字段,
 *   ignore: 需要跳过的参数名数组,用于屏蔽旧任务里写入的整段提示词,
 *   labelMap: 未匹配参数在兜底字段中展示的中文名 }
 */
export function useTemplatePrefill(target, options = {}) {
  const route = useRoute()

  onMounted(() => {
    if (!target) return

    // 统一从 prefill / 市场模板 / 任务回填参数中读取并过滤元信息
    const params = getPrefillParams(route)
    if (!Object.keys(params).length) return

    const unmatched = []
    const ignoreKeys = new Set(options.ignore || [])

    for (const [key, raw] of Object.entries(params)) {
      if (raw == null || raw === '') continue
      // 显式忽略的参数不参与回填，避免旧数据的提示词污染表单
      if (ignoreKeys.has(key)) continue
      const mapped = options.mapping ? options.mapping[key] : null
      if (mapped === '__ignore__') continue

      let field = mapped || null
      if (!field) {
        if (key in target) {
          field = key
        } else if (FIELD_ALIASES[key]) {
          field = FIELD_ALIASES[key].find((f) => f in target) || null
        }
      }
      if (!field || !(field in target)) {
        unmatched.push([key, raw])
        continue
      }
      setValue(target, field, normalizeValue(raw, getValue(target, field), field))
    }

    if (options.fallbackField && unmatched.length && options.fallbackField in target) {
      const labelMap = options.labelMap || {}
      const text = unmatched
        .map(([k, v]) => `${labelMap[k] || PARAM_LABELS[k] || k}：${v}`)
        .join('；')
      const current = getValue(target, options.fallbackField)
      setValue(target, options.fallbackField, current ? `${current}\n${text}` : text)
    }
  })
}
