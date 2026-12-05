<script setup lang="ts">
const stage = 'M0-2 Web Foundation'
const status = '前端工程已经成功运行'
</script>

<template>
  <main class="page-shell">
    <section class="hero-card" aria-labelledby="platform-title">
      <p class="eyebrow">IELTS SaaS</p>

      <div class="hero-copy">
        <h1 id="platform-title">IELTS Platform</h1>
        <p class="tagline">AI-powered English Learning Platform</p>
      </div>

      <div class="foundation-panel">
        <p class="stage-label">当前阶段</p>
        <p class="stage-value" data-testid="stage">{{ stage }}</p>

        <div class="status-row" role="status" aria-live="polite">
          <span class="status-dot" aria-hidden="true"></span>
          <span data-testid="status">{{ status }}</span>
        </div>
      </div>
    </section>
  </main>
</template>
