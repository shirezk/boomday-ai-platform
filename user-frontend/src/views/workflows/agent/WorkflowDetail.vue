<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getWorkflowCatalog, getWorkflowDefinition } from '../../../api/workflowAgent'
import { useAuthStore } from '../../../store/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const loading = ref(false)
const definition = ref(null)
const catalogItem = ref(null)
const error = ref('')

const OUTPUT_LABELS = {
  text: '文案',
  image: '图片',
  video: '视频',
  audio: '音频',
  publish_draft: '发布草稿'
}

const OUTPUT_EXAMPLES = {
  text: { title: '标题候选 / 正文 / 话题标签', desc: '可直接复制到平台发布框的成稿' },
  image: { title: '封面图 + 正文配图', desc: '与主题风格统一的图片组' },
  video: { title: '分镜视频 / 成片', desc: '按分镜生成并自动合成' },
  audio: { title: '口播音频', desc: '可直接试听与下载的配音' },
  publish_draft: { title: '发布草稿', desc: '同步到发布中心的平台草稿' }
}

const GOAL_AUDIENCE = {
  grow: '想稳定日更、提升互动的内容创作者',
  sell: '需要快速产出带货素材的电商与品牌运营',
  publish: '需要持续输出专业内容的公众号与社媒编辑',
  launch: '需要一次备齐上新素材的电商团队',
  video: '需要批量生产短视频的运营与剪辑'
}

const outputs = computed(() => {
  if (!definition.value) return []
  const result = []
  for (const step of definition.value.steps || []) {
    for (const output of step.outputs || []) {
      const key = output.type
      const exists = result.find((item) => item.type === key)
      const count = outputCount(step, output)
      if (exists) {
        if (typeof count === 'number' && typeof exists.count === 'number') {
          exists.count += count
        } else {
          exists.count = '多个'
        }
      } else {
        result.push({ type: key, label: OUTPUT_LABELS[key] || key, count })
      }
    }
  }
  return result
})

const hasVideo = computed(() => (definition.value?.steps || []).some(
  (step) => step.type === 'VIDEO_GENERATE' || (step.outputs || []).some((o) => o.type === 'video')
))

const isHeavyVideo = computed(() => hasVideo.value)

const requiresUpgrade = computed(() => {
  if (!authStore.isLoggedIn || !catalogItem.value) return false
  const required = catalogItem.value.requiredPermissions || []
  if (!required.length) return false
  const owned = authStore.allPermissions || []
  return required.some((code) => !owned.includes(code))
})

const goUpgrade = () => {
  router.push({ path: '/membership/upgrade', query: { feature: 'workflow:agent' } })
}

const faqs = computed(() => {
  if (!definition.value) return []
  const list = [
    {
      q: '生成大概需要多久？',
      a: `参考耗时约 ${Math.max(1, Math.ceil((definition.value.estimatedSeconds || 0) / 60))} 分钟，图片与视频步骤会受上游排队影响。`
    },
    {
      q: '积分什么时候扣？',
      a: '点击开始生成后按步骤扣费；失败步骤会自动退回实扣积分，未开始的步骤不扣费。'
    },
    {
      q: '可以只重新生成某一张图吗？',
      a: '可以。运行结束后在产物上点击“重新生成”，只重跑该产物并按对应步骤重新计费，其他产物不受影响。'
    },
    {
      q: '生成的内容可以直接发布吗？',
      a: '可以下载或进入发布中心创建草稿，发布前会执行内容审核。'
    }
  ]
  if (hasVideo.value) {
    list.push({
      q: '视频生成失败怎么办？',
      a: '视频步骤支持失败退款与单独重试；也可关闭视频可选步骤，仅保留图文内容。'
    })
  }
  return list
})

const definitionByCode = async () => {
  loading.value = true
  error.value = ''
  try {
    const [def, catalog] = await Promise.all([
      getWorkflowDefinition(route.params.code),
      getWorkflowCatalog().catch(() => [])
    ])
    definition.value = def
    catalogItem.value = (catalog || []).find((item) => item.code === def.code) || null
  } catch (e) {
    error.value = e.message || '工作流不存在'
  } finally {
    loading.value = false
  }
}

