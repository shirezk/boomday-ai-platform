import test from 'node:test'
import assert from 'node:assert/strict'

import { variableLabel, translatePlaceholders } from './promptVariables.js'

test('常用提示词变量展示为中文名称', () => {
  assert.equal(variableLabel('brand'), '品牌名称')
  assert.equal(variableLabel('idea'), '产品想法')
  assert.equal(variableLabel('targetUser'), '目标用户')
  assert.equal(variableLabel('totalDuration'), '视频总时长')
})

test('未收录变量回退为原始变量名', () => {
  assert.equal(variableLabel('customUnknownVar'), 'customUnknownVar')
  assert.equal(variableLabel(''), '')
})

test('预览文本中的英文占位符翻译为中文，未收录变量保持不变', () => {
  assert.equal(
    translatePlaceholders('品牌 {{brand}}，主题 {{ topic }}，{{customUnknownVar}}'),
    '品牌 {{ 品牌名称 }}，主题 {{ 内容主题 }}，{{customUnknownVar}}'
  )
})
