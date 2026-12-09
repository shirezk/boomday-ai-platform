import { defineStore } from 'pinia'
import { ref } from 'vue'
import { adminLogin as apiAdminLogin, getAdminMe } from '../api/auth'

export const useStore = defineStore('main', () => {
  const token = ref(localStorage.getItem('admin_token') || '')
  const admin = ref(null)

  function setToken(t) {
    token.value = t
    if (t) {
      localStorage.setItem('admin_token', t)
    } else {
      localStorage.removeItem('admin_token')
    }
  }

  async function adminLogin(payload) {
    const res = await apiAdminLogin(payload)
    const data = res.data
    setToken(data.token)
    admin.value = {
      id: data.userId,
      username: data.username,
      nickname: data.nickname,
      role: data.role
    }
    return res
  }

  async function fetchMe() {
    const res = await getAdminMe()
    const data = res.data
    admin.value = {
      id: data.id,
      username: data.username,
      nickname: data.nickname,
      status: data.status
    }
    return res
  }

  function logout() {
    setToken('')
    admin.value = null
  }

  return { token, admin, adminLogin, fetchMe, logout, setToken }
})
