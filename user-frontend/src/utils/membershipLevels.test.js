import test from 'node:test'
import assert from 'node:assert/strict'

import { membershipLevelName, membershipLevelShortName } from './membershipLevels.js'

test('会员等级名称与后端保持一致', () => {
  assert.equal(membershipLevelName(1), '免费版')
  assert.equal(membershipLevelName(2), 'Pro')
  assert.equal(membershipLevelName(3), 'Pro+')
  assert.equal(membershipLevelName(4), 'Ultra')
})

test('未知等级使用兜底名称', () => {
  assert.equal(membershipLevelName(99), '免费版')
  assert.equal(membershipLevelName(99, '未知等级'), '未知等级')
  assert.equal(membershipLevelShortName(3), 'Pro+')
})
