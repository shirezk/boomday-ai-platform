<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'

/* ============================================================
 * 新手引导卡片
 * 三步：选模板 → 填品牌生成 → 发布/审核
 * 点击「开始第一步」或「稍后再说」后写入 user_onboarding_v1_{userId}
 * ========================================================== */

const authStore = useAuthStore()
const router = useRouter()

const done = ref(false)

const storageKey = () => `user_onboarding_v1_${authStore.userInfo?.id}`

const checkDone = () => {
  try {
    done.value = localStorage.getItem(storageKey()) === 'done'
  } catch (e) {
    done.value = false
  }
}

// 用户信息异步加载完成后重新判断，避免使用错误的用户维度
watch(
  () => authStore.userInfo?.id,
  () => checkDone(),
  { immediate: true }
)

const visible = computed(
  () => authStore.isLoggedIn && !!authStore.userInfo?.id && !done.value
)

const markDone = () => {
  try {
    localStorage.setItem(storageKey(), 'done')
  } catch (e) {
    // localStorage 不可用时仅本次会话隐藏
  }
  done.value = true
}

const startFirstStep = () => {
  markDone()
  router.push('/generate')
}

const dismiss = () => {
  markDone()
}

const steps = [
  { index: 1, title: '选模板', desc: '从提示词模板或推荐场景中挑选适合的创作方向' },
  { index: 2, title: '填品牌生成', desc: '填写品牌与需求，一键生成文案、图片或视频' },
  { index: 3, title: '发布 / 审核', desc: '对生成结果做发布前质检，再一键分发到各平台' }
]
</script>

<template>
  <section v-if="visible" class="onboarding">
    <div class="onboarding-head">
      <div>
        <h2 class="onboarding-title">新手引导</h2>
        <p class="onboarding-sub">三步完成第一条内容，从模板到发布全程有指引</p>
      </div>
    </div>

    <div class="onboarding-steps">
      <div v-for="step in steps" :key="step.index" class="step-card">
        <span class="step-index">{{ step.index }}</span>
        <div class="step-text">
          <span class="step-title">{{ step.title }}</span>
          <span class="step-desc">{{ step.desc }}</span>
        </div>
      </div>
    </div>

    <div class="onboarding-actions">
      <el-button type="primary" @click="startFirstStep">开始第一步</el-button>
      <el-button text @click="dismiss">稍后再说</el-button>
    </div>
  </section>
</template>

<style scoped>
.onboarding {
  margin-bottom: 24px;
  padding: 22px 26px;
  border-radius: 16px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.14), rgba(184, 144, 66, 0.04));
  border: 1px solid rgba(212, 168, 87, 0.28);
  animation: onboardingFadeIn 0.4s ease both;
}

.onboarding-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.onboarding-title {
  margin: 0 0 4px;
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
}

.onboarding-sub {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.onboarding-steps {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.step-card {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 14px 16px;
  background: var(--ds-bg, #fff);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  transition: var(--ds-transition, all 0.22s ease);
}

.step-card:hover {
  border-color: var(--ds-primary);
  transform: translateY(-1px);
}

.step-index {
  flex-shrink: 0;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary, #d4a857), var(--ds-primary-dark, #b89042));
}

.step-text {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.step-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.step-desc {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
}

.onboarding-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
}

@keyframes onboardingFadeIn {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 900px) {
  .onboarding-steps {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 600px) {
  .onboarding {
    padding: 18px 16px;
  }
  .onboarding-title {
    font-size: 16px;
  }
  .onboarding-actions {
    flex-wrap: wrap;
  }
}
</style>
