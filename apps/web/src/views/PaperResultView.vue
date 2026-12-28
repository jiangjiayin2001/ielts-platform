<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import { getPaperResult, getPaperSession, listPapers } from '../api/papers'
import type {
  PaperPart,
  PaperResultData,
  PaperResultQuestion,
  PaperSessionData,
  PaperSessionQuestion,
  PaperSkill,
} from '../api/types'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import {
  PAPER_EXAM_TEXT,
  PAPER_OPTION_LABELS,
  PAPER_SKILLS,
  formatPaperAnswer,
  formatPaperAnswerDisplay,
  matchingPoolKey,
  paperQuestionTypeLabel,
  paperSkillLabel,
} from '../constants/papers'
import { ROUTES, paperExamPath } from '../constants/routes'
import { formatDateTime, formatElapsedSeconds } from '../utils/format'
import { formatPromptBlanks } from '../utils/promptBlanks'

interface ResultEntry {
  question: PaperResultQuestion
  partLabel: string | null
}

interface JoinedQuestion {
  question: PaperSessionQuestion
  part: PaperPart
  audioUrl: string
  groupInstructions: string
  sharedText: string
}

interface OptionRow {
  label: string
  text: string
  state: 'neutral' | 'correct' | 'wrong'
}

const route = useRoute()
const router = useRouter()

const result = ref<PaperResultData | null>(null)
const sessionData = ref<PaperSessionData | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const noAttempt = ref(false)
const currentNumber = ref(1)
const showAnswers = ref(true)
const replayAudioUrl = ref('')
const replayAudioRef = ref<HTMLAudioElement | null>(null)

const sessionId = computed(() =>
  typeof route.query.sessionId === 'string' ? route.query.sessionId.trim() : '',
)
const paperId = computed(() =>
  typeof route.params.paperId === 'string' ? route.params.paperId : '',
)
const skillParam = computed<PaperSkill | null>(() => {
  const raw = route.params.skill
  return typeof raw === 'string' && (PAPER_SKILLS as readonly string[]).includes(raw)
    ? (raw as PaperSkill)
    : null
})
const autoSubmitted = computed(() => route.query.autoSubmitted === '1')
const activeSkill = computed<PaperSkill | null>(() => result.value?.skill ?? skillParam.value)
const accuracyText = computed(() => {
  const percent = result.value?.scorePercent
  return percent === null || percent === undefined ? '—' : `${percent}%`
})

const orderedEntries = computed<ResultEntry[]>(() => {
  if (!result.value) return []
  return result.value.parts
    .flatMap((part) =>
      [...(part.questions ?? [])].map((question) => ({
        question,
        partLabel: part.partLabel,
      })),
    )
    .sort((a, b) => a.question.number - b.question.number)
})

const joinedQuestions = computed(() => {
  const map = new Map<number, JoinedQuestion>()
  for (const part of [...(sessionData.value?.parts ?? [])].sort(
    (a, b) => a.partOrder - b.partOrder,
  )) {
    for (const question of part.questions ?? []) {
      const content = question.content
      map.set(question.number, {
        question,
        part,
        audioUrl: part.audioUrl ?? '',
        groupInstructions: content.groupInstructions?.trim() ?? '',
        sharedText: content.sharedText?.trim() ?? '',
      })
    }
  }
  return map
})

type GridStatus = 'correct' | 'wrong' | 'unanswered' | 'pending'

function isUnanswered(question: PaperResultQuestion): boolean {
  return formatPaperAnswer(question.yourAnswer) === ''
}

function statusOf(question: PaperResultQuestion): GridStatus {
  if (!question.gradable) return 'pending'
  if (question.correct) return 'correct'
  if (isUnanswered(question)) return 'unanswered'
  return 'wrong'
}

const statusCounts = computed(() => {
  const counts: Record<GridStatus, number> = {
    correct: 0,
    wrong: 0,
    unanswered: 0,
    pending: 0,
  }
  for (const entry of orderedEntries.value) counts[statusOf(entry.question)] += 1
  return counts
})

const pendingCount = computed(() => statusCounts.value.pending)

const currentEntry = computed<ResultEntry | null>(
  () =>
    orderedEntries.value.find((entry) => entry.question.number === currentNumber.value) ??
    orderedEntries.value[0] ??
    null,
)

