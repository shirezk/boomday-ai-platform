<script setup>
import { ref } from 'vue'
import { useAuthStore } from '../store/auth'
import { adminLogin } from '../api/auth'
import { totpSetup, totpVerify, totpBindAndLogin } from '../api/totp'
import { ElMessage } from 'element-plus'
import { User, Lock, Key, Iphone, ArrowLeft } from '@element-plus/icons-vue'

const store = useAuthStore()

const formRef = ref(null)
const form = ref({ username: '', password: '' })
const loading = ref(false)

const loginStep = ref('login')
const mfaToken = ref('')
const totpCode = ref('')
const bindSecret = ref('')
const qrCodeUrl = ref('')
const bindTotpCode = ref('')

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 4, message: '密码长度不能少于4位', trigger: 'blur' }
  ]
}

const onSubmit = async () => {
  try {
    await formRef.value.validate()
    loading.value = true
    const res = await adminLogin(form.value)
    const data = res.data
    if (data.totpBindRequired) {
      mfaToken.value = data.mfaToken
      loginStep.value = 'bind'
      await loadQrCode()
    } else if (data.mfaRequired) {
      mfaToken.value = data.mfaToken
      loginStep.value = 'verify'
    } else if (data.token) {
      store.setToken(data.token)
      store.adminInfo = {
        id: data.userId,
        username: data.username,
        nickname: data.nickname,
        role: data.role,
        permissions: data.permissions || []
      }
      window.location.href = '/dashboard'
    }
  } catch (e) {
    console.error('Login failed', e)
  } finally {
    loading.value = false
  }
}

const loadQrCode = async () => {
  try {
    const res = await totpSetup({ mfaToken: mfaToken.value })
    bindSecret.value = res.data.secret
    qrCodeUrl.value = res.data.qrCode
  } catch (e) {
    ElMessage.error('获取二维码失败')
  }
}

const onVerify = async () => {
  if (!totpCode.value || totpCode.value.trim().length !== 6) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  loading.value = true
  try {
    const res = await totpVerify({
      mfaToken: mfaToken.value,
      totpCode: totpCode.value.trim()
    })
    const data = res.data
    if (data.token) {
      store.setToken(data.token)
      store.adminInfo = {
        id: data.userId,
        username: data.username,
        nickname: data.nickname,
        role: data.role,
        permissions: data.permissions || []
      }
      window.location.href = '/dashboard'
    }
  } catch (e) {
    console.error('Verify failed', e)
  } finally {
    loading.value = false
  }
}

const onBind = async () => {
  if (!bindTotpCode.value || bindTotpCode.value.trim().length !== 6) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  loading.value = true
  try {
    const res = await totpBindAndLogin({
      mfaToken: mfaToken.value,
      secret: bindSecret.value,
      totpCode: bindTotpCode.value.trim()
    })
    const data = res.data
    if (data.token) {
      store.setToken(data.token)
      store.adminInfo = {
        id: data.userId,
        username: data.username,
        nickname: data.nickname,
        role: data.role,
        permissions: data.permissions || []
      }
      window.location.href = '/dashboard'
    }
  } catch (e) {
    console.error('Bind failed', e)
  } finally {
    loading.value = false
  }
}

const backToLogin = () => {
  loginStep.value = 'login'
  mfaToken.value = ''
  totpCode.value = ''
  bindSecret.value = ''
  qrCodeUrl.value = ''
  bindTotpCode.value = ''
}
</script>

