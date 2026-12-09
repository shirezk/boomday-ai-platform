<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  body: { type: String, default: '' },
  tags: { type: Array, default: () => [] },
  images: { type: Array, default: () => [] },
  author: { type: String, default: '我的小红书账号' }
})

const view = ref('detail')

const displayTitle = computed(() => props.title || '未命名笔记')
const cover = computed(() => (props.images && props.images.length ? props.images[0] : ''))
const authorInitial = computed(() => (props.author || '我').slice(0, 1))
const likeCount = computed(() => 128 + (displayTitle.value.length * 37) % 900)
const collectCount = computed(() => 60 + (displayTitle.value.length * 19) % 500)
const commentCount = computed(() => 18 + (props.body || '').length % 160)
const displayBody = computed(() => {
  const text = props.body || '这里会展示笔记正文。写下具体场景、真实体验和可执行信息，读者才会愿意看完。'
  return text.length > 420 ? text.slice(0, 420) + '…' : text
})
const tagList = computed(() => (props.tags || []).filter(Boolean).slice(0, 8))
</script>

<template>
  <div class="xhs-note-preview">
    <div class="preview-switch">
      <button :class="{ active: view === 'feed' }" @click="view = 'feed'">信息流</button>
      <button :class="{ active: view === 'detail' }" @click="view = 'detail'">笔记详情</button>
    </div>

    <div class="phone">
      <div class="phone-top">
        <span>9:41</span>
        <span class="phone-signal">●●●</span>
      </div>

      <div v-if="view === 'feed'" class="feed">
        <div class="feed-cover" :class="{ 'has-image': cover }">
          <img v-if="cover" :src="cover" alt="笔记封面" />
          <div v-else class="memo-cover">
            <span class="memo-title">{{ displayTitle }}</span>
            <span class="memo-sub">备忘录风格封面</span>
          </div>
          <span class="cover-badge">笔记</span>
        </div>
        <div class="feed-title">{{ displayTitle }}</div>
        <div class="feed-meta">
          <span class="avatar">{{ authorInitial }}</span>
          <span class="author">{{ author }}</span>
          <span class="meta-dot">·</span>
          <span>{{ likeCount }} 赞</span>
        </div>
        <div class="feed-tags">
          <span v-for="tag in tagList.slice(0, 4)" :key="tag">#{{ tag }}</span>
        </div>
      </div>

      <div v-else class="detail">
        <div class="detail-top">
          <span class="back">‹</span>
          <span class="avatar">{{ authorInitial }}</span>
          <span class="detail-author">{{ author }}</span>
          <span class="follow">关注</span>
        </div>

        <div class="detail-scroll">
          <div class="detail-cover" :class="{ 'has-image': cover }">
            <img v-if="cover" :src="cover" alt="笔记封面" />
            <div v-else class="memo-cover">
              <span class="memo-title">{{ displayTitle }}</span>
              <span class="memo-sub">备忘录风格封面</span>
            </div>
            <span v-if="!cover" class="cover-index">1/1</span>
          </div>

          <div class="detail-title">{{ displayTitle }}</div>
          <div class="detail-body">{{ displayBody }}</div>
          <div class="detail-tags">
            <span v-for="tag in tagList" :key="tag">#{{ tag }}</span>
          </div>
          <div class="detail-time">编辑于 今天 09:41</div>
          <div class="detail-comments">共 {{ commentCount }} 条评论</div>
          <div class="comment-item">
            <span class="comment-avatar">{{ authorInitial }}</span>
            <div class="comment-content">
              <div class="comment-name">{{ author }}</div>
              <div class="comment-text">补充信息会放在置顶评论里，方便读者直接拿走。</div>
            </div>
          </div>
        </div>

        <div class="detail-actions">
          <span>♡ {{ likeCount }}</span>
          <span>☆ {{ collectCount }}</span>
          <span>💬 {{ commentCount }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.xhs-note-preview {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.preview-switch {
  display: inline-flex;
  padding: 3px;
  background: #f2f3f5;
  border-radius: 999px;
}

.preview-switch button {
  padding: 6px 14px;
  font-size: 12px;
  color: #606266;
  background: transparent;
  border: none;
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
}

.preview-switch button.active {
  background: #fff;
  color: var(--ds-primary, #4d6bfe);
  font-weight: 600;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}

.phone {
  width: 320px;
  max-width: 100%;
  height: 620px;
  padding: 10px 8px 12px;
  background: #111;
  border-radius: 42px;
  box-shadow: 0 18px 44px rgba(0, 0, 0, 0.22);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.phone-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 20px 6px;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
}

.phone-signal {
  font-size: 8px;
  letter-spacing: 1px;
}

.feed,
.detail {
  flex: 1;
  min-height: 0;
  background: #fff;
  border-radius: 30px;
  overflow: hidden;
}

.feed {
  display: flex;
  flex-direction: column;
}

.feed-cover {
  position: relative;
  flex: 1;
  min-height: 0;
  margin: 8px 8px 0;
  border-radius: 18px;
  overflow: hidden;
  background: linear-gradient(145deg, #fdf3ea, #f7e6d7 55%, #efd9c4);
}

.feed-cover.has-image {
  background: #f2f2f2;
}

.feed-cover img,
.detail-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.memo-cover {
  width: 100%;
  height: 100%;
  min-height: 280px;
  padding: 28px 22px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 12px;
  box-sizing: border-box;
}

.memo-title {
  font-size: 24px;
  line-height: 1.35;
  font-weight: 700;
  color: #3b2f28;
}

.memo-sub {
  font-size: 11px;
  color: #9a8677;
  letter-spacing: 0.08em;
}

.cover-badge {
  position: absolute;
  top: 12px;
  left: 12px;
  padding: 3px 8px;
  font-size: 10px;
  color: #fff;
  background: rgba(0, 0, 0, 0.45);
  border-radius: 999px;
}

.feed-title {
  padding: 12px 14px 6px;
  font-size: 14px;
  line-height: 1.4;
  font-weight: 600;
  color: #222;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.feed-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 14px;
  font-size: 11px;
  color: #8a8a8a;
}

.avatar {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  color: #fff;
  background: linear-gradient(135deg, #ff8a80, #ff5a5f);
  flex-shrink: 0;
}

.author {
  color: #555;
  font-weight: 500;
}

.meta-dot {
  color: #c0c0c0;
}

.feed-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  padding: 8px 14px 14px;
  font-size: 11px;
  color: #2b5fd9;
}

.detail {
  display: flex;
  flex-direction: column;
}

.detail-top {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid #f1f1f1;
}

.back {
  font-size: 22px;
  line-height: 1;
  color: #333;
  margin-right: 2px;
}

.detail-author {
  flex: 1;
  font-size: 12px;
  font-weight: 600;
  color: #333;
}

.follow {
  padding: 3px 10px;
  font-size: 10px;
  color: #ff2e4d;
  border: 1px solid #ff2e4d;
  border-radius: 999px;
}

.detail-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 10px 12px 14px;
}

.detail-cover {
  position: relative;
  height: 240px;
  border-radius: 14px;
  overflow: hidden;
  background: linear-gradient(145deg, #fdf3ea, #f7e6d7 55%, #efd9c4);
}

.detail-cover.has-image {
  background: #f2f2f2;
}

.cover-index {
  position: absolute;
  right: 10px;
  bottom: 10px;
  padding: 2px 8px;
  font-size: 10px;
  color: #fff;
  background: rgba(0, 0, 0, 0.45);
  border-radius: 999px;
}

.detail-title {
  margin-top: 12px;
  font-size: 16px;
  line-height: 1.45;
  font-weight: 700;
  color: #222;
}

.detail-body {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.75;
  color: #333;
  white-space: pre-wrap;
}

.detail-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  margin-top: 10px;
  font-size: 12px;
  color: #2b5fd9;
}

.detail-time {
  margin-top: 12px;
  font-size: 10px;
  color: #9a9a9a;
}

.detail-comments {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid #f2f2f2;
  font-size: 11px;
  color: #777;
}

.comment-item {
  display: flex;
  gap: 8px;
  margin-top: 10px;
}

.comment-avatar {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #f0f1f5;
  color: #8a8a8a;
  font-size: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.comment-name {
  font-size: 10px;
  color: #8a8a8a;
}

.comment-text {
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.6;
  color: #444;
}

.detail-actions {
  display: flex;
  align-items: center;
  justify-content: space-around;
  padding: 10px 12px 12px;
  border-top: 1px solid #f1f1f1;
  font-size: 11px;
  color: #555;
}

@media (max-width: 640px) {
  .phone {
    width: 100%;
    max-width: 320px;
    height: 560px;
  }

  .detail-cover {
    height: 210px;
  }
}
</style>
