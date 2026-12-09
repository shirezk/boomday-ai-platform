import { useAuthStore } from '../store/auth'

export const permission = {
  mounted(el, binding) {
    const authStore = useAuthStore()
    const code = binding.value
    if (code && !authStore.hasPermission(code)) {
      el.parentNode && el.parentNode.removeChild(el)
    }
  }
}

export const permissionAny = {
  mounted(el, binding) {
    const authStore = useAuthStore()
    const codes = binding.value || []
    if (codes.length > 0 && !authStore.hasAnyPermission(codes)) {
      el.parentNode && el.parentNode.removeChild(el)
    }
  }
}
