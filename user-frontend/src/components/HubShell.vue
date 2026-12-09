<script setup>
import { computed, ref } from 'vue'

/**
 * 聚合工作台统一外壳。
 * 统一处理左侧快捷栏避让、标题与工具切换、子页面双重内边距等问题，
 * 避免各 hub 页面各写一套布局导致样式漂移。
 */
const props = defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  eyebrow: { type: String, default: 'WORKBENCH' },
  tabs: { type: Array, required: true }
})

const activeTab = ref(props.tabs[0]?.name || '')
const current = computed(
  () => props.tabs.find((tab) => tab.name === activeTab.value)?.component || props.tabs[0]?.component
)
</script>

<template>
  <div class="hub-page">
    <div class="hub-shell">
      <header class="hub-header">
        <div class="hub-heading">
          <span class="hub-eyebrow">{{ eyebrow }}</span>
          <h1 class="hub-title">{{ title }}</h1>
          <p v-if="description" class="hub-desc">{{ description }}</p>
        </div>
        <span class="hub-count">{{ tabs.length }} 个工具</span>
      </header>

      <nav class="hub-tabs" role="tablist" :aria-label="title">
        <button
          v-for="tab in tabs"
          :key="tab.name"
          type="button"
          class="hub-tab"
          :class="{ 'is-active': activeTab === tab.name }"
          role="tab"
          :aria-selected="activeTab === tab.name"
          @click="activeTab = tab.name"
        >
          <el-icon v-if="tab.icon" class="hub-tab-icon"><component :is="tab.icon" /></el-icon>
          <span>{{ tab.label }}</span>
        </button>
      </nav>

      <div class="hub-body">
        <div class="hub-embed">
          <component :is="current" />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 左侧悬浮快捷栏宽 60px + 左偏移 20px，桌面端预留安全间距，避免标题与首个 Tab 被遮挡 */
.hub-page {
  box-sizing: border-box;
  padding: 24px clamp(16px, 3vw, 40px) 64px;
}

@media (min-width: 1201px) {
  .hub-page {
    padding-left: 104px;
  }
}

.hub-shell {
  max-width: 1120px;
  margin: 0 auto;
}

.hub-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.hub-eyebrow {
  display: block;
  margin-bottom: 6px;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.18em;
  color: var(--ds-primary-dark, #8a5a2b);
}

.hub-title {
  margin: 0 0 6px;
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
}

.hub-desc {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary, #9a9483);
}

.hub-count {
  flex-shrink: 0;
  padding-bottom: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
  white-space: nowrap;
}

/* 工具切换：带图标的胶囊标签，窄屏横向滚动，不换行挤压 */
.hub-tabs {
  display: flex;
  gap: 6px;
  margin-bottom: 20px;
  padding: 6px;
  overflow-x: auto;
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #e8e3d8);
  border-radius: 14px;
  scrollbar-width: none;
}

.hub-tabs::-webkit-scrollbar {
  display: none;
}

.hub-tab {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 16px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  color: var(--ds-text-secondary, #6b6a63);
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.2s ease;
}

.hub-tab:hover {
  background: var(--ds-bg-page, #faf8f4);
  color: var(--ds-text, #1a1814);
}

.hub-tab.is-active {
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary, #d4a857), var(--ds-primary-dark, #8a5a2b));
  box-shadow: 0 6px 16px -8px rgba(212, 168, 87, 0.7);
}

.hub-tab-icon {
  font-size: 15px;
}

.hub-body {
  min-height: 120px;
}

.hub-embed {
  min-width: 0;
}

/*
 * 被嵌入的子页面原本是独立整页（自带 32px/7vw 内边距与 100vh 最小高度），
 * 直接嵌入会产生双重留白和超长空白，这里统一去掉子页面根节点外层间距，
 * 由 hub-page 统一控制页面边距。
 */
.hub-body :deep(.hub-embed > *) {
  width: 100%;
  min-height: 0;
  padding: 0;
}

@media (max-width: 768px) {
  .hub-page {
    padding: 16px 14px 40px;
  }

  .hub-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .hub-count {
    display: none;
  }

  .hub-tab {
    padding: 8px 12px;
    font-size: 12px;
  }
}
</style>
