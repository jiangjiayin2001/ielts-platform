<script setup lang="ts">
import { RouterLink, useRouter } from 'vue-router'

import AppButton from '../components/AppButton.vue'
import { roleLabel } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

async function onLogout() {
  await auth.logout()
  await router.replace(ROUTES.LOGIN)
}
</script>

<template>
  <main class="page-shell">
    <section class="dashboard-card" aria-labelledby="admin-home-title">
      <p class="auth-eyebrow">雅思练习平台</p>
      <h1 id="admin-home-title" class="auth-title">管理员工作台</h1>
      <p class="auth-subtitle">从下方入口进入管理功能。</p>

      <nav class="dashboard-entries" aria-label="管理功能入口">
        <RouterLink class="entry-card" :to="ROUTES.ADMIN_STUDENTS" data-testid="students-entry">
          <strong class="entry-card__title">学员管理</strong>
          <span class="entry-card__desc"
            >查看学员列表、搜索筛选、停用或启用账号、导出学员名单。</span
          >
        </RouterLink>
        <RouterLink class="entry-card" :to="ROUTES.ADMIN_PRACTICE" data-testid="practice-entry">
          <strong class="entry-card__title">题库管理</strong>
          <span class="entry-card__desc">新建题目集、添加题目，管理学员练习内容。</span>
        </RouterLink>
        <RouterLink class="entry-card" :to="ROUTES.API_DOCS" data-testid="api-docs-entry">
          <strong class="entry-card__title">接口文档</strong>
          <span class="entry-card__desc"
            >查看平台所有接口的参数与返回示例，可直接复制或下载契约文件。</span
          >
        </RouterLink>
      </nav>

      <div class="dashboard-meta">
        <div class="dashboard-meta-row">
          <span>管理员</span>
          <strong data-testid="display-name">{{ auth.displayName }}</strong>
        </div>
        <div class="dashboard-meta-row">
          <span>角色</span>
          <span class="dashboard-badge" data-testid="role">{{ roleLabel(auth.role) }}</span>
        </div>
      </div>

      <AppButton type="button" variant="secondary" :loading="auth.isLoading" @click="onLogout">
        退出登录
      </AppButton>
    </section>
  </main>
</template>

<style scoped>
.dashboard-entries {
  display: grid;
  gap: 0.85rem;
  margin: 1.5rem 0 0;
}

.entry-card {
  display: grid;
  gap: 0.3rem;
  padding: 1.1rem 1.2rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text);
  text-decoration: none;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.entry-card:hover {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12);
  text-decoration: none;
}

.entry-card__title {
  color: var(--color-primary);
  font-size: 1.02rem;
}

.entry-card__desc {
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.55;
}
</style>
