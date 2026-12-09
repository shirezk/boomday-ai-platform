<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { pagePublishAudit, reviewPublishAudit } from '../../api/publish'

const AUDIT_STATUS_MAP = {
  pending: { label: '待审核', type: 'warning' },
  passed: { label: '审核通过', type: 'success' },
  rejected: { label: '审核拒绝', type: 'danger' }
}

const PUBLISH_STATUS_MAP = {
  pending: { label: '待发布', type: 'info' },
  publishing: { label: '发布中', type: 'warning' },
  completed: { label: '已完成', type: 'success' },
  partial_success: { label: '部分成功', type: 'warning' },
  failed: { label: '失败', type: 'danger' }
}

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  auditStatus: 'pending'
})

const load = async () => {
  loading.value = true
  try {
    const res = await pagePublishAudit({
      auditStatus: query.auditStatus,
      page: query.current,
      size: query.size
    })
    // request 拦截器返回 { code, message, data }，分页数据在 data 中
    const data = res.data || {}
    list.value = data.records || []
    total.value = data.total || 0
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const auditMeta = (status) => AUDIT_STATUS_MAP[status] || { label: status || '-', type: 'info' }
const publishMeta = (status) => PUBLISH_STATUS_MAP[status] || { label: status || '-', type: 'info' }

const formatTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 19) : '-')

const handleQuery = () => {
  query.current = 1
  load()
}

const handleReset = () => {
  query.auditStatus = 'pending'
  query.current = 1
  load()
}

const handlePageChange = (page) => {
  query.current = page
  load()
}

const handleSizeChange = (size) => {
  query.size = size
  query.current = 1
}

const handleReview = async (row, result) => {
  const actionText = result === 'passed' ? '通过' : '拒绝'
  try {
    let remark = ''
    if (result === 'rejected') {
      const { value } = await ElMessageBox.prompt('请填写拒绝原因，将通知发布者', '发布复核', {
        confirmButtonText: '拒绝',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：内容与平台规范不符',
        inputValidator: (v) => (v && v.trim() ? true : '拒绝原因不能为空')
      })
      remark = value
    } else {
      await ElMessageBox.confirm('确认通过该发布内容？', '发布复核', {
        confirmButtonText: '通过',
        cancelButtonText: '取消',
        type: 'success'
      })
    }
    await reviewPublishAudit(row.id, { result, remark })
    ElMessage.success(`已${actionText}`)
    await load()
  } catch (e) {
    // 取消或失败
  }
}

const previewVisible = ref(false)
const previewRow = ref(null)

function openPreview(row) {
  previewRow.value = row
  previewVisible.value = true
}

onMounted(load)
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">发布复核</span>
        <h1 class="std-page-title">发布审核</h1>
        <p class="std-page-lede">发布前内容复核 — 通过后进入发布流程，拒绝则退回用户修改</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="load">刷新列表</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-select v-model="query.auditStatus" placeholder="审核状态" style="width: 160px">
            <el-option label="待审核" value="pending" />
            <el-option label="审核通过" value="passed" />
            <el-option label="审核拒绝" value="rejected" />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="handleReset">重置</el-button>
          <el-button type="primary" @click="handleQuery">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">发布审核列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="list" empty-text="暂无待审核内容">
          <el-table-column prop="id" label="ID" min-width="120" align="center" class-name="id-text">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
          <el-table-column prop="body" label="正文预览" min-width="220" show-overflow-tooltip />
          <el-table-column label="平台" min-width="140">
            <template #default="{ row }">{{ (row.platforms || []).join('、') || '-' }}</template>
          </el-table-column>
          <el-table-column label="审核状态" width="110">
            <template #default="{ row }">
              <el-tag :type="auditMeta(row.auditStatus).type" size="small">
                {{ auditMeta(row.auditStatus).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="发布状态" width="110">
            <template #default="{ row }">
              <el-tag :type="publishMeta(row.status).type" size="small">
                {{ publishMeta(row.status).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="计划时间" width="170">
            <template #default="{ row }">{{ formatTime(row.scheduledAt) }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="210" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button text size="small" @click="openPreview(row)">预览</el-button>
                <el-button text size="small" type="success" @click="handleReview(row, 'passed')"
                  >通过</el-button
                >
                <el-button text size="small" type="danger" @click="handleReview(row, 'rejected')"
                  >拒绝</el-button
                >
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            :total="total"
            :current="query.current"
            :size="query.size"
            @update:current="handlePageChange"
            @update:size="handleSizeChange"
          />
        </div>
      </div>
    </div>

    <el-dialog v-model="previewVisible" title="发布内容预览" width="640px">
      <template v-if="previewRow">
        <h3 class="preview-title">{{ previewRow.title }}</h3>
        <p class="preview-meta">
          平台：{{ (previewRow.platforms || []).join('、') || '-' }} ·
          计划时间：{{ formatTime(previewRow.scheduledAt) }}
        </p>
        <div class="preview-body">{{ previewRow.body || '（无正文）' }}</div>
        <div v-if="(previewRow.mediaUrls || []).length" class="preview-media">
          <el-image
            v-for="(url, idx) in previewRow.mediaUrls"
            :key="idx"
            :src="url"
            fit="cover"
            class="preview-image"
            :preview-src-list="previewRow.mediaUrls"
            :initial-index="idx"
          />
        </div>
      </template>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button type="success" @click="previewVisible = false; handleReview(previewRow, 'passed')">通过</el-button>
        <el-button type="danger" @click="previewVisible = false; handleReview(previewRow, 'rejected')">拒绝</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.preview-title {
  margin: 0 0 8px;
  font-size: 18px;
}

.preview-meta {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.preview-body {
  white-space: pre-wrap;
  line-height: 1.7;
  padding: 12px;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  background: var(--ds-bg);
  max-height: 320px;
  overflow: auto;
}

.preview-media {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 12px;
}

.preview-image {
  width: 120px;
  height: 120px;
  border-radius: 4px;
}
</style>