const currentQuestionNumber = computed(() => currentEntry.value?.question.number ?? null)
const currentJoined = computed<JoinedQuestion | null>(() => {
  const number = currentQuestionNumber.value
  return number === null ? null : (joinedQuestions.value.get(number) ?? null)
})
const currentIndex = computed(() =>
  orderedEntries.value.findIndex((entry) => entry.question.number === currentNumber.value),
)
const canPrev = computed(() => currentIndex.value > 0)
const canNext = computed(
  () => currentIndex.value >= 0 && currentIndex.value < orderedEntries.value.length - 1,
)
const isListening = computed(() => activeSkill.value === 'LISTENING')
const currentAudioUrl = computed(() => currentJoined.value?.audioUrl ?? '')
const currentPrompt = computed(() => currentJoined.value?.question.content.prompt ?? '')
const currentGroupNote = computed(() => {
  const joined = currentJoined.value
  if (!joined) return ''
  return joined.groupInstructions || joined.sharedText || joined.part.instructions?.trim() || ''
})

function optionDisplay(label: string, text: string): string {
  return `${label}. ${text}`
}

function optionEntry(value: string, joined: JoinedQuestion): string {
  const raw = value.trim()
  if (!raw) return ''
  const question = joined.question
  const content = question.content
  const options =
    content.options && content.options.length > 0 ? content.options : (content.pool ?? [])
  if (question.type === 'SINGLE_CHOICE' || question.type === 'MULTIPLE_ANSWER') {
    const upper = raw.toUpperCase()
    const byLabel = (PAPER_OPTION_LABELS as readonly string[]).indexOf(upper)
    if (byLabel >= 0 && byLabel < options.length) {
      return optionDisplay(upper, options[byLabel])
    }
    const byText = options.findIndex((option) => option.trim() === raw)
    if (byText >= 0) {
      return optionDisplay(PAPER_OPTION_LABELS[byText], options[byText])
    }
  }
  if (question.type === 'MATCHING' && options.length > 0) {
    const key = matchingPoolKey(raw)
    const poolEntry = options.find((entry) => matchingPoolKey(entry) === key)
    if (poolEntry) return poolEntry
  }
  return formatPaperAnswerDisplay(raw)
}

function answerText(
  value: string | string[] | null | undefined,
  joined: JoinedQuestion | null,
): string {
  if (value === null || value === undefined) return PAPER_EXAM_TEXT.unanswered
  const entries = (Array.isArray(value) ? value : [value])
    .map((entry) =>
      joined ? optionEntry(String(entry), joined) : formatPaperAnswerDisplay(String(entry)),
    )
    .filter((entry) => entry !== '')
  return entries.length > 0 ? entries.join(' / ') : PAPER_EXAM_TEXT.unanswered
}

function answerMatches(
  value: string | string[] | null,
  label: string,
  text: string,
  question: PaperSessionQuestion,
): boolean {
  if (value === null) return false
  const entries = (Array.isArray(value) ? value : [value]).map((entry) => entry.trim())
  const candidates = [label, text, optionDisplay(label, text), `${label}.${text}`]
  if (question.type === 'MATCHING') candidates.push(matchingPoolKey(text))
  return entries.some((entry) =>
    candidates.some(
      (candidate) => candidate !== '' && entry.toLowerCase() === candidate.toLowerCase(),
    ),
  )
}

