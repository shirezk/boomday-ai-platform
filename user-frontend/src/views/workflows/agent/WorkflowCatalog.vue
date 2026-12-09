<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { getWorkflowCatalog } from '../../../api/workflowAgent'
import { useAuthStore } from '../../../store/auth'

const router = useRouter()
const authStore = useAuthStore()
const loading = ref(false)
const items = ref([])
const activeGoal = ref('all')
const activePlatform = ref('all')
const activeOutput = ref('all')
const keyword = ref('')
const page = ref(1)
const PAGE_SIZE = 12

const GOALS = [
  { value: 'all', label: '全部' },
  { value: 'grow', label: '我要涨粉' },
  { value: 'sell', label: '我要带货' },
  { value: 'publish', label: '我要发文' },
  { value: 'launch', label: '我要上新' },
  { value: 'video', label: '我要做视频' }
]

const OUTPUT_LABELS = {
  text: '文案',
  image: '图片',
  video: '视频',
  audio: '音频',
  publish_draft: '发布'
}

const AUDIENCE = {
  grow: '适合想稳定日更、提升互动的内容创作者',
  sell: '适合需要快速产出带货素材的电商与品牌运营',
  publish: '适合需要持续输出专业内容的公众号与社媒编辑',
  launch: '适合需要一次备齐上新素材的电商团队',
  video: '适合需要批量生产短视频的运营与剪辑'
}

const platformOptions = computed(() => {
  const names = new Set()
  items.value.forEach((item) => (item.platforms || []).forEach((name) => names.add(name)))
  return ['全部', ...names]
})

const outputOptions = computed(() => {
  const types = new Set()
  items.value.forEach((item) => (item.outputTypes || []).forEach((type) => types.add(type)))
  return ['全部', ...types]
})

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return items.value.filter((item) => {
    if (activeGoal.value !== 'all' && item.goal !== activeGoal.value) return false
    if (activePlatform.value !== 'all' && !(item.platforms || []).includes(activePlatform.value)) return false
    if (activeOutput.value !== 'all' && !(item.outputTypes || []).includes(activeOutput.value)) return false
    if (!kw) return true
    const outputText = (item.outputTypes || []).map((type) => OUTPUT_LABELS[type] || type).join(' ')
    return `${item.name} ${item.description} ${outputText} ${(item.requiredMaterials || []).join(' ')}`
      .toLowerCase()
      .includes(kw)
  })
})

const paged = computed(() => {
  const start = (page.value - 1) * PAGE_SIZE
  return filtered.value.slice(start, start + PAGE_SIZE)
})

watch([activeGoal, activePlatform, activeOutput, keyword], () => {
  page.value = 1
})

const load = async () => {
  loading.value = true
  try {
    items.value = (await getWorkflowCatalog()) || []
  } catch (e) {
    items.value = []
  } finally {
    loading.value = false
  }
}

const openDetail = (item) => {
  router.push(`/workflows/agent/${item.code}`)
}

const isLocked = (item) => {
  if (!authStore.isLoggedIn) return false
  const required = item.requiredPermissions || []
  if (!required.length) return false
  const owned = authStore.allPermissions || []
  return required.some((code) => !owned.includes(code))
}

const goUpgrade = () => {
  router.push({ path: '/membership/upgrade', query: { feature: 'workflow:agent' } })
}

const formatDuration = (seconds) => {
  if (!seconds) return '-'
  if (seconds < 60) return `${seconds} 秒`
  return `${Math.ceil(seconds / 60)} 分钟`
}

onMounted(load)
</script>

