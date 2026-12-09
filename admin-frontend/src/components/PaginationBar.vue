<script setup>
import { computed } from 'vue'
import { ArrowDown, ArrowLeft, ArrowRight } from '@element-plus/icons-vue'

const props = defineProps({
  total: { type: Number, default: 0 },
  current: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  pageSizes: { type: Array, default: () => [10, 20, 50] }
})

const emit = defineEmits(['update:current', 'update:size', 'change'])

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / props.size)))

const pageNumbers = computed(() => {
  const pages = []
  const tp = totalPages.value
  const cur = props.current
  if (tp <= 7) {
    for (let i = 1; i <= tp; i++) pages.push(i)
  } else {
    pages.push(1)
    if (cur > 4) pages.push('...')
    const start = Math.max(2, cur - 1)
    const end = Math.min(tp - 1, cur + 1)
    for (let i = start; i <= end; i++) pages.push(i)
    if (cur < tp - 3) pages.push('...')
    pages.push(tp)
  }
  return pages
})

function goPage(p) {
  if (p < 1 || p > totalPages.value || p === props.current) return
  emit('update:current', p)
  emit('change')
}

function changeSize(e) {
  const newSize = Number(e.target.value)
  emit('update:size', newSize)
  emit('update:current', 1)
  emit('change')
}

function jumpTo(e) {
  const p = parseInt(e.target.value, 10)
  if (!isNaN(p)) goPage(p)
  e.target.value = ''
}
</script>

<template>
  <div class="pg-bar">
    <div class="pg-left">
      <span class="pg-total">
        <span class="pg-total-label">TOTAL</span>
        <b>{{ total.toLocaleString() }}</b>
        <span class="pg-total-caption">条记录</span>
      </span>
      <div class="pg-size-wrap">
        <select class="pg-size" :value="size" @change="changeSize">
          <option v-for="s in pageSizes" :key="s" :value="s">{{ s }} / PAGE</option>
        </select>
        <el-icon class="pg-size-arrow"><ArrowDown /></el-icon>
      </div>
    </div>

    <div class="pg-right">
      <button class="pg-btn" :disabled="current <= 1" @click="goPage(current - 1)">
        <el-icon><ArrowLeft /></el-icon>
      </button>
      <template v-for="(p, i) in pageNumbers" :key="i">
        <span v-if="p === '...'" class="pg-ellipsis">···</span>
        <button v-else class="pg-num" :class="{ active: p === current }" @click="goPage(p)">
          {{ p }}
        </button>
      </template>
      <button class="pg-btn" :disabled="current >= totalPages" @click="goPage(current + 1)">
        <el-icon><ArrowRight /></el-icon>
      </button>

      <div class="pg-jump">
        <span class="pg-jump-label">GOTO</span>
        <input class="pg-input" type="number" min="1" @keyup.enter="jumpTo" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.pg-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  font-size: 13px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.pg-left {
  display: flex;
  align-items: center;
  gap: 20px;
}

.pg-total {
  display: flex;
  align-items: baseline;
  gap: 8px;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}

.pg-total-label {
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.15em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.pg-total b {
  color: var(--ds-text);
  font-weight: 700;
  font-size: 20px;
  font-variant-numeric: tabular-nums;
  font-family: var(--ds-font-display);
  line-height: 1;
}

.pg-total-caption {
  font-size: 12px;
  font-style: normal;
  color: var(--ds-text-tertiary);
}

.pg-size-wrap {
  position: relative;
  display: inline-flex;
  align-items: center;
}

.pg-size {
  height: 36px;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  padding: 0 32px 0 14px;
  background: var(--ds-bg-elevated);
  color: var(--ds-text-secondary);
  cursor: pointer;
  outline: none;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.05em;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  appearance: none;
  -webkit-appearance: none;
  font-family: var(--ds-font-body);
  text-transform: none;
}

.pg-size:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary-dark);
}

.pg-size:focus {
  border-color: var(--ds-primary);
  box-shadow: 0 0 0 4px rgba(212, 168, 87, 0.12);
}

.pg-size-arrow {
  position: absolute;
  right: 10px;
  top: 50%;
  transform: translateY(-50%);
  font-size: 12px;
  color: var(--ds-text-tertiary);
  pointer-events: none;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.pg-size-wrap:hover .pg-size-arrow {
  color: var(--ds-primary);
}

.pg-right {
  display: flex;
  align-items: center;
  gap: 4px;
}

.pg-btn {
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  background: var(--ds-bg-elevated);
  color: var(--ds-text-secondary);
  cursor: pointer;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  font-size: 14px;
}

.pg-btn:hover:not(:disabled) {
  color: var(--ds-primary);
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.06);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.2);
}

.pg-btn:active:not(:disabled) {
  transform: scale(0.97);
}

.pg-btn:disabled {
  color: var(--ds-border);
  background: var(--ds-bg);
  border-color: var(--ds-border-light);
  cursor: not-allowed;
  transform: none;
  box-shadow: none;
}

.pg-ellipsis {
  width: 34px;
  height: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ds-text-tertiary);
  font-size: 12px;
  letter-spacing: 2px;
}

.pg-num {
  min-width: 36px;
  height: 36px;
  padding: 0 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid transparent;
  border-radius: var(--ds-radius-sm);
  background: transparent;
  color: var(--ds-text-secondary);
  cursor: pointer;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  font-size: 13px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  font-family: var(--ds-font-body);
}

.pg-num:hover {
  color: var(--ds-primary-dark);
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.06);
  transform: translateY(-1px);
}

.pg-num.active {
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  border-color: var(--ds-primary);
  color: #fff;
  font-weight: 600;
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.4);
}

.pg-jump {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 16px;
  padding-left: 20px;
  border-left: 1px solid var(--ds-border-light);
  color: var(--ds-text-tertiary);
  font-size: 11px;
}

.pg-jump-label {
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.15em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.pg-input {
  width: 52px;
  height: 36px;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  text-align: center;
  outline: none;
  color: var(--ds-text);
  font-size: 13px;
  font-weight: 500;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  font-family: var(--ds-font-body);
  font-variant-numeric: tabular-nums;
  background: var(--ds-bg-elevated);
}

.pg-input:hover {
  border-color: var(--ds-primary);
}

.pg-input:focus {
  border-color: var(--ds-primary);
  background: var(--ds-bg);
  box-shadow: 0 0 0 4px rgba(212, 168, 87, 0.12);
}

.pg-input::-webkit-outer-spin-button,
.pg-input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}

.pg-input[type='number'] {
  -moz-appearance: textfield;
}

@media (max-width: 768px) {
  .pg-bar {
    flex-direction: column;
    align-items: center;
    gap: 16px;
  }

  .pg-left {
    order: 2;
    width: 100%;
    justify-content: center;
  }

  .pg-right {
    order: 1;
    flex-wrap: wrap;
    justify-content: center;
  }
}

@media (max-width: 480px) {
  .pg-jump {
    display: none;
  }

  .pg-num {
    min-width: 30px;
    height: 30px;
    font-size: 12px;
  }

  .pg-btn {
    width: 30px;
    height: 30px;
    font-size: 12px;
  }

  .pg-ellipsis {
    width: 30px;
    height: 30px;
  }

  .pg-total b {
    font-size: 18px;
  }
}
</style>
