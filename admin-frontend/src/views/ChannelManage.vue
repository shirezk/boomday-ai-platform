<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  pageChannels,
  createChannel,
  updateChannel,
  deleteChannel,
  toggleChannelStatus
} from '../api/channel'
import PaginationBar from '../components/PaginationBar.vue'

const platformOptions = ['小红书', '抖音', 'B站', '公众号', '微博', '知乎']

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  platform: ''
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  platform: '',
  channel: '',
  channelName: '',
  sortOrder: 0,
  enabled: true
})

const rules = {
  platform: [{ required: true, message: '请选择平台', trigger: 'change' }],
  channel: [
    { required: true, message: '请输入频道标识', trigger: 'blur' },
    {
      pattern: /^[a-zA-Z][a-zA-Z0-9_]*$/,
      message: '仅支持英文、数字和下划线，且以字母开头',
      trigger: 'blur'
    }
  ],
  channelName: [{ required: true, message: '请输入频道中文名', trigger: 'blur' }]
}

function enabledBool(enabled) {
  return Number(enabled) === 1
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.platform) params.platform = query.platform
    const res = await pageChannels(params)
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.platform = ''
  query.current = 1
  loadData()
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    platform: '',
    channel: '',
    channelName: '',
    sortOrder: 0,
    enabled: true
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    platform: row.platform,
    channel: row.channel,
    channelName: row.channelName,
    sortOrder: row.sortOrder ?? 0,
    enabled: enabledBool(row.enabled)
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = {
        platform: form.platform,
        channel: form.channel,
        channelName: form.channelName,
        sortOrder: form.sortOrder
      }
      if (dialogMode.value === 'create') {
        payload.enabled = form.enabled ? 1 : 0
        await createChannel(payload)
        ElMessage.success('新增频道成功')
      } else {
        payload.enabled = form.enabled ? 1 : 0
        await updateChannel(form.id, payload)
        ElMessage.success('更新频道成功')
      }
      dialogVisible.value = false
      loadData()
    } catch (e) {
    } finally {
      submitLoading.value = false
    }
  })
}

async function onStatusChange(row, newVal) {
  try {
    await toggleChannelStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {}
}

function onDelete(row) {
  ElMessageBox.confirm(`确定删除频道「${row.channelName || row.channel}」吗？`, '提示', {
    type: 'warning'
  })
    .then(async () => {
      try {
        await deleteChannel(row.id)
        ElMessage.success('删除成功')
        loadData()
      } catch (e) {}
    })
    .catch(() => {})
}

onMounted(loadData)
</script>

<template>
  <div class="channel-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">CHANNELS</span>
        <h1 class="std-page-title">渠道管理</h1>
        <p class="std-page-lede">管理各平台频道标识与中文名映射</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增频道</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">平台</span>
          <el-select
            v-model="query.platform"
            placeholder="全部"
            style="width: 160px"
            @change="onSearch"
          >
            <el-option label="全部" value="" />
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">频道列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="platform" label="平台" width="120" />
          <el-table-column prop="channel" label="频道标识" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="id-text">{{ row.channel }}</span>
            </template>
          </el-table-column>
          <el-table-column
            prop="channelName"
            label="频道中文名"
            min-width="160"
            show-overflow-tooltip
          />
          <el-table-column prop="sortOrder" label="排序" width="100" align="center" />
          <el-table-column label="启用状态" width="120" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="enabledBool(row.enabled)"
                @update:model-value="(val) => onStatusChange(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button link type="danger" @click="onDelete(row)">删除</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <div class="std-table-foot">
          <PaginationBar
            v-model:current="query.current"
            v-model:size="query.size"
            :total="total"
            :page-sizes="[10, 20, 50]"
            @change="loadData"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增频道' : '编辑频道'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" class="std-form">
        <el-form-item label="平台" prop="platform">
          <el-select v-model="form.platform" placeholder="请选择平台" style="width: 100%">
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
        </el-form-item>
        <el-form-item label="频道标识" prop="channel">
          <el-input v-model="form.channel" placeholder="如 xhs_explore，英文+下划线" />
        </el-form-item>
        <el-form-item label="频道中文名" prop="channelName">
          <el-input v-model="form.channelName" placeholder="如 探店" />
        </el-form-item>
        <el-form-item label="排序值" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :step="1" controls-position="right" />
        </el-form-item>
        <el-form-item v-if="dialogMode === 'edit'" label="启用状态" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.channel-page {
  padding: 32px 8px 80px;
}
</style>
