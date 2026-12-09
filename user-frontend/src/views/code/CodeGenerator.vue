<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Loading } from '@element-plus/icons-vue'
import {
  generateCode,
  explainCode,
  optimizeCode,
  commentCode,
  generateTest,
  refactorCode,
  getPoints
} from '../../api/code'
import { estimatePointsByFeature } from '../../api/points'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { useFeaturePermission } from '../../composables/useFeaturePermission'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { downloadBlob, safeFileName } from '../../utils/download'

const { requireFeature } = useFeaturePermission()

// 编程语言选项
const languageOptions = [
  { label: 'Python', value: 'Python' },
  { label: 'Java', value: 'Java' },
  { label: 'JavaScript', value: 'JavaScript' },
  { label: 'Go', value: 'Go' },
  { label: 'Rust', value: 'Rust' },
  { label: 'C++', value: 'C++' },
  { label: 'SQL', value: 'SQL' },
  { label: 'Shell', value: 'Shell' }
]

// 表单
const form = reactive({
  description: '',
  language: 'Python',
  // 任务类型由历史/模板回填，不参与接口请求
  taskType: ''
})

// 任务历史/市场模板回填：prompt/text 等写入需求描述，taskType 保留供参考
useTemplatePrefill(form, {
  mapping: {
    prompt: 'description',
    userPrompt: 'description',
    imagePrompt: 'description',
    topic: 'description',
    hotTopic: 'description',
    brand: 'description',
    text: 'description',
    code: 'description',
    taskType: 'taskType',
    platform: '__ignore__'
  }
})

// 状态
const generating = ref(false)
const explaining = ref(false)
const optimizing = ref(false)
const commenting = ref(false)
const testing = ref(false)
const refactoring = ref(false)
const activeTab = ref('code')
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

// 结果
const code = ref('')
const explanation = ref('')
const suggestions = ref('')
const hasResult = ref(false)

/* ---------- 代码版本管理 ---------- */
const VERSION_LABELS = { generate: '生成', optimize: '优化', comment: '添加注释' }
const versions = ref([])
const activeVersionIndex = ref(-1)

const pushVersion = (action, codeText) => {
  if (!codeText) return
  versions.value.push({
    id: 'v-' + Date.now() + '-' + Math.random().toString(36).slice(2, 6),
    action,
    label: VERSION_LABELS[action] || action,
    code: codeText,
    time: new Date().toLocaleString()
  })
  activeVersionIndex.value = versions.value.length - 1
}

const handleViewVersion = (v, index) => {
  activeVersionIndex.value = index
  code.value = v.code
  activeTab.value = 'code'
}

const handleRevertPrev = () => {
  if (activeVersionIndex.value <= 0) {
    ElMessage.info('已经是首个版本，无法回退')
    return
  }
  activeVersionIndex.value -= 1
  code.value = versions.value[activeVersionIndex.value].code
  activeTab.value = 'code'
  ElMessage.success('已回退到上一版本')
}

/* ---------- 简单逐行 diff ---------- */
const diffVisible = ref(false)
const diffLines = computed(() => {
  const idx = activeVersionIndex.value
  if (idx <= 0) return []
  const prev = versions.value[idx - 1]?.code || ''
  const curr = versions.value[idx]?.code || ''
  const prevLines = prev.split('\n')
  const currLines = curr.split('\n')
  const max = Math.max(prevLines.length, currLines.length)
  const lines = []
  for (let i = 0; i < max; i++) {
    const a = prevLines[i]
    const b = currLines[i]
    if (a === b) {
      lines.push({ type: 'same', text: b ?? '' })
    } else {
      if (a !== undefined) lines.push({ type: 'remove', text: a })
      if (b !== undefined) lines.push({ type: 'add', text: b })
    }
  }
  return lines
})

const openDiff = () => {
  if (activeVersionIndex.value <= 0) {
    ElMessage.info('当前为首个版本，暂无可对比的上一版')
    return
  }
  diffVisible.value = true
}

// 测试用例结果
const testResult = ref(null)

// 重构结果
const refactorResult = ref(null)

// 当前展示的代码（复制时使用）
const currentCode = computed(() => code.value)

