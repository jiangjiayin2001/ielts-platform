<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import BrandMark from '../components/BrandMark.vue'
import { homePathForRole } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const scrollProgress = ref(0)
const pageRef = ref<HTMLElement | null>(null)

let observer: IntersectionObserver | null = null
let rafId = 0

function updateScrollProgress() {
  rafId = 0
  const scrollTop = document.documentElement.scrollTop || document.body.scrollTop
  const scrollHeight = Math.max(document.documentElement.scrollHeight, document.body.scrollHeight)
  const maxScroll = scrollHeight - window.innerHeight
  const ratio = maxScroll > 0 ? scrollTop / maxScroll : 0
  // 夹在 0–100，避免滚动回弹时进度条越界。
  scrollProgress.value = Math.min(100, Math.max(0, ratio * 100))
}

function onScroll() {
  if (rafId) return
  rafId = window.requestAnimationFrame(updateScrollProgress)
}

onMounted(() => {
  if (typeof IntersectionObserver !== 'undefined') {
    observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          // 离开视口后收起，方便再次进入时重新淡入。
          entry.target.classList.toggle('is-visible', entry.isIntersecting)
        }
      },
      { threshold: 0.25 },
    )
    // 只观察本组件内的区块：用组件根节点而非 document，避免挂载到别处时抓错元素。
    pageRef.value?.querySelectorAll<HTMLElement>('.landing-section').forEach((section) => {
      observer?.observe(section)
    })
  }
  window.addEventListener('scroll', onScroll, { passive: true })
  updateScrollProgress()
})

onUnmounted(() => {
  observer?.disconnect()
  observer = null
  window.removeEventListener('scroll', onScroll)
  if (rafId) window.cancelAnimationFrame(rafId)
})
</script>

