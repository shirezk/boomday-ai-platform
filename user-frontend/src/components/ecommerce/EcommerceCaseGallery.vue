<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  cases: { type: Array, default: () => [] },
  generating: { type: Boolean, default: false }
})

const activeTag = ref('全部')

const allTags = computed(() => {
  const tags = new Set()
  props.cases.forEach((item) => {
    ;(item.tags || []).forEach((tag) => tags.add(tag))
  })
  return ['全部', ...Array.from(tags)]
})

const filteredCases = computed(() => {
  if (activeTag.value === '全部') return props.cases
  return props.cases.filter((item) => (item.tags || []).includes(activeTag.value))
})
</script>

<template>
  <div class="case-card">
    <div class="case-head">
      <div>
        <span class="case-title">创作案例展示</span>
        <span class="case-sub">参考真实案例，快速找到适合你的风格</span>
      </div>
      <span class="case-count">共 {{ cases.length }} 组</span>
    </div>

    <div v-if="allTags.length > 1" class="case-tags">
      <button
        v-for="tag in allTags"
        :key="tag"
        class="tag-chip"
        :class="{ active: activeTag === tag }"
        @click="activeTag = tag"
      >
        {{ tag }}
      </button>
    </div>

    <div v-if="filteredCases.length === 0" class="case-empty">
      <p>案例准备中</p>
      <span>上传素材即可生成属于你的作品</span>
    </div>

    <div v-else class="case-grid">
      <article v-for="item in filteredCases" :key="item.id" class="case-item">
        <div class="case-compare">
          <el-image
            v-if="item.before"
            class="case-img"
            :src="item.before"
            fit="cover"
            lazy
            :preview-src-list="[item.before, item.after].filter(Boolean)"
            :initial-index="0"
            preview-teleported
          />
          <div v-else class="case-img case-placeholder">
            <span>{{ generating ? '示例图生成中…' : '示例图待生成' }}</span>
          </div>
          <span class="case-arrow">→</span>
          <el-image
            v-if="item.after"
            class="case-img"
            :src="item.after"
            fit="cover"
            lazy
            :preview-src-list="[item.before, item.after].filter(Boolean)"
            :initial-index="1"
            preview-teleported
          />
          <div v-else class="case-img case-placeholder">
            <span>{{ generating ? '示例图生成中…' : '示例图待生成' }}</span>
          </div>
          <span class="case-label before">原图</span>
          <span class="case-label after">AI作品</span>
        </div>
        <div class="case-body">
          <div class="case-item-title">{{ item.title }}</div>
          <div class="case-item-tags">
            <span v-for="tag in item.tags || []" :key="tag" class="case-item-tag">{{ tag }}</span>
          </div>
          <p class="case-desc">{{ item.description }}</p>
        </div>
      </article>
    </div>
  </div>
</template>

<style scoped>
.case-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 20px;
  box-shadow: var(--ds-shadow);
}
.case-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.case-title {
  display: block;
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.case-sub {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.case-count {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  white-space: nowrap;
}
.case-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 14px 0 4px;
}
.tag-chip {
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--ds-border);
  background: #fff;
  color: var(--ds-text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}
.tag-chip:hover {
  border-color: rgba(212, 168, 87, 0.55);
  color: var(--ds-primary-dark);
}
.tag-chip.active {
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-primary-dark);
  font-weight: 600;
}
.case-empty {
  padding: 48px 20px;
  text-align: center;
  color: var(--ds-text-tertiary);
}
.case-empty p {
  margin: 0 0 6px;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.case-empty span {
  font-size: 12px;
}
.case-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  margin-top: 14px;
}
.case-item {
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  overflow: hidden;
  background: var(--ds-bg-page);
}
.case-compare {
  position: relative;
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 6px;
  padding: 8px;
  background: #fff;
}
.case-img {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 8px;
  overflow: hidden;
  display: block;
}
.case-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 8px;
  box-sizing: border-box;
  background: linear-gradient(135deg, #f6f2e8, #fbf8f1);
  border: 1px dashed var(--ds-border);
  color: var(--ds-text-tertiary);
  font-size: 11px;
  text-align: center;
  line-height: 1.4;
}
.case-arrow {
  color: var(--ds-primary);
  font-size: 14px;
  font-weight: 700;
}
.case-label {
  position: absolute;
  top: 12px;
  padding: 2px 6px;
  border-radius: 999px;
  font-size: 10px;
  line-height: 1.2;
  color: #fff;
  background: rgba(0, 0, 0, 0.5);
}
.case-label.before {
  left: 12px;
}
.case-label.after {
  right: 12px;
  background: rgba(212, 168, 87, 0.92);
}
.case-body {
  padding: 10px 12px 12px;
}
.case-item-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
}
.case-item-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}
.case-item-tag {
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(212, 168, 87, 0.1);
  color: var(--ds-primary-dark);
  font-size: 10px;
}
.case-desc {
  margin: 6px 0 0;
  font-size: 11px;
  line-height: 1.5;
  color: var(--ds-text-tertiary);
}
@media (max-width: 1100px) {
  .case-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 768px) {
  .case-card {
    padding: 16px;
  }
}
</style>
