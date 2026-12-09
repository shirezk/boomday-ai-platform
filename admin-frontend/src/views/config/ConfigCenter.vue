<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getBillingConfig,
  updateBillingConfig,
  getMembershipConfig,
  updateMembershipConfig,
  getSystemConfig,
  updateSystemConfig,
  getConfigVersions,
  rollbackConfigVersion
} from '../../api/config'

const activeMenu = ref('billing')
const loading = ref(false)

// 计费规则表单
const billingForm = reactive({
  pointsPerYuan: 100,
  rechargeMinPoints: 100,
  rechargeMaxPoints: 100000,
  freeDailyQuota: 5,
  consumeRatio: 1.0,
  refundEnabled: true
})

// 会员配置表单
const membershipForm = reactive({
  freePoints: 0,
  proMonthlyPrice: 99,
  proMonthlyPoints: 10000,
  enterpriseMonthlyPrice: 499,
  enterpriseMonthlyPoints: 60000,
  trialDays: 7
})

// 系统参数表单
// 注意: 'register.gift_points' 的 config_key 带 '.', 是合法的 key;
//       它在 sys_config 表中 config_group='system', 由 getGroup('system') 一并返回,
//       保存时随 updateSystemConfig 一起 upsert 到 sys_config.
const systemForm = reactive({
  siteName: 'AI 营销内容生成平台',
  siteUrl: 'https://ai-marketing.example.com',
  registerEnabled: true,
  emailVerifyRequired: false,
  'register.gift_points': 100,
  taskMaxConcurrency: 10,
  taskTimeoutMs: 300000,
  auditEnabled: true,
  maintenanceMode: false,
  runMode: 'experience',
  experienceTextDailyLimit: 30,
  experienceImageDailyLimit: 10,
  experienceVideoDailyLimit: 3
})

const menuItems = [
  { key: 'billing', label: '计费规则', icon: 'Coin' },
  { key: 'membership', label: '会员配置', icon: 'Medal' },
  { key: 'system', label: '系统参数', icon: 'Setting' }
]

