<script setup>
import { ref } from 'vue'

defineProps({
  before: { type: String, default: '' },
  after: { type: String, default: '' },
  beforeLabel: { type: String, default: '原图' },
  afterLabel: { type: String, default: 'AI作品' },
  ratio: { type: String, default: '4 / 3' },
  caption: { type: String, default: '' }
})

const pos = ref(50)
const wrapRef = ref(null)
let dragging = false

const clamp = (value) => Math.min(100, Math.max(0, value))

const updateFromEvent = (event) => {
  const el = wrapRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  if (!rect.width) return
  pos.value = clamp(((event.clientX - rect.left) / rect.width) * 100)
}

const onPointerDown = (event) => {
  dragging = true
  if (wrapRef.value?.setPointerCapture) {
    try {
      wrapRef.value.setPointerCapture(event.pointerId)
    } catch (e) {}
  }
  updateFromEvent(event)
}

const onPointerMove = (event) => {
  if (dragging) updateFromEvent(event)
}

const stopDrag = () => {
  dragging = false
}

const onKeydown = (event) => {
  if (event.key === 'ArrowLeft') {
    pos.value = clamp(pos.value - 5)
    event.preventDefault()
  } else if (event.key === 'ArrowRight') {
    pos.value = clamp(pos.value + 5)
    event.preventDefault()
  }
}
</script>

<template>
  <div class="ba-block">
    <div
      ref="wrapRef"
      class="ba-wrap"
      :style="{ aspectRatio: ratio }"
      role="slider"
      tabindex="0"
      :aria-valuenow="Math.round(pos)"
      aria-valuemin="0"
      aria-valuemax="100"
      aria-label="原图与AI作品对比"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="stopDrag"
      @pointercancel="stopDrag"
      @pointerleave="stopDrag"
      @keydown="onKeydown"
    >
      <img v-if="after" class="ba-img" :src="after" :alt="afterLabel" draggable="false" />
      <img
        v-if="before"
        class="ba-img ba-before"
        :src="before"
        :alt="beforeLabel"
        :style="{ clipPath: `inset(0 ${100 - pos}% 0 0)` }"
        draggable="false"
      />
      <span class="ba-tag ba-tag-left">{{ beforeLabel }}</span>
      <span class="ba-tag ba-tag-right">{{ afterLabel }}</span>
      <div class="ba-divider" :style="{ left: `${pos}%` }">
        <span class="ba-handle">⇄</span>
      </div>
    </div>
    <p v-if="caption" class="ba-caption">{{ caption }}</p>
  </div>
</template>

<style scoped>
.ba-block {
  width: 100%;
}
.ba-wrap {
  position: relative;
  width: 100%;
  border-radius: 12px;
  overflow: hidden;
  background: #f4f2ec;
  cursor: ew-resize;
  touch-action: none;
  user-select: none;
  outline: none;
}
.ba-wrap:focus-visible {
  box-shadow: 0 0 0 3px rgba(212, 168, 87, 0.35);
}
.ba-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  pointer-events: none;
}
.ba-before {
  transition: clip-path 0.05s linear;
}
.ba-tag {
  position: absolute;
  top: 10px;
  z-index: 3;
  padding: 3px 8px;
  border-radius: 999px;
  font-size: 11px;
  line-height: 1;
  color: #fff;
  background: rgba(0, 0, 0, 0.55);
  backdrop-filter: blur(4px);
}
.ba-tag-left {
  left: 10px;
}
.ba-tag-right {
  right: 10px;
  background: rgba(212, 168, 87, 0.92);
}
.ba-divider {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: #fff;
  box-shadow: 0 0 6px rgba(0, 0, 0, 0.25);
  transform: translateX(-1px);
  z-index: 2;
}
.ba-handle {
  position: absolute;
  top: 50%;
  left: 50%;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: #fff;
  color: var(--ds-primary-dark);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  transform: translate(-50%, -50%);
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.2);
}
.ba-caption {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  text-align: center;
  line-height: 1.5;
}
</style>
