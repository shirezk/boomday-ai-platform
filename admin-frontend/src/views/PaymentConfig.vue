<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getPaymentConfigList, savePaymentConfig, togglePaymentConfig } from '../api/paymentConfig'

const loading = ref(false)
const list = ref([])

const activeMenu = ref('master')
const menuItems = [
  { key: 'master', label: '总开关', icon: 'Setting' },
  { key: 'list', label: '配置项列表', icon: 'Document' }
]

const alipayEnabledRow = computed(() =>
  list.value.find((item) => item.configKey === 'alipay_enabled')
)

function enabledBool(enabled) {
  return Number(enabled) === 1
}

function isSecret(row) {
  return Number(row.isSecret) === 1
}

async function loadData() {
  loading.value = true
  try {
    const res = await getPaymentConfigList()
    list.value = res.data || []
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const submitLoading = ref(false)
const form = reactive({
  configKey: '',
  configName: '',
  configValue: '',
  isSecret: 0
})

function openEdit(row) {
  form.configKey = row.configKey
  form.configName = row.configName
  form.isSecret = Number(row.isSecret)
  form.configValue = isSecret(row) ? '' : row.configValue || ''
  dialogVisible.value = true
}

async function submitForm() {
  if (Number(form.isSecret) === 1 && !form.configValue) {
    ElMessage.warning('请输入完整内容，保存后脱敏显示')
    return
  }
  submitLoading.value = true
  try {
    await savePaymentConfig({
      configKey: form.configKey,
      configValue: form.configValue
    })
    ElMessage.success('保存成功')
    dialogVisible.value = false
    loadData()
  } catch (e) {
  } finally {
    submitLoading.value = false
  }
}

async function onStatusChange(row) {
  try {
    await togglePaymentConfig(row.id)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {}
}

async function onMasterToggle() {
  const row = alipayEnabledRow.value
  if (!row) return
  try {
    await togglePaymentConfig(row.id)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {}
}

onMounted(loadData)
</script>

<template>
  <div class="payment-config-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">PAYMENT</span>
        <h1 class="std-page-title">支付配置</h1>
        <p class="std-page-lede">
          管理支付宝支付相关的应用配置与密钥，敏感信息保存后以脱敏形式展示
        </p>
      </div>
    </header>

    <div class="std-config-layout">
      <aside class="std-config-side">
        <nav class="config-nav">
          <button
            v-for="item in menuItems"
            :key="item.key"
            type="button"
            class="config-nav-item"
            :class="{ active: activeMenu === item.key }"
            @click="activeMenu = item.key"
          >
            <el-icon class="config-nav-icon"><component :is="item.icon" /></el-icon>
            <span class="config-nav-label">{{ item.label }}</span>
          </button>
        </nav>
      </aside>

      <main v-loading="loading" class="std-config-main">
        <section v-if="activeMenu === 'master'" class="std-section">
          <div class="std-section-head">
            <span class="std-section-num">01</span>
            <h2 class="std-section-title">总开关</h2>
            <span class="std-section-sub">Master Switch</span>
          </div>
          <div class="std-section-body">
            <div class="master-switch-card">
              <div class="master-switch-info">
                <div class="master-switch-title">支付宝支付总开关</div>
                <div class="master-switch-desc">
                  控制支付宝支付功能是否对外可用（alipay_enabled）
                </div>
              </div>
              <el-switch
                :model-value="alipayEnabledRow ? enabledBool(alipayEnabledRow.enabled) : false"
                size="large"
                @change="onMasterToggle"
              />
            </div>
          </div>
        </section>

        <section v-else-if="activeMenu === 'list'" class="std-section">
          <div class="std-section-head">
            <span class="std-section-num">02</span>
            <h2 class="std-section-title">配置项列表</h2>
            <span class="std-section-sub">Configuration Items</span>
          </div>
          <div class="std-section-body">
            <el-table v-loading="loading" :data="list" style="width: 100%">
              <el-table-column prop="configName" label="配置项" width="220" show-overflow-tooltip />
              <el-table-column label="配置键" width="260" show-overflow-tooltip>
                <template #default="{ row }">
                  <span class="id-text">{{ row.configKey }}</span>
                </template>
              </el-table-column>
              <el-table-column label="配置值" min-width="240" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="isSecret(row)" class="secret-mask">••••••••（已隐藏）</span>
                  <span v-else>{{ row.configValue }}</span>
                </template>
              </el-table-column>
              <el-table-column
                prop="configDesc"
                label="描述"
                min-width="180"
                show-overflow-tooltip
              />
              <el-table-column label="启用状态" width="120" align="center">
                <template #default="{ row }">
                  <el-switch
                    :model-value="enabledBool(row.enabled)"
                    @change="() => onStatusChange(row)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="操作" width="100" fixed="right" align="center">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </section>
      </main>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="`编辑 - ${form.configName}`"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form label-width="100px" class="std-form">
        <el-form-item label="配置项">
          <span>{{ form.configName }}</span>
        </el-form-item>
        <el-form-item label="配置键">
          <span class="id-text">{{ form.configKey }}</span>
        </el-form-item>
        <el-form-item label="配置值">
          <el-input
            v-if="Number(form.isSecret) === 1"
            v-model="form.configValue"
            type="password"
            show-password
            placeholder="请输入完整内容，保存后脱敏显示"
          />
          <el-input
            v-else
            v-model="form.configValue"
            type="textarea"
            :rows="3"
            placeholder="请输入配置值"
          />
          <div v-if="Number(form.isSecret) === 1" class="form-tip">
            请输入完整内容，保存后脱敏显示
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.payment-config-page {
  max-width: 100%;
}

/* ============ 左侧子导航 ============ */
.config-nav {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  box-shadow: var(--ds-shadow-card);
  position: sticky;
  top: 16px;
}

.config-nav-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  background: transparent;
  border: none;
  border-radius: var(--ds-radius-sm);
  cursor: pointer;
  font-family: var(--ds-font-body);
  font-size: 14px;
  color: var(--ds-text-secondary);
  text-align: left;
  position: relative;
  transition:
    background 0.25s ease,
    color 0.25s ease;
}

.config-nav-item:hover {
  background: rgba(212, 168, 87, 0.06);
  color: var(--ds-text);
}

.config-nav-item.active {
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-text);
  font-weight: 600;
}

.config-nav-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 3px;
  height: 60%;
  background: var(--ds-primary);
  border-radius: 2px;
}

.config-nav-icon {
  font-size: 16px;
  color: var(--ds-text-tertiary);
}

.config-nav-item.active .config-nav-icon {
  color: var(--ds-primary);
}

.config-nav-label {
  flex: 1;
}

.master-switch-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 24px;
  padding: 20px 24px;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
}

.master-switch-info {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.master-switch-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
}

.master-switch-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.secret-mask {
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-mono);
  font-size: 12.5px;
}

.form-tip {
  margin-top: 6px;
  font-size: 12px;
  color: var(--ds-warning);
  line-height: 1.5;
}

@media (max-width: 768px) {
  .master-switch-card {
    flex-direction: column;
    align-items: flex-start;
    gap: 16px;
    padding: 20px;
  }
}
</style>
