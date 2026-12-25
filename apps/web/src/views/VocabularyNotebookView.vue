<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { VocabularyNotebookItem } from '../api/types'
import { getVocabularyNotebook, removeVocabularyFavorite } from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { formatDateTime } from '../utils/format'
import { isSpeechSupported, speakEnglishWord } from '../utils/speech'

type NotebookFilter = 'ALL' | 'FAVORITE' | 'FORGOT'

const FILTERS: { value: NotebookFilter; label: string }[] = [
  { value: 'ALL', label: '全部' },
  { value: 'FAVORITE', label: '收藏' },
  { value: 'FORGOT', label: '忘了' },
]

const items = ref<VocabularyNotebookItem[]>([])
const filter = ref<NotebookFilter>('ALL')
const isLoading = ref(true)
const loadError = ref('')
const actionError = ref('')
const pendingWordId = ref('')
const canSpeak = computed(() => isSpeechSupported())

const filteredItems = computed<VocabularyNotebookItem[]>(() => {
  if (filter.value === 'ALL') return items.value
  return items.value.filter((item) => item.source === filter.value)
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function sourceLabel(item: VocabularyNotebookItem): string {
  return item.source === 'FAVORITE' ? '收藏' : '忘了'
}

function masteryLabel(item: VocabularyNotebookItem): string {
  if (item.mastery === 'MASTERED') return '已掌握'
  if (item.mastery === 'LEARNING') return '学习中'
  return '未学'
}

async function loadNotebook(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  actionError.value = ''
  try {
    const data = await getVocabularyNotebook(200)
    items.value = data.items ?? []
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function cancelFavorite(item: VocabularyNotebookItem): Promise<void> {
  if (item.source !== 'FAVORITE' || pendingWordId.value) return
  pendingWordId.value = item.wordId
  actionError.value = ''
  try {
    await removeVocabularyFavorite(item.wordId)
    items.value = items.value.filter((entry) => entry.wordId !== item.wordId)
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    pendingWordId.value = ''
  }
}

function speak(item: VocabularyNotebookItem): void {
  speakEnglishWord(item.word)
}

onMounted(() => {
  void loadNotebook()
})
</script>

<template>
  <main class="notebook-page">
    <header class="notebook-page__header">
      <p class="auth-eyebrow">学员空间</p>
      <h1 class="auth-title">生词本</h1>
      <p class="notebook-page__subtitle">收藏的词和最近标记为「忘了」的词都会出现在这里。</p>
    </header>

    <div class="notebook-tabs" role="tablist" aria-label="生词本分类">
      <button
        v-for="tab in FILTERS"
        :key="tab.value"
        type="button"
        role="tab"
        class="notebook-tab"
        :class="{ 'notebook-tab--active': filter === tab.value }"
        :aria-selected="filter === tab.value ? 'true' : 'false'"
        :data-testid="`notebook-filter-${tab.value}`"
        @click="filter = tab.value"
      >
        {{ tab.label }}
      </button>
    </div>

    <p v-if="actionError" class="form-alert" role="alert" data-testid="notebook-action-error">
      {{ actionError }}
    </p>

    <section class="notebook-stage" aria-label="生词本列表">
      <div v-if="isLoading" class="notebook-state" role="status" data-testid="notebook-loading">
        正在加载生词本…
      </div>

      <div
        v-else-if="loadError"
        class="notebook-state notebook-state--error"
        role="alert"
        data-testid="notebook-error"
      >
        <p class="notebook-state__text">{{ loadError }}</p>
        <AppButton
          type="button"
          variant="secondary"
          class="notebook-inline-button"
          data-testid="notebook-retry"
          @click="loadNotebook"
        >
          重试
        </AppButton>
      </div>

      <div
        v-else-if="filteredItems.length === 0"
        class="notebook-state"
        data-testid="notebook-empty"
      >
        <p class="notebook-state__text">
          {{
            items.length === 0
              ? '还没有生词，去背单词时点星标或标记忘了就会出现在这里'
              : '这个分类下还没有单词'
          }}
        </p>
        <RouterLink
          class="notebook-empty__action"
          :to="ROUTES.STUDENT_VOCABULARY"
          data-testid="notebook-go-vocabulary"
        >
          去背单词
        </RouterLink>
      </div>

      <ul v-else class="notebook-list" data-testid="notebook-list">
        <li
          v-for="item in filteredItems"
          :key="item.wordId"
          class="notebook-item"
          :data-testid="`notebook-item-${item.wordId}`"
        >
          <div class="notebook-item__main">
            <div class="notebook-item__title-row">
              <h2 class="notebook-item__word">{{ item.word }}</h2>
              <span
                class="notebook-item__source"
                :class="{ 'notebook-item__source--forgot': item.source === 'FORGOT' }"
              >
                来源：{{ sourceLabel(item) }}
              </span>
              <span
                class="notebook-item__mastery"
                :class="{
                  'notebook-item__mastery--learning': item.mastery === 'LEARNING',
                  'notebook-item__mastery--mastered': item.mastery === 'MASTERED',
                }"
                :data-testid="`notebook-mastery-${item.wordId}`"
              >
                {{ masteryLabel(item) }}
              </span>
            </div>
            <p v-if="item.phonetic" class="notebook-item__phonetic">{{ item.phonetic }}</p>
            <p class="notebook-item__meaning">{{ item.meaningZh }}</p>
            <p class="notebook-item__meta">
              阶段 {{ item.stage }} / 5 · 最近学习 {{ formatDateTime(item.lastReviewedAt) }}
            </p>
          </div>

          <div class="notebook-item__actions">
            <button
              v-if="canSpeak"
              type="button"
              class="notebook-item__button"
              :aria-label="`朗读单词 ${item.word}`"
              :data-testid="`notebook-speak-${item.wordId}`"
              @click="speak(item)"
            >
              朗读
            </button>
            <button
              v-if="item.source === 'FAVORITE'"
              type="button"
              class="notebook-item__button notebook-item__button--danger"
              :disabled="pendingWordId === item.wordId"
              :aria-label="`取消收藏 ${item.word}`"
              :data-testid="`notebook-unfavorite-${item.wordId}`"
              @click="cancelFavorite(item)"
            >
              取消收藏
            </button>
          </div>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.notebook-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.notebook-page__header {
  text-align: center;
}

.notebook-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.notebook-tabs {
  display: flex;
  justify-content: center;
  gap: 0.5rem;
}

.notebook-tab {
  padding: 0.5rem 1.1rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.92rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-tab:hover {
  color: var(--color-primary);
  background: var(--color-surface-muted);
}

.notebook-tab--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.notebook-stage {
  display: grid;
  gap: 0.9rem;
  min-height: 15rem;
}

.notebook-state {
  display: grid;
  gap: 0.9rem;
  justify-items: center;
  width: min(100%, 32rem);
  margin: 0 auto;
  padding: 2rem 1.5rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  text-align: center;
}

.notebook-state--error {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
}

.notebook-state__text {
  margin: 0;
  line-height: 1.6;
}

.notebook-inline-button {
  width: auto;
  padding: 0.55rem 1.4rem;
}

.notebook-empty__action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.7rem 1.4rem;
  color: var(--color-surface);
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
  font-weight: 600;
  text-decoration: none;
}

.notebook-empty__action:hover {
  color: var(--color-surface);
  background: var(--color-primary-hover);
}

.notebook-list {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.notebook-item {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 1rem 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.notebook-item__title-row {
  display: flex;
  gap: 0.5rem;
  align-items: center;
}

.notebook-item__word {
  margin: 0;
  font-size: 1.2rem;
  font-weight: 700;
}

.notebook-item__source {
  padding: 0.1rem 0.5rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
}

.notebook-item__source--forgot {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.notebook-item__mastery {
  padding: 0.1rem 0.5rem;
  color: var(--color-text-subtle);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
}

.notebook-item__mastery--learning {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.notebook-item__mastery--mastered {
  color: var(--color-success);
  background: var(--color-success-soft);
}

.notebook-item__phonetic {
  margin: 0.2rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.notebook-item__meaning {
  margin: 0.25rem 0 0;
  font-weight: 600;
}

.notebook-item__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.notebook-item__actions {
  display: flex;
  gap: 0.5rem;
}

.notebook-item__button {
  padding: 0.4rem 0.8rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-item__button:hover:not(:disabled) {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.notebook-item__button--danger:hover:not(:disabled) {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
}

.notebook-item__button:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}

@media (max-width: 640px) {
  .notebook-item {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
