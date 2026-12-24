<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { ApiClientError } from '../api/http'
import { getPaperResult } from '../api/papers'
import type { PaperResultData, PaperResultQuestion, PaperSkill } from '../api/types'
import AppButton from '../components/AppButton.vue'
import BrandMark from '../components/BrandMark.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import {
  PAPER_EXAM_TEXT,
  PAPER_SKILLS,
  formatPaperAnswer,
  paperQuestionTypeLabel,
  paperSkillLabel,
} from '../constants/papers'
import { ROUTES } from '../constants/routes'
import { formatDateTime, formatElapsedSeconds } from '../utils/format'

const route = useRoute()

const result = ref<PaperResultData | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const missingSession = ref(false)

const sessionId = computed(() =>
  typeof route.query.sessionId === 'string' ? route.query.sessionId.trim() : '',
)
const skillParam = computed<PaperSkill | null>(() => {
  const raw = route.params.skill
  return typeof raw === 'string' && (PAPER_SKILLS as readonly string[]).includes(raw)
    ? (raw as PaperSkill)
    : null
})
const autoSubmitted = computed(() => route.query.autoSubmitted === '1')

const activeSkill = computed<PaperSkill | null>(() => result.value?.skill ?? skillParam.value)
const showBand = computed(
  () =>
    activeSkill.value !== null &&
    (activeSkill.value === 'LISTENING' || activeSkill.value === 'READING'),
)
const accuracyText = computed(() => {
  const percent = result.value?.scorePercent
  return percent === null || percent === undefined ? '—' : `${percent}%`
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function isPaperNotFound(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.PRACTICE_PAPER_NOT_FOUND ||
      error.code === ERROR_CODES.PRACTICE_SESSION_NOT_FOUND ||
      error.status === 404)
  )
}

