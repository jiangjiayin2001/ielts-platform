<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import type {
  WritingComparison,
  WritingComparisonCriterionDelta,
  WritingComparisonDelta,
  WritingComparisonSide,
  WritingReviewStatusData,
} from '../api/types'
import { getComparison, getReview, reviseReview } from '../api/writing'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../constants/errorCodes'
import { countEnglishWords } from '../constants/practice'
import { ROUTES, writingReviewDetailPath } from '../constants/routes'
import {
  WRITING_REVIEW_TEXT,
  formatEstimate,
  formatSignedEstimate,
  writingCriterionLabel,
  writingStatusLabel,
  writingTaskTypeLabel,
} from '../constants/writing'
import { formatDateTime } from '../utils/format'

const POLL_INTERVAL_MS = 2000
const POLL_MAX_ATTEMPTS = 30
const MIN_REVISE_WORDS = WRITING_REVIEW_TEXT.minimumEssayWords

const route = useRoute()
const router = useRouter()

const reviewId = computed(() => {
  const raw = route.params.id
  return typeof raw === 'string' ? raw : ''
})

const review = ref<WritingReviewStatusData | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const pollStopped = ref(false)
const comparison = ref<WritingComparison | null>(null)
const comparisonError = ref('')
const reviseText = ref('')
const reviseError = ref('')
const reviseFieldError = ref('')
const reviseHighlight = ref(false)
const isRevising = ref(false)
const reviseInput = ref<HTMLTextAreaElement | null>(null)

let pollTimer: ReturnType<typeof setTimeout> | null = null
let pollAttempts = 0

const isPending = computed(
  () => review.value?.status === 'PENDING' || review.value?.status === 'PROCESSING',
)
const isCompleted = computed(() => review.value?.status === 'COMPLETED')
const isFailed = computed(() => review.value?.status === 'FAILED')
const report = computed(() => {
  if (!isCompleted.value) return null
  return review.value?.report ?? null
})
const reviseWordCount = computed(() => countEnglishWords(reviseText.value))
const canRevise = computed(() => !isRevising.value && reviseWordCount.value >= MIN_REVISE_WORDS)

interface ComparisonView {
  current: WritingComparisonSide
  previous: WritingComparisonSide
  deltas: WritingComparisonDelta
}

const comparisonView = computed<ComparisonView | null>(() => {
  const value = comparison.value
  if (!value || !value.current || !value.previous || !value.deltas) return null
  return { current: value.current, previous: value.previous, deltas: value.deltas }
})

const comparisonPending = computed(() => {
  if (!isCompleted.value) return false
  if ((review.value?.version ?? 1) <= 1) return false
  return comparison.value !== null && comparisonView.value === null
})

function resolveErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function clearPollTimer(): void {
  if (pollTimer !== null) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

function schedulePoll(): void {
  clearPollTimer()
  if (pollAttempts >= POLL_MAX_ATTEMPTS) {
    pollStopped.value = true
    return
  }
  pollTimer = setTimeout(() => {
    pollTimer = null
    pollAttempts += 1
    void pollOnce()
  }, POLL_INTERVAL_MS)
}

async function pollOnce(): Promise<void> {
  if (!isPending.value) return
  try {
    review.value = await getReview(reviewId.value)
  } catch (error) {
    loadError.value = resolveErrorMessage(error)
    clearPollTimer()
    return
  }
  if (isPending.value) {
    if (pollAttempts >= POLL_MAX_ATTEMPTS) {
      pollStopped.value = true
    } else {
      schedulePoll()
    }
    return
  }
  if (isCompleted.value) {
    pollStopped.value = false
    await loadComparison()
  }
}
async function loadComparison(): Promise<void> {
  comparisonError.value = ''
  try {
    comparison.value = await getComparison(reviewId.value)
  } catch (error) {
    comparison.value = null
    comparisonError.value = resolveErrorMessage(error)
  }
}

async function loadReview(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    review.value = await getReview(reviewId.value)
  } catch (error) {
    review.value = null
    loadError.value = resolveErrorMessage(error)
    isLoading.value = false
    return
  }
  isLoading.value = false
  if (isPending.value) {
    pollStopped.value = false
    schedulePoll()
  } else if (isCompleted.value) {
    await loadComparison()
  }
}

