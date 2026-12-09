<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Search,
  Picture,
  VideoCamera,
  Headset,
  Postcard,
  Download
} from '@element-plus/icons-vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { listAssets, deleteAsset } from '../../api/asset'
import { downloadZip } from '../../utils/download'
import { track } from '../../utils/track'

// 类型筛选：value 与后端 asset_type 一致
const typeOptions = [
  { label: '全部', value: '' },
  { label: '图片', value: 'image' },
  { label: '视频', value: 'video' },
  { label: '音频', value: 'audio' },
  { label: '封面', value: 'cover' }
]

const loading = ref(false)
const loadError = ref(false)
const list = ref([])
const total = ref(0)
const selectedIds = ref([])
const downloading = ref(false)
// 记录加载失败的图片，回退为类型占位，避免破图
const brokenIds = ref([])

const query = reactive({
  page: 1,
  size: 12,
  assetType: '',
  keyword: ''
})

const allSelected = computed(
  () => list.value.length > 0 && list.value.every((item) => selectedIds.value.includes(item.id))
)
const someSelected = computed(() => selectedIds.value.length > 0 && !allSelected.value)

async function fetchList() {
  loading.value = true
  loadError.value = false
  try {
    const params = { page: query.page, size: query.size }
    if (query.assetType) params.assetType = query.assetType
    if (query.keyword && query.keyword.trim()) params.keyword = query.keyword.trim()
    const res = await listAssets(params)
    list.value = (res && res.records) || []
    total.value = (res && res.total) || 0
    // 换页/筛选后清空选中，避免跨页残留
    selectedIds.value = []
  } catch (e) {
    loadError.value = true
    list.value = []
    total.value = 0
    selectedIds.value = []
  } finally {
    loading.value = false
  }
}

// 切换类型：重置到第一页重新查询
function onTypeChange(value) {
  query.assetType = value || ''
  query.page = 1
  fetchList()
}

function onSearch() {
  query.page = 1
  fetchList()
}

function onReset() {
  query.keyword = ''
  query.assetType = ''
  query.page = 1
  fetchList()
}

function onPageChange({ page, size }) {
  query.page = page
  query.size = size
  fetchList()
}

function isSelected(id) {
  return selectedIds.value.includes(id)
}

function toggleSelect(id) {
  if (isSelected(id)) {
    selectedIds.value = selectedIds.value.filter((item) => item !== id)
  } else {
    selectedIds.value = [...selectedIds.value, id]
  }
}

function toggleSelectAll(checked) {
  selectedIds.value = checked ? list.value.map((item) => item.id) : []
}

// 按类型返回占位图标与文案
function typeMeta(type) {
  switch (type) {
    case 'video':
      return { label: '视频', icon: VideoCamera }
    case 'audio':
      return { label: '音频', icon: Headset }
    case 'cover':
      return { label: '封面', icon: Postcard }
    default:
      return { label: '图片', icon: Picture }
  }
}

function previewUrl(row) {
  return row.thumbnailUrl || row.url || ''
}

function showImage(row) {
  const isImageLike = row.assetType === 'image' || row.assetType === 'cover'
  return isImageLike && previewUrl(row) && !brokenIds.value.includes(row.id)
}

function onImageError(id) {
  if (!brokenIds.value.includes(id)) {
    brokenIds.value = [...brokenIds.value, id]
  }
}

