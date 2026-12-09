import { defineStore } from 'pinia'
import { userLogin, getUserMe, getFeaturePermissions, getPlatformPermissions } from '../api/auth'
import { track } from '../utils/track'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('user_token') || '',
    userInfo: null,
    platformPermissions: [],
    featurePermissions: [],
    authModalVisible: false,
    authModalTab: 'login',
    redirectAfterLogin: null
  }),
  getters: {
    isLoggedIn: (state) => !!state.token,
    nickname: (state) => (state.userInfo ? state.userInfo.nickname : ''),
    permissions: (state) => (state.userInfo ? state.userInfo.permissions || [] : []),
    // 导航、页面与按钮统一使用这一份权限集合，避免三套数据源判断不一致
    allPermissions: (state) =>
      Array.from(
        new Set([
          ...((state.userInfo && state.userInfo.permissions) || []),
          ...(state.featurePermissions || [])
        ])
      )
  },
  actions: {
    async login(payload) {
      const data = await userLogin(payload)
      // A9 已启用 MFA 时后端只返回 mfaToken，需二次验证后再签发正式令牌
      if (!data || !data.token) {
        return data
      }
      await this.finishLogin(data)
      return data
    },
    async finishLogin(data) {
      this.token = data.token
      localStorage.setItem('user_token', data.token)
      this.userInfo = null
      // 用户信息与功能权限并行加载，减少登录后等待
      await Promise.all([this.fetchMe(), this.fetchFeaturePermissions()])
      track('login_success')
      return data
    },
    async fetchMe() {
      const data = await getUserMe()
      this.userInfo = data
      return data
    },
    async fetchPlatformPermissions() {
      const data = await getPlatformPermissions()
      this.platformPermissions = data || []
      return this.platformPermissions
    },
    async fetchFeaturePermissions() {
      const data = await getFeaturePermissions()
      this.featurePermissions = data || []
      return this.featurePermissions
    },
    logout() {
      this.token = ''
      this.userInfo = null
      this.platformPermissions = []
      this.featurePermissions = []
      localStorage.removeItem('user_token')
    },
    openAuthModal(tab = 'login', redirectPath = null) {
      this.authModalTab = tab
      if (redirectPath) {
        this.redirectAfterLogin = redirectPath
        // 持久化目标页：关闭弹窗或走忘记密码流程后仍能回到原页面
        try {
          sessionStorage.setItem('auth_redirect', redirectPath)
        } catch (e) {
          /* sessionStorage 不可用时仅内存保存 */
        }
      }
      this.authModalVisible = true
    },
    closeAuthModal() {
      this.authModalVisible = false
      this.redirectAfterLogin = null
    }
  }
})
