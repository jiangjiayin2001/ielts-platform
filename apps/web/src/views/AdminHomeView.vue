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
    <section class="dashboard-card" aria-labelledby="admin-home-title">
      <p class="auth-eyebrow">IELTS Platform</p>
      <h1 id="admin-home-title" class="auth-title">管理员工作台（占位）</h1>
      <p class="auth-subtitle">管理功能将在后续迭代上线。</p>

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
