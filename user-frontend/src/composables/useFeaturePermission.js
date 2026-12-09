import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '../store/auth'

/**
 * 功能权限组合式函数
 * - hasFeature(code): 仅判断当前用户是否拥有指定功能权限码，未登录返回 false（不弹窗）
 * - requireFeature(code, actionName): 校验权限，无权限时弹窗提示并可直接去升级
 *   未登录 -> 触发 AuthModal 登录弹窗
 *   已登录无权限 -> 弹窗提示升级会员，确认后跳转会员升级页
 *   返回 true 表示有权限，false 表示无权限（已弹窗）
 *
 * 权限来源统一为 authStore.allPermissions（用户权限 + 功能权限合并），
 * 与顶部导航、快捷侧栏使用同一份数据，避免出现「菜单全亮、进页才被拦」。
 */
/**
 * 功能码到权限码的统一映射。
 * 页面调用 requireFeature 时传的是功能码，而 sys_permission 中登记的是权限码，
 * 两侧命名不一致会导致付费用户被误判为无权限，这里集中维护唯一映射。
 */
const FEATURE_PERMISSION_MAP = {
  'marketing:generate': 'user:marketing',
  'image:generate': 'user:ai_image',
  'video:generate': 'user:ai_video',
  'video:agent': 'user:ai_video',
  'video:script': 'user:video_script',
  code_generate: 'user:code_generator',
  code_review: 'user:code_reviewer',
  security_audit: 'user:security_audit',
  document_generate: 'user:office_document',
  office_meeting_transcribe: 'user:office_meeting',
  office_meeting_summary: 'user:office_meeting',
  office_meeting_todos: 'user:office_meeting',
  office_ppt: 'user:office_ppt',
  canvas_animate: 'user:canvas_animate',
  voice_asr: 'user:voice:asr',
  voice_tts: 'user:voice:tts',
  'chatbot:chat': 'chatbot:use',
  data_query: 'data:use',
  data_optimize: 'data:use',
  data_security_audit: 'data:use',
  db_design_generate: 'data:use',
  ai_agent_chat: 'aiagent:use',
  task_breakdown: 'aitoearn:use',
  'marketing:publish': 'aitoearn:use',
  video_ad_agent: 'user:video_script',
  image_prompt_generate: 'user:ai_image',
  content_optimize: 'user:marketing',
  'ecommerce:ai_write': 'user:ecommerce:product_set',
  prd_generate: 'user:office_document',
  translate_text: 'user:translate_text',
  translate_document: 'user:translate_document',
  audit_text: 'user:audit_text',
  audit_image: 'user:audit_image'
}

export function resolveFeaturePermission(code) {
  if (!code) return ''
  return FEATURE_PERMISSION_MAP[code] || code
}

export function useFeaturePermission() {
  const authStore = useAuthStore()
  const router = useRouter()

  // 内部: 判断用户权限码列表是否包含指定 code（先映射为权限码，再兼容 user: 前缀）
  const matchPermission = (codes, code) => {
    if (!codes || codes.length === 0) return false
    const permissionCode = resolveFeaturePermission(code)
    if (codes.includes(permissionCode)) return true
    // 若映射结果不是权限码（无 user: 前缀），尝试补前缀再匹配
    if (!permissionCode.startsWith('user:') && codes.includes('user:' + permissionCode)) return true
    // 兼容调用方直接传权限码的情况
    return code !== permissionCode && codes.includes(code)
  }

  // 检查当前用户是否拥有指定功能权限码
  // 未登录返回 false（不弹窗，只做判断）
  const hasFeature = (code) => {
    if (!authStore.isLoggedIn) return false
    return matchPermission(authStore.allPermissions, code)
  }

  // 校验权限，无权限时弹窗提示，支持一键去升级
  const requireFeature = (code, actionName) => {
    if (!authStore.isLoggedIn) {
      authStore.openAuthModal && authStore.openAuthModal('login')
      return false
    }
    if (!matchPermission(authStore.allPermissions, code)) {
      const label = actionName ? `「${actionName}」` : '该功能'
      ElMessageBox.confirm(`${label}需要更高等级会员，是否前往升级？`, '权限提示', {
        confirmButtonText: '去升级',
        cancelButtonText: '暂不',
        type: 'warning'
      })
        .then(() => router.push('/membership/upgrade'))
        .catch(() => {})
      return false
    }
    return true
  }

  return { hasFeature, requireFeature }
}
