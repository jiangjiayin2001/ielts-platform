<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import { getPaperSession, savePaperAnswers, startPaperSession, submitPaper } from '../api/papers'
import type {
  PaperAnswerInput,
  PaperPart,
  PaperSessionData,
  PaperSessionQuestion,
  PaperSkill,
  WritingTaskType,
} from '../api/types'
import { submitReview } from '../api/writing'
import AppConfirmDialog from '../components/AppConfirmDialog.vue'
import AnswerCardStrip from '../components/exam/AnswerCardStrip.vue'
import ExamNoteEditor from '../components/exam/ExamNoteEditor.vue'
import ExamNotesPanel from '../components/exam/ExamNotesPanel.vue'
import ExamRunner from '../components/exam/ExamRunner.vue'
import ExamShell from '../components/exam/ExamShell.vue'
import HighlightToolbar from '../components/exam/HighlightToolbar.vue'
import { useTextHighlights, type TextNote } from '../composables/useTextHighlights'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import {
  PAPER_EXAM_TEXT,
  PAPER_SKILLS,
  paperQuestionTypeLabel,
  paperSkillLabel,
} from '../constants/papers'
import { PRACTICE_SPEAKING_PART_LABELS, countEnglishWords } from '../constants/practice'
import { ROUTES, paperResultPath, writingReviewDetailPath } from '../constants/routes'
import {
  clampNoteText,
  rangeInHighlightScope,
  rangeToolbarPosition,
  scrollRangeIntoView,
  sortNotesByAnchor,
} from '../utils/examMarks'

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
const paused = ref(false)
const writingImageOpen = ref(false)
const notesOpen = ref(false)

const answers = ref<Record<number, string | string[]>>({})
const markedNumbers = ref<number[]>([])
const currentNumber = ref(1)
const remainingSeconds = ref(0)
const saveState = ref<'idle' | 'saving' | 'saved' | 'error'>('idle')
const savedAtLabel = ref('')

const highlightRootRef = ref<HTMLElement | null>(null)
const highlightVisible = ref(false)
const highlightX = ref(0)
const highlightY = ref(0)
const noteEditor = ref<{ top: number; left: number; text: string } | null>(null)

let pendingRange: Range | null = null
let deadlineMs = 0
let countdownTimer: ReturnType<typeof setInterval> | null = null
let saveTimer: ReturnType<typeof setTimeout> | null = null
let retryTimer: ReturnType<typeof setTimeout> | null = null
let saveInFlight = false
let pendingResave = false
let autoSubmitTriggered = false

const sessionIdRef = computed(() => session.value?.sessionId ?? '')
const {
  notes,
  restoreMarks,
  addHighlightFromRange,
  addNoteFromRange,
  removeHighlightAtTarget,
  removeNote,
  clearNotes,
  findAnchorRange,
} = useTextHighlights(sessionIdRef, highlightRootRef)

const paperId = computed(() =>
  typeof route.params.paperId === 'string' ? route.params.paperId : '',
)
const skill = computed<PaperSkill | null>(() => {
  const raw = route.params.skill
  return typeof raw === 'string' && (PAPER_SKILLS as readonly string[]).includes(raw)
    ? (raw as PaperSkill)
    : null
})

const sortedParts = computed<PaperPart[]>(() =>
  [...(session.value?.parts ?? [])].sort((a, b) => a.partOrder - b.partOrder),
)

const allQuestions = computed<PaperSessionQuestion[]>(() =>
  sortedParts.value.flatMap((part) =>
    [...(part.questions ?? [])].sort((a, b) => a.number - b.number),
  ),
)

const totalQuestions = computed(() => allQuestions.value.length)
const disabled = computed(() => isSubmitting.value || submitted.value)

const currentQuestion = computed<PaperSessionQuestion | null>(
  () =>
    allQuestions.value.find((question) => question.number === currentNumber.value) ??
    allQuestions.value[0] ??
    null,
)

function partHeading(part: PaperPart): string {
  const label = part.partLabel?.trim()
  return label ? label : `Part ${part.partOrder}`
}

const currentPart = computed<PaperPart | null>(() => {
  const number = currentQuestion.value?.number
  if (number !== undefined) {
    const found = sortedParts.value.find((part) =>
      (part.questions ?? []).some((question) => question.number === number),
    )
    if (found) return found
  }
  return sortedParts.value[0] ?? null
})

