<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listDataSources,
  createDataSource,
  updateDataSource,
  deleteDataSource,
  listReports,
  testConnection,
  getTables,
  getTableColumns
} from '../../api/data'

const loading = ref(false)
const list = ref([])

const fetchList = async () => {
  loading.value = true
  try {
    list.value = await listDataSources()
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

/* ========== 新增/编辑弹窗 ========== */
const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitLoading = ref(false)
const formRef = ref(null)
const form = reactive({
  id: null,
  name: '',
  dbType: 'mysql',
  host: '',
  port: 3306,
  databaseName: '',
  username: '',
  password: '',
  remark: ''
})

const rules = {
  name: [{ required: true, message: '请输入数据源名称', trigger: 'blur' }],
  dbType: [{ required: true, message: '请选择数据库类型', trigger: 'change' }],
  host: [{ required: true, message: '请输入主机地址', trigger: 'blur' }],
  port: [{ required: true, message: '请输入端口', trigger: 'blur' }],
  databaseName: [{ required: true, message: '请输入数据库名', trigger: 'blur' }],
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }]
}

const onDbTypeChange = (val) => {
  form.port = val === 'postgresql' ? 5432 : 3306
}

const openCreate = () => {
  dialogMode.value = 'create'
  Object.assign(form, {
    id: null,
    name: '',
    dbType: 'mysql',
    host: '',
    port: 3306,
    databaseName: '',
    username: '',
    password: '',
    remark: ''
  })
  dialogVisible.value = true
}

const openEdit = (row) => {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    name: row.name,
    dbType: row.dbType,
    host: row.host,
    port: row.port,
    databaseName: row.databaseName,
    username: row.username,
    password: '',
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

const handleSubmit = () => {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      const payload = { ...form }
      if (!payload.password) delete payload.password
      if (dialogMode.value === 'create') {
        await createDataSource(payload)
        ElMessage.success('数据源创建成功')
      } else {
        await updateDataSource(form.id, payload)
        ElMessage.success('数据源更新成功')
      }
      dialogVisible.value = false
      fetchList()
    } catch (e) {
    } finally {
      submitLoading.value = false
    }
  })
}

