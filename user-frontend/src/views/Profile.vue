<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Tickets,
  Coin,
  Medal,
  Document,
  UserFilled,
  SwitchButton
} from '@element-plus/icons-vue'
import { useAuthStore } from '../store/auth'
import { updateProfile, changePassword, uploadAvatar, getMfaStatus, setupMfa, enableMfa, disableMfa } from '../api/auth'
import { getUserTasks } from '../api/task'
import { loadFavoriteItems, removeFavoriteItem } from '../utils/showcaseFavorites'

const authStore = useAuthStore()
const router = useRouter()

const activeTab = ref('account')

const userInfo = computed(() => authStore.userInfo || {})

// ========== Tab 1: 账户信息 ==========
const profileFormRef = ref(null)
const profileForm = reactive({
  username: '',
  email: '',
  phone: '',
  avatar: '',
  createTime: '',
  userId: ''
})
const profileSaving = ref(false)
const avatarUploading = ref(false)
const avatarPreview = ref('')

// 手机号改为选填，仅在填写时校验格式
const validateOptionalPhone = (rule, value, callback) => {
  if (!value) {
    callback()
    return
  }
  if (!/^1[3-9]\d{9}$/.test(value)) {
    callback(new Error('手机号格式不正确'))
    return
  }
  callback()
}

const profileRules = {
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' }
  ],
  phone: [{ validator: validateOptionalPhone, trigger: 'blur' }]
}

const fillProfileForm = () => {
  const u = userInfo.value || {}
  profileForm.username = u.username || u.nickname || ''
  profileForm.email = u.email || ''
  profileForm.phone = u.phone || u.mobile || ''
  profileForm.avatar = u.avatar || ''
  profileForm.createTime = u.createTime || u.createdAt || u.registerTime || ''
  profileForm.userId = u.id !== undefined && u.id !== null ? String(u.id) : ''
  avatarPreview.value = u.avatar || ''
}

const maskPhone = (phone) => {
  if (!phone) return ''
  const s = String(phone)
  if (s.length < 7) return s
  return s.slice(0, 3) + '****' + s.slice(-4)
}

const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

const handleAvatarChange = async (uploadFile) => {
  const file = uploadFile && uploadFile.raw ? uploadFile.raw : null
  if (!file) return
  const isImage = /^image\/(jpeg|jpg|png|gif|webp)$/.test(file.type)
  if (!isImage) {
    ElMessage.error('仅支持 jpg/jpeg/png/gif/webp 格式图片')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片大小不能超过 5MB')
    return
  }
  avatarUploading.value = true
  try {
    const reader = new FileReader()
    reader.onload = () => {
      avatarPreview.value = reader.result
    }
    reader.readAsDataURL(file)

    const url = await uploadAvatar(file)
    profileForm.avatar = url || ''
    ElMessage.success('头像上传成功')
  } catch (e) {
    avatarPreview.value = profileForm.avatar || ''
  } finally {
    avatarUploading.value = false
  }
}

const handleSaveProfile = () => {
  profileFormRef.value.validate(async (valid) => {
    if (!valid) return
    profileSaving.value = true
    try {
      const payload = {
        email: profileForm.email,
        phone: profileForm.phone
      }
      if (profileForm.avatar) payload.avatar = profileForm.avatar
      await updateProfile(payload)
      try {
        await authStore.fetchMe()
      } catch (e) {}
      ElMessage.success('保存成功')
    } catch (e) {
    } finally {
      profileSaving.value = false
    }
  })
}

// ========== Tab 2: 操作记录 ==========
const logLoading = ref(false)
const logList = ref([])
const logTotal = ref(0)
const logQuery = reactive({
  current: 1,
  size: 10
})

const operationTypeMap = {
  AI图片生成: '生成任务',
  AI视频生成: '生成任务',
  小红书: '生成任务',
  抖音: '生成任务',
  B站: '生成任务',
  公众号: '生成任务',
  微博: '生成任务',
  知乎: '生成任务'
}

const operationType = (row) => {
  return operationTypeMap[row.platform] || '生成任务'
}

