<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ArrowDown,
  CopyDocument,
  Refresh,
  CircleCheck,
  CircleClose
} from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import DOMPurify from 'dompurify'

// markdown-it 配置：支持换行转 <br>、自动识别链接
const md = new MarkdownIt({
  html: false,
  breaks: true,
  linkify: true
})
// 链接默认新窗口打开，避免跳离当前对话
const defaultLinkOpen =
  md.renderer.rules.link_open ||
  function (tokens, idx, options, env, self) {
    return self.renderToken(tokens, idx, options)
  }
md.renderer.rules.link_open = function (tokens, idx, options, env, self) {
  const aIndex = tokens[idx].attrIndex('target')
  if (aIndex < 0) {
    tokens[idx].attrPush(['target', '_blank'])
    tokens[idx].attrPush(['rel', 'noopener noreferrer'])
  }
  return defaultLinkOpen(tokens, idx, options, env, self)
}

// 将 Markdown 文本渲染为经过 XSS 清理的安全 HTML
const renderMarkdown = (text) => {
  if (!text) return ''
  return DOMPurify.sanitize(md.render(String(text)))
}

const props = defineProps({
  message: { type: Object, required: true },
  // { role, content, sources, createTime, messageId, loading, streaming, satisfaction }
  userAvatar: { type: String, default: '' },
  userInitial: { type: String, default: '用' },
  botAvatar: { type: String, default: '' }
})

const emit = defineEmits(['regenerate', 'feedback'])

const isUser = computed(() => props.message.role === 'user')
const isAi = computed(() => props.message.role === 'assistant')

const renderedHtml = computed(() => {
  if (isUser.value) return ''
  return renderMarkdown(props.message.content)
})

const hasContent = computed(() => !!(props.message.content && props.message.content.trim()))
const sources = computed(() => props.message.sources || [])

// 规范化来源字段：兼容后端不同字段名，内容片段取前 100 字符
const normalizedSources = computed(() =>
  sources.value.map((s) => {
    const docName = s.docTitle || s.docName || s.documentName || s.title || s.name || '未知文档'
    const rawContent = s.contentPreview || s.content || s.snippet || s.text || ''
    return {
      docName,
      contentSnippet: String(rawContent).slice(0, 100),
      score: s.score != null ? s.score : null
    }
  })
)

// 参考来源默认折叠，点击标题展开/收起
const sourcesExpanded = ref(false)
const toggleSources = () => {
  sourcesExpanded.value = !sourcesExpanded.value
}

const formatTime = (t) => {
  if (!t) return ''
  return String(t).replace('T', ' ').slice(11, 16)
}

const handleCopy = async () => {
  try {
    await navigator.clipboard.writeText(props.message.content || '')
    ElMessage.success('已复制')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择')
    }
  }
}

const handleRegenerate = () => {
  emit('regenerate', props.message)
}

const handleFeedback = (satisfaction) => {
  emit('feedback', { message: props.message, satisfaction })
}
</script>

