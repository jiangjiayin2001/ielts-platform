<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { RouterLink } from 'vue-router'

import { roleLabel } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import { EMPTY_PLACEHOLDER, formatTimezone } from '../utils/format'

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

// 登录与注册响应只带 UserSummary，按需向 /me 补全时区等资料，避免账号卡片显示「—」。
onMounted(() => {
  if (!('timezone' in (auth.user ?? {}))) {
    void auth.loadMe().catch(() => undefined)
  }
})
</script>

<template>
  <main class="student-home">
    <header class="student-home__header">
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
      <p class="home-hint">词汇、阅读、口语的进步曲线还没接入，先看练习记录里的成绩更准</p>
      <RouterLink
        class="home-action"
        :to="ROUTES.STUDENT_PRACTICE"
        data-testid="overview-practice-link"
      >
        去练习中心开始一套
      </RouterLink>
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

.home-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  justify-self: start;
  padding: 0.65rem 1rem;
  color: var(--color-on-accent, #fff);
  font-weight: 600;
  text-decoration: none;
  background: var(--color-accent, #4f46e5);
  border-radius: var(--radius-md);
}

.home-action:hover {
  background: var(--color-accent-strong, #4338ca);
}
</style>
