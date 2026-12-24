<script setup lang="ts">
import { RouterLink } from 'vue-router'

import { homePathForRole } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
</script>

<template>
  <main class="page-shell">
    <section class="auth-card" aria-labelledby="forbidden-title">
      <p class="auth-eyebrow">403</p>
      <h1 id="forbidden-title" class="auth-title">无权限</h1>
      <p class="auth-subtitle">
        当前账号无权访问该页面。前端拦截仅用于体验，真正的权限校验由后端执行。
      </p>
      <p class="auth-footer">
        <RouterLink :to="auth.isAuthenticated ? homePathForRole(auth.role) : ROUTES.LOGIN">
          返回首页
        </RouterLink>
      </p>
    </section>
  </main>
</template>
