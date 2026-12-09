/**
 * 公众号推文排版工具：把 Markdown 正文渲染成可直接粘贴进公众号后台的内联样式 HTML。
 *
 * 遵循公众号粘贴兼容铁律：
 * - 不使用 class、<style>、外链 CSS、flex、position、多级嵌套；
 * - 标题全部用 <p>，不用 h1-h6；
 * - 每个可见元素自带完整行内 style，不依赖继承。
 */

export const WECHAT_THEMES = {
  blue: {
    name: '微信蓝',
    primary: '#0a84ff',
    softBg: '#eef6ff',
    softBorder: '#bcdcff',
    quoteBg: '#f4f8ff',
    text: '#3f3f3f',
    muted: '#8a8a8a',
    title: '#1a1a1a'
  },
  green: {
    name: '松柏绿',
    primary: '#1f7a5c',
    softBg: '#eef8f3',
    softBorder: '#b9dfd0',
    quoteBg: '#f3faf7',
    text: '#3f3f3f',
    muted: '#8a8a8a',
    title: '#1a1a1a'
  },
  wine: {
    name: '酒红',
    primary: '#b23a48',
    softBg: '#fdf1f2',
    softBorder: '#f0c6ca',
    quoteBg: '#fdf6f6',
    text: '#3f3f3f',
    muted: '#8a8a8a',
    title: '#1a1a1a'
  },
  sand: {
    name: '暖砂金',
    primary: '#9a8c6a',
    softBg: '#faf7f0',
    softBorder: '#e5dcc8',
    quoteBg: '#fbf9f4',
    text: '#3f3f3f',
    muted: '#8a8a8a',
    title: '#1a1a1a'
  },
  ink: {
    name: '墨黑',
    primary: '#1a1a1a',
    softBg: '#f5f5f5',
    softBorder: '#dcdcdc',
    quoteBg: '#f7f7f7',
    text: '#3f3f3f',
    muted: '#8a8a8a',
    title: '#1a1a1a'
  }
}

export const WECHAT_HEADING_STYLES = [
  { value: 'A', name: '色块数字徽章', hint: '资讯 / 活动首选' },
  { value: 'B', name: '大数字压顶', hint: '科技 / 干货 / 盘点' },
  { value: 'C', name: '双线夹数字', hint: '人物 / 文化 / 生活' },
  { value: 'D', name: '几何框数字', hint: '科技 / 潮酷' },
  { value: 'E', name: '双色竖块夹标题', hint: '财经 / 观点' },
  { value: 'F', name: '反白色块标签', hint: '活动 / 资讯分区' }
]

const SEWING_WORDS =
  /与此同时|不仅如此|值得注意的是|综上所述|总而言之|赋能|抓手|闭环|颗粒度|生态位|心智|势能/g

export function escapeHtml(text) {
  return String(text == null ? '' : text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

export function resolveTheme(theme) {
  if (typeof theme === 'object' && theme) return theme
  return WECHAT_THEMES[theme] || WECHAT_THEMES.blue
}

/** 统计公众号正文字数：去掉 Markdown 标记与空白 */
export function countWechatWords(text) {
  return String(text || '')
    .replace(/```[\s\S]*?```/g, '')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/[*_`~=#>\-]/g, '')
    .replace(/\s+/g, '')
    .length
}

/** 提取 Markdown 中所有二级标题（章节） */
export function extractChapters(body) {
  const chapters = []
  for (const line of String(body || '').split('\n')) {
    const match = line.trim().match(/^##\s+(.+)$/)
    if (match) chapters.push(match[1].trim())
  }
  return chapters
}

/** 从完整 Markdown 中取第一行标题 */
export function extractArticleTitle(markdown) {
  for (const line of String(markdown || '').split('\n')) {
    const trimmed = line.trim()
    if (!trimmed) continue
    const match = trimmed.match(/^#{1,6}\s+(.+)$/)
    if (match) return match[1].trim()
    return trimmed.replace(/[*_`>]/g, '').trim().slice(0, 60)
  }
  return ''
}

/** 去掉第一行标题，返回正文 */
export function removeArticleTitle(markdown) {
  const lines = String(markdown || '').split('\n')
  let removed = false
  const result = []
  for (const line of lines) {
    if (!removed && line.trim().startsWith('#')) {
      removed = true
      continue
    }
    if (!removed && !line.trim()) continue
    if (removed) result.push(line)
  }
  return result.length ? result.join('\n').trim() : String(markdown || '').trim()
}