<template>
  <div class="msg-row" :class="{ 'is-user': isUser, 'is-ai': isAi }">
    <!-- 头像 -->
    <div class="avatar" :class="{ 'avatar-user': isUser, 'avatar-ai': isAi }">
      <template v-if="isUser">
        <img v-if="userAvatar" :src="userAvatar" alt="me" />
        <span v-else>{{ userInitial }}</span>
      </template>
      <template v-else>
        <img v-if="botAvatar" :src="botAvatar" alt="bot" />
        <span v-else class="bot-emoji">🤖</span>
      </template>
    </div>

    <!-- 气泡 -->
    <div class="bubble-wrap">
      <div class="bubble" :class="{ 'bubble-user': isUser, 'bubble-ai': isAi }">
        <!-- 用户消息：纯文本 -->
        <div v-if="isUser" class="msg-text">{{ message.content }}</div>

        <!-- AI 消息：Markdown 渲染 -->
        <template v-else>
          <div v-if="message.loading && !hasContent" class="ai-loading">
            <span class="dot"></span>
            <span class="dot"></span>
            <span class="dot"></span>
          </div>
          <div v-else class="markdown-body" v-html="renderedHtml"></div>
          <span v-if="message.streaming && hasContent" class="typing-cursor"></span>
        </template>
      </div>

      <!-- 参考来源（AI 消息，可展开） -->
      <div v-if="isAi && normalizedSources.length" class="sources">
        <div class="sources-toggle" @click="toggleSources">
          <span class="sources-title">📚 参考来源</span>
          <span class="sources-count">{{ normalizedSources.length }} 条</span>
          <el-icon class="sources-arrow" :class="{ 'is-expanded': sourcesExpanded }">
            <ArrowDown />
          </el-icon>
        </div>
        <div v-show="sourcesExpanded" class="sources-list">
          <div v-for="(s, i) in normalizedSources" :key="i" class="source-card">
            <div class="source-head">
              <span class="source-idx">{{ i + 1 }}</span>
              <span class="source-doc" :title="s.docName">{{ s.docName }}</span>
              <span v-if="s.score != null" class="source-score">
                相关度 {{ (s.score * 100).toFixed(0) }}%
              </span>
            </div>
            <div class="source-preview">{{ s.contentSnippet }}</div>
          </div>
        </div>
      </div>

      <!-- 操作栏 -->
      <div v-if="isAi && (hasContent || !message.loading)" class="actions">
        <span class="time-stamp">{{ formatTime(message.createTime) }}</span>
        <div class="action-icons">
          <!-- 后端暂无消息级反馈接口，反馈先本地记录并明确标注 -->
          <span v-if="message.feedbackLocal" class="local-feedback-tag">本地记录</span>
          <el-tooltip content="复制" placement="top">
            <span class="action-btn" @click="handleCopy"
              ><el-icon><CopyDocument /></el-icon
            ></span>
          </el-tooltip>
          <el-tooltip content="重新生成" placement="top">
            <span class="action-btn" @click="handleRegenerate"
              ><el-icon><Refresh /></el-icon
            ></span>
          </el-tooltip>
          <el-tooltip content="赞" placement="top">
            <span
              class="action-btn"
              :class="{ 'is-active': message.satisfaction === 1 }"
              @click="handleFeedback(1)"
            >
              <el-icon><CircleCheck /></el-icon>
            </span>
          </el-tooltip>
          <el-tooltip content="踩" placement="top">
            <span
              class="action-btn"
              :class="{ 'is-active': message.satisfaction === -1 }"
              @click="handleFeedback(-1)"
            >
              <el-icon><CircleClose /></el-icon>
            </span>
          </el-tooltip>
        </div>
      </div>

      <div v-if="isUser" class="actions">
        <span class="time-stamp">{{ formatTime(message.createTime) }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.msg-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  margin-bottom: 22px;
  animation: bubbleIn 0.32s cubic-bezier(0.22, 0.61, 0.36, 1) both;
}

.msg-row.is-user {
  flex-direction: row-reverse;
}

@keyframes bubbleIn {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.avatar {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
  color: #fff;
  overflow: hidden;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-user {
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
}

.avatar-ai {
  background: linear-gradient(135deg, var(--ds-accent), #0fa3a3);
  font-size: 18px;
}

.bubble-wrap {
  min-width: 0;
  max-width: calc(100% - 60px);
  display: flex;
  flex-direction: column;
}

.is-user .bubble-wrap {
  align-items: flex-end;
}

.is-ai .bubble-wrap {
  align-items: flex-start;
}

.bubble {
  position: relative;
  padding: 12px 16px;
  border-radius: 14px;
  line-height: 1.65;
  font-size: 14px;
  word-break: break-word;
  max-width: 100%;
}

.bubble-user {
  background: linear-gradient(135deg, var(--ds-primary), var(--ds-primary-dark));
  color: #fff;
  border-top-right-radius: 4px;
  box-shadow: 0 8px 22px -10px rgba(77, 107, 254, 0.5);
}

.bubble-ai {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  color: var(--ds-text);
  border-top-left-radius: 4px;
  box-shadow: 0 2px 10px rgba(15, 18, 34, 0.05);
}

.msg-text {
  white-space: pre-wrap;
}

/* AI loading 三点动画 */
.ai-loading {
  display: flex;
  gap: 4px;
  align-items: center;
  padding: 4px 0;
}

.ai-loading .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ds-text-tertiary);
  animation: dotPulse 1.2s infinite ease-in-out;
}

.ai-loading .dot:nth-child(2) {
  animation-delay: 0.18s;
}
.ai-loading .dot:nth-child(3) {
  animation-delay: 0.36s;
}

@keyframes dotPulse {
  0%,
  80%,
  100% {
    transform: scale(0.6);
    opacity: 0.4;
  }
  40% {
    transform: scale(1);
    opacity: 1;
  }
}

.typing-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  margin-left: 2px;
  background: var(--ds-primary);
  vertical-align: text-bottom;
  animation: blink 0.9s steps(2) infinite;
  border-radius: 2px;
}

