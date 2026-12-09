<script setup>
import { computed, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { forgotPassword, resetPassword } from '../api/auth'

const router = useRouter()

const step = ref(1)
const sending = ref(false)
const resetting = ref(false)
const countdown = ref(0)
let timer = null

const form = reactive({
  email: '',
  code: '',
  newPassword: '',
  confirm: ''
})

const emailValid = computed(() => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email))
const sendText = computed(() => (countdown.value > 0 ? `${countdown.value}s 后重试` : '发送验证码'))

async function handleSendCode() {
  if (!emailValid.value) {
    ElMessage.warning('请输入正确的邮箱地址')
    return
  }
  sending.value = true
  try {
    await forgotPassword(form.email)
    ElMessage.success('若该邮箱已注册，验证码已发送')
    step.value = 2
    countdown.value = 60
    timer = setInterval(() => {
      countdown.value--
      if (countdown.value <= 0) {
        clearInterval(timer)
        timer = null
      }
    }, 1000)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '发送失败，请稍后重试')
    }
  } finally {
    sending.value = false
  }
}

async function handleReset() {
  if (!form.code) {
    ElMessage.warning('请输入验证码')
    return
  }
  if (!form.newPassword || form.newPassword.length < 8) {
    ElMessage.warning('新密码至少 8 位')
    return
  }
  if (form.newPassword !== form.confirm) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  resetting.value = true
  try {
    await resetPassword({
      email: form.email,
      code: form.code,
      newPassword: form.newPassword
    })
    ElMessage.success('密码已重置，请使用新密码登录')
    router.replace('/login')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '重置失败，请稍后重试')
    }
  } finally {
    resetting.value = false
  }
}

onUnmounted(() => {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
})
</script>

<template>
  <div class="forgot-page">
    <div class="forgot-card">
      <h2 class="forgot-title">找回密码</h2>
      <p class="forgot-sub">通过注册邮箱验证身份后重置密码</p>

      <el-steps :active="step - 1" simple class="forgot-steps">
        <el-step title="验证邮箱" />
        <el-step title="重置密码" />
      </el-steps>

      <div v-if="step === 1" class="forgot-body">
        <el-input v-model="form.email" placeholder="注册邮箱" size="large" clearable />
        <el-button
          type="primary"
          size="large"
          class="forgot-btn"
          :loading="sending"
          :disabled="countdown > 0"
          @click="handleSendCode"
        >
          {{ sendText }}
        </el-button>
      </div>

      <div v-else class="forgot-body">
        <el-input v-model="form.code" placeholder="邮箱验证码" size="large" clearable />
        <el-input
          v-model="form.newPassword"
          type="password"
          show-password
          placeholder="新密码（至少 6 位）"
          size="large"
        />
        <el-input
          v-model="form.confirm"
          type="password"
          show-password
          placeholder="确认新密码"
          size="large"
        />
        <el-button
          type="primary"
          size="large"
          class="forgot-btn"
          :loading="resetting"
          @click="handleReset"
        >
          重置密码
        </el-button>
        <div class="forgot-resend">
          没收到验证码？
          <span class="forgot-link" @click="handleSendCode">{{ sendText }}</span>
        </div>
      </div>

      <div class="forgot-back">
        <span class="forgot-link" @click="router.replace('/login')">返回登录</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.forgot-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ds-bg-page, #f6f3ee);
  padding: 24px;
  box-sizing: border-box;
}
.forgot-card {
  width: 420px;
  max-width: 100%;
  background: #fff;
  border-radius: 16px;
  padding: 32px;
  box-shadow: 0 12px 40px rgba(0, 0, 0, 0.08);
}
.forgot-title {
  margin: 0 0 6px;
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text, #2b2b2b);
}
.forgot-sub {
  margin: 0 0 20px;
  font-size: 13px;
  color: var(--ds-text-secondary, #909399);
}
.forgot-steps {
  margin-bottom: 20px;
}
.forgot-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.forgot-btn {
  width: 100%;
  margin-top: 4px;
}
.forgot-resend {
  font-size: 13px;
  color: var(--ds-text-secondary, #909399);
  text-align: center;
}
.forgot-back {
  margin-top: 20px;
  text-align: center;
}
.forgot-link {
  color: var(--ds-primary, #c8a063);
  cursor: pointer;
}
</style>