const handleDelete = async (row) => {
  // 删除前先统计引用该数据源的报表数量，有引用时阻止删除
  try {
    const res = await listReports({ current: 1, size: 200 })
    const reportRefs = (res?.records || []).filter((r) => r.dataSourceId === row.id)
    if (reportRefs.length > 0) {
      ElMessage.warning(`该数据源被 ${reportRefs.length} 个报表引用，请先删除相关报表后再删除`)
      return
    }
  } catch (e) {
    /* 查询失败时继续走删除确认，由后端再做一次引用校验兜底 */
  }
  ElMessageBox.confirm(`确定要删除数据源「${row.name}」吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(async () => {
      await deleteDataSource(row.id)
      ElMessage.success('删除成功')
      fetchList()
    })
    .catch(() => {})
}

/* ========== 表单内测试连接 ========== */
const formTestLoading = ref(false)
const handleFormTest = async () => {
  // 现有测试接口只接收已保存的数据源 ID，新建时无法在保存前探测
  if (!form.id) {
    ElMessage.warning('新建数据源暂不支持保存前测试，请先保存后在列表中测试')
    return
  }
  formTestLoading.value = true
  try {
    const ok = await testConnection(form.id)
    if (ok) ElMessage.success('连接成功')
    else ElMessage.error('连接失败，请检查配置')
  } catch (e) {
    /* request.js 已提示 */
  } finally {
    formTestLoading.value = false
  }
}

/* ========== 测试连接 ========== */
const testingId = ref(null)
const handleTest = async (row) => {
  testingId.value = row.id
  try {
    const ok = await testConnection(row.id)
    if (ok) {
      ElMessage.success('连接成功')
    } else {
      ElMessage.error('连接失败，请检查配置')
    }
    fetchList()
  } catch (e) {
  } finally {
    testingId.value = null
  }
}

/* ========== 查看表结构 ========== */
const schemaVisible = ref(false)
const schemaLoading = ref(false)
const tables = ref([])
const currentSource = ref(null)
const activeTable = ref('')
const columns = ref([])
const columnsLoading = ref(false)

const openSchema = async (row) => {
  currentSource.value = row
  schemaVisible.value = true
  schemaLoading.value = true
  tables.value = []
  columns.value = []
  activeTable.value = ''
  try {
    tables.value = await getTables(row.id)
  } catch (e) {
    tables.value = []
  } finally {
    schemaLoading.value = false
  }
}

const handleTableSelect = async (tableName) => {
  activeTable.value = tableName
  columnsLoading.value = true
  columns.value = []
  try {
    columns.value = await getTableColumns(currentSource.value.id, tableName)
  } catch (e) {
    columns.value = []
  } finally {
    columnsLoading.value = false
  }
}

/* ========== 格式化 ========== */
const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

const statusType = (s) => (s === 'success' ? 'success' : s === 'failed' ? 'danger' : 'info')
const statusText = (s) => (s === 'success' ? '成功' : s === 'failed' ? '失败' : '未测试')

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="ds-page">
    <div class="page-inner">
      <div class="page-header">
        <div>
          <h1 class="page-title">数据源管理</h1>
          <p class="page-subtitle">管理数据分析可连接的数据库，支持 MySQL / PostgreSQL</p>
        </div>
        <el-button type="primary" @click="openCreate">+ 新增数据源</el-button>
      </div>

      <div class="ds-card">
        <el-table
          v-loading="loading"
          :data="list"
          border
          stripe
          style="width: 100%"
          empty-text="暂无数据源"
        >
          <el-table-column label="名称" prop="name" min-width="140" show-overflow-tooltip />
          <el-table-column label="类型" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.dbType === 'postgresql' ? 'warning' : ''">{{
                row.dbType
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="主机" min-width="180" show-overflow-tooltip>
            <template #default="{ row }"
              >{{ row.host }}:{{ row.port }}/{{ row.databaseName }}</template
            >
          </el-table-column>
          <el-table-column label="用户" prop="username" width="120" show-overflow-tooltip />
          <el-table-column label="最近测试" width="170">
            <template #default="{ row }">
              <div class="test-cell">
                <el-tag size="small" :type="statusType(row.lastTestStatus)">{{
                  statusText(row.lastTestStatus)
                }}</el-tag>
                <span class="test-time">{{ formatTime(row.lastTestTime) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="备注" prop="remark" min-width="120" show-overflow-tooltip />
          <el-table-column label="操作" width="280" fixed="right">
            <template #default="{ row }">
              <el-button size="small" :loading="testingId === row.id" @click="handleTest(row)"
                >测试</el-button
              >
              <el-button size="small" @click="openSchema(row)">表结构</el-button>
              <el-button size="small" @click="openEdit(row)">编辑</el-button>
              <el-button size="small" type="danger" plain @click="handleDelete(row)"
                >删除</el-button
              >
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 新增/编辑弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增数据源' : '编辑数据源'"
      width="min(560px, 94vw)"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="数据源名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入名称" clearable />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="数据库类型" prop="dbType">
            <el-select v-model="form.dbType" style="width: 100%" @change="onDbTypeChange">
              <el-option label="MySQL" value="mysql" />
              <el-option label="PostgreSQL" value="postgresql" />
            </el-select>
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
        </div>
        <el-form-item label="主机地址" prop="host">
          <el-input v-model="form.host" placeholder="如 127.0.0.1" clearable />
        </el-form-item>
        <el-form-item label="数据库名" prop="databaseName">
          <el-input v-model="form.databaseName" placeholder="请输入数据库名" clearable />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="请输入用户名" clearable />
          </el-form-item>
          <el-form-item :label="dialogMode === 'edit' ? '密码（留空不修改）' : '密码'">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请输入密码"
              clearable
            />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="可选" />
        </el-form-item>
        <div class="form-test-tip">
          <template v-if="dialogMode === 'create'">
            新建数据源需先保存后才能测试连接（当前后端未提供保存前探测接口）
          </template>
          <template v-else>测试按钮验证的是已保存的配置，修改后请先保存再测试</template>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-tooltip
          :disabled="dialogMode === 'edit'"
          content="新建数据源暂不支持保存前测试，请保存后在列表中测试"
          placement="top"
        >
          <span>
            <el-button
              :disabled="dialogMode === 'create'"
              :loading="formTestLoading"
              @click="handleFormTest"
            >
              测试连接
            </el-button>
          </span>
        </el-tooltip>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 表结构弹窗 -->
    <el-dialog v-model="schemaVisible" title="数据源表结构" width="min(720px, 94vw)" class="resizable-dialog" top="6vh">
      <div v-loading="schemaLoading" class="schema-body">
        <div v-if="tables.length === 0 && !schemaLoading" class="schema-empty">
          <el-empty description="暂无表数据" />
        </div>
        <div v-else class="schema-layout">
          <div class="table-list">
            <div class="list-title">表列表 ({{ tables.length }})</div>
            <div class="table-items">
              <div
                v-for="t in tables"
                :key="t"
                class="table-item"
                :class="{ active: activeTable === t }"
                @click="handleTableSelect(t)"
              >
                <span class="table-icon">▤</span>
                <span class="table-name">{{ t }}</span>
              </div>
            </div>
          </div>
          <div class="column-area">
            <div v-if="!activeTable" class="column-placeholder">请选择左侧表查看字段详情</div>
            <div v-else v-loading="columnsLoading">
              <div class="column-title">「{{ activeTable }}」字段 ({{ columns.length }})</div>
              <el-table :data="columns" border size="small" style="width: 100%" max-height="420">
                <el-table-column label="字段名" prop="name" min-width="140" show-overflow-tooltip />
                <el-table-column label="类型" prop="type" width="140" show-overflow-tooltip />
                <el-table-column
                  label="注释"
                  prop="comment"
                  min-width="180"
                  show-overflow-tooltip
                />
              </el-table>
            </div>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.ds-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 1200px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 24px;
  animation: fadeInUp 0.5s ease both;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
}

.page-subtitle {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.ds-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 4px;
  box-shadow: var(--ds-shadow);
  animation: fadeInUp 0.5s ease 0.08s both;
}

.test-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.test-time {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.form-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.form-test-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.6;
  margin-top: -4px;
}

/* 表结构弹窗 */
.schema-body {
  min-height: 320px;
}

.schema-empty {
  padding: 40px 0;
}

.schema-layout {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 20px;
  min-height: 400px;
}

.list-title,
.column-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
}

.table-items {
  max-height: 460px;
  overflow-y: auto;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow: hidden;
}

.table-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  cursor: pointer;
  font-size: 13px;
  color: var(--ds-text-secondary);
  border-bottom: 1px solid var(--ds-border);
  transition: var(--ds-transition);
}

.table-item:last-child {
  border-bottom: none;
}

.table-item:hover {
  background: rgba(77, 107, 254, 0.04);
  color: var(--ds-primary);
}

.table-item.active {
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  font-weight: 600;
}

.table-icon {
  font-size: 14px;
  opacity: 0.7;
}

.column-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 400px;
  color: var(--ds-text-tertiary);
  font-size: 14px;
  border: 1px dashed var(--ds-border);
  border-radius: 10px;
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
</style>