// 积分余额
const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('code_generate')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

// 代码生成
const handleGenerate = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!requireFeature('code_generate')) return
  if (!form.description.trim()) {
    ElMessage.warning('请输入代码需求描述')
    return
  }
  generating.value = true
  hasResult.value = true
  code.value = ''
  explanation.value = ''
  suggestions.value = ''
  activeTab.value = 'code'
  try {
    const data = await generateCode({
      description: form.description.trim(),
      language: form.language,
      operation: 'generate'
    })
    code.value = data.code || ''
    explanation.value = data.explanation || ''
    // 每次生成保存一个版本
    pushVersion('generate', code.value)
    saveHistory()
    ElMessage.success('代码生成成功')
    fetchPoints()
  } catch (e) {
    hasResult.value = false
  } finally {
    generating.value = false
  }
}

// 代码解释
const handleExplain = async () => {
  if (!requireFeature('code_generate')) return
  if (!code.value) {
    ElMessage.warning('暂无代码可解释')
    return
  }
  explaining.value = true
  activeTab.value = 'explain'
  try {
    const data = await explainCode({
      code: code.value,
      language: form.language,
      operation: 'explain'
    })
    explanation.value = data.explanation || ''
    ElMessage.success('代码解释完成')
    fetchPoints()
  } catch (e) {
    // 错误已在拦截器提示
  } finally {
    explaining.value = false
  }
}

// 代码优化
const handleOptimize = async () => {
  if (!code.value) {
    ElMessage.warning('暂无代码可优化')
    return
  }
  optimizing.value = true
  activeTab.value = 'optimize'
  try {
    const data = await optimizeCode({
      code: code.value,
      language: form.language,
      operation: 'optimize'
    })
    if (data.code) {
      code.value = data.code
      // 优化后的代码保存为新版本，保留原版本可回退
      pushVersion('optimize', data.code)
    }
    suggestions.value = data.suggestions || ''
    saveHistory()
    ElMessage.success('代码优化完成')
    fetchPoints()
  } catch (e) {
    // 错误已在拦截器提示
  } finally {
    optimizing.value = false
  }
}

// 添加注释
const handleComment = async () => {
  if (!requireFeature('code_generate')) return
  if (!code.value) {
    ElMessage.warning('暂无代码可添加注释')
    return
  }
  commenting.value = true
  activeTab.value = 'code'
  try {
    const data = await commentCode({
      code: code.value,
      language: form.language,
      operation: 'comment'
    })
    if (data.code) {
      code.value = data.code
      // 添加注释后的代码保存为新版本
      pushVersion('comment', data.code)
      saveHistory()
      ElMessage.success('已为代码添加注释')
    }
    fetchPoints()
  } catch (e) {
    // 错误已在拦截器提示
  } finally {
    commenting.value = false
  }
}

// 生成测试用例
const handleTest = async () => {
  if (!code.value) {
    ElMessage.warning('暂无代码可生成测试用例')
    return
  }
  testing.value = true
  activeTab.value = 'test'
  testResult.value = null
  try {
    const data = await generateTest({
      code: code.value,
      language: form.language
    })
    testResult.value = data
    ElMessage.success('测试用例生成完成')
    fetchPoints()
  } catch (e) {
    // 错误已在拦截器提示
  } finally {
    testing.value = false
  }
}

// 重构建议
const handleRefactor = async () => {
  if (!code.value) {
    ElMessage.warning('暂无代码可重构')
    return
  }
  refactoring.value = true
  activeTab.value = 'refactor'
  refactorResult.value = null
  try {
    const data = await refactorCode({
      code: code.value,
      language: form.language
    })
    refactorResult.value = data
    ElMessage.success('重构建议生成完成')
    fetchPoints()
  } catch (e) {
    // 错误已在拦截器提示
  } finally {
    refactoring.value = false
  }
}

// 复制代码
const handleCopy = () => {
  if (!currentCode.value) return
  navigator.clipboard
    .writeText(currentCode.value)
    .then(() => {
      ElMessage.success('代码已复制到剪贴板')
    })
    .catch(() => {
      ElMessage.error('复制失败')
    })
}

