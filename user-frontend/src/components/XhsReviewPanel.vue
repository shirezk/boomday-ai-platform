<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { reviewXhs, rewriteXhs } from '../api/xhs'
import { getPoints } from '../api/generate'
import { estimatePointsByFeature } from '../api/points'

const props = defineProps({
  title: { type: String, default: '' },
  body: { type: String, default: '' },
  tags: { type: Array, default: () => [] },
  scene: { type: String, default: '' },
  keyword: { type: String, default: '' },
  auto: { type: Boolean, default: true },
  featureCode: { type: String, default: 'xhs_review' },
  // 由父页面统一展示积分预估时，可隐藏面板内的简版消耗信息
  showCost: { type: Boolean, default: true }
})

const emit = defineEmits(['apply', 'result'])

const loading = ref(false)
const rewriting = ref(false)
const result = ref(null)
const rewriteResult = ref(null)
const error = ref('')
const points = ref(0)
const cost = ref(0)
const enabled = ref(true)

const status = computed(() => {
  if (!result.value) return { text: '', type: 'info' }
  if (result.value.blocked) return { text: '禁止发布', type: 'danger' }
  const score = result.value.overallScore || 0
  if (score >= 80) return { text: '可以发布', type: 'success' }
  if (score >= 60) return { text: '建议优化', type: 'warning' }
  return { text: '建议重写', type: 'danger' }
})

const scoreColor = computed(() => {
  const score = result.value?.overallScore || 0
  if (score >= 80) return '#67c23a'
  if (score >= 60) return '#e6a23c'
  return '#f56c6c'
})

const ringStyle = computed(() => {
  const score = result.value?.overallScore || 0
  return {
    background: `conic-gradient(${scoreColor.value} ${score * 3.6}deg, #eef0f4 0deg)`
  }
})

const dimensions = computed(() => result.value?.title?.dimensions || [])
const checklist = computed(() => result.value?.quality?.checklist || [])
const complianceHits = computed(() => result.value?.compliance?.hits || [])
const humanizeIssues = computed(() => result.value?.humanize?.issues || [])
const suggestions = computed(() => result.value?.suggestions || [])
const highlights = computed(() => result.value?.highlights || [])
const rewrites = computed(() => result.value?.title?.rewrites || [])
const safeCtas = computed(() => result.value?.compliance?.safeCtas || [])

const fetchCost = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {
    points.value = 0
  }
  try {
    const res = await estimatePointsByFeature(props.featureCode)
    cost.value = res?.cost || 0
    enabled.value = res?.enabled !== false
  } catch (e) {
    enabled.value = false
  }
}

