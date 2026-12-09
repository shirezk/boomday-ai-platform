<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { submitAppeal, getMyAppeals } from '../../api/audit'
import { formatDateTime } from '../../utils/datetime'

const route = useRoute()

const submitting = ref(false)
const form = reactive({
  auditRecordId: '',
  reason: ''
})

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10 })

function statusTagType(status) {
  if (status === 'approved') return 'success'
  if (status === 'rejected') return 'danger'
  return 'warning'
}
function statusLabel(status) {
  if (status === 'approved') return '已通过'
  if (status === 'rejected') return '已驳回'
  return '待处理'
}

async function onSubmit() {
  if (submitting.value) return
  if (!form.auditRecordId) {
    ElMessage.warning('请填写审核记录ID')
    return
  }
  if (!form.reason) {
    ElMessage.warning('请填写申诉理由')
    return
  }
  submitting.value = true
  try {
    await submitAppeal({ auditRecordId: Number(form.auditRecordId), reason: form.reason })
    ElMessage.success('申诉已提交')
    // 提交成功后重置记录 ID 与理由，避免重复提交同一条申诉
    form.auditRecordId = ''
    form.reason = ''
    try {
      sessionStorage.removeItem('audit_appeal_record_id')
    } catch (e) {}
    loadList()
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '提交失败')
    }
  } finally {
    submitting.value = false
  }
}

async function loadList() {
  loading.value = true
  try {
    const p = (await getMyAppeals(query)) || {}
    list.value = p.records || []
    total.value = p.total || 0
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handlePageChange(page) {
  query.current = page
  loadList()
}

onMounted(() => {
  // 支持从审核记录跳转带入记录 ID：优先 query，其次 sessionStorage
  let recordId = route.query.recordId || route.query.auditRecordId
  if (!recordId) {
    try {
      recordId = sessionStorage.getItem('audit_appeal_record_id')
    } catch (e) {
      recordId = null
    }
  }
  if (recordId) {
    form.auditRecordId = String(recordId)
  }
  loadList()
})
</script>

<template>
  <div class="appeals-page">
    <h2 class="page-title">我的申诉</h2>

    <el-card shadow="never" class="submit-card">
      <template #header>对违规判定发起申诉</template>
      <div class="form-row">
        <el-input v-model="form.auditRecordId" placeholder="审核记录ID" style="width: 200px" />
        <el-input
          v-model="form.reason"
          type="textarea"
          :rows="2"
          placeholder="申诉理由（最多1000字）"
          maxlength="1000"
          show-word-limit
          style="flex: 1"
        />
        <el-button type="primary" :loading="submitting" @click="onSubmit">提交申诉</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="list-card">
      <el-table v-loading="loading" :data="list" size="small" empty-text="暂无申诉记录">
        <el-table-column prop="id" label="申诉ID" width="90" />
        <el-table-column prop="auditRecordId" label="审核记录" width="110" />
        <el-table-column prop="reason" label="申诉理由" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="handleNote" label="处理备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="处理时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.handledAt, '-') }}</template>
        </el-table-column>
        <el-table-column label="提交时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="query.current"
          v-model:page-size="query.size"
          background
          layout="prev, pager, next"
          :total="total"
          @current-change="handlePageChange"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.appeals-page {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .appeals-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .appeals-page {
    padding: 20px 16px 48px;
  }
}
.page-title {
  margin: 0 0 16px;
  font-size: 20px;
  font-weight: 600;
}
.submit-card,
.list-card {
  margin-bottom: 16px;
}
.form-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
