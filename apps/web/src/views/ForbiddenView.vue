<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { ROLE_ADMIN, ROLE_STUDENT, homePathForRole } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const auth = useAuthStore()

const forbiddenInfo = computed(() => {
  if (route.query.required === ROLE_ADMIN) {
    return {
      subtitle: '这是管理功能，你的账号是学员',
      linkLabel: '回到我的练习',
      linkPath: ROUTES.STUDENT_PRACTICE,
    }
  }
  if (route.query.required === ROLE_STUDENT) {
    return {
      subtitle: '这是学员功能，你的账号是管理员',
      linkLabel: '回到管理后台',
      linkPath: ROUTES.ADMIN_HOME,
    }
  }
  return {
    subtitle: '当前账号无权访问该页面，如需帮助请联系管理员。',
    linkLabel: '返回首页',
    linkPath: auth.isAuthenticated ? homePathForRole(auth.role) : ROUTES.LOGIN,
  }
})
</script>

<template>
  <main class="page-shell">
    <section class="auth-card" aria-labelledby="forbidden-title">
      <p class="auth-eyebrow">岸上雅思 · 无法访问</p>
      <h1 id="forbidden-title" class="auth-title">无权限</h1>
      <p class="auth-subtitle">{{ forbiddenInfo.subtitle }}</p>
      <p class="auth-footer">
        <RouterLink :to="forbiddenInfo.linkPath">{{ forbiddenInfo.linkLabel }}</RouterLink>
      </p>
    </section>
  </main>
</template>