/* ---------- 下载与本地历史（最近 5 次结果） ---------- */
const HISTORY_KEY = 'code_generator_history'
const historyVisible = ref(false)
const historyList = ref([])

const readHistory = () => {
  try {
    const list = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
    return Array.isArray(list) ? list : []
  } catch (e) {
    return []
  }
}

const saveHistory = () => {
  if (!code.value) return
  const entry = {
    time: new Date().toLocaleString(),
    language: form.language,
    code: code.value,
    explanation: explanation.value,
    suggestions: suggestions.value
  }
  const list = [entry, ...readHistory()].slice(0, 5)
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(list))
  } catch (e) {
    /* localStorage 不可用时忽略 */
  }
  historyList.value = list
}

const openHistory = () => {
  historyList.value = readHistory()
  historyVisible.value = true
}

const restoreHistory = (item) => {
  code.value = item.code || ''
  explanation.value = item.explanation || ''
  suggestions.value = item.suggestions || ''
  if (item.language) form.language = item.language
  hasResult.value = !!code.value
  activeTab.value = 'code'
  historyVisible.value = false
  ElMessage.success('已恢复历史结果')
}

// 导出当前结果为 Markdown
const handleDownload = () => {
  if (!hasResult.value || !code.value) {
    ElMessage.warning('暂无可下载的结果')
    return
  }
  const fence = (form.language || 'text').toLowerCase().replace(/[^a-z0-9+#]/g, '')
  const parts = ['# AI 代码生成结果', `语言：${form.language}`]
  parts.push('## 代码\n```' + fence + '\n' + code.value + '\n```')
  if (explanation.value) parts.push('## 代码解释\n' + explanation.value)
  if (suggestions.value) parts.push('## 优化建议\n' + suggestions.value)
  const name = `${safeFileName('code-result')}-${Date.now()}.md`
  downloadBlob(new Blob([parts.join('\n\n')], { type: 'text/markdown;charset=utf-8' }), name)
  ElMessage.success('已下载 Markdown')
}

fetchPoints()
fetchFeatureCost()
</script>

<template>
  <div class="code-generator-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">AI 代码生成</h1>
        <p class="page-subtitle">输入自然语言需求，AI 为你生成高质量代码</p>
      </div>

      <div class="content-grid">
        <!-- 左侧：输入区 -->
        <el-card class="input-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span class="card-title">需求输入</span>
            </div>
          </template>

          <el-form label-position="top">
            <el-form-item label="编程语言">
              <el-select v-model="form.language" placeholder="选择编程语言" style="width: 100%">
                <el-option
                  v-for="opt in languageOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>
            </el-form-item>

            <el-form-item label="需求描述">
              <el-input
                v-model="form.description"
                type="textarea"
                :rows="10"
                placeholder="用自然语言描述你想要实现的代码功能，例如：实现一个快速排序算法"
                maxlength="2000"
                show-word-limit
              />
            </el-form-item>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="featureCost"
              :enabled="featureEnabled"
              feature-label="代码生成"
            />

            <el-button
              type="primary"
              class="generate-btn"
              :loading="generating"
              :disabled="!featureEnabled"
              @click="handleGenerate"
            >
              {{ generating ? '生成中...' : '生成代码' }}
            </el-button>
          </el-form>
        </el-card>

        <!-- 右侧：结果区 -->
        <el-card class="result-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span class="card-title">生成结果</span>
              <div v-if="hasResult" class="result-actions">
                <el-button text size="small" @click="handleCopy">复制</el-button>
                <el-button text size="small" @click="handleDownload">下载</el-button>
                <el-button text size="small" @click="openHistory">历史</el-button>
                <el-button text size="small" :loading="explaining" @click="handleExplain"
                  >解释</el-button
                >
                <el-button text size="small" :loading="optimizing" @click="handleOptimize"
                  >优化</el-button
                >
                <el-button text size="small" :loading="commenting" @click="handleComment"
                  >添加注释</el-button
                >
                <el-button text size="small" :loading="testing" @click="handleTest"
                  >生成测试</el-button
                >
                <el-button text size="small" :loading="refactoring" @click="handleRefactor"
                  >重构建议</el-button
                >
                <el-button text size="small" :disabled="activeVersionIndex <= 0" @click="handleRevertPrev"
                  >回退上一版</el-button
                >
                <el-button text size="small" :disabled="activeVersionIndex <= 0" @click="openDiff"
                  >对比上一版</el-button
                >
              </div>
              <el-button v-else text size="small" @click="openHistory">历史</el-button>
            </div>
          </template>

          <div v-if="!hasResult && !generating" class="empty-state">
            <p class="empty-title">尚未生成代码</p>
            <p class="empty-desc">填写左侧需求，点击生成即可在此查看结果</p>
          </div>

          <div v-if="generating" class="loading-state">
            <el-icon class="is-loading"><Loading /></el-icon>
            <span class="loading-text">AI 正在为你生成代码...</span>
          </div>

          <div v-if="hasResult && !generating" class="result-body">
            <el-tabs v-model="activeTab" class="result-tabs">
              <el-tab-pane label="代码" name="code">
                <div class="code-wrapper">
                  <pre class="code-block"><code>{{ code || '暂无代码' }}</code></pre>
                </div>
              </el-tab-pane>

              <el-tab-pane label="解释" name="explain">
                <div v-loading="explaining" class="explain-wrapper">
                  <div v-if="explanation" class="explain-content">{{ explanation }}</div>
                  <div v-else class="empty-inline">
                    <span>点击上方「解释」按钮生成逐行说明</span>
                  </div>
                </div>
              </el-tab-pane>

              <el-tab-pane label="优化建议" name="optimize">
                <div v-loading="optimizing" class="suggestion-wrapper">
                  <div v-if="suggestions" class="suggestion-content">{{ suggestions }}</div>
                  <div v-else class="empty-inline">
                    <span>点击上方「优化」按钮获取优化建议</span>
                  </div>
                </div>
              </el-tab-pane>

              <el-tab-pane label="测试用例" name="test">
                <div v-loading="testing" class="test-wrapper">
                  <div v-if="testResult">
                    <div class="test-info">
                      <span class="test-framework">测试框架：{{ testResult.testFramework }}</span>
                      <span class="test-coverage"
                        >覆盖率预估：{{ testResult.coverageEstimate }}</span
                      >
                    </div>
                    <div class="test-code">
                      <pre>{{ testResult.testCode }}</pre>
                    </div>
                    <div
                      v-if="testResult.testCases && testResult.testCases.length"
                      class="test-cases"
                    >
                      <div class="test-cases-title">测试用例列表</div>
                      <el-table :data="testResult.testCases" border size="small">
                        <el-table-column prop="id" label="编号" width="60" />
                        <el-table-column prop="name" label="名称" />
                        <el-table-column prop="type" label="类型">
                          <template #default="{ row }">
                            <el-tag
                              :type="
                                row.type === 'exception'
                                  ? 'danger'
                                  : row.type === 'edge'
                                    ? 'warning'
                                    : 'success'
                              "
                              size="small"
                            >
                              {{
                                row.type === 'normal'
                                  ? '正常'
                                  : row.type === 'edge'
                                    ? '边界'
                                    : row.type === 'corner'
                                      ? '角落'
                                      : '异常'
                              }}
                            </el-tag>
                          </template>
                        </el-table-column>
                        <el-table-column prop="input" label="输入" />
                        <el-table-column prop="expected" label="预期" />
                      </el-table>
                    </div>
                    <div v-if="testResult.executionNote" class="test-note">
                      {{ testResult.executionNote }}
                    </div>
                  </div>
                  <div v-else class="empty-inline">
                    <span>点击上方「生成测试」按钮生成单元测试用例</span>
                  </div>
                </div>
              </el-tab-pane>

              <el-tab-pane :label="`版本 (${versions.length})`" name="versions">
                <div class="version-wrapper">
                  <div v-if="!versions.length" class="empty-inline">
                    <span>暂无版本记录，生成/优化/注释后会自动保存版本</span>
                  </div>
                  <div v-else class="version-list">
                    <div
                      v-for="(v, idx) in versions"
                      :key="v.id"
                      class="version-item"
                      :class="{ active: idx === activeVersionIndex }"
                    >
                      <div class="version-meta">
                        <span class="version-index">v{{ idx + 1 }}</span>
                        <span class="version-label">{{ v.label }}</span>
                        <span class="version-time">{{ v.time }}</span>
                      </div>
                      <div class="version-actions">
                        <el-button link type="primary" size="small" @click="handleViewVersion(v, idx)"
                          >查看</el-button
                        >
                        <el-button
                          link
                          type="warning"
                          size="small"
                          :disabled="idx === 0"
                          @click="handleViewVersion(versions[idx - 1], idx - 1)"
                          >回退</el-button
                        >
                      </div>
                    </div>
                  </div>
                </div>
              </el-tab-pane>

              <el-tab-pane label="重构建议" name="refactor">
                <div v-loading="refactoring" class="refactor-wrapper">
                  <div v-if="refactorResult">
                    <div class="refactor-summary">
                      <span
                        class="refactor-level"
                        :class="'level-' + (refactorResult.refactorLevel || 'none')"
                      >
                        重构等级：{{
                          refactorResult.refactorLevel === 'none'
                            ? '无需重构'
                            : refactorResult.refactorLevel === 'simple'
                              ? '简单'
                              : refactorResult.refactorLevel === 'medium'
                                ? '中等'
                                : '重大'
                        }}
                      </span>
                    </div>
                    <div v-if="refactorResult.summary" class="refactor-summary-text">
                      {{ refactorResult.summary }}
                    </div>
                    <div v-if="refactorResult.refactoredCode" class="refactor-code">
                      <div class="refactor-code-title">重构后代码</div>
                      <pre>{{ refactorResult.refactoredCode }}</pre>
                    </div>
                    <div
                      v-if="refactorResult.suggestions && refactorResult.suggestions.length"
                      class="refactor-suggestions"
                    >
                      <div class="refactor-suggestions-title">重构建议</div>
                      <div
                        v-for="(s, i) in refactorResult.suggestions"
                        :key="i"
                        class="suggestion-item"
                      >
                        <div class="suggestion-header">
                          <span class="suggestion-title">{{ s.title }}</span>
                          <el-tag
                            :type="
                              s.priority === 'high'
                                ? 'danger'
                                : s.priority === 'medium'
                                  ? 'warning'
                                  : 'info'
                            "
                            size="small"
                          >
                            {{
                              s.priority === 'high' ? '高' : s.priority === 'medium' ? '中' : '低'
                            }}
                          </el-tag>
                        </div>
                        <p class="suggestion-desc">{{ s.description }}</p>
                        <div v-if="s.before || s.after" class="suggestion-compare">
                          <div v-if="s.before" class="compare-box">
                            <span class="compare-label">重构前</span>
                            <pre>{{ s.before }}</pre>
                          </div>
                          <div v-if="s.after" class="compare-box">
                            <span class="compare-label">重构后</span>
                            <pre>{{ s.after }}</pre>
                          </div>
                        </div>
                        <div v-if="s.benefit" class="suggestion-benefit">💡 {{ s.benefit }}</div>
                      </div>
                    </div>
                    <div
                      v-if="refactorResult.benefits && refactorResult.benefits.length"
                      class="refactor-benefits"
                    >
                      <div class="refactor-benefits-title">重构收益</div>
                      <ul>
                        <li v-for="(b, i) in refactorResult.benefits" :key="i">{{ b }}</li>
                      </ul>
                    </div>
                  </div>
                  <div v-else class="empty-inline">
                    <span>点击上方「重构建议」按钮获取代码重构建议</span>
                  </div>
                </div>
              </el-tab-pane>
            </el-tabs>
          </div>
        </el-card>
      </div>
    </div>

    <!-- 版本 diff 弹窗 -->
    <el-dialog v-model="diffVisible" title="版本对比（上一版 → 当前版）" width="min(760px, 94vw)" top="6vh">
      <div class="diff-body">
        <div v-if="!diffLines.length" class="empty-inline">暂无可对比的差异</div>
        <div v-else class="diff-lines">
          <div
            v-for="(line, i) in diffLines"
            :key="i"
            class="diff-line"
            :class="'diff-' + line.type"
          >
            <span class="diff-mark">{{
              line.type === 'add' ? '+' : line.type === 'remove' ? '-' : ' '
            }}</span>
            <span class="diff-text">{{ line.text }}</span>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="diffVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 本地历史结果 -->
    <el-dialog v-model="historyVisible" title="最近结果（最多 5 条）" width="min(640px, 94vw)">
      <div v-if="!historyList.length" class="empty-inline">暂无历史记录</div>
      <div v-else class="version-list">
        <div v-for="(item, i) in historyList" :key="i" class="version-item">
          <div class="version-meta">
            <span class="version-index">#{{ i + 1 }}</span>
            <span class="version-label">{{ item.language }}</span>
            <span class="version-time">{{ item.time }}</span>
          </div>
          <div class="version-actions">
            <el-button link type="primary" size="small" @click="restoreHistory(item)"
              >恢复</el-button
            >
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.code-generator-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1280px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0 0 12px;
}

.content-grid {
  display: grid;
  grid-template-columns: 420px 1fr;
  gap: 24px;
  align-items: stretch;
}

.input-card,
.result-card {
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  box-shadow: var(--ds-shadow);
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.card-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}

.result-actions {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

/* ---------- 版本列表 ---------- */
.version-wrapper {
  padding: 8px 0;
}

.version-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.version-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  background: var(--ds-bg-page);
}

.version-item.active {
  border-color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.06);
}

