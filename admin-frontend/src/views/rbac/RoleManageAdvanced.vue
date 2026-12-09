<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getRoles, getRolePermissions, assignRolePermissions } from '../../api/role'
import { listAllPermissions } from '../../api/permission'

const loading = ref(false)
const roleList = ref([])
const allPermissions = ref([])
// 当前选中角色
const activeRoleId = ref(null)

// 权限勾选状态: { permissionId: checked }
const permissionCheckMap = ref({})

// 7 级角色顺序定义
const roleOrder = [
  'super_admin',
  'operation',
  'finance',
  'ai_trainer',
  'customer_service_lead',
  'auditor',
  'normal'
]
const roleBadge = {
  super_admin: { text: '超级管理员', type: 'danger' },
  operation: { text: '运营', type: 'primary' },
  finance: { text: '财务', type: 'success' },
  ai_trainer: { text: 'AI训练师', type: 'warning' },
  customer_service_lead: { text: '客服主管', type: 'primary' },
  auditor: { text: '审计员', type: 'info' },
  normal: { text: '普通用户', type: 'info' }
}

// 按模块分组权限
const moduleLabels = {
  dashboard: '仪表盘',
  users: '用户管理',
  admins: '管理员管理',
  roles: '角色管理',
  apiKeys: 'API Key',
  prompts: '提示词配置',
  llmModels: 'LLM 模型',
  mailConfigs: '邮件配置',
  cases: '案例库',
  tasks: '任务审计',
  monitor: '系统监控',
  audit: '内容审核',
  finance: '财务中心',
  alerts: '监控告警',
  logs: '操作日志',
  safety: '内容安全',
  config: '平台配置',
  market: '营销市场'
}

const groupedPermissions = computed(() => {
  const groups = {}
  for (const p of allPermissions.value) {
    // 解析 code: admin:{module}:{action}
    const parts = (p.code || '').split(':')
    const moduleKey = parts.length >= 2 ? parts[1] : 'other'
    if (!groups[moduleKey]) {
      groups[moduleKey] = {
        moduleKey,
        moduleLabel: moduleLabels[moduleKey] || moduleKey,
        permissions: []
      }
    }
    groups[moduleKey].permissions.push(p)
  }
  // 转为数组并排序
  return Object.values(groups).sort((a, b) => a.moduleLabel.localeCompare(b.moduleLabel))
})

// 排序后的角色列表
const sortedRoles = computed(() => {
  return [...roleList.value]
    .filter((r) => {
      const name = (r && r.name ? r.name : '').toLowerCase()
      const code = (r && r.code ? r.code : '').toLowerCase()
      return !name.includes('测试') && !name.includes('test') && !code.includes('test')
    })
    .sort((a, b) => {
      const ia = roleOrder.indexOf(a.code)
      const ib = roleOrder.indexOf(b.code)
      return (ia === -1 ? 99 : ia) - (ib === -1 ? 99 : ib)
    })
})

