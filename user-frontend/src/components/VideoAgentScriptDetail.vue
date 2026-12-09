<script setup>
import { computed } from 'vue'

const props = defineProps({
  content: {
    type: String,
    default: ''
  }
})

const scriptData = computed(() => {
  if (!props.content) return null
  try {
    return JSON.parse(props.content)
  } catch (e) {
    return null
  }
})

const shots = computed(() => scriptData.value?.shots || [])
</script>

<template>
  <div class="video-agent-detail">
    <template v-if="scriptData">
      <div class="script-header">
        <h3 class="script-title">{{ scriptData.title || '未命名脚本' }}</h3>
        <p class="script-desc">{{ scriptData.description || '' }}</p>
      </div>

      <div class="script-stats">
        <div class="stat-item">
          <span class="stat-value">{{ shots.length }}</span>
          <span class="stat-label">分镜头数</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">{{ scriptData.totalDuration || 0 }}s</span>
          <span class="stat-label">总时长</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">{{ scriptData.modelName || '-' }}</span>
          <span class="stat-label">视频模型</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">{{ scriptData.estimatedPoints || 0 }}</span>
          <span class="stat-label">预计积分</span>
        </div>
      </div>

      <div v-if="scriptData.characterSetting" class="character-card">
        <div class="character-label">👤 统一角色设定</div>
        <div class="character-text">{{ scriptData.characterSetting }}</div>
      </div>

      <div class="shots-list">
        <div v-for="shot in shots" :key="shot.shotId || shot.number" class="shot-card">
          <div class="shot-header">
            <span class="shot-number">镜头 {{ shot.number }}</span>
            <span class="shot-duration">{{ shot.duration }}s</span>
            <span class="shot-scene">{{ shot.scene }}</span>
          </div>
          <div v-if="shot.previewImageUrl" class="shot-preview-image">
            <img :src="shot.previewImageUrl" alt="分镜预览图" />
          </div>
          <div class="shot-body">
            <div class="shot-row">
              <span class="shot-field">人物:</span>
              <span class="shot-value">{{ shot.characters }}</span>
            </div>
            <div class="shot-row">
              <span class="shot-field">场景:</span>
              <span class="shot-value">{{ shot.background }}</span>
            </div>
            <div class="shot-row">
              <span class="shot-field">光影:</span>
              <span class="shot-value">{{ shot.lighting }}</span>
            </div>
            <div class="shot-row">
              <span class="shot-field">物品:</span>
              <span class="shot-value">{{ shot.objects }}</span>
            </div>
            <div class="shot-row">
              <span class="shot-field">动作:</span>
              <span class="shot-value">{{ shot.action }}</span>
            </div>
            <div class="shot-row">
              <span class="shot-field">口播:</span>
              <span class="shot-value">{{ shot.narration }}</span>
            </div>
            <div class="shot-row">
              <span class="shot-field">字幕:</span>
              <span class="shot-value">{{ shot.subtitle }}</span>
            </div>
          </div>
        </div>
      </div>
    </template>
    <div v-else class="empty-script">
      <p>脚本数据无法解析</p>
      <pre>{{ content }}</pre>
    </div>
  </div>
</template>

<style scoped>
.video-agent-detail {
  width: 100%;
}

.script-header {
  margin-bottom: 16px;
}

.script-title {
  font-size: 20px;
  font-weight: 600;
  margin: 0 0 8px 0;
  color: var(--ds-text);
}

.script-desc {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin: 0;
}

.script-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin: 20px 0;
  padding: 16px;
  background: var(--ds-bg-secondary);
  border-radius: 10px;
}

.stat-item {
  text-align: center;
}

.stat-value {
  display: block;
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-primary);
  margin-bottom: 4px;
}

.stat-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.character-card {
  background: linear-gradient(135deg, #f0f7ff 0%, #fef6f0 100%);
  border: 1px solid #ffd9b8;
  border-radius: 10px;
  padding: 14px 18px;
  margin: 16px 0;
}

.character-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 6px;
}

.character-text {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.shots-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 20px;
}

.shot-card {
  background: var(--ds-bg-card);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow: hidden;
}

.shot-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 16px;
  background: var(--ds-bg-secondary);
  border-bottom: 1px solid var(--ds-border);
}

.shot-number {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-primary);
}

.shot-duration {
  font-size: 12px;
  padding: 2px 8px;
  background: rgba(0, 0, 0, 0.06);
  border-radius: 4px;
  color: var(--ds-text-secondary);
}

.shot-scene {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.shot-body {
  padding: 12px 16px;
}

.shot-preview-image {
  width: 100%;
  padding: 12px 16px;
  background: var(--ds-bg-secondary);
}

.shot-preview-image img {
  width: 100%;
  height: auto;
  display: block;
  border-radius: 8px;
  object-fit: contain;
}

.shot-row {
  display: flex;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 13px;
  line-height: 1.5;
}

.shot-row:last-child {
  margin-bottom: 0;
}

.shot-field {
  flex-shrink: 0;
  color: var(--ds-text-tertiary);
  width: 48px;
}

.shot-value {
  flex: 1;
  color: var(--ds-text);
  word-break: break-word;
}

.empty-script {
  padding: 30px;
  text-align: center;
  color: var(--ds-text-tertiary);
}

.empty-script pre {
  text-align: left;
  background: var(--ds-bg-secondary);
  padding: 12px;
  border-radius: 6px;
  font-size: 12px;
  overflow-x: auto;
}
</style>
