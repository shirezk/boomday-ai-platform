<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { submitFeedback } from '../api/generate'
import { track } from '../utils/track'

/**
 * 统一结果反馈：有用 / 无用 / 有错误（含错误归因）。
 * 反馈写入 task_feedback，不再覆盖任务错误信息。
 */
const props = defineProps({
  taskId: {
    type: [Number, String],
    default: null
  }
})

const rating = ref('')
const submitting = ref(false)
const errorVisible = ref(false)
const reason = ref('fact')
const detail = ref('')

const reasonOptions = [
  { value: 'fact', label: '事实错误' },
  { value: 'compliance', label: '不合规' },
  { value: 'format', label: '格式错误' },
  { value: 'duplicate', label: '重复内容' },
  { value: 'other', label: '其他' }
]

async function submit(value, extra = {}) {
  if (!props.taskId) {
    ElMessage.warning('缺少任务信息，无法提交反馈')
    return
  }
  if (submitting.value) return
  submitting.value = true
  try {
    await submitFeedback(Number(props.taskId), { rating: value, ...extra })
    rating.value = value
    const tips = {
      useful: '感谢您的认可！',
      useless: '已记录，我们会继续优化',
      error: '已记录问题，我们会尽快排查'
    }
    ElMessage.success(tips[value] || '反馈已提交')
    track('result_feedback', { taskId: Number(props.taskId), rating: value, reason: extra.reason || '' })
  } catch (e) {
    /* 错误提示由请求拦截器统一处理 */
  } finally {
    submitting.value = false
  }
}

function openErrorDialog() {
  if (!props.taskId) {
    ElMessage.warning('缺少任务信息，无法提交反馈')
    return
  }
  reason.value = 'fact'
  detail.value = ''
  errorVisible.value = true
}

async function confirmError() {
  await submit('error', { reason: reason.value, detail: detail.value.trim() })
  errorVisible.value = false
}
</script>

<template>
  <div class="result-feedback">
    <span class="feedback-label">这个结果对您有帮助吗？</span>
    <el-button
      size="small"
      :type="rating === 'useful' ? 'primary' : ''"
      :plain="rating !== 'useful'"
      :loading="submitting && rating === 'useful'"
      @click="submit('useful')"
      >有用</el-button
    >
    <el-button
      size="small"
      :type="rating === 'useless' ? 'warning' : ''"
      :plain="rating !== 'useless'"
      :loading="submitting && rating === 'useless'"
      @click="submit('useless')"
      >没用</el-button
    >
    <el-button
      size="small"
      :type="rating === 'error' ? 'danger' : ''"
      :plain="rating !== 'error'"
      @click="openErrorDialog"
      >有错误</el-button
    >
    <span v-if="rating" class="feedback-done">已反馈</span>

    <el-dialog v-model="errorVisible" title="反馈问题" width="440px" append-to-body>
      <el-form label-width="80px">
        <el-form-item label="问题类型">
          <el-select v-model="reason" style="width: 100%">
            <el-option
              v-for="item in reasonOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="补充说明">
          <el-input
            v-model="detail"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
            placeholder="可描述具体错误位置或期望结果，便于我们定位"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="errorVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="confirmError">提交反馈</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.result-feedback {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--ds-border, #ebe5d6);
}

.feedback-label {
  font-size: 13px;
  color: var(--ds-text-secondary, #6f6a5c);
}

.feedback-done {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
}
</style>