<template>
  <div ref="pageRef" class="landing-page">
    <div class="landing-progress" aria-hidden="true">
      <div class="landing-progress__bar" :style="{ width: `${scrollProgress}%` }" />
    </div>

    <header class="landing-nav">
      <div class="landing-nav__inner">
        <RouterLink class="landing-nav__brand" :to="ROUTES.ROOT">
          <BrandMark />
          <span>岸上雅思</span>
        </RouterLink>
        <RouterLink class="landing-nav__login" :to="ROUTES.LOGIN">登录</RouterLink>
      </div>
    </header>

    <main>
      <section class="landing-section landing-hero">
        <div class="landing-hero__inner">
          <div class="landing-hero__copy">
            <p class="landing-hero__tag">岸上雅思 · Ashore</p>
            <h1 class="landing-hero__title">每天 20 分钟，练一套真题</h1>
            <p class="landing-hero__subtitle">
              做完马上知道对错和原因，分数自己算清楚，不用对着答案表核。
            </p>
            <div class="landing-actions">
              <RouterLink
                v-if="auth.isAuthenticated"
                class="landing-button landing-button--primary"
                :to="homePathForRole(auth.role)"
              >
                继续我的练习
              </RouterLink>
              <template v-else>
                <RouterLink class="landing-button landing-button--primary" :to="ROUTES.REGISTER">
                  免费注册，开始第一套
                </RouterLink>
                <RouterLink class="landing-button landing-button--ghost" :to="ROUTES.LOGIN">
                  我已经有账号
                </RouterLink>
              </template>
            </div>
          </div>

          <div class="landing-hero__art" aria-hidden="true">
            <div class="landing-stack">
              <div class="landing-stack__card landing-stack__card--back" />
              <div class="landing-stack__card landing-stack__card--mid" />
              <div class="landing-stack__card landing-stack__card--front">
                <div class="landing-stack__top">
                  <span class="landing-stack__dot" />
                  <span class="landing-stack__line landing-stack__line--short" />
                </div>
                <span class="landing-stack__line landing-stack__line--title" />
                <span class="landing-stack__line landing-stack__line--full" />
                <div class="landing-stack__options">
                  <span class="landing-stack__option" />
                  <span class="landing-stack__option landing-stack__option--active" />
                  <span class="landing-stack__option" />
                </div>
                <svg class="landing-stack__check" viewBox="0 0 48 48" fill="none">
                  <circle cx="24" cy="24" r="21" stroke="var(--color-primary)" stroke-width="2" />
                  <path
                    d="M15 24.5l6 6 12-13"
                    stroke="var(--color-primary)"
                    stroke-width="3"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                  />
                </svg>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="landing-section landing-point">
        <div class="landing-point__inner">
          <div class="landing-point__copy">
            <span class="landing-point__number">01</span>
            <h2 class="landing-point__title">真题随手挑</h2>
            <p class="landing-point__desc">
              听力、阅读、写作、口语都能练，点开就能做，不用装软件、不用下资料。
            </p>
          </div>
          <div class="landing-point__art landing-art-sets" aria-hidden="true">
            <div class="landing-art-card landing-art-row">
              <span class="landing-art-pill" />
              <span class="landing-art-line" />
              <span class="landing-art-line landing-art-line--short" />
            </div>
            <div class="landing-art-card landing-art-row landing-art-row--offset">
              <span class="landing-art-pill landing-art-pill--soft" />
              <span class="landing-art-line" />
              <span class="landing-art-line landing-art-line--short" />
            </div>
            <div class="landing-art-card landing-art-row">
              <span class="landing-art-pill" />
              <span class="landing-art-line" />
              <span class="landing-art-line landing-art-line--short" />
            </div>
          </div>
        </div>
      </section>

      <section class="landing-section landing-point">
        <div class="landing-point__inner">
          <div class="landing-point__copy">
            <span class="landing-point__number">02</span>
            <h2 class="landing-point__title">交卷立刻有解析</h2>
            <p class="landing-point__desc">
              能判对错的题交卷就出结果，作文和口语会保存你的作答，方便回头复盘。
            </p>
          </div>
          <div class="landing-point__art landing-art-result" aria-hidden="true">
            <div class="landing-art-card landing-art-score">
              <span class="landing-art-score__label">本次得分</span>
              <strong class="landing-art-score__value">8 / 10</strong>
              <div class="landing-art-score__bars">
                <span class="landing-art-score__bar" />
                <span class="landing-art-score__bar" />
                <span class="landing-art-score__bar" />
              </div>
            </div>
            <div class="landing-art-card landing-art-feedback">
              <svg class="landing-art-icon" viewBox="0 0 32 32" fill="none">
                <circle cx="16" cy="16" r="14" stroke="var(--color-success)" stroke-width="2" />
                <path
                  d="M10 16.5l4 4 8-9"
                  stroke="var(--color-success)"
                  stroke-width="2.5"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
              <span class="landing-art-line" />
            </div>
            <div class="landing-art-card landing-art-feedback">
              <svg class="landing-art-icon" viewBox="0 0 32 32" fill="none">
                <circle cx="16" cy="16" r="14" stroke="var(--color-danger)" stroke-width="2" />
                <path
                  d="M11 11l10 10M21 11L11 21"
                  stroke="var(--color-danger)"
                  stroke-width="2.5"
                  stroke-linecap="round"
                />
              </svg>
              <span class="landing-art-line landing-art-line--short" />
            </div>
          </div>
        </div>
      </section>

      <section class="landing-section landing-point">
        <div class="landing-point__inner">
          <div class="landing-point__copy">
            <span class="landing-point__number">03</span>
            <h2 class="landing-point__title">练过的都留在记录里</h2>
            <p class="landing-point__desc">
              听说读写每次练完都有记录，得分、用时和提交时间都看得到。
            </p>
          </div>
          <div class="landing-point__art landing-art-history" aria-hidden="true">
            <div class="landing-art-card landing-art-chart">
              <span class="landing-art-line landing-art-line--short" />
              <svg class="landing-art-chart__svg" viewBox="0 0 240 110" fill="none">
                <path
                  d="M12 92L62 72L112 78L162 44L212 28L230 18"
                  stroke="var(--color-primary)"
                  stroke-width="3"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
                <circle cx="62" cy="72" r="4" fill="var(--color-primary)" />
                <circle cx="112" cy="78" r="4" fill="var(--color-primary)" />
                <circle cx="162" cy="44" r="4" fill="var(--color-primary)" />
                <circle cx="212" cy="28" r="4" fill="var(--color-primary)" />
              </svg>
              <div class="landing-art-chart__bars">
                <span />
                <span />
                <span />
                <span />
                <span />
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="landing-section landing-cta">
        <h2 class="landing-cta__title">准备好了就开始</h2>
        <RouterLink
          class="landing-button landing-button--primary landing-button--large"
          :to="ROUTES.REGISTER"
        >
          免费注册
        </RouterLink>
      </section>
    </main>

    <footer class="landing-footer">© 2026 岸上雅思</footer>
  </div>
</template>

<style scoped>
.landing-page {
  min-height: 100vh;
  background: var(--color-bg);
  color: var(--color-text);
}

.landing-progress {
  position: fixed;
  inset: 0 0 auto;
  z-index: 60;
  height: 3px;
  background: var(--color-border);
}

.landing-progress__bar {
  height: 100%;
  background: var(--color-primary);
  transition: width 0.1s linear;
}

