<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../store/auth'
import { totpStatus, totpSetup, totpBind, changeAdminPassword, unbindAdminTotp } from '../api/totp'

const router = useRouter()
const authStore = useAuthStore()

const loading = ref(false)
const totpBound = ref(false)
const bindVisible = ref(false)
const bindLoading = ref(false)
const qrCode = ref('')
const secret = ref('')
const code = ref('')

const info = computed(() => authStore.adminInfo || {})
const permissions = computed(() => info.value.permissions || [])

const statusText = computed(() => (info.value.status === 0 ? '已禁用' : '正常'))

async function loadTotpStatus() {
  try {
    const res = await totpStatus()
    totpBound.value = !!(res.data && res.data.bound)
  } catch (e) {
    totpBound.value = false
  }
}

async function openBind() {
  bindVisible.value = true
  qrCode.value = ''
  secret.value = ''
  code.value = ''
  try {
    const res = await totpSetup({})
    secret.value = res.data.secret
    qrCode.value = res.data.qrCode
  } catch (e) {
    ElMessage.error('获取绑定密钥失败')
  }
}

async function confirmBind() {
  if (!code.value || code.value.trim().length !== 6) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  bindLoading.value = true
  try {
    await totpBind({ secret: secret.value, totpCode: code.value.trim() })
    ElMessage.success('Google 验证器绑定成功')
    bindVisible.value = false
    await loadTotpStatus()
  } catch (e) {
    // 拦截器已提示
  } finally {
    bindLoading.value = false
  }
}

function onLogout() {
  authStore.logout()
  router.push('/login')
}

// 修改密码
const pwdVisible = ref(false)
const pwdLoading = ref(false)
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

function openChangePassword() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdVisible.value = true
}

