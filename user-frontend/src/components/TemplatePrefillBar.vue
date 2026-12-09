<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getPrefillParams, getPrefillPayload } from '../utils/prefill'

const route = useRoute()
const dismissed = ref(false)

const payload = computed(() => getPrefillPayload(route))

const templateName = computed(() => {
  const data = payload.value
  if (data && data.name) return data.name
  return ''
})

const entries = computed(() => Object.entries(getPrefillParams(route)).slice(0, 6))

const visible = computed(
  () =>
    (!!route.query.prefill || !!route.query.template) &&
    entries.value.length > 0 &&
    !dismissed.value
)

watch(
  () => route.fullPath,
  () => {
    dismissed.value = false
  }
)
</script>

<template>
  <div v-if="visible" class="template-bar">
    <div class="template-bar-inner">
      <span class="tb-icon">✨</span>
      <span class="tb-title">已载入模板{{ templateName ? `「${templateName}」` : '' }}</span>
      <span v-for="[key, value] in entries" :key="key" class="tb-chip">
        {{ key }}：{{ value }}
      </span>
      <button class="tb-close" @click="dismissed = true">关闭</button>
    </div>
  </div>
</template>

<style scoped>
.template-bar {
  position: relative;
  z-index: 90;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.16), rgba(184, 144, 66, 0.08));
  border-bottom: 1px solid rgba(212, 168, 87, 0.28);
}

.template-bar-inner {
  max-width: 1280px;
  margin: 0 auto;
  padding: 8px 32px;
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.tb-icon {
  font-size: 14px;
}

.tb-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-primary-dark, #8a5a2b);
  flex-shrink: 0;
}

.tb-chip {
  font-size: 11px;
  color: var(--ds-text-secondary, #5c5648);
  background: rgba(255, 255, 255, 0.75);
  border: 1px solid rgba(212, 168, 87, 0.25);
  padding: 2px 8px;
  border-radius: 999px;
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tb-close {
  margin-left: auto;
  border: none;
  background: transparent;
  color: var(--ds-text-tertiary, #9a9483);
  font-size: 12px;
  cursor: pointer;
  flex-shrink: 0;
}

.tb-close:hover {
  color: var(--ds-primary-dark, #8a5a2b);
}
</style>