const operationDesc = (row) => {
  const parts = []
  if (row.platform) parts.push(row.platform)
  if (row.brand) parts.push('品牌：' + row.brand)
  const statusLabelMap = { SUCCESS: '成功', FAILED: '失败', PENDING: '待执行', RUNNING: '执行中' }
  const s = statusLabelMap[row.status]
  if (s) parts.push('状态：' + s)
  return parts.join('，') || '生成任务'
}

const isWithin30Days = (t) => {
  if (!t) return false
  const time = new Date(String(t).replace(' ', 'T')).getTime()
  if (isNaN(time)) return true
  const thirtyDays = 30 * 24 * 60 * 60 * 1000
  return Date.now() - time <= thirtyDays
}

const fetchLogList = async () => {
  logLoading.value = true
  try {
    const res = await getUserTasks(logQuery)
    let records = res.records || []
    records = records.filter((r) => isWithin30Days(r.createTime))
    logList.value = records
    logTotal.value = res.total || 0
  } catch (e) {
    logList.value = []
    logTotal.value = 0
  } finally {
    logLoading.value = false
  }
}

const handleLogPageChange = (p) => {
  logQuery.current = p
  fetchLogList()
}

const handleLogSizeChange = (s) => {
  logQuery.size = s
  logQuery.current = 1
  fetchLogList()
}

// ========== Tab 3: 我的收藏 ==========
const favorites = ref([])
const favoriteType = ref('showcase')

const favoriteTypes = [{ value: 'showcase', label: '案例收藏' }]

const loadFavorites = () => {
  const uid = userInfo.value && userInfo.value.id
  favorites.value = loadFavoriteItems(uid)
}

const removeFavorite = (item) => {
  const uid = userInfo.value && userInfo.value.id
  const ok = removeFavoriteItem(uid, item.id)
  favorites.value = loadFavoriteItems(uid)
  if (ok) {
    ElMessage.success('已取消收藏')
  } else {
    ElMessage.error('操作失败')
  }
}

const favoriteImage = (item) => {
  return item.imageUrl || item.cover || ''
}

const favoriteTitle = (item) => {
  return item.title || item.platform || '未命名案例'
}

// ========== Tab 4: 安全设置 ==========
const pwdFormRef = ref(null)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const pwdSaving = ref(false)
const pwdDialogVisible = ref(false)

const openPwdDialog = () => {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdDialogVisible.value = true
  nextTick(() => {
    pwdFormRef.value && pwdFormRef.value.clearValidate()
  })
}

const validateConfirmPassword = (rule, value, callback) => {
  if (!value) {
    callback(new Error('请再次输入新密码'))
  } else if (value !== pwdForm.newPassword) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入旧密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 8, max: 32, message: '密码长度为 8-32 位', trigger: 'blur' }
  ],
  confirmPassword: [{ required: true, validator: validateConfirmPassword, trigger: 'blur' }]
}

const handleChangePassword = () => {
  pwdFormRef.value.validate(async (valid) => {
    if (!valid) return
    pwdSaving.value = true
    try {
      await changePassword({
        oldPassword: pwdForm.oldPassword,
        newPassword: pwdForm.newPassword
      })
      ElMessage.success('密码修改成功，请重新登录')
      pwdForm.oldPassword = ''
      pwdForm.newPassword = ''
      pwdForm.confirmPassword = ''
      pwdFormRef.value.clearValidate()
      pwdDialogVisible.value = false
      // 后端已失效旧令牌，前端同步清空登录态并回到登录流程
      authStore.logout()
      router.replace('/login')
    } catch (e) {
    } finally {
      pwdSaving.value = false
    }
  })
}

// ========== A9 MFA 设置 ==========
const mfaEnabled = ref(false)
const mfaDialogVisible = ref(false)
const mfaSetupData = ref(null)
const mfaCode = ref('')
const mfaSaving = ref(false)

const loadMfaStatus = async () => {
  try {
    const data = await getMfaStatus()
    mfaEnabled.value = !!(data && data.enabled)
  } catch (e) {
    mfaEnabled.value = false
  }
}