async function submitChangePassword() {
  if (!pwdForm.oldPassword) {
    ElMessage.warning('请输入原密码')
    return
  }
  if (pwdForm.newPassword.length < 8 || pwdForm.newPassword.length > 32) {
    ElMessage.warning('新密码长度需为 8-32 位')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  pwdLoading.value = true
  try {
    await changeAdminPassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    pwdVisible.value = false
    ElMessage.success('密码已修改，请重新登录')
    setTimeout(onLogout, 800)
  } catch (e) {
    // 拦截器已提示
  } finally {
    pwdLoading.value = false
  }
}

// 解绑 TOTP
const unbindVisible = ref(false)
const unbindLoading = ref(false)
const unbindForm = reactive({ password: '', totpCode: '' })

function openUnbind() {
  unbindForm.password = ''
  unbindForm.totpCode = ''
  unbindVisible.value = true
}

async function submitUnbind() {
  if (!unbindForm.password) {
    ElMessage.warning('请输入登录密码')
    return
  }
  if (!/^\d{6}$/.test(unbindForm.totpCode)) {
    ElMessage.warning('请输入 6 位验证码')
    return
  }
  unbindLoading.value = true
  try {
    await unbindAdminTotp({ password: unbindForm.password, totpCode: unbindForm.totpCode })
    unbindVisible.value = false
    ElMessage.success('已解绑 Google 验证器，请重新登录')
    setTimeout(onLogout, 800)
  } catch (e) {
    // 拦截器已提示
  } finally {
    unbindLoading.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    if (!authStore.adminInfo) await authStore.fetchMe()
  } catch (e) {
    // 拦截器已处理登录态
  } finally {
    loading.value = false
  }
  loadTotpStatus()
})
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">账号</span>
        <h1 class="std-page-title">个人信息</h1>
        <p class="std-page-lede">查看当前登录管理员的账号信息、安全设置与已授予的权限</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="onLogout">退出登录</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">I</span>
          <h2 class="std-section-title">账号信息</h2>
        </div>
        <div class="std-section-body">
          <div v-loading="loading" class="info-grid">
            <div class="info-item">
              <span class="info-label">管理员ID</span>
              <span class="info-value id-text">{{ info.id || '-' }}</span>
            </div>
            <div class="info-item">
              <span class="info-label">用户名</span>
              <span class="info-value">{{ info.username || '-' }}</span>
            </div>
            <div class="info-item">
              <span class="info-label">昵称</span>
              <span class="info-value">{{ info.nickname || '-' }}</span>
            </div>
            <div class="info-item">
              <span class="info-label">状态</span>
              <el-tag :type="info.status === 0 ? 'danger' : 'success'" size="small">
                {{ statusText }}
              </el-tag>
            </div>
          </div>
        </div>
      </section>

      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">II</span>
          <h2 class="std-section-title">安全设置</h2>
        </div>
        <div class="std-section-body">
          <div class="security-row">
            <div class="security-text">
              <span class="security-title">登录密码</span>
              <span class="security-desc">建议定期更换密码，修改后需要重新登录</span>
            </div>
            <el-button @click="openChangePassword">修改密码</el-button>
          </div>
          <div class="security-row" style="margin-top: 16px">
            <div class="security-text">
              <span class="security-title">Google 验证器（TOTP）</span>
              <span class="security-desc">
                用于登录二次验证与敏感操作确认，建议保持开启
              </span>
            </div>
            <el-tag :type="totpBound ? 'success' : 'warning'" size="small">
              {{ totpBound ? '已绑定' : '未绑定' }}
            </el-tag>
            <el-button v-if="!totpBound" @click="openBind">立即绑定</el-button>
            <el-button v-else type="danger" plain @click="openUnbind">解绑</el-button>
          </div>
        </div>
      </section>

      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">III</span>
          <h2 class="std-section-title">已授予权限</h2>
          <span class="std-section-sub">共 {{ permissions.length }} 项</span>
        </div>
        <div class="std-section-body">
          <div v-if="permissions.length" class="perm-tags">
            <el-tag v-for="p in permissions" :key="p" size="small" type="info">{{ p }}</el-tag>
          </div>
          <p v-else class="empty-text">暂无权限记录</p>
        </div>
      </section>
    </div>

    <el-dialog
      v-model="bindVisible"
      title="绑定 Google 验证器"
      width="480px"
      class="std-dialog std-dialog--sm"
      destroy-on-close
      align-center
    >
      <div class="bind-body">
        <p class="bind-tip">打开 Google Authenticator，扫描下方二维码后输入 6 位验证码</p>
        <div v-if="qrCode" class="qr-wrap">
          <img :src="qrCode" alt="TOTP 二维码" class="qr-img" />
        </div>
        <div class="secret-box">
          <span class="secret-label">无法扫码？手动输入密钥：</span>
          <code class="secret-code">{{ secret }}</code>
        </div>
        <el-input
          v-model="code"
          placeholder="输入 App 上显示的 6 位验证码"
          maxlength="6"
          @keyup.enter="confirmBind"
        />
      </div>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="bindLoading" @click="confirmBind">绑定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="pwdVisible"
      title="修改登录密码"
      width="440px"
      class="std-dialog std-dialog--sm"
      destroy-on-close
      align-center
    >
      <el-form label-width="90px" class="std-form">
        <el-form-item label="原密码">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input
            v-model="pwdForm.newPassword"
            type="password"
            show-password
            placeholder="8-32 位"
          />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            placeholder="再次输入新密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdLoading" @click="submitChangePassword">确认修改</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="unbindVisible"
      title="解绑 Google 验证器"
      width="440px"
      class="std-dialog std-dialog--sm"
      destroy-on-close
      align-center
    >
      <p class="bind-tip">解绑后下次登录需要重新绑定验证器，请确认当前登录密码与验证码。</p>
      <el-form label-width="90px" class="std-form">
        <el-form-item label="登录密码">
          <el-input v-model="unbindForm.password" type="password" show-password placeholder="请输入登录密码" />
        </el-form-item>
        <el-form-item label="验证码">
          <el-input v-model="unbindForm.totpCode" maxlength="6" placeholder="App 上显示的 6 位验证码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="unbindVisible = false">取消</el-button>
        <el-button type="danger" :loading="unbindLoading" @click="submitUnbind">确认解绑</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px 32px;
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.info-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
}

.info-value {
  font-size: 14px;
  color: var(--ds-text);
}

.security-row {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.security-text {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
  min-width: 240px;
}

.security-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.security-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.perm-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.empty-text {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.bind-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.bind-tip {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-secondary);
}

.qr-wrap {
  display: flex;
  justify-content: center;
}

.qr-img {
  width: 180px;
  height: 180px;
  border: 1px solid var(--ds-border);
}

.secret-box {
  padding: 12px;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius-sm);
}

.secret-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.secret-code {
  display: block;
  margin-top: 6px;
  font-family: var(--ds-font-mono);
  font-size: 13px;
  color: var(--ds-text);
  word-break: break-all;
}

@media (max-width: 768px) {
  .info-grid {
    grid-template-columns: 1fr;
  }
}
</style>
