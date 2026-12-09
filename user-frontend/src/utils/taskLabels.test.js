import test from 'node:test'
import assert from 'node:assert/strict'

import { taskTitle, taskTypeLabel } from './taskLabels.js'

test('视频脚本与 AI 视频任务类型有中文名称', () => {
  assert.equal(taskTypeLabel({ module: 'marketing', taskType: 'video_script' }), '视频脚本')
  assert.equal(taskTypeLabel({ module: 'video', taskType: 'video_generate' }), 'AI视频生成')
})

test('任务标题优先拼接类型与关键信息', () => {
  assert.equal(
    taskTitle({ module: 'video', taskType: 'video_generate', userPrompt: '夏日饮品' }),
    'AI视频生成 · 夏日饮品'
  )
})

test('缺少类型与详情时回退到模块中文名，不显示未命名任务', () => {
  assert.equal(taskTitle({ module: 'marketing', taskType: 'unknown_type' }), '营销内容')
  assert.equal(taskTitle({}), '未命名任务')
})