<template>
  <div class="login-page">
    <div class="login-bg">
      <div class="bg-texture"></div>
      <div class="bg-line line-1"></div>
      <div class="bg-line line-2"></div>
      <div class="bg-line line-3"></div>
    </div>

    <div class="login-wrap">
      <header class="login-header">
        <div class="brand">
          <span class="brand-mark">M</span>
          <span class="brand-name">MARKETGEN</span>
        </div>
        <span class="header-meta"> <em>ADMIN JOURNAL</em> · 2026 </span>
      </header>

      <main class="login-main">
        <div class="login-left">
          <div class="left-content">
            <h1 class="hero-title">
              内容<span class="accent">即</span><br />
              <em>生意本身。</em>
            </h1>
            <p class="hero-desc">
              MarketGen 是 AI 驱动的内容营销平台， 帮助品牌主和运营团队以更高效的方式
              生产、分发并追踪高质量营销内容。
            </p>
            <div class="feature-list">
              <div class="feature-item">
                <span class="feature-num">01</span>
                <span class="feature-text">全链路 AI 内容生成</span>
              </div>
              <div class="feature-item">
                <span class="feature-num">02</span>
                <span class="feature-text">多平台任务协同管理</span>
              </div>
              <div class="feature-item">
                <span class="feature-num">03</span>
                <span class="feature-text">精细化数据运营分析</span>
              </div>
            </div>
          </div>
          <footer class="left-footer">
            <span class="copyright">© 2026 MarketGen.</span>
            <span class="sep">—</span>
            <span class="tagline">AI 内容管理平台</span>
          </footer>
        </div>

        <div class="login-right">
          <div class="form-card">
            <div class="card-top">
              <span class="card-eyebrow">
                <span class="dot"></span>
                SYSTEM ACCESS
              </span>
              <h2 class="card-title">
                {{
                  loginStep === 'login'
                    ? '管理后台入口'
                    : loginStep === 'verify'
                      ? '二次验证'
                      : '设备绑定'
                }}
              </h2>
              <p v-if="loginStep === 'login'" class="card-sub">
                请输入您的管理员凭证以访问控制台。
              </p>
              <p v-else-if="loginStep === 'verify'" class="card-sub">
                请输入 Google Authenticator 中的 6 位验证码。
              </p>
              <p v-else class="card-sub">首次登录，请扫描二维码绑定验证器。</p>
            </div>

            <div class="card-rule">
              <div class="rule-red"></div>
            </div>

            <!-- 步骤1: 账号密码登录 -->
            <el-form
              v-if="loginStep === 'login'"
              ref="formRef"
              :model="form"
              :rules="rules"
              class="login-form"
              @keyup.enter="onSubmit"
            >
              <div class="form-group">
                <label class="form-label">用户名 <span class="req">*</span></label>
                <el-form-item prop="username" class="form-item">
                  <el-input
                    v-model="form.username"
                    placeholder="请输入用户名"
                    size="large"
                    clearable
                  >
                    <template #prefix
                      ><el-icon><User /></el-icon
                    ></template>
                  </el-input>
                </el-form-item>
              </div>
              <div class="form-group">
                <label class="form-label">密码 <span class="req">*</span></label>
                <el-form-item prop="password" class="form-item">
                  <el-input
                    v-model="form.password"
                    type="password"
                    placeholder="请输入密码"
                    size="large"
                    show-password
                  >
                    <template #prefix
                      ><el-icon><Lock /></el-icon
                    ></template>
                  </el-input>
                </el-form-item>
              </div>
              <el-button
                type="primary"
                size="large"
                class="login-btn"
                :loading="loading"
                @click="onSubmit"
              >
                进入控制台
              </el-button>
            </el-form>

            <!-- 步骤2: MFA验证码验证 -->
            <div v-else-if="loginStep === 'verify'" class="mfa-step">
              <div class="mfa-icon">
                <el-icon :size="28"><Lock /></el-icon>
              </div>
              <el-input
                v-model="totpCode"
                placeholder="6 位验证码"
                size="large"
                maxlength="6"
                class="totp-input"
                @keyup.enter="onVerify"
              >
                <template #prefix
                  ><el-icon><Key /></el-icon
                ></template>
              </el-input>
              <el-button
                type="primary"
                size="large"
                class="login-btn"
                :loading="loading"
                @click="onVerify"
              >
                验证并登录
              </el-button>
              <button class="back-link" @click="backToLogin">
                <el-icon><ArrowLeft /></el-icon>
                返回登录
              </button>
            </div>

            <!-- 步骤3: 首次绑定TOTP -->
            <div v-else-if="loginStep === 'bind'" class="mfa-step">
              <div class="mfa-icon bind">
                <el-icon :size="28"><Iphone /></el-icon>
              </div>
              <div v-if="qrCodeUrl" class="qr-box">
                <img :src="qrCodeUrl" alt="QR Code" class="qr-img" />
              </div>
              <div class="secret-box">
                <span class="secret-label">无法扫码？手动输入密钥</span>
                <code class="secret-code">{{ bindSecret }}</code>
              </div>
              <el-input
                v-model="bindTotpCode"
                placeholder="输入 App 上显示的 6 位验证码"
                size="large"
                maxlength="6"
                class="totp-input"
                @keyup.enter="onBind"
              >
                <template #prefix
                  ><el-icon><Key /></el-icon
                ></template>
              </el-input>
              <el-button
                type="primary"
                size="large"
                class="login-btn"
                :loading="loading"
                @click="onBind"
              >
                绑定并登录
              </el-button>
              <button class="back-link" @click="backToLogin">
                <el-icon><ArrowLeft /></el-icon>
                返回登录
              </button>
            </div>
          </div>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  min-height: 100vh;
  background: var(--ds-bg);
  overflow: hidden;
}