const runReview = async () => {
  if (!props.title && !props.body) {
    ElMessage.warning('请先填写标题或正文')
    return
  }
  if (!enabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  loading.value = true
  error.value = ''
  rewriteResult.value = null
  try {
    result.value = await reviewXhs({
      title: props.title,
      body: props.body,
      tags: props.tags,
      scene: props.scene,
      keyword: props.keyword
    })
    // 将质检结论同步给父页面，命中红线时用于禁用发布
    emit('result', result.value)
    fetchCost()
  } catch (e) {
    error.value = e?.message || '质检失败，请重试'
    // 质检失败时保持拦截态，避免父页面误判为通过而放行发布
    emit('result', { blocked: true, failed: true, summary: error.value })
  } finally {
    loading.value = false
  }
}

const runRewrite = async () => {
  if (!props.title && !props.body) {
    ElMessage.warning('请先填写标题或正文')
    return
  }
  rewriting.value = true
  try {
    rewriteResult.value = await rewriteXhs({
      title: props.title,
      body: props.body,
      tags: props.tags,
      scene: props.scene,
      keyword: props.keyword,
      focus: 'all'
    })
    ElMessage.success('改写完成，可在下方预览后应用')
  } catch (e) {
    // 拦截器已提示
  } finally {
    rewriting.value = false
  }
}

const applyRewrite = () => {
  if (!rewriteResult.value) return
  emit('apply', {
    title: rewriteResult.value.title,
    body: rewriteResult.value.body,
    tags: rewriteResult.value.tags || []
  })
  ElMessage.success('已应用改写版本')
}

const applyTitle = (title) => {
  emit('apply', { title, body: props.body, tags: props.tags })
  ElMessage.success('已应用新标题')
}

const copyText = (text) => {
  if (!text) return
  navigator.clipboard
    .writeText(text)
    .then(() => ElMessage.success('已复制'))
    .catch(() => ElMessage.error('复制失败'))
}

onMounted(() => {
  fetchCost()
  if (props.auto && (props.title || props.body)) {
    runReview()
  }
})

defineExpose({ runReview })
</script>

<template>
  <div class="xhs-review-panel">
    <div class="review-head">
      <div>
        <div class="review-title">发布前质检</div>
        <div class="review-sub">规则红线 + AI 五维评分，修改后再发布</div>
      </div>
      <div v-if="showCost" class="review-cost">
        <span v-if="cost > 0">本次消耗 {{ cost }} 积分</span>
        <span v-else>免费</span>
        <span class="balance">余额 {{ points }}</span>
      </div>
    </div>

    <div v-if="loading" class="review-loading">
      <div class="spinner"></div>
      <span>正在检查标题、合规与 AI 痕迹…</span>
    </div>

    <el-alert
      v-else-if="error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
      class="review-alert"
    >
      <el-button size="small" @click="runReview">重新检测</el-button>
    </el-alert>

    <template v-else-if="result">
      <div class="score-row">
        <div class="score-ring" :style="ringStyle">
          <div class="score-inner">
            <span class="score-value">{{ result.overallScore }}</span>
            <span class="score-label">综合得分</span>
          </div>
        </div>
        <div class="score-main">
          <div class="score-status">
            <el-tag :type="status.type" effect="dark" size="small">{{ status.text }}</el-tag>
            <span v-if="result.blocked" class="blocked-hint">命中平台红线，不建议发布</span>
          </div>
          <p class="score-summary">{{ result.summary }}</p>
          <div v-if="highlights.length" class="highlight-list">
            <span v-for="h in highlights" :key="h" class="highlight-chip">✓ {{ h }}</span>
          </div>
        </div>
      </div>

      <el-alert
        v-if="complianceHits.length"
        :title="result.blocked ? '命中发布红线，必须修改' : '发现风险表述，建议修改'"
        :type="result.blocked ? 'error' : 'warning'"
        :closable="false"
        show-icon
        class="review-alert"
      >
        <div class="hit-list">
          <div v-for="(hit, i) in complianceHits" :key="i" class="hit-item">
            <el-tag type="danger" size="small" effect="plain">{{ hit.type }}</el-tag>
            <span class="hit-word">{{ hit.word }}</span>
            <span class="hit-tip">{{ hit.suggestion }}</span>
          </div>
        </div>
        <!-- 拦截卡提供重新质检入口，修改后可立即复检 -->
        <div v-if="result.blocked" class="blocked-actions">
          <el-button size="small" type="primary" @click="runReview">重新质检</el-button>
        </div>
      </el-alert>
      <el-alert
        v-else
        title="未命中平台红线"
        type="success"
        :closable="false"
        show-icon
        class="review-alert"
      />

      <div class="review-grid">
        <div class="review-card">
          <div class="card-title">标题五维诊断</div>
          <div class="title-length">
            标题 {{ result.title?.length || 0 }} 字
            <span v-if="(result.title?.length || 0) > 20" class="length-warn">超过 20 字</span>
          </div>
          <div v-for="dim in dimensions" :key="dim.name" class="dim-row">
            <div class="dim-head">
              <span>{{ dim.name }}</span>
              <span class="dim-score">{{ dim.score }}/{{ dim.max || 20 }}</span>
            </div>
            <div class="dim-bar">
              <span
                class="dim-fill"
                :style="{
                  width: ((dim.score || 0) / (dim.max || 20)) * 100 + '%',
                  background: (dim.score || 0) >= 16 ? '#67c23a' : (dim.score || 0) >= 10 ? '#e6a23c' : '#f56c6c'
                }"
              ></span>
            </div>
            <div class="dim-comment">{{ dim.comment }}</div>
          </div>
          <div v-if="result.title?.issues?.length" class="issue-list">
            <div v-for="(issue, i) in result.title.issues" :key="i" class="issue-item">• {{ issue }}</div>
          </div>
        </div>

        <div class="review-card">
          <div class="card-title">
            内容质量快检
            <span class="pass-count">{{ result.quality?.passed }}/{{ result.quality?.total }}</span>
          </div>
          <div class="quality-meta">
            <span>格式判定：{{ result.quality?.formatType }}</span>
            <span>CES 预估：{{ result.quality?.ces }}</span>
          </div>
          <div v-for="item in checklist" :key="item.name" class="check-row">
            <span class="check-icon" :class="item.passed ? 'ok' : 'fail'">{{ item.passed ? '✓' : '✕' }}</span>
            <div class="check-main">
              <div class="check-name">{{ item.name }}</div>
              <div v-if="!item.passed" class="check-tip">{{ item.tip }}</div>
            </div>
          </div>
        </div>
      </div>

      <div class="review-card">
        <div class="card-title">去 AI 痕迹</div>
        <div class="humanize-score">真人感评分：{{ result.humanize?.score }}/100</div>
        <div v-if="humanizeIssues.length" class="issue-list">
          <div v-for="(issue, i) in humanizeIssues" :key="i" class="issue-item">• {{ issue }}</div>
        </div>
        <div v-else class="issue-ok">未发现明显的 AI 写作痕迹</div>
      </div>

      <div class="review-card">
        <div class="card-title">标签检查</div>
        <div class="tag-row">
          <el-tag :type="result.tag?.passed ? 'success' : 'warning'" size="small">
            {{ result.tag?.count || 0 }} 个标签
          </el-tag>
          <span class="tag-advice">{{ result.tag?.advice }}</span>
        </div>
      </div>

      <div class="review-card">
        <div class="card-title">优化建议</div>
        <div v-if="suggestions.length" class="suggestion-list">
          <div v-for="(s, i) in suggestions" :key="i" class="suggestion-item">
            <span class="suggestion-index">{{ i + 1 }}</span>
            <span>{{ s }}</span>
          </div>
        </div>
        <div v-else class="issue-ok">暂无额外建议</div>
      </div>

      <div v-if="rewrites.length" class="review-card">
        <div class="card-title">标题改写方案</div>
        <div class="rewrite-list">
          <button v-for="(r, i) in rewrites" :key="i" class="rewrite-chip" @click="applyTitle(r)">
            {{ r }}
          </button>
        </div>
      </div>

      <div v-if="safeCtas.length" class="review-card">
        <div class="card-title">安全 CTA 模板</div>
        <div class="cta-list">
          <button v-for="cta in safeCtas" :key="cta" class="cta-chip" @click="copyText(cta)">
            {{ cta }}
          </button>
        </div>
      </div>

      <div class="review-actions">
        <el-button size="small" :loading="loading" @click="runReview">重新检测</el-button>
        <el-button size="small" type="primary" :loading="rewriting" @click="runRewrite">
          一键改写
        </el-button>
      </div>

      <div v-if="rewriteResult" class="rewrite-result">
        <div class="card-title">改写结果预览</div>
        <div class="rewrite-block">
          <span class="rewrite-label">标题</span>
          <div class="rewrite-title">{{ rewriteResult.title }}</div>
        </div>
        <div class="rewrite-block">
          <span class="rewrite-label">正文</span>
          <div class="rewrite-body">{{ rewriteResult.body }}</div>
        </div>
        <div v-if="rewriteResult.tags?.length" class="rewrite-block">
          <span class="rewrite-label">标签</span>
          <div class="rewrite-tags">
            <el-tag v-for="tag in rewriteResult.tags" :key="tag" size="small" effect="plain">
              #{{ tag }}
            </el-tag>
          </div>
        </div>
        <div v-if="rewriteResult.changes?.length" class="rewrite-changes">
          <div v-for="(c, i) in rewriteResult.changes" :key="i">• {{ c }}</div>
        </div>
        <el-button type="primary" size="small" @click="applyRewrite">应用改写版本</el-button>
      </div>
    </template>

    <div v-else class="review-empty">
      <p>填写标题和正文后，点击下方按钮开始质检。</p>
      <el-button type="primary" size="small" :disabled="!enabled" @click="runReview">
        开始质检
      </el-button>
    </div>
  </div>
