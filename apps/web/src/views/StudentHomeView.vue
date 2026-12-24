<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import AppButton from '../components/AppButton.vue'
import { roleLabel } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import { EMPTY_PLACEHOLDER, formatTimezone } from '../utils/format'

const router = useRouter()
const auth = useAuthStore()

const accountEmail = computed(() => auth.user?.email ?? EMPTY_PLACEHOLDER)
const accountTimezone = computed(() => {
  const user = auth.user
  return user && 'timezone' in user ? formatTimezone(user.timezone) : EMPTY_PLACEHOLDER
})
const accountRole = computed(() => roleLabel(auth.role))

// M2 前没有任何学习数据：三个指标一律显示占位符，不编造数字或进度条。
const learningMetrics = [
  { key: 'vocabulary', label: '词汇' },
  { key: 'reading', label: '阅读' },
  { key: 'speaking', label: '口语' },
] as const

const quickActions = ['开始背单词', '阅读训练', '口语练习'] as const

async function onLogout() {
  await auth.logout()
  await router.replace(ROUTES.LOGIN)
}
</script>

<template>
  <main class="student-home">
    <header class="student-home__header">
      <p class="auth-eyebrow">雅思练习平台</p>
      <h1 class="auth-title">个人学习空间</h1>
    </header>

    <section class="home-card" aria-labelledby="account-title" data-testid="account-card">
      <h2 id="account-title" class="home-card__title">我的账号</h2>
      <div class="dashboard-meta">
        <div class="dashboard-meta-row">
          <span>昵称</span>
          <strong data-testid="display-name">{{ auth.displayName }}</strong>
        </div>
        <div class="dashboard-meta-row">
          <span>邮箱</span>
          <span data-testid="account-email">{{ accountEmail }}</span>
        </div>
        <div class="dashboard-meta-row">
          <span>角色</span>
          <span class="dashboard-badge" data-testid="role">{{ accountRole }}</span>
        </div>
        <div class="dashboard-meta-row">
          <span>时区</span>
          <span data-testid="account-timezone">{{ accountTimezone }}</span>
        </div>
      </div>
      <AppButton
        type="button"
        variant="secondary"
        data-testid="logout-button"
        :loading="auth.isLoading"
        @click="onLogout"
      >
        退出登录
      </AppButton>
    </section>

    <section class="home-card" aria-labelledby="overview-title" data-testid="overview-card">
      <h2 id="overview-title" class="home-card__title">学习概览</h2>
      <div class="metric-grid">
        <div
          v-for="metric in learningMetrics"
          :key="metric.key"
          class="metric-card"
          :data-testid="`metric-${metric.key}`"
        >
          <span class="metric-label">{{ metric.label }}</span>
          <strong class="metric-value" data-testid="metric-value">{{ EMPTY_PLACEHOLDER }}</strong>
        </div>
      </div>
      <p class="home-hint">更多学习功能正在准备中</p>
    </section>

    <section
      class="home-card"
      aria-labelledby="practice-entry-title"
      data-testid="practice-entry-card"
    >
      <h2 id="practice-entry-title" class="home-card__title">练习</h2>
      <p class="home-hint">阅读判断题与单选题已开放，答完立即出分并给出解析。</p>
      <div class="quick-actions">
        <RouterLink
          class="practice-link"
          :to="ROUTES.STUDENT_PRACTICE"
          data-testid="practice-entry"
        >
          进入练习中心
        </RouterLink>
      </div>
    </section>

    <section
      class="home-card"
      aria-labelledby="quick-actions-title"
      data-testid="quick-actions-card"
    >
      <h2 id="quick-actions-title" class="home-card__title">快捷入口</h2>
      <div class="quick-actions">
        <AppButton
          v-for="action in quickActions"
          :key="action"
          type="button"
          disabled
          title="功能正在准备中，敬请期待"
          data-testid="quick-action"
        >
          {{ action }}
        </AppButton>
      </div>
    </section>
  </main>
</template>

<style scoped>
.student-home {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 52rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.student-home__header {
  display: grid;
  gap: 0.2rem;
}

.home-card {
  display: grid;
  gap: 1rem;
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.home-card__title {
  margin: 0;
  font-size: 1.1rem;
}

.home-card .dashboard-meta {
  margin: 0;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(8rem, 1fr));
  gap: 0.85rem;
}

.metric-card {
  display: grid;
  gap: 0.4rem;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.metric-label {
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.metric-value {
  color: var(--color-text-muted);
  font-size: 1.5rem;
  line-height: 1.2;
}

.home-hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.quick-actions {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr));
  gap: 0.75rem;
}

.practice-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.65rem 1rem;
  color: var(--color-on-accent, #fff);
  font-weight: 600;
  text-decoration: none;
  background: var(--color-accent, #4f46e5);
  border-radius: var(--radius-md);
}

.practice-link:hover {
  background: var(--color-accent-strong, #4338ca);
}
</style>
