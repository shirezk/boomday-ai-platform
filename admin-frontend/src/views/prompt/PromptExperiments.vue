<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import {
  createExperiment,
  experimentStats,
  listExperiments,
  updateExperimentStatus
} from '../../api/promptExperiment'

const loading = ref(false)
const saving = ref(false)
const experiments = ref([])
const stats = ref({})
const filterCode = ref('')

const pagination = reactive({ page: 1, size: 10 })
const pagedList = computed(() => {
  const start = (pagination.page - 1) * pagination.size
  return experiments.value.slice(start, start + pagination.size)
})

const dialogVisible = ref(false)
const form = reactive({
  promptCode: '',
  name: '',
  description: '',
  variants: [
    { variantKey: 'A', content: '', weight: 50, control: true },
    { variantKey: 'B', content: '', weight: 50, control: false }
  ]
})

const load = async () => {
  loading.value = true
  try {
    const res = await listExperiments(filterCode.value || undefined)
    experiments.value = (res && res.data) || []
    pagination.page = 1
    stats.value = {}
    for (const exp of experiments.value.slice(0, 20)) {
      try {
        const statRes = await experimentStats(exp.id)
        stats.value[exp.id] = (statRes && statRes.data) || {}
      } catch (e) {
        stats.value[exp.id] = {}
      }
    }
  } catch (e) {
    experiments.value = []
  } finally {
    loading.value = false
  }
}

function handleReset() {
  filterCode.value = ''
  load()
}

function handlePageChange(page) {
  pagination.page = page
}

function handleSizeChange(size) {
  pagination.size = size
  pagination.page = 1
}

const openCreate = () => {
  form.promptCode = ''
  form.name = ''
  form.description = ''
  form.variants = [
    { variantKey: 'A', content: '', weight: 50, control: true },
    { variantKey: 'B', content: '', weight: 50, control: false }
  ]
  dialogVisible.value = true
}

const addVariant = () => {
  const key = String.fromCharCode(65 + form.variants.length)
  form.variants.push({ variantKey: key, content: '', weight: 50, control: false })
}

const removeVariant = (index) => {
  if (form.variants.length <= 2) return
  form.variants.splice(index, 1)
}

const handleCreate = async () => {
  if (!form.promptCode.trim() || !form.name.trim()) {
    ElMessage.warning('请填写 promptCode 与实验名称')
    return
  }
  if (form.variants.some((v) => !v.content.trim())) {
    ElMessage.warning('请填写所有变体内容')
    return
  }
  saving.value = true
  try {
    await createExperiment({
      promptCode: form.promptCode.trim(),
      name: form.name.trim(),
      description: form.description || undefined,
      variants: form.variants.map((v) => ({
        variantKey: v.variantKey,
        content: v.content,
        weight: v.weight,
        control: v.control
      }))
    })
    ElMessage.success('实验已创建')
    dialogVisible.value = false
    await load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

const toggleStatus = async (exp) => {
  const target = exp.status === 'running' ? 'stopped' : 'running'
  try {
    await updateExperimentStatus(exp.id, target)
    ElMessage.success(target === 'running' ? '实验已启动' : '实验已停止')
    await load()
  } catch (e) {
    // 拦截器已提示
  }
}

const formatTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 19) : '-')

onMounted(load)
</script>

<template>
  <div class="std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Prompt 实验</span>
        <h1 class="std-page-title">Prompt A/B 实验</h1>
        <p class="std-page-lede">按 Prompt 编码对比多变体效果 — 通过权重分流并统计曝光样本</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" @click="openCreate">新建实验</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-input
            v-model="filterCode"
            placeholder="按 promptCode 过滤"
            clearable
            style="width: 220px"
            @keyup.enter="load"
          />
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="handleReset">重置</el-button>
          <el-button type="primary" @click="load">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">实验列表</h3>
            <span class="std-table-count">共 {{ experiments.length }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="pagedList" empty-text="暂无实验">
          <el-table-column prop="id" label="ID" min-width="120" align="center" class-name="id-text">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="promptCode" label="Prompt编码" min-width="150" />
          <el-table-column prop="name" label="实验名称" min-width="150" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 'running' ? 'success' : 'info'" size="small">
                {{
                  row.status === 'running'
                    ? '运行中'
                    : row.status === 'stopped'
                      ? '已停止'
                      : row.status
                }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="曝光样本" min-width="180">
            <template #default="{ row }">
              <span v-if="Object.keys(stats[row.id] || {}).length">
                {{
                  Object.entries(stats[row.id])
                    .map(([k, v]) => `${k}: ${v}`)
                    .join(' · ')
                }}
              </span>
              <span v-else class="muted">暂无样本</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button text size="small" type="primary" @click="toggleStatus(row)">
                  {{ row.status === 'running' ? '停止' : '启动' }}
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            :total="experiments.length"
            :current="pagination.page"
            :size="pagination.size"
            @update:current="handlePageChange"
            @update:size="handleSizeChange"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      title="新建 Prompt 实验"
      width="800px"
      class="std-dialog std-dialog--lg"
      destroy-on-close
    >
      <el-form :model="form" label-position="top">
        <div class="form-row">
          <el-form-item label="Prompt 编码" required>
            <el-input
              v-model="form.promptCode"
              placeholder="与 sys_prompt.code 一致，如 xhs_skill"
            />
          </el-form-item>
          <el-form-item label="实验名称" required>
            <el-input v-model="form.name" placeholder="如：小红书 skill v2 对比" />
          </el-form-item>
        </div>
        <el-form-item label="实验说明">
          <el-input v-model="form.description" placeholder="可选" />
        </el-form-item>
        <div v-for="(variant, index) in form.variants" :key="index" class="variant-block">
          <div class="variant-head">
            <el-tag size="small">{{ variant.variantKey }}</el-tag>
            <el-checkbox v-model="variant.control">对照组</el-checkbox>
            <el-input-number v-model="variant.weight" :min="1" :max="100" size="small" />
            <el-button
              v-if="form.variants.length > 2"
              text
              type="danger"
              size="small"
              @click="removeVariant(index)"
              >移除</el-button
            >
          </div>
          <el-input
            v-model="variant.content"
            type="textarea"
            :rows="4"
            placeholder="变体提示词内容"
          />
        </div>
        <el-button text type="primary" @click="addVariant">+ 添加变体</el-button>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleCreate">创建并启动</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.muted {
  color: var(--ds-text-tertiary);
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.variant-block {
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  padding: 12px;
  margin-bottom: 12px;
}

.variant-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}
</style>
