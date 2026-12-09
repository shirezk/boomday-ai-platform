import test from 'node:test'
import assert from 'node:assert/strict'
import { buildPptHtml, PPT_STYLE_LIST } from './pptHtml.js'

const slides = [
  { type: 'title', title: '2026 小红书内容策略', subtitle: '从选题到发布的完整方法论' },
  { type: 'section', title: '第一部分：选题' },
  { type: 'content', title: '选题三问', bullets: ['写给谁：具体到一个人', 'TA 在搜什么：下拉词验证', '看完能带走什么：一个判断'] },
  { type: 'content', title: '内容质量快检', bullets: ['前40字具体场景', '第一人称叙事', '硬信息≥3', 'CTA 开放提问'] }
]

test('PPT 导出的五个风格全部可用', () => {
  assert.equal(PPT_STYLE_LIST.length, 5)
  for (const style of PPT_STYLE_LIST) {
    const html = buildPptHtml({ title: '测试', slides, styleId: style.id })
    assert.ok(html.includes('<!DOCTYPE html>'))
    assert.ok(html.includes('id="deck"'))
    assert.ok(html.includes('translate(-50%,-50%) scale('))
  }
})

test('自动补齐封面与结束页，并渲染全部内容页', () => {
  const html = buildPptHtml({ title: '自动补齐测试', slides: [{ type: 'content', title: '只有内容页', bullets: ['要点'] }], styleId: 'business' })
  assert.equal((html.match(/<section class="slide/g) || []).length, 3)
  assert.ok(html.includes('自动补齐测试'))
  assert.ok(html.includes('谢谢观看'))
})

test('标题与要点会做 HTML 转义', () => {
  const html = buildPptHtml({
    title: '<script>alert(1)</script>',
    slides: [{ type: 'content', title: 'XSS', bullets: ['<img src=x onerror=alert(1)>'] }],
    styleId: 'minimal'
  })
  assert.ok(!html.includes('<script>alert(1)</script>'))
  assert.ok(html.includes('&lt;script&gt;alert(1)&lt;/script&gt;'))
  assert.ok(!html.includes('<img src=x'))
})

test('科技风格使用对应主色，且画布内不使用视口单位', () => {
  const html = buildPptHtml({ title: '科技风', slides, styleId: 'tech' })
  assert.ok(html.includes('#00B4D8'))
  assert.ok(!html.includes('100vw'))
  assert.ok(!html.includes('100vh'))
})
