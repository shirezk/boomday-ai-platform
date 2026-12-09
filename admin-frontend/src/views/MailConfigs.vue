<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  pageMailConfigs,
  createMailConfig,
  updateMailConfig,
  deleteMailConfig,
  updateMailConfigStatus,
  testMailConfig
} from '../api/mailConfig'
import PaginationBar from '../components/PaginationBar.vue'

const providerOptions = ['163', 'gmail', 'custom']

const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  provider: ''
})

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  name: '',
  provider: '',
  host: '',
  port: null,
  username: '',
  password: '',
  fromAddress: '',
  ssl: false,
  enabled: true,
  remark: ''
})

const rules = computed(() => {
  const base = {
    name: [{ required: true, message: '请输入配置名称', trigger: 'blur' }],
    provider: [{ required: true, message: '请选择服务商', trigger: 'change' }],
    host: [{ required: true, message: '请输入 SMTP 主机', trigger: 'blur' }],
    port: [{ required: true, message: '请输入端口', trigger: 'blur' }],
    username: [{ required: true, message: '请输入发件账号', trigger: 'blur' }]
  }
  if (dialogMode.value === 'create') {
    base.password = [{ required: true, message: '请输入 SMTP 授权码', trigger: 'blur' }]
  }
  return base
})

const testDialogVisible = ref(false)
const testLoading = ref(false)
const testFormRef = ref()
const testForm = reactive({
  id: null,
  to: ''
})
const testRules = {
  to: [{ required: true, message: '请输入收件邮箱', trigger: 'blur' }]
}

function providerTagType(provider) {
  if (provider === '163') return 'warning'
  if (provider === 'gmail') return 'success'
  return 'info'
}

function enabledBool(enabled) {
  return Number(enabled) === 1
}

function sslText(ssl) {
  return Number(ssl) === 1 ? '是' : '否'
}

function sslType(ssl) {
  return Number(ssl) === 1 ? 'success' : 'info'
}

function onProviderChange(val) {
  if (val === '163') {
    form.host = 'smtp.163.com'
    form.port = 465
    form.ssl = true
  } else if (val === 'gmail') {
    form.host = 'smtp.gmail.com'
    form.port = 587
    form.ssl = false
  }
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.provider) params.provider = query.provider
    const res = await pageMailConfigs(params)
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
  query.provider = ''
  query.current = 1
  loadData()
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    name: '',
    provider: '',
    host: '',
    port: null,
    username: '',
    password: '',
    fromAddress: '',
    ssl: false,
    enabled: true,
    remark: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    name: row.name,
    provider: row.provider,
    host: row.host,
    port: row.port,
    username: row.username,
    password: '',
    fromAddress: row.fromAddress,
    ssl: enabledBool(row.ssl),
    enabled: enabledBool(row.enabled),
    remark: row.remark
  })
  dialogVisible.value = true
}

function submitForm() {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = {
        name: form.name,
        provider: form.provider,
        host: form.host,
        port: form.port,
        username: form.username,
        fromAddress: form.fromAddress,
        ssl: form.ssl ? 1 : 0,
        enabled: form.enabled ? 1 : 0,
        remark: form.remark
      }
      if (dialogMode.value === 'create') {
        payload.password = form.password
        await createMailConfig(payload)
        ElMessage.success('新增邮件配置成功')
      } else {
        if (form.password) payload.password = form.password
        await updateMailConfig(form.id, payload)
        ElMessage.success('更新邮件配置成功')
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
    await updateMailConfigStatus(row.id, newVal ? 1 : 0)
    ElMessage.success('状态已更新')
    loadData()
  } catch (e) {}
}

async function onDelete(row) {
  try {
    await deleteMailConfig(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

function openTest(row) {
  testForm.id = row.id
  testForm.to = ''
  testDialogVisible.value = true
}

function submitTest() {
  testFormRef.value.validate(async (valid) => {
    if (!valid) return
    testLoading.value = true
    try {
      await testMailConfig(testForm.id, { to: testForm.to })
      ElMessage.success('测试邮件发送成功')
      testDialogVisible.value = false
    } catch (e) {
      ElMessage.error(e?.message || '测试邮件发送失败')
    } finally {
      testLoading.value = false
    }
  })
}

onMounted(loadData)
</script>

<template>
  <div class="mailconfigs-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">MAIL CONFIG</span>
        <h1 class="std-page-title">邮件配置</h1>
        <p class="std-page-lede">管理 SMTP 邮件发送配置</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新增邮件配置</span>
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">服务商</span>
          <el-select
            v-model="query.provider"
            placeholder="全部"
            clearable
            style="width: 200px"
            @change="onSearch"
          >
            <el-option v-for="p in providerOptions" :key="p" :value="p" :label="p" />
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
            <h3 class="std-table-title">邮件配置列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="配置名称" width="160" />
          <el-table-column label="服务商" width="120" align="center">
            <template #default="{ row }">
              <span class="std-tag" :class="providerTagType(row.provider)">
                {{ row.provider }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="host" label="SMTP主机" width="180" show-overflow-tooltip />
          <el-table-column prop="port" label="端口" width="80" />
          <el-table-column prop="username" label="发件账号" width="180" show-overflow-tooltip />
          <el-table-column label="SSL" width="80" align="center">
            <template #default="{ row }">
              <span class="std-tag" :class="sslType(row.ssl)">
                {{ sslText(row.ssl) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="enabledBool(row.enabled)"
                @update:model-value="(val) => onStatusChange(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="220" fixed="right" align="center">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button link type="primary" @click="openTest(row)">测试</el-button>
                <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-popconfirm title="确定删除该邮件配置吗？" @confirm="onDelete(row)">
                  <template #reference>
                    <el-button link type="danger">删除</el-button>
                  </template>
                </el-popconfirm>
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
      :title="dialogMode === 'create' ? '新增邮件配置' : '编辑邮件配置'"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px" class="std-form">
        <el-form-item label="配置名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入配置名称" />
        </el-form-item>
        <el-form-item label="服务商" prop="provider">
          <el-select
            v-model="form.provider"
            placeholder="请选择服务商"
            style="width: 100%"
            @change="onProviderChange"
          >
            <el-option v-for="p in providerOptions" :key="p" :value="p" :label="p" />
          </el-select>
        </el-form-item>
        <el-form-item label="SMTP主机" prop="host">
          <el-input v-model="form.host" placeholder="请输入 SMTP 主机" />
        </el-form-item>
        <el-form-item label="端口" prop="port">
          <el-input-number
            v-model="form.port"
            :min="1"
            :max="65535"
            controls-position="right"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="发件账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入发件账号" />
        </el-form-item>
        <el-form-item label="SMTP授权码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="dialogMode === 'edit' ? '留空则不修改' : '请输入 SMTP 授权码'"
          />
        </el-form-item>
        <el-form-item label="发件人地址" prop="fromAddress">
          <el-input v-model="form.fromAddress" placeholder="可空" />
        </el-form-item>
        <el-form-item label="SSL" prop="ssl">
          <el-switch v-model="form.ssl" />
        </el-form-item>
        <el-form-item label="状态" prop="enabled">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="testDialogVisible"
      title="测试发送邮件"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form
        ref="testFormRef"
        :model="testForm"
        :rules="testRules"
        label-width="100px"
        class="std-form"
      >
        <el-form-item label="收件邮箱" prop="to">
          <el-input v-model="testForm.to" placeholder="请输入收件邮箱" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="testDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="testLoading" @click="submitTest">发送</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.mailconfigs-page {
  padding: 32px 8px 80px;
}
</style>
