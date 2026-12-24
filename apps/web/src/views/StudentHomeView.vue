<script setup lang="ts">
import { useRouter } from 'vue-router'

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
    <section class="dashboard-card" aria-labelledby="student-home-title">
      <p class="auth-eyebrow">IELTS Platform</p>
      <h1 id="student-home-title" class="auth-title">个人学习空间（占位）</h1>
      <p class="auth-subtitle">学习模块将在后续迭代上线，当前展示登录态与账户信息。</p>

      <div class="dashboard-meta">
        <div class="dashboard-meta-row">
          <span>昵称</span>
          <strong data-testid="display-name">{{ auth.displayName }}</strong>
        </div>
        <div class="dashboard-meta-row">
          <span>角色</span>
          <span class="dashboard-badge" data-testid="role">{{ roleLabel(auth.role) }}</span>
        </div>
        <div class="dashboard-meta-row">
          <span>邮箱</span>
          <span>{{ auth.user?.email }}</span>
        </div>
      </div>

      <AppButton type="button" variant="secondary" :loading="auth.isLoading" @click="onLogout">
        退出登录
      </AppButton>
    </section>
  </main>
</template>