// 机考形态：一个 Part 一个 Part 作答，底部只列当前 Part 的题号，用按钮翻到下一个 Part。
const currentPartQuestions = computed<PaperSessionQuestion[]>(() => {
  const part = currentPart.value
  if (!part) return allQuestions.value
  return [...(part.questions ?? [])].sort((a, b) => a.number - b.number)
})

const partIndex = computed(() => {
  const part = currentPart.value
  if (!part) return 0
  const index = sortedParts.value.findIndex((item) => item.id === part.id)
  return index >= 0 ? index : 0
})

const partCount = computed(() => sortedParts.value.length)
const canGoPrevPart = computed(() => partIndex.value > 0)
const canGoNextPart = computed(() => partIndex.value < partCount.value - 1)

const partIndicatorLabel = computed(() =>
  partCount.value > 1 ? PAPER_EXAM_TEXT.partIndicator(partIndex.value + 1, partCount.value) : '',
)

const nextPartHint = computed(() => {
  const next = sortedParts.value[partIndex.value + 1]
  return next ? `${PAPER_EXAM_TEXT.nextPart}：${partHeading(next)} · ${next.title}` : ''
})

const readingParts = computed(() =>
  sortedParts.value.filter((part) => (part.passageText ?? '').trim() !== ''),
)

// 机考形态：一次只看当前 Part 的文章，避免整卷 40 题/三篇文章同时上屏。
const visibleReadingParts = computed(() => {
  const all = readingParts.value
  if (all.length <= 1) return all
  const active = currentPart.value
  if (!active) return all.slice(0, 1)
  const hit = all.find((part) => part.id === active.id)
  return hit ? [hit] : all.slice(0, 1)
})

const audioSrc = computed(() => {
  if (session.value?.skill !== 'LISTENING') return ''
  return currentPart.value?.audioUrl ?? ''
})

const singleColumn = computed(() => session.value?.skill === 'LISTENING')

const subtitle = computed(() => {
  if (!session.value) return ''
  if (session.value.skill === 'WRITING') {
    const list = writingQuestions.value
    const index = activeWritingIndex.value
    if (!list[index]) return ''
    return `${PAPER_EXAM_TEXT.taskLabel(index)} · ${PAPER_EXAM_TEXT.writingPromptTitle}`
  }
  const part = currentPart.value
  if (!part) return ''
  return `${partHeading(part)} · ${part.title}`
})

interface GroupRange {
  key: string
  numbers: number[]
}

const questionGroups = computed<GroupRange[]>(() => {
  const groups: GroupRange[] = []
  for (const part of sortedParts.value) {
    const byKey = new Map<string, GroupRange>()
    for (const question of [...(part.questions ?? [])].sort((a, b) => a.number - b.number)) {
      const groupKey = question.content.groupKey?.trim()
      const key = groupKey ? `g:${part.id}:${groupKey}` : `q:${question.id}`
      let group = byKey.get(key)
      if (!group) {
        group = { key, numbers: [] }
        byKey.set(key, group)
        groups.push(group)
      }
      group.numbers.push(question.number)
    }
  }
  return groups
})

const currentGroupNumbers = computed<number[]>(() => {
  const group = questionGroups.value.find((entry) => entry.numbers.includes(currentNumber.value))
  if (group) return group.numbers
  return allQuestions.value.map((question) => question.number)
})

const currentGroupRangeLabel = computed(() => {
  if (currentGroupNumbers.value.length === 0) return ''
  const from = Math.min(...currentGroupNumbers.value)
  const to = Math.max(...currentGroupNumbers.value)
  return PAPER_EXAM_TEXT.questionRangeLabel(from, to)
})

const writingQuestions = computed<PaperSessionQuestion[]>(() =>
  session.value?.skill === 'WRITING' ? allQuestions.value : [],
)

const activeWritingIndex = computed(() => {
  const index = writingQuestions.value.findIndex(
    (question) => question.number === currentNumber.value,
  )
  return index >= 0 ? index : 0
})

const writingQuestion = computed<PaperSessionQuestion | null>(
  () => writingQuestions.value[activeWritingIndex.value] ?? null,
)

const writingAnswer = computed(() => {
  const question = writingQuestion.value
  if (!question) return ''
  const value = answers.value[question.number]
  return typeof value === 'string' ? value : ''
})

const writingWordCount = computed(() => countEnglishWords(writingAnswer.value))

