import test from 'node:test'
import assert from 'node:assert/strict'
import { lazyLoad } from './lazy-load.js'

test('lazyLoad 首次成功时直接返回模块', async () => {
  let calls = 0
  const load = lazyLoad(() => {
    calls += 1
    return Promise.resolve({ default: { name: 'Home' } })
  }, 2)

  const mod = await load()

  assert.equal(calls, 1)
  assert.equal(mod.default.name, 'Home')
})

test('lazyLoad 首次失败后重试成功', async () => {
  let calls = 0
  const load = lazyLoad(() => {
    calls += 1
    if (calls === 1) {
      return Promise.reject(new Error('chunk load failed'))
    }
    return Promise.resolve({ default: { name: 'Recovered' } })
  }, 1)

  const mod = await load()

  assert.equal(calls, 2)
  assert.equal(mod.default.name, 'Recovered')
})

test('lazyLoad 重试次数耗尽后抛出原始错误', async () => {
  let calls = 0
  const load = lazyLoad(() => {
    calls += 1
    return Promise.reject(new Error('cannot load'))
  }, 1)

  await assert.rejects(load, /cannot load/)
  assert.equal(calls, 2)
})
