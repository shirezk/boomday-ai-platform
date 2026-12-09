<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getEcommerceShowcase as getShowcaseConfig } from '../../config/ecommerceShowcase'
import {
  getEcommerceShowcase as fetchShowcaseAssets,
  retryEcommerceShowcase
} from '../../api/ecommerce'
import EcommerceEffectPreview from './EcommerceEffectPreview.vue'
import EcommerceCaseGallery from './EcommerceCaseGallery.vue'
import EcommerceGenerationProgress from './EcommerceGenerationProgress.vue'
import EcommerceBeforeAfter from './EcommerceBeforeAfter.vue'

const props = defineProps({
  scene: { type: String, required: true },
  hasResult: { type: Boolean, default: false },
  generating: { type: Boolean, default: false },
  doneCount: { type: Number, default: 0 },
  totalCount: { type: Number, default: 0 },
  failedCount: { type: Number, default: 0 }
})

defineEmits(['retry-failed', 'start-create'])

const activeTab = ref('result')

const tabs = [
  { key: 'result', label: 'AI创作结果' },
  { key: 'cases', label: '创作案例展示' },
  { key: 'effect', label: '效果展示' }
]

const showcaseConfig = computed(() => getShowcaseConfig(props.scene))
const remoteAssets = ref({})
const remoteGenerating = ref(false)
const remoteStatus = ref('')
const remoteError = ref('')
const retryingShowcase = ref(false)
let pollTimer = null
let pollCount = 0

