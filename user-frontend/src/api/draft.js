import request from '../utils/request'

/* ============================================================
 * 草稿箱
 * ========================================================== */

// 草稿列表（支持 keyword 模糊匹配标题）
export function listDrafts(params) {
  return request({
    url: '/user/drafts',
    method: 'get',
    params
  })
}

// 草稿详情
export function getDraft(id) {
  return request({
    url: '/user/drafts/' + id,
    method: 'get'
  })
}

// 保存草稿（id 为空则新建，非空则更新）
export function saveDraft(data) {
  return request({
    url: '/user/drafts/save',
    method: 'post',
    data
  })
}

// 删除草稿
export function deleteDraft(id) {
  return request({
    url: '/user/drafts/' + id,
    method: 'delete'
  })
}

// 批量删除草稿（请求体为 id 数组）
export function batchDeleteDrafts(ids) {
  return request({
    url: '/user/drafts/batch-delete',
    method: 'post',
    data: ids
  })
}
