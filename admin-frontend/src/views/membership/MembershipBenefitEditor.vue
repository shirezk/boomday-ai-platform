<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getMembershipBenefits,
  updateMembershipBenefit,
  listMemberships
} from '../../api/membership'
import { pageLlmModels } from '../../api/llmModel'
import { listUserSidePermissions } from '../../api/permission'

/* ============================================================
 * 等级定义（从会员等级配置动态读取，不再硬编码 1-4 档）
 * ========================================================== */
const levels = ref([])

function normalizeLevel(m) {
  return {
    value: m.level,
    label: m.name || `L${m.level}`,
    tag: `L${m.level}`,
    desc: m.description || (m.enabled === 0 ? '已停用' : '会员等级')
  }
}

async function loadLevels() {
  try {
    const res = await listMemberships()
    const list = (res.data || [])
      .filter((m) => m && m.level != null)
      .sort((a, b) => a.level - b.level)
      .map(normalizeLevel)
    levels.value = list
  } catch (e) {
    levels.value = []
  }
  if (!levels.value.length) {
    // 接口异常时至少保证编辑可用，避免页面空白
    levels.value = [
      { value: 1, label: '免费', tag: 'L1', desc: '基础体验' }
    ]
  }
  if (activeLevel.value == null) {
    activeLevel.value = levels.value[0].value
  }
}

/* ============================================================
 * 权限码选项（默认硬编码，优先用后端接口）
 * ========================================================== */
const PERMISSION_OPTIONS = [
  // 语音
  { label: '预置音色TTS', value: 'user:voice:tts' },
  { label: '文本设计音色TTS', value: 'user:voice:tts_design' },
  { label: '音频复刻音色TTS', value: 'user:voice:tts_clone' },
  // AI营销 - 平台级
  { label: '小红书', value: 'user:marketing:xiaohongshu' },
  { label: '抖音', value: 'user:marketing:douyin' },
  { label: 'B站', value: 'user:marketing:bilibili' },
  { label: '微信公众号', value: 'user:marketing:wechat' },
  { label: '微博', value: 'user:marketing:weibo' },
  { label: '知乎', value: 'user:marketing:zhihu' },
  // 电商详情页（权限码,非功能码）
  { label: '电商-商品套图', value: 'user:ecommerce:product_set', category: 'ecommerce' },
  { label: '电商-A+详情', value: 'user:ecommerce:aplus', category: 'ecommerce' },
  { label: '电商-服饰穿搭', value: 'user:ecommerce:wearing', category: 'ecommerce' },
  { label: '电商-爆款图复刻', value: 'user:ecommerce:replica', category: 'ecommerce' },
  { label: '电商-详情页', value: 'user:ecommerce:detail_page', category: 'ecommerce' },
  { label: '电商-商品换背景', value: 'user:ecommerce:change_bg', category: 'ecommerce' },
  { label: '电商-商品白底图', value: 'user:ecommerce:white_bg', category: 'ecommerce' },
  { label: '电商-商品多视角图', value: 'user:ecommerce:multi_view', category: 'ecommerce' },
  // 其他
  { label: '智能客服', value: 'chatbot:use' },
  { label: '数据分析', value: 'data:use' },
  { label: 'AI Agent', value: 'aiagent:use' },
  { label: '平台账号管理', value: 'aitoearn:use' }
]

const permissionOptions = ref([...PERMISSION_OPTIONS])

/* ============================================================
 * 权限分组定义（按功能模块前缀归类）
 * ========================================================== */
const CATEGORY_MAP = {
  ai_create: 'AI创作',
  marketing: 'AI营销',
  voice: '语音服务',
  office: '办公工具',
  code: '代码助手',
  translate: '翻译',
  chatbot: '智能对话',
  data: '数据分析',
  document: '文档生成',
  prd: 'PRD生成',
  canvas: 'Canvas动画',
  db_design: '数据库设计',
  security: '安全审计',
  publish: '多平台发布',
  ecommerce: '电商详情页'
}

function matchPermissionGroup(option) {
  if (!option) return null
  const cat = option.category || ''
  return CATEGORY_MAP[cat] ? { key: cat, title: CATEGORY_MAP[cat] } : null
}

// 按 category 字段分组（过滤空组，未匹配项归入「其他」）
const permissionGroups = computed(() => {
  const buckets = {}
  const other = { key: 'other', title: '其他', items: [] }
  permissionOptions.value.forEach((opt) => {
    const g = matchPermissionGroup(opt)
    if (g) {
      if (!buckets[g.key]) {
        buckets[g.key] = { key: g.key, title: g.title, items: [] }
      }
      buckets[g.key].items.push(opt)
    } else {
      other.items.push(opt)
    }
  })
  const result = Object.values(buckets)
  if (other.items.length > 0) result.push(other)
  return result
})

