<script setup>
import { computed } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  html: { type: String, default: '' },
  accountName: { type: String, default: '我的公众号' },
  category: { type: String, default: '' },
  wordCount: { type: Number, default: 0 },
  coverImage: { type: String, default: '' }
})

const todayText = computed(() => {
  const now = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
})

const hasContent = computed(() => !!(props.title || props.html))
</script>

<template>
  <div class="wa-preview">
    <div class="wa-preview-head">
      <span class="wa-preview-label">手机预览</span>
      <span class="wa-preview-meta">
        <template v-if="category">{{ category }}</template>
        <template v-if="category && wordCount"> · </template>
        <template v-if="wordCount">{{ wordCount }} 字</template>
      </span>
    </div>

    <div class="wa-phone">
      <div class="wa-nav">
        <span class="wa-nav-back">‹</span>
        <span class="wa-nav-title">公众号</span>
        <span class="wa-nav-more">···</span>
      </div>

      <div class="wa-scroll">
        <template v-if="hasContent">
          <div class="wa-account">
            <div class="wa-avatar">{{ (accountName || '公').slice(0, 1) }}</div>
            <div class="wa-account-info">
              <span class="wa-account-name">{{ accountName || '我的公众号' }}</span>
              <span class="wa-account-date">{{ todayText }}</span>
            </div>
          </div>

          <p v-if="title" class="wa-title">{{ title }}</p>

          <img v-if="coverImage" :src="coverImage" class="wa-cover" alt="封面" />

          <div class="wa-content" v-html="html"></div>

          <div class="wa-footer">
            <span>阅读 1.2万</span>
            <span>在看 236</span>
            <span>点赞 512</span>
          </div>
        </template>

        <div v-else class="wa-empty">
          <div class="wa-empty-icon">📰</div>
          <p>完成正文后，这里会显示公众号文章预览</p>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.wa-preview {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.wa-preview-head {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.wa-preview-label {
  font-weight: 600;
  color: var(--ds-text-secondary);
}

.wa-phone {
  width: 375px;
  max-width: 100%;
  height: 640px;
  background: #fff;
  border: 1px solid #e6e9f0;
  border-radius: 22px;
  box-shadow: 0 18px 40px rgba(31, 45, 80, 0.12);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.wa-nav {
  height: 44px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 14px;
  background: #f7f7f7;
  border-bottom: 1px solid #ececec;
  color: #333;
}

.wa-nav-back {
  font-size: 22px;
  line-height: 1;
}

.wa-nav-title {
  font-size: 14px;
  font-weight: 600;
}

.wa-nav-more {
  font-size: 16px;
  letter-spacing: 1px;
}

.wa-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 16px 18px 28px;
  background: #fff;
}

.wa-account {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}

.wa-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: linear-gradient(135deg, #0a84ff, #57b3ff);
  color: #fff;
  font-size: 14px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.wa-account-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.wa-account-name {
  font-size: 12px;
  color: #576b95;
  font-weight: 600;
}

.wa-account-date {
  font-size: 11px;
  color: #a0a0a0;
}

.wa-title {
  margin: 0 0 18px;
  font-size: 22px;
  line-height: 1.45;
  font-weight: 700;
  color: #1a1a1a;
  word-break: break-word;
}

.wa-cover {
  width: 100%;
  display: block;
  border-radius: 6px;
  margin-bottom: 18px;
}

.wa-content {
  font-size: 16px;
  color: #3f3f3f;
  word-break: break-word;
}

.wa-footer {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-top: 32px;
  padding-top: 14px;
  border-top: 1px solid #f0f0f0;
  font-size: 12px;
  color: #a0a0a0;
}

.wa-empty {
  min-height: 480px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  color: #a0a0a0;
}

.wa-empty-icon {
  font-size: 38px;
  margin-bottom: 12px;
}

.wa-empty p {
  max-width: 240px;
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
}
</style>
