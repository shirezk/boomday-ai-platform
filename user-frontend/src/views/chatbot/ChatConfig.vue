<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ChatLineRound,
  Files,
  CircleCheckFilled,
  RefreshLeft,
  View,
  Check,
  InfoFilled
} from '@element-plus/icons-vue'
import { useAuthStore } from '../../store/auth'
import { getChatbotConfig, saveChatbotConfig } from '../../api/chatbot'

const router = useRouter()
const authStore = useAuthStore()

const STORAGE_KEY = 'chatbot_config_v1'

const styleOptions = [
  { value: 'professional', label: '专业', desc: '客观、严谨、引用数据', icon: '📘' },
  { value: 'friendly', label: '友好', desc: '亲切、口语化、有温度', icon: '😊' },
  { value: 'concise', label: '简洁', desc: '直击要点，不啰嗦', icon: '⚡' },
  { value: 'detailed', label: '详细', desc: '步骤详细、解释充分', icon: '📝' }
]

const defaultConfig = {
  botName: '智能客服小智',
  welcome: '您好，我是智能客服小智，很高兴为您服务！您可以向我咨询产品、价格、教程等问题。',
  avatarUrl: '',
  replyStyle: 'friendly',
  transferKeywords: '人工,客服,转人工,人工客服,转接人工',
  noAnswerThreshold: 3,
  systemPrompt: '',
  model: 'deepseek-v4-flash'
}

const modelOptions = [
  { value: 'deepseek-v4-flash', label: 'DeepSeek V4 Flash（快速）' },
  { value: 'deepseek-v4-pro', label: 'DeepSeek V4 Pro（高质量）' }
]

const form = reactive({ ...defaultConfig })
const activeTab = ref('basic')
const saving = ref(false)
const loading = ref(false)

// localStorage 仅作为离线缓存，云端配置为准
const cacheConfig = (config) => {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(config || {}))
  } catch (e) {
    /* ignore */
  }
}

const readCache = () => {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    return raw ? JSON.parse(raw) : null
  } catch (e) {
    return null
  }
}

const loadConfig = async () => {
  loading.value = true
  try {
    const remote = await getChatbotConfig()
    // 后端无记录时返回空对象，此时回退本地缓存，避免覆盖用户刚填写的内容
    if (remote && Object.keys(remote).length) {
      Object.assign(form, remote)
      cacheConfig(remote)
      return
    }
  } catch (e) {
    /* 网络异常时回退本地缓存 */
  } finally {
    loading.value = false
  }
  const cached = readCache()
  if (cached) Object.assign(form, cached)
}

const saveConfig = async () => {
  saving.value = true
  try {
    await saveChatbotConfig({ ...form })
    cacheConfig({ ...form })
    ElMessage.success('配置已保存到云端')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('保存失败')
    }
  } finally {
    saving.value = false
  }
}

const handleReset = () => {
  Object.assign(form, defaultConfig)
  ElMessage.info('已恢复默认配置（请点击保存生效）')
}

const handlePreview = () => {
  ElMessage({
    message: form.welcome || '（未设置欢迎语）',
    type: 'info',
    duration: 3000,
    showClose: true
  })
}

const goChat = () => router.push('/chatbot/chat')
const goKb = () => router.push('/chatbot/kb')

onMounted(() => {
  loadConfig()
})
</script>