async function loadResult(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  missingSession.value = false
  if (!sessionId.value) {
    result.value = null
    missingSession.value = true
    isLoading.value = false
    return
  }
  try {
    result.value = await getPaperResult(sessionId.value)
  } catch (error) {
    result.value = null
    if (isPaperNotFound(error)) loadError.value = PAPER_EXAM_TEXT.resultNotFound
    else loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function questionStatusClass(question: PaperResultQuestion): string {
  if (!question.gradable) return 'result-question--pending'
  return question.correct ? 'result-question--correct' : 'result-question--wrong'
}

function answerText(value: string | string[] | null): string {
  const formatted = formatPaperAnswer(value)
  return formatted || PAPER_EXAM_TEXT.unanswered
}

onMounted(() => {
  void loadResult()
})
</script>

<template>
  <main class="paper-result">
    <header class="paper-result__header">
      <p class="paper-result__eyebrow">
        <BrandMark size="1.1rem" />
        <span>{{ PAPER_EXAM_TEXT.brand }} · {{ PAPER_EXAM_TEXT.resultTitle }}</span>
      </p>
      <h1 class="auth-title" data-testid="result-title">
        {{ PAPER_EXAM_TEXT.resultTitle }}
        <template v-if="activeSkill"> · {{ paperSkillLabel(activeSkill) }}</template>
      </h1>
    </header>

    <p
      v-if="autoSubmitted"
      class="paper-result__notice"
      role="status"
      data-testid="result-auto-notice"
    >
      {{ PAPER_EXAM_TEXT.autoSubmittedNotice }}
    </p>

    <section
      v-if="isLoading"
      class="paper-result__state"
      role="status"
      data-testid="result-loading"
    >
      {{ PAPER_EXAM_TEXT.loadingResult }}
    </section>

    <section
      v-else-if="missingSession"
      class="paper-result__state paper-result__state--error"
      role="alert"
      data-testid="result-missing-session"
    >
      <p>{{ PAPER_EXAM_TEXT.resultMissingSession }}</p>
      <RouterLink class="paper-result__link" :to="ROUTES.STUDENT_PRACTICE">
        {{ PAPER_EXAM_TEXT.backToCenter }}
      </RouterLink>
    </section>

    <section
      v-else-if="loadError"
      class="paper-result__state paper-result__state--error"
      role="alert"
      data-testid="result-error"
    >
      <p>{{ loadError }}</p>
      <AppButton type="button" variant="secondary" class="paper-result__retry" @click="loadResult">
        {{ PAPER_EXAM_TEXT.retry }}
      </AppButton>
      <RouterLink class="paper-result__link" :to="ROUTES.STUDENT_PRACTICE">
        {{ PAPER_EXAM_TEXT.backToCenter }}
      </RouterLink>
    </section>

    <template v-else-if="result">
      <section class="result-summary" aria-label="成绩概览" data-testid="result-summary">
        <div class="result-summary__metric">
          <span class="result-summary__label">{{ PAPER_EXAM_TEXT.scoreLabel }}</span>
          <strong class="result-summary__value" data-testid="result-score">
            {{ result.correctCount }} / {{ result.gradableCount }}
          </strong>
        </div>
        <div class="result-summary__metric">
          <span class="result-summary__label">{{ PAPER_EXAM_TEXT.accuracyLabel }}</span>
          <strong class="result-summary__value" data-testid="result-accuracy">
            {{ accuracyText }}
          </strong>
        </div>
        <div v-if="showBand && result.estimatedBand !== null" class="result-summary__metric">
          <span class="result-summary__label">{{ PAPER_EXAM_TEXT.bandLabel }}</span>
          <strong class="result-summary__value" data-testid="result-band">
            {{ result.estimatedBand }}
          </strong>
          <span class="result-summary__disclaimer" data-testid="result-band-disclaimer">
            {{ PAPER_EXAM_TEXT.bandDisclaimer }}
          </span>
        </div>
        <div class="result-summary__meta">
          <span>总题数 {{ result.totalQuestions }}</span>
          <span>可判分 {{ result.gradableCount }} 题</span>
          <span>用时 {{ formatElapsedSeconds(result.elapsedSeconds) }}</span>
          <span>提交时间 {{ formatDateTime(result.submittedAt) }}</span>
        </div>
      </section>

      <section
        v-for="(part, partIndex) in result.parts"
        :key="`${part.partLabel ?? 'part'}-${partIndex}`"
        class="result-part"
        data-testid="result-part"
      >
        <h2 class="result-part__title">{{ part.partLabel || `Part ${partIndex + 1}` }}</h2>

        <ol class="result-questions">
          <li
            v-for="question in part.questions"
            :key="question.number"
            class="result-question"
            :class="questionStatusClass(question)"
            data-testid="result-question"
            :data-question-number="question.number"
          >
            <header class="result-question__header">
              <span class="result-question__number">{{ question.number }}</span>
              <span class="result-question__type">
                {{ paperQuestionTypeLabel(question.type) }}
              </span>
              <span
                v-if="!question.gradable"
                class="result-question__status result-question__status--pending"
                data-testid="result-pending"
              >
                {{ PAPER_EXAM_TEXT.pendingReview }}
              </span>
              <span v-else class="result-question__status" data-testid="result-correctness">
                {{ question.correct ? '正确' : '错误' }}
              </span>
            </header>

            <dl class="result-question__answers">
              <div class="result-question__row">
                <dt>{{ PAPER_EXAM_TEXT.yourAnswer }}</dt>
                <dd data-testid="result-your-answer">{{ answerText(question.yourAnswer) }}</dd>
              </div>
              <div v-if="question.gradable" class="result-question__row">
                <dt>{{ PAPER_EXAM_TEXT.correctAnswer }}</dt>
                <dd data-testid="result-correct-answer">
                  {{ answerText(question.correctAnswer) }}
                </dd>
              </div>
            </dl>

            <p
              v-if="question.explanation"
              class="result-question__explanation"
              data-testid="result-explanation"
            >
              <strong>{{ PAPER_EXAM_TEXT.explanation }}：</strong>{{ question.explanation }}
            </p>
          </li>
        </ol>
      </section>

      <div class="paper-result__actions">
        <RouterLink
          class="paper-result__link paper-result__link--primary"
          :to="ROUTES.STUDENT_PRACTICE"
          data-testid="result-back-to-center"
        >
          {{ PAPER_EXAM_TEXT.backToCenter }}
        </RouterLink>
      </div>
    </template>
  </main>
</template>

<style scoped>
.paper-result {
  display: grid;
  gap: 1.15rem;
  width: min(100%, 60rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.paper-result__header {
  display: grid;
  gap: 0.35rem;
}

.paper-result__eyebrow {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  margin: 0;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
}

.paper-result__notice {
  margin: 0;
  padding: 0.7rem 0.95rem;
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
}

.paper-result__state {
  display: grid;
  gap: 0.75rem;
  justify-items: center;
  padding: 2.5rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  text-align: center;
}

.paper-result__state--error {
  color: var(--color-danger);
}

.paper-result__retry {
  width: auto;
  padding: 0.5rem 1rem;
}

.result-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem 1.75rem;
  align-items: flex-start;
  padding: 1.25rem 1.35rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.result-summary__metric {
  display: grid;
  gap: 0.2rem;
}

.result-summary__label {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 600;
}

.result-summary__value {
  color: var(--color-text);
  font-size: 1.5rem;
  line-height: 1.2;
}

.result-summary__disclaimer {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
}

.result-summary__meta {
  display: flex;
  flex-basis: 100%;
  flex-wrap: wrap;
  gap: 0.35rem 1rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.result-part {
  display: grid;
  gap: 0.75rem;
}

.result-part__title {
  margin: 0;
  font-size: 1.05rem;
}

.result-questions {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.result-question {
  display: grid;
  gap: 0.55rem;
  padding: 1rem 1.1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-left-width: 4px;
  border-radius: var(--radius-md);
}

.result-question--correct {
  border-left-color: var(--color-success);
}

.result-question--wrong {
  border-left-color: var(--color-danger);
}

.result-question--pending {
  border-left-color: var(--color-border-strong);
}

.result-question__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.55rem;
  align-items: center;
}

.result-question__number {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 1.6rem;
  height: 1.6rem;
  padding: 0 0.3rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
}

.result-question__type {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.result-question__status {
  margin-left: auto;
  font-size: 0.82rem;
  font-weight: 700;
}

.result-question--correct .result-question__status {
  color: var(--color-success);
}

.result-question--wrong .result-question__status {
  color: var(--color-danger);
}

.result-question__status--pending {
  padding: 0.12rem 0.55rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  color: var(--color-text-muted);
}

.result-question__answers {
  display: grid;
  gap: 0.35rem;
  margin: 0;
}

.result-question__row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.75rem;
  font-size: 0.9rem;
}

.result-question__row dt {
  color: var(--color-text-subtle);
}

.result-question__row dd {
  margin: 0;
  color: var(--color-text);
  font-weight: 600;
  white-space: pre-line;
}

.result-question__explanation {
  margin: 0;
  padding: 0.6rem 0.75rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.65;
  white-space: pre-line;
}

.paper-result__actions {
  display: flex;
  justify-content: flex-start;
}

.paper-result__link {
  font-weight: 600;
}

.paper-result__link--primary {
  display: inline-flex;
  padding: 0.6rem 1.1rem;
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  color: #ffffff;
  text-decoration: none;
}

.paper-result__link--primary:hover {
  background: var(--color-primary-hover);
  text-decoration: none;
}
</style>