.login-bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.bg-texture {
  position: absolute;
  inset: 0;
  background: radial-gradient(60% 55% at 12% 8%, rgba(212, 168, 87, 0.12), transparent 60%),
    radial-gradient(50% 50% at 92% 4%, rgba(184, 144, 66, 0.1), transparent 62%),
    radial-gradient(48% 60% at 82% 92%, rgba(212, 168, 87, 0.08), transparent 60%);
}

.bg-line {
  position: absolute;
  width: 1px;
  background: var(--ds-border-light);
}

.line-1 {
  left: 35%;
  top: 0;
  height: 100%;
  opacity: 0.5;
}

.line-2 {
  left: 65%;
  top: 0;
  height: 100%;
  opacity: 0.5;
}

.line-3 {
  display: none;
}

.login-wrap {
  position: relative;
  z-index: 1;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  max-width: 1400px;
  margin: 0 auto;
  padding: 0 48px;
}

.login-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 28px 0;
  border-bottom: 1px solid var(--ds-border-light);
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-mark {
  width: 40px;
  height: 40px;
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  font-style: normal;
  border-radius: 12px;
  box-shadow: 0 4px 14px rgba(212, 168, 87, 0.35);
}

.brand-name {
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 800;
  color: var(--ds-text);
  letter-spacing: 0.12em;
}

.header-meta {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.05em;
}

.header-meta em {
  font-style: normal;
  color: var(--ds-text-secondary);
}

.login-main {
  flex: 1;
  display: grid;
  grid-template-columns: 1fr 420px;
  gap: 80px;
  align-items: center;
  padding: 60px 0;
}

/* ========== Left Column ========== */
.login-left {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  height: 100%;
  min-height: 400px;
}

.left-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.issue-tag {
  display: inline-flex;
  align-items: center;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.2em;
  color: var(--ds-primary);
  margin-bottom: 24px;
  font-family: var(--ds-font-display);
}

.hero-title {
  font-family: var(--ds-font-display);
  font-size: 56px;
  font-weight: 700;
  color: var(--ds-text);
  line-height: 1.05;
  margin: 0 0 28px 0;
  letter-spacing: -0.03em;
}

.hero-title .accent {
  color: var(--ds-primary);
  font-style: normal;
  font-weight: 500;
}

.hero-title em {
  font-style: normal;
  color: var(--ds-text-secondary);
  font-weight: 500;
}

.hero-desc {
  font-size: 14px;
  color: var(--ds-text-secondary);
  line-height: 1.8;
  margin: 0 0 36px 0;
  max-width: 440px;
  font-family: var(--ds-font-body);
}

.feature-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.feature-item {
  display: flex;
  align-items: center;
  gap: 16px;
}

.feature-num {
  font-size: 11px;
  font-weight: 700;
  color: var(--ds-primary);
  font-family: var(--ds-font-display);
  font-style: normal;
  letter-spacing: 0.05em;
  min-width: 24px;
}

.feature-text {
  font-size: 14px;
  color: var(--ds-text);
  font-weight: 500;
  font-family: var(--ds-font-display);
}

.left-footer {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-top: 40px;
  border-top: 1px solid var(--ds-border-light);
}