async function fetchRoles() {
  loading.value = true
  try {
    const res = await getRoles()
    if (res.data) {
      roleList.value = res.data
      // 默认选中第一个非测试角色
      if (!activeRoleId.value) {
        const firstValid = sortedRoles.value[0]
        if (firstValid) {
          await selectRole(firstValid.id)
        }
      }
    }
  } catch (e) {
    console.error('获取角色列表失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchPermissions() {
  try {
    const res = await listAllPermissions()
    if (res.data) {
      // 仅显示管理后台权限
      allPermissions.value = res.data.filter((p) => p.platform === '管理后台')
    }
  } catch (e) {
    console.error('获取权限列表失败', e)
  }
}

async function selectRole(roleId) {
  activeRoleId.value = roleId
  permissionCheckMap.value = {}
  try {
    const res = await getRolePermissions(roleId)
    if (res.data) {
      const checked = {}
      for (const pid of res.data) {
        checked[pid] = true
      }
      permissionCheckMap.value = checked
    }
  } catch (e) {
    console.error('获取角色权限失败', e)
  }
}

function isModuleAllChecked(moduleKey) {
  const group = groupedPermissions.value.find((g) => g.moduleKey === moduleKey)
  if (!group) return false
  return group.permissions.every((p) => permissionCheckMap.value[p.id])
}

function isModuleIndeterminate(moduleKey) {
  const group = groupedPermissions.value.find((g) => g.moduleKey === moduleKey)
  if (!group) return false
  const checkedCount = group.permissions.filter((p) => permissionCheckMap.value[p.id]).length
  return checkedCount > 0 && checkedCount < group.permissions.length
}

function handleModuleCheck(moduleKey, checked) {
  const group = groupedPermissions.value.find((g) => g.moduleKey === moduleKey)
  if (!group) return
  for (const p of group.permissions) {
    permissionCheckMap.value[p.id] = checked
  }
}

function handlePermissionCheck(pid, checked) {
  permissionCheckMap.value[pid] = checked
}

function getCheckedCount() {
  return Object.keys(permissionCheckMap.value).filter((k) => permissionCheckMap.value[k]).length
}

async function handleSave() {
  if (!activeRoleId.value) {
    ElMessage.warning('请先选择角色')
    return
  }
  const permissionIds = Object.keys(permissionCheckMap.value)
    .filter((k) => permissionCheckMap.value[k])
    .map((k) => parseInt(k, 10))
  try {
    await ElMessageBox.confirm(`确认为该角色分配 ${permissionIds.length} 个权限?`, '权限分配确认', {
      type: 'warning'
    })
    await assignRolePermissions(activeRoleId.value, permissionIds)
    ElMessage.success('权限分配成功')
  } catch (e) {
    if (e !== 'cancel') console.error(e)
  }
}

async function handleSelectAll() {
  for (const p of allPermissions.value) {
    permissionCheckMap.value[p.id] = true
  }
}

function handleClearAll() {
  permissionCheckMap.value = {}
}

const activeRoleName = computed(() => {
  const r = roleList.value.find((r) => r.id === activeRoleId.value)
  return r ? r.name : ''
})
const activeRoleCode = computed(() => {
  const r = roleList.value.find((r) => r.id === activeRoleId.value)
  return r ? r.code : ''
})

onMounted(async () => {
  await fetchPermissions()
  await fetchRoles()
})
</script>

<template>
  <div v-loading="loading" class="role-matrix std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Role Management</span>
        <h1 class="std-page-title">角色管理</h1>
        <p class="std-page-lede">角色权限矩阵 — 选择角色并配置对应的功能权限点</p>
      </div>
      <div class="std-page-head-right">
        <span class="std-meta-item"
          >共 <b>{{ sortedRoles.length }}</b> 个角色</span
        >
      </div>
    </header>

    <div class="std-page-body">
      <div class="matrix-layout">
        <!-- Left: Role list -->
        <aside class="role-panel">
          <div class="panel-eyebrow-wrap">
            <span class="panel-eyebrow">SECTION 01</span>
            <span class="panel-eyebrow-line"></span>
          </div>
          <h2 class="panel-title">角色名录</h2>
          <p class="panel-subtitle">SELECT A ROLE TO CONFIGURE</p>

          <div class="role-list">
            <article
              v-for="(role, idx) in sortedRoles"
              :key="role.id"
              class="role-card"
              :class="{ active: activeRoleId === role.id }"
              @click="selectRole(role.id)"
            >
              <span class="role-bar"></span>
              <div class="role-card-body">
                <div class="role-card-top">
                  <span class="role-index">{{ String(idx + 1).padStart(2, '0') }}</span>
                  <span
                    v-if="roleBadge[role.code]"
                    class="role-badge"
                    :class="'badge-' + (roleBadge[role.code].type || 'info')"
                    >{{ roleBadge[role.code].text }}</span
                  >
                </div>
                <h3 class="role-name">{{ role.name }}</h3>
                <div class="role-code">{{ role.code }}</div>
                <p class="role-desc">{{ role.description || '暂无描述' }}</p>
              </div>
            </article>
          </div>
        </aside>

        <!-- Right: Permission matrix -->
        <section class="perm-panel">
          <!-- Toolbar -->
          <div class="perm-toolbar">
            <div class="toolbar-left">
              <div class="panel-eyebrow-wrap">
                <span class="panel-eyebrow">SECTION 02</span>
                <span class="panel-eyebrow-line"></span>
              </div>
              <h2 class="toolbar-title">
                {{ activeRoleName || '请选择角色' }}
              </h2>
              <div v-if="activeRoleCode" class="toolbar-meta">
                <span class="meta-pill">{{ activeRoleCode }}</span>
                <span class="meta-dot"></span>
                <span class="meta-count">已选 {{ getCheckedCount() }} 项</span>
              </div>
            </div>
            <div class="toolbar-actions">
              <el-button size="small" @click="handleSelectAll">全选</el-button>
              <el-button size="small" @click="handleClearAll">清空</el-button>
              <el-button size="small" type="primary" @click="handleSave">保存分配</el-button>
            </div>
          </div>

          <!-- Empty state -->
          <div v-if="!activeRoleId" class="empty-state">
            <div class="empty-mark">—</div>
            <h3 class="empty-title">尚未选择角色</h3>
            <p class="empty-desc">请从左侧角色名录中选择一项，以查看并分配对应权限</p>
          </div>

          <!-- Permission groups -->
          <transition name="perm-fade" mode="out-in">
            <div v-if="activeRoleId" :key="activeRoleId" class="perm-grid">
              <article
                v-for="(group, idx) in groupedPermissions"
                :key="group.moduleKey"
                class="perm-group"
              >
                <header class="perm-group-header">
                  <div class="group-title-wrap">
                    <span class="group-number">{{ String(idx + 1).padStart(2, '0') }}</span>
                    <h3 class="group-title">{{ group.moduleLabel }}</h3>
                    <span class="group-count">{{ group.permissions.length }}</span>
                  </div>
                  <el-checkbox
                    :model-value="isModuleAllChecked(group.moduleKey)"
                    :indeterminate="isModuleIndeterminate(group.moduleKey)"
                    class="group-select-all"
                    @change="(val) => handleModuleCheck(group.moduleKey, val)"
                  >
                    <span class="select-all-label">全选</span>
                  </el-checkbox>
                </header>
                <div class="perm-group-body">
                  <div
                    v-for="p in group.permissions"
                    :key="p.id"
                    class="perm-item"
                    :class="{ checked: !!permissionCheckMap[p.id] }"
                  >
                    <el-checkbox
                      :model-value="!!permissionCheckMap[p.id]"
                      @change="(val) => handlePermissionCheck(p.id, val)"
                    >
                      <span class="perm-name">{{ p.name }}</span>
                      <span class="perm-code">{{ p.code }}</span>
                    </el-checkbox>
                  </div>
                </div>
              </article>
            </div>
          </transition>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.std-meta-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.std-meta-item b {
  color: var(--ds-text);
  font-weight: 600;
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  font-family: var(--ds-font-display);
}

/* ============ Matrix Layout ============ */
.matrix-layout {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 24px;
  align-items: flex-start;
}

/* ============ Panel Eyebrow ============ */
.panel-eyebrow-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.panel-eyebrow {
  font-family: var(--ds-font-body);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.2em;
  text-transform: none;
  color: var(--ds-primary);
}

.panel-eyebrow-line {
  flex: 1;
  height: 1px;
  background: var(--ds-border-light);
  max-width: 60px;
}

.panel-title {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px 0;
  letter-spacing: -0.01em;
}

.panel-subtitle {
  font-family: var(--ds-font-body);
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.15em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  margin: 0 0 18px 0;
  font-style: normal;
}

/* ============ Role Panel (Left) ============ */
.role-panel {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 24px 20px;
  position: sticky;
  top: 16px;
  box-shadow: var(--ds-shadow-card);
}

.role-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-height: calc(100vh - 280px);
  overflow-y: auto;
  padding-right: 4px;
  margin-right: -4px;
}

.role-card {
  position: relative;
  display: flex;
  align-items: stretch;
  padding: 14px 16px 14px 20px;
  border-radius: var(--ds-radius-sm);
  cursor: pointer;
  border: 1px solid transparent;
  background: transparent;
  transition: all 0.2s ease;
  overflow: hidden;
  border-bottom: 1px solid var(--ds-border-light);
}

.role-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  width: 3px;
  height: 0;
  background: var(--ds-primary);
  transition: height 0.2s ease;
}