.landing-nav {
  position: fixed;
  inset: 0 0 auto;
  z-index: 50;
  height: 64px;
  background: var(--color-surface-glass);
  border-bottom: 1px solid var(--color-border);
  backdrop-filter: blur(12px);
}

.landing-nav__inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: min(100%, 76rem);
  height: 100%;
  margin: 0 auto;
  padding: 0 clamp(1rem, 4vw, 2.5rem);
}

.landing-nav__brand {
  display: inline-flex;
  gap: 0.4rem;
  align-items: center;
  color: var(--color-primary);
  font-size: 1rem;
  font-weight: 700;
  text-decoration: none;
}

.landing-nav__login {
  padding: 0.45rem 1.15rem;
  color: var(--color-text);
  font-size: 0.9rem;
  font-weight: 600;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  text-decoration: none;
}

.landing-nav__login:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
  text-decoration: none;
}

.landing-section {
  display: flex;
  align-items: center;
  min-height: 100vh;
  padding: 6rem clamp(1.25rem, 5vw, 4rem) 4rem;
  opacity: 0;
  transform: translateY(2.25rem);
  transition:
    opacity 0.75s ease,
    transform 0.75s ease;
}

.landing-section.is-visible {
  opacity: 1;
  transform: none;
}

.landing-hero {
  background:
    radial-gradient(circle at 78% 42%, var(--color-primary-soft), transparent 34rem),
    linear-gradient(180deg, var(--color-surface), var(--color-bg));
}

.landing-hero__inner,
.landing-point__inner {
  display: grid;
  gap: clamp(2rem, 5vw, 4rem);
  align-items: center;
  width: min(100%, 76rem);
  margin: 0 auto;
}

.landing-hero__tag {
  margin: 0 0 1rem;
  color: var(--color-primary);
  font-size: clamp(0.82rem, 1.1vw, 0.95rem);
  font-weight: 700;
  letter-spacing: 0.12em;
}

.landing-hero__title {
  margin: 0;
  font-size: clamp(2.25rem, 5.2vw, 4.25rem);
  line-height: 1.15;
  letter-spacing: -0.03em;
}

.landing-hero__subtitle {
  max-width: 34rem;
  margin: clamp(1rem, 2.5vw, 1.5rem) 0 0;
  color: var(--color-text-muted);
  font-size: clamp(1rem, 1.5vw, 1.2rem);
  line-height: 1.8;
}

.landing-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.9rem;
  margin-top: clamp(1.75rem, 4vw, 2.5rem);
}

.landing-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 3rem;
  padding: 0.8rem 1.6rem;
  border-radius: var(--radius-md);
  font-size: clamp(0.95rem, 1.2vw, 1.05rem);
  font-weight: 700;
  text-decoration: none;
  transition:
    transform 0.2s ease,
    box-shadow 0.2s ease,
    background-color 0.2s ease;
}

.landing-button--primary {
  color: var(--color-surface);
  background: var(--color-primary);
  box-shadow: var(--shadow-card);
}

.landing-button--primary:hover {
  background: var(--color-primary-hover);
  transform: translateY(-2px);
  text-decoration: none;
}

.landing-button--ghost {
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
}

.landing-button--ghost:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
  text-decoration: none;
}

.landing-button--large {
  min-height: 3.5rem;
  padding: 1rem 2.4rem;
  font-size: clamp(1rem, 1.5vw, 1.15rem);
}

.landing-hero__art {
  display: grid;
  place-items: center;
  min-height: 20rem;
}

.landing-stack {
  position: relative;
  width: min(100%, 22rem);
  height: 24rem;
  animation: landing-float 6s ease-in-out infinite;
}