async function refreshNow(): Promise<void> {
  clearPollTimer()
  pollAttempts = 0
  pollStopped.value = false
  loadError.value = ''
  try {
    review.value = await getReview(reviewId.value)
  } catch (error) {
    loadError.value = resolveErrorMessage(error)
    return
  }
  if (isPending.value) {
    schedulePoll()
  } else if (isCompleted.value) {
    await loadComparison()
  }
}

function resetForNewReview(): void {
  clearPollTimer()
  pollAttempts = 0
  pollStopped.value = false
  review.value = null
  comparison.value = null
  comparisonError.value = ''
  loadError.value = ''
  reviseText.value = ''
  reviseError.value = ''
  reviseFieldError.value = ''
  reviseHighlight.value = false
}

function focusReviseForm(): void {
  reviseHighlight.value = true
  reviseInput.value?.focus()
  reviseInput.value?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
}

async function submitRevision(): Promise<void> {
  if (isRevising.value) return
  reviseError.value = ''
  reviseFieldError.value = ''
  if (reviseWordCount.value < MIN_REVISE_WORDS) {
    reviseError.value = `修订稿至少需要 ${MIN_REVISE_WORDS} 个英文单词`
    return
  }
  isRevising.value = true
  try {
    const result = await reviseReview(reviewId.value, { essayText: reviseText.value.trim() })
    reviseText.value = ''
    reviseHighlight.value = false
    await router.push(writingReviewDetailPath(result.reviewId))
  } catch (error) {
    if (error instanceof ApiClientError) {
      if (error.code === ERROR_CODES.VALIDATION_ERROR) {
        const fieldErrors = mapFieldErrors(error.details)
        reviseFieldError.value = fieldErrors.essayText ?? error.message
      } else {
        reviseError.value = error.message
      }
    } else {
      reviseError.value = formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
    }
  } finally {
    isRevising.value = false
  }
}
function directionOf(value: number): 'up' | 'down' | 'same' {
  if (value > 0) return 'up'
  if (value < 0) return 'down'
  return 'same'
}

function deltaClass(value: number): string {
  const direction = directionOf(value)
  if (direction === 'up') return 'delta--up'
  if (direction === 'down') return 'delta--down'
  return 'delta--same'
}

function overallDeltaText(value: number): string {
  if (value > 0) return `总分提高 ${value.toFixed(1)} 分`
  if (value < 0) return `总分降低 ${Math.abs(value).toFixed(1)} 分`
  return '总分不变'
}

function wordDeltaText(value: number): string {
  if (value > 0) return `词数增加 ${value} 词`
  if (value < 0) return `词数减少 ${Math.abs(value)} 词`
  return '词数不变'
}

function criterionDiff(delta: WritingComparisonCriterionDelta): number {
  if (delta.from === null || delta.to === null) return 0
  return Math.round((delta.to - delta.from) * 10) / 10
}

function criterionDeltaText(delta: WritingComparisonCriterionDelta): string {
  if (delta.from === null || delta.to === null) return '暂无对比'
  const diff = criterionDiff(delta)
  if (diff > 0) return `提高 ${diff.toFixed(1)} 分`
  if (diff < 0) return `降低 ${Math.abs(diff).toFixed(1)} 分`
  return '持平'
}

function wordCountDeltaLabel(value: number): string {
  if (value > 0) return `+${value}`
  return String(value)
}

watch(reviewId, (next, previous) => {
  if (next === previous) return
  resetForNewReview()
  void loadReview()
})

onMounted(() => {
  void loadReview()
})

onUnmounted(clearPollTimer)
</script>