.role-card:hover {
  background: rgba(212, 168, 87, 0.04);
}

.role-card:hover::before {
  height: 100%;
}

.role-card.active {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-left: none;
}

.role-card.active::before {
  height: 100%;
  background: var(--ds-primary);
}

.role-bar {
  display: none;
}

.role-card-body {
  flex: 1;
  min-width: 0;
}

.role-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.role-index {
  font-family: var(--ds-font-display);
  font-style: normal;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.02em;
}

.role-card.active .role-index {
  color: var(--ds-primary);
}

/* Border-only badge */
.role-badge {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 10px;
  font-family: var(--ds-font-body);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.08em;
  border-radius: 4px;
  border: 1px solid var(--ds-border);
  background: transparent;
  color: var(--ds-text-secondary);
  line-height: 1;
  white-space: nowrap;
  text-transform: none;
}

.role-badge.badge-danger {
  border-color: var(--ds-danger);
  color: var(--ds-danger);
}

.role-badge.badge-primary {
  border-color: rgba(212, 168, 87, 0.4);
  color: var(--ds-primary-dark);
}

.role-badge.badge-success {
  border-color: rgba(45, 122, 79, 0.4);
  color: var(--ds-success);
}

.role-badge.badge-warning {
  border-color: rgba(212, 168, 87, 0.4);
  color: var(--ds-primary-dark);
}