async function fetchBilling() {
  loading.value = true
  try {
    const res = await getBillingConfig()
    if (res.data) Object.assign(billingForm, res.data)
  } catch (e) {
    console.error('获取计费配置失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchMembership() {
  loading.value = true
  try {
    const res = await getMembershipConfig()
    if (res.data) Object.assign(membershipForm, res.data)
  } catch (e) {
    console.error('获取会员配置失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchSystem() {
  loading.value = true
  try {
    const res = await getSystemConfig()
    if (res.data) Object.assign(systemForm, res.data)
  } catch (e) {
    console.error('获取系统参数失败', e)
  } finally {
    loading.value = false
  }
}

async function handleSaveBilling() {
  try {
    await updateBillingConfig({ ...billingForm })
    ElMessage.success('计费规则已保存')
  } catch (e) {
    console.error(e)
  }
}

async function handleSaveMembership() {
  try {
    await updateMembershipConfig({ ...membershipForm })
    ElMessage.success('会员配置已保存')
  } catch (e) {
    console.error(e)
  }
}

async function handleSaveSystem() {
  try {
    await updateSystemConfig({ ...systemForm })
    ElMessage.success('系统参数已保存')
  } catch (e) {
    console.error(e)
  }
}

function handleMenuChange(key) {
  activeMenu.value = key
  if (key === 'billing') fetchBilling()
  else if (key === 'membership') fetchMembership()
  else if (key === 'system') fetchSystem()
}

/* ============================================================
 * 版本记录与回滚
 * ========================================================== */
const versionVisible = ref(false)
const versionLoading = ref(false)
const versionList = ref([])

const groupLabels = {
  billing: '计费规则',
  membership: '会员配置',
  system: '系统参数'
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0, s = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}:${pad(s)}`
  }
  return String(val).replace('T', ' ')
}

async function openVersions() {
  versionVisible.value = true
  versionLoading.value = true
  try {
    const res = await getConfigVersions(activeMenu.value)
    versionList.value = res.data || []
  } catch (e) {
    versionList.value = []
  } finally {
    versionLoading.value = false
  }
}

async function rollbackVersion(row) {
  try {
    await ElMessageBox.confirm(
      `确认回滚到 #${row.id}（${formatTime(row.createTime)}）的配置？`,
      '配置回滚',
      { type: 'warning' }
    )
    await rollbackConfigVersion(activeMenu.value, row.id)
    ElMessage.success('配置已回滚')
    versionVisible.value = false
    handleMenuChange(activeMenu.value)
  } catch (e) {
    // 取消或失败
  }
}

onMounted(() => {
  fetchBilling()
})
</script>

<template>
  <div class="config-center std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">CONFIGURATION CENTER · 3 MODULES</span>
        <h1 class="std-page-title">配置中心</h1>
        <p class="std-page-lede">系统全局参数配置 · 保存后 60 秒内生效，支持版本回滚</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="openVersions">版本记录</el-button>
      </div>
    </header>

    <div class="std-config-layout">
      <!-- 左侧子导航 -->
      <aside class="std-config-side">
        <nav class="config-nav">
          <button
            v-for="item in menuItems"
            :key="item.key"
            type="button"
            class="config-nav-item"
            :class="{ active: activeMenu === item.key }"
            @click="handleMenuChange(item.key)"
          >
            <el-icon class="config-nav-icon"><component :is="item.icon" /></el-icon>
            <span class="config-nav-label">{{ item.label }}</span>
          </button>
        </nav>
      </aside>

      <!-- 右侧表单区 -->
      <main v-loading="loading" class="std-config-main">
        <transition name="fade-slide" mode="out-in">
          <!-- 计费规则 -->
          <section v-if="activeMenu === 'billing'" key="billing" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">01</span>
              <h2 class="std-section-title">计费规则配置</h2>
              <span class="std-section-sub">Billing</span>
            </div>
            <div class="std-section-body">
              <el-form :model="billingForm" label-width="120px" class="std-form">
                <el-form-item label="积分兑换比例">
                  <el-input-number
                    v-model="billingForm.pointsPerYuan"
                    :min="1"
                    :max="10000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分/元</span>
                </el-form-item>
                <el-form-item label="最低充值积分">
                  <el-input-number
                    v-model="billingForm.rechargeMinPoints"
                    :min="0"
                    :max="1000000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分</span>
                </el-form-item>
                <el-form-item label="最高充值积分">
                  <el-input-number
                    v-model="billingForm.rechargeMaxPoints"
                    :min="0"
                    :max="10000000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分</span>
                </el-form-item>
                <el-form-item label="每日免费配额">
                  <el-input-number
                    v-model="billingForm.freeDailyQuota"
                    :min="0"
                    :max="1000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分/天</span>
                </el-form-item>
                <el-form-item label="消耗比例">
                  <el-input-number
                    v-model="billingForm.consumeRatio"
                    :min="0.1"
                    :max="10"
                    :step="0.1"
                    :precision="2"
                    class="mono-input"
                  />
                  <span class="form-unit">倍率</span>
                </el-form-item>
                <el-form-item label="是否开启退款">
                  <el-switch v-model="billingForm.refundEnabled" />
                  <span class="switch-state" :class="{ on: billingForm.refundEnabled }">
                    {{ billingForm.refundEnabled ? 'ON' : 'OFF' }}
                  </span>
                </el-form-item>
              </el-form>
              <div class="std-form-actions">
                <el-button type="primary" @click="handleSaveBilling">保存</el-button>
              </div>
            </div>
          </section>

          <!-- 会员配置 -->
          <section v-else-if="activeMenu === 'membership'" key="membership" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">02</span>
              <h2 class="std-section-title">会员配置</h2>
              <span class="std-section-sub">Membership</span>
            </div>
            <div class="std-section-body">
              <el-form :model="membershipForm" label-width="120px" class="std-form">
                <div class="form-chapter">
                  <h3 class="form-chapter-title">免费版</h3>
                  <span class="form-chapter-en">FREE</span>
                </div>
                <el-form-item label="免费用户积分">
                  <el-input-number
                    v-model="membershipForm.freePoints"
                    :min="0"
                    :max="100000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分</span>
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">专业版</h3>
                  <span class="form-chapter-en">PROFESSIONAL</span>
                </div>
                <el-form-item label="专业版月费">
                  <el-input-number
                    v-model="membershipForm.proMonthlyPrice"
                    :min="0"
                    :max="99999"
                    class="mono-input"
                  />
                  <span class="form-unit">元/月</span>
                </el-form-item>
                <el-form-item label="专业版月积分">
                  <el-input-number
                    v-model="membershipForm.proMonthlyPoints"
                    :min="0"
                    :max="1000000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分/月</span>
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">企业版</h3>
                  <span class="form-chapter-en">ENTERPRISE</span>
                </div>
                <el-form-item label="企业版月费">
                  <el-input-number
                    v-model="membershipForm.enterpriseMonthlyPrice"
                    :min="0"
                    :max="99999"
                    class="mono-input"
                  />
                  <span class="form-unit">元/月</span>
                </el-form-item>
                <el-form-item label="企业版月积分">
                  <el-input-number
                    v-model="membershipForm.enterpriseMonthlyPoints"
                    :min="0"
                    :max="10000000"
                    class="mono-input"
                  />
                  <span class="form-unit">积分/月</span>
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">试用</h3>
                  <span class="form-chapter-en">TRIAL</span>
                </div>
                <el-form-item label="试用天数">
                  <el-input-number
                    v-model="membershipForm.trialDays"
                    :min="0"
                    :max="90"
                    class="mono-input"
                  />
                  <span class="form-unit">天</span>
                </el-form-item>
              </el-form>
              <div class="std-form-actions">
                <el-button type="primary" @click="handleSaveMembership">保存</el-button>
              </div>
            </div>
          </section>

          <!-- 系统参数 -->
          <section v-else-if="activeMenu === 'system'" key="system" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">03</span>
              <h2 class="std-section-title">系统参数</h2>
              <span class="std-section-sub">System</span>
            </div>
            <div class="std-section-body">
              <el-form :model="systemForm" label-width="120px" class="std-form">
                <div class="form-chapter">
                  <h3 class="form-chapter-title">站点信息</h3>
                  <span class="form-chapter-en">SITE</span>
                </div>
                <el-form-item label="站点名称">
                  <el-input v-model="systemForm.siteName" style="width: 360px" />
                </el-form-item>
                <el-form-item label="站点URL">
                  <el-input v-model="systemForm.siteUrl" class="mono-input" style="width: 360px" />
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">注册策略</h3>
                  <span class="form-chapter-en">REGISTRATION</span>
                </div>
                <el-form-item label="开放注册">
                  <el-switch v-model="systemForm.registerEnabled" />
                  <span class="switch-state" :class="{ on: systemForm.registerEnabled }">
                    {{ systemForm.registerEnabled ? 'ON' : 'OFF' }}
                  </span>
                </el-form-item>
                <el-form-item label="强制邮箱验证">
                  <el-switch v-model="systemForm.emailVerifyRequired" />
                  <span class="switch-state" :class="{ on: systemForm.emailVerifyRequired }">
                    {{ systemForm.emailVerifyRequired ? 'ON' : 'OFF' }}
                  </span>
                </el-form-item>
                <el-form-item label="注册赠送积分">
                  <el-input-number
                    v-model="systemForm['register.gift_points']"
                    :min="0"
                    :max="100000"
                    :step="10"
                    class="mono-input"
                  />
                  <span class="form-unit">积分</span>
                  <div class="form-tip">新用户注册时自动赠送的积分数量</div>
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">运行模式与体验限额</h3>
                  <span class="form-chapter-en">RUNTIME MODE</span>
                </div>
                <el-form-item label="运行模式">
                  <el-radio-group v-model="systemForm.runMode">
                    <el-radio value="experience">体验模式</el-radio>
                    <el-radio value="production">正式模式</el-radio>
                  </el-radio-group>
                  <div class="form-tip">
                    体验模式允许模拟支付，并按下方限额限制高成本功能（与会员等级无关）；正式模式禁用模拟支付，请配置在线支付。
                  </div>
                </el-form-item>
                <el-form-item label="每日文本次数">
                  <el-input-number
                    v-model="systemForm.experienceTextDailyLimit"
                    :min="0"
                    :max="10000"
                    class="mono-input"
                  />
                  <span class="form-unit">次/人/天</span>
                </el-form-item>
                <el-form-item label="每日图片次数">
                  <el-input-number
                    v-model="systemForm.experienceImageDailyLimit"
                    :min="0"
                    :max="10000"
                    class="mono-input"
                  />
                  <span class="form-unit">次/人/天</span>
                </el-form-item>
                <el-form-item label="每日视频次数">
                  <el-input-number
                    v-model="systemForm.experienceVideoDailyLimit"
                    :min="0"
                    :max="10000"
                    class="mono-input"
                  />
                  <span class="form-unit">次/人/天</span>
                  <div class="form-tip">仅在体验模式生效；0 表示不限制。</div>
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">任务参数</h3>
                  <span class="form-chapter-en">TASK</span>
                </div>
                <el-form-item label="任务最大并发数">
                  <el-input-number
                    v-model="systemForm.taskMaxConcurrency"
                    :min="1"
                    :max="100"
                    class="mono-input"
                  />
                  <span class="form-unit">个</span>
                </el-form-item>
                <el-form-item label="任务超时">
                  <el-input-number
                    v-model="systemForm.taskTimeoutMs"
                    :min="10000"
                    :max="3600000"
                    :step="10000"
                    class="mono-input"
                  />
                  <span class="form-unit">ms</span>
                </el-form-item>

                <div class="form-chapter">
                  <h3 class="form-chapter-title">运维开关</h3>
                  <span class="form-chapter-en">OPERATIONS</span>
                </div>
                <el-form-item label="内容审核启用">
                  <el-switch v-model="systemForm.auditEnabled" />
                  <span class="switch-state" :class="{ on: systemForm.auditEnabled }">
                    {{ systemForm.auditEnabled ? 'ON' : 'OFF' }}
                  </span>
                </el-form-item>
                <el-form-item label="维护模式">
                  <el-switch v-model="systemForm.maintenanceMode" />
                  <span class="switch-state" :class="{ on: systemForm.maintenanceMode }">
                    {{ systemForm.maintenanceMode ? 'ON' : 'OFF' }}
                  </span>
                </el-form-item>
              </el-form>
              <div class="std-form-actions">
                <el-button type="primary" @click="handleSaveSystem">保存</el-button>
              </div>
            </div>
          </section>
        </transition>
      </main>
    </div>

    <el-dialog
      v-model="versionVisible"
      :title="`版本记录 · ${groupLabels[activeMenu] || activeMenu}`"
      width="720px"
    >
      <el-table v-loading="versionLoading" :data="versionList" style="width: 100%">
        <el-table-column prop="id" label="版本" width="90" align="center">
          <template #default="{ row }">#{{ row.id }}</template>
        </el-table-column>
        <el-table-column prop="changeSummary" label="变更说明" min-width="180" show-overflow-tooltip />
        <el-table-column prop="operator" label="操作人" width="120" />
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="center">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="rollbackVersion(row)"
              >回滚</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!versionLoading && versionList.length === 0" class="std-empty">
        <p class="std-empty-title">暂无版本记录</p>
      </div>
      <template #footer>
        <el-button @click="versionVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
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

/* ============ 表单章节小标题 ============ */
.form-chapter {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 16px 0 6px;
  margin-top: 4px;
  border-bottom: 1px solid var(--ds-border-light);
}

.form-chapter:first-child {
  padding-top: 0;
  margin-top: 0;
}

.form-chapter-title {
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0;
  letter-spacing: -0.01em;
}

.form-chapter-en {
  font-family: var(--ds-font-body);
  font-size: 10px;
  text-transform: none;
  letter-spacing: 0.2em;
  color: var(--ds-text-tertiary);
  font-weight: 500;
}

/* ============ 单位 / 开关状态 / 提示 ============ */
.form-unit {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.04em;
  margin-left: 4px;
}

.switch-state {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  letter-spacing: 0.1em;
  color: var(--ds-text-tertiary);
  min-width: 28px;
  text-align: center;
  padding: 2px 6px;
  border: 1px solid var(--ds-border);
  border-radius: 4px;
  background: var(--ds-bg);
  margin-left: 12px;
  transition: all 0.2s ease;
}

.switch-state.on {
  color: var(--ds-success);
  border-color: var(--ds-success);
  background: rgba(79, 157, 108, 0.08);
}

.form-tip {
  margin-top: 8px;
  font-family: var(--ds-font-body);
  font-size: 11px;
  color: var(--ds-text-tertiary);
  line-height: 1.5;
  padding: 6px 12px;
  border: 1px solid var(--ds-border);
  border-left: 2px solid var(--ds-primary);
  border-radius: 4px;
  background: var(--ds-bg);
  max-width: 360px;
}

/* ============ 表单底部操作区 ============ */
.std-form-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
  padding-top: 16px;
  border-top: 1px solid var(--ds-border-light);
}

/* ============ mono input 字体 ============ */
:deep(.mono-input .el-input__inner) {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  letter-spacing: 0.02em;
}

:deep(.el-input-number) {
  width: 160px;
}

/* ============ 响应式 ============ */
@media (max-width: 768px) {
  .std-config-layout {
    flex-direction: column;
  }

  .std-config-side {
    width: 100%;
  }

  .config-nav {
    position: relative;
    top: 0;
    flex-direction: row;
    overflow-x: auto;
  }

  .config-nav-item {
    flex-shrink: 0;
  }
}
</style>