.version-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.version-index {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-primary);
}

.version-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.version-time {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.version-actions {
  display: flex;
  gap: 6px;
  flex-shrink: 0;
}

/* ---------- Diff ---------- */
.diff-body {
  max-height: 60vh;
  overflow: auto;
}

.diff-lines {
  font-family: 'Menlo', 'Consolas', 'Courier New', monospace;
  font-size: 12.5px;
  line-height: 1.6;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow: hidden;
}

.diff-line {
  display: flex;
  align-items: flex-start;
  white-space: pre-wrap;
  word-break: break-all;
}

.diff-mark {
  flex-shrink: 0;
  width: 22px;
  text-align: center;
  color: var(--ds-text-tertiary);
  user-select: none;
}

.diff-text {
  flex: 1;
  padding-right: 10px;
}

.diff-add {
  background: rgba(103, 194, 58, 0.12);
}

.diff-add .diff-mark {
  color: #529b2e;
}

.diff-remove {
  background: rgba(245, 108, 108, 0.12);
}

.diff-remove .diff-mark {
  color: #c45656;
}

.generate-btn {
  width: 100%;
  height: 44px;
  font-size: 15px;
  font-weight: 600;
  border-radius: 10px;
}

.empty-state {
  padding: 56px 24px;
  text-align: center;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0 0 6px;
}

.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.loading-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 56px 24px;
  color: var(--ds-primary);
}

.loading-state .is-loading {
  font-size: 28px;
}

.loading-text {
  font-size: 14px;
  color: var(--ds-text-secondary);
}

.result-body {
  min-height: 360px;
}

.code-wrapper {
  background: #1e1e2e;
  border-radius: 10px;
  overflow: auto;
  max-height: 560px;
}

.code-block {
  margin: 0;
  padding: 18px 20px;
  font-family: 'Menlo', 'Consolas', 'Courier New', monospace;
  font-size: 13px;
  line-height: 1.7;
  color: #e6e6e6;
  white-space: pre;
  word-break: normal;
  overflow-wrap: normal;
}

.explain-wrapper,
.suggestion-wrapper {
  min-height: 200px;
  padding: 16px 4px;
}

.explain-content,
.suggestion-content {
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 14px;
  line-height: 1.85;
  color: var(--ds-text);
  background: var(--ds-bg-page);
  border-radius: 10px;
  padding: 18px 20px;
}

.empty-inline {
  padding: 48px 16px;
  text-align: center;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}

.result-tabs :deep(.el-tabs__nav-wrap)::after {
  height: 1px;
}

@media (max-width: 900px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
}
</style>