.role-badge.badge-info {
  border-color: var(--ds-border);
  color: var(--ds-text-tertiary);
}

.role-name {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0 0 4px 0;
  letter-spacing: -0.01em;
  line-height: 1.3;
}

.role-card.active .role-name {
  color: var(--ds-primary-dark);
}

.role-code {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 500;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.02em;
  margin-bottom: 6px;
}

.role-desc {
  font-family: var(--ds-font-body);
  font-size: 12px;
  color: var(--ds-text-secondary);
  line-height: 1.5;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ============ Permission Panel (Right) ============ */
.perm-panel {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 22px 24px;
  box-shadow: var(--ds-shadow-card);
  min-height: 400px;
}

.perm-toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding-bottom: 22px;
  margin-bottom: 24px;
  border-bottom: 1px solid var(--ds-border-light);
  position: relative;
}

.perm-toolbar::after {
  content: '';
  position: absolute;
  bottom: -1px;
  left: 0;
  width: 48px;
  height: 2px;
  background: var(--ds-primary);
  border-radius: 1px;
}

.toolbar-left {
  flex: 1;
  min-width: 0;
}

.toolbar-title {
  font-family: var(--ds-font-display);
  font-size: 26px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0 0 8px 0;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.toolbar-meta {
  display: flex;
  align-items: center;
  gap: 12px;
}

.meta-pill {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 9px;
  font-family: var(--ds-font-mono);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.08em;
  border-radius: 4px;
  background: var(--ds-bg-page);
  color: var(--ds-text-secondary);
  border: 1px solid var(--ds-border-light);
}

.meta-dot {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--ds-primary);
  opacity: 0.7;
}

.meta-count {
  font-family: var(--ds-font-body);
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-text-secondary);
  letter-spacing: 0.02em;
}

.toolbar-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

/* ============ Empty State ============ */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 80px 24px;
  text-align: center;
}

.empty-mark {
  font-family: var(--ds-font-display);
  font-size: 64px;
  font-weight: 300;
  font-style: normal;
  color: rgba(212, 168, 87, 0.3);
  line-height: 1;
  margin-bottom: 20px;
  letter-spacing: -0.04em;
}

.empty-title {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0 0 10px 0;
  letter-spacing: -0.01em;
}

.empty-desc {
  font-family: var(--ds-font-body);
  font-size: 13px;
  color: var(--ds-text-tertiary);
  line-height: 1.6;
  max-width: 360px;
  margin: 0;
}

/* ============ Permission Grid ============ */
.perm-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
}

.perm-group {
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  padding: 16px 16px 14px;
  transition: all 0.28s cubic-bezier(0.4, 0, 0.2, 1);
}

.perm-group:hover {
  border-color: var(--ds-border);
  box-shadow: var(--ds-shadow);
  transform: translateY(-1px);
}