/** 只允许 http/https 链接与图片，避免模型输出 javascript: 等危险地址 */
function safeUrl(url) {
  const value = String(url || '').trim()
  return /^https?:\/\//i.test(value) ? value : ''
}

/** 渲染行内 Markdown：加粗、高亮、行内代码、链接 */
function renderInline(text, t) {
  let html = escapeHtml(text)
  html = html.replace(/\*\*([^*]+)\*\*/g, `<strong style="color:${t.primary};font-weight:bold;">$1</strong>`)
  html = html.replace(
    /==([^=]+)==/g,
    `<span style="background:${t.softBg};color:${t.text};padding:0 3px;border-radius:3px;">$1</span>`
  )
  html = html.replace(
    /`([^`]+)`/g,
    `<code style="background:#f2f3f5;color:#c7254e;padding:1px 5px;border-radius:3px;font-size:14px;font-family:Menlo,Consolas,monospace;">$1</code>`
  )
  html = html.replace(/\[([^\]]+)\]\(([^)]+)\)/g, (match, label, url) => {
    const href = safeUrl(url)
    if (!href) return label
    return `<a href="${escapeHtml(href)}" style="color:${t.primary};text-decoration:none;">${label}</a>`
  })
  return html
}

function renderChapter(index, title, style, t) {
  const num = String(index).padStart(2, '0')
  const text = escapeHtml(title)
  switch (style) {
    case 'B':
      return (
        `<p style="text-align:center;font-size:52px;font-weight:900;color:${t.title};letter-spacing:3px;line-height:1;margin:50px 0 0;">${num}</p>` +
        `<p style="text-align:center;font-size:21px;font-weight:bold;color:#333333;margin:10px 0 26px;">${text}</p>`
      )
    case 'C':
      return (
        `<p style="text-align:center;font-size:24px;font-weight:bold;color:${t.title};letter-spacing:2px;margin:50px 0 0;">—&nbsp;&nbsp;${num}&nbsp;&nbsp;—</p>` +
        `<p style="text-align:center;font-size:19px;font-weight:bold;color:#333333;margin:8px 0 26px;">${text}</p>`
      )
    case 'D':
      return (
        `<p style="text-align:center;margin:50px 0 0;"><span style="display:inline-block;border:2px solid ${t.title};color:${t.title};font-size:19px;font-weight:bold;width:42px;height:42px;line-height:42px;text-align:center;box-shadow:6px 6px 0 ${t.primary};">${index}</span></p>` +
        `<p style="text-align:center;font-size:19px;font-weight:bold;color:${t.primary};margin:18px 0 26px;">${text}</p>`
      )
    case 'E':
      return (
        `<p style="text-align:center;font-size:19px;font-weight:bold;color:${t.title};margin:46px 0 22px;line-height:1.4;">` +
        `<span style="display:inline-block;width:5px;height:19px;background:${t.primary};vertical-align:-2px;margin-right:12px;"></span>${num}&nbsp;&nbsp;${text}` +
        `<span style="display:inline-block;width:5px;height:19px;background:${t.primary};vertical-align:-2px;margin-left:12px;"></span></p>`
      )
    case 'F':
      return `<p style="display:inline-block;background:${t.primary};color:#ffffff;font-size:16px;font-weight:bold;padding:8px 20px;border-radius:4px;margin:46px 0 20px;">${num}&nbsp;&nbsp;${text}</p>`
    case 'A':
    default:
      return (
        `<p style="margin:46px 0 0;"><span style="display:inline-block;background:${t.primary};color:#ffffff;font-size:19px;font-weight:bold;padding:3px 15px;border-radius:8px;">${index}</span></p>` +
        `<p style="font-size:20px;font-weight:bold;color:${t.primary};margin:14px 0 22px;border-bottom:3px solid ${t.primary};padding-bottom:9px;">${text}</p>`
      )
  }
}

function renderTable(rows, t) {
  if (!rows.length) return ''
  const cell = `border:1px solid ${t.softBorder};padding:8px 10px;font-size:14px;line-height:1.7;color:${t.text};text-align:left;vertical-align:top;`
  const head = `border:1px solid ${t.softBorder};padding:8px 10px;font-size:14px;line-height:1.7;color:${t.title};text-align:left;font-weight:bold;background:${t.softBg};`
  const [header, ...bodyRows] = rows
  let html = `<table style="width:100%;border-collapse:collapse;margin:0 0 22px;word-break:break-word;">`
  html += `<thead><tr>${header.map((h) => `<th style="${head}">${renderInline(h, t)}</th>`).join('')}</tr></thead>`
  html += '<tbody>'
  for (const row of bodyRows) {
    html += `<tr>${row.map((c) => `<td style="${cell}">${renderInline(c, t)}</td>`).join('')}</tr>`
  }
  html += '</tbody></table>'
  return html
}

/**
 * 渲染公众号排版 HTML。
 * @param {{title?: string, body?: string, theme?: string|object, headingStyle?: string}} options
 * @returns {{html: string, chapters: string[], wordCount: number, emphasisCount: number, headings: number}}
 */
export function renderWechatArticle(options = {}) {
  const t = resolveTheme(options.theme)
  const style = WECHAT_HEADING_STYLES.some((s) => s.value === options.headingStyle)
    ? options.headingStyle
    : 'A'
  const body = String(options.body || '')
  const lines = body.split('\n')
  const blocks = []
  let chapterIndex = 0
  let emphasisCount = 0
  let i = 0

  const paragraphStyle = `margin:0 0 20px;font-size:16px;line-height:1.8;color:${t.text};letter-spacing:0.4px;text-align:left;word-break:break-word;`

  while (i < lines.length) {
    const rawLine = lines[i]
    const line = rawLine.trim()

    if (!line) {
      i += 1
      continue
    }

    // 图片
    const image = line.match(/^!\[([^\]]*)\]\(([^)]+)\)$/)
    if (image) {
      const src = safeUrl(image[2])
      if (src) {
        blocks.push(
          `<p style="margin:0 0 8px;text-align:center;"><img src="${escapeHtml(src)}" alt="${escapeHtml(image[1])}" style="max-width:100%;display:block;margin:0 auto;border-radius:6px;" /></p>`
        )
        if (image[1]) {
          blocks.push(
            `<p style="margin:0 0 22px;text-align:center;font-size:12px;line-height:1.6;color:${t.muted};">${escapeHtml(image[1])}</p>`
          )
        }
      }
      i += 1
      continue
    }

    // 分割线
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(line)) {
      blocks.push(
        `<p style="margin:30px 0;text-align:center;color:${t.muted};font-size:13px;letter-spacing:6px;">·&nbsp;·&nbsp;·</p>`
      )
      i += 1
      continue
    }

    // 二级标题：章节
    const chapter = line.match(/^##\s+(.+)$/)
    if (chapter) {
      chapterIndex += 1
      blocks.push(renderChapter(chapterIndex, chapter[1], style, t))
      i += 1
      continue
    }

    // 三级及以下标题：小标题
    const sub = line.match(/^#{3,6}\s+(.+)$/)
    if (sub) {
      blocks.push(
        `<p style="margin:30px 0 14px;font-size:17px;font-weight:bold;color:${t.primary};line-height:1.5;"><span style="display:inline-block;width:4px;height:16px;background:${t.primary};vertical-align:-2px;margin-right:8px;"></span>${escapeHtml(sub[1])}</p>`
      )
      i += 1
      continue
    }

    // 一级标题：正文中不重复渲染（标题由编辑器单独维护）
    if (/^#\s+/.test(line)) {
      i += 1
      continue
    }

    // 引用块：合并连续 > 行
    if (/^>\s?/.test(line)) {
      const quote = []
      while (i < lines.length && /^>\s?/.test(lines[i].trim())) {
        quote.push(lines[i].trim().replace(/^>\s?/, ''))
        i += 1
      }
      blocks.push(
        `<p style="margin:0 0 22px;padding:14px 16px;background:${t.quoteBg};border-left:4px solid ${t.primary};font-size:15px;line-height:1.85;color:#555555;letter-spacing:0.4px;word-break:break-word;">${quote.map((q) => renderInline(q, t)).join('<br/>')}</p>`
      )
      continue
    }

    // 表格：连续 | 开头的行
    if (/^\|.*\|$/.test(line)) {
      const rows = []
      while (i < lines.length && /^\|.*\|$/.test(lines[i].trim())) {
        const row = lines[i]
          .trim()
          .replace(/^\|/, '')
          .replace(/\|$/, '')
          .split('|')
          .map((cell) => cell.trim())
        if (!row.every((cell) => /^:?-{3,}:?$/.test(cell))) {
          rows.push(row)
        }
        i += 1
      }
      if (rows.length) blocks.push(renderTable(rows, t))
      continue
    }

    // 无序列表
    const unordered = line.match(/^[-*+]\s+(.+)$/)
    if (unordered) {
      blocks.push(
        `<p style="margin:0 0 10px;padding-left:18px;text-indent:-18px;font-size:16px;line-height:1.8;color:${t.text};letter-spacing:0.4px;word-break:break-word;">•&nbsp;&nbsp;${renderInline(unordered[1], t)}</p>`
      )
      i += 1
      continue
    }

    // 有序列表
    const ordered = line.match(/^(\d+)[.、)]\s+(.+)$/)
    if (ordered) {
      blocks.push(
        `<p style="margin:0 0 10px;padding-left:24px;text-indent:-24px;font-size:16px;line-height:1.8;color:${t.text};letter-spacing:0.4px;word-break:break-word;">${ordered[1]}.&nbsp;&nbsp;${renderInline(ordered[2], t)}</p>`
      )
      i += 1
      continue
    }

    // 整段加粗 → 单句成段大字
    const boldOnly = line.match(/^\*\*([^*]+)\*\*$/)
    if (boldOnly) {
      emphasisCount += 1
      blocks.push(
        `<p style="margin:28px 0;text-align:center;font-size:19px;font-weight:bold;line-height:1.7;color:${t.primary};letter-spacing:0.5px;word-break:break-word;">${escapeHtml(boldOnly[1])}</p>`
      )
      i += 1
      continue
    }

    // 普通段落
    const boldCount = (line.match(/\*\*[^*]+\*\*/g) || []).length
    const markCount = (line.match(/==[^=]+==/g) || []).length
    emphasisCount += boldCount + markCount
    blocks.push(`<p style="${paragraphStyle}">${renderInline(line, t)}</p>`)
    i += 1
  }

  return {
    html: blocks.join('\n'),
    chapters: extractChapters(body),
    wordCount: countWechatWords(body),
    emphasisCount,
    headings: chapterIndex
  }
}

/** 公众号发布前自查：返回 [{name, passed, tip}] */
export function buildWechatChecklist(options = {}) {
  const title = String(options.title || '').trim()
  const body = String(options.body || '')
  const outline = Array.isArray(options.outline) ? options.outline : []
  const coverImages = Array.isArray(options.coverImages) ? options.coverImages : []
  const coverPrompt = String(options.coverPrompt || '').trim()

  const chapters = extractChapters(body)
  const words = countWechatWords(body)
  const emphasis =
    (body.match(/\*\*[^*]+\*\*/g) || []).length + (body.match(/==[^=]+==/g) || []).length
  const quoteLines = (body.match(/^>\s?/gm) || []).length
  const visuals = outline.filter((item) => item && String(item.visual || '').trim()).length

  const paragraphs = body
    .split(/\n\s*\n/)
    .map((p) => p.replace(/^#{1,6}\s+.*$/gm, '').replace(/[*_`>]/g, '').trim())
    .filter(Boolean)
  const longest = paragraphs.reduce((max, p) => Math.max(max, p.length), 0)
  const sewing = body.match(SEWING_WORDS) || []
  const titleLength = [...title].length

  return [
    {
      name: '标题已填写',
      passed: titleLength > 0,
      tip: '公众号标题是打开率的第一入口'
    },
    {
      name: '标题≤64字',
      passed: titleLength > 0 && titleLength <= 64,
      tip: `当前 ${titleLength} 字，公众号标题上限 64 字`
    },
    {
      name: '正文≥800字',
      passed: words >= 800,
      tip: `当前 ${words} 字，长文更容易承载论据与节奏`
    },
    {
      name: '章节≥3个',
      passed: chapters.length >= 3,
      tip: '用 ## 划分章节，长文需要小标题导航'
    },
    {
      name: '重点句强调3-5处',
      passed: emphasis >= 3 && emphasis <= 8,
      tip: `当前 ${emphasis} 处，用 **加粗** 标出可截图的金句`
    },
    {
      name: '有金句或引用块',
      passed: quoteLines > 0 || emphasis >= 3,
      tip: '金句可单独成段，或用 > 引用块抬起来'
    },
    {
      name: '最长段落≤220字',
      passed: longest > 0 && longest <= 220,
      tip: `当前最长段落 ${longest} 字，建议一到两句一段`
    },
    {
      name: '无AI缝合词',
      passed: sewing.length === 0,
      tip: sewing.length
        ? `发现：${Array.from(new Set(sewing)).slice(0, 5).join('、')}`
        : '未发现「与此同时/值得注意的是/赋能/闭环」等词'
    },
    {
      name: '配图建议≥2条',
      passed: visuals >= 2,
      tip: '图文穿插是硬要求，每章至少一条素材建议'
    },
    {
      name: '首图/封面已准备',
      passed: !!coverPrompt || coverImages.length > 0,
      tip: '人物稿首图必须是真实照片，其他稿件可用生图提示词生成封面'
    }
  ]
}
