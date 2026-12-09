<script setup>
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Upload,
  Search,
  ChatLineRound,
  Setting,
  Files,
  CircleCheck,
  Loading,
  CircleClose,
  View,
  Refresh,
  Delete,
  UploadFilled
} from '@element-plus/icons-vue'
import {
  deleteDocument,
  getDocument,
  getDocumentStats,
  listDocuments,
  reindexDocument,
  searchTest,
  uploadDocument
} from '../../api/chatbot'
import { formatDateTime } from '../../utils/datetime'

const router = useRouter()
const route = useRoute()

/* ---------- 状态枚举 ---------- */
const STATUS_MAP = {
  1: { label: '待处理', type: 'info' },
  2: { label: '处理中', type: 'warning' },
  3: { label: '已索引', type: 'success' },
  4: { label: '失败', type: 'danger' }
}
const statusMeta = (s) => STATUS_MAP[s] || { label: '未知', type: 'info' }

const DOC_TYPE_MAP = {
  pdf: { label: 'PDF', color: '#f56c6c' },
  doc: { label: 'Word', color: '#409eff' },
  docx: { label: 'Word', color: '#409eff' },
  txt: { label: 'TXT', color: '#909399' },
  md: { label: 'MD', color: '#9254de' }
}
const typeMeta = (filename) => {
  if (!filename) return { label: '-', color: '#909399' }
  const ext = filename.split('.').pop().toLowerCase()
  return DOC_TYPE_MAP[ext] || { label: ext.toUpperCase(), color: '#909399' }
}

const formatSize = (bytes) => {
  if (!bytes && bytes !== 0) return '-'
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / 1024 / 1024).toFixed(2) + ' MB'
}

const formatTime = (t) => formatDateTime(t, '-')

/* ---------- 列表 / 筛选 ---------- */
const documents = ref([])
const listLoading = ref(false)
// 全部分页、筛选、搜索均走后端，保证统计与搜索结果覆盖全部文档
const listQuery = reactive({ page: 1, size: 10, status: '', title: '' })
const serverTotal = ref(0)

const searchTitle = ref('')
let searchTimer = null
// 输入防抖，避免每敲一个字都请求一次
watch(searchTitle, (val) => {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    listQuery.title = val.trim()
    listQuery.page = 1
    fetchDocuments()
  }, 300)
})

const fetchDocuments = async () => {
  listLoading.value = true
  try {
    const res = await listDocuments({
      page: listQuery.page,
      size: listQuery.size,
      status: listQuery.status || undefined,
      title: listQuery.title || undefined
    })
    documents.value = res?.records || []
    serverTotal.value = res?.total || 0
  } catch (e) {
    documents.value = []
    serverTotal.value = 0
  } finally {
    listLoading.value = false
  }
}

const onFilterChange = () => {
  listQuery.page = 1
  fetchDocuments()
}

// 分页变化由 v-model 同步，这里只需重新请求当前页
const onPageChange = () => {
  fetchDocuments()
}

/* ---------- 统计 ---------- */
// 状态统计由服务端按全量文档聚合，不受当前分页影响
const stats = ref({ total: 0, indexed: 0, indexing: 0, failed: 0 })

const fetchStats = async () => {
  try {
    const res = await getDocumentStats()
    stats.value = {
      total: res?.total || 0,
      indexed: res?.indexed || 0,
      indexing: res?.indexing || 0,
      failed: res?.failed || 0
    }
  } catch (e) {
    // 统计失败时保留上一次结果，不影响列表使用
  }
}

/* ---------- 上传 ---------- */
const uploadVisible = ref(false)
const uploadFile = ref(null)
const uploading = ref(false)

const openUpload = () => {
  uploadFile.value = null
  uploadVisible.value = true
}

const onUploadChange = (file) => {
  if (!file.raw) return
  if (file.size > 20 * 1024 * 1024) {
    ElMessage.error('文件大小不能超过 20MB')
    return
  }
  const ext = file.name.split('.').pop().toLowerCase()
  if (!['pdf', 'doc', 'docx', 'txt', 'md'].includes(ext)) {
    ElMessage.error('仅支持 PDF / Word / TXT 格式')
    return
  }
  uploadFile.value = file.raw
}