const openMfaDialog = async () => {
  mfaCode.value = ''
  mfaSetupData.value = null
  mfaDialogVisible.value = true
  if (mfaEnabled.value) return
  mfaSaving.value = true
  try {
    mfaSetupData.value = await setupMfa()
  } catch (e) {
  } finally {
    mfaSaving.value = false
  }
}

const handleEnableMfa = async () => {
  if (!mfaCode.value) {
    ElMessage.warning('请输入动态验证码')
    return
  }
  mfaSaving.value = true
  try {
    await enableMfa(mfaCode.value)
    ElMessage.success('MFA 已启用')
    mfaEnabled.value = true
    mfaDialogVisible.value = false
  } catch (e) {
  } finally {
    mfaSaving.value = false
  }
}

const handleDisableMfa = async () => {
  if (!mfaCode.value) {
    ElMessage.warning('请输入动态验证码')
    return
  }
  mfaSaving.value = true
  try {
    await disableMfa(mfaCode.value)
    ElMessage.success('MFA 已关闭')
    mfaEnabled.value = false
    mfaDialogVisible.value = false
  } catch (e) {
  } finally {
    mfaSaving.value = false
  }
}

// 统一商业化入口：订单/积分/会员/订阅/成员集中在此，避免入口分散
const handleLogout = () => {
  authStore.logout()
  ElMessage.success('已退出登录')
  router.replace('/home')
}

// ========== 生命周期 ==========
onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  fillProfileForm()
  await loadMfaStatus()
})

const userInitial = computed(() => {
  const name = userInfo.value.nickname || userInfo.value.username || '用'
  return String(name).charAt(0).toUpperCase()
})
</script>

