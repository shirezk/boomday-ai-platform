/**
 * 小红书内容解析与发布前自查工具（纯函数，便于单元测试）。
 */

const AI_LABEL = 'AI辅助创作'

export function stripMarkdown(text) {
  return String(text || '')
    .replace(/```[\s\S]*?```/g, '')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s*/gm, '')
    .replace(/\*\*([^*]+)\*\*/g, '$1')
    .replace(/\*([^*]+)\*/g, '$1')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/^>\s?/gm, '')
    .replace(/^[-*+]\s+/gm, '')
    .trim()
}

/**
 * 从生成结果 Markdown 中解析标题、正文、标签。
 * @returns {{title: string, body: string, tags: string[]}}
 */
export function parseXhsContent(content) {
  const raw = String(content || '')
  const lines = raw.split('\n')
  let title = ''
  let titleIndex = -1

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i].trim()
    if (!line) continue
    const match = line.match(/^#{1,6}\s+(.+)$/)
    if (match) {
      title = match[1].trim()
      titleIndex = i
      break
    }
  }

  if (!title) {
    const first = lines.find((l) => l.trim())
    title = first ? stripMarkdown(first).slice(0, 30) : ''
  }

  const tags = []
  const addTag = (v) => {
    const tag = String(v || '').replace(/^#/, '').trim()
    if (tag && !tags.includes(tag)) tags.push(tag)
  }
  const tagRegex = /(?:^|[\s，,。.!！?？、;；])#([A-Za-z0-9_\u4e00-\u9fa5]{1,30})/g
  let match
  while ((match = tagRegex.exec(raw)) !== null) addTag(match[1])
  for (const line of lines) {
    const trimmed = line.trim()
    if (/^#[A-Za-z0-9_\u4e00-\u9fa5]+/.test(trimmed) && !/^#\s/.test(trimmed)) {
      addTag(trimmed.split(/\s+/)[0])
    }
  }

  let bodyRaw = titleIndex >= 0 ? lines.slice(titleIndex + 1).join('\n') : raw
  bodyRaw = bodyRaw
    .split('\n')
    .filter((line) => !/^(\s*#[^\s#]+\s*)+$/.test(line.trim()))
    .join('\n')

  return {
    title,
    body: stripMarkdown(bodyRaw).trim(),
    tags: tags.slice(0, 10)
  }
}

export function splitTags(text) {
  const result = []
  String(text || '')
    .split(/[,，、\s#]+/)
    .map((t) => t.trim())
    .filter(Boolean)
    .forEach((t) => {
      if (!result.includes(t)) result.push(t)
    })
  return result.slice(0, 10)
}

export function titleLength(title) {
  const value = String(title || '')
    .replace(/\uFE0F/g, '')
    .replace(/\u200D/g, '')
  return Array.from(value).length
}

function checkItem(name, passed, tip) {
  return { name, passed: Boolean(passed), tip: passed ? '已通过' : tip }
}

const BLACKLIST = [
  '免费',
  '白嫖',
  '0元',
  '送你',
  '评论送',
  '评论抽',
  '评论领',
  '扣1',
  '私信送',
  '有惊喜',
  '不看后悔',
  '接好运',
  '去霉运',
  '祈福',
  '许愿',
  '保佑',
  '微信',
  '加V',
  '二维码',
  '淘宝',
  '天猫',
  '京东',
  '顶级',
  '100%',
  '唯一',
  '绝对',
  '祛痘',
  '美白',
  '淡斑',
  '瘦身',
  '生发',
  '7天见效',
  '转运',
  '算命',
  '开光',
  '绝绝子',
  'yyds',
  '天花板',
  '封神'
]

/**
 * 发布前 10 项自查（前端即时版，提交后台质检可获得更完整评分）。
 */
export function buildPublishChecklist({ title = '', body = '', tags = [], keyword = '', pinnedComment = '' }) {
  const text = `${title}\n${body}\n${(tags || []).join(' ')}`
  const len = titleLength(title)
  const head = Array.from(String(title || '')).slice(0, 10).join('')
  const first40 = Array.from(stripMarkdown(body)).slice(0, 40).join('')
  const numberCount = (String(body || '').match(/\d+(?:\.\d+)?/g) || []).length
  const hits = BLACKLIST.filter((w) => text.includes(w))
  const tail = String(body || '').slice(-100)
  const induce = /(点赞|收藏|关注).{0,6}(有惊喜|解锁|送|抽|领)|评论区扣|评论区发|帮你.{0,4}(看|诊断|分析|评估|优化|做)/.test(
    text
  )
  const hasAiLabel =
    (tags || []).some((t) => String(t).includes(AI_LABEL)) || String(body || '').includes(AI_LABEL)

  return [
    checkItem('标题≤20字', len > 0 && len <= 20, `当前 ${len} 字，删掉废词压到 20 字内`),
    checkItem(
      '前10字含搜索词',
      keyword ? head.includes(keyword) : true,
      keyword ? `核心词「${keyword}」放到标题前 10 字` : '建议补充核心搜索词后再验证'
    ),
    checkItem(
      '前40字是具体场景',
      /\d/.test(first40) ||
        /(去年|今年|上周|昨天|今天|分钟|小时|元|块|岁|天|早上|晚上)/.test(first40),
      '前 40 字用时间/人物/数字/场景开头'
    ),
    checkItem('正文硬信息≥3', numberCount >= 3, `当前 ${numberCount} 处数字，补充价格/时间/步骤等硬信息`),
    checkItem('无违规词', hits.length === 0, hits.length ? `命中：${hits.join('、')}` : '未命中平台红线'),
    checkItem('CTA无诱导互动', !induce, '删除诱导互动，改成开放讨论'),
    checkItem(
      'CTA是开放讨论',
      /[?？]/.test(tail) || /(你怎么看|你觉得|你有没有|哪一步|怎么解决)/.test(tail),
      '结尾改成开放讨论式提问'
    ),
    checkItem('标签6-10个', (tags || []).length >= 6 && (tags || []).length <= 10, `当前 ${(tags || []).length} 个，建议 6-10 个`),
    checkItem('#AI辅助创作已加', hasAiLabel, 'AI 参与创作建议加上 #AI辅助创作'),
    checkItem('置顶评论已备好', String(pinnedComment || '').trim().length >= 30, '写一条 30 字以上置顶评论，补充正文没说的信息')
  ]
}
