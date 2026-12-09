<script setup>
import { ref, watch, computed, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Message } from '@element-plus/icons-vue'
import { useAuthStore } from '../store/auth'
import { userRegister, sendVerifyCode, verifyUserMfa } from '../api/auth'

const router = useRouter()
const authStore = useAuthStore()

/* ---------- 弹窗显隐 & Tab 同步 ---------- */
const visible = ref(authStore.authModalVisible)
const activeTab = ref(authStore.authModalTab)

watch(
  () => authStore.authModalVisible,
  (val) => {
    visible.value = val
  }
)
watch(
  () => authStore.authModalTab,
  (val) => {
    activeTab.value = val
  }
)
watch(visible, (val) => {
  if (!val && authStore.authModalVisible) {
    authStore.closeAuthModal()
  }
})
watch(activeTab, (val) => {
  authStore.authModalTab = val
})

/* ---------- 登录表单 ---------- */
const loginFormRef = ref(null)
const loginLoading = ref(false)
const loginForm = ref({ username: '', password: '' })
const loginRules = {
  username: [{ required: true, message: '请输入用户名或邮箱', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

/* ---------- A9 MFA 二次验证 ---------- */
const mfaVisible = ref(false)
const mfaLoading = ref(false)
const mfaCode = ref('')
const mfaToken = ref('')

const goForgotPassword = () => {
  // 保留 sessionStorage 中的目标页，忘记密码返回登录后仍可回跳
  authStore.closeAuthModal()
  router.push('/forgot-password')
}

// 优先后端/内存记录的跳转目标，其次读取 sessionStorage 持久化目标
const resolveRedirect = () => {
  let target = ''
  try {
    target = sessionStorage.getItem('auth_redirect') || ''
  } catch (e) {
    target = ''
  }
  if (!target) target = authStore.redirectAfterLogin || ''
  try {
    sessionStorage.removeItem('auth_redirect')
  } catch (e) {
    /* ignore */
  }
  authStore.redirectAfterLogin = null
  return target || '/home'
}

const afterLoginSuccess = () => {
  ElMessage.success('登录成功')
  const redirect = resolveRedirect()
  authStore.closeAuthModal()
  router.push(redirect)
}

const handleLogin = () => {
  loginFormRef.value.validate(async (valid) => {
    if (!valid) return
    loginLoading.value = true
    try {
      const data = await authStore.login({
        username: loginForm.value.username,
        password: loginForm.value.password
      })
      if (data && data.mfaRequired) {
        mfaToken.value = data.mfaToken
        mfaCode.value = ''
        mfaVisible.value = true
        return
      }
      afterLoginSuccess()
    } catch (e) {
      // 失败提示由 request 拦截器处理
    } finally {
      loginLoading.value = false
    }
  })
}

const handleMfaVerify = async () => {
  if (!mfaCode.value) {
    ElMessage.warning('请输入动态验证码')
    return
  }
  mfaLoading.value = true
  try {
    const data = await verifyUserMfa({ mfaToken: mfaToken.value, code: mfaCode.value })
    await authStore.finishLogin(data)
    mfaVisible.value = false
    afterLoginSuccess()
  } catch (e) {
    // 失败提示由 request 拦截器处理
  } finally {
    mfaLoading.value = false
  }
}

/* ---------- 注册表单 ---------- */
const registerFormRef = ref(null)
const registerLoading = ref(false)
const registerForm = ref({
  email: '',
  code: '',
  password: '',
  confirm: '',
  nickname: ''
})

const validateEmail = (rule, value, callback) => {
  if (!value) return callback(new Error('请输入邮箱'))
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) {
    return callback(new Error('邮箱格式不正确'))
  }
  callback()
}
const validateConfirm = (rule, value, callback) => {
  if (!value) return callback(new Error('请再次输入密码'))
  if (value !== registerForm.value.password) {
    return callback(new Error('两次输入的密码不一致'))
  }
  callback()
}
const registerRules = {
  email: [{ required: true, validator: validateEmail, trigger: 'blur' }],
  code: [{ required: true, message: '请输入验证码', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, message: '密码至少 8 位', trigger: 'blur' }
  ],
  confirm: [{ required: true, validator: validateConfirm, trigger: 'blur' }]
}

/* ---------- 验证码倒计时 ---------- */
const countdown = ref(0)
let timer = null
const sendDisabled = computed(() => countdown.value > 0 || !registerForm.value.email)
const sendText = computed(() => (countdown.value > 0 ? `${countdown.value}s 后重试` : '发送验证码'))

const handleSendCode = async () => {
  const email = registerForm.value.email
  if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    ElMessage.warning('请先输入正确的邮箱地址')
    return
  }
  try {
    await sendVerifyCode(email, 'register')
    ElMessage.success('验证码已发送至邮箱')
    countdown.value = 60
    timer = setInterval(() => {
      countdown.value--
      if (countdown.value <= 0) {
        clearInterval(timer)
        timer = null
      }
    }, 1000)
  } catch (e) {
    // 失败提示由 request 拦截器处理
  }
}

const handleRegister = () => {
  registerFormRef.value.validate(async (valid) => {
    if (!valid) return
    registerLoading.value = true
    try {
      await userRegister({
        email: registerForm.value.email,
        code: registerForm.value.code,
        password: registerForm.value.password,
        nickname: registerForm.value.nickname || undefined
      })
      ElMessage.success('注册成功，正在自动登录...')
      await authStore.login({
        username: registerForm.value.email,
        password: registerForm.value.password
      })
      const redirect = resolveRedirect()
      authStore.closeAuthModal()
      router.push(redirect)
    } catch (e) {
      // 失败提示由 request 拦截器处理
    } finally {
      registerLoading.value = false
    }
  })
}

onUnmounted(() => {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
})
</script>

<template>
  <el-dialog
    v-model="visible"
    width="min(440px, 94vw)"
    :close-on-click-modal="true"
    align-center
    :show-close="true"
    class="auth-modal"
  >
    <div class="auth-modal-body">
      <div class="auth-brand">
        <span class="auth-brand-mark">M</span>
        <span class="auth-brand-text">MarketGen AI</span>
      </div>

      <el-tabs v-model="activeTab" class="auth-tabs">
        <!-- 登录 Tab -->
        <el-tab-pane label="登录" name="login">
          <el-form
            ref="loginFormRef"
            :model="loginForm"
            :rules="loginRules"
            size="large"
            @keyup.enter="handleLogin"
          >
            <el-form-item prop="username">
              <el-input
                v-model="loginForm.username"
                placeholder="用户名 / 邮箱"
                clearable
                :prefix-icon="User"
              />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="loginForm.password"
                type="password"
                show-password
                placeholder="密码"
                :prefix-icon="Lock"
              />
            </el-form-item>
            <el-form-item>
              <el-button
                type="primary"
                class="auth-submit-btn"
                :loading="loginLoading"
                @click="handleLogin"
              >
                登 录
              </el-button>
            </el-form-item>
          </el-form>
          <div class="auth-switch">
            没有账号？<span class="auth-switch-link" @click="activeTab = 'register'">立即注册</span>
            <span class="auth-forgot-link" @click="goForgotPassword">忘记密码？</span>
          </div>
        </el-tab-pane>

        <!-- 注册 Tab -->
        <el-tab-pane label="注册" name="register">
          <el-form
            ref="registerFormRef"
            :model="registerForm"
            :rules="registerRules"
            size="large"
            @keyup.enter="handleRegister"
          >
            <el-form-item prop="email">
              <el-input
                v-model="registerForm.email"
                placeholder="邮箱"
                clearable
                :prefix-icon="Message"
              />
            </el-form-item>
            <el-form-item prop="code">
              <div class="code-row">
                <el-input v-model="registerForm.code" placeholder="验证码" clearable />
                <el-button class="send-code-btn" :disabled="sendDisabled" @click="handleSendCode">
                  {{ sendText }}
                </el-button>
              </div>
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="registerForm.password"
                type="password"
                show-password
                placeholder="密码（至少 8 位）"
                :prefix-icon="Lock"
              />
            </el-form-item>
            <el-form-item prop="confirm">
              <el-input
                v-model="registerForm.confirm"
                type="password"
                show-password
                placeholder="确认密码"
                :prefix-icon="Lock"
              />
            </el-form-item>
            <el-form-item prop="nickname">
              <el-input
                v-model="registerForm.nickname"
                placeholder="昵称（选填）"
                clearable
                :prefix-icon="User"
              />
            </el-form-item>
            <el-form-item>
              <el-button
                type="primary"
                class="auth-submit-btn"
                :loading="registerLoading"
                @click="handleRegister"
              >
                注 册
              </el-button>
            </el-form-item>
          </el-form>
          <div class="auth-switch">
            已有账号？<span class="auth-switch-link" @click="activeTab = 'login'">立即登录</span>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </el-dialog>

  <!-- A9 MFA 二次验证 -->
  <el-dialog v-model="mfaVisible" title="两步验证" width="min(380px, 94vw)" align-center>
    <p class="mfa-tip">该账号已启用 MFA，请输入身份验证器中的 6 位动态验证码。</p>
    <el-input
      v-model="mfaCode"
      placeholder="6 位动态验证码"
      maxlength="6"
      clearable
      @keyup.enter="handleMfaVerify"
    />
    <template #footer>
      <el-button @click="mfaVisible = false">取消</el-button>
      <el-button type="primary" :loading="mfaLoading" @click="handleMfaVerify">验证</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.auth-modal :deep(.el-dialog) {
  border-radius: 16px !important;
  overflow: hidden;
}

.auth-modal :deep(.el-dialog__header) {
  display: none;
}

.auth-modal :deep(.el-dialog__body) {
  padding: 32px;
}

.auth-modal-body {
  width: 100%;
}

.auth-forgot-link {
  margin-left: 12px;
  color: var(--ds-text-secondary, #909399);
  cursor: pointer;
}

.auth-forgot-link:hover {
  color: var(--ds-primary, #c8a063);
}

.mfa-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--ds-text-secondary, #909399);
  line-height: 1.6;
}

/* ---------- 品牌标识 ---------- */
.auth-brand {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-bottom: 20px;
}

.auth-brand-mark {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: #1a1814;
  color: var(--ds-primary);
  font-family: var(--ds-font-display);
  font-size: 19px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  letter-spacing: -0.02em;
}

.auth-brand-text {
  font-family: var(--ds-font-display);
  font-size: 19px;
  font-weight: 700;
  color: var(--ds-text);
  letter-spacing: -0.015em;
}

/* ---------- Tabs 居中 ---------- */
.auth-tabs :deep(.el-tabs__header) {
  margin: 0 0 24px;
}

.auth-tabs :deep(.el-tabs__nav) {
  width: 100%;
  display: flex;
}

.auth-tabs :deep(.el-tabs__item) {
  flex: 1;
  text-align: center;
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  padding: 0;
  height: 42px;
  line-height: 42px;
  transition: var(--ds-transition);
}

.auth-tabs :deep(.el-tabs__item.is-active) {
  color: var(--ds-text);
}

.auth-tabs :deep(.el-tabs__active-bar) {
  background: var(--ds-primary);
  height: 3px;
  border-radius: 2px;
}

/* ---------- 表单输入框 ---------- */
.auth-modal :deep(.el-input__wrapper) {
  min-height: 44px;
  border-radius: 10px !important;
}

/* ---------- 验证码行 ---------- */
.code-row {
  display: flex;
  gap: 10px;
  width: 100%;
}

.code-row .el-input {
  flex: 1;
}

.send-code-btn {
  flex-shrink: 0;
  height: 44px;
  padding: 0 14px;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

/* ---------- 提交按钮 ---------- */
.auth-submit-btn {
  width: 100%;
  height: 44px;
  font-size: 15px;
  font-weight: 700;
  border: none !important;
  border-radius: 10px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  box-shadow: 0 8px 22px -10px rgba(212, 168, 87, 0.7);
  transition: var(--ds-transition);
}

.auth-submit-btn:hover {
  background: linear-gradient(135deg, var(--ds-primary-light), var(--ds-primary)) !important;
  box-shadow: 0 12px 28px -10px rgba(212, 168, 87, 0.8);
  transform: translateY(-1px);
}

/* ---------- Tab 切换链接 ---------- */
.auth-switch {
  text-align: center;
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin-top: 4px;
}

.auth-switch-link {
  color: var(--ds-primary);
  font-weight: 600;
  cursor: pointer;
  transition: var(--ds-transition);
}

.auth-switch-link:hover {
  color: var(--ds-primary-dark);
}
</style>
