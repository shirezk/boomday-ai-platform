<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  getNotifications,
  getNotificationPreferences,
  markAllNotificationsRead,
  markNotificationRead,
  saveNotificationPreferences
} from '../api/notification'

const router = useRouter()

const list = ref([])
const total = ref(0)
const loading = ref(false)
const pageNum = ref(1)
const pageSize = ref(20)
const typeFilter = ref('')
const isReadFilter = ref('')

const typeLabel = (t) => {
  const map = {
    system: '系统',
    generate: '生成',
    publish: '发布',
    audit: '审核',
    budget: '预算',
    points: '积分',
    security: '安全',
    workspace: '工作空间'
  }
  return map[t] || t || '系统'
}

// 通知设置：按事件类型控制站内信/邮件
const PREFERENCE_EVENTS = [
  { type: 'task', label: '任务结果' },
  { type: 'generate', label: '生成状态' },
  { type: 'audit', label: '审核结果' },
  { type: 'refund', label: '退款到账' },
  { type: 'publish', label: '发布失败' },
  { type: 'subscription', label: '订阅到期' },
  { type: 'budget', label: '预算告警' },
  { type: 'points', label: '积分不足' }
]

const preferences = ref([])
const preferencesVisible = ref(false)
const preferencesLoading = ref(false)
const preferencesSaving = ref(false)

const preferenceLabel = (eventType) => {
  const found = PREFERENCE_EVENTS.find((item) => item.type === eventType)
  return found ? found.label : typeLabel(eventType)
}

const openPreferences = async () => {
  preferencesVisible.value = true
  preferencesLoading.value = true
  try {
    const data = (await getNotificationPreferences()) || []
    const byType = new Map(data.map((item) => [item.eventType, item]))
    const rows = PREFERENCE_EVENTS.map((item) => {
      const saved = byType.get(item.type)
      return {
        eventType: item.type,
        label: item.label,
        inAppEnabled: saved && saved.inAppEnabled === 0 ? 0 : 1,
        emailEnabled: saved && saved.emailEnabled === 0 ? 0 : 1
      }
    })
    // 后端存在其他事件类型时一并展示，避免保存时丢失已有配置
    data.forEach((item) => {
      if (!PREFERENCE_EVENTS.some((e) => e.type === item.eventType)) {
        rows.push({
          eventType: item.eventType,
          label: preferenceLabel(item.eventType),
          inAppEnabled: item.inAppEnabled === 0 ? 0 : 1,
          emailEnabled: item.emailEnabled === 0 ? 0 : 1
        })
      }
    })
    preferences.value = rows
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '加载通知设置失败')
    }
  } finally {
    preferencesLoading.value = false
  }
}

const handleSavePreferences = async () => {
  preferencesSaving.value = true
  try {
    const payload = preferences.value.map((item) => ({
      eventType: item.eventType,
      inAppEnabled: item.inAppEnabled ? 1 : 0,
      emailEnabled: item.emailEnabled ? 1 : 0
    }))
    await saveNotificationPreferences(payload)
    preferencesVisible.value = false
    ElMessage.success('通知设置已保存')
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '保存失败')
    }
  } finally {
    preferencesSaving.value = false
  }
}

// 通知已读状态变化后通知布局刷新未读角标
function notifyChanged() {
  window.dispatchEvent(new CustomEvent('notification:changed'))
}

const fetchList = async () => {
  loading.value = true
  try {
    const params = { pageNum: pageNum.value, pageSize: pageSize.value }
    if (typeFilter.value) params.type = typeFilter.value
    if (isReadFilter.value !== '') params.isRead = Number(isReadFilter.value)
    const data = await getNotifications(params)
    list.value = data.records || []
    total.value = data.total || 0
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '加载通知失败')
    }
  } finally {
    loading.value = false
  }
}

const handleMarkRead = async (row) => {
  if (row.isRead === 1) return
  try {
    await markNotificationRead(row.id)
    row.isRead = 1
    notifyChanged()
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '操作失败')
    }
  }
}

const handleMarkAllRead = async () => {
  try {
    await markAllNotificationsRead()
    list.value.forEach((n) => (n.isRead = 1))
    notifyChanged()
    ElMessage.success('已全部标记为已读')
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '操作失败')
    }
  }
}

const handleFilter = () => {
  pageNum.value = 1
  fetchList()
}

// 业务类型 -> 目标页面，与后端 notifyWithBiz 的 bizType 对齐
const BIZ_ROUTES = {
  task: (id) => (id ? `/history?taskId=${id}` : '/history'),
  workflow_run: (id) => (id ? `/workflows/agent/runs/${id}` : '/workflows/agent/runs'),
  order: (id) => (id ? `/membership/orders?orderId=${id}` : '/membership/orders'),
  membership: (id) => (id ? `/membership/orders?orderId=${id}` : '/membership/orders'),
  recharge: (id) => (id ? `/membership/orders?orderId=${id}` : '/credits/center'),
  audit_appeal: () => '/audit/appeals',
  account: () => '/profile',
  billing: () => '/billing',
  workspace: () => '/workspace/members',
  budget: () => '/billing',
  publish: () => '/publish',
  subscription: () => '/billing/subscription',
  points: () => '/credits/center'
}