<template>
  <main class="writing-detail">
    <header class="writing-detail__header">
      <RouterLink
        class="writing-detail__back"
        :to="ROUTES.STUDENT_WRITING_REVIEWS"
        data-testid="writing-detail-back"
      >
        返回写作批改
      </RouterLink>
      <p class="auth-eyebrow">写作批改</p>
      <h1 class="auth-title">批改详情</h1>
    </header>

    <section v-if="isLoading" class="home-card">
      <p class="writing-detail__hint" data-testid="writing-detail-loading">正在加载批改结果…</p>
    </section>

    <p
      v-else-if="loadError"
      class="writing-detail__error"
      role="alert"
      data-testid="writing-detail-error"
    >
      {{ loadError }}
    </p>

    <template v-else-if="review">
      <section class="home-card writing-detail__meta" aria-label="批改任务信息">
        <div class="writing-detail__meta-main">
          <strong class="writing-detail__meta-title">
            {{ writingTaskTypeLabel(review.taskType) }}
          </strong>
          <p class="writing-detail__meta-line">
            {{ WRITING_REVIEW_TEXT.versionLabel(review.version) }} ·
            {{ WRITING_REVIEW_TEXT.wordCountLabel(review.wordCount) }} · 提交时间：{{
              formatDateTime(review.createdAt)
            }}
          </p>
        </div>
        <span class="writing-detail__status" data-testid="writing-status">
          {{ writingStatusLabel(review.status) }}
        </span>
      </section>

      <section
        v-if="isPending"
        class="home-card writing-detail__pending"
        data-testid="writing-pending"
      >
        <h2 class="home-card__title">正在批改…</h2>
        <p class="writing-detail__hint">{{ WRITING_REVIEW_TEXT.pollingHint }}</p>
        <p v-if="pollStopped" class="writing-detail__warning" data-testid="writing-poll-stopped">
          {{ WRITING_REVIEW_TEXT.pollStopped }}
        </p>
        <div v-if="pollStopped" class="writing-detail__actions">
          <AppButton
            type="button"
            variant="secondary"
            data-testid="writing-refresh"
            @click="refreshNow"
          >
            {{ WRITING_REVIEW_TEXT.refreshAction }}
          </AppButton>
        </div>
      </section>

      <section
        v-else-if="isFailed"
        class="home-card writing-detail__failed"
        data-testid="writing-failed"
      >
        <h2 class="home-card__title">{{ WRITING_REVIEW_TEXT.failedTitle }}</h2>
        <p class="writing-detail__hint">{{ WRITING_REVIEW_TEXT.failedHint }}</p>
        <div class="writing-detail__actions">
          <AppButton type="button" data-testid="writing-resubmit" @click="focusReviseForm">
            {{ WRITING_REVIEW_TEXT.resubmitAction }}
          </AppButton>
        </div>
      </section>

      <template v-else-if="isCompleted && report">
        <section class="writing-detail__hero" data-testid="writing-report">
          <div class="writing-detail__score-block">
            <p class="writing-detail__score-label">{{ WRITING_REVIEW_TEXT.overallLabel }}</p>
            <p class="writing-detail__score-value" data-testid="writing-overall">
              {{ formatEstimate(report.overallEstimate) }}
            </p>
            <p class="writing-detail__score-unit">分（9 分制预估）</p>
          </div>
          <div class="writing-detail__hero-side">
            <p class="writing-detail__disclaimer" data-testid="writing-disclaimer">
              {{ WRITING_REVIEW_TEXT.disclaimer }}
            </p>
            <p class="writing-detail__disclaimer-hint">{{ WRITING_REVIEW_TEXT.disclaimerHint }}</p>
            <p class="writing-detail__meta-line">
              词数 {{ report.wordCount }} · 段落 {{ report.paragraphCount }}
            </p>
          </div>
        </section>

        <section class="home-card" aria-labelledby="writing-criteria-title">
          <h2 id="writing-criteria-title" class="home-card__title">四维评分</h2>
          <div class="writing-detail__criteria" data-testid="writing-criteria">
            <article
              v-for="criterion in report.criteria"
              :key="criterion.criterion"
              class="writing-detail__criterion"
            >
              <header class="writing-detail__criterion-head">
                <h3 class="writing-detail__criterion-label">
                  {{ writingCriterionLabel(criterion.criterion, criterion.label) }}
                </h3>
                <span class="writing-detail__criterion-score">
                  {{ formatEstimate(criterion.estimate) }}
                </span>
              </header>
              <p class="writing-detail__criterion-comment">{{ criterion.comment }}</p>
            </article>
          </div>
        </section>
        <section class="home-card" aria-labelledby="writing-strengths-title">
          <h2 id="writing-strengths-title" class="home-card__title">做得好的地方</h2>
          <ul
            v-if="report.strengths.length > 0"
            class="writing-detail__list"
            data-testid="writing-strengths"
          >
            <li v-for="(item, index) in report.strengths" :key="`strength-${index}`">
              {{ item }}
            </li>
          </ul>
          <p v-else class="writing-detail__hint">这一版没有特别的亮点，先看看下面的问题清单吧</p>
        </section>

        <section class="home-card" aria-labelledby="writing-issues-title">
          <h2 id="writing-issues-title" class="home-card__title">需要改进的问题</h2>
          <ul
            v-if="report.issues.length > 0"
            class="writing-detail__issues"
            data-testid="writing-issues"
          >
            <li
              v-for="(issue, index) in report.issues"
              :key="`issue-${index}`"
              class="writing-detail__issue"
            >
              <p class="writing-detail__issue-message">{{ issue.message }}</p>
              <p v-if="issue.evidence" class="writing-detail__issue-evidence">
                原文片段：{{ issue.evidence }}
              </p>
            </li>
          </ul>
          <p v-else class="writing-detail__hint">没有发现明显的问题，继续保持</p>
        </section>

        <section class="home-card" aria-labelledby="writing-suggestions-title">
          <h2 id="writing-suggestions-title" class="home-card__title">改进建议</h2>
          <ol
            v-if="report.actionableSuggestions.length > 0"
            class="writing-detail__list"
            data-testid="writing-suggestions"
          >
            <li v-for="(item, index) in report.actionableSuggestions" :key="`suggestion-${index}`">
              {{ item }}
            </li>
          </ol>
          <p v-else class="writing-detail__hint">暂无额外的改进建议</p>
        </section>

        <section class="home-card" aria-labelledby="writing-examples-title">
          <h2 id="writing-examples-title" class="home-card__title">改写示例</h2>
          <div v-if="report.languageExamples.length > 0" data-testid="writing-examples">
            <article
              v-for="(example, index) in report.languageExamples"
              :key="`example-${index}`"
              class="writing-detail__example"
            >
              <div class="writing-detail__example-column">
                <p class="writing-detail__example-label">原文</p>
                <p class="writing-detail__example-text">{{ example.original }}</p>
              </div>
              <div class="writing-detail__example-column">
                <p class="writing-detail__example-label">建议写法</p>
                <p class="writing-detail__example-text">{{ example.suggestion }}</p>
                <p v-if="example.reason" class="writing-detail__example-reason">
                  {{ example.reason }}
                </p>
              </div>
            </article>
          </div>
          <p v-else class="writing-detail__hint">暂无可展示的改写示例</p>
        </section>

        <section class="home-card writing-detail__limitations">
          <h2 class="home-card__title">评分说明</h2>
          <p class="writing-detail__hint">{{ report.confidenceOrLimitations }}</p>
        </section>

        <section
          class="home-card"
          aria-labelledby="writing-comparison-title"
          data-testid="writing-comparison-section"
        >
          <h2 id="writing-comparison-title" class="home-card__title">
            {{ WRITING_REVIEW_TEXT.comparisonTitle }}
          </h2>
          <p v-if="comparisonError" class="writing-detail__error" role="alert">
            {{ comparisonError }}
          </p>
          <div
            v-else-if="comparisonView"
            class="writing-detail__comparison"
            data-testid="writing-comparison"
          >
            <div class="writing-detail__comparison-row">
              <span class="writing-detail__comparison-label">总分变化</span>
              <span
                class="writing-detail__delta"
                :class="deltaClass(comparisonView.deltas.overall)"
              >
                {{ formatSignedEstimate(comparisonView.deltas.overall) }}
              </span>
              <span class="writing-detail__comparison-text">
                {{ overallDeltaText(comparisonView.deltas.overall) }}
              </span>
              <span class="writing-detail__comparison-meta">
                上一版 {{ formatEstimate(comparisonView.previous.overallEstimate) }} 分 → 这一版
                {{ formatEstimate(comparisonView.current.overallEstimate) }} 分
              </span>
            </div>
            <div class="writing-detail__comparison-row">
              <span class="writing-detail__comparison-label">词数变化</span>
              <span
                class="writing-detail__delta"
                :class="deltaClass(comparisonView.deltas.wordCount)"
              >
                {{ wordCountDeltaLabel(comparisonView.deltas.wordCount) }}
              </span>
              <span class="writing-detail__comparison-text">
                {{ wordDeltaText(comparisonView.deltas.wordCount) }}
              </span>
              <span class="writing-detail__comparison-meta">
                上一版 {{ comparisonView.previous.wordCount }} 词 → 这一版
                {{ comparisonView.current.wordCount }} 词
              </span>
            </div>
            <ul class="writing-detail__comparison-criteria">
              <li
                v-for="delta in comparisonView.deltas.criteria"
                :key="delta.criterion"
                class="writing-detail__comparison-row"
              >
                <span class="writing-detail__comparison-label">
                  {{ writingCriterionLabel(delta.criterion) }}
                </span>
                <span class="writing-detail__delta" :class="deltaClass(criterionDiff(delta))">
                  {{ formatSignedEstimate(criterionDiff(delta)) }}
                </span>
                <span class="writing-detail__comparison-text">{{ criterionDeltaText(delta) }}</span>
                <span class="writing-detail__comparison-meta">
                  {{ delta.from === null ? '—' : formatEstimate(delta.from) }} →
                  {{ delta.to === null ? '—' : formatEstimate(delta.to) }}
                </span>
              </li>
            </ul>
          </div>
          <p
            v-else-if="comparisonPending"
            class="writing-detail__hint"
            data-testid="writing-comparison-pending"
          >
            {{ WRITING_REVIEW_TEXT.comparisonPending }}
          </p>
          <p v-else class="writing-detail__hint">这是第一版批改，提交修订稿后可以和这一版对比</p>
        </section>
      </template>

      <section class="home-card" aria-labelledby="writing-revise-title">
        <h2 id="writing-revise-title" class="home-card__title">
          {{ WRITING_REVIEW_TEXT.reviseTitle }}
        </h2>
        <p class="writing-detail__hint">{{ WRITING_REVIEW_TEXT.reviseHint }}</p>
        <label class="writing-detail__field" for="writing-revise-input">
          <span class="writing-detail__field-label">修订稿内容</span>
          <textarea
            id="writing-revise-input"
            ref="reviseInput"
            v-model="reviseText"
            class="writing-detail__textarea"
            :class="{ 'writing-detail__textarea--active': reviseHighlight }"
            :disabled="isRevising"
            placeholder="粘贴你的修订稿，至少 30 个英文单词"
            data-testid="writing-revise-input"
          />
        </label>
        <p class="writing-detail__hint" data-testid="writing-revise-word-count">
          {{ WRITING_REVIEW_TEXT.wordCountProgress(reviseWordCount) }}
        </p>
        <p v-if="reviseFieldError" class="writing-detail__error" role="alert">
          {{ reviseFieldError }}
        </p>
        <p
          v-if="reviseError"
          class="writing-detail__error"
          role="alert"
          data-testid="writing-revise-error"
        >
          {{ reviseError }}
        </p>
        <div class="writing-detail__actions">
          <AppButton
            type="button"
            data-testid="writing-revise-submit"
            :loading="isRevising"
            :disabled="!canRevise"
            @click="submitRevision"
          >
            {{ WRITING_REVIEW_TEXT.reviseAction }}
          </AppButton>
        </div>
      </section>
    </template>
  </main>