@keyframes blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0;
  }
}

/* markdown 渲染 */
.markdown-body {
  width: 100%;
}

.markdown-body :deep(p) {
  margin: 0 0 8px;
}

.markdown-body :deep(p:last-child) {
  margin-bottom: 0;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  margin: 12px 0 6px;
  font-weight: 700;
  color: var(--ds-text);
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  margin: 6px 0;
  padding-left: 22px;
}

.markdown-body :deep(li) {
  margin: 2px 0;
}

.markdown-body :deep(code) {
  background: rgba(15, 18, 34, 0.06);
  padding: 2px 6px;
  border-radius: 6px;
  font-family: var(--ds-font-mono);
  font-size: 12.5px;
  color: #c53030;
}

.markdown-body :deep(pre) {
  background: #0f1222;
  color: #e6e8f0;
  padding: 12px 14px;
  border-radius: 10px;
  overflow-x: auto;
  margin: 8px 0;
}

.markdown-body :deep(pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
  font-size: 12.5px;
}

.markdown-body :deep(blockquote) {
  margin: 8px 0;
  padding: 6px 12px;
  border-left: 3px solid var(--ds-primary);
  background: rgba(212, 168, 87, 0.06);
  border-radius: 0 8px 8px 0;
  color: var(--ds-text-secondary);
}

.markdown-body :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 8px 0;
  font-size: 13px;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--ds-border);
  padding: 6px 10px;
  text-align: left;
}

.markdown-body :deep(th) {
  background: var(--ds-bg-page);
  font-weight: 600;
}

.markdown-body :deep(a) {
  color: var(--ds-primary);
  text-decoration: underline;
}

/* 引用来源 */
.sources {
  margin-top: 8px;
  width: 100%;
}

.sources-toggle {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
  user-select: none;
}

.sources-toggle:hover {
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.04);
}

.sources-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.sources-count {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  background: rgba(15, 18, 34, 0.06);
  padding: 1px 6px;
  border-radius: 6px;
}

.sources-arrow {
  margin-left: auto;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  transition: transform 0.2s ease;
}

.sources-arrow.is-expanded {
  transform: rotate(180deg);
}

.sources-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 6px;
}

.source-card {
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  padding: 8px 10px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.source-card:hover {
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.04);
}

.source-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.source-idx {
  flex-shrink: 0;
  width: 18px;
  height: 18px;
  border-radius: 6px;
  background: var(--ds-primary);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.source-doc {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.source-score {
  flex-shrink: 0;
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-accent);
  background: rgba(18, 194, 194, 0.12);
  padding: 2px 6px;
  border-radius: 6px;
}

.source-preview {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.55;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 操作栏 */
.actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 6px;
  padding: 0 4px;
}

.is-user .actions {
  justify-content: flex-end;
}

.time-stamp {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.action-icons {
  display: flex;
  align-items: center;
  gap: 4px;
}

.local-feedback-tag {
  font-size: 10px;
  color: var(--ds-text-tertiary);
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 6px;
  padding: 1px 5px;
  margin-right: 2px;
}

.action-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  cursor: pointer;
  color: var(--ds-text-tertiary);
  transition: var(--ds-transition);
  font-size: 14px;
}

.action-btn:hover {
  background: rgba(15, 18, 34, 0.06);
  color: var(--ds-text);
}

.action-btn.is-active {
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
}
</style>
