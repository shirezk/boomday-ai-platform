<script setup>
import { ref } from 'vue'
import { verifyTotpAction } from '../api/totp'
import { ElMessage } from 'element-plus'

const props = defineProps({
  visible: { type: Boolean, default: false }
})
const emit = defineEmits(['update:visible', 'verified'])

const totpCode = ref('')
const loading = ref(false)

const handleVerify = async () => {
  if (!totpCode.value || totpCode.value.trim().length !== 6) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  loading.value = true
  try {
    const verifiedCode = totpCode.value.trim()
    await verifyTotpAction(verifiedCode)
    emit('verified', verifiedCode)
    handleClose()
  } catch (e) {
    console.error('TOTP verify failed', e)
  } finally {
    loading.value = false
  }
}

const handleClose = () => {
  totpCode.value = ''
  emit('update:visible', false)
}
</script>

<template>
  <el-dialog
    :model-value="visible"
    title="安全验证"
    width="480px"
    class="std-dialog"
    destroy-on-close
    :close-on-click-modal="false"
    align-center
    @update:model-value="handleClose"
  >
    <div class="verify-body">
      <el-icon size="32" color="#e6a23c" class="verify-icon"><WarningFilled /></el-icon>
      <p class="verify-tip">此操作需要二次验证，请输入 Google Authenticator 验证码</p>
      <el-input
        v-model="totpCode"
        placeholder="6位验证码"
        size="large"
        maxlength="6"
        class="verify-input"
        @keyup.enter="handleVerify"
      >
        <template #prefix
          ><el-icon><Key /></el-icon
        ></template>
      </el-input>
    </div>
    <template #footer>
      <el-button @click="handleClose">取消</el-button>
      <el-button type="primary" :loading="loading" @click="handleVerify">确认</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.verify-body {
  text-align: center;
  padding: 10px 0;
}
.verify-icon {
  margin-bottom: 12px;
}
.verify-tip {
  color: var(--el-text-color-regular);
  font-size: 14px;
  margin-bottom: 20px;
}
.verify-input {
  margin-bottom: 4px;
}
.verify-input :deep(.el-input__wrapper) {
  letter-spacing: 8px;
  font-size: 20px;
  font-weight: 700;
}
</style>