<template>
  <div class="workflow-catalog">
    <header class="hero">
      <div>
        <h1>一键工作流</h1>
        <p>选一个工作流，填一次需求，拿到整套可用内容</p>
      </div>
      <el-button plain @click="router.push('/workflows/agent/runs')">运行历史</el-button>
    </header>

    <div class="toolbar">
      <el-radio-group v-model="activeGoal" size="large">
        <el-radio-button v-for="goal in GOALS" :key="goal.value" :value="goal.value">
          {{ goal.label }}
        </el-radio-button>
      </el-radio-group>
      <el-input
        v-model="keyword"
        class="search"
        placeholder="搜索名称、场景、产物"
        clearable
        style="max-width: 240px"
      />
    </div>

    <div class="filters">
      <el-select v-model="activePlatform" style="width: 140px">
        <el-option
          v-for="name in platformOptions"
          :key="name"
          :label="name === '全部' ? '全部平台' : name"
          :value="name === '全部' ? 'all' : name"
        />
      </el-select>
      <el-select v-model="activeOutput" style="width: 140px">
        <el-option
          v-for="type in outputOptions"
          :key="type"
          :label="type === '全部' ? '全部产物' : OUTPUT_LABELS[type] || type"
          :value="type"
        />
      </el-select>
      <span class="count">共 {{ filtered.length }} 个工作流</span>
    </div>

    <div v-loading="loading" class="grid">
      <article v-for="item in paged" :key="item.code" class="card" @click="openDetail(item)">
        <div class="card-top">
          <div class="icon">{{ item.outputTypes.includes('video') ? '视频' : '图文' }}</div>
          <div class="badges">
            <el-tag v-if="item.badge" size="small" type="warning" effect="dark">{{ item.badge }}</el-tag>
            <el-tag v-if="isLocked(item)" size="small" type="danger" effect="plain">会员专享</el-tag>
            <el-tag size="small" effect="plain">{{ item.estimatedPoints }} 积分起</el-tag>
          </div>
        </div>
        <h3>{{ item.name }}</h3>
        <p class="desc">{{ item.description }}</p>
        <p class="audience">{{ AUDIENCE[item.goal] || '适合需要批量产出内容的内容团队' }}</p>
        <div class="tags">
          <el-tag v-for="type in item.outputTypes" :key="type" size="small" type="info">
            {{ OUTPUT_LABELS[type] || type }}
          </el-tag>
          <el-tag v-for="name in item.platforms" :key="name" size="small" effect="plain">
            {{ name }}
          </el-tag>
        </div>
        <div class="meta">
          <span>约 {{ formatDuration(item.estimatedSeconds) }}</span>
          <span v-if="item.requiredMaterials.length">需 {{ item.requiredMaterials.join('、') }}</span>
        </div>
        <div class="card-actions">
          <el-button v-if="isLocked(item)" type="warning" @click.stop="goUpgrade">升级可用</el-button>
          <el-button v-else type="primary" @click.stop="openDetail(item)">立即使用</el-button>
        </div>
      </article>

      <el-empty v-if="!loading && filtered.length === 0" description="没有找到匹配的工作流" />
    </div>

    <div v-if="filtered.length > PAGE_SIZE" class="pager">
      <el-pagination
        v-model:current-page="page"
        layout="prev, pager, next, total"
        :total="filtered.length"
        :page-size="PAGE_SIZE"
      />
    </div>
  </div>
</template>

<style scoped>
.workflow-catalog {
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px;
}
.hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}
.hero h1 {
  margin: 0 0 8px;
  font-size: 28px;
}
.hero p {
  margin: 0;
  color: #6b7280;
}
.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 18px;
}
.count {
  color: #9ca3af;
  font-size: 12px;
}
.grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
  min-height: 200px;
}
.card {
  padding: 18px;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  background: #fff;
  cursor: pointer;
  transition: box-shadow 0.2s, transform 0.2s;
}
.card:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.08);
}
.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.badges {
  display: flex;
  gap: 6px;
}
.icon {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 600;
}
.card h3 {
  margin: 0 0 8px;
  font-size: 18px;
}
.desc {
  margin: 0 0 12px;
  color: #6b7280;
  font-size: 13px;
  line-height: 1.6;
  min-height: 42px;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
}
.audience {
  margin: 0 0 10px;
  color: #2563eb;
  font-size: 12px;
  line-height: 1.5;
}
.meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: #9ca3af;
  font-size: 12px;
  margin-bottom: 14px;
}
.card-actions {
  display: flex;
  justify-content: flex-end;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}
@media (max-width: 960px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .workflow-catalog {
    padding: 16px;
  }
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