<template>
  <div class="profile-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">个人中心</h1>
        <p class="page-subtitle">管理你的账户信息与安全设置</p>
      </div>

      <div class="profile-card">
        <!-- 账户信息 -->
        <div class="account-section">
          <div class="tab-section-header">
            <span class="section-title-small">账户信息</span>
          </div>
          <div class="tab-body">
            <div class="account-grid">
              <div class="avatar-section">
                <div class="avatar-wrapper">
                  <el-upload
                    :auto-upload="false"
                    :show-file-list="false"
                    accept="image/jpeg,image/jpg,image/png,image/gif,image/webp"
                    :before-upload="() => false"
                    @change="handleAvatarChange"
                  >
                    <div class="avatar-box" :class="{ uploading: avatarUploading }">
                      <img
                        v-if="avatarPreview"
                        :src="avatarPreview"
                        alt="头像"
                        class="avatar-img"
                      />
                      <span v-else class="avatar-placeholder">{{ userInitial }}</span>
                      <div class="avatar-mask">
                        <span v-if="avatarUploading" class="uploading-text">上传中...</span>
                        <span v-else class="upload-hint">点击更换</span>
                      </div>
                    </div>
                  </el-upload>
                  <p class="avatar-tip">支持 jpg/png/gif，小于 5MB</p>
                </div>
              </div>

              <div class="form-section">
                <el-form
                  ref="profileFormRef"
                  :model="profileForm"
                  :rules="profileRules"
                  label-position="top"
                >
                  <el-form-item label="用户名">
                    <el-input v-model="profileForm.username" disabled placeholder="用户名" />
                  </el-form-item>

                  <el-form-item label="用户ID">
                    <el-input v-model="profileForm.userId" disabled placeholder="用户ID" />
                  </el-form-item>

                  <el-form-item label="邮箱" prop="email">
                    <el-input v-model="profileForm.email" placeholder="请输入邮箱" clearable />
                  </el-form-item>

                  <el-form-item label="手机号" prop="phone">
                    <el-input
                      v-model="profileForm.phone"
                      placeholder="请输入手机号（选填）"
                      clearable
                      maxlength="11"
                    />
                    <div class="field-hint">展示脱敏：{{ maskPhone(profileForm.phone) }}</div>
                  </el-form-item>

                  <el-form-item v-if="profileForm.createTime" label="注册时间">
                    <el-input :model-value="formatTime(profileForm.createTime)" disabled />
                  </el-form-item>

                  <el-form-item>
                    <el-button
                      type="primary"
                      :loading="profileSaving"
                      class="primary-btn"
                      @click="handleSaveProfile"
                    >
                      保存修改
                    </el-button>
                  </el-form-item>
                </el-form>
              </div>
            </div>
          </div>
        </div>

        <!-- 安全设置 -->
        <div class="security-section">
          <div class="tab-section-header">
            <span class="section-title-small">安全设置</span>
          </div>
          <div class="security-row">
            <div class="security-info">
              <div class="security-label">登录密码</div>
              <div class="security-desc">建议定期更换密码以保护账户安全</div>
            </div>
            <el-button @click="openPwdDialog">修改密码</el-button>
          </div>
          <div class="security-row">
            <div class="security-info">
              <div class="security-label">
                两步验证 (MFA)
                <el-tag :type="mfaEnabled ? 'success' : 'info'" size="small" class="mfa-tag">
                  {{ mfaEnabled ? '已启用' : '未启用' }}
                </el-tag>
              </div>
              <div class="security-desc">启用后登录需额外输入身份验证器中的动态验证码</div>
            </div>
            <el-button @click="openMfaDialog">{{ mfaEnabled ? '管理' : '启用' }}</el-button>
          </div>
          <div class="security-row">
            <div class="security-info">
              <div class="security-label">工作空间成员</div>
              <div class="security-desc">管理团队成员的加入、角色与席位</div>
            </div>
            <router-link to="/workspace/members">
              <el-button>管理成员</el-button>
            </router-link>
          </div>
        </div>
      </div>

      <!-- 账户与商业化统一入口 -->
      <div class="quick-links-card">
        <div class="tab-section-header">
          <span class="section-title-small">账户与订阅</span>
          <span class="section-meta">订单、积分、会员与团队入口</span>
        </div>
        <div class="quick-links">
          <router-link to="/membership/orders" class="quick-link">
            <el-icon class="quick-icon"><Tickets /></el-icon>
            <span class="quick-name">我的订单</span>
            <span class="quick-desc">支付 / 取消 / 开票</span>
          </router-link>
          <router-link to="/credits/center" class="quick-link">
            <el-icon class="quick-icon"><Coin /></el-icon>
            <span class="quick-name">积分中心</span>
            <span class="quick-desc">余额与消耗明细</span>
          </router-link>
          <router-link to="/membership/upgrade" class="quick-link">
            <el-icon class="quick-icon"><Medal /></el-icon>
            <span class="quick-name">会员升级</span>
            <span class="quick-desc">套餐与续费</span>
          </router-link>
          <router-link to="/billing/subscription" class="quick-link">
            <el-icon class="quick-icon"><Document /></el-icon>
            <span class="quick-name">订阅与发票</span>
            <span class="quick-desc">空间订阅 / 开票</span>
          </router-link>
          <router-link to="/workspace/members" class="quick-link">
            <el-icon class="quick-icon"><UserFilled /></el-icon>
            <span class="quick-name">空间成员</span>
            <span class="quick-desc">邀请与席位</span>
          </router-link>
          <button type="button" class="quick-link quick-link-btn" @click="handleLogout">
            <el-icon class="quick-icon"><SwitchButton /></el-icon>
            <span class="quick-name">退出登录</span>
            <span class="quick-desc">安全退出当前账号</span>
          </button>
        </div>
      </div>

      <!-- 修改密码对话框 -->
      <el-dialog
        v-model="pwdDialogVisible"
        title="修改密码"
        width="min(440px, 94vw)"
        :close-on-click-modal="false"
      >
        <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-position="top">
          <el-form-item label="旧密码" prop="oldPassword">
            <el-input
              v-model="pwdForm.oldPassword"
              type="password"
              placeholder="请输入当前密码"
              show-password
              clearable
            />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input
              v-model="pwdForm.newPassword"
              type="password"
              placeholder="请输入新密码（6-32 位）"
              show-password
              clearable
            />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirmPassword">
            <el-input
              v-model="pwdForm.confirmPassword"
              type="password"
              placeholder="请再次输入新密码"
              show-password
              clearable
              @keyup.enter="handleChangePassword"
            />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="pwdDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="pwdSaving" @click="handleChangePassword"
            >确认修改</el-button
          >
        </template>
      </el-dialog>

      <!-- A9 MFA 设置对话框 -->
      <el-dialog
        v-model="mfaDialogVisible"
        :title="mfaEnabled ? '管理两步验证' : '启用两步验证'"
        width="min(460px, 94vw)"
        :close-on-click-modal="false"
      >
        <div v-if="!mfaEnabled" v-loading="mfaSaving" class="mfa-setup">
          <p class="mfa-setup-tip">使用 Google Authenticator 等身份验证器扫描二维码：</p>
          <img v-if="mfaSetupData && mfaSetupData.qrCodeDataUrl" :src="mfaSetupData.qrCodeDataUrl" alt="MFA 二维码" class="mfa-qr" />
          <p v-if="mfaSetupData" class="mfa-secret">无法扫码？手动输入密钥：{{ mfaSetupData.secret }}</p>
          <el-input v-model="mfaCode" placeholder="输入验证器中的 6 位验证码" maxlength="6" clearable />
        </div>
        <div v-else>
          <p class="mfa-setup-tip">如需关闭两步验证，请输入当前验证器中的动态验证码确认：</p>
          <el-input v-model="mfaCode" placeholder="6 位动态验证码" maxlength="6" clearable />
        </div>
        <template #footer>
          <el-button @click="mfaDialogVisible = false">取消</el-button>
          <el-button v-if="!mfaEnabled" type="primary" :loading="mfaSaving" @click="handleEnableMfa"
            >确认启用</el-button
          >
          <el-button v-else type="danger" :loading="mfaSaving" @click="handleDisableMfa"
            >关闭 MFA</el-button
          >
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.profile-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 960px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
  animation: fadeInUp 0.5s ease both;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
}

