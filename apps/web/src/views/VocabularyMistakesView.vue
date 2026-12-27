<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type {
  VocabularyDiagnosisData,
  VocabularyMistakeItem,
  VocabularyMistakeListData,
} from '../api/types'
import { getVocabularyDiagnosis, getVocabularyMistakes } from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { formatDateTime } from '../utils/format'
import { playWordPronunciation } from '../utils/pronunciation'

const mistakes = ref<VocabularyMistakeListData>({ items: [], total: 0, clearedCount: 0 })
const diagnosis = ref<VocabularyDiagnosisData | null>(null)
const isLoading = ref(true)
const loadError = ref('')

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadAll(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    const [mistakeData, diagnosisData] = await Promise.all([
      getVocabularyMistakes(200),
      getVocabularyDiagnosis(),
    ])
    mistakes.value = mistakeData
    diagnosis.value = diagnosisData
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function speak(item: VocabularyMistakeItem): void {
  playWordPronunciation({ word: item.word })
}

function remainingToClear(item: VocabularyMistakeItem): number {
  return Math.max(1, 2 - item.correctStreak)
}

function accuracyText(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `${value}%`
}

onMounted(() => {
  void loadAll()
})
</script>

<template>
  <main class="mistakes-page" data-testid="mistakes-page">
    <header class="mistakes-page__header">
      <p class="auth-eyebrow">学员空间</p>
      <h1 class="auth-title">错词本</h1>
      <p class="mistakes-page__subtitle">
        答错过的词会自动进来，之后连续答对 2 次就移出；错得越多的词越靠前。
      </p>
    </header>

    <div class="mistakes-actions">
      <RouterLink
        v-if="mistakes.total > 0"
        class="mistakes-actions__primary"
        :to="ROUTES.STUDENT_VOCABULARY_MISTAKES_PRACTICE"
        data-testid="mistakes-practice-link"
      >
        重练错词（{{ mistakes.total }}）
      </RouterLink>
      <RouterLink
        class="mistakes-actions__link"
        :to="ROUTES.STUDENT_VOCABULARY"
        data-testid="mistakes-study-link"
      >
        去背单词
      </RouterLink>
      <RouterLink
        class="mistakes-actions__link"
        :to="ROUTES.STUDENT_VOCABULARY_NOTEBOOK"
        data-testid="mistakes-notebook-link"
      >
        生词本
      </RouterLink>
      <RouterLink
        class="mistakes-actions__link"
        :to="ROUTES.STUDENT_VOCABULARY_REPORT"
        data-testid="mistakes-report-link"
      >
        学习报告
      </RouterLink>
    </div>

    <div v-if="isLoading" class="mistakes-state" role="status" data-testid="mistakes-loading">
      正在整理错词本…
    </div>

    <div
      v-else-if="loadError"
      class="mistakes-state mistakes-state--error"
      role="alert"
      data-testid="mistakes-error"
    >
      <p class="mistakes-state__text">{{ loadError }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="mistakes-inline-button"
        data-testid="mistakes-retry"
        @click="loadAll"
      >
        重试
      </AppButton>
    </div>

    <template v-else>
      <section
        v-if="diagnosis"
        class="diagnosis-panel"
        aria-label="薄弱词诊断"
        data-testid="mistakes-diagnosis"
      >
        <div class="diagnosis-panel__head">
          <h2 class="diagnosis-panel__title">薄弱词诊断</h2>
          <span class="diagnosis-panel__hint">按近 30 天的作答与错词情况统计</span>
        </div>

        <div class="diagnosis-panel__stats">
          <article class="diagnosis-stat">
            <p class="diagnosis-stat__label">错词本</p>
            <p class="diagnosis-stat__value" data-testid="diagnosis-active-mistakes">
              {{ diagnosis.activeMistakes }}
            </p>
          </article>
          <article class="diagnosis-stat">
            <p class="diagnosis-stat__label">已移出</p>
            <p class="diagnosis-stat__value" data-testid="diagnosis-cleared-mistakes">
              {{ diagnosis.clearedMistakes }}
            </p>
          </article>
          <article class="diagnosis-stat">
            <p class="diagnosis-stat__label">近 30 天正确率</p>
            <p class="diagnosis-stat__value" data-testid="diagnosis-accuracy">
              {{ accuracyText(diagnosis.accuracyPercent) }}
            </p>
            <p class="diagnosis-stat__sub">
              {{
                diagnosis.attempts > 0
                  ? `答对 ${diagnosis.correctAnswers} / 作答 ${diagnosis.attempts} 次`
                  : '近 30 天还没有作答记录'
              }}
            </p>
          </article>
        </div>

        <div class="diagnosis-panel__block">
          <h3 class="diagnosis-panel__subtitle">薄弱话题</h3>
          <ul
            v-if="diagnosis.weakTags.length > 0"
            class="weak-tags"
            data-testid="diagnosis-weak-tags"
          >
            <li
              v-for="(tag, index) in diagnosis.weakTags"
              :key="tag.tag"
              class="weak-tags__item"
              :data-testid="`diagnosis-weak-tag-${index}`"
            >
              <div class="weak-tags__row">
                <span class="weak-tags__name">{{ tag.tag }}</span>
                <span
                  class="weak-tags__accuracy"
                  :class="{ 'weak-tags__accuracy--low': tag.wrongAnswers > 0 }"
                >
                  正确率 {{ accuracyText(tag.accuracyPercent) }}
                </span>
              </div>
              <p class="weak-tags__meta">
                错词 {{ tag.wrongWords }} 个 · 近 30 天答错 {{ tag.wrongAnswers }} 次 / 作答
                {{ tag.attempts }} 次 · 已学 {{ tag.learned }} / {{ tag.totalWords }} 词
              </p>
            </li>
          </ul>
          <p v-else class="diagnosis-panel__empty" data-testid="diagnosis-weak-empty">
            近 30 天还没有明显的薄弱话题，继续保持。
          </p>
        </div>
      </section>

      <section class="mistakes-stage" aria-label="错词列表">
        <div class="mistakes-stage__head">
          <h2 class="mistakes-stage__title">待消灭的错词</h2>
          <span class="mistakes-stage__count" data-testid="mistakes-total">
            共 {{ mistakes.total }} 个
          </span>
        </div>

        <div v-if="mistakes.items.length === 0" class="mistakes-state" data-testid="mistakes-empty">
          <p class="mistakes-state__text">
            错词本空空的，去背单词吧；答错的词会自动进来，连续答对 2 次就移出。
          </p>
          <RouterLink
            class="mistakes-empty__action"
            :to="ROUTES.STUDENT_VOCABULARY"
            data-testid="mistakes-go-vocabulary"
          >
            去背单词
          </RouterLink>
        </div>

        <ul v-else class="mistakes-list" data-testid="mistakes-list">
          <li
            v-for="item in mistakes.items"
            :key="item.wordId"
            class="mistakes-item"
            :data-testid="`mistakes-item-${item.wordId}`"
          >
            <div class="mistakes-item__main">
              <div class="mistakes-item__title-row">
                <img
                  v-if="item.illustrationUrl"
                  class="mistakes-item__illustration"
                  :src="item.illustrationUrl"
                  alt=""
                  :data-testid="`mistakes-illustration-${item.wordId}`"
                />
                <h3 class="mistakes-item__word">{{ item.word }}</h3>
                <button
                  type="button"
                  class="mistakes-item__speak"
                  :aria-label="`朗读单词 ${item.word}`"
                  :data-testid="`mistakes-speak-${item.wordId}`"
                  @click="speak(item)"
                >
                  🔊
                </button>
                <span class="mistakes-item__badge" data-testid="mistakes-wrong-count">
                  错过 {{ item.wrongCount }} 次
                </span>
                <span v-for="name in item.tags" :key="name" class="mistakes-item__tag">
                  {{ name }}
                </span>
              </div>
              <p v-if="item.phonetic" class="mistakes-item__phonetic">{{ item.phonetic }}</p>
              <p class="mistakes-item__meaning">{{ item.meaningZh }}</p>
              <p v-if="item.meaningEn" class="mistakes-item__definition">{{ item.meaningEn }}</p>
              <p v-if="item.collocation" class="mistakes-item__collocation">
                <span class="mistakes-item__label">搭配</span>{{ item.collocation }}
              </p>
              <p v-if="item.exampleSentence" class="mistakes-item__example">
                {{ item.exampleSentence }}
              </p>
              <p v-if="item.exampleTranslation" class="mistakes-item__example-cn">
                {{ item.exampleTranslation }}
              </p>
            </div>
            <p class="mistakes-item__meta">
              <span v-if="item.lastWrongAt">最近答错 {{ formatDateTime(item.lastWrongAt) }}</span>
              <span>再连续答对 {{ remainingToClear(item) }} 次移出</span>
            </p>
          </li>
        </ul>
      </section>
    </template>
  </main>
</template>

<style scoped>
.mistakes-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.mistakes-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.mistakes-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
  align-items: center;
}

.mistakes-actions__primary,
.mistakes-actions__link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.55rem 1.05rem;
  border-radius: 999px;
  font-size: 0.9rem;
  font-weight: 650;
  text-decoration: none;
  transition:
    border-color 0.16s ease,
    box-shadow 0.16s ease,
    transform 0.16s ease;
}