</template>

<style scoped>
.xhs-review-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.review-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.review-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text, #1f2329);
}

.review-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #8a8f99);
}

.review-cost {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
  font-size: 12px;
  color: var(--ds-text-secondary, #5f6672);
}

.review-cost .balance {
  color: var(--ds-text-tertiary, #8a8f99);
}

.review-loading {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 28px 0;
  font-size: 13px;
  color: var(--ds-text-secondary, #5f6672);
  justify-content: center;
}

.spinner {
  width: 18px;
  height: 18px;
  border: 2px solid #e3e8f5;
  border-top-color: var(--ds-primary, #4d6bfe);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.review-alert {
  margin: 0;
}

.score-row {
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 16px;
  background: #fafbfe;
  border: 1px solid #eef1f8;
  border-radius: 14px;
}

.score-ring {
  width: 92px;
  height: 92px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.score-inner {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.score-value {
  font-size: 24px;
  font-weight: 700;
  color: #1f2329;
  line-height: 1;
}

.score-label {
  margin-top: 3px;
  font-size: 10px;
  color: #8a8f99;
}

.score-main {
  flex: 1;
  min-width: 0;
}

.score-status {
  display: flex;
  align-items: center;
  gap: 10px;
}

.blocked-hint {
  font-size: 12px;
  color: #f56c6c;
}

.score-summary {
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: #4b5563;
}

.highlight-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.highlight-chip {
  padding: 2px 8px;
  font-size: 11px;
  color: #3f8f4f;
  background: #eef8f0;
  border-radius: 999px;
}

.hit-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 6px;
}

.hit-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 12px;
}

.hit-word {
  font-weight: 600;
  color: #f56c6c;
}

.hit-tip {
  color: #6b7280;
}

.blocked-actions {
  margin-top: 10px;
  display: flex;
  justify-content: flex-end;
}

.review-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.review-card {
  padding: 16px;
  background: #fff;
  border: 1px solid #eef1f8;
  border-radius: 14px;
}

.card-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 700;
  color: #1f2329;
  margin-bottom: 10px;
}

.title-length {
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 8px;
}

.length-warn {
  margin-left: 6px;
  color: #f56c6c;
}

.dim-row {
  margin-bottom: 10px;
}

.dim-head {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #4b5563;
}

.dim-score {
  font-weight: 600;
  color: #1f2329;
}

.dim-bar {
  height: 6px;
  margin-top: 5px;
  background: #f2f3f5;
  border-radius: 999px;
  overflow: hidden;
}

.dim-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  transition: width 0.4s ease;
}

.dim-comment {
  margin-top: 3px;
  font-size: 11px;
  color: #9aa0aa;
}

.issue-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 8px;
}

.issue-item {
  font-size: 12px;
  line-height: 1.55;
  color: #b45309;
}

.issue-ok {
  font-size: 12px;
  color: #3f8f4f;
}

.pass-count {
  font-size: 12px;
  color: var(--ds-primary, #4d6bfe);
}

.quality-meta {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: #8a8f99;
  margin-bottom: 10px;
}

.check-row {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.check-icon {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  font-size: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.check-icon.ok {
  color: #3f8f4f;
  background: #eef8f0;
}

.check-icon.fail {
  color: #d9534f;
  background: #fdeeee;
}

.check-name {
  font-size: 12px;
  color: #3d4450;
}

.check-tip {
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.5;
  color: #9aa0aa;
}

.humanize-score {
  font-size: 12px;
  color: #4b5563;
  margin-bottom: 6px;
}

.tag-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.tag-advice {
  font-size: 12px;
  line-height: 1.6;
  color: #6b7280;
}

.suggestion-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.suggestion-item {
  display: flex;
  gap: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: #4b5563;
}

.suggestion-index {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: #eef2ff;
  color: var(--ds-primary, #4d6bfe);
  font-size: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 1px;
}

.rewrite-list,
.cta-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.rewrite-chip,
.cta-chip {
  padding: 6px 10px;
  font-size: 12px;
  color: #3d4450;
  background: #f7f8fb;
  border: 1px solid #e6e9f0;
  border-radius: 8px;
  cursor: pointer;
  text-align: left;
  transition: all 0.2s;
}

.rewrite-chip:hover,
.cta-chip:hover {
  border-color: var(--ds-primary, #4d6bfe);
  color: var(--ds-primary, #4d6bfe);
}

.review-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.rewrite-result {
  padding: 16px;
  background: #f8faff;
  border: 1px dashed #c9d4f8;
  border-radius: 14px;
}

.rewrite-block {
  margin-bottom: 10px;
}

.rewrite-label {
  font-size: 11px;
  color: #8a8f99;
}

.rewrite-title {
  margin-top: 3px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2329;
}

.rewrite-body {
  margin-top: 3px;
  font-size: 12px;
  line-height: 1.7;
  color: #4b5563;
  white-space: pre-wrap;
  max-height: 200px;
  overflow-y: auto;
}

.rewrite-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 4px;
}

.rewrite-changes {
  margin: 8px 0 12px;
  font-size: 12px;
  line-height: 1.6;
  color: #6b7280;
}

.review-empty {
  padding: 24px 0;
  text-align: center;
  font-size: 13px;
  color: #8a8f99;
}

.review-empty p {
  margin: 0 0 12px;
}

@media (max-width: 900px) {
  .review-grid {
    grid-template-columns: 1fr;
  }
}
</style>