.page-subtitle {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.profile-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 28px 32px;
  box-shadow: var(--ds-shadow);
  animation: fadeInUp 0.5s ease 0.08s both;
}

.profile-tabs :deep(.el-tabs__header) {
  margin-bottom: 28px;
}

.profile-tabs :deep(.el-tabs__item) {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  height: 46px;
}

.profile-tabs :deep(.el-tabs__item.is-active) {
  color: var(--ds-primary);
}

.profile-tabs :deep(.el-tabs__active-bar) {
  background: var(--ds-primary);
  height: 3px;
  border-radius: 2px;
}

.tab-body {
  min-height: 320px;
}

.tab-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
}

.section-title-small {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
}

.section-meta {
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

/* ===== Tab 1: 账户信息 ===== */
.account-grid {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 40px;
  align-items: start;
}

.avatar-section {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-top: 8px;
}

.avatar-wrapper {
  display: flex;
  flex-direction: column;
  align-items: center;
}

.avatar-box {
  position: relative;
  width: 128px;
  height: 128px;
  border-radius: 50%;
  overflow: hidden;
  cursor: pointer;
  border: 2px solid var(--ds-border);
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-accent));
  display: flex;
  align-items: center;
  justify-content: center;
  transition: var(--ds-transition);
}

.avatar-box:hover {
  border-color: var(--ds-primary);
  box-shadow: 0 8px 20px -8px rgba(77, 107, 254, 0.5);
}

.avatar-box.uploading {
  opacity: 0.7;
  pointer-events: none;
}

.avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.avatar-placeholder {
  color: #fff;
  font-size: 48px;
  font-weight: 700;
}

.avatar-mask {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.5);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  opacity: 0;
  transition: opacity 0.2s;
}

.avatar-box:hover .avatar-mask {
  opacity: 1;
}

.upload-hint,
.uploading-text {
  color: #fff;
  font-size: 13px;
  font-weight: 600;
}

.avatar-tip {
  margin-top: 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  text-align: center;
}

.form-section {
  max-width: 420px;
}

.form-section :deep(.el-form-item) {
  margin-bottom: 20px;
}

.form-section :deep(.el-form-item__label) {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  padding-bottom: 6px;
}

