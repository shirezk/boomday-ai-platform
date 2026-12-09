<script setup>
import { computed, reactive, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { MagicStick, Loading } from '@element-plus/icons-vue'
import { createTaskMarketTask, breakdownTask } from '../../api/taskMarket'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import { useAuthStore } from '../../store/auth'
import PointsEstimate from '../../components/PointsEstimate.vue'

const router = useRouter()
const authStore = useAuthStore()

const platformOptions = [
  { value: 'douyin', label: '抖音' },
  { value: 'xiaohongshu', label: '小红书' },
  { value: 'wechat', label: '微信视频号' },
  { value: 'wechat_mp', label: '公众号' },
  { value: 'bilibili', label: '哔哩哔哩' },
  { value: 'kuaishou', label: '快手' },
  { value: 'weibo', label: '微博' }
]

const settlementOptions = [
  { value: 'CPS', label: 'CPS 按销售分成' },
  { value: 'CPE', label: 'CPE 按互动量' },
  { value: 'CPM', label: 'CPM 按曝光量' }
]

const settlementDesc = {
  CPS: '按实际成交单数结算，单价 × 销售数量',
  CPE: '按互动量结算，单价 × 互动次数',
  CPM: '按曝光量结算，单价 × (曝光量 / 1000)'
}

const active = ref(0)
const submitting = ref(false)

const featureCost = ref(0)
const featureEnabled = ref(true)
const points = ref(null)

const formRef = ref(null)

const form = reactive({
  title: '',
  description: '',
  platform: '',
  settlementType: '',
  pricePerUnit: null,
  totalBudget: null,
  maxPerUser: 1,
  totalSlots: null,
  fanLimitMin: null,
  fanLimitMax: null,
  deadline: null
})

const rules = {
  title: [{ required: true, message: '请输入任务标题', trigger: 'blur' }],
  description: [{ required: false }],
  platform: [{ required: true, message: '请选择目标平台', trigger: 'change' }],
  settlementType: [{ required: true, message: '请选择结算类型', trigger: 'change' }],
  pricePerUnit: [
    { required: true, message: '请输入单价', trigger: 'blur' },
    { type: 'number', message: '单价必须为数字' }
  ],
  totalBudget: [
    { required: true, message: '请输入总预算', trigger: 'blur' },
    { type: 'number', message: '总预算必须为数字' }
  ],
  totalSlots: [
    { required: true, message: '请输入总名额', trigger: 'blur' },
    { type: 'number', min: 1, message: '总名额必须大于0' }
  ],
  maxPerUser: [
    { required: true, message: '请输入每人限接数', trigger: 'blur' },
    { type: 'number', min: 1, message: '至少为1' }
  ],
  deadline: [{ required: true, message: '请选择截止日期', trigger: 'change' }]
}

const stepTitles = ['基本信息', '平台与结算', '预算与名额', '粉丝限制', '确认提交']

// 发布任务按总预算冻结积分（1 元 = 1 积分，向上取整），与后端扣减规则保持一致
const freezePoints = computed(() => {
  const budget = Number(form.totalBudget)
  if (!Number.isFinite(budget) || budget <= 0) return 0
  return Math.ceil(budget)
})
const currentBalance = computed(() => Number(points.value ?? 0))
// 余额未知（接口失败）时不拦截提交，最终以后端校验为准
const insufficientPoints = computed(
  () => points.value != null && freezePoints.value > 0 && currentBalance.value < freezePoints.value
)

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('task_breakdown')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

onMounted(() => {
  // 首屏校验登录态，未登录立即提示并弹出登录框，避免填完 5 步才 401
  if (!authStore.isLoggedIn) {
    ElMessage.warning('发布任务需要先登录')
    authStore.openAuthModal('login', '/tasks-market/create')
    return
  }
  fetchFeatureCost()
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
})

/* ========== AI 任务拆解 ========== */
const breakdownLoading = ref(false)
const breakdownVisible = ref(false)
const breakdownResult = ref(null)

const difficultyColors = {
  easy: 'success',
  medium: 'warning',
  hard: 'danger'
}

async function handleBreakdown() {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.description || form.description.trim().length < 5) {
    ElMessage.warning('请先输入任务描述（至少 5 个字）')
    return
  }
  breakdownLoading.value = true
  breakdownVisible.value = true
  breakdownResult.value = null
  try {
    const res = await breakdownTask({
      title: form.title,
      description: form.description
    })
    breakdownResult.value = res
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('任务拆解失败，请重试')
    }
  } finally {
    breakdownLoading.value = false
  }
}