/* ============================================================
 * 大模型选项
 * ========================================================== */
const modelOptions = ref([])

/* ============================================================
 * 大模型分类（6 大类，与 LlmModels.vue 保持一致）
 * ========================================================== */
const MODEL_CATEGORIES = [
  { key: 'language', label: '语言模型', types: ['text'] },
  { key: 'voice', label: '语音模型', types: ['tts', 'asr', 'voice_clone', 'voice_design'] },
  { key: 'image', label: '图片模型', types: ['image'] },
  { key: 'video', label: '视频模型', types: ['video'] },
  { key: 'embedding', label: '向量模型', types: ['embedding'] },
  { key: 'multimodal', label: '多模态模型', types: ['multimodal'] }
]

// 按分类分组（仅展示有模型的分类）
const groupedModelOptions = computed(() => {
  return MODEL_CATEGORIES.map((cat) => ({
    ...cat,
    models: modelOptions.value.filter((m) => cat.types.includes(m.modelType))
  })).filter((g) => g.models.length > 0)
})

/* ============================================================
 * 表单数据（按等级 key 存）
 * ========================================================== */
function defaultForm() {
  return {
    permissionCodes: [],
    modelIds: [],
    discount: 1.0,
    monthlyCredits: 0
  }
}

const formData = ref({})

const loading = ref(false)
const saving = ref({})

/* ============================================================
 * 主从联动：当前选中等级
 * ========================================================== */
const activeLevel = ref(null)

function selectLevel(level) {
  activeLevel.value = level
}

const activeLevelInfo = computed(
  () => levels.value.find((l) => l.value === activeLevel.value) || levels.value[0] || {}
)

const activeForm = computed(() => formData.value[activeLevel.value] || defaultForm())

const activeStats = computed(() => {
  const form = activeForm.value
  return {
    permCount: (form.permissionCodes || []).length,
    modelCount: (form.modelIds || []).length,
    discount: form.discount,
    credits: form.monthlyCredits
  }
})

/* ============================================================
 * 工具
 * ========================================================== */
function parseJsonArray(raw) {
  if (!raw) return []
  try {
    const arr = JSON.parse(raw)
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return []
  }
}

function normalizeModelIds(arr, models) {
  if (!Array.isArray(arr)) return []
  return arr.map((x) => {
    const hit = models.find((m) => m.id === x || String(m.id) === String(x))
    return hit ? hit.id : x
  })
}

function levelName(value) {
  const lv = levels.value.find((l) => l.value === value)
  return lv ? lv.label : `L${value}`
}

/* ============================================================
 * 数据加载
 * ========================================================== */
// 根据权限码前缀推导功能分组 category(用于权限分组展示)
function deriveCategory(code) {
  if (!code) return null
  if (code.startsWith('user:marketing:')) return 'marketing'
  if (code.startsWith('user:voice:')) return 'voice'
  if (code.startsWith('user:ecommerce:')) return 'ecommerce'
  if (code.startsWith('user:office_')) return 'office'
  if (code.startsWith('user:code_')) return 'code'
  if (code.startsWith('user:translate_')) return 'translate'
  if (code.startsWith('user:video_') || code === 'user:ai_image' || code === 'user:ai_video')
    return 'ai_create'
  if (code.startsWith('chatbot:')) return 'chatbot'
  if (code.startsWith('data:')) return 'data'
  if (code === 'user:drafts' || code === 'user:content_calendar') return 'publish'
  if (code === 'aiagent:use' || code.startsWith('aitoearn:')) return null
  return null
}

// 从后端权限表(sys_permission, platform=用户端)加载权限码列表
// 注意: 必须使用权限码(user:*)而非功能码(ecommerce:*)作为 checkbox value,
// 否则与 membership_benefit.permission_codes 存储的权限码不匹配,导致回显失败与权限校验失效
async function loadPermissionOptions() {
  try {
    const res = await listUserSidePermissions()
    const list = res.data
    if (Array.isArray(list) && list.length) {
      permissionOptions.value = list
        .map((p) => ({
          label: p.name || p.code,
          value: p.code,
          category: deriveCategory(p.code)
        }))
        .filter((p) => p.value)
    }
  } catch (e) {
    permissionOptions.value = [...PERMISSION_OPTIONS]
  }
}

