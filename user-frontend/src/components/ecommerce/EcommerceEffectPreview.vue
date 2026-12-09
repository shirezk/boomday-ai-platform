<script setup>
import EcommerceBeforeAfter from './EcommerceBeforeAfter.vue'

defineProps({
  effect: { type: Object, default: null },
  caseCount: { type: Number, default: 0 },
  generating: { type: Boolean, default: false }
})

defineEmits(['view-cases', 'start-create'])
</script>

<template>
  <div class="effect-card">
    <div class="effect-head">
      <div class="effect-title-wrap">
        <span class="effect-title">效果示意</span>
        <span class="effect-badge">Before / After</span>
      </div>
      <span v-if="generating" class="effect-generating">示例图生成中…</span>
      <span v-else-if="caseCount" class="effect-case-count">{{ caseCount }} 组创作案例</span>
    </div>

    <EcommerceBeforeAfter
      v-if="effect?.before && effect?.after"
      :before="effect.before"
      :after="effect.after"
      :caption="effect.caption || '效果示意，上传素材后即可生成同风格结果'"
    />
    <div v-else class="effect-empty">
      <p>{{ generating ? '示例图生成中…' : '效果示意图准备中' }}</p>
      <span>上传素材后即可生成同风格结果</span>
    </div>

    <div class="effect-actions">
      <el-button type="primary" plain @click="$emit('start-create')">开始生成</el-button>
      <el-button v-if="caseCount" plain @click="$emit('view-cases')">查看创作案例</el-button>
    </div>
  </div>
</template>

<style scoped>
.effect-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 20px;
  box-shadow: var(--ds-shadow);
}
.effect-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}
.effect-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}
.effect-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.effect-badge {
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-primary-dark);
  font-size: 11px;
}
.effect-case-count {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.effect-generating {
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-primary-dark);
  font-size: 11px;
  white-space: nowrap;
  animation: pulse 1.4s ease-in-out infinite;
}
@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.55;
  }
}
.effect-empty {
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
  padding: 48px 20px;
  text-align: center;
  color: var(--ds-text-tertiary);
}
.effect-empty p {
  margin: 0 0 6px;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.effect-empty span {
  font-size: 12px;
}
.effect-actions {
  display: flex;
  gap: 10px;
  margin-top: 16px;
}
.effect-actions .el-button {
  flex: 1;
}
@media (max-width: 768px) {
  .effect-head {
    align-items: flex-start;
    flex-direction: column;
    gap: 6px;
  }
}
</style>