function resolveTarget(row) {
  if (!row) return ''
  if (row.bizType && BIZ_ROUTES[row.bizType]) {
    return BIZ_ROUTES[row.bizType](row.bizId)
  }
  switch (row.type) {
    case 'generate':
    case 'publish':
      return row.bizId ? `/history?taskId=${row.bizId}` : '/history'
    case 'audit':
      return '/audit/appeals'
    case 'budget':
      return '/billing'
    case 'workspace':
      return '/workspace/members'
    case 'security':
      return '/profile'
    default:
      return ''
  }
}

const canJump = (row) => !!resolveTarget(row)

// 点击通知：先标记已读，再跳转到关联业务页面
const goNotification = (row) => {
  const target = resolveTarget(row)
  if (!target) return
  const jump = () => router.push(target)
  if (row.isRead === 1) {
    jump()
    return
  }
  handleMarkRead(row).finally(jump)
}

const formatTime = (t) => (t ? t.replace('T', ' ').slice(0, 19) : '')

onMounted(fetchList)
</script>

<template>
  <div class="notifications-page">
    <div class="page-header">
      <h2 class="page-title">消息中心</h2>
      <div class="filter-bar">
        <el-select v-model="typeFilter" placeholder="全部类型" clearable style="width: 140px" @change="handleFilter">
          <el-option label="系统" value="system" />
          <el-option label="生成" value="generate" />
          <el-option label="发布" value="publish" />
          <el-option label="退款" value="refund" />
          <el-option label="订阅" value="subscription" />
          <el-option label="积分" value="points" />
          <el-option label="审核" value="audit" />
          <el-option label="预算" value="budget" />
          <el-option label="安全" value="security" />
          <el-option label="工作空间" value="workspace" />
        </el-select>
        <el-select
          v-model="isReadFilter"
          placeholder="全部状态"
          clearable
          style="width: 140px"
          @change="handleFilter"
        >
          <el-option label="未读" value="0" />
          <el-option label="已读" value="1" />
        </el-select>
        <el-button type="primary" plain @click="openPreferences">通知设置</el-button>
        <el-button type="primary" plain @click="handleMarkAllRead">全部已读</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="list" class="notify-table" empty-text="暂无通知">
      <el-table-column label="类型" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="row.isRead === 1 ? 'info' : 'primary'">{{ typeLabel(row.type) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="标题" min-width="180">
        <template #default="{ row }">
          <span
            :class="{ 'is-unread': row.isRead !== 1, 'is-link': canJump(row) }"
            @click="canJump(row) && goNotification(row)"
            >{{ row.title }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="内容" min-width="320" show-overflow-tooltip prop="content" />
      <el-table-column label="时间" width="170">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button v-if="canJump(row)" link type="primary" @click="goNotification(row)">查看</el-button>
          <el-button v-if="row.isRead !== 1" link type="primary" @click="handleMarkRead(row)">标为已读</el-button>
          <span v-else-if="!canJump(row)" class="muted">已读</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-wrap">
      <el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="fetchList"
        @size-change="handleFilter"
      />
    </div>

    <el-dialog v-model="preferencesVisible" title="通知设置" width="min(560px, 94vw)">
      <div v-loading="preferencesLoading" class="pref-list">
        <div class="pref-head">
          <span>事件类型</span>
          <span>站内信</span>
          <span>邮件</span>
        </div>
        <div v-for="item in preferences" :key="item.eventType" class="pref-row">
          <span class="pref-label">{{ item.label }}</span>
          <el-switch v-model="item.inAppEnabled" :active-value="1" :inactive-value="0" />
          <el-switch v-model="item.emailEnabled" :active-value="1" :inactive-value="0" />
        </div>
        <p class="pref-tip">关闭后对应事件将不再接收站内信或邮件通知。</p>
      </div>
      <template #footer>
        <el-button @click="preferencesVisible = false">取消</el-button>
        <el-button type="primary" :loading="preferencesSaving" @click="handleSavePreferences">
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.notifications-page {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .notifications-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .notifications-page {
    padding: 20px 16px 48px;
  }
}
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 12px;
}
.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: #1a1814;
}
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
}
.is-unread {
  font-weight: 600;
  color: #1a1814;
}

.is-link {
  color: var(--ds-primary, #c8a063);
  cursor: pointer;
}

.is-link:hover {
  text-decoration: underline;
}
.muted {
  color: #909399;
  font-size: 12px;
}
.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
.pref-list {
  min-height: 80px;
}
.pref-head,
.pref-row {
  display: grid;
  grid-template-columns: 1fr 80px 80px;
  align-items: center;
  gap: 8px;
  padding: 10px 4px;
}
.pref-head {
  font-size: 12px;
  color: #909399;
  border-bottom: 1px solid #f0f0f0;
}
.pref-row {
  border-bottom: 1px solid #f7f7f7;
}
.pref-row:last-of-type {
  border-bottom: none;
}
.pref-label {
  font-size: 14px;
  color: #1a1814;
}
.pref-head span:not(:first-child),
.pref-row > .el-switch {
  justify-self: center;
}
.pref-tip {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
}
@media (max-width: 480px) {
  .pref-head,
  .pref-row {
    grid-template-columns: 1fr 62px 62px;
  }
}
</style>