const currentOptions = computed<OptionRow[]>(() => {
  const entry = currentEntry.value?.question
  const joined = currentJoined.value
  const content = joined?.question.content
  const rawOptions = content?.options ?? []
  const options = rawOptions.length > 0 ? rawOptions : (content?.pool ?? [])
  if (!entry || !joined || options.length === 0) return []
  return options.map((text, index) => {
    const label = PAPER_OPTION_LABELS[index] ?? String.fromCharCode(65 + index)
    if (!showAnswers.value || !entry.gradable) return { label, text, state: 'neutral' }
    if (answerMatches(entry.correctAnswer, label, text, joined.question)) {
      return { label, text, state: 'correct' }
    }
    if (answerMatches(entry.yourAnswer, label, text, joined.question)) {
      return { label, text, state: 'wrong' }
    }
    return { label, text, state: 'neutral' }
  })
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

function firstQuestionNumber(data: PaperResultData): number {
  const numbers = data.parts
    .flatMap((part) => part.questions ?? [])
    .map((question) => question.number)
    .sort((a, b) => a - b)
  return numbers[0] ?? 1
}

/**
 * 解析本次要展示的作答记录：URL 带 sessionId 时直接用；否则去试卷列表取这张卷该科目最近一次
 * 已提交的记录（详情页也因此可以脱离本地存储独立打开）。
 */
async function resolveSessionId(): Promise<string> {
  if (sessionId.value) return sessionId.value
  if (!paperId.value) return ''
  try {
    const papers = await listPapers()
    const paper = papers.find((item) => item.id === paperId.value)
    if (!paper) return ''
    const skills = paper.skills ?? []
    const preferred = skillParam.value ? skills.filter((s) => s.skill === skillParam.value) : skills
    const candidates = [...preferred, ...skills.filter((s) => !preferred.includes(s))]
    const hit = candidates.find((summary) => Boolean(summary.lastResult?.sessionId))
    return hit?.lastResult?.sessionId ?? ''
  } catch {
    return ''
  }
}

async function loadResult(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  noAttempt.value = false
  replayAudioUrl.value = ''
  const targetSessionId = await resolveSessionId()
  if (!targetSessionId) {
    result.value = null
    sessionData.value = null
    noAttempt.value = true
    isLoading.value = false
    return
  }
  if (!sessionId.value) {
    void router.replace({ query: { ...route.query, sessionId: targetSessionId } })
  }
  try {
    const data = await getPaperResult(targetSessionId)
    result.value = data
    currentNumber.value = firstQuestionNumber(data)
    try {
      sessionData.value = await getPaperSession(targetSessionId)
    } catch {
      sessionData.value = null
    }
  } catch (error) {
    result.value = null
    sessionData.value = null
    if (isPaperNotFound(error)) loadError.value = PAPER_EXAM_TEXT.resultNotFound
    else loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function selectQuestion(number: number): void {
  if (!orderedEntries.value.some((entry) => entry.question.number === number)) return
  currentNumber.value = number
  replayAudioUrl.value = ''
}

function goPrev(): void {
  if (!canPrev.value) return
  const target = orderedEntries.value[currentIndex.value - 1]
  if (target) selectQuestion(target.question.number)
}

function goNext(): void {
  if (!canNext.value) return
  const target = orderedEntries.value[currentIndex.value + 1]
  if (target) selectQuestion(target.question.number)
}

function retryPractice(): void {
  if (paperId.value && activeSkill.value) {
    void router.push(paperExamPath(paperId.value, activeSkill.value))
    return
  }
  void router.push(ROUTES.STUDENT_PRACTICE)
}

async function replayCurrentPart(): Promise<void> {
  const url = currentAudioUrl.value
  if (!url) return
  replayAudioUrl.value = url
  await nextTick()
  const audio = replayAudioRef.value
  if (!audio) return
  try {
    audio.currentTime = 0
    await audio.play()
  } catch {
    // 浏览器可能阻止自动播放，用户可手动点播放器继续。
  }
  audio.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
}

function statusCardClass(question: PaperResultQuestion): string {
  return `result-card--${statusOf(question)}`
}

function correctnessLabel(question: PaperResultQuestion): string {
  if (question.correct) return '正确'
  if (statusOf(question) === 'unanswered') return '未作答'
  return '错误'
}

onMounted(() => {
  void loadResult()
})
</script>
<template>
  <main class="paper-result">
    <header class="paper-result__header">
      <div class="paper-result__heading">
        <p class="paper-result__eyebrow">
          {{ PAPER_EXAM_TEXT.brand }} · {{ PAPER_EXAM_TEXT.centerTitle }}
        </p>
        <h1 class="auth-title" data-testid="result-title">
          {{ PAPER_EXAM_TEXT.resultTitle }}
          <template v-if="activeSkill"> · {{ paperSkillLabel(activeSkill) }}</template>
        </h1>
      </div>
      <div class="paper-result__header-actions">
        <button
          type="button"
          class="paper-result__action paper-result__action--primary"
          data-testid="result-retry-practice"
          @click="retryPractice"
        >
          {{ PAPER_EXAM_TEXT.retryPractice }}
        </button>
        <RouterLink
          class="paper-result__action"
          :to="ROUTES.STUDENT_PRACTICE"
          data-testid="result-back-to-center"
        >
          {{ PAPER_EXAM_TEXT.backToCenter }}
        </RouterLink>
      </div>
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
      v-else-if="noAttempt"
      class="paper-result__state"
      role="status"
      data-testid="result-no-attempt"
    >
      <p>{{ PAPER_EXAM_TEXT.resultNoAttempt }}</p>
      <p class="paper-result__state-hint">{{ PAPER_EXAM_TEXT.resultNoAttemptHint }}</p>
      <div class="paper-result__state-actions">
        <AppButton
          type="button"
          class="paper-result__retry"
          data-testid="result-start-practice"
          @click="retryPractice"
        >
          {{ PAPER_EXAM_TEXT.startThisPaper }}
        </AppButton>
        <RouterLink class="paper-result__link" :to="ROUTES.STUDENT_PRACTICE">
          {{ PAPER_EXAM_TEXT.backToCenter }}
        </RouterLink>
      </div>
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
        <div v-if="result.gradableCount > 0" class="result-summary__metric">
          <span class="result-summary__label">{{ PAPER_EXAM_TEXT.scoreLabel }}</span>
          <strong class="result-summary__value" data-testid="result-score">
            {{ result.correctCount }} / {{ result.gradableCount }}
          </strong>
        </div>
        <div v-else class="result-summary__metric">
          <span class="result-summary__label">批改状态</span>
          <strong class="result-summary__value" data-testid="result-pending-count">
            待评分 {{ pendingCount }} 题
          </strong>
        </div>
        <div v-if="result.gradableCount > 0" class="result-summary__metric">
          <span class="result-summary__label">{{ PAPER_EXAM_TEXT.accuracyLabel }}</span>
          <strong class="result-summary__value" data-testid="result-accuracy">
            {{ accuracyText }}
          </strong>
        </div>
        <div v-if="activeSkill" class="result-summary__metric">
          <span class="result-summary__label">分科</span>
          <strong
            class="result-summary__value result-summary__value--skill"
            data-testid="result-skill"
          >
            {{ paperSkillLabel(activeSkill) }}
          </strong>
        </div>
        <div v-if="result.estimatedBand !== null" class="result-summary__metric">
          <span class="result-summary__label">{{ PAPER_EXAM_TEXT.bandLabel }}</span>
          <strong class="result-summary__value" data-testid="result-band">
            {{ result.estimatedBand }}
          </strong>
          <span class="result-summary__disclaimer" data-testid="result-band-disclaimer">
            {{ PAPER_EXAM_TEXT.bandDisclaimer }}
          </span>
        </div>
        <div class="result-summary__toggle">
          <button
            type="button"
            role="switch"
            class="answer-switch"
            :class="{ 'answer-switch--on': showAnswers }"
            :aria-checked="showAnswers"
            data-testid="result-toggle-answers"
            @click="showAnswers = !showAnswers"
          >
            <span class="answer-switch__track" aria-hidden="true">
              <span class="answer-switch__thumb" />
            </span>
            <span>{{ PAPER_EXAM_TEXT.showAnswers }}</span>
          </button>
        </div>
        <div class="result-summary__meta">
          <span>总题数 {{ result.totalQuestions }}</span>
          <span>可判分 {{ result.gradableCount }} 题</span>
          <span>用时 {{ formatElapsedSeconds(result.elapsedSeconds) }}</span>
          <span>提交时间 {{ formatDateTime(result.submittedAt) }}</span>
        </div>
      </section>

      <div v-if="orderedEntries.length > 0" class="result-body">
        <aside class="result-sidebar" aria-label="题号导航">
          <div class="result-grid" data-testid="result-grid">
            <button
              v-for="entry in orderedEntries"
              :key="entry.question.number"
              type="button"
              class="result-grid__item"
              :class="[
                `result-grid__item--${statusOf(entry.question)}`,
                { 'result-grid__item--current': entry.question.number === currentNumber },
              ]"
              :aria-current="entry.question.number === currentNumber ? 'true' : undefined"
              :aria-label="`第 ${entry.question.number} 题`"
              :data-status="statusOf(entry.question)"
              :data-number="entry.question.number"
              data-testid="result-grid-item"
              @click="selectQuestion(entry.question.number)"
            >
              {{ entry.question.number }}
            </button>
          </div>
          <ul class="result-legend">
            <li data-testid="result-legend-correct">
              <span class="result-legend__dot result-legend__dot--correct" />
              {{ PAPER_EXAM_TEXT.legendCorrect }}
              <span data-testid="result-count-correct">{{ statusCounts.correct }}</span>
            </li>
            <li data-testid="result-legend-wrong">
              <span class="result-legend__dot result-legend__dot--wrong" />
              {{ PAPER_EXAM_TEXT.legendWrong }}
              <span data-testid="result-count-wrong">{{ statusCounts.wrong }}</span>
            </li>
            <li data-testid="result-legend-unanswered">
              <span class="result-legend__dot result-legend__dot--unanswered" />
              {{ PAPER_EXAM_TEXT.legendUnanswered }}
              <span data-testid="result-count-unanswered">{{ statusCounts.unanswered }}</span>
            </li>
            <li v-if="statusCounts.pending > 0" data-testid="result-legend-pending">
              <span class="result-legend__dot result-legend__dot--pending" />
              {{ PAPER_EXAM_TEXT.legendPending }}
              <span data-testid="result-count-pending">{{ statusCounts.pending }}</span>
            </li>
          </ul>
        </aside>

        <section class="result-detail">
          <audio
            v-if="replayAudioUrl"
            ref="replayAudioRef"
            class="result-detail__audio"
            :src="replayAudioUrl"
            controls
            data-testid="result-replay-audio-player"
          />

          <article
            v-if="currentEntry"
            class="result-card"
            :class="statusCardClass(currentEntry.question)"
            data-testid="result-card"
            :data-question-number="currentEntry.question.number"
          >
            <header class="result-card__header">
              <span class="result-card__number">{{ currentEntry.question.number }}</span>
              <span class="result-card__type">
                {{ paperQuestionTypeLabel(currentEntry.question.type) }}
              </span>
              <span
                v-if="!currentEntry.question.gradable"
                class="result-card__badge"
                data-testid="result-pending"
              >
                {{ PAPER_EXAM_TEXT.pendingReview }}
              </span>
              <span
                v-else-if="showAnswers"
                class="result-card__status"
                data-testid="result-correctness"
              >
                {{ correctnessLabel(currentEntry.question) }}
              </span>
            </header>

            <p class="result-card__prompt" data-testid="result-prompt">
              {{ formatPromptBlanks(currentPrompt) || PAPER_EXAM_TEXT.resultCardPromptMissing }}
            </p>

            <div v-if="currentOptions.length > 0" class="result-options">
              <div
                v-for="option in currentOptions"
                :key="option.label"
                class="result-option"
                :class="`result-option--${option.state}`"
                :data-state="option.state"
                data-testid="result-option"
              >
                <span class="result-option__label">{{ option.label }}</span>
                <span class="result-option__text">{{ option.text }}</span>
                <span v-if="option.state === 'correct'" class="result-option__tag">
                  {{ PAPER_EXAM_TEXT.correctAnswer }}
                </span>
                <span v-else-if="option.state === 'wrong'" class="result-option__tag">
                  {{ PAPER_EXAM_TEXT.yourAnswer }}
                </span>
              </div>
            </div>

            <p
              v-if="currentGroupNote"
              class="result-card__group"
              data-testid="result-group-instructions"
            >
              {{ currentGroupNote }}
            </p>

            <dl v-if="showAnswers" class="result-card__answers" data-testid="result-answer-details">
              <div class="result-card__row">
                <dt>{{ PAPER_EXAM_TEXT.yourAnswer }}</dt>
                <dd data-testid="result-your-answer">
                  {{ answerText(currentEntry.question.yourAnswer, currentJoined) }}
                </dd>
              </div>
              <div v-if="currentEntry.question.gradable" class="result-card__row">
                <dt>{{ PAPER_EXAM_TEXT.correctAnswer }}</dt>
                <dd data-testid="result-correct-answer">
                  {{ answerText(currentEntry.question.correctAnswer, currentJoined) }}
                </dd>
              </div>
            </dl>

            <p
              v-if="showAnswers && currentEntry.question.explanation"
              class="result-card__explanation"
              data-testid="result-explanation"
            >
              <strong>{{ PAPER_EXAM_TEXT.explanation }}：</strong>
              {{ currentEntry.question.explanation }}
            </p>

            <button
              v-if="isListening"
              type="button"
              class="result-card__replay"
              :disabled="!currentAudioUrl"
              data-testid="result-replay-audio"
              @click="replayCurrentPart"
            >
              {{ PAPER_EXAM_TEXT.listeningReplay }}
            </button>
          </article>

          <nav class="result-nav" aria-label="题目翻页">
            <button
              type="button"
              class="result-nav__button"
              :disabled="!canPrev"
              data-testid="result-prev"
              @click="goPrev"
            >
              {{ PAPER_EXAM_TEXT.prevQuestion }}
            </button>
            <button
              type="button"
              class="result-nav__button result-nav__button--primary"
              :disabled="!canNext"
              data-testid="result-next"
              @click="goNext"
            >
              {{ PAPER_EXAM_TEXT.nextQuestion }}
            </button>
          </nav>
        </section>
      </div>
      <p v-else class="paper-result__state">这份结果还没有题目明细</p>
    </template>
  </main>
</template>
<style scoped>
.paper-result {
  display: grid;
  gap: 1.1rem;
  width: min(100%, 72rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
  color: var(--color-text);
}

.paper-result__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem 1rem;
  align-items: flex-end;
  justify-content: space-between;
}

.paper-result__heading {
  display: grid;
  gap: 0.3rem;
}

.paper-result__eyebrow {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.78rem;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.paper-result__header-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.paper-result__action {
  display: inline-flex;
  align-items: center;
  padding: 0.5rem 0.95rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.paper-result__action--primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-surface);
}

.paper-result__action--primary:hover {
  background: var(--color-primary-hover);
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

.paper-result__state-hint {
  margin: 0;
  max-width: 34rem;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.paper-result__state-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: center;
}

.paper-result__retry {
  width: auto;
  padding: 0.5rem 1rem;
}

.paper-result__link {
  font-weight: 600;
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

.result-summary__value--skill {
  font-size: 1.15rem;
}

.result-summary__disclaimer {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
}

.result-summary__toggle {
  margin-left: auto;
}

.answer-switch {
  display: inline-flex;
  gap: 0.45rem;
  align-items: center;
  padding: 0.32rem 0.6rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.answer-switch--on {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.answer-switch__track {
  position: relative;
  display: inline-flex;
  align-items: center;
  width: 1.9rem;
  height: 1.05rem;
  padding: 0.1rem;
  background: var(--color-border-strong);
  border-radius: 999px;
}

.answer-switch--on .answer-switch__track {
  background: var(--color-primary);
}

.answer-switch__thumb {
  width: 0.8rem;
  height: 0.8rem;
  background: var(--color-surface);
  border-radius: 999px;
}

.answer-switch--on .answer-switch__thumb {
  margin-left: auto;
}

.result-summary__meta {
  display: flex;
  flex-basis: 100%;
  flex-wrap: wrap;
  gap: 0.35rem 1rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.result-body {
  display: grid;
  grid-template-columns: 15rem minmax(0, 1fr);
  gap: 1.1rem;
  align-items: start;
}

.result-sidebar {
  position: sticky;
  top: calc(var(--app-shell-height) + 1rem);
  display: grid;
  gap: 0.75rem;
  padding: 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.result-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0.35rem;
}

.result-grid__item {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  aspect-ratio: 1;
  padding: 0;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 700;
  cursor: pointer;
}

.result-grid__item--correct {
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
  color: var(--color-success);
}

.result-grid__item--wrong {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.result-grid__item--unanswered {
  background: var(--color-surface-muted);
  border-color: var(--color-border);
  color: var(--color-text-subtle);
}

.result-grid__item--pending {
  background: var(--color-primary-soft);
  border-color: var(--color-border-strong);
  color: var(--color-text-muted);
}

.result-grid__item--current {
  border-color: var(--color-text);
  box-shadow: 0 0 0 2px var(--color-primary-soft);
}

.result-legend {
  display: grid;
  gap: 0.3rem;
  margin: 0;
  padding: 0;
  color: var(--color-text-muted);
  font-size: 0.78rem;
  list-style: none;
}

.result-legend li {
  display: flex;
  gap: 0.35rem;
  align-items: center;
}

.result-legend__dot {
  width: 0.65rem;
  height: 0.65rem;
  border-radius: 999px;
}

.result-legend__dot--correct {
  background: var(--color-success);
}

.result-legend__dot--wrong {
  background: var(--color-danger);
}

.result-legend__dot--unanswered {
  background: var(--color-border-strong);
}

.result-legend__dot--pending {
  background: var(--color-primary);
}

.result-detail {
  display: grid;
  gap: 0.85rem;
  min-width: 0;
}

.result-detail__audio {
  width: 100%;
}

.result-card {
  display: grid;
  gap: 0.75rem;
  padding: 1rem 1.15rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-left: 4px solid var(--color-border-strong);
  border-radius: var(--radius-md);
}

.result-card--correct {
  border-left-color: var(--color-success);
}

.result-card--wrong {
  border-left-color: var(--color-danger);
}

.result-card--pending,
.result-card--unanswered {
  border-left-color: var(--color-border-strong);
}

.result-card__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
}

.result-card__number {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 1.65rem;
  height: 1.65rem;
  padding: 0 0.3rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
}

.result-card__type {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.result-card__badge,
.result-card__status {
  margin-left: auto;
  font-size: 0.82rem;
  font-weight: 700;
}

.result-card__badge {
  padding: 0.12rem 0.55rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  color: var(--color-text-muted);
}

.result-card--correct .result-card__status {
  color: var(--color-success);
}

.result-card--wrong .result-card__status {
  color: var(--color-danger);
}

.result-card__prompt {
  margin: 0;
  color: var(--color-text);
  font-size: 1rem;
  line-height: 1.75;
  white-space: pre-wrap;
}

.result-options {
  display: grid;
  gap: 0.45rem;
}

.result-option {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
  padding: 0.55rem 0.65rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.9rem;
}

.result-option__label {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.45rem;
  height: 1.45rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.76rem;
  font-weight: 700;
}

.result-option__text {
  flex: 1 1 8rem;
  min-width: 0;
  line-height: 1.55;
}

.result-option__tag {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  font-weight: 700;
  white-space: nowrap;
}

.result-option--correct {
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
  color: var(--color-success);
}

.result-option--correct .result-option__label {
  background: var(--color-success);
  border-color: var(--color-success);
  color: var(--color-surface);
}

.result-option--wrong {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.result-option--wrong .result-option__label {
  background: var(--color-danger);
  border-color: var(--color-danger);
  color: var(--color-surface);
}

.result-card__group {
  margin: 0;
  padding: 0.55rem 0.7rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.65;
  white-space: pre-line;
}

.result-card__answers {
  display: grid;
  gap: 0.4rem;
  margin: 0;
}

.result-card__row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem 0.75rem;
  font-size: 0.9rem;
}

.result-card__row dt {
  color: var(--color-text-subtle);
}

.result-card__row dd {
  margin: 0;
  color: var(--color-text);
  font-weight: 600;
  white-space: pre-line;
}

.result-card__explanation {
  margin: 0;
  padding: 0.65rem 0.75rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.65;
  white-space: pre-line;
}

.result-card__replay {
  justify-self: start;
  padding: 0.4rem 0.8rem;
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.result-card__replay:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.result-nav {
  position: sticky;
  bottom: 0.5rem;
  display: flex;
  gap: 0.55rem;
  justify-content: flex-end;
  padding: 0.35rem 0 0.15rem;
}

.result-nav__button {
  padding: 0.5rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
}

.result-nav__button--primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-surface);
}

.result-nav__button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

@media (max-width: 899px) {
  .result-body {
    grid-template-columns: minmax(0, 1fr);
  }

  .result-sidebar {
    position: static;
  }

  .result-grid {
    grid-template-columns: repeat(10, minmax(0, 1fr));
    max-height: 11rem;
    overflow-y: auto;
  }

  .result-grid__item {
    aspect-ratio: auto;
    min-height: 2rem;
  }

  .result-summary__toggle {
    margin-left: 0;
  }
}

@media (max-width: 480px) {
  .result-grid {
    grid-template-columns: repeat(5, minmax(0, 1fr));
  }

  .result-summary__value {
    font-size: 1.3rem;
  }
}
</style>