const submitUpload = async () => {
  if (!uploadFile.value) {
    ElMessage.info('请先选择文件')
    return
  }
  uploading.value = true
  try {
    const docId = await uploadDocument(uploadFile.value)
    ElMessage.success('已上传，正在后台索引')
    uploadVisible.value = false
    uploadFile.value = null
    await fetchDocuments()
    fetchStats()
    // 上传成功后统一进入轮询，直到已索引或失败
    if (docId) startPolling(docId)
  } catch (e) {
    /* request.js 已提示 */
  } finally {
    uploading.value = false
  }
}

/* ---------- 删除 ---------- */
const handleDelete = (row) => {
  ElMessageBox.confirm(`确定删除文档「${row.title || row.id}」吗？该操作不可恢复。`, '删除文档', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(async () => {
      try {
        await deleteDocument(row.id)
        ElMessage.success('已删除')
        await fetchDocuments()
        fetchStats()
      } catch (e) {}
    })
    .catch(() => {})
}

/* ---------- 重新索引 / 统一轮询 ---------- */
const reindexingIds = ref([])
let pollTimer = null
let pollCount = 0
const POLL_INTERVAL = 3000
const MAX_POLL_COUNT = 60 // 最长约 3 分钟，避免异常状态无限轮询

const stopPolling = () => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

const runPoll = async () => {
  if (!reindexingIds.value.length) {
    stopPolling()
    return
  }
  pollCount += 1
  // 按文档 ID 查询真实状态，避免用户切换分页导致轮询提前结束
  const details = await Promise.all(
    reindexingIds.value.map((id) => getDocument(id).catch(() => null))
  )
  reindexingIds.value = reindexingIds.value.filter((id, index) => {
    const doc = details[index]?.document
    return doc && doc.indexStatus !== 3 && doc.indexStatus !== 4
  })
  await fetchDocuments()
  fetchStats()
  if (!reindexingIds.value.length) {
    stopPolling()
  } else if (pollCount >= MAX_POLL_COUNT) {
    stopPolling()
    reindexingIds.value = []
    ElMessage.warning('索引处理时间较长，请稍后手动刷新查看状态')
  }
}

// 上传与重新索引共用同一个轮询器
const startPolling = (id) => {
  if (!id) return
  if (!reindexingIds.value.includes(id)) reindexingIds.value.push(id)
  if (pollTimer) return
  pollCount = 0
  pollTimer = setInterval(runPoll, POLL_INTERVAL)
}

const handleReindex = async (row) => {
  try {
    await reindexDocument(row.id)
    ElMessage.success('已开始重新索引')
    startPolling(row.id)
  } catch (e) {}
}

onUnmounted(() => {
  stopPolling()
  if (searchTimer) clearTimeout(searchTimer)
})

/* ---------- 详情弹窗 ---------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailData = ref(null)

const handleViewDetail = async (row) => {
  detailVisible.value = true
  detailLoading.value = true
  detailData.value = null
  try {
    const res = await getDocument(row.id)
    // 详情接口返回 { document, segments }，展开后供弹窗直接使用
    detailData.value = res?.document ? { ...res.document, segments: res.segments || [] } : res
  } catch (e) {
    detailData.value = null
  } finally {
    detailLoading.value = false
  }
}

/* ---------- 检索测试 ---------- */
const searchVisible = ref(false)
const searchForm = reactive({ question: '', topK: 5 })
const searchResults = ref([])
const searchLoading = ref(false)

const openSearch = () => {
  searchForm.question = ''
  searchForm.topK = 5
  searchResults.value = []
  searchVisible.value = true
}

const runSearch = async () => {
  if (!searchForm.question.trim()) {
    ElMessage.info('请输入测试问题')
    return
  }
  searchLoading.value = true
  try {
    const res = await searchTest({ question: searchForm.question.trim(), topK: searchForm.topK })
    searchResults.value = Array.isArray(res) ? res : res?.data || []
  } catch (e) {
    searchResults.value = []
  } finally {
    searchLoading.value = false
  }
}

const goChat = () => router.push('/chatbot/chat')
const goConfig = () => router.push('/chatbot/config')

onMounted(async () => {
  await fetchDocuments()
  fetchStats()
  // 全局搜索等入口携带 docId 时直接打开文档详情
  const docId = route.query.docId
  if (docId) handleViewDetail({ id: docId })
})
</script>

<template>
  <div class="kb-page">
    <div class="page-inner">
      <!-- 顶部标题与操作 -->
      <header class="kb-header">
        <div>
          <h2 class="page-title">知识库管理</h2>
          <p class="page-sub">上传和管理知识文档，支持 PDF / Word / TXT 格式</p>
        </div>
        <div class="header-tools">
          <el-button type="primary" @click="openUpload">
            <el-icon><Upload /></el-icon>
            <span>上传文档</span>
          </el-button>
          <el-button type="primary" plain @click="openSearch">
            <el-icon><Search /></el-icon>
            <span>检索测试</span>
          </el-button>
          <el-button plain @click="goChat">
            <el-icon><ChatLineRound /></el-icon>
            <span>对话中心</span>
          </el-button>
          <el-button plain @click="goConfig">
            <el-icon><Setting /></el-icon>
            <span>客服配置</span>
          </el-button>
        </div>
      </header>

      <!-- 统计卡片 -->
      <section class="stats-row">
        <div class="stat-card">
          <div class="stat-ic" style="--ic: #4d6bfe">
            <el-icon><Files /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">文档总数</div>
            <div class="stat-num">{{ stats.total }}</div>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-ic" style="--ic: #52c41a">
            <el-icon><CircleCheck /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">已索引</div>
            <div class="stat-num">{{ stats.indexed }}</div>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-ic" style="--ic: #e6a23c">
            <el-icon><Loading /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">索引中</div>
            <div class="stat-num">{{ stats.indexing }}</div>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-ic" style="--ic: #f56c6c">
            <el-icon><CircleClose /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">索引失败</div>
            <div class="stat-num">{{ stats.failed }}</div>
          </div>
        </div>
      </section>

      <!-- 搜索筛选栏 -->
      <section class="filter-bar">
        <el-input v-model="searchTitle" placeholder="按标题搜索" clearable class="search-input">
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-select
          v-model="listQuery.status"
          placeholder="按状态筛选"
          clearable
          @change="onFilterChange"
        >
          <el-option label="待处理" :value="1" />
          <el-option label="处理中" :value="2" />
          <el-option label="已索引" :value="3" />
          <el-option label="失败" :value="4" />
        </el-select>
        <el-button @click="fetchDocuments">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
      </section>

      <!-- 文档列表 -->
      <section class="table-card">
        <el-table
          v-loading="listLoading"
          :data="documents"
          stripe
          style="width: 100%"
          empty-text="暂无文档，请上传知识库文件"
        >
          <el-table-column label="标题" min-width="200">
            <template #default="{ row }">
              <div class="doc-title-cell">
                <span
                  class="doc-icon"
                  :style="{
                    background: typeMeta(row.title).color + '22',
                    color: typeMeta(row.title).color
                  }"
                >
                  {{ typeMeta(row.title).label.slice(0, 1) }}
                </span>
                <div class="doc-title-text">
                  <div class="doc-title" :title="row.title">{{ row.title }}</div>
                  <div v-if="row.fileUrl" class="doc-url">{{ row.fileUrl }}</div>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="90">
            <template #default="{ row }">
              <el-tag
                size="small"
                :style="{
                  background: typeMeta(row.title).color + '14',
                  color: typeMeta(row.title).color,
                  border: 'none'
                }"
              >
                {{ typeMeta(row.title).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="大小" width="100">
            <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
          </el-table-column>
          <el-table-column label="分段" width="80" align="center">
            <template #default="{ row }">
              <span class="seg-num">{{ row.segmentCount || 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column label="索引状态" width="120">
            <template #default="{ row }">
              <el-tag size="small" :type="statusMeta(row.indexStatus).type">
                <span v-if="reindexingIds.includes(row.id)" class="reload-spin">⟳</span>
                {{ statusMeta(row.indexStatus).label }}
              </el-tag>
              <div
                v-if="row.indexStatus === 4 && row.indexError"
                class="err-tip"
                :title="row.indexError"
              >
                {{ row.indexError }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="220" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="handleViewDetail(row)">
                <el-icon><View /></el-icon>详情
              </el-button>
              <el-button
                link
                type="warning"
                size="small"
                :disabled="reindexingIds.includes(row.id)"
                @click="handleReindex(row)"
              >
                <el-icon><Refresh /></el-icon>重新索引
              </el-button>
              <el-button link type="danger" size="small" @click="handleDelete(row)">
                <el-icon><Delete /></el-icon>删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager">
          <el-pagination
            v-model:current-page="listQuery.page"
            v-model:page-size="listQuery.size"
            :total="serverTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @current-change="onPageChange"
            @size-change="onFilterChange"
          />
        </div>
      </section>
    </div>

    <!-- 上传弹窗 -->
    <el-dialog v-model="uploadVisible" title="上传知识文档" width="min(460px, 94vw)">
      <el-upload
        drag
        :auto-upload="false"
        :limit="1"
        accept=".pdf,.doc,.docx,.txt,.md"
        :on-change="onUploadChange"
      >
        <el-icon class="upload-icon"><UploadFilled /></el-icon>
        <div class="upload-text">拖拽文件到此处，或<em>点击选择</em></div>
        <template #tip>
          <div class="upload-tip">支持 PDF / Word / TXT / MD，单文件 ≤ 20MB</div>
        </template>
      </el-upload>
      <template #footer>
        <el-button @click="uploadVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="submitUpload">确认上传</el-button>
      </template>
    </el-dialog>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="文档详情" width="min(640px, 94vw)" class="resizable-dialog">
      <div v-loading="detailLoading">
        <template v-if="detailData">
          <div class="detail-section">
            <div class="detail-row">
              <span class="dl">标题</span>
              <span class="dv">{{ detailData.title || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="dl">类型</span>
              <span class="dv">{{ typeMeta(detailData.title).label }}</span>
            </div>
            <div class="detail-row">
              <span class="dl">大小</span>
              <span class="dv">{{ formatSize(detailData.fileSize) }}</span>
            </div>
            <div class="detail-row">
              <span class="dl">分段数</span>
              <span class="dv">{{ detailData.segmentCount || 0 }} 段</span>
            </div>
            <div class="detail-row">
              <span class="dl">索引状态</span>
              <el-tag size="small" :type="statusMeta(detailData.indexStatus).type">
                {{ statusMeta(detailData.indexStatus).label }}
              </el-tag>
            </div>
            <div v-if="detailData.indexError" class="detail-row">
              <span class="dl">错误信息</span>
              <span class="dv err">{{ detailData.indexError }}</span>
            </div>
            <div class="detail-row">
              <span class="dl">创建时间</span>
              <span class="dv">{{ formatTime(detailData.createTime) }}</span>
            </div>
          </div>
          <div class="seg-section">
            <div class="seg-section-title">
              分段预览（前 {{ (detailData.segments || []).length }} 段）
            </div>
            <div v-if="!(detailData.segments && detailData.segments.length)" class="seg-empty">
              暂无分段数据
            </div>
            <div v-else class="seg-list">
              <div v-for="(seg, i) in detailData.segments" :key="seg.id || i" class="seg-item">
                <div class="seg-head">
                  <span class="seg-idx"
                    >#{{ seg.segmentIndex != null ? seg.segmentIndex + 1 : i + 1 }}</span
                  >
                  <span v-if="seg.tokenCount != null" class="seg-tokens"
                    >{{ seg.tokenCount }} tokens</span
                  >
                </div>
                <div class="seg-content">{{ seg.content }}</div>
              </div>
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 检索测试弹窗 -->
    <el-dialog v-model="searchVisible" title="检索测试" width="min(640px, 94vw)" class="resizable-dialog">
      <div class="search-form">
        <el-input
          v-model="searchForm.question"
          placeholder="输入测试问题"
          clearable
          @keydown.enter="runSearch"
        />
        <div class="topk-slider">
          <span class="slider-label">TopK：{{ searchForm.topK }}</span>
          <el-slider v-model="searchForm.topK" :min="1" :max="10" show-stops />
        </div>
        <el-button type="primary" :loading="searchLoading" @click="runSearch">
          <el-icon><Search /></el-icon>
          <span>检索</span>
        </el-button>
      </div>

      <div v-loading="searchLoading" class="search-result-area">
        <div v-if="!searchResults.length && !searchLoading" class="search-empty">
          <el-empty description="输入问题并点击检索，查看匹配片段" :image-size="80" />
        </div>
        <div v-else class="result-list">
          <div v-for="(r, i) in searchResults" :key="i" class="result-card">
            <div class="result-head">
              <span class="result-idx">#{{ i + 1 }}</span>
              <span class="result-doc">{{ r.docTitle }}</span>
              <span class="result-score-num">{{
                r.score != null ? (r.score * 100).toFixed(1) + '%' : '-'
              }}</span>
            </div>
            <div class="result-preview">{{ r.contentPreview }}</div>
            <div class="result-score-bar">
              <div class="bar-bg">
                <div
                  class="bar-fill"
                  :style="{ width: (r.score != null ? (r.score * 100).toFixed(0) : 0) + '%' }"
                ></div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <template #footer>
        <el-button @click="searchVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.kb-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1240px;
  margin: 0 auto;
}

.kb-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 20px;
  animation: fadeInUp 0.4s ease both;
}

.page-title {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
}

.page-sub {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.header-tools {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

/* ---------- 统计卡片 ---------- */
.stats-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 20px;
  animation: fadeInUp 0.4s ease 0.08s both;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 20px;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
  transition: var(--ds-transition);
}

.stat-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.stat-ic {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: color-mix(in srgb, var(--ic) 18%, transparent);
  font-size: 20px;
}

.stat-ic :deep(svg) {
  color: var(--ic);
}

.stat-body {
  display: flex;
  flex-direction: column;
}

.stat-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-bottom: 2px;
}

.stat-num {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
}

/* ---------- 筛选栏 ---------- */
.filter-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
  align-items: center;
  flex-wrap: wrap;
  animation: fadeInUp 0.4s ease 0.16s both;
}

.search-input {
  width: 280px;
}

/* ---------- 表格 ---------- */
.table-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 6px 16px 16px;
  box-shadow: 0 2px 12px rgba(15, 18, 34, 0.04);
  animation: fadeInUp 0.4s ease 0.24s both;
}

.doc-title-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.doc-icon {
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
}

.doc-title-text {
  min-width: 0;
  flex: 1;
}

.doc-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doc-url {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 240px;
}

.seg-num {
  font-weight: 600;
  color: var(--ds-text);
}

.err-tip {
  font-size: 11px;
  color: #f56c6c;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 120px;
}

.reload-spin {
  display: inline-block;
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

/* ---------- 上传弹窗 ---------- */
.upload-icon {
  font-size: 40px;
  color: var(--ds-primary);
  margin-bottom: 8px;
}

.upload-text {
  font-size: 14px;
  color: var(--ds-text-secondary);
}

.upload-text em {
  color: var(--ds-primary);
  font-style: normal;
  font-weight: 600;
}

.upload-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 6px;
  text-align: center;
}

/* ---------- 详情弹窗 ---------- */
.detail-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--ds-border);
  margin-bottom: 16px;
}

.detail-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.detail-row .dl {
  width: 80px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.detail-row .dv {
  flex: 1;
  font-size: 13px;
  color: var(--ds-text);
  font-weight: 500;
  word-break: break-all;
}

.detail-row .dv.err {
  color: #f56c6c;
}

.seg-section {
  margin-top: 4px;
}

.seg-section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 10px;
}

.seg-empty {
  padding: 20px;
  text-align: center;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}

.seg-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 320px;
  overflow-y: auto;
}