.field-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.primary-btn {
  width: 100%;
  height: 44px;
  font-size: 14px;
  font-weight: 600;
  border-radius: 10px !important;
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark)) !important;
  border: none !important;
  box-shadow: 0 4px 14px rgba(77, 107, 254, 0.28);
  transition: var(--ds-transition);
}

.primary-btn:hover {
  box-shadow: 0 6px 20px rgba(77, 107, 254, 0.4);
  transform: translateY(-1px);
}

/* ===== Tab 2: 操作记录 ===== */
.op-type {
  display: inline-block;
  padding: 2px 10px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  border-radius: 6px;
}

.op-status {
  display: inline-block;
  padding: 2px 8px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 4px;
}

.op-status.success {
  color: #52c41a;
  background: rgba(82, 196, 26, 0.1);
}

.op-status.failed {
  color: #f56c6c;
  background: rgba(245, 108, 108, 0.1);
}

.op-status.running {
  color: #e6a23c;
  background: rgba(230, 162, 60, 0.1);
}

.op-status.pending {
  color: #909399;
  background: rgba(144, 147, 153, 0.1);
}

.pagination {
  margin-top: 24px;
  display: flex;
  justify-content: flex-end;
}

/* ===== Tab 3: 我的收藏 ===== */
.favorites-empty {
  padding: 40px 0;
}

.goto-link {
  display: inline-block;
  margin-top: 8px;
  color: var(--ds-primary);
  font-size: 13px;
  font-weight: 500;
  text-decoration: none;
}

.goto-link:hover {
  text-decoration: underline;
}

.favorite-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 18px;
}

.favorite-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  transition: all 0.2s;
}

.favorite-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.favorite-cover {
  width: 100%;
  aspect-ratio: 16 / 9;
  background: var(--ds-bg-page);
  overflow: hidden;
}

.favorite-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.cover-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ds-text-tertiary);
  font-size: 36px;
  font-weight: 700;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.08), rgba(77, 107, 254, 0.02));
}

.favorite-info {
  padding: 14px 16px 16px;
  display: flex;
  flex-direction: column;
  flex: 1;
}

.favorite-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.favorite-platform {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
}

.favorite-brand {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.favorite-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 12px;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  flex: 1;
}

.favorite-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: auto;
}

.reuse-link {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  text-decoration: none;
}

.reuse-link:hover {
  text-decoration: underline;
}

.remove-link {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  transition: color 0.2s;
}

.remove-link:hover {
  color: #f56c6c;
}

/* ===== 账户信息区块 ===== */
.account-section {
  margin-bottom: 32px;
}

/* ===== 安全设置区块 ===== */
.security-section {
  padding-top: 28px;
  border-top: 1px solid var(--ds-border);
}

.security-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
}

.security-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.security-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.security-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.security-section .security-row + .security-row {
  margin-top: 12px;
}

.mfa-tag {
  margin-left: 8px;
  vertical-align: middle;
}

.mfa-setup-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.mfa-qr {
  display: block;
  width: 180px;
  height: 180px;
  margin: 0 auto 12px;
}

.mfa-secret {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  word-break: break-all;
}

/* ===== 账户与订阅统一入口 ===== */
.quick-links-card {
  margin-top: 20px;
  padding: 20px 24px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  box-shadow: var(--ds-shadow);
  animation: fadeInUp 0.5s ease 0.12s both;
}

.quick-links {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}

.quick-link {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 12px 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  background: var(--ds-bg-page);
  text-decoration: none;
  transition: var(--ds-transition);
}

.quick-link:hover {
  border-color: var(--ds-primary);
  background: #fff;
  transform: translateY(-1px);
}

.quick-link-btn {
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.quick-icon {
  font-size: 18px;
  line-height: 1;
  color: var(--ds-primary);
}

.quick-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.quick-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

@media (max-width: 768px) {
  .quick-links {
    grid-template-columns: repeat(2, 1fr);
  }
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 768px) {
  .account-grid {
    grid-template-columns: 1fr;
    gap: 28px;
  }

  .avatar-section {
    align-items: center;
  }

  .profile-card {
    padding: 20px;
  }
}
</style>
