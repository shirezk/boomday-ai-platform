<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import PageState from '../../components/PageState.vue'
import { batchDeleteDrafts, deleteDraft, listDrafts } from '../../api/draft'

const router = useRouter()

const loading = ref(false)
// 加载失败时展示可重试错误态，而不是伪装成空列表
const loadError = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({ keyword: '', page: 1, size: 10 })

const selected = ref([])
const batchDeleting = ref(false)

async function fetchList() {
  loading.value = true
  loadError.value = false
  try {
    const params = { page: query.page, size: query.size }
    if (query.keyword && query.keyword.trim()) {
      params.keyword = query.keyword.trim()
    }
    const res = await listDrafts(params)
    list.value = (res && res.records) || []
    total.value = (res && res.total) || 0
  } catch (e) {
    list.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.page = 1
  fetchList()
}

function onReset() {
  query.keyword = ''
  query.page = 1
  fetchList()
}

function onPageChange({ page, size }) {
  query.page = page
  query.size = size
  fetchList()
}

function handleSelectionChange(rows) {
  selected.value = rows || []
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ').slice(0, 16)
}

function platformTagType(platform) {
  const map = {
    小红书: 'danger',
    抖音: '',
    B站: 'warning',
    公众号: 'success',
    微博: 'warning',
    知乎: 'info',
    AI图片生成: 'info',
    AI视频生成: 'info'
  }
  return map[platform] || 'info'
}

// 草稿由「内容生成 / 流式生成」写入，统一回到内容生成页并按 draftId 回填
function continueEdit(row) {
  router.push({ path: '/generate', query: { draftId: row.id } })
}

// 查看已发布内容：优先打开原帖，缺失时回到内容日历
function viewPublished(row) {
  if (row.postUrl) {
    window.open(row.postUrl, '_blank', 'noopener')
  } else {
    router.push('/content/calendar')
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定要删除草稿「${row.title || '未命名草稿'}」吗？此操作不可撤销。`,
      '删除确认',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteDraft(row.id)
    ElMessage.success('删除成功')
    if (list.value.length === 1 && query.page > 1) {
      query.page--
    }
    fetchList()
  } catch (e) {
    /* ignore */
  }
}

async function handleBatchDelete() {
  if (!selected.value.length) {
    ElMessage.warning('请先勾选要删除的草稿')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定要删除选中的 ${selected.value.length} 条草稿吗？此操作不可撤销。`,
      '批量删除确认',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  batchDeleting.value = true
  try {
    const ids = selected.value.map((r) => r.id)
    await batchDeleteDrafts(ids)
    ElMessage.success(`已删除 ${ids.length} 条草稿`)
    selected.value = []
    if (list.value.length === ids.length && query.page > 1) {
      query.page--
    }
    fetchList()
  } catch (e) {
    /* ignore */
  } finally {
    batchDeleting.value = false
  }
}

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="draft-list-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">草稿箱</h1>
        <p class="page-subtitle">保存未完成的内容创作，随时继续编辑</p>
      </div>

      <el-card shadow="never">
        <div class="toolbar">
          <div class="search-area">
            <el-input
              v-model="query.keyword"
              placeholder="搜索草稿标题"
              clearable
              style="width: 240px"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
            <el-button type="primary" @click="onSearch">搜索</el-button>
            <el-button @click="onReset">重置</el-button>
          </div>
          <div class="actions">
            <el-button
              type="danger"
              plain
              :disabled="!selected.length"
              :loading="batchDeleting"
              @click="handleBatchDelete"
            >
              批量删除<span v-if="selected.length">（{{ selected.length }}）</span>
            </el-button>
          </div>
        </div>

        <PageState
          :loading="loading"
          :error="loadError"
          :empty="!list.length"
          empty-text="暂无草稿，去内容生成页保存一个吧"
          @retry="fetchList"
        >
          <el-table
            :data="list"
            border
            stripe
            style="width: 100%"
            empty-text="暂无草稿，去内容生成页保存一个吧"
            @selection-change="handleSelectionChange"
          >
          <el-table-column type="selection" width="48" align="center" />
          <el-table-column label="标题" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.title">{{ row.title }}</span>
              <span v-else class="muted">未命名草稿</span>
            </template>
          </el-table-column>
          <el-table-column label="平台" width="130" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.platform" :type="platformTagType(row.platform)" size="small">{{
                row.platform
              }}</el-tag>
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
          <el-table-column label="发布状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.published" type="success" size="small">已发布</el-tag>
              <el-tag v-else type="info" size="small" effect="plain">未发布</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="最后编辑时间" width="170">
            <template #default="{ row }">{{ formatTime(row.lastEditedAt) }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.published"
                link
                type="success"
                size="small"
                @click="viewPublished(row)"
                >查看</el-button
              >
              <el-button link type="primary" size="small" @click="continueEdit(row)"
                >继续编辑</el-button
              >
              <el-button link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <PaginationBar
          v-model:page="query.page"
          v-model:size="query.size"
          :total="total"
          @change="onPageChange"
        />
        </PageState>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.draft-list-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .draft-list-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .draft-list-page {
    padding: 20px 16px 48px;
  }
}
.page-inner {
  max-width: 1240px;
  margin: 0 auto;
}
.page-header {
  margin-bottom: 20px;
}
.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin: 0 0 8px;
}
.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0;
}
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
.search-area {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.muted {
  color: var(--ds-text-tertiary, #9ca3af);
}
</style>