const writingMinWords = computed(() => {
  const configured = writingQuestion.value?.content.minWords
  if (typeof configured === 'number' && configured > 0) return configured
  return activeWritingIndex.value === 0 ? 150 : 250
})

const writingWordsToGo = computed(() => Math.max(0, writingMinWords.value - writingWordCount.value))

const writingImageUrl = computed(() => writingQuestion.value?.content.imageUrl ?? '')

// —— 单篇作文提交批改（不交整卷）——
const reviewSubmitting = ref(false)
const reviewError = ref('')
const submittedReviewId = ref('')

const writingTaskType = computed<WritingTaskType>(() =>
  activeWritingIndex.value === 0 ? 'TASK1' : 'TASK2',
)

async function submitWritingTask(): Promise<void> {
  const question = writingQuestion.value
  const essay = writingAnswer.value.trim()
  if (!question || !essay || reviewSubmitting.value || disabled.value) return
  reviewSubmitting.value = true
  reviewError.value = ''
  submittedReviewId.value = ''
  try {
    const result = await submitReview({
      taskType: writingTaskType.value,
      promptText: question.content.prompt ?? '',
      essayText: essay,
      sessionId: session.value?.sessionId ?? null,
      questionId: question.id ?? null,
    })
    submittedReviewId.value = result.reviewId
  } catch (error) {
    reviewError.value =
      error instanceof ApiClientError
        ? error.message
        : formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
  } finally {
    reviewSubmitting.value = false
  }
}

