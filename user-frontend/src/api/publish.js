import request from '../utils/request'

/* ============================================================
 * 多平台一键发布
 * ========================================================== */

// 创建发布流（立即发布：scheduledAt 为空或已过期；定时发布：scheduledAt 在未来）
export function createPublish(data) {
  return request({
    url: '/user/publish/create',
    method: 'post',
    data
  })
}

// 查询发布状态（含各平台发布记录）
export function getPublishStatus(id) {
  return request({
    url: `/user/publish/status/${id}`,
    method: 'get'
  })
}

// 发布列表（按创建时间倒序分页）
export function listPublishes(params) {
  return request({
    url: '/user/publish/list',
    method: 'get',
    params
  })
}

// 手动触发执行（用于定时发布场景：到期后由前端触发实际发布）
export function executePublish(id) {
  return request({
    url: `/user/publish/${id}/execute`,
    method: 'post'
  })
}

// 内容发布日历（获取指定月份所有已计划的发布流）
export function getCalendarEvents(year, month) {
  return request({
    url: '/user/publish/calendar',
    method: 'get',
    params: { year, month }
  })
}

// 改期（修改发布流的定时发布时间）
export function reschedulePublish(id, scheduledAt) {
  return request({
    url: `/user/publish/${id}/reschedule`,
    method: 'put',
    params: { scheduledAt }
  })
}

// 取消发布（仅尚未开始执行的发布流）
export function cancelPublish(id) {
  return request({
    url: `/user/publish/${id}/cancel`,
    method: 'post'
  })
}

// 暂停发布（pending -> paused）
export function pausePublish(id) {
  return request({
    url: `/user/publish/${id}/pause`,
    method: 'post'
  })
}

// 恢复发布（paused -> pending）
export function resumePublish(id) {
  return request({
    url: `/user/publish/${id}/resume`,
    method: 'post'
  })
}

// 复制发布流（返回新发布流ID）
export function copyPublish(id) {
  return request({
    url: `/user/publish/${id}/copy`,
    method: 'post'
  })
}
