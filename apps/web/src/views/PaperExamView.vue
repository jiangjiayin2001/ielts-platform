<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import { getPaperSession, savePaperAnswers, startPaperSession, submitPaper } from '../api/papers'
import type {
  PaperAnswerInput,
  PaperSessionData,
  PaperSessionQuestion,
  PaperSkill,
} from '../api/types'
import AppButton from '../components/AppButton.vue'
import AppConfirmDialog from '../components/AppConfirmDialog.vue'
import BrandMark from '../components/BrandMark.vue'
import AnswerCardStrip from '../components/exam/AnswerCardStrip.vue'
import ExamCountdown from '../components/exam/ExamCountdown.vue'
import ExamRunner from '../components/exam/ExamRunner.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { PAPER_EXAM_TEXT, PAPER_SKILLS, paperSkillLabel } from '../constants/papers'
import { ROUTES, paperResultPath } from '../constants/routes'

const SAVE_DEBOUNCE_MS = 800
const SAVE_RETRY_MS = 3000
const DRAFT_PREFIX = 'paper-exam-draft:'

const route = useRoute()
const router = useRouter()

const session = ref<PaperSessionData | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const submitError = ref('')
const isSubmitting = ref(false)
const submitted = ref(false)
const confirmOpen = ref(false)

const answers = ref<Record<number, string | string[]>>({})
const markedNumbers = ref<number[]>([])
const currentNumber = ref(1)
const remainingSeconds = ref(0)

const saveState = ref<'idle' | 'saving' | 'saved' | 'error'>('idle')
const savedAtLabel = ref('')

let deadlineMs = 0
let countdownTimer: ReturnType<typeof setInterval> | null = null
let saveTimer: ReturnType<typeof setTimeout> | null = null
let retryTimer: ReturnType<typeof setTimeout> | null = null
let saveInFlight = false
let pendingResave = false
let autoSubmitTriggered = false

const paperId = computed(() =>
  typeof route.params.paperId === 'string' ? route.params.paperId : '',
)
const skill = computed<PaperSkill | null>(() => {
  const raw = route.params.skill
  return typeof raw === 'string' && (PAPER_SKILLS as readonly string[]).includes(raw)
    ? (raw as PaperSkill)
    : null
})

const allQuestions = computed<PaperSessionQuestion[]>(() => {
  if (!session.value) return []
  return [...(session.value.parts ?? [])]
    .sort((a, b) => a.partOrder - b.partOrder)
    .flatMap((part) => [...(part.questions ?? [])].sort((a, b) => a.number - b.number))
})

const totalQuestions = computed(() => allQuestions.value.length)

function normalizeBlankCount(question: PaperSessionQuestion): number {
  const configured = question.content.blankCount
  if (typeof configured === 'number' && Number.isInteger(configured) && configured > 0) {
    return Math.min(20, configured)
  }
  return 1
}

function isQuestionAnswered(question: PaperSessionQuestion): boolean {
  const value = answers.value[question.number]
  if (question.type === 'MULTIPLE_ANSWER') {
    return Array.isArray(value) && value.some((entry) => entry.trim() !== '')
  }
  if (question.type === 'COMPLETION') {
    if (!Array.isArray(value)) return false
    const count = normalizeBlankCount(question)
    return Array.from({ length: count }, (_, index) => (value[index] ?? '').trim()).every(
      (entry) => entry !== '',
    )
  }
  return typeof value === 'string' && value.trim() !== ''
}

const answeredNumbers = computed<number[]>(() =>
  allQuestions.value
    .filter((question) => isQuestionAnswered(question))
    .map((question) => question.number),
)

const answeredCount = computed(() => answeredNumbers.value.length)
const unansweredCount = computed(() => Math.max(0, totalQuestions.value - answeredCount.value))

const confirmTitle = computed(() => PAPER_EXAM_TEXT.confirmSubmitTitle(unansweredCount.value))

