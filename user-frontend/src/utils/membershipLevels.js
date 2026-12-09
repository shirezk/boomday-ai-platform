/**
 * 会员等级统一字典：与后端 memberships 表的 name 保持一致，
 * 页面展示统一从这里取，避免 Pro / 专业版 / Pro+ 等多套写法。
 */
export const MEMBERSHIP_LEVELS = [
  { level: 1, code: 'free', name: '免费版', short: '免费版' },
  { level: 2, code: 'pro', name: 'Pro', short: 'Pro' },
  { level: 3, code: 'pro_plus', name: 'Pro+', short: 'Pro+' },
  { level: 4, code: 'ultra', name: 'Ultra', short: 'Ultra' }
]

const LEVEL_MAP = MEMBERSHIP_LEVELS.reduce((map, item) => {
  map[item.level] = item
  return map
}, {})

export function membershipLevelName(level, fallback = '免费版') {
  const item = LEVEL_MAP[Number(level)]
  return item ? item.name : fallback
}

export function membershipLevelShortName(level, fallback = '免费版') {
  const item = LEVEL_MAP[Number(level)]
  return item ? item.short : fallback
}
