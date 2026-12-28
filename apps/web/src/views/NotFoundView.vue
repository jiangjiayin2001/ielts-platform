<script setup lang="ts">
import { RouterLink } from 'vue-router'

import { ROUTES } from '../constants/routes'
</script>

<template>
  <main class="page-shell">
    <section class="auth-card" aria-labelledby="not-found-title">
      <p class="auth-eyebrow">岸上雅思 · 没找到页面</p>
      <h1 id="not-found-title" class="auth-title">页面不存在</h1>
      <p class="auth-subtitle">你访问的页面没有找到，请检查地址或返回登录页。</p>
      <p class="auth-footer">
        <RouterLink :to="ROUTES.LOGIN">返回登录</RouterLink>
      </p>
    </section>
  </main>
</template>