async function loadModelOptions() {
  try {
    const res = await pageLlmModels({ current: 1, size: 1000 })
    const page = res.data || {}
    const records = page.records || []
    modelOptions.value = records.map((m) => ({
      id: m.id,
      name: m.name || m.modelName || m.displayName || `模型${m.id}`,
      modelType: m.modelType || 'text'
    }))
  } catch (e) {
    modelOptions.value = []
  }
}

async function loadBenefits() {
  loading.value = true
  try {
    const res = await getMembershipBenefits()
    const list = res.data || []
    // 按动态等级重置为默认
    levels.value.forEach((lv) => {
      formData.value[lv.value] = defaultForm()
    })
    list.forEach((b) => {
      if (!b || b.level == null) return
      if (!formData.value[b.level]) {
        // 权益表存在但等级表缺失时，仍然渲染出来，避免配置被隐藏
        formData.value[b.level] = defaultForm()
        levels.value.push({
          value: b.level,
          label: `L${b.level}`,
          tag: `L${b.level}`,
          desc: '权益配置中存在该等级'
        })
        levels.value.sort((a, b2) => a.value - b2.value)
      }
      formData.value[b.level] = {
        permissionCodes: parseJsonArray(b.permissionCodes),
        modelIds: normalizeModelIds(parseJsonArray(b.modelIds), modelOptions.value),
        discount: b.discount != null ? Number(b.discount) : 1.0,
        monthlyCredits: b.monthlyCredits != null ? Number(b.monthlyCredits) : 0
      }
    })
  } catch (e) {
    // ignore
  } finally {
    loading.value = false
  }
}

async function loadData() {
  // 先加载等级与选项，再加载权益（保证 modelIds 类型规范化）
  await loadLevels()
  await Promise.all([loadPermissionOptions(), loadModelOptions()])
  await loadBenefits()
}

/* ============================================================
 * 保存
 * ========================================================== */
async function saveLevel(level) {
  const form = formData.value[level]
  if (!form) return
  if (form.discount == null || form.discount < 0.6 || form.discount > 1.0) {
    ElMessage.warning(`${levelName(level)} 积分折扣需在 0.60 ~ 1.00 之间`)
    return
  }
  if (form.monthlyCredits == null || form.monthlyCredits < 0) {
    ElMessage.warning(`${levelName(level)} 月度积分额度需为非负数`)
    return
  }
  saving.value[level] = true
  try {
    await updateMembershipBenefit(level, {
      permissionCodes: JSON.stringify(form.permissionCodes || []),
      modelIds: JSON.stringify(form.modelIds || []),
      discount: form.discount,
      monthlyCredits: form.monthlyCredits
    })
    ElMessage.success(`${levelName(level)} 权益配置已保存`)
  } catch (e) {
    // ignore
  } finally {
    saving.value[level] = false
  }
}

onMounted(() => {
  loadData()
})
</script>