.landing-stack__card {
  position: absolute;
  inset: 0;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.landing-stack__card--back {
  background: var(--color-primary-soft);
  transform: translate(1.4rem, -1.2rem) rotate(5deg);
}

.landing-stack__card--mid {
  transform: translate(0.7rem, -0.6rem) rotate(2.5deg);
}

.landing-stack__card--front {
  display: grid;
  align-content: start;
  gap: 0.9rem;
  padding: 2rem;
  transform: rotate(-1.5deg);
}

.landing-stack__top {
  display: flex;
  gap: 0.75rem;
  align-items: center;
}

.landing-stack__dot {
  width: 0.75rem;
  height: 0.75rem;
  background: var(--color-primary);
  border-radius: 999px;
}

.landing-stack__line,
.landing-art-line {
  display: block;
  height: 0.6rem;
  background: var(--color-border);
  border-radius: 999px;
}

.landing-stack__line--short {
  width: 5rem;
}

.landing-stack__line--title {
  width: 78%;
  height: 1rem;
  background: var(--color-primary-soft);
}

.landing-stack__line--full {
  width: 100%;
}

.landing-stack__options {
  display: grid;
  gap: 0.65rem;
}

.landing-stack__option {
  height: 2.4rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.landing-stack__option--active {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.landing-stack__check {
  position: absolute;
  right: 1.6rem;
  bottom: 1.6rem;
  width: 3.5rem;
  height: 3.5rem;
  background: var(--color-surface);
  border-radius: 999px;
}

@keyframes landing-float {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-0.85rem);
  }
}

.landing-point__number {
  display: block;
  margin-bottom: 0.75rem;
  color: var(--color-primary);
  font-size: clamp(3rem, 7vw, 5.5rem);
  font-weight: 800;
  line-height: 1;
}

.landing-point__title {
  margin: 0;
  font-size: clamp(1.75rem, 3.2vw, 2.6rem);
  letter-spacing: -0.02em;
}

.landing-point__desc {
  max-width: 30rem;
  margin: clamp(0.85rem, 2vw, 1.25rem) 0 0;
  color: var(--color-text-muted);
  font-size: clamp(1rem, 1.4vw, 1.12rem);
  line-height: 1.8;
}

.landing-point__art {
  display: grid;
  gap: 0.9rem;
  place-content: center;
  min-height: 19rem;
  padding: clamp(1.25rem, 3vw, 2.25rem);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.landing-art-sets {
  background: var(--color-primary-soft);
}

.landing-art-result,
.landing-art-history {
  background: var(--color-surface-muted);
}

.landing-art-card {
  display: grid;
  gap: 0.65rem;
  padding: 1.1rem 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.landing-art-row {
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 0.85rem;
}

.landing-art-row--offset {
  transform: translateX(1.25rem);
}

.landing-art-line--short {
  width: 3.5rem;
}

.landing-art-pill {
  width: 1.75rem;
  height: 1.75rem;
  background: var(--color-primary);
  border-radius: var(--radius-sm);
}

.landing-art-pill--soft {
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary);
}

.landing-art-score__label {
  color: var(--color-text-subtle);
  font-size: 0.85rem;
}

.landing-art-score__value {
  color: var(--color-primary);
  font-size: clamp(1.8rem, 3vw, 2.4rem);
  line-height: 1.1;
}

.landing-art-score__bars {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0.5rem;
}

.landing-art-score__bar {
  height: 0.5rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
}

.landing-art-score__bar:first-child {
  background: var(--color-primary);
}

.landing-art-feedback {
  grid-template-columns: auto 1fr;
  align-items: center;
  gap: 0.85rem;
}

.landing-art-icon {
  width: 2rem;
  height: 2rem;
}

.landing-art-chart__svg {
  width: 100%;
  height: auto;
}

.landing-art-chart__bars {
  display: flex;
  gap: 0.6rem;
  align-items: flex-end;
  height: 4rem;
}

.landing-art-chart__bars span {
  flex: 1;
  background: var(--color-primary-soft);
  border-radius: var(--radius-sm);
}

.landing-art-chart__bars span:nth-child(1) {
  height: 35%;
}

.landing-art-chart__bars span:nth-child(2) {
  height: 48%;
}

.landing-art-chart__bars span:nth-child(3) {
  height: 42%;
}

.landing-art-chart__bars span:nth-child(4) {
  height: 72%;
}

.landing-art-chart__bars span:nth-child(5) {
  height: 90%;
  background: var(--color-primary);
}

.landing-cta {
  flex-direction: column;
  justify-content: center;
  gap: clamp(1.5rem, 3vw, 2.25rem);
  text-align: center;
  background: linear-gradient(180deg, var(--color-surface), var(--color-primary-soft));
}

.landing-cta__title {
  margin: 0;
  font-size: clamp(2rem, 4.5vw, 3.5rem);
  letter-spacing: -0.02em;
}

.landing-footer {
  padding: 1.5rem 1rem 2rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  text-align: center;
  background: var(--color-primary-soft);
}

@media (min-width: 1024px) {
  .landing-hero__inner,
  .landing-point__inner {
    grid-template-columns: 1fr 1fr;
  }
}

@media (prefers-reduced-motion: reduce) {
  .landing-section {
    opacity: 1;
    transform: none;
    transition: none;
  }

  .landing-progress,
  .landing-stack {
    animation: none;
  }

  .landing-progress {
    display: none;
  }

  .landing-button,
  .landing-button:hover {
    transform: none;
    transition: none;
  }
}
</style>
