import test from 'node:test'
import assert from 'node:assert/strict'

import { workspacePlanLabel } from './workspacePlans.js'

test('空间套餐编码展示为中文，避免与会员等级混淆', () => {
  assert.equal(workspacePlanLabel('free'), '免费版')
  assert.equal(workspacePlanLabel('pro'), '专业版')
  assert.equal(workspacePlanLabel('team'), '团队版')
})

test('未知或空的空间套餐编码有兜底展示', () => {
  assert.equal(workspacePlanLabel('enterprise'), '企业版')
  assert.equal(workspacePlanLabel('custom'), 'custom')
  assert.equal(workspacePlanLabel(''), '免费版')
})
