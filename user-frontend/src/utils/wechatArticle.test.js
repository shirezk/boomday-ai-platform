import test from 'node:test'
import assert from 'node:assert/strict'
import {
  renderWechatArticle,
  buildWechatChecklist,
  extractChapters,
  extractArticleTitle,
  removeArticleTitle,
  countWechatWords
} from './wechatArticle.js'

test('公众号排版使用扁平 p 标签与行内样式，不出现 h 标签和 class', () => {
  const body = `## 先说结论

这是一段正文，其中**这一句要强调**。

> 能被截图的金句。

- 第一个要点
- 第二个要点

| 指标 | 数值 |
| --- | --- |
| 转化率 | 12% |`

  const result = renderWechatArticle({ title: '标题', body, theme: 'blue', headingStyle: 'A' })
  assert.ok(result.html.includes('<p style='))
  assert.ok(!/<h[1-6]/.test(result.html))
  assert.ok(!result.html.includes('class='))
  assert.ok(!result.html.includes('<style'))
  assert.ok(result.html.includes('background:#0a84ff'))
  assert.ok(result.html.includes('<strong style="color:#0a84ff'))
  assert.ok(result.html.includes('border-left:4px solid #0a84ff'))
  assert.ok(result.html.includes('<table'))
  assert.ok(result.html.includes('<td style='))
  assert.deepEqual(result.chapters, ['先说结论'])
})

test('六种章节标题样式都能渲染且全篇统一', () => {
  const body = '## 第一章\n\n正文内容。'
  const c = renderWechatArticle({ body, headingStyle: 'C' })
  assert.ok(c.html.includes('—&nbsp;&nbsp;01&nbsp;&nbsp;—'))

  const f = renderWechatArticle({ body, headingStyle: 'F' })
  assert.ok(f.html.includes('01&nbsp;&nbsp;第一章'))
  assert.ok(f.html.includes('display:inline-block;background:'))
})

test('正文中的 HTML 会被转义，避免预览注入', () => {
  const result = renderWechatArticle({
    body: '## <script>alert(1)</script>\n\n段落 <img src=x onerror=alert(1)>'
  })
  assert.ok(!result.html.includes('<script>'))
  assert.ok(result.html.includes('&lt;script&gt;'))
})

test('危险链接与图片地址会被降级处理', () => {
  const result = renderWechatArticle({
    body: '点这里 [领取](javascript:evil)\n\n![图](javascript:evil2)\n\n[官网](https://example.com)'
  })
  assert.ok(!result.html.includes('javascript:'))
  assert.ok(!result.html.includes('<img'))
  assert.ok(result.html.includes('href="https://example.com"'))
  assert.ok(result.html.includes('领取'))
})

test('标题提取与正文剥离', () => {
  const markdown = '# AI 产品如何讲人话\n\n## 一、先承认一个事实\n\n正文。'
  assert.equal(extractArticleTitle(markdown), 'AI 产品如何讲人话')
  const body = removeArticleTitle(markdown)
  assert.ok(!body.includes('# AI 产品如何讲人话'))
  assert.ok(body.includes('## 一、先承认一个事实'))
  assert.deepEqual(extractChapters(body), ['一、先承认一个事实'])
})

test('字数统计忽略 Markdown 标记与空白', () => {
  assert.equal(countWechatWords('**重点**\n\n正文 内容'), 6)
  assert.equal(countWechatWords(''), 0)
})

test('合规文章发布自查全部通过', () => {
  const paragraph = '这是一段具体的事实描述，包含时间、地点和数字。'
  const section = (n) => `## 第${n}章\n\n${paragraph}\n\n**这是第${n}句值得截图的金句。**\n\n> 一句引用。`
  const body =
    [section('一'), section('二'), section('三')].join('\n\n') +
    '\n\n' +
    Array.from({ length: 40 }, () => paragraph).join('\n\n')
  const checklist = buildWechatChecklist({
    title: 'AI 产品如何讲人话',
    body,
    outline: [
      { heading: '第一章', visual: '产品截图' },
      { heading: '第二章', visual: '对比表格' }
    ],
    coverPrompt: '一张真实的办公场景照片'
  })
  const failed = checklist.filter((item) => !item.passed)
  assert.deepEqual(failed, [])
})

test('AI 味文章会被自查命中', () => {
  const checklist = buildWechatChecklist({
    title: '震惊！这个行业即将被颠覆',
    body: '与此同时，值得注意的是，赋能行业闭环。首先我们要看趋势，其次我们要看生态位。',
    outline: [],
    coverPrompt: ''
  })
  const byName = Object.fromEntries(checklist.map((item) => [item.name, item]))
  assert.equal(byName['章节≥3个'].passed, false)
  assert.equal(byName['无AI缝合词'].passed, false)
  assert.ok(byName['无AI缝合词'].tip.includes('与此同时'))
  assert.equal(byName['配图建议≥2条'].passed, false)
})
