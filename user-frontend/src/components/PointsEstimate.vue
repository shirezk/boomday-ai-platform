<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()

const props = defineProps({
  balance: { type: Number, required: true },
  cost: { type: Number, default: 0 },
  featureLabel: { type: String, default: '本次调用' },
  showBalance: { type: Boolean, default: true },
  showEstimate: { type: Boolean, default: true },
  enabled: { type: Boolean, default: true }
})

const isLowPoints = computed(() => props.cost > 0 && props.balance < props.cost)
const hasCost = computed(() => props.enabled && props.cost > 0)
</script>

<template>
  <div class="points-estimate">
    <div v-if="showBalance" class="points-pill" :class="{ 'points-low': isLowPoints }">
      <svg class="bolt" viewBox="0 0 24 24" width="16" height="16" fill="currentColor">
        <path
          d="M13 2L4.09 12.97a.5.5 0 00.39.81H11l-1 8.22 8.91-10.97a.5.5 0 00-.39-.81H13l1-7.22z"
        />
      </svg>
      <span class="points-label">积分余额</span>
      <span class="points-value">{{ balance }}</span>
      <span v-if="isLowPoints" class="points-recharge" @click="router.push('/credits/recharge')"
        >去充值</span
      >
    </div>

    <div v-if="showEstimate" class="cost-summary">
      <div class="cost-summary-header">
        <svg class="cost-icon" viewBox="0 0 24 24" width="18" height="18" fill="currentColor">
          <path
            d="M13 2L4.09 12.97a.5.5 0 00.39.81H11l-1 8.22 8.91-10.97a.5.5 0 00-.39-.81H13l1-7.22z"
          />
        </svg>
        <span class="cost-title">积分消耗预估</span>
      </div>
      <div class="cost-list">
        <div v-if="hasCost" class="cost-row">
          <span class="cost-label">{{ featureLabel }}</span>
          <span class="cost-value">消耗 {{ cost }} 积分</span>
        </div>
        <div v-else-if="!enabled" class="cost-row">
          <span class="cost-label">{{ featureLabel }}</span>
          <span class="cost-value">暂未开放</span>
        </div>
      </div>
      <div class="cost-total">
        <span class="cost-total-label">预计总消耗</span>
        <span v-if="!enabled" class="cost-total-value cost-empty">功能未开放</span>
        <span v-else-if="isLowPoints" class="cost-total-value cost-low">余额不足</span>
        <span v-else-if="hasCost" class="cost-total-value">{{ cost }} 积分</span>
        <span v-else class="cost-total-value cost-free">免费</span>
      </div>
      <p v-if="hasCost" class="cost-note">
        提交后即按预估扣除积分；如生成失败，可在「积分中心 - 积分明细」查看扣费记录。
      </p>
    </div>
  </div>
</template>

<style scoped>
.points-estimate {
  width: 100%;
  box-sizing: border-box;
  margin-bottom: 20px;
}

.points-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 20px;
  padding: 8px 16px;
  background: rgba(77, 107, 254, 0.08);
  border-radius: 999px;
  font-size: 13px;
  color: var(--ds-primary);
  transition: var(--ds-transition);
}

.points-pill .bolt {
  color: var(--ds-primary);
}

.points-label {
  color: var(--ds-primary);
  opacity: 0.8;
}

.points-value {
  font-weight: 700;
  color: var(--ds-primary);
}

.points-pill.points-low {
  background: rgba(245, 87, 108, 0.1);
  border: 1px solid rgba(245, 87, 108, 0.35);
}

.points-pill.points-low .bolt,
.points-pill.points-low .points-label,
.points-pill.points-low .points-value {
  color: #f5576c;
}

.points-recharge {
  margin-left: 4px;
  padding: 1px 8px;
  border-radius: 999px;
  background: #f5576c;
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.cost-low {
  color: #f5576c;
}

.cost-summary {
  padding: 16px 20px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.06), rgba(77, 107, 254, 0.02));
  border: 1px solid rgba(77, 107, 254, 0.18);
  border-radius: var(--ds-radius, 12px);
  box-shadow: var(--ds-shadow);
  transition: var(--ds-transition);
}

.cost-summary-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.cost-icon {
  color: var(--ds-primary);
}

.cost-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text);
}

.cost-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.cost-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.cost-label {
  color: var(--ds-text-secondary);
}

.cost-value {
  color: var(--ds-text);
  font-weight: 600;
}

.cost-empty {
  color: var(--ds-text-tertiary);
  font-weight: 400;
}

.cost-free {
  color: #67c23a;
}

.cost-total {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px dashed rgba(77, 107, 254, 0.2);
}

.cost-total-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.cost-total-value {
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-primary);
}

.cost-note {
  margin: 10px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-tertiary);
}

@media (max-width: 768px) {
  .points-pill {
    margin-bottom: 16px;
    padding: 7px 14px;
  }

  .cost-summary {
    padding: 14px 16px;
  }
}

@media (max-width: 640px) {
  .points-pill {
    margin-bottom: 14px;
    padding: 6px 12px;
    font-size: 12px;
  }

  .cost-summary {
    padding: 12px 14px;
  }

  .cost-title {
    font-size: 13px;
  }

  .cost-total-value {
    font-size: 16px;
  }
}
</style>
