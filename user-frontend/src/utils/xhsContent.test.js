import test from 'node:test'
import assert from 'node:assert/strict'
import { parseXhsContent, titleLength, splitTags, buildPublishChecklist } from './xhsContent.js'

test('parseXhsContent 解析标题、正文和标签', () => {
  const content = `# 早八人5分钟通勤妆，终于不卡粉了

上周连续加班，早上只剩5分钟化妆。

#通勤妆 #美妆 #AI辅助创作`

  const note = parseXhsContent(content)
  assert.equal(note.title, '早八人5分钟通勤妆，终于不卡粉了')
  assert.ok(note.body.includes('上周连续加班'))
  assert.ok(!note.body.includes('#通勤妆'))
  assert.deepEqual(note.tags.slice(0, 3), ['通勤妆', '美妆', 'AI辅助创作'])
})

test('titleLength emoji 与中文按字符计数', () => {
  assert.equal(titleLength('🔥早八人'), 4)
  assert.equal(titleLength('早八人5分钟通勤妆'), 9)
  assert.equal(titleLength(''), 0)
})

test('splitTags 支持逗号、空格和井号', () => {
  assert.deepEqual(splitTags('#通勤妆，美妆 护肤,#AI辅助创作'), ['通勤妆', '美妆', '护肤', 'AI辅助创作'])
})

test('合规笔记的发布自查应全部通过', () => {
  const body = `上周连续加班，早上只剩5分钟化妆。试了三个月，终于找到不卡粉的顺序：1. 先喷保湿喷雾，等30秒；2. 用美妆蛋上粉底；3. 散粉只压T区。到下午4点，鼻翼居然没起皮。你们早八都怎么化妆？`
  const checklist = buildPublishChecklist({
    title: '早八人5分钟通勤妆',
    body,
    tags: ['通勤妆', '早八妆', '底妆', '美妆', '打工人', 'AI辅助创作'],
    keyword: '通勤妆',
    pinnedComment: '补充：保湿喷雾喷完一定要等30秒再上粉底，不然容易搓泥。油皮可以把散粉换成控油粉饼。'
  })
  const failed = checklist.filter((item) => !item.passed)
  assert.deepEqual(failed, [])
})

test('违规笔记应命中红线并给出提示', () => {
  const checklist = buildPublishChecklist({
    title: '全网第一！免费送你祛痘神器，评论区扣1领取',
    body: '加微信领取，100%有效，7天见效，绝绝子。',
    tags: [],
    keyword: '祛痘',
    pinnedComment: ''
  })
  const byName = Object.fromEntries(checklist.map((item) => [item.name, item]))
  assert.equal(byName['标题≤20字'].passed, false)
  assert.equal(byName['无违规词'].passed, false)
  assert.equal(byName['标签6-10个'].passed, false)
  assert.ok(byName['无违规词'].tip.includes('免费'))
})