<template>
  <div class="config-page">
    <div class="page-inner">
      <!-- 顶部标题 -->
      <header class="config-header">
        <div>
          <h2 class="page-title">客服配置</h2>
          <p class="page-sub">
            配置客服基础信息、回复风格与转人工规则；配置保存在云端，换设备后仍可继续使用
          </p>
        </div>
        <div class="header-tools">
          <el-button plain @click="goChat">
            <el-icon><ChatLineRound /></el-icon>
            <span>对话中心</span>
          </el-button>
          <el-button plain @click="goKb">
            <el-icon><Files /></el-icon>
            <span>知识库</span>
          </el-button>
        </div>
      </header>

      <!-- Tab 区 -->
      <div class="config-card" v-loading="loading">
        <el-tabs v-model="activeTab" class="config-tabs">
          <!-- 基础设置 -->
          <el-tab-pane label="基础设置" name="basic">
            <div class="tab-form">
              <el-form :model="form" label-width="100px" label-position="right">
                <el-form-item label="客服名称">
                  <el-input
                    v-model="form.botName"
                    placeholder="如：智能客服小智"
                    maxlength="30"
                    show-word-limit
                  />
                </el-form-item>
                <el-form-item label="欢迎语">
                  <el-input
                    v-model="form.welcome"
                    type="textarea"
                    :autosize="{ minRows: 3, maxRows: 6 }"
                    placeholder="用户进入对话时显示的欢迎语"
                    maxlength="200"
                    show-word-limit
                  />
                </el-form-item>
                <el-form-item label="头像 URL">
                  <el-input
                    v-model="form.avatarUrl"
                    placeholder="客服头像图片地址（可留空）"
                    clearable
                  />
                  <div class="form-tip">提示：可粘贴外链图片 URL，留空则使用默认机器人头像</div>
                </el-form-item>
                <el-form-item label="系统提示词">
                  <el-input
                    v-model="form.systemPrompt"
                    type="textarea"
                    :autosize="{ minRows: 3, maxRows: 6 }"
                    placeholder="用于约束客服回答风格与边界，留空则使用后端默认提示词"
                    maxlength="1000"
                    show-word-limit
                    disabled
                  />
                  <div class="form-tip">
                    暂未接入后端：当前使用平台默认提示词，此处仅本地预览，不会影响实际回复
                  </div>
                </el-form-item>
                <el-form-item label="对话模型">
                  <el-select
                    v-model="form.model"
                    placeholder="选择模型"
                    style="width: 100%"
                    disabled
                  >
                    <el-option
                      v-for="opt in modelOptions"
                      :key="opt.value"
                      :label="opt.label"
                      :value="opt.value"
                    />
                  </el-select>
                  <div class="form-tip">
                    当前使用平台默认模型（由后端统一配置），此处选择仅本地预览
                  </div>
                </el-form-item>
                <el-form-item label="效果预览">
                  <div class="avatar-preview">
                    <div class="preview-avatar">
                      <img
                        v-if="form.avatarUrl"
                        :src="form.avatarUrl"
                        alt="avatar"
                        @error="form.avatarUrl = ''"
                      />
                      <span v-else>🤖</span>
                    </div>
                    <div class="preview-text">
                      <div class="preview-name">{{ form.botName || '智能客服' }}</div>
                      <div class="preview-welcome">{{ form.welcome || '（暂无欢迎语）' }}</div>
                    </div>
                  </div>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- 回复风格 -->
          <el-tab-pane label="回复风格" name="style">
            <div class="tab-form">
              <el-form :model="form" label-width="100px" label-position="right">
                <el-form-item label="回复风格">
                  <div class="style-grid">
                    <div
                      v-for="opt in styleOptions"
                      :key="opt.value"
                      class="style-card"
                      :class="{ active: form.replyStyle === opt.value }"
                      @click="form.replyStyle = opt.value"
                    >
                      <div class="style-icon">{{ opt.icon }}</div>
                      <div class="style-meta">
                        <div class="style-label">{{ opt.label }}</div>
                        <div class="style-desc">{{ opt.desc }}</div>
                      </div>
                      <span v-if="form.replyStyle === opt.value" class="style-check">
                        <el-icon><CircleCheckFilled /></el-icon>
                      </span>
                    </div>
                  </div>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- 转人工规则 -->
          <el-tab-pane label="转人工规则" name="transfer">
            <div class="tab-form">
              <el-form :model="form" label-width="140px" label-position="right">
                <el-form-item label="触发关键词">
                  <el-input
                    v-model="form.transferKeywords"
                    type="textarea"
                    :autosize="{ minRows: 2, maxRows: 4 }"
                    placeholder="多个关键词用英文逗号分隔，如：人工,客服,转人工"
                  />
                  <div class="form-tip">用户消息命中任一关键词时，自动触发转人工流程</div>
                </el-form-item>
                <el-form-item label="连续无答案阈值">
                  <div class="threshold-row">
                    <el-slider
                      v-model="form.noAnswerThreshold"
                      :min="1"
                      :max="10"
                      show-stops
                      class="threshold-slider"
                    />
                    <span class="threshold-num">{{ form.noAnswerThreshold }} 次</span>
                  </div>
                  <div class="form-tip">连续 N 次未命中知识库答案时，提示用户转人工</div>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>
        </el-tabs>

        <!-- 底部保存 -->
        <div class="form-actions">
          <el-button @click="handleReset">
            <el-icon><RefreshLeft /></el-icon>
            <span>恢复默认</span>
          </el-button>
          <el-button type="info" plain @click="handlePreview">
            <el-icon><View /></el-icon>
            <span>预览欢迎语</span>
          </el-button>
          <el-button type="primary" :loading="saving" @click="saveConfig">
            <el-icon><Check /></el-icon>
            <span>保存配置</span>
          </el-button>
        </div>
      </div>

      <!-- 提示 -->
      <div class="config-tip-card">
        <el-icon><InfoFilled /></el-icon>
        <div class="tip-text">
          <div class="tip-title">说明</div>
          <div class="tip-desc">
            基础信息、回复风格与转人工规则会保存到云端（按账号+工作空间）；模型与系统提示词当前仍使用平台默认值，修改后会在后续版本作用于实际回复。浏览器本地仅保留一份缓存，用于网络异常时回显。
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.config-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
  padding: 0;
  border-top: 1px solid rgba(0, 0, 0, 0.06);
}