.seg-item {
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  padding: 10px 12px;
}

.seg-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.seg-idx {
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
}

.seg-tokens {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

.seg-content {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ---------- 检索测试弹窗 ---------- */
.search-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 16px;
}

.topk-slider {
  display: flex;
  align-items: center;
  gap: 12px;
}

.slider-label {
  flex-shrink: 0;
  width: 80px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  font-weight: 600;
}

.topk-slider :deep(.el-slider) {
  flex: 1;
}

.search-result-area {
  min-height: 200px;
}

.search-empty {
  padding: 30px 0;
  display: flex;
  justify-content: center;
}

.result-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.result-card {
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  padding: 12px 14px;
}

.result-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.result-idx {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  background: var(--ds-primary);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.result-doc {
  flex: 1;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.result-score-num {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-accent);
  background: rgba(18, 194, 194, 0.12);
  padding: 2px 8px;
  border-radius: 6px;
  flex-shrink: 0;
}

.result-preview {
  font-size: 12.5px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
  margin-bottom: 8px;
}

.result-score-bar .bar-bg {
  height: 6px;
  background: var(--ds-border);
  border-radius: 3px;
  overflow: hidden;
}

.result-score-bar .bar-fill {
  height: 100%;
  background: linear-gradient(90deg, var(--ds-primary), var(--ds-accent));
  border-radius: 3px;
  transition: width 0.6s cubic-bezier(0.22, 0.61, 0.36, 1);
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(12px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 960px) {
  .stats-row {
    grid-template-columns: repeat(2, 1fr);
  }
  .search-input {
    width: 100%;
  }
}
</style>
