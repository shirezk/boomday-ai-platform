<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { getTicketList, getTicketStats, handleTicket } from '../../api/support'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const stats = reactive({ pending: 0, processing: 0, resolved: 0, total: 0 })
const query = reactive({ current: 1, size: 10, status: '', keyword: '' })

const statusText = { pending: '待受理', processing: '处理中', resolved: '已解决' }
const statusTag = { pending: 'warning', processing: 'primary', resolved: 'success' }

const dialogVisible = ref(false)
const submitting = ref(false)
const currentTicket = ref(null)
const handleForm = reactive({ status: 'processing', reply: '' })

async function loadStats() {
  try {
    const res = await getTicketStats()
    if (res.data) Object.assign(stats, res.data)
  } catch (e) {
    // ignore
  }
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.status) params.status = query.status
    if (query.keyword) params.keyword = query.keyword
    const res = await getTicketList(params)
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
  query.status = ''
  query.keyword = ''
  query.current = 1
  loadData()
}

function openHandle(row) {
  currentTicket.value = row
  handleForm.status = row.status === 'pending' ? 'processing' : 'resolved'
  handleForm.reply = row.reply || ''
  dialogVisible.value = true
}

async function submitHandle() {
  if (handleForm.status === 'resolved' && !handleForm.reply.trim()) {
    ElMessage.warning('解决工单时请填写处理回复')
    return
  }
  submitting.value = true
  try {
    await handleTicket(currentTicket.value.id, { ...handleForm })
    ElMessage.success('工单已更新')
    dialogVisible.value = false
    loadData()
    loadStats()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadData()
  loadStats()
})
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Support Tickets</span>
        <h1 class="std-page-title">工单管理</h1>
        <p class="std-page-lede">受理用户帮助工单 — 回复并跟踪处理状态</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="loadData">刷新</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <section class="std-stats-grid">
        <div class="std-stat-card">
          <span class="std-stat-label">待受理</span>
          <span class="std-stat-value std-stat-accent">{{ stats.pending }}</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">处理中</span>
          <span class="std-stat-value">{{ stats.processing }}</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">已解决</span>
          <span class="std-stat-value">{{ stats.resolved }}</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">工单总数</span>
          <span class="std-stat-value">{{ stats.total }}</span>
        </div>
      </section>

      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-input
            v-model="query.keyword"
            placeholder="搜索标题 / 描述 / 联系方式"
            clearable
            style="width: 260px"
            @keyup.enter="onSearch"
          />
          <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px">
            <el-option label="待受理" value="pending" />
            <el-option label="处理中" value="processing" />
            <el-option label="已解决" value="resolved" />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="onReset">重置</el-button>
          <el-button type="primary" @click="onSearch">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">工单列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="list" empty-text="暂无工单">
          <el-table-column prop="id" label="ID" width="90" />
          <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
          <el-table-column prop="description" label="描述" min-width="240" show-overflow-tooltip />
          <el-table-column prop="contact" label="联系方式" min-width="160" show-overflow-tooltip />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTag[row.status] || 'info'">
                {{ statusText[row.status] || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="reply" label="处理回复" min-width="180" show-overflow-tooltip />
          <el-table-column prop="handlerName" label="处理人" width="110" />
          <el-table-column prop="createdAt" label="提交时间" width="170" />
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" link @click="openHandle(row)">
                {{ row.status === 'resolved' ? '查看/更新' : '受理' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="std-table-foot">
          <PaginationBar
            :total="total"
            :current="query.current"
            :size="query.size"
            @update:current="(p) => { query.current = p; loadData() }"
            @update:size="(s) => { query.size = s; query.current = 1; loadData() }"
          />
        </div>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="处理工单" width="520px">
      <el-form :model="handleForm" label-width="90px">
        <el-form-item label="状态">
          <el-radio-group v-model="handleForm.status">
            <el-radio value="processing">处理中</el-radio>
            <el-radio value="resolved">已解决</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="处理回复">
          <el-input
            v-model="handleForm.reply"
            type="textarea"
            :rows="4"
            placeholder="填写给用户的处理说明，解决时必填"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitHandle">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.std-stat-accent {
  color: var(--ds-danger);
}
</style>