.config-page .page-inner {
  max-width: 920px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.config-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 20px;
  animation: fadeInUp 0.4s ease both;
}

.page-title {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
}

.page-sub {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.header-tools {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.config-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 8px 28px 24px;
  box-shadow: 0 2px 12px rgba(15, 18, 34, 0.04);
  animation: fadeInUp 0.4s ease 0.08s both;
}

.config-tabs :deep(.el-tabs__header) {
  margin-bottom: 24px;
}

.config-tabs :deep(.el-tabs__item) {
  font-size: 15px;
  font-weight: 600;
  height: 48px;
}

.tab-form {
  max-width: 720px;
}

.form-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 4px;
  line-height: 1.5;
}

/* ---------- 头像预览 ---------- */
.avatar-preview {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 18px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  width: 100%;
}

.preview-avatar {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: linear-gradient(135deg, var(--ds-accent), #0fa3a3);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 22px;
  overflow: hidden;
  flex-shrink: 0;
}

.preview-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.preview-text {
  flex: 1;
  min-width: 0;
}

.preview-name {
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 4px;
}

.preview-welcome {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.5;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

/* ---------- 回复风格 ---------- */
.style-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
  width: 100%;
}

.style-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  background: var(--ds-bg-page);
  border: 2px solid var(--ds-border);
  border-radius: 12px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.style-card:hover {
  border-color: var(--ds-border-strong);
  transform: translateY(-1px);
}

.style-card.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.05);
  box-shadow: 0 6px 20px -10px rgba(77, 107, 254, 0.5);
}

.style-icon {
  font-size: 24px;
  flex-shrink: 0;
}

.style-meta {
  flex: 1;
  min-width: 0;
}

.style-label {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 2px;
}

.style-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.style-check {
  flex-shrink: 0;
  color: var(--ds-primary);
  font-size: 18px;
}

/* ---------- 阈值滑块 ---------- */
.threshold-row {
  display: flex;
  align-items: center;
  gap: 16px;
  width: 100%;
}

.threshold-slider {
  flex: 1;
}

.threshold-num {
  flex-shrink: 0;
  min-width: 50px;
  text-align: right;
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-primary);
}

/* ---------- 底部保存 ---------- */
.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--ds-border);
  flex-wrap: wrap;
}

/* ---------- 提示卡片 ---------- */
.config-tip-card {
  margin-top: 16px;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px 18px;
  background: rgba(77, 107, 254, 0.06);
  border: 1px solid rgba(77, 107, 254, 0.18);
  border-radius: 12px;
  color: var(--ds-text-secondary);
  animation: fadeInUp 0.4s ease 0.16s both;
}

.config-tip-card .el-icon {
  flex-shrink: 0;
  font-size: 18px;
  color: var(--ds-primary);
  margin-top: 2px;
}

.tip-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 2px;
}

.tip-desc {
  font-size: 12.5px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(12px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 640px) {
  .style-grid {
    grid-template-columns: 1fr;
  }
}
</style>