</template>

<style scoped>
.writing-detail {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.writing-detail__header {
  display: grid;
  gap: 0.4rem;
}

.writing-detail__back {
  justify-self: start;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
}

.writing-detail__back:hover {
  color: var(--color-primary);
  text-decoration: none;
}

.home-card {
  display: grid;
  gap: 0.9rem;
  padding: clamp(1.15rem, 3vw, 1.75rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.home-card__title {
  margin: 0;
  font-size: 1.05rem;
}

.writing-detail__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
  line-height: 1.7;
}

.writing-detail__error {
  margin: 0;
  padding: 0.75rem 1rem;
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
  font-size: 0.9rem;
  line-height: 1.6;
}

.writing-detail__warning {
  margin: 0;
  padding: 0.65rem 0.9rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 600;
}

.writing-detail__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
}

.writing-detail__meta-main {
  display: grid;
  gap: 0.25rem;
}

.writing-detail__meta-title {
  font-size: 1rem;
}

.writing-detail__meta-line {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
  line-height: 1.6;
}

.writing-detail__status {
  padding: 0.25rem 0.75rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-size: 0.84rem;
  font-weight: 700;
}

.writing-detail__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
}

.writing-detail__actions :deep(.app-button) {
  width: auto;
  padding: 0.65rem 1.25rem;
}