const speakingPartLabel = computed(() => {
  const part = currentQuestion.value?.content.part
  if (!part) return ''
  return PRACTICE_SPEAKING_PART_LABELS[part] ?? part
})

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
  paused.value = false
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
    const querySessionId = typeof route.query.sessionId === 'string' ? route.query.sessionId : ''
    const storedSessionId = querySessionId || readStoredSessionId(id, examSkill)
    let data: PaperSessionData | null = null
    if (storedSessionId) {
      try {
        const loaded = await getPaperSession(storedSessionId)
        // 已交卷的会话不能再用：清掉本地记录，重新开一次作答（「再练一遍」走这条路）。
        if (loaded.status === 'SUBMITTED') {
          removeStoredSessionId(id, examSkill)
        } else {
          data = loaded
        }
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

function jumpToQuestion(questionNumber: number): void {
  selectQuestion(questionNumber)
  void nextTick(() => {
    document
      .getElementById(`exam-q-${questionNumber}`)
      ?.scrollIntoView?.({ block: 'start', behavior: 'smooth' })
  })
}

function partFirstNumber(part: PaperPart | null | undefined): number | null {
  const numbers = (part?.questions ?? []).map((question) => question.number)
  return numbers.length > 0 ? Math.min(...numbers) : null
}

function goToPartByOffset(offset: number): void {
  if (disabled.value) return
  const target = sortedParts.value[partIndex.value + offset]
  const number = partFirstNumber(target)
  if (number === null) return
  jumpToQuestion(number)
}

function selectWritingTask(index: number): void {
  const question = writingQuestions.value[index]
  if (!question) return
  selectQuestion(question.number)
}

function onWritingInput(event: Event): void {
  const question = writingQuestion.value
  if (!question) return
  const value = (event.target as HTMLTextAreaElement).value
  onAnswerChange(question.number, value)
}

function toggleMark(questionNumber: number): void {
  if (isSubmitting.value || submitted.value) return
  markedNumbers.value = markedNumbers.value.includes(questionNumber)
    ? markedNumbers.value.filter((item) => item !== questionNumber)
    : [...markedNumbers.value, questionNumber]
}

function togglePause(): void {
  if (!session.value || disabled.value) return
  paused.value = !paused.value
  if (paused.value) hideSelectionTools()
}

function quitExam(): void {
  void router.push(ROUTES.STUDENT_PRACTICE)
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

function hideSelectionTools(): void {
  highlightVisible.value = false
  noteEditor.value = null
  pendingRange = null
}

function clearSelection(): void {
  window.getSelection()?.removeAllRanges()
}

function onSelectionEnd(): void {
  if (!session.value || disabled.value || paused.value) return
  const selection = window.getSelection()
  if (!selection || selection.rangeCount === 0 || selection.isCollapsed) {
    hideSelectionTools()
    return
  }
  const range = selection.getRangeAt(0)
  const text = range.toString().trim()
  if (text.length < 2 || !rangeInHighlightScope(range, highlightRootRef.value)) {
    hideSelectionTools()
    return
  }
  pendingRange = range.cloneRange()
  const position = rangeToolbarPosition(range, window.innerWidth || 1024)
  highlightX.value = position.x
  highlightY.value = position.y
  highlightVisible.value = true
}

function onRootClick(event: MouseEvent): void {
  removeHighlightAtTarget(event.target)
}

function applyHighlight(): void {
  if (!pendingRange) return
  addHighlightFromRange(pendingRange)
  clearSelection()
  hideSelectionTools()
}

function openNoteEditor(): void {
  if (!pendingRange) return
  noteEditor.value = { top: highlightY.value, left: highlightX.value, text: '' }
  highlightVisible.value = false
  clearSelection()
}

function saveNote(): void {
  if (!pendingRange || !noteEditor.value) return
  const text = clampNoteText(noteEditor.value.text)
  if (!text) return
  addNoteFromRange(pendingRange, text)
  notesOpen.value = true
  clearSelection()
  hideSelectionTools()
}

function cancelNoteEditor(): void {
  noteEditor.value = null
  clearSelection()
  pendingRange = null
}

function openNotes(): void {
  notesOpen.value = true
}

function closeNotes(): void {
  notesOpen.value = false
}

const sortedNotes = computed(() => sortNotesByAnchor(notes.value, highlightRootRef.value))

function jumpToNote(note: TextNote): void {
  scrollRangeIntoView(findAnchorRange(note.anchorText))
  closeNotes()
}

function deleteNote(noteId: string): void {
  removeNote(noteId)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape') return
  if (writingImageOpen.value) {
    writingImageOpen.value = false
    return
  }
  if (noteEditor.value) {
    cancelNoteEditor()
    return
  }
  if (highlightVisible.value) {
    hideSelectionTools()
    return
  }
  if (notesOpen.value) closeNotes()
}

watch(
  () => sessionIdRef.value,
  async (id) => {
    if (!id) return
    await nextTick()
    restoreMarks(true)
  },
)

watch(
  () => currentNumber.value,
  async (number) => {
    await nextTick()
    document
      .getElementById(`exam-q-${number}`)
      ?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
  },
)

onMounted(() => {
  document.addEventListener('keydown', onKeydown)
  void loadSession()
})

onUnmounted(() => {
  document.removeEventListener('keydown', onKeydown)
  stopCountdown()
  clearSaveTimers()
})
</script>

<template>
  <main
    ref="highlightRootRef"
    class="paper-exam"
    data-testid="paper-exam-root"
    @mouseup="onSelectionEnd"
    @keyup="onSelectionEnd"
    @click="onRootClick"
  >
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
      <ExamShell
        :title="session.paperTitle"
        :subtitle="subtitle"
        :remaining-seconds="remainingSeconds"
        :paused="paused"
        :show-pause="true"
        :show-submit="true"
        :show-quit="true"
        :audio-src="audioSrc"
        :single-column="singleColumn"
        :submit-disabled="disabled"
        :submit-loading="isSubmitting"
        @quit="quitExam"
        @toggle-pause="togglePause"
        @submit="requestSubmit"
      >
        <template #header-meta>
          <span class="paper-exam__skill" data-testid="exam-paper-skill">
            {{ paperSkillLabel(session.skill) }}
          </span>
        </template>

        <template #header-actions>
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
          <button
            type="button"
            class="paper-exam__notes-button"
            data-testid="notes-button"
            @click="openNotes"
          >
            {{ PAPER_EXAM_TEXT.notesButton(notes.length) }}
          </button>
        </template>

        <template #material>
          <div
            v-if="session.skill === 'READING'"
            class="exam-material exam-reading"
            data-testid="exam-material"
            data-highlight-scope
          >
            <section v-if="readingParts.length === 0" class="exam-reading__block">
              <h2 class="exam-reading__title">{{ PAPER_EXAM_TEXT.passageTitle }}</h2>
              <p class="exam-reading__hint">本部分暂无阅读原文</p>
            </section>
            <section
              v-for="part in visibleReadingParts"
              :key="part.id"
              class="exam-reading__block"
              data-testid="exam-passage"
            >
              <h2 class="exam-reading__title">{{ partHeading(part) }} · {{ part.title }}</h2>
              <p v-if="part.instructions" class="exam-reading__instructions">
                {{ part.instructions }}
              </p>
              <p class="exam-reading__passage">{{ part.passageText }}</p>
            </section>
          </div>

          <div
            v-else-if="session.skill === 'LISTENING'"
            class="exam-material"
            data-testid="exam-listening"
          >
            <section v-if="currentPart" class="exam-reading__block">
              <p class="exam-material__eyebrow">{{ paperSkillLabel(session.skill) }}</p>
              <h2 class="exam-reading__title">
                {{ partHeading(currentPart) }} · {{ currentPart.title }}
              </h2>
              <p v-if="currentPart.instructions" class="exam-reading__instructions">
                {{ currentPart.instructions }}
              </p>
              <p v-if="!currentPart.audioUrl" class="exam-reading__hint">本部分暂无音频</p>
            </section>
          </div>

          <div
            v-else-if="session.skill === 'WRITING'"
            class="exam-material exam-writing-material"
            data-testid="exam-writing-material"
            data-highlight-scope
          >
            <div class="exam-writing-tabs" role="tablist" aria-label="写作任务">
              <button
                v-for="(task, index) in writingQuestions"
                :key="task.id"
                type="button"
                role="tab"
                class="exam-writing-tab"
                :class="{ 'exam-writing-tab--active': activeWritingIndex === index }"
                :aria-selected="activeWritingIndex === index"
                :data-testid="`writing-task-tab-${index}`"
                @click="selectWritingTask(index)"
              >
                {{ PAPER_EXAM_TEXT.taskLabel(index) }}
              </button>
            </div>
            <template v-if="writingQuestion">
              <p class="exam-material__eyebrow">{{ PAPER_EXAM_TEXT.writingPromptTitle }}</p>
              <h2 class="exam-reading__title">
                {{ PAPER_EXAM_TEXT.taskLabel(activeWritingIndex) }}
              </h2>
              <p class="exam-writing-material__prompt">{{ writingQuestion.content.prompt }}</p>
              <button
                v-if="writingImageUrl"
                type="button"
                class="exam-writing-material__image-button"
                data-testid="writing-image-button"
                :aria-label="PAPER_EXAM_TEXT.writingImageAlt"
                @click="writingImageOpen = true"
              >
                <img
                  class="exam-writing-material__image"
                  :src="writingImageUrl"
                  :alt="PAPER_EXAM_TEXT.writingImageAlt"
                />
              </button>
              <p class="exam-reading__hint" data-testid="exam-writing-min-words">
                {{ PAPER_EXAM_TEXT.essayMinWords(writingMinWords) }}
              </p>
            </template>
            <p v-else class="exam-reading__hint">本部分暂无写作题</p>
          </div>

          <div
            v-else-if="session.skill === 'SPEAKING'"
            class="exam-material"
            data-testid="exam-speaking-material"
            data-highlight-scope
          >
            <section v-if="currentQuestion" class="exam-reading__block">
              <p class="exam-material__eyebrow">{{ PAPER_EXAM_TEXT.speakingPromptTitle }}</p>
              <span v-if="speakingPartLabel" class="exam-speaking-part">
                {{ speakingPartLabel }}
              </span>
              <h2 class="exam-reading__title">
                {{ paperQuestionTypeLabel(currentQuestion.type) }}
              </h2>
              <p class="exam-writing-material__prompt">{{ currentQuestion.content.prompt }}</p>
              <ul
                v-if="(currentQuestion.content.bulletPoints ?? []).length > 0"
                class="exam-speaking-points"
              >
                <li v-for="(point, index) in currentQuestion.content.bulletPoints" :key="index">
                  {{ point }}
                </li>
              </ul>
            </section>
          </div>
        </template>

        <template #questions>
          <div v-if="session.skill === 'WRITING'" class="exam-writing" data-testid="exam-writing">
            <textarea
              class="exam-writing__input"
              :value="writingAnswer"
              :disabled="disabled"
              :aria-label="PAPER_EXAM_TEXT.writingAnswerLabel"
              data-testid="exam-writing-input"
              @input="onWritingInput"
            />
            <div class="exam-writing__footer">
              <span class="exam-writing__count" data-testid="exam-writing-word-count">
                {{ PAPER_EXAM_TEXT.wordCountLabel(writingWordCount) }}
              </span>
              <span
                v-if="writingWordsToGo > 0"
                class="exam-writing__remaining"
                data-testid="exam-writing-words-to-go"
              >
                {{ PAPER_EXAM_TEXT.wordsToGo(writingWordsToGo) }}
              </span>
              <button
                type="button"
                class="exam-writing__submit"
                :disabled="disabled || reviewSubmitting || writingAnswer.trim() === ''"
                data-testid="exam-writing-submit-task"
                @click="submitWritingTask"
              >
                {{ reviewSubmitting ? '提交中…' : PAPER_EXAM_TEXT.submitTask }}
              </button>
            </div>
            <p
              v-if="submittedReviewId"
              class="exam-writing__review-hint"
              data-testid="exam-writing-review-submitted"
            >
              已提交批改，去
              <RouterLink :to="writingReviewDetailPath(submittedReviewId)">批改报告</RouterLink>
              看结果。
            </p>
            <p
              v-else-if="reviewError"
              class="exam-writing__review-error"
              data-testid="exam-writing-review-error"
            >
              {{ reviewError }}
            </p>
          </div>

          <template v-else>
            <div
              v-if="session.skill === 'READING' && currentGroupRangeLabel"
              class="exam-reading-nav"
              data-testid="exam-question-group-nav"
            >
              <span class="exam-reading-nav__range" data-testid="question-range-label">
                {{ currentGroupRangeLabel }}
              </span>
              <div class="exam-reading-nav__numbers">
                <button
                  v-for="number in currentGroupNumbers"
                  :key="number"
                  type="button"
                  class="exam-reading-nav__number"
                  :class="{ 'exam-reading-nav__number--active': number === currentNumber }"
                  :aria-current="number === currentNumber ? 'true' : undefined"
                  :aria-label="`${PAPER_EXAM_TEXT.questionPrefix}${number}${PAPER_EXAM_TEXT.questionNumberSuffix}`"
                  :data-testid="`mini-nav-${number}`"
                  @click="jumpToQuestion(number)"
                >
                  {{ number }}
                </button>
              </div>
            </div>

            <ExamRunner
              :session="session"
              :answers="answers"
              :current-number="currentNumber"
              :marked-numbers="markedNumbers"
              :only-part-id="currentPart?.id ?? ''"
              :disabled="disabled"
              @answer-change="onAnswerChange"
              @select-question="selectQuestion"
              @toggle-mark="toggleMark"
            />
          </template>
        </template>

        <template #footer>
          <div class="exam-partbar" data-testid="exam-part-bar">
            <button
              type="button"
              class="exam-partbar__nav"
              :disabled="disabled || !canGoPrevPart"
              :aria-label="PAPER_EXAM_TEXT.prevPart"
              data-testid="exam-part-prev"
              @click="goToPartByOffset(-1)"
            >
              ‹ {{ PAPER_EXAM_TEXT.prevPart }}
            </button>

            <span
              v-if="partIndicatorLabel"
              class="exam-partbar__progress"
              data-testid="exam-part-progress"
            >
              {{ partIndicatorLabel }}
            </span>

            <AnswerCardStrip
              :questions="currentPartQuestions"
              :answered-numbers="answeredNumbers"
              :current-number="currentNumber"
              :marked-numbers="markedNumbers"
              :disabled="disabled"
              @select="selectQuestion"
              @toggle-mark="toggleMark"
            />

            <button
              type="button"
              class="exam-partbar__nav exam-partbar__nav--next"
              :disabled="disabled || !canGoNextPart"
              :aria-label="PAPER_EXAM_TEXT.nextPart"
              :title="nextPartHint || PAPER_EXAM_TEXT.lastPartHint"
              data-testid="exam-part-next"
              @click="goToPartByOffset(1)"
            >
              {{ PAPER_EXAM_TEXT.nextPart }} ›
            </button>
          </div>
        </template>
      </ExamShell>

      <HighlightToolbar
        :visible="highlightVisible"
        :x="highlightX"
        :y="highlightY"
        @highlight="applyHighlight"
        @note="openNoteEditor"
        @cancel="hideSelectionTools"
      />

      <ExamNoteEditor
        v-if="noteEditor"
        v-model:text="noteEditor.text"
        :top="noteEditor.top"
        :left="noteEditor.left"
        @save="saveNote"
        @cancel="cancelNoteEditor"
      />

      <ExamNotesPanel
        v-if="notesOpen"
        :title="PAPER_EXAM_TEXT.notesTitle"
        :notes="sortedNotes"
        :empty-text="PAPER_EXAM_TEXT.notesEmpty"
        @close="closeNotes"
        @jump="jumpToNote"
        @remove="deleteNote"
        @clear="clearNotes"
      />

      <div
        v-if="writingImageOpen && writingImageUrl"
        class="exam-image-preview"
        role="dialog"
        aria-modal="true"
        data-testid="writing-image-preview"
        @mouseup.stop
        @click.self="writingImageOpen = false"
      >
        <button
          type="button"
          class="exam-image-preview__close"
          data-testid="writing-image-close"
          @click="writingImageOpen = false"
        >
          {{ PAPER_EXAM_TEXT.closeImage }}
        </button>
        <img
          class="exam-image-preview__image"
          :src="writingImageUrl"
          :alt="PAPER_EXAM_TEXT.writingImageAlt"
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
  position: relative;
  height: 100vh;
  height: 100dvh;
  min-height: 0;
  background: var(--color-bg);
  color: var(--color-text);
  overflow: hidden;
}

.paper-exam :deep(mark.exam-highlight) {
  color: inherit;
  border-radius: 2px;
  cursor: pointer;
}

.paper-exam :deep(.exam-highlight-block) {
  border-radius: var(--radius-sm);
}

.paper-exam__skill {
  padding: 0.12rem 0.5rem;
  background: var(--color-exam-divider);
  border-radius: 999px;
  color: var(--color-exam-bar-text);
  font-size: 0.76rem;
  font-weight: 600;
  white-space: nowrap;
}

.paper-exam__progress,
.paper-exam__save {
  color: var(--color-exam-bar-muted);
  font-size: 0.78rem;
  font-weight: 600;
  white-space: nowrap;
}

.paper-exam__save--error {
  color: var(--color-danger-soft);
}

.paper-exam__notes-button {
  padding: 0.3rem 0.65rem;
  background: var(--color-exam-divider);
  border: 1px solid var(--color-exam-divider);
  border-radius: var(--radius-sm);
  color: var(--color-exam-bar-text);
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.paper-exam__notes-button:hover {
  background: var(--color-primary);
  border-color: var(--color-primary);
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

.exam-material {
  display: grid;
  gap: 1rem;
  align-content: start;
  min-width: 0;
  padding: 1rem clamp(0.85rem, 2vw, 1.5rem) 2.5rem;
}

.exam-reading {
  max-width: 100%;
}

.exam-reading__block {
  display: grid;
  gap: 0.65rem;
  padding: 1rem 1.1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.exam-reading__title {
  margin: 0;
  font-size: 1rem;
}

.exam-reading__instructions {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.7;
  white-space: pre-line;
}

.exam-reading__passage {
  max-width: 68ch;
  margin: 0;
  color: var(--color-text);
  font-size: calc(16px * var(--exam-text-scale, 1));
  line-height: 1.9;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.exam-reading__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.exam-material__eyebrow {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.exam-writing-material {
  align-content: start;
}

.exam-writing-tabs {
  display: flex;
  gap: 0.4rem;
}

.exam-writing-tab {
  padding: 0.4rem 0.75rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-writing-tab--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-surface);
}

.exam-writing-material__prompt {
  margin: 0;
  color: var(--color-text);
  font-size: 1rem;
  line-height: 1.8;
  white-space: pre-wrap;
}

.exam-writing-material__image-button {
  display: flex;
  justify-self: start;
  max-width: 100%;
  padding: 0.25rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  cursor: zoom-in;
}

/* 题目配图按视口高度收着点，避免一张图把任务文字和「不少于 N 词」挤出左栏。点图仍可放大看。 */
.exam-writing-material__image {
  display: block;
  width: auto;
  max-width: 100%;
  height: auto;
  max-height: clamp(220px, 46vh, 520px);
  object-fit: contain;
  border-radius: var(--radius-sm);
}

.exam-speaking-part {
  justify-self: start;
  padding: 0.18rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.78rem;
  font-weight: 700;
}

.exam-speaking-points {
  display: grid;
  gap: 0.35rem;
  margin: 0;
  padding-left: 1.2rem;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.65;
}

.exam-reading-nav {
  position: sticky;
  top: 0;
  z-index: 8;
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 0.55rem clamp(0.85rem, 2vw, 1.5rem);
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-border);
}

.exam-reading-nav__range {
  color: var(--color-text);
  font-size: 0.86rem;
  font-weight: 700;
  white-space: nowrap;
}

.exam-reading-nav__numbers {
  display: flex;
  gap: 0.25rem;
  min-width: 0;
  overflow-x: auto;
  padding: 0.1rem;
}

.exam-reading-nav__number {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 1.75rem;
  height: 1.75rem;
  padding: 0;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.78rem;
  font-weight: 700;
  cursor: pointer;
}

.exam-reading-nav__number--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-surface);
}

.exam-writing {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
  height: 100%;
  min-height: 320px;
  padding: 1rem clamp(0.85rem, 2vw, 1.5rem);
}

.exam-writing__input {
  flex: 1 1 auto;
  width: 100%;
  min-height: 280px;
  padding: 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text);
  font-size: 16px;
  line-height: 1.7;
  resize: none;
}

.exam-writing__input:focus {
  border-color: var(--color-primary);
  outline: none;
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

.exam-writing__footer {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 0.45rem 0.75rem;
  align-items: center;
  padding-top: 0.65rem;
  border-top: 1px solid var(--color-border);
}

.exam-writing__count {
  margin-right: auto;
  color: var(--color-text);
  font-size: 0.86rem;
  font-weight: 600;
}

.exam-writing__remaining {
  color: var(--color-danger);
  font-size: 0.82rem;
  font-weight: 600;
}

.exam-writing__submit {
  padding: 0.45rem 0.9rem;
  background: var(--color-primary);
  border: 1px solid var(--color-primary);
  border-radius: var(--radius-sm);
  color: var(--color-surface);
  font-size: 0.86rem;
  font-weight: 700;
  cursor: pointer;
}

.exam-writing__submit:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.exam-writing__review-hint,
.exam-writing__review-error {
  margin: 0;
  font-size: 0.82rem;
}

.exam-writing__review-hint {
  color: var(--color-primary);
}

.exam-writing__review-hint a {
  color: var(--color-primary);
  font-weight: 700;
}

.exam-writing__review-error {
  color: var(--color-danger);
}

.exam-image-preview {
  position: fixed;
  inset: 0;
  z-index: 80;
  display: grid;
  gap: 0.75rem;
  place-items: center;
  padding: 1.25rem;
  background: var(--color-backdrop);
}

.exam-image-preview__close {
  position: absolute;
  top: 1rem;
  right: 1rem;
  padding: 0.4rem 0.8rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.85rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-image-preview__image {
  max-width: 100%;
  max-height: 90vh;
  background: var(--color-surface);
  border-radius: var(--radius-sm);
  object-fit: contain;
}

.exam-partbar {
  display: flex;
  gap: 0.4rem;
  align-items: center;
  min-width: 0;
  padding: 0.45rem 0.6rem;
  background: var(--color-surface);
  border-top: 1px solid var(--color-border);
}

.exam-partbar :deep(.answer-strip) {
  flex: 1 1 auto;
  padding: 0;
  border-top: 0;
}

.exam-partbar__progress {
  flex: 0 0 auto;
  color: var(--color-text-muted);
  font-size: 0.75rem;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  white-space: nowrap;
}

.exam-partbar__nav {
  display: inline-flex;
  flex: 0 0 auto;
  gap: 0.2rem;
  align-items: center;
  justify-content: center;
  height: 2rem;
  padding: 0 0.6rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.78rem;
  font-weight: 700;
  white-space: nowrap;
  cursor: pointer;
}

.exam-partbar__nav--next {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.exam-partbar__nav--next:hover:not(:disabled) {
  background: var(--color-primary-hover);
  border-color: var(--color-primary-hover);
}

.exam-partbar__nav:disabled {
  background: var(--color-surface-muted);
  border-color: var(--color-border);
  color: var(--color-text-muted);
  cursor: not-allowed;
  opacity: 0.6;
}

@media (max-width: 899px) {
  .paper-exam__progress,
  .paper-exam__save {
    display: none;
  }

  .exam-partbar {
    gap: 0.3rem;
    padding: 0.4rem 0.45rem;
  }

  .exam-partbar__nav {
    padding: 0 0.45rem;
    font-size: 0.74rem;
  }

  .exam-writing {
    min-height: 420px;
  }

  .exam-reading-nav {
    position: static;
  }
}

@media (max-width: 599px) {
  .exam-reading__passage {
    font-size: 16px;
  }

  .exam-partbar__progress {
    display: none;
  }

  .paper-exam__notes-button {
    padding: 0.28rem 0.45rem;
    font-size: 0.74rem;
  }
}
</style>