<template>
  <div class="benefit-editor std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Benefit Editor</span>
        <h1 class="std-page-title">权益配置</h1>
        <p class="std-page-lede">
          为每个会员等级配置功能访问权限、可用大模型、积分折扣与月度积分额度
        </p>
      </div>
      <div class="std-page-head-right">
        <el-button :loading="loading" @click="loadData">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div v-loading="loading" class="benefit-layout">
        <aside class="benefit-sider">
          <div class="benefit-sider-title">等级选择</div>
          <div class="benefit-level-list">
            <button
              v-for="lv in levels"
              :key="lv.value"
              type="button"
              class="benefit-level-card"
              :class="{ 'is-active': activeLevel === lv.value }"
              @click="selectLevel(lv.value)"
            >
              <div class="benefit-level-code">L{{ lv.value }}</div>
              <div class="benefit-level-name">{{ lv.label }}</div>
              <div class="benefit-level-desc">{{ lv.desc }}</div>
              <div class="benefit-level-stat">
                {{ (formData[lv.value]?.permissionCodes || []).length }} 权限 ·
                {{ (formData[lv.value]?.modelIds || []).length }} 模型
              </div>
            </button>
          </div>
        </aside>

        <section class="benefit-detail">
          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">I</span>
              <h2 class="std-section-title">{{ activeLevelInfo.label }} 等级配置</h2>
              <span class="std-section-sub">L{{ activeLevel }} · {{ activeLevelInfo.tag }}</span>
            </div>
            <div class="std-section-body">
              <div class="benefit-detail-stats">
                <div class="benefit-stat">
                  <span class="benefit-stat-label">功能权限</span>
                  <span class="benefit-stat-value">{{ activeStats.permCount }}</span>
                </div>
                <div class="benefit-stat">
                  <span class="benefit-stat-label">可用模型</span>
                  <span class="benefit-stat-value">{{ activeStats.modelCount }}</span>
                </div>
                <div class="benefit-stat">
                  <span class="benefit-stat-label">积分折扣</span>
                  <span class="benefit-stat-value">{{ activeStats.discount }}</span>
                </div>
                <div class="benefit-stat">
                  <span class="benefit-stat-label">月度积分</span>
                  <span class="benefit-stat-value">{{ activeStats.credits }}</span>
                </div>
              </div>
            </div>
          </div>

          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">II</span>
              <h2 class="std-section-title">功能权限</h2>
              <span class="std-section-sub">已选 {{ activeStats.permCount }} 项</span>
            </div>
            <div class="std-section-body">
              <div v-if="!permissionGroups.length" class="std-empty">
                <div class="std-empty-desc">暂无权限选项</div>
              </div>
              <div v-else class="benefit-perm-groups">
                <div v-for="g in permissionGroups" :key="g.key" class="benefit-perm-group">
                  <div class="benefit-perm-group-header">
                    <span class="benefit-perm-group-label">{{ g.title }}</span>
                  </div>
                  <el-checkbox-group
                    v-model="activeForm.permissionCodes"
                    class="benefit-perm-checkboxes"
                  >
                    <el-checkbox v-for="p in g.items" :key="p.value" :value="p.value">{{
                      p.label
                    }}</el-checkbox>
                  </el-checkbox-group>
                </div>
              </div>
            </div>
          </div>

          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">III</span>
              <h2 class="std-section-title">可用大模型</h2>
              <span class="std-section-sub">已选 {{ activeStats.modelCount }} 项</span>
            </div>
            <div class="std-section-body">
              <div v-if="!modelOptions.length" class="std-empty">
                <div class="std-empty-desc">暂无可用模型</div>
              </div>
              <div v-else class="benefit-model-groups">
                <div
                  v-for="group in groupedModelOptions"
                  :key="group.key"
                  class="benefit-model-group"
                >
                  <div class="benefit-model-group-header">
                    <span class="benefit-model-group-label">{{ group.label }}</span>
                    <span class="benefit-model-group-count">{{ group.models.length }} 个</span>
                  </div>
                  <el-checkbox-group v-model="activeForm.modelIds" class="benefit-model-checkboxes">
                    <el-checkbox v-for="m in group.models" :key="m.id" :value="m.id">{{
                      m.name
                    }}</el-checkbox>
                  </el-checkbox-group>
                </div>
              </div>
            </div>
          </div>

          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">IV</span>
              <h2 class="std-section-title">积分与折扣</h2>
            </div>
            <div class="std-section-body">
              <div class="benefit-credits-grid">
                <div class="benefit-credit-field">
                  <label class="benefit-credit-label">积分折扣</label>
                  <el-input-number
                    v-model="activeForm.discount"
                    :step="0.05"
                    :min="0.6"
                    :max="1.0"
                    :precision="2"
                    controls-position="right"
                    style="width: 100%"
                  />
                  <div class="benefit-credit-tip">范围 0.60 ~ 1.00，1.00 = 原价</div>
                </div>
                <div class="benefit-credit-field">
                  <label class="benefit-credit-label">月度积分额度</label>
                  <el-input-number
                    v-model="activeForm.monthlyCredits"
                    :step="100"
                    :min="0"
                    controls-position="right"
                    style="width: 100%"
                  />
                  <div class="benefit-credit-tip">每月发放给该等级用户的积分数量</div>
                </div>
              </div>
            </div>
          </div>

          <div class="benefit-footer">
            <el-button
              type="primary"
              size="large"
              :loading="saving[activeLevel]"
              @click="saveLevel(activeLevel)"
              >保存当前等级配置</el-button
            >
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.benefit-editor {
  min-height: 200px;
}

.benefit-layout {
  display: flex;
  gap: 24px;
  align-items: flex-start;
}

.benefit-sider {
  width: 240px;
  flex-shrink: 0;
  position: sticky;
  top: 24px;
}

.benefit-sider-title {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  padding: 0 8px 12px;
  border-bottom: 1px solid var(--ds-border);
  margin-bottom: 8px;
}

.benefit-level-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.benefit-level-card {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-height: 76px;
  padding: 14px 16px;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border-light);
  cursor: pointer;
  text-align: left;
  font-family: inherit;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  border-radius: var(--ds-radius-sm);
  margin-bottom: 2px;
}

