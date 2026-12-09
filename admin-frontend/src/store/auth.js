import { defineStore } from 'pinia'
import { ref } from 'vue'
import { adminLogin, getAdminMe } from '../api/auth'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('admin_token') || '')
  const adminInfo = ref(null)

  function setToken(t) {
    token.value = t
    if (t) {
      localStorage.setItem('admin_token', t)
    } else {
      localStorage.removeItem('admin_token')
    }
  }

  async function login(payload) {
    const res = await adminLogin(payload)
    const data = res.data
    setToken(data.token)
    adminInfo.value = {
      id: data.userId,
      username: data.username,
      nickname: data.nickname,
      role: data.role,
      permissions: data.permissions || []
    }
    return res
  }

  async function fetchMe() {
    const res = await getAdminMe()
    const data = res.data
    adminInfo.value = {
      id: data.id,
      username: data.username,
      nickname: data.nickname,
      status: data.status,
      permissions: data.permissions || []
    }
    return res
  }

  function logout() {
    setToken('')
    adminInfo.value = null
  }

  const hasPermission = (code) => {
    const perms = adminInfo.value?.permissions || []
    return perms.includes(code)
  }

  const hasAnyPermission = (codes) => {
    const perms = adminInfo.value?.permissions || []
    return codes.some((c) => perms.includes(c))
  }

  return { token, adminInfo, login, fetchMe, logout, setToken, hasPermission, hasAnyPermission }
})