async function validateCurrentStep() {
  if (!formRef.value) return true
  const fieldsByStep = [
    ['title', 'description'],
    ['platform', 'settlementType', 'pricePerUnit'],
    ['totalBudget', 'totalSlots', 'maxPerUser'],
    [], // 粉丝限制可选，不强制校验
    ['deadline']
  ]
  const fields = fieldsByStep[active.value] || []
  if (fields.length === 0) return true
  try {
    await formRef.value.validateField(fields)
    return true
  } catch (e) {
    return false
  }
}

async function next() {
  const ok = await validateCurrentStep()
  if (!ok) {
    ElMessage.warning('请先完善当前步骤信息')
    return
  }
  if (active.value === 3) {
    // 粉丝限制校验
    if (
      form.fanLimitMin != null &&
      form.fanLimitMax != null &&
      form.fanLimitMin > form.fanLimitMax
    ) {
      ElMessage.warning('粉丝数下限不能大于上限')
      return
    }
  }
  if (active.value === 4) return
  active.value += 1
}

function prev() {
  if (active.value === 0) return
  active.value -= 1
}

async function submit() {
  if (!authStore.isLoggedIn) {
    ElMessage.warning('发布任务需要先登录')
    authStore.openAuthModal('login', '/tasks-market/create')
    return
  }
  const ok = await validateCurrentStep()
  if (!ok) {
    ElMessage.warning('请选择截止日期')
    return
  }
  if (!form.deadline) {
    ElMessage.warning('请选择截止日期')
    return
  }
  // 预算与单价校验
  if (Number(form.totalBudget) < Number(form.pricePerUnit)) {
    ElMessage.warning('总预算不能小于单价')
    return
  }
  // 截止日期校验
  const now = new Date()
  let dl = form.deadline
  if (typeof dl === 'string') dl = new Date(dl.replace(' ', 'T'))
  if (dl instanceof Date && dl.getTime() <= now.getTime()) {
    ElMessage.warning('截止日期必须晚于当前时间')
    return
  }
  // 发布前校验积分余额：发布后将按总预算冻结积分
  if (insufficientPoints.value) {
    ElMessage.warning(
      `积分不足：发布该任务需冻结 ${freezePoints.value} 积分，当前余额 ${currentBalance.value} 积分`
    )
    return
  }
  submitting.value = true
  try {
    const payload = { ...form }
    // 转换截止日期为 ISO 字符串（去掉时区后缀以匹配 LocalDateTime）
    if (payload.deadline instanceof Date) {
      const pad = (n) => String(n).padStart(2, '0')
      const d = payload.deadline
      payload.deadline = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:00`
    }
    await createTaskMarketTask(payload)
    ElMessage.success(`任务发布成功，已冻结 ${freezePoints.value} 积分作为预算`)
    router.push('/tasks-market/my')
  } catch (e) {
    /* ignore */
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="create-task-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">发布推广任务</h1>
        <p class="page-subtitle">分步填写任务信息，发布后将自动开放接取</p>
      </div>

      <el-card shadow="never" class="form-card">
        <el-steps :active="active" finish-status="success" align-center>
          <el-step v-for="(t, i) in stepTitles" :key="i" :title="t" />
        </el-steps>

        <el-form ref="formRef" :model="form" :rules="rules" label-width="120px" class="step-form">
          <!-- Step 1 基本信息 -->
          <div v-show="active === 0" class="step-pane">
            <el-form-item label="任务标题" prop="title">
              <el-input
                v-model="form.title"
                placeholder="例如：夏季防晒新品种草推广"
                maxlength="100"
                show-word-limit
              />
            </el-form-item>
            <el-form-item label="任务描述" prop="description">
              <el-input
                v-model="form.description"
                type="textarea"
                :rows="4"
                placeholder="详细描述任务要求、目标受众、内容方向等"
                maxlength="1000"
                show-word-limit
              />
              <PointsEstimate
                :balance="points ?? 0"
                :cost="featureCost"
                :enabled="featureEnabled"
                feature-label="AI 智能拆解"
              />
              <div class="breakdown-action">
                <el-button
                  size="small"
                  type="primary"
                  plain
                  :loading="breakdownLoading"
                  :disabled="!featureEnabled"
                  @click="handleBreakdown"
                >
                  <el-icon style="margin-right: 4px"><MagicStick /></el-icon>
                  AI 智能拆解任务
                </el-button>
                <span class="breakdown-tip">输入任务描述后，AI 自动拆解为可执行子任务</span>
              </div>
            </el-form-item>
          </div>

          <!-- Step 2 平台与结算 -->
          <div v-show="active === 1" class="step-pane">
            <el-form-item label="目标平台" prop="platform">
              <el-select v-model="form.platform" placeholder="请选择平台" style="width: 100%">
                <el-option
                  v-for="o in platformOptions"
                  :key="o.value"
                  :value="o.value"
                  :label="o.label"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="结算类型" prop="settlementType">
              <el-select
                v-model="form.settlementType"
                placeholder="请选择结算类型"
                style="width: 100%"
              >
                <el-option
                  v-for="o in settlementOptions"
                  :key="o.value"
                  :value="o.value"
                  :label="o.label"
                />
              </el-select>
              <div v-if="form.settlementType" class="field-tip">
                {{ settlementDesc[form.settlementType] }}
              </div>
            </el-form-item>
            <el-form-item label="单价（元）" prop="pricePerUnit">
              <el-input-number
                v-model="form.pricePerUnit"
                :min="0.01"
                :precision="2"
                :step="1"
                controls-position="right"
                style="width: 100%"
              />
              <div class="field-tip">CPS 为单笔销售分成；CPE 为单次互动；CPM 为每千次曝光</div>
            </el-form-item>
          </div>

          <!-- Step 3 预算与名额 -->
          <div v-show="active === 2" class="step-pane">
            <el-form-item label="总预算（元）" prop="totalBudget">
              <el-input-number
                v-model="form.totalBudget"
                :min="0.01"
                :precision="2"
                :step="100"
                controls-position="right"
                style="width: 100%"
              />
              <div class="field-tip">
                发布后将按总预算冻结对应积分（1 元 = 1 积分，向上取整），用于后续结算发放
              </div>
              <div class="freeze-box" :class="{ danger: insufficientPoints }">
                <div class="freeze-row">
                  <span>需冻结积分</span>
                  <span class="freeze-num">{{ freezePoints }} 积分</span>
                </div>
                <div class="freeze-row">
                  <span>当前积分余额</span>
                  <span class="freeze-num">{{ currentBalance }} 积分</span>
                </div>
                <div v-if="insufficientPoints" class="freeze-warn">
                  积分不足，还需 {{ freezePoints - currentBalance }} 积分，请先充值或完成任务赚取积分
                </div>
              </div>
            </el-form-item>
            <el-form-item label="总名额" prop="totalSlots">
              <el-input-number
                v-model="form.totalSlots"
                :min="1"
                :step="1"
                controls-position="right"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="每人限接数" prop="maxPerUser">
              <el-input-number
                v-model="form.maxPerUser"
                :min="1"
                :step="1"
                controls-position="right"
                style="width: 100%"
              />
            </el-form-item>
          </div>

          <!-- Step 4 粉丝限制 -->
          <div v-show="active === 3" class="step-pane">
            <div class="step-tip">
              粉丝数限制为可选项，不填表示不限。当前达人粉丝数据暂未接入，仅作记录用途。
            </div>
            <el-form-item label="粉丝数下限" prop="fanLimitMin">
              <el-input-number
                v-model="form.fanLimitMin"
                :min="0"
                :step="100"
                controls-position="right"
                style="width: 100%"
                placeholder="可选"
              />
            </el-form-item>
            <el-form-item label="粉丝数上限" prop="fanLimitMax">
              <el-input-number
                v-model="form.fanLimitMax"
                :min="0"
                :step="100"
                controls-position="right"
                style="width: 100%"
                placeholder="可选"
              />
            </el-form-item>
          </div>

          <!-- Step 5 确认提交 -->
          <div v-show="active === 4" class="step-pane">
            <el-form-item label="截止日期" prop="deadline">
              <el-date-picker
                v-model="form.deadline"
                type="datetime"
                placeholder="选择截止日期时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm:ss"
                style="width: 100%"
              />
            </el-form-item>
            <div class="confirm-box">
              <div class="confirm-title">请确认任务信息</div>
              <div class="confirm-row">
                <span class="ck">标题</span><span>{{ form.title || '-' }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">平台</span>
                <span>{{
                  platformOptions.find((o) => o.value === form.platform)?.label ||
                  form.platform ||
                  '-'
                }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">结算类型</span>
                <span>{{
                  settlementOptions.find((o) => o.value === form.settlementType)?.label ||
                  form.settlementType ||
                  '-'
                }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">单价</span><span>¥{{ form.pricePerUnit }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">总预算</span><span>¥{{ form.totalBudget }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">冻结积分</span>
                <span :class="{ 'freeze-danger': insufficientPoints }">
                  {{ freezePoints }} 积分（当前余额 {{ currentBalance }} 积分）
                </span>
              </div>
              <div class="confirm-row">
                <span class="ck">总名额</span><span>{{ form.totalSlots }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">每人限接</span><span>{{ form.maxPerUser }}</span>
              </div>
              <div class="confirm-row">
                <span class="ck">粉丝限制</span>
                <span>
                  <template v-if="form.fanLimitMin != null || form.fanLimitMax != null">
                    {{ form.fanLimitMin ?? 0 }} ~ {{ form.fanLimitMax ?? '不限' }}
                  </template>
                  <template v-else>不限</template>
                </span>
              </div>
              <div class="confirm-row">
                <span class="ck">截止日期</span><span>{{ form.deadline || '-' }}</span>
              </div>
            </div>
          </div>
        </el-form>

        <div class="step-actions">
          <el-button :disabled="active === 0" @click="prev">上一步</el-button>
          <el-button v-if="active < 4" type="primary" @click="next">下一步</el-button>
          <el-button
            v-else
            type="primary"
            :loading="submitting"
            :disabled="insufficientPoints"
            @click="submit"
            >提交发布</el-button
          >
        </div>
        <div v-if="active === 4 && insufficientPoints" class="submit-warn">
          积分不足，无法发布任务。可前往
          <el-link type="primary" :underline="false" @click="router.push('/credits/recharge')"
            >积分充值</el-link
          >
          或接取任务赚取积分。
        </div>
      </el-card>

      <!-- AI 任务拆解弹窗 -->
      <el-dialog
        v-model="breakdownVisible"
        title="AI 任务拆解"
        width="min(700px, 94vw)"
        class="breakdown-dialog resizable-dialog"
      >
        <div v-if="breakdownLoading" class="breakdown-loading">
          <el-icon class="is-loading"><Loading /></el-icon>
          <p>AI 正在拆解任务，请稍候...</p>
        </div>

        <div v-else-if="breakdownResult" class="breakdown-content">
          <div class="bd-summary">
            <div class="bd-title">{{ breakdownResult.taskTitle }}</div>
            <p class="bd-desc">{{ breakdownResult.summary }}</p>
            <div class="bd-meta">
              <span class="bd-meta-item"
                >预估总时间：{{ breakdownResult.estimatedDuration || '-' }}</span
              >
            </div>
          </div>

          <div
            v-if="breakdownResult.requiredSkills && breakdownResult.requiredSkills.length"
            class="bd-skills"
          >
            <span class="bd-section-label">所需技能：</span>
            <el-tag
              v-for="skill in breakdownResult.requiredSkills"
              :key="skill"
              size="small"
              class="skill-tag"
              >{{ skill }}</el-tag
            >
          </div>

          <div class="bd-subtasks">
            <div class="bd-section-label">
              子任务列表（{{ breakdownResult.subTasks?.length || 0 }} 个）
            </div>
            <div v-for="sub in breakdownResult.subTasks" :key="sub.step" class="subtask-item">
              <div class="subtask-header">
                <span class="subtask-step">{{ sub.step }}</span>
                <span class="subtask-name">{{ sub.name }}</span>
                <el-tag :type="difficultyColors[sub.difficulty] || 'info'" size="small">{{
                  sub.difficulty
                }}</el-tag>
                <span class="subtask-time">{{ sub.estimatedTime }}</span>
              </div>
              <p class="subtask-desc">{{ sub.description }}</p>
              <div v-if="sub.dependencies && sub.dependencies.length" class="subtask-deps">
                依赖步骤：{{ sub.dependencies.join(', ') }}
              </div>
            </div>
          </div>

          <div v-if="breakdownResult.executionOrder" class="bd-section">
            <div class="bd-section-label">执行顺序</div>
            <p class="bd-section-text">{{ breakdownResult.executionOrder }}</p>
          </div>

          <div v-if="breakdownResult.notes && breakdownResult.notes.length" class="bd-section">
            <div class="bd-section-label">注意事项</div>
            <ul class="bd-notes">
              <li v-for="(note, i) in breakdownResult.notes" :key="i">{{ note }}</li>
            </ul>
          </div>
        </div>

        <div v-else class="breakdown-empty">
          <p>拆解结果为空，请重试</p>
        </div>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.create-task-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .create-task-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .create-task-page {
    padding: 20px 16px 48px;
  }
}
.page-inner {
  max-width: 860px;
  margin: 0 auto;
}
.page-header {
  margin-bottom: 20px;
}
.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin: 0 0 8px;
}
.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0;
}
.form-card {
  border-radius: 14px;
  border: 1px solid var(--ds-border, #e5e7eb);
}
.step-form {
  margin-top: 28px;
}
.step-pane {
  min-height: 220px;
}
.field-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  line-height: 1.6;
  margin-top: 4px;
}
.freeze-box {
  width: 100%;
  margin-top: 10px;
  padding: 12px 16px;
  border-radius: 10px;
  background: var(--ds-bg-page, #f9fafb);
  border: 1px solid var(--ds-border, #e5e7eb);
  font-size: 13px;
}
.freeze-box.danger {
  border-color: #fecaca;
  background: #fef2f2;
}
.freeze-row {
  display: flex;
  justify-content: space-between;
  padding: 3px 0;
  color: var(--ds-text-secondary, #6b7280);
}
.freeze-num {
  font-weight: 700;
  color: var(--ds-text, #1f2937);
}
.freeze-warn {
  margin-top: 6px;
  color: #dc2626;
  font-size: 12px;
  line-height: 1.5;
}
.freeze-danger {
  color: #dc2626;
  font-weight: 600;
}
.submit-warn {
  margin-top: 12px;
  text-align: center;
  font-size: 13px;
  color: #dc2626;
}
.step-tip {
  font-size: 13px;
  color: var(--ds-text-tertiary, #9ca3af);
  background: var(--ds-bg-page, #f9fafb);
  padding: 10px 14px;
  border-radius: 8px;
  margin-bottom: 18px;
}
.confirm-box {
  background: var(--ds-bg-page, #f9fafb);
  border: 1px solid var(--ds-border, #f0f0f0);
  border-radius: 10px;
  padding: 16px 20px;
  margin-top: 8px;
}
.confirm-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin-bottom: 12px;
}
.confirm-row {
  display: flex;
  font-size: 13px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--ds-border, #ececec);
}
.confirm-row:last-child {
  border-bottom: none;
}
.ck {
  flex: 0 0 110px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.step-actions {
  margin-top: 24px;
  display: flex;
  justify-content: center;
  gap: 12px;
}

/* AI 拆解按钮 */
.breakdown-action {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
}
.breakdown-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

/* 拆解弹窗 */
.breakdown-dialog :deep(.el-dialog__body) {
  padding: 20px 24px;
}
.breakdown-loading {
  text-align: center;
  padding: 48px 0;
  color: #909399;
}
.breakdown-loading .el-icon {
  font-size: 32px;
  margin-bottom: 12px;
}
.breakdown-content {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.bd-summary {
  background: #f5f7fa;
  border-radius: 8px;
  padding: 14px 18px;
}
.bd-title {
  font-size: 16px;
  font-weight: 700;
  color: #303133;
  margin-bottom: 6px;
}
.bd-desc {
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
  margin: 0 0 8px;
}
.bd-meta {
  font-size: 12px;
  color: #909399;
}
.bd-skills {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.bd-section-label {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  margin-right: 8px;
}
.skill-tag {
  margin: 2px;
}
.bd-subtasks {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.subtask-item {
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 12px 16px;
}
.subtask-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.subtask-step {
  width: 22px;
  height: 22px;
  background: #409eff;
  color: #fff;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  flex-shrink: 0;
}
.subtask-name {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  flex: 1;
}
.subtask-time {
  font-size: 12px;
  color: #909399;
}
.subtask-desc {
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
  margin: 0 0 4px;
  padding-left: 30px;
}
.subtask-deps {
  font-size: 12px;
  color: #909399;
  padding-left: 30px;
}
.bd-section {
  background: #f5f7fa;
  border-radius: 8px;
  padding: 12px 18px;
}
.bd-section-text {
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
  margin: 6px 0 0;
}
.bd-notes {
  margin: 6px 0 0;
  padding-left: 20px;
}
.bd-notes li {
  font-size: 13px;
  color: #606266;
  line-height: 1.8;
}
.breakdown-empty {
  text-align: center;
  padding: 32px;
  color: #909399;
}
</style>