.perm-group-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--ds-border-light);
}

.group-title-wrap {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.group-number {
  font-family: var(--ds-font-display);
  font-style: normal;
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-primary);
  letter-spacing: 0.02em;
}

.group-title {
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0;
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.group-count {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 500;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.04em;
}

.group-select-all {
  height: auto !important;
  flex-shrink: 0;
}

.select-all-label {
  font-family: var(--ds-font-body);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.perm-group-body {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: 6px;
}

.perm-item {
  position: relative;
  padding: 8px 10px 8px 14px;
  border-radius: var(--ds-radius-sm);
  border: 1px solid transparent;
  transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
  cursor: pointer;
}

.perm-item::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 50%;
  transform: translateY(-50%);
  width: 2px;
  height: 0;
  background: var(--ds-primary);
  border-radius: 1px;
  transition: height 0.2s cubic-bezier(0.4, 0, 0.2, 1);
}

.perm-item:hover {
  background: rgba(212, 168, 87, 0.04);
  border-color: var(--ds-border-light);
}

.perm-item:hover::before {
  height: 60%;
}

.perm-item.checked {
  background: rgba(212, 168, 87, 0.05);
  border-color: rgba(212, 168, 87, 0.2);
}

.perm-item.checked::before {
  height: 60%;
  background: var(--ds-primary);
}

.perm-item :deep(.el-checkbox) {
  height: auto;
  margin-right: 0;
  align-items: flex-start;
}

.perm-item :deep(.el-checkbox__label) {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding-left: 8px;
}

.perm-name {
  font-family: var(--ds-font-body);
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ds-text);
  line-height: 1.3;
}

.perm-code {
  font-family: var(--ds-font-mono);
  font-size: 10px;
  font-weight: 500;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.02em;
  line-height: 1.2;
}

/* Checkbox styling overrides */
.perm-group :deep(.el-checkbox__input.is-checked .el-checkbox__inner),
.perm-item :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
  background-color: var(--ds-primary) !important;
  border-color: var(--ds-primary) !important;
}

.perm-group :deep(.el-checkbox__input.is-indeterminate .el-checkbox__inner) {
  background-color: var(--ds-primary) !important;
  border-color: var(--ds-primary) !important;
}

.perm-group :deep(.el-checkbox__inner),
.perm-item :deep(.el-checkbox__inner) {
  border-radius: 4px;
  transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
}

.perm-group :deep(.el-checkbox__inner:hover),
.perm-item :deep(.el-checkbox__inner:hover) {
  border-color: var(--ds-primary) !important;
}

.perm-item :deep(.el-checkbox__label):hover .perm-name {
  color: var(--ds-primary-dark);
}

/* ============ Transition ============ */
.perm-fade-enter-active,
.perm-fade-leave-active {
  transition:
    opacity 0.24s cubic-bezier(0.4, 0, 0.2, 1),
    transform 0.24s cubic-bezier(0.4, 0, 0.2, 1);
}

.perm-fade-enter-from {
  opacity: 0;
  transform: translateY(8px);
}

.perm-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

/* ============ Scrollbar ============ */
.role-list::-webkit-scrollbar {
  width: 4px;
}

.role-list::-webkit-scrollbar-track {
  background: transparent;
}

.role-list::-webkit-scrollbar-thumb {
  background: rgba(212, 168, 87, 0.25);
  border-radius: 2px;
}

.role-list::-webkit-scrollbar-thumb:hover {
  background: rgba(212, 168, 87, 0.45);
}

/* ============ Responsive ============ */
@media (max-width: 992px) {
  .matrix-layout {
    grid-template-columns: 1fr;
  }

  .role-panel {
    position: static;
  }

  .role-list {
    max-height: 360px;
  }

  .toolbar-title {
    font-size: 22px;
  }

  .perm-toolbar {
    flex-direction: column;
    align-items: flex-start;
  }

  .toolbar-actions {
    width: 100%;
  }
}

@media (max-width: 640px) {
  .perm-grid {
    grid-template-columns: 1fr;
  }

  .perm-group-body {
    grid-template-columns: 1fr;
  }
}
</style>
