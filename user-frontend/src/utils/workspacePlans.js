// 工作空间套餐与个人会员等级是两套体系，这里仅负责空间套餐编码的中文展示
export const WORKSPACE_PLAN_NAMES = {
  free: '免费版',
  pro: '专业版',
  team: '团队版',
  enterprise: '企业版'
}

export function workspacePlanLabel(code) {
  const key = String(code || '').trim()
  if (!key) return '免费版'
  return WORKSPACE_PLAN_NAMES[key] || key
}