.copyright {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.sep {
  color: var(--ds-border);
}

.tagline {
  font-size: 10px;
  color: var(--ds-text-tertiary);
  font-style: normal;
  letter-spacing: 0.1em;
}

/* ========== Right Column - Form ========== */
.login-right {
  display: flex;
  align-items: center;
  justify-content: center;
}

.form-card {
  width: 100%;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  padding: 40px 36px;
  position: relative;
  border-radius: var(--ds-radius-lg);
  box-shadow: var(--ds-shadow-float);
}

.card-top {
  margin-bottom: 24px;
}

.card-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 10px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.15em;
  margin-bottom: 10px;
  text-transform: none;
}

.card-eyebrow .dot {
  width: 5px;
  height: 5px;
  background: var(--ds-primary);
  border-radius: 50%;
}

.card-title {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px 0;
  letter-spacing: -0.01em;
}

.card-sub {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin: 0;
  font-style: normal;
  line-height: 1.6;
}

.card-rule {
  margin-bottom: 28px;
}

.rule-red {
  width: 56px;
  height: 3px;
  background: linear-gradient(90deg, var(--ds-primary) 0%, var(--ds-primary-light) 100%);
  border-radius: 3px;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 0;
}

.form-group {
  margin-bottom: 20px;
}

.form-label {
  display: block;
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
  letter-spacing: 0.05em;
  font-family: var(--ds-font-display);
}

.form-label .req {
  color: var(--ds-primary);
  margin-left: 2px;
}

.form-item {
  margin-bottom: 0 !important;
}

.login-btn {
  width: 100%;
  height: 46px !important;
  font-weight: 600 !important;
  margin-top: 28px !important;
  font-family: var(--ds-font-display) !important;
  letter-spacing: 0.05em;
}

.mfa-step {
  text-align: center;
}

.mfa-icon {
  width: 60px;
  height: 60px;
  margin: 0 auto 24px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.12) 0%, rgba(212, 168, 87, 0.06) 100%);
  border: 1px solid rgba(212, 168, 87, 0.2);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ds-primary);
  border-radius: 16px;
}

.mfa-icon.bind {
  margin-bottom: 16px;
}

.totp-input {
  margin-bottom: 8px;
}

.totp-input :deep(.el-input__wrapper) {
  letter-spacing: 8px;
  text-align: center;
  font-weight: 600;
  font-size: 18px;
}

.qr-box {
  display: flex;
  justify-content: center;
  margin-bottom: 16px;
}

.qr-img {
  width: 160px;
  height: 160px;
  border: 1px solid var(--ds-border);
  padding: 8px;
  background: #fff;
  border-radius: var(--ds-radius);
}

.secret-box {
  margin-bottom: 20px;
  padding: 14px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border-light);
  text-align: left;
  border-radius: var(--ds-radius-sm);
}

.secret-label {
  display: block;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-bottom: 6px;
  font-style: normal;
}

.secret-code {
  font-family: monospace;
  font-size: 13px;
  color: var(--ds-text);
  word-break: break-all;
  font-weight: 500;
}

.back-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 16px;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--ds-text-tertiary);
  font-size: 12px;
  cursor: pointer;
  font-style: normal;
  font-family: var(--ds-font-body);
  transition: color 0.15s ease;
}

.back-link:hover {
  color: var(--ds-primary);
}

.back-link .el-icon {
  font-size: 12px;
}

/* ========== Responsive ========== */
@media (max-width: 1100px) {
  .login-main {
    gap: 48px;
    grid-template-columns: 1fr 380px;
  }
  .hero-title {
    font-size: 44px;
  }
  .login-wrap {
    padding: 0 32px;
  }
}

@media (max-width: 860px) {
  .login-main {
    grid-template-columns: 1fr;
    padding: 40px 0;
    gap: 40px;
  }
  .login-left {
    min-height: auto;
    display: none;
  }
  .login-right {
    max-width: 400px;
    margin: 0 auto;
    width: 100%;
  }
}

@media (max-width: 480px) {
  .login-wrap {
    padding: 0 20px;
  }
  .login-header {
    padding: 20px 0;
  }
  .brand-name {
    display: none;
  }
  .header-meta {
    display: none;
  }
  .form-card {
    padding: 32px 24px;
  }
  .card-title {
    font-size: 20px;
  }
  .login-main {
    padding: 32px 0;
  }
}
</style>