.mistakes-actions__primary {
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #6366f1);
  box-shadow: 0 8px 20px rgb(59 130 246 / 28%);
}

.mistakes-actions__primary:hover {
  transform: translateY(-1px);
}

.mistakes-actions__link {
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
}

.mistakes-actions__link:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.mistakes-state {
  display: grid;
  gap: 0.75rem;
  justify-items: center;
  padding: 2rem 1.5rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  text-align: center;
}

.mistakes-state--error {
  color: var(--color-danger);
}

.mistakes-state__text {
  margin: 0;
}

.mistakes-inline-button {
  width: auto;
}

.mistakes-empty__action {
  display: inline-flex;
  padding: 0.55rem 1.1rem;
  color: #fff;
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  font-weight: 600;
  text-decoration: none;
}

.diagnosis-panel {
  display: grid;
  gap: 1rem;
  padding: 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.diagnosis-panel__head {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.9rem;
  align-items: baseline;
}

.diagnosis-panel__title {
  margin: 0;
  font-size: 1.05rem;
}

.diagnosis-panel__hint {
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.diagnosis-panel__stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
}

.diagnosis-stat {
  padding: 0.85rem 0.9rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
}

.diagnosis-stat__label {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.8rem;
}

.diagnosis-stat__value {
  margin: 0.25rem 0 0;
  font-size: 1.5rem;
  font-weight: 750;
  line-height: 1.1;
}

.diagnosis-stat__sub {
  margin: 0.3rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  line-height: 1.4;
}

.diagnosis-panel__subtitle {
  margin: 0 0 0.5rem;
  font-size: 0.9rem;
}

.diagnosis-panel__empty {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.weak-tags {
  display: grid;
  gap: 0.55rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.weak-tags__item {
  padding: 0.7rem 0.85rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
}

.weak-tags__row {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  align-items: baseline;
}

.weak-tags__name {
  font-weight: 700;
}

.weak-tags__accuracy {
  color: var(--color-text-muted);
  font-size: 0.85rem;
  font-weight: 650;
}

.weak-tags__accuracy--low {
  color: var(--color-danger);
}

.weak-tags__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  line-height: 1.5;
}

.mistakes-stage {
  display: grid;
  gap: 0.85rem;
}

.mistakes-stage__head {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  align-items: baseline;
}

.mistakes-stage__title {
  margin: 0;
  font-size: 1.05rem;
}

.mistakes-stage__count {
  color: var(--color-text-muted);
  font-size: 0.85rem;
}

.mistakes-list {
  display: grid;
  gap: 0.85rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.mistakes-item {
  display: grid;
  gap: 0.6rem;
  padding: 1.05rem 1.15rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.mistakes-item__main {
  display: grid;
  gap: 0.35rem;
}

.mistakes-item__title-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
  align-items: center;
}

.mistakes-item__word {
  margin: 0;
  font-size: 1.25rem;
  font-weight: 750;
}

/* 具体名词才有的小配图，跟在词前当记忆锚点；抽象词不渲染节点。 */
.mistakes-item__illustration {
  flex: 0 0 auto;
  width: 1.9rem;
  height: 1.9rem;
  object-fit: contain;
  padding: 0.1rem;
  background: #f8f4ea;
  border-radius: 8px;
}

.mistakes-item__speak {
  padding: 0.2rem 0.45rem;
  background: var(--color-surface-muted);
  border: none;
  border-radius: 999px;
  cursor: pointer;
}

.mistakes-item__badge {
  padding: 0.18rem 0.55rem;
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 650;
}

.mistakes-item__tag {
  padding: 0.18rem 0.55rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.78rem;
}

.mistakes-item__phonetic {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.mistakes-item__meaning {
  margin: 0;
  font-weight: 600;
}

.mistakes-item__definition,
.mistakes-item__example-cn {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.mistakes-item__collocation {
  margin: 0.15rem 0 0;
  font-size: 0.88rem;
}

.mistakes-item__label {
  margin-right: 0.4rem;
  color: var(--color-text-muted);
  font-size: 0.78rem;
}

.mistakes-item__example {
  margin: 0.2rem 0 0;
  padding-left: 0.65rem;
  border-left: 3px solid var(--color-border-strong);
  font-size: 0.9rem;
  line-height: 1.55;
}

.mistakes-item__meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 0.4rem 0.9rem;
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

@media (width <= 640px) {
  .diagnosis-panel__stats {
    grid-template-columns: 1fr;
  }
}
</style>