function formatSize(bytes) {
  const value = Number(bytes)
  if (!value || value <= 0) return '-'
  if (value < 1024) return value + ' B'
  if (value < 1024 * 1024) return (value / 1024).toFixed(1) + ' KB'
  if (value < 1024 * 1024 * 1024) return (value / 1024 / 1024).toFixed(1) + ' MB'
  return (value / 1024 / 1024 / 1024).toFixed(2) + ' GB'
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

function openAsset(row) {
  if (row.url) {
    window.open(row.url, '_blank', 'noopener')
  } else {
    ElMessage.warning('该资产暂无可访问链接')
  }
}

// 批量下载：服务端打包 ZIP，避免连续触发浏览器下载被拦截
async function handleBatchDownload() {
  if (!selectedIds.value.length) {
    ElMessage.warning('请先勾选要下载的资产')
    return
  }
  const urls = list.value
    .filter((item) => selectedIds.value.includes(item.id))
    .map((item) => item.url)
    .filter((url) => typeof url === 'string' && url.trim())
  if (!urls.length) {
    ElMessage.warning('选中的资产暂无可下载链接')
    return
  }
  downloading.value = true
  try {
    await downloadZip(urls, '资产打包.zip')
    ElMessage.success(`已打包 ${urls.length} 个文件`)
    track('asset_download', { count: urls.length })
  } catch (e) {
    /* 错误提示由请求拦截器统一处理 */
  } finally {
    downloading.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定要删除资产「${row.originalName || '未命名资产'}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    await deleteAsset(row.id)
    ElMessage.success('删除成功')
    selectedIds.value = selectedIds.value.filter((id) => id !== row.id)
    if (list.value.length === 1 && query.page > 1) {
      query.page--
    }
    fetchList()
  } catch (e) {
    /* 错误提示由请求拦截器统一处理 */
  }
}

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="asset-center-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">资产中心</h1>
        <p class="page-subtitle">集中管理生成任务产出的图片、视频、音频与封面</p>
      </div>

      <el-card shadow="never">
        <div class="toolbar">
          <el-radio-group :model-value="query.assetType" @change="onTypeChange">
            <el-radio-button v-for="opt in typeOptions" :key="opt.value" :value="opt.value">
              {{ opt.label }}
            </el-radio-button>
          </el-radio-group>

          <div class="search-area">
            <el-input
              v-model="query.keyword"
              placeholder="搜索资产名称或链接"
              clearable
              style="width: 240px"
              @keyup.enter="onSearch"
              @clear="onSearch"
            >
              <template #prefix>
                <el-icon><Search /></el-icon>
              </template>
            </el-input>
            <el-button type="primary" @click="onSearch">搜索</el-button>
            <el-button @click="onReset">重置</el-button>
          </div>
        </div>

        <div class="action-bar">
          <div class="select-area">
            <el-checkbox
              :model-value="allSelected"
              :indeterminate="someSelected"
              :disabled="!list.length"
              @change="toggleSelectAll"
            >
              全选本页
            </el-checkbox>
            <span v-if="selectedIds.length" class="muted">已选 {{ selectedIds.length }} 项</span>
          </div>
          <el-button
            type="primary"
            plain
            :disabled="!selectedIds.length"
            :loading="downloading"
            @click="handleBatchDownload"
          >
            <el-icon><Download /></el-icon>
            <span class="btn-text">批量下载</span>
          </el-button>
        </div>

        <div v-loading="loading" class="asset-area">
          <div v-if="loadError && !loading" class="state-box">
            <el-empty description="资产加载失败，请稍后重试">
              <el-button type="primary" @click="fetchList">重新加载</el-button>
            </el-empty>
          </div>

          <div v-else-if="!loading && !list.length" class="state-box">
            <el-empty description="暂无资产，生成任务完成后会自动归档到这里" />
          </div>

          <div v-else class="asset-grid">
            <div
              v-for="row in list"
              :key="row.id"
              class="asset-card"
              :class="{ 'is-selected': isSelected(row.id) }"
            >
              <div class="card-check">
                <el-checkbox :model-value="isSelected(row.id)" @change="toggleSelect(row.id)" />
              </div>

              <div class="asset-thumb" @click="openAsset(row)">
                <img
                  v-if="showImage(row)"
                  :src="previewUrl(row)"
                  :alt="row.originalName || '资产预览'"
                  loading="lazy"
                  @error="onImageError(row.id)"
                />
                <div v-else class="type-placeholder" :class="'type-' + (row.assetType || 'image')">
                  <el-icon :size="32">
                    <component :is="typeMeta(row.assetType).icon" />
                  </el-icon>
                  <span>{{ typeMeta(row.assetType).label }}</span>
                </div>
              </div>

              <div class="asset-body">
                <div class="asset-name" :title="row.originalName || '未命名资产'">
                  {{ row.originalName || '未命名资产' }}
                </div>
                <div class="asset-meta">
                  <span>{{ formatSize(row.sizeBytes) }}</span>
                  <span v-if="row.sourceTaskId">任务 #{{ row.sourceTaskId }}</span>
                </div>
                <div class="asset-time">{{ formatTime(row.createdAt) }}</div>
              </div>

              <div class="card-actions">
                <el-button link type="primary" size="small" @click="openAsset(row)">查看</el-button>
                <el-button link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
              </div>
            </div>
          </div>
        </div>

        <PaginationBar
          v-model:page="query.page"
          v-model:size="query.size"
          :total="total"
          :page-sizes="[12, 24, 48]"
          @change="onPageChange"
        />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.asset-center-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .asset-center-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .asset-center-page {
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
  margin-bottom: 12px;
}

.search-area {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.action-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding: 8px 0 16px;
  border-bottom: 1px solid var(--ds-border, #ebeef5);
  margin-bottom: 16px;
}

.select-area {
  display: flex;
  align-items: center;
  gap: 12px;
}

.btn-text {
  margin-left: 4px;
}

.asset-area {
  min-height: 200px;
}

.state-box {
  padding: 32px 0;
}

.asset-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
}

/* 窄屏固定单列 */
@media (max-width: 640px) {
  .asset-grid {
    grid-template-columns: 1fr;
  }
}

.asset-card {
  position: relative;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--ds-border, #ebeef5);
  border-radius: 10px;
  overflow: hidden;
  background: #fff;
  transition: box-shadow 0.2s, border-color 0.2s;
}

.asset-card:hover {
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.08);
}

.asset-card.is-selected {
  border-color: var(--el-color-primary, #409eff);
  box-shadow: 0 0 0 1px var(--el-color-primary, #409eff);
}

.card-check {
  position: absolute;
  top: 6px;
  left: 6px;
  z-index: 2;
  padding: 2px 6px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.85);
}

.asset-thumb {
  height: 150px;
  background: #f5f7fa;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.asset-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.type-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: #909399;
  font-size: 13px;
}

.type-video {
  background: #eef4ff;
  color: #5b8ff9;
}

.type-audio {
  background: #f0f9eb;
  color: #67c23a;
}

.type-cover {
  background: #fdf6ec;
  color: #e6a23c;
}

.asset-body {
  padding: 10px 12px 4px;
  flex: 1;
}

.asset-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text, #1f2937);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.asset-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 6px;
  font-size: 12px;
  color: var(--ds-text-secondary, #6b7280);
}

.asset-time {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}

.card-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 4px;
  padding: 4px 12px 10px;
}

.muted {
  color: var(--ds-text-tertiary, #9ca3af);
  font-size: 13px;
}
</style>
