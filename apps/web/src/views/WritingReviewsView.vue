<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { WritingReviewListItem, WritingReviewStatus } from '../api/types'
import { listReviews } from '../api/writing'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES, writingReviewDetailPath } from '../constants/routes'
import { formatEstimate, writingStatusLabel, writingTaskTypeLabel } from '../constants/writing'
import { formatDateTime } from '../utils/format'

const REVIEW_LIMIT = 20

const items = ref<WritingReviewListItem[]>([])
const isLoading = ref(false)
const errorMessage = ref('')

function resolveErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadReviews(): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''
  try {
    items.value = (await listReviews(REVIEW_LIMIT)).items
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

onMounted(loadReviews)

function statusTone(status: WritingReviewStatus): string {
  if (status === 'COMPLETED') return 'writing-list__status--done'
  if (status === 'FAILED') return 'writing-list__status--failed'
  return 'writing-list__status--pending'
}
</script>

<template>
  <main class="writing-list">
    <header class="writing-list__header">
      <p class="auth-eyebrow">写作批改</p>
      <h1 class="auth-title">写作批改</h1>
      <p class="writing-list__subtitle">提交作文后可在这里查看进度、预估分与修改建议</p>
    </header>

    <section class="home-card" aria-labelledby="writing-list-title">
      <h2 id="writing-list-title" class="home-card__title">我的批改记录</h2>

      <p v-if="isLoading" class="writing-list__hint" data-testid="writing-reviews-loading">
        正在加载批改记录…
      </p>
      <p
        v-else-if="errorMessage"
        class="writing-list__error"
        role="alert"
        data-testid="writing-reviews-error"
      >
        {{ errorMessage }}
      </p>
      <template v-else-if="items.length === 0">
        <p class="writing-list__hint" data-testid="writing-reviews-empty">
          还没有批改记录，去真题模拟写一篇再来提交吧
        </p>
        <div class="writing-list__actions">
          <RouterLink
            class="writing-list__link"
            :to="ROUTES.STUDENT_PRACTICE"
            data-testid="writing-reviews-go-practice"
          >
            去真题模拟
          </RouterLink>
        </div>
      </template>
      <ul v-else class="writing-list__records" data-testid="writing-review-list">
        <li v-for="item in items" :key="item.id" class="writing-list__record">
          <RouterLink
            class="writing-list__item"
            :to="writingReviewDetailPath(item.id)"
            data-testid="writing-review-item"
          >
            <div class="writing-list__main">
              <strong class="writing-list__title">{{ writingTaskTypeLabel(item.taskType) }}</strong>
              <p class="writing-list__meta">
                {{ item.version > 1 ? `第 ${item.version} 版 · ` : '' }}{{ item.wordCount }} 词 ·
                提交时间：{{ formatDateTime(item.createdAt) }}
              </p>
            </div>
            <div class="writing-list__stats">
              <span class="writing-list__status" :class="statusTone(item.status)">
                {{ writingStatusLabel(item.status) }}
              </span>
              <span
                v-if="item.status === 'COMPLETED' && item.overallEstimate !== null"
                class="writing-list__score"
                data-testid="writing-review-score"
              >
                预估 {{ formatEstimate(item.overallEstimate) }} 分
              </span>
            </div>
          </RouterLink>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.writing-list {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 52rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.writing-list__header {
  display: grid;
  gap: 0.4rem;
}

.writing-list__subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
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

.writing-list__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.writing-list__error {
  margin: 0;
  padding: 0.75rem 1rem;
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
}

.writing-list__records {
  display: grid;
  gap: 0.85rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.writing-list__item {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 1rem;
  color: inherit;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  text-decoration: none;
}

.writing-list__item:hover {
  border-color: var(--color-primary);
  text-decoration: none;
}

.writing-list__main {
  display: grid;
  gap: 0.25rem;
}

.writing-list__title {
  font-size: 1rem;
}

.writing-list__meta {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.writing-list__stats {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.85rem;
  align-items: center;
}

.writing-list__status {
  padding: 0.2rem 0.6rem;
  border-radius: 999px;
  font-size: 0.82rem;
  font-weight: 700;
}

.writing-list__status--pending {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.writing-list__status--done {
  color: var(--color-success);
  background: var(--color-success-soft);
}

.writing-list__status--failed {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.writing-list__score {
  color: var(--color-text);
  font-size: 0.92rem;
  font-weight: 700;
}

.writing-list__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
}

.writing-list__link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.65rem 1.1rem;
  color: #ffffff;
  font-weight: 600;
  text-decoration: none;
  background: var(--color-primary);
  border-radius: var(--radius-sm);
}

.writing-list__link:hover {
  color: #ffffff;
  background: var(--color-primary-hover);
  text-decoration: none;
}
</style>