.writing-detail__hero {
  display: flex;
  flex-wrap: wrap;
  gap: 1.25rem 2rem;
  align-items: center;
  justify-content: space-between;
  padding: clamp(1.25rem, 3vw, 1.75rem);
  background: linear-gradient(135deg, var(--color-primary-soft), var(--color-surface));
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.writing-detail__score-block {
  display: grid;
  gap: 0.15rem;
}

.writing-detail__score-label {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.writing-detail__score-value {
  margin: 0;
  color: var(--color-primary);
  font-size: clamp(2.6rem, 6vw, 3.6rem);
  font-weight: 800;
  line-height: 1.05;
}

.writing-detail__score-unit {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.writing-detail__hero-side {
  display: grid;
  gap: 0.5rem;
  max-width: 32rem;
}

.writing-detail__disclaimer {
  justify-self: start;
  margin: 0;
  padding: 0.35rem 0.75rem;
  color: var(--color-primary);
  background: var(--color-surface);
  border: 1px solid var(--color-primary);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 700;
}

.writing-detail__disclaimer-hint {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  line-height: 1.65;
}

.writing-detail__criteria {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr));
  gap: 0.85rem;
}

.writing-detail__criterion {
  display: grid;
  gap: 0.5rem;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.writing-detail__criterion-head {
  display: flex;
  gap: 0.5rem;
  align-items: baseline;
  justify-content: space-between;
}

.writing-detail__criterion-label {
  margin: 0;
  font-size: 0.95rem;
}

.writing-detail__criterion-score {
  color: var(--color-primary);
  font-size: 1.45rem;
  font-weight: 800;
}

.writing-detail__criterion-comment {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.7;
}
.writing-detail__list {
  display: grid;
  gap: 0.55rem;
  margin: 0;
  padding-left: 1.25rem;
  color: var(--color-text);
  font-size: 0.92rem;
  line-height: 1.7;
}

.writing-detail__issues {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.writing-detail__issue {
  display: grid;
  gap: 0.35rem;
  padding: 0.85rem 1rem;
  background: var(--color-surface-muted);
  border-left: 3px solid var(--color-danger);
  border-radius: var(--radius-sm);
}

.writing-detail__issue-message {
  margin: 0;
  font-size: 0.92rem;
  line-height: 1.65;
}

.writing-detail__issue-evidence {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.65;
  word-break: break-word;
}

.writing-detail__examples {
  display: grid;
  gap: 0.85rem;
}

.writing-detail__example {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  padding: 0.9rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.writing-detail__example-column {
  display: grid;
  gap: 0.35rem;
  align-content: start;
}

.writing-detail__example-label {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  font-weight: 700;
}

.writing-detail__example-text {
  margin: 0;
  font-size: 0.92rem;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
}

.writing-detail__example-column:last-child .writing-detail__example-label {
  color: var(--color-success);
}

.writing-detail__example-reason {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  line-height: 1.65;
}
.writing-detail__comparison {
  display: grid;
  gap: 0.6rem;
}

.writing-detail__comparison-criteria {
  display: grid;
  gap: 0.6rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.writing-detail__comparison-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 0.85rem;
  align-items: baseline;
  padding: 0.65rem 0.85rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.writing-detail__comparison-label {
  min-width: 7.5rem;
  font-size: 0.9rem;
  font-weight: 700;
}

.writing-detail__delta {
  min-width: 3.4rem;
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 800;
  text-align: center;
}

.delta--up {
  color: var(--color-success);
  background: var(--color-success-soft);
}

.delta--down {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.delta--same {
  color: var(--color-text-muted);
  background: var(--color-surface);
}

.writing-detail__comparison-text {
  font-size: 0.88rem;
  font-weight: 600;
}

.writing-detail__comparison-meta {
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}
.writing-detail__field {
  display: grid;
  gap: 0.4rem;
}

.writing-detail__field-label {
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
}

.writing-detail__textarea {
  width: 100%;
  min-height: 12rem;
  padding: 0.85rem 1rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font: inherit;
  line-height: 1.7;
  resize: vertical;
}

.writing-detail__textarea:focus {
  outline: none;
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

.writing-detail__textarea--active {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

@media (max-width: 719px) {
  .writing-detail__example {
    grid-template-columns: 1fr;
  }

  .writing-detail__hero {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