function stopPolling() {
  if (pollTimer) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

function schedulePolling() {
  stopPolling()
  pollTimer = setTimeout(async () => {
    pollCount += 1
    if (pollCount > 60) {
      remoteGenerating.value = false
      return
    }
    await loadShowcase()
    if (!remoteGenerating.value) stopPolling()
  }, 5000)
}

async function loadShowcase() {
  try {
    const data = await fetchShowcaseAssets(props.scene)
    remoteAssets.value = data?.assets || {}
    remoteStatus.value = data?.status || ''
    const errors = Object.values(data?.errors || {}).filter(Boolean)
    remoteError.value = errors.length ? errors[0] : ''
    remoteGenerating.value =
      data?.generating === true || data?.status === 'GENERATING'
    if (remoteGenerating.value) schedulePolling()
  } catch (e) {
    remoteGenerating.value = false
    remoteStatus.value = 'FAILED'
    remoteError.value = e?.message || ''
  }
}

async function retryShowcase() {
  if (retryingShowcase.value) return
  retryingShowcase.value = true
  try {
    await retryEcommerceShowcase(props.scene)
    remoteStatus.value = 'GENERATING'
    remoteGenerating.value = true
    remoteError.value = ''
    await loadShowcase()
  } catch (e) {
    remoteError.value = e?.message || '重新生成失败'
  } finally {
    retryingShowcase.value = false
  }
}

const cases = computed(() => {
  const list = showcaseConfig.value?.cases || []
  return list.map((item, index) => {
    const key = `case${index + 1}`
    return {
      ...item,
      before: remoteAssets.value[`${key}_before`] || '',
      after: remoteAssets.value[`${key}_after`] || ''
    }
  })
})

const effect = computed(() => {
  const base = showcaseConfig.value?.effect
  if (!base) return null
  return {
    ...base,
    before: remoteAssets.value.case1_before || '',
    after: remoteAssets.value.case1_after || ''
  }
})

const showcaseStatusText = computed(() => {
  if (remoteStatus.value === 'GENERATING') {
    return '示例图正在使用已配置的图片模型生成，完成后自动更新'
  }
  if (remoteStatus.value === 'FAILED') {
    return remoteError.value ? `示例图生成失败：${remoteError.value}` : '示例图生成失败'
  }
  if (remoteStatus.value === 'PARTIAL') {
    return '部分示例图生成失败，已展示成功的结果'
  }
  if (remoteStatus.value === 'PENDING') {
    return '示例图待生成'
  }
  return ''
})

const canRetryShowcase = computed(
  () => remoteStatus.value === 'FAILED' || remoteStatus.value === 'PARTIAL'
)

const sceneName = computed(() => showcaseConfig.value?.sceneName || '效果展示')
const successCount = computed(() => Math.max(0, props.doneCount - props.failedCount))

onMounted(loadShowcase)
watch(
  () => props.scene,
  () => {
    stopPolling()
    pollCount = 0
    remoteAssets.value = {}
    remoteGenerating.value = false
    loadShowcase()
  }
)
onBeforeUnmount(stopPolling)
</script>

<template>
  <div class="result-panel">
    <div class="panel-tabs">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="panel-tab"
        :class="{ active: activeTab === tab.key }"
        @click="activeTab = tab.key"
      >
        {{ tab.label }}
      </button>
    </div>

    <div class="panel-body">
      <div
        v-if="showcaseStatusText && (activeTab !== 'result' || !hasResult)"
        class="showcase-status"
        :class="{ failed: remoteStatus === 'FAILED' }"
      >
        <span class="showcase-status-text">{{ showcaseStatusText }}</span>
        <el-button
          v-if="canRetryShowcase"
          size="small"
          plain
          :loading="retryingShowcase"
          @click="retryShowcase"
          >重新生成示例图</el-button
        >
      </div>

      <template v-if="activeTab === 'result'">
        <EcommerceGenerationProgress
          v-if="generating"
          :done="doneCount"
          :total="totalCount"
          :failed="failedCount"
        />

        <template v-else-if="hasResult">
          <div class="result-status">
            <div class="status-left">
              <span class="status-total">共 {{ totalCount }} 张</span>
              <span class="status-ok">成功 {{ successCount }}</span>
              <span v-if="failedCount" class="status-fail">失败 {{ failedCount }}</span>
            </div>
            <el-button v-if="failedCount" size="small" plain @click="$emit('retry-failed')">
              重试失败项
            </el-button>
          </div>
          <slot name="result" />
        </template>

        <EcommerceEffectPreview
          v-else
          :effect="effect"
          :case-count="cases.length"
          :generating="remoteGenerating"
          @view-cases="activeTab = 'cases'"
          @start-create="$emit('start-create')"
        />
      </template>

      <EcommerceCaseGallery
        v-else-if="activeTab === 'cases'"
        :cases="cases"
        :generating="remoteGenerating"
      />

      <div v-else class="effect-tab">
        <div class="effect-tab-head">
          <span class="effect-tab-title">{{ sceneName }}</span>
          <span class="effect-tab-sub">效果示意，上传素材后即可生成同风格结果</span>
        </div>
        <EcommerceBeforeAfter
          v-if="effect?.before && effect?.after"
          :before="effect.before"
          :after="effect.after"
          ratio="16 / 9"
          :caption="effect.caption"
        />
        <div v-else class="effect-tab-empty">效果展示准备中</div>
        <div v-if="cases.length" class="effect-tab-cases">
          <div class="effect-tab-cases-title">更多案例</div>
          <div class="effect-case-row">
            <div v-for="item in cases" :key="item.id" class="effect-case-item">
              <el-image
                class="effect-case-img"
                :src="item.after"
                fit="cover"
                lazy
                :preview-src-list="[item.before, item.after]"
                :initial-index="1"
                preview-teleported
              />
              <span class="effect-case-name">{{ item.title }}</span>
            </div>
          </div>
        </div>
        <el-button type="primary" class="effect-cta" @click="$emit('start-create')"
          >用我的素材生成</el-button
        >
      </div>
    </div>
  </div>
</template>

<style scoped>
.result-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.panel-tabs {
  display: inline-flex;
  align-self: flex-start;
  gap: 4px;
  padding: 4px;
  background: rgba(212, 168, 87, 0.08);
  border-radius: 999px;
}
.panel-tab {
  padding: 7px 16px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--ds-text-secondary);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s ease;
  white-space: nowrap;
}
.panel-tab:hover {
  color: var(--ds-primary-dark);
}
.panel-tab.active {
  background: #fff;
  color: var(--ds-primary-dark);
  font-weight: 700;
  box-shadow: 0 2px 8px rgba(212, 168, 87, 0.18);
}
.panel-body {
  min-width: 0;
}
.showcase-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding: 9px 14px;
  border-radius: 10px;
  background: rgba(212, 168, 87, 0.1);
  color: var(--ds-primary-dark);
  font-size: 12px;
  line-height: 1.5;
}
.showcase-status.failed {
  background: rgba(245, 87, 108, 0.08);
  color: #c0392b;
}
.showcase-status-text {
  flex: 1;
  min-width: 0;
}
.result-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  margin-bottom: 12px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
}
.status-left {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.status-ok {
  color: #3f9d63;
  font-weight: 600;
}
.status-fail {
  color: #f5576c;
  font-weight: 600;
}
.effect-tab {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 20px;
  box-shadow: var(--ds-shadow);
}
.effect-tab-head {
  margin-bottom: 14px;
}
.effect-tab-title {
  display: block;
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.effect-tab-sub {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.effect-tab-empty {
  border: 1px dashed var(--ds-border);
  border-radius: 12px;
  padding: 56px 20px;
  text-align: center;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}
.effect-tab-cases {
  margin-top: 18px;
}
.effect-tab-cases-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 10px;
}
.effect-case-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}
.effect-case-item {
  min-width: 0;
}
.effect-case-img {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 10px;
  overflow: hidden;
  display: block;
}
.effect-case-name {
  display: block;
  margin-top: 6px;
  font-size: 11px;
  color: var(--ds-text-secondary);
  text-align: center;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.effect-cta {
  width: 100%;
  margin-top: 18px;
  height: 42px;
  border-radius: 10px;
}
@media (max-width: 768px) {
  .panel-tabs {
    width: 100%;
    overflow-x: auto;
  }
  .panel-tab {
    flex: 1;
    padding: 7px 10px;
    font-size: 12px;
  }
  .effect-case-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .result-status {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
