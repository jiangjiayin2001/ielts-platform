<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import { fetchPracticeHistory, type PracticeHistoryItem } from '../api/practice'
import { ROUTES } from '../constants/routes'
import { skillLabel } from '../constants/practice'
import { formatDateTime, formatElapsedSeconds } from '../utils/format'

const HISTORY_LIMIT = 20
const items = ref<PracticeHistoryItem[]>([])
const isLoading = ref(false)
const errorMessage = ref('')

function resolveErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return '操作没成功，请稍后再试'
}

function historyTitle(item: PracticeHistoryItem): string {
  const paperTitle = item.paperTitle?.trim()
  if (item.paperId && paperTitle) return `整卷 · ${paperTitle}`
  return item.questionSetTitle
}

async function loadHistory() {
  isLoading.value = true
  errorMessage.value = ''
  try {
    items.value = (await fetchPracticeHistory(HISTORY_LIMIT)).items
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

onMounted(loadHistory)
</script>

<template>
  <main class="practice">
    <header class="practice__header">
      <p class="auth-eyebrow">历史成绩</p>
      <h1 class="auth-title">练习历史</h1>
    </header>

    <section class="home-card" aria-labelledby="history-title">
      <h2 id="history-title" class="home-card__title">历史成绩</h2>

      <p v-if="isLoading" class="practice__hint">加载中…</p>
      <p
        v-else-if="errorMessage"
        class="practice__error"
        role="alert"
        data-testid="practice-history-error"
      >
        {{ errorMessage }}
      </p>
      <p v-else-if="items.length === 0" class="practice__hint" data-testid="practice-history-empty">
        还没有练习记录，先去练一组
      </p>
      <ul v-else class="practice__records" data-testid="practice-history-list">
        <li
          v-for="item in items"
          :key="item.sessionId"
          class="practice__record"
          data-testid="practice-history-item"
        >
          <div class="practice__record-main">
            <strong>{{ historyTitle(item) }}</strong>
            <p class="practice__meta">
              <template v-if="item.skill">{{ skillLabel(item.skill) }} · </template>
              提交时间：{{ formatDateTime(item.submittedAt) }}
            </p>
          </div>
          <div class="practice__record-stats">
            <span v-if="item.scorePercent === null" class="practice__score">待评分</span>
            <template v-else>
              <span class="practice__score">
                得分 {{ item.correctCount }} / {{ item.totalQuestions }}
              </span>
              <span class="practice__meta">正确率 {{ item.scorePercent }}%</span>
            </template>
            <span class="practice__meta">用时 {{ formatElapsedSeconds(item.elapsedSeconds) }}</span>
          </div>
        </li>
      </ul>

      <div class="practice__actions">
        <RouterLink
          class="practice__link"
          :to="ROUTES.STUDENT_PRACTICE"
          data-testid="practice-history-again"
        >
          再练一组
        </RouterLink>
      </div>
    </section>
  </main>
</template>

<style scoped>
.practice {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 52rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.practice__header {
  display: grid;
  gap: 0.4rem;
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

.practice__records {
  display: grid;
  gap: 0.85rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.practice__record {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.practice__record-main {
  display: grid;
  gap: 0.25rem;
}

.practice__record-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem 1rem;
  align-items: baseline;
}

.practice__record-stats .practice__meta {
  margin: 0;
}

.practice__score {
  font-weight: 600;
}

.practice__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.practice__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.practice__error {
  margin: 0;
  padding: 0.75rem 1rem;
  color: var(--color-danger, #b42318);
  background: var(--color-danger-surface, #fef3f2);
  border: 1px solid var(--color-danger-border, #fecdca);
  border-radius: var(--radius-md);
}

.practice__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
}

.practice__link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.65rem 1rem;
  color: var(--color-on-accent, #fff);
  font-weight: 600;
  text-decoration: none;
  background: var(--color-accent, #4f46e5);
  border-radius: var(--radius-md);
}

.practice__link:hover {
  background: var(--color-accent-strong, #4338ca);
}
</style>