const outputCount = (step, output) => {
  if (step.type === 'IMAGE_GENERATE') {
    if (step.params?.perShot) return '按分镜'
    const raw = step.params?.count
    if (typeof raw === 'number') return raw
    if (typeof raw === 'string') {
      if (raw.includes('imageCount')) {
        const standard = definition.value?.qualityProfiles?.standard?.imageCount
        return typeof standard === 'number' ? standard : '多个'
      }
      const parsed = Number(raw)
      if (!Number.isNaN(parsed) && parsed > 0) return parsed
    }
    return 1
  }
  if (step.type === 'VIDEO_GENERATE') return '按分镜'
  return output.multiple ? '多个' : 1
}

const start = () => {
  router.push(`/workflows/agent/${definition.value.code}/run`)
}

const share = async () => {
  const url = `${window.location.origin}/workflows/agent/${definition.value.code}?from=share`
  try {
    await navigator.clipboard.writeText(url)
    ElMessage.success('分享链接已复制')
  } catch (e) {
    ElMessage.warning('复制失败，请手动复制地址栏链接')
  }
}

onMounted(definitionByCode)
</script>

<template>
  <div v-loading="loading" class="workflow-detail">
    <el-alert v-if="error" type="error" :title="error" :closable="false" show-icon />
    <template v-if="definition">
      <header class="header">
        <div>
          <el-button text @click="router.push('/workflows/agent')">返回工作流</el-button>
          <h1>
            {{ definition.name }}
            <el-tag v-if="catalogItem?.badge" size="small" type="warning" effect="dark">
              {{ catalogItem.badge }}
            </el-tag>
          </h1>
          <p>{{ definition.description }}</p>
          <p class="audience">适合：{{ GOAL_AUDIENCE[definition.goal] || '需要批量产出内容的内容团队' }}</p>
        </div>
        <div class="header-actions">
          <el-button plain @click="share">分享</el-button>
          <el-button v-if="requiresUpgrade" plain @click="router.push('/workflows/agent')">先看看</el-button>
          <el-button v-if="requiresUpgrade" type="warning" size="large" @click="goUpgrade">升级会员</el-button>
          <el-button v-else type="primary" size="large" @click="start">使用此工作流</el-button>
        </div>
      </header>

      <el-alert
        v-if="isHeavyVideo"
        class="video-warning"
        type="warning"
        title="视频生成耗时较长、积分较高，建议先确认脚本再生成视频"
        :closable="false"
        show-icon
      />

      <section class="panel">
        <div class="panel-head">
          <h2>你将获得</h2>
          <span class="muted">以下为示例，非本次生成结果</span>
        </div>
        <div class="output-grid">
          <div v-for="(item, index) in outputs" :key="`${item.type}-${index}`" class="output-card">
            <div class="output-preview" :class="`preview-${item.type}`">
              <span>{{ item.label }}</span>
            </div>
            <div class="output-info">
              <strong>{{ OUTPUT_EXAMPLES[item.type]?.title || item.label }}</strong>
              <span>{{ OUTPUT_EXAMPLES[item.type]?.desc || '本次工作流产物' }}</span>
              <em>数量：{{ item.count }}</em>
            </div>
            <el-tag class="sample-tag" size="small" effect="plain">示例</el-tag>
          </div>
        </div>
      </section>

      <section class="panel">
        <h2>执行步骤</h2>
        <ol class="steps">
          <li v-for="(step, index) in definition.steps" :key="step.key">
            <span class="index">{{ index + 1 }}</span>
            <div>
              <strong>
                {{ step.name }}
                <span v-if="step.optional" class="optional">可选</span>
              </strong>
              <p>{{ step.outputs?.map((o) => o.title).join('、') || '生成内容' }}</p>
            </div>
          </li>
        </ol>
      </section>

      <section class="panel">
        <h2>需要准备</h2>
        <ul class="materials">
          <li v-for="field in definition.inputSchema" :key="field.key">
            {{ field.label }}
            <span v-if="field.required" class="required">必填</span>
            <span v-else class="optional-text">选填</span>
          </li>
        </ul>
        <p class="tip">
          预计耗时约 {{ Math.max(1, Math.ceil((definition.estimatedSeconds || 0) / 60)) }} 分钟，
          参考积分 {{ catalogItem ? `${catalogItem.estimatedPoints} 积分起` : '以方案确认页为准' }}。
        </p>
      </section>

      <section class="panel">
        <h2>常见问题</h2>
        <el-collapse>
          <el-collapse-item v-for="(item, index) in faqs" :key="index" :title="item.q">
            <p class="faq-answer">{{ item.a }}</p>
          </el-collapse-item>
        </el-collapse>
      </section>

      <div class="bottom-bar">
        <div class="bottom-info">
          <strong>{{ catalogItem ? `${catalogItem.estimatedPoints} 积分起` : '按步骤计费' }}</strong>
          <span>{{ requiresUpgrade ? '当前会员等级不足，升级后可运行' : '失败步骤自动退款' }}</span>
        </div>
        <el-button v-if="requiresUpgrade" type="warning" size="large" @click="goUpgrade">升级会员</el-button>
        <el-button v-else type="primary" size="large" @click="start">使用此工作流</el-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.workflow-detail {
  max-width: 960px;
  margin: 0 auto;
  padding: 24px 24px 100px;
}
.header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 20px;
}
.header h1 {
  margin: 8px 0;
  font-size: 28px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.header p {
  margin: 0;
  color: #6b7280;
}
.header .audience {
  margin-top: 6px;
  font-size: 13px;
}
.header-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}
.video-warning {
  margin-bottom: 16px;
}
.panel {
  padding: 18px 20px;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  background: #fff;
  margin-bottom: 16px;
}
.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}
.panel h2 {
  margin: 0 0 14px;
  font-size: 18px;
}
.muted {
  color: #9ca3af;
  font-size: 12px;
}
.output-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.output-card {
  position: relative;
  display: flex;
  gap: 12px;
  padding: 12px;
  border: 1px solid #f3f4f6;
  border-radius: 12px;
}
.output-preview {
  width: 84px;
  height: 84px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 13px;
  flex-shrink: 0;
  background: linear-gradient(135deg, #93c5fd, #2563eb);
}
.preview-video {
  background: linear-gradient(135deg, #c4b5fd, #7c3aed);
}
.preview-audio {
  background: linear-gradient(135deg, #6ee7b7, #059669);
}
.preview-publish_draft {
  background: linear-gradient(135deg, #fcd34d, #d97706);
}
.output-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #6b7280;
}
.output-info strong {
  color: #111827;
  font-size: 14px;
}
.output-info em {
  font-style: normal;
  color: #9ca3af;
}
.sample-tag {
  position: absolute;
  top: 10px;
  right: 10px;
}
.steps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.steps li {
  display: flex;
  gap: 12px;
}
.index {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  flex-shrink: 0;
}
.steps strong {
  font-size: 14px;
}
.steps p {
  margin: 4px 0 0;
  color: #6b7280;
  font-size: 13px;
}
.optional,
.required {
  margin-left: 8px;
  padding: 1px 6px;
  border-radius: 4px;
  font-size: 11px;
  background: #f3f4f6;
  color: #6b7280;
}
.required {
  background: #fef2f2;
  color: #dc2626;
}
.materials {
  margin: 0;
  padding-left: 18px;
  color: #374151;
}
.materials li {
  margin-bottom: 6px;
}
.optional-text {
  margin-left: 8px;
  color: #9ca3af;
  font-size: 12px;
}
.tip {
  margin: 12px 0 0;
  color: #9ca3af;
  font-size: 12px;
}
.faq-answer {
  margin: 0;
  color: #4b5563;
  font-size: 13px;
  line-height: 1.7;
}
.bottom-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 24px;
  background: rgba(255, 255, 255, 0.96);
  border-top: 1px solid #e5e7eb;
  backdrop-filter: blur(8px);
  z-index: 10;
}
.bottom-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.bottom-info strong {
  color: #2563eb;
  font-size: 16px;
}
.bottom-info span {
  color: #9ca3af;
  font-size: 12px;
}
@media (max-width: 640px) {
  .header {
    flex-direction: column;
  }
  .output-grid {
    grid-template-columns: 1fr;
  }
  .workflow-detail {
    padding: 16px 16px 100px;
  }
}
</style>
