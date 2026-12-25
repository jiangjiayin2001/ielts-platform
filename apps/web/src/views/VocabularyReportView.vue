<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { VocabularyReportData, VocabularyReportPeriod } from '../api/types'
import { getVocabularyReport } from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'

const MAX_OFFSET = 24

const period = ref<VocabularyReportPeriod>('week')
const offset = ref(0)
const report = ref<VocabularyReportData | null>(null)
const isLoading = ref(true)
const loadError = ref('')

const periodLabel = computed(() => (period.value === 'week' ? '周报' : '月报'))
const previousLabel = computed(() => (period.value === 'week' ? '上一周' : '上一月'))
const nextLabel = computed(() => (period.value === 'week' ? '下一周' : '下一月'))
const canGoBack = computed(() => offset.value < MAX_OFFSET)
const canGoForward = computed(() => offset.value > 0)
const isEmptyPeriod = computed(() => {
  const data = report.value
  if (!data) return false
  return data.totals.answers === 0 && data.totals.newWords === 0
})

const maxDailyValue = computed(() => {
  const daily = report.value?.daily ?? []
  return daily.reduce((max, day) => Math.max(max, day.answers, day.newWords), 0)
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadReport(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    report.value = await getVocabularyReport(period.value, offset.value)
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function selectPeriod(next: VocabularyReportPeriod): void {
  if (period.value === next) return
  period.value = next
  offset.value = 0
  void loadReport()
}

function goPrevious(): void {
  if (!canGoBack.value) return
  offset.value += 1
  void loadReport()
}

function goNext(): void {
  if (!canGoForward.value) return
  offset.value -= 1
  void loadReport()
}

function accuracyText(value: number | null | undefined): string {
  return value === null || value === undefined ? '暂无作答数据' : `${value}%`
}

function deltaText(current: number, previous: number): string {
  const diff = current - previous
  if (diff === 0) return '与上期持平'
  return diff > 0 ? `较上期 +${diff}` : `较上期 ${diff}`
}

function barHeight(day: { answers: number; newWords: number }): string {
  const max = maxDailyValue.value
  if (max <= 0) return '0%'
  const value = Math.max(day.answers, day.newWords)
  if (value <= 0) return '0%'
  return `${Math.max(6, Math.round((value / max) * 100))}%`
}

function dayLabel(date: string): string {
  return String(Number(date.slice(8, 10)))
}

onMounted(() => {
  void loadReport()
})
</script>

<template>
  <main class="report-page" data-testid="report-page">
    <header class="report-page__header">
      <p class="auth-eyebrow">学员空间</p>
      <h1 class="auth-title">学习报告</h1>
      <p class="report-page__subtitle">
        按周或按月看背单词的节奏：新学、答题、正确率和最需要补的词。
      </p>
    </header>

    <div class="report-toolbar">
      <div class="report-period" role="tablist" aria-label="报告周期">
        <button
          type="button"
          role="tab"
          class="report-period__tab"
          :class="{ 'report-period__tab--active': period === 'week' }"
          :aria-selected="period === 'week'"
          data-testid="report-period-week"
          @click="selectPeriod('week')"
        >
          周报
        </button>
        <button
          type="button"
          role="tab"
          class="report-period__tab"
          :class="{ 'report-period__tab--active': period === 'month' }"
          :aria-selected="period === 'month'"
          data-testid="report-period-month"
          @click="selectPeriod('month')"
        >
          月报
        </button>
      </div>

      <div class="report-nav">
        <button
          type="button"
          class="report-nav__button"
          :disabled="!canGoBack"
          data-testid="report-previous"
          @click="goPrevious"
        >
          ← {{ previousLabel }}
        </button>
        <button
          type="button"
          class="report-nav__button"
          :disabled="!canGoForward"
          data-testid="report-next"
          @click="goNext"
        >
          {{ nextLabel }} →
        </button>
      </div>
    </div>

    <div v-if="isLoading" class="report-state" role="status" data-testid="report-loading">
      正在生成{{ periodLabel }}…
    </div>

    <div
      v-else-if="loadError"
      class="report-state report-state--error"
      role="alert"
      data-testid="report-error"
    >
      <p class="report-state__text">{{ loadError }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="report-inline-button"
        data-testid="report-retry"
        @click="loadReport"
      >
        重试
      </AppButton>
    </div>

    <template v-else-if="report">
      <p class="report-range" data-testid="report-range">
        {{ report.startDate }} 至 {{ report.endDate }}
        <span v-if="report.offset > 0" class="report-range__badge">
          {{ report.offset }} {{ period === 'week' ? '周前' : '月前' }}
        </span>
      </p>

      <section class="report-totals" data-testid="report-totals">
        <article class="report-total-card">
          <p class="report-total-card__label">新学单词</p>
          <p class="report-total-card__value" data-testid="report-new-words">
            {{ report.totals.newWords }}
          </p>
          <p class="report-total-card__sub" data-testid="report-new-words-delta">
            {{ deltaText(report.totals.newWords, report.previous.newWords) }}
          </p>
        </article>
        <article class="report-total-card">
          <p class="report-total-card__label">答题次数</p>
          <p class="report-total-card__value" data-testid="report-answers">
            {{ report.totals.answers }}
          </p>
          <p class="report-total-card__sub" data-testid="report-accuracy">
            正确率 {{ accuracyText(report.totals.accuracyPercent) }}
          </p>
        </article>
        <article class="report-total-card">
          <p class="report-total-card__label">学习天数</p>
          <p class="report-total-card__value" data-testid="report-study-days">
            {{ report.totals.studyDays }}
          </p>
          <p class="report-total-card__sub">当前连续学习 {{ report.totals.streakDays }} 天</p>
        </article>
        <article class="report-total-card">
          <p class="report-total-card__label">累计已学</p>
          <p class="report-total-card__value" data-testid="report-learned-now">
            {{ report.totals.learnedNow }}
          </p>
          <p class="report-total-card__sub">已掌握 {{ report.totals.masteredNow }} 词</p>
        </article>
      </section>

      <section class="report-section" aria-label="每日学习量">
        <div class="report-section__head">
          <h2 class="report-section__title">每天的学习量</h2>
          <span class="report-section__hint">柱高按当天答题次数和新学单词里较多的那个显示</span>
        </div>
        <div class="report-daily" data-testid="report-daily-bars">
          <div
            v-for="day in report.daily"
            :key="day.date"
            class="report-daily__column"
            :title="`${day.date}：答题 ${day.answers} 次，新学 ${day.newWords} 词`"
          >
            <div class="report-daily__track">
              <div
                class="report-daily__bar"
                :class="{ 'report-daily__bar--empty': day.answers === 0 && day.newWords === 0 }"
                :style="{ height: barHeight(day) }"
                :data-testid="`report-daily-bar-${day.date}`"
              />
            </div>
            <span class="report-daily__label">{{ dayLabel(day.date) }}</span>
          </div>
        </div>
      </section>

      <section class="report-section" aria-label="本期薄弱话题">
        <h2 class="report-section__title">本期薄弱话题</h2>
        <ul
          v-if="report.weakTags.length > 0"
          class="report-tag-list"
          data-testid="report-weak-tags"
        >
          <li v-for="tag in report.weakTags" :key="tag.tag" class="report-tag-item">
            <span class="report-tag-item__name">{{ tag.tag }}</span>
            <span class="report-tag-item__meta">
              答错 {{ tag.wrongAnswers }} / 作答 {{ tag.attempts }} 次 · 正确率
              {{ accuracyText(tag.accuracyPercent) }}
            </span>
          </li>
        </ul>
        <p v-else class="report-section__empty" data-testid="report-weak-empty">
          本期没有明显薄弱的话题。
        </p>
      </section>

      <section class="report-section" aria-label="本期最易错单词">
        <h2 class="report-section__title">本期最易错单词</h2>
        <ol
          v-if="report.topWords.length > 0"
          class="report-word-list"
          data-testid="report-top-words"
        >
          <li v-for="item in report.topWords" :key="item.wordId" class="report-word-item">
            <div class="report-word-item__main">
              <span class="report-word-item__word">{{ item.word }}</span>
              <span class="report-word-item__meaning">{{ item.meaningZh }}</span>
            </div>
            <span class="report-word-item__count">答错 {{ item.wrongCount }} 次</span>
          </li>
        </ol>
        <p v-else class="report-section__empty" data-testid="report-words-empty">
          本期没有答错的单词。
        </p>
      </section>

      <div v-if="isEmptyPeriod" class="report-empty" data-testid="report-empty">
        <p class="report-empty__text">这一期还没有背单词记录。</p>
        <RouterLink
          class="report-empty__action"
          :to="ROUTES.STUDENT_VOCABULARY"
          data-testid="report-go-study"
        >
          去背单词
        </RouterLink>
      </div>

      <div class="report-links">
        <RouterLink
          class="report-links__item"
          :to="ROUTES.STUDENT_VOCABULARY"
          data-testid="report-study-link"
        >
          去背单词
        </RouterLink>
        <RouterLink
          class="report-links__item"
          :to="ROUTES.STUDENT_VOCABULARY_NOTEBOOK"
          data-testid="report-notebook-link"
        >
          生词本
        </RouterLink>
        <RouterLink
          class="report-links__item"
          :to="ROUTES.STUDENT_VOCABULARY_MISTAKES"
          data-testid="report-mistakes-link"
        >
          错词本
        </RouterLink>
      </div>
    </template>
  </main>
</template>

<style scoped>
.report-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.report-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.report-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 0.75rem;
  align-items: center;
}

.report-period {
  display: inline-flex;
  padding: 0.25rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
}

.report-period__tab {
  padding: 0.45rem 1.1rem;
  color: var(--color-text-muted);
  background: transparent;
  border: none;
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.9rem;
  font-weight: 650;
  cursor: pointer;
}

.report-period__tab--active {
  color: #fff;
  background: var(--color-primary);
}

.report-nav {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.report-nav__button {
  padding: 0.45rem 0.9rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.report-nav__button:hover:not(:disabled) {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.report-nav__button:disabled {
  color: var(--color-text-subtle);
  cursor: not-allowed;
  opacity: 0.55;
}

.report-state {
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

.report-state--error {
  color: var(--color-danger);
}

.report-state__text {
  margin: 0;
}

.report-inline-button {
  width: auto;
}

.report-range {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 600;
}

.report-range__badge {
  padding: 0.15rem 0.55rem;
  color: var(--color-primary);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.78rem;
}

.report-totals {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0.75rem;
}

.report-total-card {
  padding: 0.95rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.report-total-card__label {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.8rem;
}

.report-total-card__value {
  margin: 0.3rem 0 0;
  font-size: 1.65rem;
  font-weight: 750;
  line-height: 1.1;
}

.report-total-card__sub {
  margin: 0.35rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  line-height: 1.4;
}

.report-section {
  display: grid;
  gap: 0.7rem;
  padding: 1.15rem 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.report-section__head {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 0.85rem;
  align-items: baseline;
}

.report-section__title {
  margin: 0;
  font-size: 1rem;
}

.report-section__hint {
  color: var(--color-text-subtle);
  font-size: 0.78rem;
}

.report-section__empty {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.report-daily {
  display: flex;
  gap: 0.35rem;
  align-items: flex-end;
  padding-top: 0.35rem;
  overflow-x: auto;
}

.report-daily__column {
  display: grid;
  flex: 1 0 1.1rem;
  gap: 0.3rem;
  justify-items: center;
  min-width: 1.1rem;
}

.report-daily__track {
  display: flex;
  align-items: flex-end;
  width: 100%;
  height: 7rem;
  background: var(--color-surface-muted);
  border-radius: 6px;
}

.report-daily__bar {
  width: 100%;
  min-height: 3px;
  background: linear-gradient(180deg, #60a5fa, #3b82f6);
  border-radius: 6px 6px 0 0;
  transition: height 0.2s ease;
}

.report-daily__bar--empty {
  background: var(--color-border);
}

.report-daily__label {
  color: var(--color-text-subtle);
  font-size: 0.7rem;
}

.report-tag-list,
.report-word-list {
  display: grid;
  gap: 0.55rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.report-tag-item,
.report-word-item {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 0.4rem 0.8rem;
  align-items: baseline;
  padding: 0.65rem 0.8rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
}

.report-tag-item__name {
  font-weight: 700;
}

.report-tag-item__meta {
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.report-word-item__main {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 0.65rem;
  align-items: baseline;
}

.report-word-item__word {
  font-weight: 700;
}

.report-word-item__meaning {
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.report-word-item__count {
  color: var(--color-danger);
  font-size: 0.82rem;
  font-weight: 650;
}

.report-empty {
  display: grid;
  gap: 0.7rem;
  justify-items: center;
  padding: 1.25rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-lg);
  text-align: center;
}

.report-empty__text {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
}

.report-empty__action {
  display: inline-flex;
  padding: 0.5rem 1.1rem;
  color: #fff;
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  font-weight: 600;
  text-decoration: none;
}

.report-links {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
}

.report-links__item {
  padding: 0.45rem 0.95rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  text-decoration: none;
}

.report-links__item:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

@media (width <= 860px) {
  .report-totals {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
