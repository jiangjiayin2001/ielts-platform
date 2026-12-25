<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { ReviewResult, VocabularyItem, VocabularyProgressData } from '../api/types'
import {
  addVocabularyFavorite,
  getTodayVocabulary,
  getVocabularyNotebook,
  getVocabularyProgress,
  listVocabularyFavorites,
  removeVocabularyFavorite,
  reviewVocabularyWord,
} from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { isSpeechSupported, speakEnglishWord } from '../utils/speech'

const BATCH_LIMIT = 20

const items = ref<VocabularyItem[]>([])
const currentIndex = ref(0)
const revealed = ref(false)
const progress = ref<VocabularyProgressData>({
  totalWords: 0,
  learningCount: 0,
  masteredCount: 0,
  dueCount: 0,
  todayReviewedCount: 0,
})
const isLoading = ref(true)
const loadError = ref('')
const isSubmitting = ref(false)
const pendingResult = ref<ReviewResult | null>(null)
const actionError = ref('')
const favoritePending = ref(false)
const favoriteCount = ref(0)
const notebookCount = ref(0)

const currentWord = computed<VocabularyItem | null>(() => items.value[currentIndex.value] ?? null)
const totalCount = computed(() => items.value.length)
const isFinished = computed(
  () => !isLoading.value && !loadError.value && currentIndex.value >= items.value.length,
)
const canSpeak = computed(() => isSpeechSupported())

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function refreshProgress(): Promise<void> {
  try {
    progress.value = await getVocabularyProgress()
  } catch {
    // 统计刷新失败不打断背单词流程，下一次操作会再次刷新。
  }
}

async function refreshCounts(): Promise<void> {
  try {
    const [favorites, notebook] = await Promise.all([
      listVocabularyFavorites(1),
      getVocabularyNotebook(1),
    ])
    favoriteCount.value = favorites.total
    notebookCount.value = notebook.total
  } catch {
    // 计数只是辅助信息，失败时保留上一次的数字。
  }
}