.benefit-level-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: transparent;
  border-radius: var(--ds-radius-sm) 0 0 var(--ds-radius-sm);
  transition: background 0.22s ease;
}

.benefit-level-card:hover {
  background: rgba(212, 168, 87, 0.06);
  border-color: var(--ds-border);
}

.benefit-level-card.is-active {
  background: var(--ds-bg-elevated);
  border-color: var(--ds-primary);
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.15);
}

.benefit-level-card.is-active::before {
  background: var(--ds-primary);
}

.benefit-level-code {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-text-tertiary);
  line-height: 1;
  letter-spacing: -0.01em;
  transition: color 0.22s ease;
}

.benefit-level-card.is-active .benefit-level-code {
  color: var(--ds-primary);
}

.benefit-level-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  line-height: 1.2;
}

.benefit-level-desc {
  font-size: 12px;
  font-style: normal;
  color: var(--ds-text-tertiary);
  line-height: 1.3;
}

.benefit-level-stat {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-weight: 500;
  margin-top: auto;
  padding-top: 4px;
}

.benefit-detail {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.benefit-detail-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.benefit-stat {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: var(--ds-radius-sm);
}

.benefit-stat-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.benefit-stat-value {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  line-height: 1.1;
}

.benefit-perm-groups {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.benefit-perm-group {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.benefit-perm-group-header {
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border-light);
}

.benefit-perm-group-label {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: none;
  color: var(--ds-primary);
}

.benefit-perm-checkboxes {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 20px;
}

.benefit-perm-checkboxes :deep(.el-checkbox) {
  margin-right: 0;
  height: 32px;
}

.benefit-model-groups {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.benefit-model-group {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.benefit-model-group-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border-light);
}

.benefit-model-group-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.benefit-model-group-count {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.benefit-model-checkboxes {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px 12px;
}

.benefit-model-checkboxes :deep(.el-checkbox) {
  margin-right: 0;
  height: 32px;
  min-width: 0;
}

.benefit-model-checkboxes :deep(.el-checkbox__label) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.benefit-credits-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.benefit-credit-field {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 20px;
  background: var(--ds-bg-page);
  border-radius: var(--ds-radius-sm);
}

.benefit-credit-label {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: none;
  color: var(--ds-text-secondary);
}

.benefit-credit-tip {
  font-size: 12px;
  font-style: normal;
  color: var(--ds-text-tertiary);
}

.benefit-footer {
  display: flex;
  justify-content: flex-end;
  padding: 8px 0;
}

.benefit-perm-checkboxes :deep(.el-checkbox__input.is-checked .el-checkbox__inner),
.benefit-model-checkboxes :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
  background-color: var(--ds-primary) !important;
  border-color: var(--ds-primary) !important;
  box-shadow: 0 0 0 3px rgba(212, 168, 87, 0.18) !important;
}

.benefit-perm-checkboxes :deep(.el-checkbox__input.is-indeterminate .el-checkbox__inner),
.benefit-model-checkboxes :deep(.el-checkbox__input.is-indeterminate .el-checkbox__inner) {
  background-color: var(--ds-primary) !important;
  border-color: var(--ds-primary) !important;
}

.benefit-perm-checkboxes :deep(.el-checkbox__input.is-checked + .el-checkbox__label),
.benefit-model-checkboxes :deep(.el-checkbox__input.is-checked + .el-checkbox__label) {
  color: var(--ds-primary-dark) !important;
  font-weight: 600 !important;
}

.benefit-perm-checkboxes :deep(.el-checkbox__input:hover .el-checkbox__inner),
.benefit-model-checkboxes :deep(.el-checkbox__input:hover .el-checkbox__inner) {
  border-color: var(--ds-primary) !important;
}

@media (max-width: 960px) {
  .benefit-layout {
    flex-direction: column;
  }

  .benefit-sider {
    width: 100%;
    position: static;
  }

  .benefit-level-list {
    flex-direction: row;
    flex-wrap: wrap;
    gap: 8px;
  }

  .benefit-level-card {
    flex: 1 1 calc(50% - 4px);
    min-width: 160px;
  }

  .benefit-detail-stats {
    grid-template-columns: repeat(2, 1fr);
  }

  .benefit-model-checkboxes {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .benefit-credits-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .benefit-detail-stats {
    grid-template-columns: 1fr;
  }

  .benefit-model-checkboxes {
    grid-template-columns: 1fr;
  }

  .benefit-level-list {
    flex-direction: column;
  }
}
</style>
