import test from 'node:test'
import assert from 'node:assert/strict'

import { formatDateTime } from './datetime.js'

test('格式化 ISO 字符串并去掉毫秒与时区', () => {
  assert.equal(formatDateTime('2026-11-22T22:29:28'), '2026-11-22 22:29:28')
  assert.equal(formatDateTime('2026-11-22T22:29:28.123'), '2026-11-22 22:29:28')
  assert.equal(formatDateTime('2026-11-22T22:29:28Z'), '2026-11-22 22:29:28')
  assert.equal(formatDateTime('2026-11-22T22:29:28+08:00'), '2026-11-22 22:29:28')
})

test('兼容空格分隔、缺省秒与数组格式', () => {
  assert.equal(formatDateTime('2026-11-22 22:29'), '2026-11-22 22:29:00')
  assert.equal(formatDateTime([2026, 11, 22, 22, 29, 28]), '2026-11-22 22:29:28')
  assert.equal(formatDateTime([2026, 1, 2]), '2026-01-02 00:00:00')
})

test('空值与非法值返回兜底', () => {
  assert.equal(formatDateTime(null), '')
  assert.equal(formatDateTime(undefined), '')
  assert.equal(formatDateTime(''), '')
  assert.equal(formatDateTime(null, '-'), '-')
  assert.equal(formatDateTime(new Date('invalid')), '')
})

test('支持时间戳与 Date 对象', () => {
  const date = new Date(2026, 10, 22, 22, 29, 28)
  assert.equal(formatDateTime(date), '2026-11-22 22:29:28')
  assert.equal(formatDateTime(date.getTime()), '2026-11-22 22:29:28')
  assert.equal(formatDateTime(Math.floor(date.getTime() / 1000)), '2026-11-22 22:29:28')
})