async function loadBatch(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  actionError.value = ''
  try {
    const data = await getTodayVocabulary(BATCH_LIMIT)
    items.value = data.items ?? []
    currentIndex.value = 0
    revealed.value = false
    await Promise.all([refreshProgress(), refreshCounts()])
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function reveal(): void {
  if (!currentWord.value || isSubmitting.value) return
  revealed.value = true
}

async function submitReview(result: ReviewResult): Promise<void> {
  const word = currentWord.value
  if (!word || isSubmitting.value) return
  isSubmitting.value = true
  pendingResult.value = result
  actionError.value = ''
  try {
    await reviewVocabularyWord(word.wordId, result)
    currentIndex.value += 1
    revealed.value = false
    await Promise.all([refreshProgress(), refreshCounts()])
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    isSubmitting.value = false
    pendingResult.value = null
  }
}

async function toggleFavorite(): Promise<void> {
  const word = currentWord.value
  if (!word || favoritePending.value) return
  const previous = word.favorited
  word.favorited = !previous
  favoritePending.value = true
  actionError.value = ''
  try {
    if (word.favorited) {
      await addVocabularyFavorite(word.wordId)
    } else {
      await removeVocabularyFavorite(word.wordId)
    }
    await refreshCounts()
  } catch (error) {
    word.favorited = previous
    actionError.value = toErrorMessage(error)
  } finally {
    favoritePending.value = false
  }
}

function speakCurrentWord(): void {
  const word = currentWord.value
  if (!word) return
  speakEnglishWord(word.word)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.repeat) return
  const target = event.target as HTMLElement | null
  if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return
  if (event.code === 'Space' || event.key === ' ') {
    if (!currentWord.value || isFinished.value) return
    event.preventDefault()
    if (!revealed.value) reveal()
    return
  }
  if (!revealed.value || !currentWord.value) return
  if (event.key === '1') {
    event.preventDefault()
    void submitReview('KNOWN')
  } else if (event.key === '2') {
    event.preventDefault()
    void submitReview('UNSURE')
  } else if (event.key === '3') {
    event.preventDefault()
    void submitReview('FORGOT')
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  void loadBatch()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <main class="vocab-page">
    <header class="vocab-page__header">
      <p class="auth-eyebrow">学员空间</p>
      <h1 class="auth-title">背单词</h1>
      <p class="vocab-page__subtitle">每天一组雅思核心词，按记忆规律自动安排复习。</p>
    </header>

    <section class="vocab-stats" aria-label="学习统计" data-testid="vocab-stats">
      <article class="vocab-stat">
        <p class="vocab-stat__label">待复习</p>
        <p class="vocab-stat__value" data-testid="stat-due">{{ progress.dueCount }}</p>
      </article>
      <article class="vocab-stat">
        <p class="vocab-stat__label">今日已背</p>
        <p class="vocab-stat__value" data-testid="stat-today">
          {{ progress.todayReviewedCount }}
        </p>
      </article>
      <article class="vocab-stat">
        <p class="vocab-stat__label">已掌握</p>
        <p class="vocab-stat__value" data-testid="stat-mastered">{{ progress.masteredCount }}</p>
      </article>
      <RouterLink
        class="vocab-stats__link"
        :to="ROUTES.STUDENT_VOCABULARY_NOTEBOOK"
        data-testid="vocab-notebook-link"
      >
        已收藏 {{ favoriteCount }} 个 · 生词本 {{ notebookCount }} 个
      </RouterLink>
    </section>

    <section class="vocab-stage" aria-label="单词卡">
      <div v-if="isLoading" class="vocab-state" role="status" data-testid="vocab-loading">
        正在准备今天的单词…
      </div>

      <div
        v-else-if="loadError"
        class="vocab-state vocab-state--error"
        role="alert"
        data-testid="vocab-error"
      >
        <p class="vocab-state__text">{{ loadError }}</p>
        <AppButton
          type="button"
          variant="secondary"
          class="vocab-inline-button"
          data-testid="vocab-retry"
          @click="loadBatch"
        >
          重试
        </AppButton>
      </div>

      <div v-else-if="isFinished" class="vocab-state" data-testid="vocab-finished">
        <p class="vocab-state__title">今日已背完，明天再来</p>
        <p class="vocab-state__text">按计划复习，记忆会更牢。</p>
        <AppButton
          type="button"
          class="vocab-inline-button"
          data-testid="vocab-next-batch"
          @click="loadBatch"
        >
          再来一组
        </AppButton>
      </div>

      <template v-else-if="currentWord">
        <article class="word-card" data-testid="word-card">
          <div class="word-card__tools">
            <button
              type="button"
              class="word-card__tool"
              :class="{ 'word-card__tool--active': currentWord.favorited }"
              :aria-pressed="currentWord.favorited ? 'true' : 'false'"
              :aria-label="currentWord.favorited ? '取消收藏这个单词' : '收藏这个单词'"
              :disabled="favoritePending"
              data-testid="favorite-toggle"
              @click="toggleFavorite"
            >
              <span aria-hidden="true">{{ currentWord.favorited ? '★' : '☆' }}</span>
              {{ currentWord.favorited ? '已收藏' : '收藏' }}
            </button>
            <button
              v-if="canSpeak"
              type="button"
              class="word-card__tool"
              :aria-label="`朗读单词 ${currentWord.word}`"
              data-testid="speak-button"
              @click="speakCurrentWord"
            >
              <span aria-hidden="true">🔊</span>
              朗读
            </button>
          </div>
          <p class="word-card__word" data-testid="word-text">{{ currentWord.word }}</p>
          <p v-if="currentWord.phonetic" class="word-card__phonetic" data-testid="word-phonetic">
            {{ currentWord.phonetic }}
          </p>
          <p v-if="currentWord.partOfSpeech" class="word-card__pos" data-testid="word-pos">
            {{ currentWord.partOfSpeech }}
          </p>

          <div v-if="!revealed" class="word-card__actions">
            <AppButton
              type="button"
              class="vocab-inline-button"
              data-testid="reveal-button"
              @click="reveal"
            >
              显示释义
            </AppButton>
            <p class="word-card__hint">按空格键也可以显示释义</p>
          </div>

          <div v-else class="word-card__details" data-testid="word-details">
            <p class="word-card__meaning-cn" data-testid="word-meaning-cn">
              {{ currentWord.meaningCn }}
            </p>
            <p
              v-if="currentWord.meaningEn"
              class="word-card__meaning-en"
              data-testid="word-meaning-en"
            >
              {{ currentWord.meaningEn }}
            </p>
            <div v-if="currentWord.exampleSentence" class="word-card__example">
              <p class="word-card__example-sentence" data-testid="word-example">
                {{ currentWord.exampleSentence }}
              </p>
              <p
                v-if="currentWord.exampleTranslation"
                class="word-card__example-translation"
                data-testid="word-example-translation"
              >
                {{ currentWord.exampleTranslation }}
              </p>
            </div>

            <div class="word-card__rate">
              <AppButton
                type="button"
                data-testid="review-known"
                :loading="pendingResult === 'KNOWN'"
                :disabled="isSubmitting"
                @click="submitReview('KNOWN')"
              >
                认识<span class="word-card__key" aria-hidden="true">1</span>
              </AppButton>
              <AppButton
                type="button"
                variant="secondary"
                data-testid="review-unsure"
                :loading="pendingResult === 'UNSURE'"
                :disabled="isSubmitting"
                @click="submitReview('UNSURE')"
              >
                不确定<span class="word-card__key" aria-hidden="true">2</span>
              </AppButton>
              <AppButton
                type="button"
                variant="secondary"
                data-testid="review-forgot"
                :loading="pendingResult === 'FORGOT'"
                :disabled="isSubmitting"
                @click="submitReview('FORGOT')"
              >
                忘了<span class="word-card__key" aria-hidden="true">3</span>
              </AppButton>
            </div>
          </div>
        </article>
        <p
          v-if="actionError"
          class="form-alert vocab-action-error"
          role="alert"
          data-testid="vocab-action-error"
        >
          {{ actionError }}
        </p>
      </template>
    </section>

    <p
      v-if="!isLoading && !loadError && !isFinished"
      class="vocab-progress"
      data-testid="vocab-progress"
    >
      第 {{ currentIndex + 1 }} / {{ totalCount }}
    </p>
  </main>
</template>

<style scoped>
.vocab-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.vocab-page__header {
  text-align: center;
}

.vocab-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.vocab-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.9rem;
}

.vocab-stats__link {
  grid-column: 1 / -1;
  justify-self: center;
  color: var(--color-primary);
  font-size: 0.92rem;
  font-weight: 600;
  text-decoration: none;
}

.vocab-stats__link:hover {
  text-decoration: underline;
}

.vocab-stat {
  padding: 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  text-align: center;
}

.vocab-stat__label {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.85rem;
  font-weight: 600;
}

.vocab-stat__value {
  margin: 0.35rem 0 0;
  color: var(--color-primary);
  font-size: 1.7rem;
  font-weight: 700;
}

.vocab-stage {
  display: grid;
  min-height: 22rem;
  place-items: center;
}

.vocab-state {
  display: grid;
  gap: 0.9rem;
  justify-items: center;
  width: min(100%, 30rem);
  padding: 2rem 1.5rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  color: var(--color-text-muted);
  text-align: center;
}

.vocab-state--error {
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.vocab-state__title {
  margin: 0;
  color: var(--color-success);
  font-size: 1.25rem;
  font-weight: 700;
}

.vocab-state__text {
  margin: 0;
  line-height: 1.6;
}

.vocab-inline-button {
  width: auto;
  padding: 0.55rem 1.4rem;
}

.word-card {
  position: relative;
  display: grid;
  gap: 0.65rem;
  justify-items: center;
  width: min(100%, 36rem);
  padding: clamp(1.5rem, 4vw, 2.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  text-align: center;
}

.word-card__tools {
  position: absolute;
  top: 0.9rem;
  right: 0.9rem;
  display: flex;
  gap: 0.4rem;
}

.word-card__tool {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0.35rem 0.7rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.word-card__tool:hover:not(:disabled) {
  background: var(--color-surface-muted);
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.word-card__tool:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}

.word-card__tool--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.vocab-action-error {
  width: min(100%, 36rem);
}

.word-card__word {
  margin: 0;
  font-size: clamp(2rem, 6vw, 3rem);
  font-weight: 700;
  letter-spacing: -0.02em;
}

.word-card__phonetic {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 1rem;
}

.word-card__pos {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.92rem;
  font-weight: 600;
}

.word-card__actions {
  display: grid;
  gap: 0.6rem;
  justify-items: center;
  margin-top: 0.75rem;
}

.word-card__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.word-card__details {
  display: grid;
  gap: 0.85rem;
  width: 100%;
  margin-top: 0.5rem;
}

.word-card__meaning-cn {
  margin: 0;
  font-size: 1.15rem;
  font-weight: 700;
}

.word-card__meaning-en {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.word-card__example {
  display: grid;
  gap: 0.35rem;
  padding: 0.85rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  text-align: left;
}

.word-card__example-sentence {
  margin: 0;
  font-size: 0.95rem;
  line-height: 1.6;
}

.word-card__example-translation {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.word-card__rate {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.35rem;
}

.word-card__key {
  display: inline-grid;
  place-items: center;
  min-width: 1.3rem;
  height: 1.3rem;
  margin-left: 0.35rem;
  padding: 0 0.25rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-subtle);
  font-size: 0.72rem;
  font-weight: 700;
}

.vocab-progress {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
  font-weight: 600;
  text-align: right;
}

@media (max-width: 640px) {
  .vocab-stats {
    grid-template-columns: minmax(0, 1fr);
  }

  .word-card__rate {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