const saveStatusText = computed(() => {
  if (saveState.value === 'saving') return PAPER_EXAM_TEXT.saving
  if (saveState.value === 'error') return PAPER_EXAM_TEXT.saveFailed
  if (saveState.value === 'saved') {
    return `${PAPER_EXAM_TEXT.autoSavedPrefix} ${savedAtLabel.value}`
  }
  return ''
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function draftKey(sessionId: string): string {
  return `${DRAFT_PREFIX}${sessionId}`
}

function activeSessionKey(id: string, examSkill: PaperSkill): string {
  return `paper-session:${id}:${examSkill}`
}

function resultMarkerKey(id: string, examSkill: PaperSkill): string {
  return `paper-result:${id}:${examSkill}`
}

function readStoredSessionId(id: string, examSkill: PaperSkill): string {
  try {
    return window.localStorage.getItem(activeSessionKey(id, examSkill)) ?? ''
  } catch {
    return ''
  }
}

function writeStoredSessionId(id: string, examSkill: PaperSkill, sessionId: string): void {
  try {
    window.localStorage.setItem(activeSessionKey(id, examSkill), sessionId)
  } catch {
    // 忽略本地存储不可用，答题仍以内存状态与后端自动保存为准。
  }
}

function removeStoredSessionId(id: string, examSkill: PaperSkill): void {
  try {
    window.localStorage.removeItem(activeSessionKey(id, examSkill))
  } catch {
    // 忽略本地存储不可用。
  }
}

function persistDraft(): void {
  if (!session.value) return
  try {
    window.localStorage.setItem(draftKey(session.value.sessionId), JSON.stringify(answers.value))
  } catch {
    // 忽略本地存储不可用，失败时后端自动保存仍会重试。
  }
}

function readDraft(sessionId: string): Record<number, string | string[]> | null {
  try {
    const raw = window.localStorage.getItem(draftKey(sessionId))
    if (!raw) return null
    const parsed: unknown = JSON.parse(raw)
    if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) return null
    const result: Record<number, string | string[]> = {}
    for (const [key, value] of Object.entries(parsed as Record<string, unknown>)) {
      const number = Number(key)
      if (!Number.isInteger(number)) continue
      if (typeof value === 'string') result[number] = value
      else if (Array.isArray(value) && value.every((entry) => typeof entry === 'string')) {
        result[number] = [...value]
      }
    }
    return result
  } catch {
    return null
  }
}

function clearDraft(sessionId: string): void {
  try {
    window.localStorage.removeItem(draftKey(sessionId))
  } catch {
    // 忽略本地存储不可用。
  }
}

function restoreAnswers(data: PaperSessionData): Record<number, string | string[]> {
  const restored: Record<number, string | string[]> = {}
  for (const item of data.answers ?? []) {
    if (Array.isArray(item.values)) restored[item.number] = [...item.values]
    else if (typeof item.value === 'string') restored[item.number] = item.value
  }
  const local = readDraft(data.sessionId)
  if (local) {
    for (const [key, value] of Object.entries(local)) {
      const number = Number(key)
      if (!Object.prototype.hasOwnProperty.call(restored, number)) restored[number] = value
      else if (
        (Array.isArray(value) && value.some((entry) => entry.trim() !== '')) ||
        (typeof value === 'string' && value.trim() !== '')
      ) {
        restored[number] = value
      }
    }
  }
  return restored
}

function buildAnswerInputs(): PaperAnswerInput[] {
  const inputs: PaperAnswerInput[] = []
  for (const question of allQuestions.value) {
    const value = answers.value[question.number]
    if (question.type === 'MULTIPLE_ANSWER') {
      if (!Array.isArray(value)) continue
      const values = value.map((entry) => entry.trim()).filter((entry) => entry !== '')
      if (values.length > 0) inputs.push({ questionNumber: question.number, values })
    } else if (question.type === 'COMPLETION') {
      if (!Array.isArray(value)) continue
      const count = normalizeBlankCount(question)
      const values = Array.from({ length: count }, (_, index) => (value[index] ?? '').trim())
      // 契约要求 values 每项非空；未填满时先保留本地草稿，填满后再一并保存。
      if (values.every((entry) => entry !== '')) {
        inputs.push({ questionNumber: question.number, values })
      }
    } else {
      const text = typeof value === 'string' ? value.trim() : ''
      if (text !== '') inputs.push({ questionNumber: question.number, value: text })
    }
  }
  return inputs
}

function clearSaveTimers(): void {
  if (saveTimer !== null) {
    clearTimeout(saveTimer)
    saveTimer = null
  }
  if (retryTimer !== null) {
    clearTimeout(retryTimer)
    retryTimer = null
  }
}

function stopCountdown(): void {
  if (countdownTimer !== null) {
    clearInterval(countdownTimer)
    countdownTimer = null
  }
}

function clockLabel(date: Date): string {
  const hours = String(date.getHours()).padStart(2, '0')
  const minutes = String(date.getMinutes()).padStart(2, '0')
  return `${hours}:${minutes}`
}

async function flushSave(): Promise<void> {
  const current = session.value
  if (!current || submitted.value || isSubmitting.value) return
  if (saveInFlight) {
    pendingResave = true
    return
  }
  const payload = buildAnswerInputs()
  if (payload.length === 0) {
    saveState.value = 'idle'
    return
  }
  saveInFlight = true
  saveState.value = 'saving'
  try {
    await savePaperAnswers(current.sessionId, payload)
    if (!session.value || submitted.value) return
    saveState.value = 'saved'
    savedAtLabel.value = clockLabel(new Date())
    if (pendingResave) {
      pendingResave = false
      scheduleSave()
    }
  } catch {
    if (!session.value || submitted.value) return
    saveState.value = 'error'
    pendingResave = false
    if (retryTimer === null) {
      retryTimer = setTimeout(() => {
        retryTimer = null
        void flushSave()
      }, SAVE_RETRY_MS)
    }
  } finally {
    saveInFlight = false
  }
}

function scheduleSave(): void {
  if (saveTimer !== null) clearTimeout(saveTimer)
  saveTimer = setTimeout(() => {
    saveTimer = null
    void flushSave()
  }, SAVE_DEBOUNCE_MS)
}

function updateRemaining(): void {
  const current = session.value
  if (!current) return
  const raw = Math.ceil((deadlineMs - Date.now()) / 1000)
  remainingSeconds.value = Math.min(current.timeLimitSeconds, Math.max(0, raw))
  if (remainingSeconds.value <= 0 && !submitted.value && !isSubmitting.value) {
    triggerAutoSubmit()
  }
}

function startCountdown(current: PaperSessionData): void {
  stopCountdown()
  const startedAtMs = Date.parse(current.startedAt)
  deadlineMs = Number.isFinite(startedAtMs)
    ? startedAtMs + current.timeLimitSeconds * 1000
    : Date.now() + current.timeLimitSeconds * 1000
  updateRemaining()
  countdownTimer = setInterval(updateRemaining, 1000)
}

function applySession(data: PaperSessionData): void {
  session.value = data
  submitted.value = false
  submitError.value = ''
  autoSubmitTriggered = false
  answers.value = restoreAnswers(data)
  markedNumbers.value = []
  currentNumber.value =
    [...(data.parts ?? [])]
      .flatMap((part) => part.questions ?? [])
      .map((question) => question.number)
      .sort((a, b) => a - b)[0] ?? 1
  saveState.value = 'idle'
  savedAtLabel.value = ''
  startCountdown(data)
}

async function loadSession(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  const id = paperId.value
  const examSkill = skill.value
  if (!id || !examSkill) {
    session.value = null
    loadError.value = '试卷链接不完整，请从真题模拟重新进入'
    isLoading.value = false
    return
  }
  try {
    const storedSessionId = readStoredSessionId(id, examSkill)
    let data: PaperSessionData | null = null
    if (storedSessionId) {
      try {
        data = await getPaperSession(storedSessionId)
      } catch {
        removeStoredSessionId(id, examSkill)
      }
    }
    if (!data) data = await startPaperSession(id, examSkill)
    writeStoredSessionId(id, examSkill, data.sessionId)
    applySession(data)
  } catch (error) {
    session.value = null
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function onAnswerChange(questionNumber: number, value: string | string[]): void {
  if (isSubmitting.value || submitted.value) return
  answers.value = { ...answers.value, [questionNumber]: value }
  currentNumber.value = questionNumber
  persistDraft()
  saveState.value = 'saving'
  scheduleSave()
}

function selectQuestion(questionNumber: number): void {
  if (!allQuestions.value.some((question) => question.number === questionNumber)) return
  currentNumber.value = questionNumber
}

function toggleMark(questionNumber: number): void {
  if (isSubmitting.value || submitted.value) return
  markedNumbers.value = markedNumbers.value.includes(questionNumber)
    ? markedNumbers.value.filter((item) => item !== questionNumber)
    : [...markedNumbers.value, questionNumber]
}

function requestSubmit(): void {
  if (!session.value || isSubmitting.value || submitted.value) return
  submitError.value = ''
  confirmOpen.value = true
}

function cancelSubmitConfirm(): void {
  if (isSubmitting.value) return
  confirmOpen.value = false
}

function triggerAutoSubmit(): void {
  if (autoSubmitTriggered || submitted.value || isSubmitting.value) return
  autoSubmitTriggered = true
  confirmOpen.value = false
  void doSubmit(true)
}

async function doSubmit(auto: boolean): Promise<void> {
  const current = session.value
  const examSkill = skill.value
  if (!current || !examSkill || isSubmitting.value || submitted.value) return
  isSubmitting.value = true
  submitError.value = ''
  confirmOpen.value = false
  clearSaveTimers()
  stopCountdown()
  try {
    const result = await submitPaper(current.sessionId, buildAnswerInputs())
    submitted.value = true
    clearDraft(current.sessionId)
    removeStoredSessionId(paperId.value, examSkill)
    const resultSessionId = result.sessionId || current.sessionId
    try {
      window.localStorage.setItem(resultMarkerKey(paperId.value, examSkill), resultSessionId)
    } catch {
      // 忽略本地存储不可用。
    }
    await router.push({
      path: paperResultPath(paperId.value, examSkill),
      query: {
        sessionId: resultSessionId,
        ...(auto ? { autoSubmitted: '1' } : {}),
      },
    })
  } catch (error) {
    submitError.value = toErrorMessage(error)
    isSubmitting.value = false
    if (!auto) startCountdown(current)
  }
}

async function confirmSubmit(): Promise<void> {
  await doSubmit(false)
}

onMounted(() => {
  void loadSession()
})

onUnmounted(() => {
  stopCountdown()
  clearSaveTimers()
})
</script>

<template>
  <main class="paper-exam">
    <header class="paper-exam__topbar" data-testid="paper-exam-topbar">
      <div class="paper-exam__brand">
        <RouterLink class="paper-exam__brand-link" :to="ROUTES.STUDENT_PRACTICE">
          <BrandMark />
          <span>{{ PAPER_EXAM_TEXT.brand }}</span>
        </RouterLink>
        <span v-if="session" class="paper-exam__paper-title" data-testid="exam-paper-title">
          {{ session.paperTitle }}
        </span>
        <span v-if="session" class="paper-exam__skill" data-testid="exam-paper-skill">
          {{ paperSkillLabel(session.skill) }}
        </span>
      </div>

      <div class="paper-exam__status">
        <span class="paper-exam__timer-label">剩余时间</span>
        <ExamCountdown :remaining-seconds="remainingSeconds" />
        <span class="paper-exam__progress" data-testid="exam-progress">
          已答 {{ answeredCount }} / {{ totalQuestions }}
        </span>
        <span
          v-if="saveStatusText"
          class="paper-exam__save"
          :class="{ 'paper-exam__save--error': saveState === 'error' }"
          data-testid="save-status"
        >
          {{ saveStatusText }}
        </span>
        <AppButton
          type="button"
          class="paper-exam__submit"
          :disabled="!session || isSubmitting || submitted"
          :loading="isSubmitting"
          data-testid="submit-paper-button"
          @click="requestSubmit"
        >
          {{ PAPER_EXAM_TEXT.submitButton }}
        </AppButton>
      </div>
    </header>

    <p v-if="submitError" class="paper-exam__alert" role="alert" data-testid="exam-submit-error">
      {{ submitError }}
    </p>

    <section v-if="isLoading" class="paper-exam__state" role="status" data-testid="exam-loading">
      正在加载试卷…
    </section>

    <section
      v-else-if="loadError"
      class="paper-exam__state paper-exam__state--error"
      role="alert"
      data-testid="exam-load-error"
    >
      <p>{{ loadError }}</p>
      <RouterLink class="paper-exam__back-link" :to="ROUTES.STUDENT_PRACTICE">
        {{ PAPER_EXAM_TEXT.backToCenter }}
      </RouterLink>
    </section>

    <template v-else-if="session">
      <ExamRunner
        :session="session"
        :answers="answers"
        :current-number="currentNumber"
        :marked-numbers="markedNumbers"
        :disabled="isSubmitting || submitted"
        @answer-change="onAnswerChange"
        @select-question="selectQuestion"
        @toggle-mark="toggleMark"
      />

      <div class="paper-exam__bottom">
        <AnswerCardStrip
          :questions="allQuestions"
          :answered-numbers="answeredNumbers"
          :current-number="currentNumber"
          :marked-numbers="markedNumbers"
          :disabled="isSubmitting || submitted"
          @select="selectQuestion"
        />
      </div>
    </template>

    <AppConfirmDialog
      :open="confirmOpen"
      :title="confirmTitle"
      :description="PAPER_EXAM_TEXT.confirmSubmitDescription"
      :confirm-text="PAPER_EXAM_TEXT.confirmSubmitOk"
      :cancel-text="PAPER_EXAM_TEXT.confirmSubmitCancel"
      :loading="isSubmitting"
      @confirm="confirmSubmit"
      @cancel="cancelSubmitConfirm"
    />
  </main>
</template>

<style scoped>
.paper-exam {
  min-height: calc(100vh - var(--app-shell-height));
  background: var(--color-bg);
}

.paper-exam__topbar {
  position: sticky;
  top: var(--app-shell-height);
  z-index: 30;
  display: flex;
  flex-wrap: wrap;
  gap: 0.65rem 1rem;
  align-items: center;
  justify-content: space-between;
  padding: 0.6rem clamp(0.9rem, 2.5vw, 1.75rem);
  background: var(--color-exam-bar);
  color: var(--color-exam-bar-text);
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.16);
}

.paper-exam__brand {
  display: flex;
  flex-wrap: wrap;
  gap: 0.65rem;
  align-items: center;
  min-width: 0;
}

.paper-exam__brand-link {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  color: var(--color-exam-bar-text);
  font-size: 0.9rem;
  font-weight: 700;
  text-decoration: none;
  white-space: nowrap;
}

.paper-exam__brand-link:hover {
  color: var(--color-primary-soft);
  text-decoration: none;
}

.paper-exam__paper-title {
  overflow: hidden;
  max-width: 24rem;
  color: var(--color-exam-bar-text);
  font-size: 0.94rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.paper-exam__skill {
  padding: 0.15rem 0.55rem;
  background: rgba(255, 255, 255, 0.14);
  border-radius: 999px;
  color: var(--color-exam-bar-muted);
  font-size: 0.78rem;
  font-weight: 600;
  white-space: nowrap;
}

.paper-exam__status {
  display: flex;
  flex-wrap: wrap;
  gap: 0.55rem 0.75rem;
  align-items: center;
}

.paper-exam__timer-label {
  color: var(--color-exam-bar-muted);
  font-size: 0.8rem;
}

.paper-exam__progress {
  color: var(--color-exam-bar-text);
  font-size: 0.86rem;
  font-weight: 600;
  white-space: nowrap;
}

.paper-exam__save {
  color: var(--color-exam-bar-muted);
  font-size: 0.78rem;
  white-space: nowrap;
}

.paper-exam__save--error {
  color: #fca5a5;
}

.paper-exam__submit {
  width: auto;
  padding: 0.42rem 1rem;
  font-size: 0.86rem;
}

.paper-exam__alert {
  margin: 0;
  padding: 0.65rem 1rem;
  background: var(--color-danger-soft);
  border-bottom: 1px solid var(--color-danger-border);
  color: var(--color-danger);
  font-size: 0.88rem;
}

.paper-exam__state {
  display: grid;
  gap: 0.75rem;
  justify-items: center;
  width: min(100%, 40rem);
  margin: 3rem auto;
  padding: 2rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.paper-exam__state--error {
  color: var(--color-danger);
}

.paper-exam__back-link {
  font-weight: 600;
}

.paper-exam__bottom {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 25;
  background: var(--color-surface);
  box-shadow: 0 -4px 14px rgba(15, 23, 42, 0.08);
}

@media (min-width: 1100px) {
  .paper-exam__bottom {
    padding-left: 0;
  }
}
</style>
