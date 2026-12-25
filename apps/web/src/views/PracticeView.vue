<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import AppButton from '../components/AppButton.vue'
import ExamNoteEditor from '../components/exam/ExamNoteEditor.vue'
import ExamNotesPanel from '../components/exam/ExamNotesPanel.vue'
import HighlightToolbar from '../components/exam/HighlightToolbar.vue'
import { useTextHighlights, type TextNote } from '../composables/useTextHighlights'
import { ApiClientError } from '../api/http'
import {
  fetchPracticeHistory,
  practiceApi,
  type PracticeQuestion,
  type PracticeResultData,
  type PracticeResultItem,
  type PracticeSessionData,
  type QuestionSetSummary,
  type SubmitAnswer,
} from '../api/practice'
import {
  PRACTICE_JUDGEMENT_LABELS,
  PRACTICE_OPTION_LABELS,
  PRACTICE_SKILL_ICONS,
  PRACTICE_SPEAKING_PART_LABELS,
  PRACTICE_SPEAKING_TIMERS,
  PRACTICE_TEXT,
  PRACTICE_VIEW_STATE,
  countEnglishWords,
  formatPracticeAnswer,
  questionTypeLabel,
  skillLabel,
  type PracticeViewState,
} from '../constants/practice'
import { PAPER_EXAM_TEXT } from '../constants/papers'
import { ROUTES } from '../constants/routes'
import {
  DRILL_MARKS_PREFIX,
  clampNoteText,
  rangeInHighlightScope,
  rangeToolbarPosition,
  scrollRangeIntoView,
  sortNotesByAnchor,
} from '../utils/examMarks'
import { formatElapsedSeconds } from '../utils/format'
import { formatPromptBlanks } from '../utils/promptBlanks'

const route = useRoute()
const router = useRouter()
const viewState = ref<PracticeViewState>(PRACTICE_VIEW_STATE.LIST)
const questionSets = ref<QuestionSetSummary[]>([])
const session = ref<PracticeSessionData | null>(null)
const result = ref<PracticeResultData | null>(null)
const answers = ref<Record<string, string>>({})
const isLoading = ref(false)
const errorMessage = ref('')
const startedAtMs = ref(0)
const currentIndex = ref(0)
// 正向计时只在前端展示，交卷时冻结；后端不限时，也不影响交卷校验。
const elapsedSeconds = ref(0)
const answerSheetOpen = ref(false)

// 划词高亮与笔记（仅阅读题），存储键与整卷模拟隔离，按练习会话还原。
const highlightRootRef = ref<HTMLElement | null>(null)
const highlightVisible = ref(false)
const highlightX = ref(0)
const highlightY = ref(0)
const noteEditor = ref<{ top: number; left: number; text: string } | null>(null)
const notesOpen = ref(false)
let pendingRange: Range | null = null

// 口语 Part 2 的纯前端计时（不录音、不影响交卷）。
const speakTimerQuestionId = ref('')
const speakTimerLabel = ref('')
const speakTimerRemaining = ref(0)

let timerId: ReturnType<typeof setInterval> | null = null
let speakTimerId: ReturnType<typeof setInterval> | null = null

const answeredCount = computed(() =>
  session.value
    ? session.value.questions.filter((q) => (answers.value[q.id] ?? '').trim() !== '').length
    : 0,
)
const totalQuestions = computed(() => session.value?.questions.length ?? 0)
const unansweredCount = computed(() => Math.max(0, totalQuestions.value - answeredCount.value))
const activeSet = computed(
  () => questionSets.value.find((set) => set.id === session.value?.session.questionSetId) ?? null,
)
const activeSetTitle = computed(() => activeSet.value?.title ?? '正在练习')
const activeSetAudioUrl = computed(() => activeSet.value?.audioUrl ?? '')
const isReading = computed(() => activeSet.value?.skill === 'READING')
const readingMaterial = computed(() => {
  const set = activeSet.value
  if (!set) return ''
  const passage = set.passageText?.trim() ?? ''
  if (passage) return passage
  return set.instructions?.trim() ?? ''
})
const currentQuestion = computed<PracticeQuestion | null>(
  () => session.value?.questions[currentIndex.value] ?? null,
)
const drillSessionIdRef = computed(() => session.value?.session.id ?? '')
const marksEnabled = computed(
  () =>
    isReading.value && viewState.value === PRACTICE_VIEW_STATE.ANSWERING && Boolean(session.value),
)
const {
  notes,
  restoreMarks,
  addHighlightFromRange,
  addNoteFromRange,
  removeHighlightAtTarget,
  removeNote,
  clearNotes,
  findAnchorRange,
} = useTextHighlights(drillSessionIdRef, highlightRootRef, {
  storagePrefix: DRILL_MARKS_PREFIX,
})
const questionsById = computed(() => {
  const map = new Map<string, PracticeQuestion>()
  for (const question of session.value?.questions ?? []) map.set(question.id, question)
  return map
})
const gradableCount = computed(
  () => result.value?.items.filter((item) => item.gradable).length ?? 0,
)
const pendingCount = computed(
  () => result.value?.items.filter((item) => !item.gradable).length ?? 0,
)
const resultScoreText = computed(() => {
  if (!result.value || gradableCount.value <= 0) return ''
  const percent = result.value.result.scorePercent
  const percentText = percent === null ? PRACTICE_TEXT.noAutoScore : `${percent}%`
  return PRACTICE_TEXT.resultScore(
    result.value.result.correctCount,
    gradableCount.value,
    percentText,
  )
})

function displayAnswer(answer: string | null, questionId: string): string {
  return formatPracticeAnswer(answer, questionsById.value.get(questionId))
}

function optionBadge(index: number): string {
  return PRACTICE_OPTION_LABELS[index] ?? String.fromCharCode(65 + index)
}

function judgementLabel(option: string): string {
  return PRACTICE_JUDGEMENT_LABELS[option] ?? option
}

/** 判断题 / 是非题的答案在库里存 TRUE/FALSE/NOT GIVEN 这类原值，没有 options，前端补齐三键。 */
const JUDGEMENT_CHOICES = ['TRUE', 'FALSE', 'NOT GIVEN'] as const
const YES_NO_CHOICES = ['YES', 'NO', 'NOT GIVEN'] as const

function optionChoices(question: PracticeQuestion): readonly string[] {
  if (question.options.length > 0) return question.options
  if (question.type === 'TRUE_FALSE_NOT_GIVEN') return JUDGEMENT_CHOICES
  if (question.type === 'YES_NO_NOT_GIVEN') return YES_NO_CHOICES
  return []
}

function isJudgementType(question: PracticeQuestion): boolean {
  return question.type === 'TRUE_FALSE_NOT_GIVEN' || question.type === 'YES_NO_NOT_GIVEN'
}

/** 选择题回传 A/B/C，判断题回传原值（与 answer_json 的规范答案一致）。 */
function choiceValue(question: PracticeQuestion, option: string): string {
  if (isJudgementType(question)) return option
  const index = question.options.indexOf(option)
  return index >= 0 ? optionBadge(index) : option
}

function speakingPartLabel(part: string): string {
  return PRACTICE_SPEAKING_PART_LABELS[part] ?? part
}

function isAnswered(questionId: string): boolean {
  return (answers.value[questionId] ?? '').trim() !== ''
}

function essayWordCount(questionId: string): number {
  return countEnglishWords(answers.value[questionId] ?? '')
}

function resultItemClass(item: PracticeResultItem): string {
  if (!item.gradable) return 'exam-result__item--pending'
  return item.correct ? 'exam-result__item--correct' : 'exam-result__item--wrong'
}

function resultTypeLabel(item: PracticeResultItem): string {
  const question = questionsById.value.get(item.questionId)
  return question ? questionTypeLabel(question.type) : ''
}

function stopTimer(): void {
  if (timerId !== null) {
    clearInterval(timerId)
    timerId = null
  }
}

function startTimer(): void {
  stopTimer()
  elapsedSeconds.value = 0
  timerId = setInterval(() => {
    elapsedSeconds.value += 1
  }, 1000)
}

function stopSpeakingTimer(): void {
  if (speakTimerId !== null) {
    clearInterval(speakTimerId)
    speakTimerId = null
  }
}

function startSpeakingTimer(questionId: string, label: string, seconds: number): void {
  stopSpeakingTimer()
  speakTimerQuestionId.value = questionId
  speakTimerLabel.value = label
  speakTimerRemaining.value = seconds
  speakTimerId = setInterval(() => {
    speakTimerRemaining.value -= 1
    if (speakTimerRemaining.value <= 0) {
      speakTimerRemaining.value = 0
      stopSpeakingTimer()
    }
  }, 1000)
}

function clearSelection(): void {
  window.getSelection()?.removeAllRanges()
}

function hideMarkTools(): void {
  highlightVisible.value = false
  noteEditor.value = null
  pendingRange = null
}

function onSelectionEnd(): void {
  if (!marksEnabled.value || !highlightRootRef.value) {
    hideMarkTools()
    return
  }
  const selection = window.getSelection()
  if (!selection || selection.rangeCount === 0 || selection.isCollapsed) {
    hideMarkTools()
    return
  }
  const range = selection.getRangeAt(0)
  const text = range.toString().trim()
  if (text.length < 2 || !rangeInHighlightScope(range, highlightRootRef.value)) {
    hideMarkTools()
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
  hideMarkTools()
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
  const questionNumber = currentQuestion.value?.seq
  addNoteFromRange(pendingRange, text, questionNumber ? { questionNumber } : undefined)
  notesOpen.value = true
  clearSelection()
  hideMarkTools()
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
  if (note.questionNumber !== undefined) {
    const index =
      session.value?.questions.findIndex((question) => question.seq === note.questionNumber) ?? -1
    if (index >= 0) goToQuestion(index)
  }
  scrollRangeIntoView(findAnchorRange(note.anchorText))
  closeNotes()
}

function deleteNote(noteId: string): void {
  removeNote(noteId)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape') return
  if (noteEditor.value) {
    cancelNoteEditor()
    return
  }
  if (highlightVisible.value) {
    hideMarkTools()
    return
  }
  if (notesOpen.value) closeNotes()
}

watch(viewState, (state) => {
  if (state !== PRACTICE_VIEW_STATE.ANSWERING) {
    stopTimer()
    stopSpeakingTimer()
    closeNotes()
    hideMarkTools()
    clearSelection()
  }
})

watch([viewState, drillSessionIdRef], async ([state, id]) => {
  if (state !== PRACTICE_VIEW_STATE.ANSWERING || !id || !isReading.value) return
  await nextTick()
  restoreMarks(true)
})

watch(currentIndex, () => {
  stopSpeakingTimer()
  speakTimerRemaining.value = 0
})

onUnmounted(() => {
  document.removeEventListener('keydown', onKeydown)
  stopTimer()
  stopSpeakingTimer()
})

function resolveErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return '操作没成功，请稍后再试'
}

async function loadQuestionSets() {
  isLoading.value = true
  errorMessage.value = ''
  try {
    questionSets.value = await practiceApi.listQuestionSets()
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function startPractice(questionSetId: string) {
  isLoading.value = true
  errorMessage.value = ''
  try {
    session.value = await practiceApi.startSession(questionSetId)
    answers.value = {}
    result.value = null
    startedAtMs.value = Date.now()
    currentIndex.value = 0
    answerSheetOpen.value = false
    stopSpeakingTimer()
    viewState.value = PRACTICE_VIEW_STATE.ANSWERING
    startTimer()
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function goToQuestion(index: number) {
  if (!session.value) return
  const lastIndex = session.value.questions.length - 1
  currentIndex.value = Math.min(Math.max(index, 0), lastIndex)
  answerSheetOpen.value = false
}

/** 题干与选项都能划词标注，所以刚划出来的文字或已有高亮上的点击不要顺带改答案。 */
function clickIsMarkGesture(event: MouseEvent): boolean {
  const target = event.target
  if (target instanceof Element && target.closest('[data-highlight-id]')) return true
  const selection = window.getSelection()
  if (!selection || selection.isCollapsed || selection.rangeCount === 0) return false
  if (selection.toString().trim().length < 2) return false
  const host = event.currentTarget
  if (!(host instanceof Element)) return false
  const node = selection.getRangeAt(0).commonAncestorContainer
  const anchor = node.nodeType === Node.ELEMENT_NODE ? (node as Element) : node.parentElement
  return anchor !== null && host.contains(anchor)
}

function selectOption(question: PracticeQuestion, option: string, event?: MouseEvent) {
  if (event && clickIsMarkGesture(event)) return
  if (question.type === 'MULTIPLE_ANSWER') {
    toggleMulti(question, option)
    return
  }
  answers.value = { ...answers.value, [question.id]: choiceValue(question, option) }
}

/** 多选题在精练里用「逗号拼接的选项标签」回传，后端 PracticeGrader 支持这种单串写法。 */
function multiSelection(question: PracticeQuestion): string[] {
  return (answers.value[question.id] ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item !== '')
}

function toggleMulti(question: PracticeQuestion, option: string) {
  const key = choiceValue(question, option)
  const selected = multiSelection(question)
  const next = selected.includes(key) ? selected.filter((item) => item !== key) : [...selected, key]
  // 按选项顺序排列，避免「C,A」这种回传顺序影响可读性（判分本身与顺序无关）。
  const ordered = optionChoices(question)
    .map((item, index) => ({ key: choiceValue(question, item), index }))
    .filter((entry) => next.includes(entry.key))
  answers.value = {
    ...answers.value,
    [question.id]: ordered.map((entry) => entry.key).join(','),
  }
}

function isOptionSelected(question: PracticeQuestion, option: string): boolean {
  if (question.type === 'MULTIPLE_ANSWER') {
    return multiSelection(question).includes(choiceValue(question, option))
  }
  return (answers.value[question.id] ?? '') === choiceValue(question, option)
}

function setFreeText(questionId: string, value: string) {
  answers.value = { ...answers.value, [questionId]: value }
}

async function submitPractice() {
  if (!session.value || totalQuestions.value === 0) return
  if (!window.confirm(PRACTICE_TEXT.submitConfirm(unansweredCount.value))) return
  isLoading.value = true
  errorMessage.value = ''
  try {
    const payload: SubmitAnswer[] = session.value.questions.map((question) => ({
      questionId: question.id,
      answer: (answers.value[question.id] ?? '').trim(),
    }))
    const elapsed = Math.max(1, Math.round((Date.now() - startedAtMs.value) / 1000))
    result.value = await practiceApi.submitSession(session.value.session.id, payload, elapsed)
    elapsedSeconds.value = elapsed
    stopTimer()
    stopSpeakingTimer()
    viewState.value = PRACTICE_VIEW_STATE.RESULT
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function exitPractice(): void {
  if (!window.confirm(PRACTICE_TEXT.exitConfirm)) return
  answerSheetOpen.value = false
  stopTimer()
  stopSpeakingTimer()
  void router.push(ROUTES.STUDENT_DRILLS)
}

function backToList() {
  stopTimer()
  stopSpeakingTimer()
  viewState.value = PRACTICE_VIEW_STATE.LIST
  session.value = null
  result.value = null
  answers.value = {}
  errorMessage.value = ''
  void loadQuestionSets()
}

function returnToDrills(): void {
  stopTimer()
  stopSpeakingTimer()
  void router.push(ROUTES.STUDENT_DRILLS)
}

async function retryPractice() {
  const questionSetId = session.value?.session.questionSetId ?? activeSet.value?.id ?? ''
  if (!questionSetId) {
    backToList()
    return
  }
  await startPractice(questionSetId)
}

async function resumePractice(questionSetId: string, sessionId: string): Promise<boolean> {
  isLoading.value = true
  errorMessage.value = ''
  try {
    const data = await practiceApi.getSession(sessionId)
    if (data.session.status !== 'IN_PROGRESS' || data.session.questionSetId !== questionSetId) {
      return false
    }
    session.value = data
    answers.value = {}
    result.value = null
    startedAtMs.value = Date.now()
    currentIndex.value = 0
    answerSheetOpen.value = false
    stopSpeakingTimer()
    viewState.value = PRACTICE_VIEW_STATE.ANSWERING
    startTimer()
    return true
  } catch {
    return false
  } finally {
    isLoading.value = false
  }
}

async function openResultBySession(sessionId: string): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''
  try {
    try {
      session.value = await practiceApi.getSession(sessionId)
    } catch {
      session.value = null
    }
    const data = await practiceApi.getSessionResult(sessionId)
    result.value = data
    elapsedSeconds.value = data.result.elapsedSeconds ?? 0
    viewState.value = PRACTICE_VIEW_STATE.RESULT
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function openLatestResult(set: QuestionSetSummary): Promise<void> {
  const directSessionId = set.lastResult?.sessionId?.trim() ?? ''
  if (directSessionId) {
    await openResultBySession(directSessionId)
    return
  }
  isLoading.value = true
  errorMessage.value = ''
  try {
    const history = await fetchPracticeHistory(50)
    const target = history.items.find(
      (item) => !item.paperId && item.questionSetTitle === set.title,
    )
    if (!target) {
      errorMessage.value = '这个题组还没有练习记录，先做一组试试'
      return
    }
    await openResultBySession(target.sessionId)
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

onMounted(async () => {
  document.addEventListener('keydown', onKeydown)
  await loadQuestionSets()
  const autoStartId = typeof route.query.set === 'string' ? route.query.set : ''
  const requestedSet = questionSets.value.find((set) => set.id === autoStartId)
  const resultQuery = typeof route.query.result === 'string' ? route.query.result.trim() : ''
  if (!requestedSet && !resultQuery) return
  if (resultQuery === 'latest') {
    if (requestedSet) await openLatestResult(requestedSet)
    return
  }
  if (resultQuery) {
    await openResultBySession(resultQuery)
    return
  }
  if (!requestedSet) return
  const resumeSessionId = typeof route.query.sessionId === 'string' ? route.query.sessionId : ''
  if (resumeSessionId && (await resumePractice(requestedSet.id, resumeSessionId))) return
  if (requestedSet.questionCount > 0) {
    await startPractice(autoStartId)
  }
})
</script>

<template>
  <main class="practice">
    <p v-if="errorMessage" class="practice__error" role="alert" data-testid="practice-error">
      {{ errorMessage }}
    </p>

    <section
      v-if="viewState === PRACTICE_VIEW_STATE.LIST"
      class="home-card"
      aria-labelledby="sets-title"
      data-testid="practice-set-list"
    >
      <header class="practice__header">
        <p class="auth-eyebrow">练习中心</p>
        <h1 id="sets-title" class="auth-title">选择一套练习</h1>
      </header>
      <p v-if="isLoading" class="practice__hint">加载中…</p>
      <p v-else-if="questionSets.length === 0" class="practice__hint" data-testid="practice-empty">
        暂无可用练习，请稍后再来
      </p>
      <ul v-else class="practice__sets">
        <li
          v-for="set in questionSets"
          :key="set.id"
          class="practice__set"
          data-testid="practice-set"
        >
          <div>
            <strong>{{ set.title }}</strong>
            <p class="practice__meta">
              <span class="practice__skill" data-testid="practice-skill"
                ><span aria-hidden="true">{{ PRACTICE_SKILL_ICONS[set.skill] ?? '' }}</span>
                {{ skillLabel(set.skill) }}</span
              >
              · 难度 {{ set.level }} · {{ set.questionCount }} 题
            </p>
          </div>
          <AppButton
            type="button"
            :disabled="isLoading || set.questionCount === 0"
            data-testid="practice-start"
            @click="startPractice(set.id)"
          >
            开始练习
          </AppButton>
        </li>
      </ul>
    </section>

    <section
      v-else-if="viewState === PRACTICE_VIEW_STATE.ANSWERING && session"
      ref="highlightRootRef"
      class="exam drill-exam"
      aria-labelledby="exam-title"
      data-testid="practice-answering"
      @mouseup="onSelectionEnd"
      @keyup="onSelectionEnd"
      @click="onRootClick"
    >
      <header class="drill-exam__bar">
        <div class="drill-exam__bar-left">
          <h1 id="exam-title" class="drill-exam__title" data-testid="exam-title">
            {{ activeSetTitle }}
          </h1>
          <span v-if="activeSet?.skill" class="drill-exam__skill" data-testid="exam-skill">
            {{ skillLabel(activeSet.skill) }}
          </span>
        </div>
        <div class="drill-exam__bar-center">
          <span class="drill-exam__timer" data-testid="exam-timer">
            {{ PRACTICE_TEXT.elapsedTimer(formatElapsedSeconds(elapsedSeconds)) }}
          </span>
        </div>
        <div class="drill-exam__bar-actions">
          <button
            v-if="marksEnabled"
            type="button"
            class="drill-exam__bar-button"
            :aria-expanded="notesOpen"
            data-testid="drill-notes-toggle"
            @click="openNotes"
          >
            {{ PAPER_EXAM_TEXT.notesButton(notes.length) }}
          </button>
          <button
            type="button"
            class="drill-exam__bar-button"
            :aria-expanded="answerSheetOpen"
            data-testid="exam-sheet-toggle"
            @click="answerSheetOpen = !answerSheetOpen"
          >
            {{ PRACTICE_TEXT.answerSheetAction }}
          </button>
          <button
            type="button"
            class="drill-exam__bar-button drill-exam__bar-button--primary"
            :disabled="isLoading"
            data-testid="practice-submit"
            @click="submitPractice"
          >
            {{ PRACTICE_TEXT.submitAction }}
          </button>
          <button
            type="button"
            class="drill-exam__bar-button"
            data-testid="practice-exit"
            @click="exitPractice"
          >
            {{ PRACTICE_TEXT.exitAction }}
          </button>
        </div>
      </header>

      <div v-if="answerSheetOpen" class="exam__sheet" data-testid="exam-sheet">
        <button
          v-for="(question, index) in session.questions"
          :key="question.id"
          type="button"
          class="exam__sheet-cell"
          :class="{
            'exam__sheet-cell--answered': isAnswered(question.id),
            'exam__sheet-cell--current': index === currentIndex,
          }"
          :aria-label="`第 ${question.seq} 题${isAnswered(question.id) ? '，已作答' : '，未作答'}`"
          :data-testid="`exam-sheet-cell-${index}`"
          @click="goToQuestion(index)"
        >
          {{ question.seq }}
        </button>
      </div>

      <div
        class="drill-exam__body"
        :class="{ 'drill-exam__body--reading': isReading && Boolean(readingMaterial) }"
      >
        <aside
          v-if="isReading && readingMaterial"
          class="drill-exam__material"
          aria-label="阅读材料"
          data-testid="drill-material"
          :data-highlight-scope="marksEnabled ? '' : undefined"
        >
          <p class="drill-exam__material-label">阅读材料</p>
          <p class="drill-exam__material-text" data-testid="drill-material-text">
            {{ readingMaterial }}
          </p>
        </aside>

        <div class="drill-exam__main">
          <div v-if="activeSetAudioUrl" class="exam__audio" data-testid="exam-audio-wrap">
            <audio
              class="exam__audio-player"
              :src="activeSetAudioUrl"
              controls
              preload="metadata"
              data-testid="exam-audio"
            >
              当前浏览器不支持音频播放，请更换浏览器。
            </audio>
          </div>

          <ol class="exam__questions">
            <li
              v-for="(question, index) in session.questions"
              v-show="index === currentIndex"
              :key="question.id"
              class="exam__question"
              data-testid="practice-question"
            >
              <div class="exam__passage" :data-highlight-scope="marksEnabled ? '' : undefined">
                <p class="exam__prompt-meta">
                  <span class="practice__badge">{{ question.seq }}</span>
                  <span data-testid="practice-question-type">{{
                    questionTypeLabel(question.type)
                  }}</span>
                </p>
                <p class="exam__prompt" data-testid="practice-prompt">
                  {{ formatPromptBlanks(question.prompt) }}
                </p>
              </div>
              <div class="exam__answer">
                <div
                  v-if="question.type === 'ESSAY'"
                  class="practice__essay"
                  data-testid="essay-answer"
                >
                  <label class="practice__field-label" :for="`essay-${question.id}`">
                    {{ PRACTICE_TEXT.essayAnswerLabel }}
                  </label>
                  <textarea
                    :id="`essay-${question.id}`"
                    class="practice__textarea practice__textarea--essay"
                    :value="answers[question.id] ?? ''"
                    maxlength="5000"
                    :placeholder="PRACTICE_TEXT.essayAnswerPlaceholder"
                    data-testid="essay-input"
                    @input="setFreeText(question.id, ($event.target as HTMLTextAreaElement).value)"
                  />
                  <div class="practice__wordcount" data-testid="essay-wordcount">
                    <span>{{ PRACTICE_TEXT.essayWords(essayWordCount(question.id)) }}</span>
                    <span v-if="question.minWords" class="practice__wordcount-min">
                      {{ PRACTICE_TEXT.essayMinWords(question.minWords) }}
                    </span>
                  </div>
                  <p
                    v-if="question.minWords && essayWordCount(question.id) < question.minWords"
                    class="practice__hint"
                    data-testid="essay-below-min"
                  >
                    {{
                      PRACTICE_TEXT.essayBelowMin(question.minWords, essayWordCount(question.id))
                    }}
                  </p>
                  <p class="practice__hint" data-testid="essay-no-auto-score">
                    {{ PRACTICE_TEXT.essayShortHint }}
                  </p>
                </div>

                <div
                  v-else-if="question.type === 'SPEAKING_PROMPT'"
                  class="practice__speaking"
                  data-testid="speaking-answer"
                >
                  <p
                    v-if="question.part"
                    class="practice__speaking-part"
                    data-testid="speaking-part"
                  >
                    {{ speakingPartLabel(question.part) }}
                  </p>
                  <ul
                    v-if="(question.bulletPoints ?? []).length > 0"
                    class="practice__bullets"
                    data-testid="speaking-bullets"
                  >
                    <li
                      v-for="(point, pointIndex) in question.bulletPoints ?? []"
                      :key="pointIndex"
                    >
                      {{ point }}
                    </li>
                  </ul>
                  <p class="practice__hint" data-testid="speaking-no-recording">
                    {{ PRACTICE_TEXT.speakingNoRecordingHint }}
                  </p>
                  <div
                    v-if="question.part === 'PART2'"
                    class="practice__speaking-timers"
                    data-testid="speaking-timers"
                  >
                    <AppButton
                      v-for="timer in PRACTICE_SPEAKING_TIMERS"
                      :key="timer.seconds"
                      type="button"
                      variant="secondary"
                      class="exam__action-btn"
                      :data-testid="`speaking-timer-${timer.seconds}`"
                      @click="startSpeakingTimer(question.id, timer.label, timer.seconds)"
                    >
                      {{ timer.label }}
                    </AppButton>
                  </div>
                  <p
                    v-if="speakTimerQuestionId === question.id && speakTimerRemaining > 0"
                    class="practice__speaking-countdown"
                    role="timer"
                    data-testid="speaking-countdown"
                  >
                    {{ speakTimerLabel }}：{{ formatElapsedSeconds(speakTimerRemaining) }}
                  </p>
                  <label class="practice__field-label" :for="`speaking-${question.id}`">
                    {{ PRACTICE_TEXT.speakingAnswerLabel }}
                  </label>
                  <textarea
                    :id="`speaking-${question.id}`"
                    class="practice__textarea"
                    :value="answers[question.id] ?? ''"
                    maxlength="5000"
                    :placeholder="PRACTICE_TEXT.speakingAnswerPlaceholder"
                    data-testid="speaking-input"
                    @input="setFreeText(question.id, ($event.target as HTMLTextAreaElement).value)"
                  />
                </div>

                <div
                  v-else-if="optionChoices(question).length > 0"
                  class="practice__options"
                  :data-highlight-scope="marksEnabled ? '' : undefined"
                >
                  <p
                    v-if="question.type === 'MULTIPLE_ANSWER'"
                    class="practice__options-hint"
                    data-testid="practice-multi-hint"
                  >
                    多选题：选出全部正确选项（已选 {{ multiSelection(question).length }} 项）
                  </p>
                  <button
                    v-for="(option, optionIndex) in optionChoices(question)"
                    :key="option"
                    type="button"
                    class="practice__option"
                    :class="{ 'practice__option--selected': isOptionSelected(question, option) }"
                    :aria-pressed="isOptionSelected(question, option)"
                    @click="selectOption(question, option, $event)"
                  >
                    <span
                      v-if="
                        question.type === 'SINGLE_CHOICE' || question.type === 'MULTIPLE_ANSWER'
                      "
                      class="practice__option-badge"
                      aria-hidden="true"
                    >
                      {{ optionBadge(optionIndex) }}
                    </span>
                    <span class="practice__option-text">
                      <template v-if="question.type === 'TRUE_FALSE_NOT_GIVEN'">
                        <span class="practice__option-en">{{ option }}</span>
                        <span class="practice__option-zh">{{ judgementLabel(option) }}</span>
                      </template>
                      <template v-else>{{ formatPromptBlanks(option) }}</template>
                    </span>
                    <span v-if="isOptionSelected(question, option)" class="practice__option-mark">
                      ✓ 已选
                    </span>
                  </button>
                </div>

                <input
                  v-else
                  class="practice__input"
                  type="text"
                  maxlength="500"
                  placeholder="填写你的答案"
                  :value="answers[question.id] ?? ''"
                  @input="setFreeText(question.id, ($event.target as HTMLInputElement).value)"
                />
              </div>
            </li>
          </ol>
        </div>
      </div>

      <footer class="exam__actions">
        <div
          class="drill-exam__numbers"
          role="navigation"
          aria-label="题号"
          data-testid="drill-number-bar"
        >
          <button
            v-for="(question, index) in session.questions"
            :key="question.id"
            type="button"
            class="drill-exam__number"
            :class="{
              'drill-exam__number--answered': isAnswered(question.id),
              'drill-exam__number--current': index === currentIndex,
            }"
            :aria-current="index === currentIndex ? 'true' : undefined"
            :data-testid="`drill-number-${index}`"
            @click="goToQuestion(index)"
          >
            {{ question.seq }}
          </button>
        </div>
        <div class="exam__actions-inner">
          <div class="exam__pager">
            <AppButton
              type="button"
              variant="secondary"
              class="exam__action-btn"
              :disabled="currentIndex === 0"
              data-testid="exam-prev"
              @click="goToQuestion(currentIndex - 1)"
            >
              上一题
            </AppButton>
            <AppButton
              type="button"
              variant="secondary"
              class="exam__action-btn"
              :disabled="currentIndex >= totalQuestions - 1"
              data-testid="exam-next"
              @click="goToQuestion(currentIndex + 1)"
            >
              下一题
            </AppButton>
          </div>

          <div class="exam__submit-wrap">
            <span class="drill-exam__progress" data-testid="exam-progress">
              已答 {{ answeredCount }} / {{ totalQuestions }}
            </span>
            <p v-if="unansweredCount > 0" class="exam__hint" data-testid="exam-unanswered">
              还有 {{ unansweredCount }} 题未作答
            </p>
          </div>
        </div>
      </footer>

      <HighlightToolbar
        v-if="marksEnabled"
        :visible="highlightVisible"
        :x="highlightX"
        :y="highlightY"
        toolbar-test-id="drill-mark-toolbar"
        @highlight="applyHighlight"
        @note="openNoteEditor"
        @cancel="hideMarkTools"
      />

      <ExamNoteEditor
        v-if="marksEnabled && noteEditor"
        v-model:text="noteEditor.text"
        :top="noteEditor.top"
        :left="noteEditor.left"
        @save="saveNote"
        @cancel="cancelNoteEditor"
      />

      <ExamNotesPanel
        v-if="marksEnabled && notesOpen"
        :title="PAPER_EXAM_TEXT.notesTitle"
        :notes="sortedNotes"
        :empty-text="PAPER_EXAM_TEXT.notesEmpty"
        panel-test-id="drill-notes-panel"
        @close="closeNotes"
        @jump="jumpToNote"
        @remove="deleteNote"
        @clear="clearNotes"
      />
    </section>

    <section
      v-else-if="viewState === PRACTICE_VIEW_STATE.RESULT && result"
      class="home-card exam-result drill-result"
      aria-labelledby="result-title"
      data-testid="practice-result"
    >
      <header class="drill-result__header">
        <div>
          <p class="auth-eyebrow">练习详解</p>
          <h1 id="result-title" class="auth-title">{{ activeSetTitle }}</h1>
        </div>
        <div class="practice__actions">
          <AppButton type="button" data-testid="drill-result-retry" @click="retryPractice">
            {{ PRACTICE_TEXT.retryAction }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            data-testid="drill-result-back"
            @click="returnToDrills"
          >
            {{ PRACTICE_TEXT.backToListAction }}
          </AppButton>
        </div>
      </header>

      <div class="drill-result__summary">
        <p v-if="gradableCount > 0" class="drill-result__score" data-testid="drill-result-score">
          {{ resultScoreText }}
        </p>
        <p v-else class="drill-result__score" data-testid="drill-result-pending-count">
          {{ PRACTICE_TEXT.resultPending(pendingCount) }}
        </p>
        <p
          v-if="gradableCount > 0 && pendingCount > 0"
          class="practice__meta"
          data-testid="drill-result-pending-count"
        >
          {{ PRACTICE_TEXT.resultPending(pendingCount) }}
        </p>
        <p class="practice__meta" data-testid="result-gradable">
          {{ PRACTICE_TEXT.gradableSummary(gradableCount, result.result.totalQuestions) }}
        </p>
      </div>
      <div
        v-if="result.result.scorePercent !== null"
        class="exam-result__bar"
        role="progressbar"
        aria-label="正确率"
        :aria-valuenow="result.result.scorePercent"
        aria-valuemin="0"
        aria-valuemax="100"
      >
        <span :style="{ width: `${result.result.scorePercent}%` }" />
      </div>

      <ol class="exam-result__items">
        <li
          v-for="item in result.items"
          :key="item.questionId"
          class="exam-result__item"
          :class="resultItemClass(item)"
          data-testid="drill-result-item"
        >
          <div class="exam-result__item-head">
            <span class="practice__badge">{{ item.seq }}</span>
            <span class="drill-result__type" data-testid="drill-result-item-type">
              {{ resultTypeLabel(item) }}
            </span>
            <p class="exam-result__prompt">{{ formatPromptBlanks(item.prompt) }}</p>
            <span
              v-if="!item.gradable"
              class="practice__verdict practice__verdict--pending"
              data-testid="pending-badge"
            >
              {{ PRACTICE_TEXT.pendingReview }}
            </span>
            <span
              v-else
              class="practice__verdict"
              :class="item.correct ? 'practice__verdict--correct' : 'practice__verdict--wrong'"
            >
              {{ item.correct ? '正确' : '错误' }}
            </span>
          </div>
          <p class="exam-result__answer">
            你的答案：{{ displayAnswer(item.givenAnswer, item.questionId) || '未作答' }}
          </p>
          <p class="exam-result__answer">
            正确答案：{{
              item.gradable
                ? displayAnswer(item.correctAnswer, item.questionId)
                : '待评分（不自动判分）'
            }}
          </p>
          <p v-if="item.explanation" class="exam-result__explanation">
            解析：{{ item.explanation }}
          </p>
        </li>
      </ol>
    </section>
  </main>
</template>

<style scoped>
.practice {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 76rem);
  margin: 0 auto;
  padding: clamp(1rem, 3vw, 2rem);
}

.practice :deep(mark.exam-highlight) {
  color: inherit;
  border-radius: 2px;
  cursor: pointer;
}

.practice :deep(.exam-highlight-block) {
  border-radius: var(--radius-sm);
}

.practice__header {
  display: grid;
  gap: 0.35rem;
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

.practice__sets {
  display: grid;
  gap: 0.85rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.practice__set {
  display: flex;
  gap: 1rem;
  align-items: center;
  justify-content: space-between;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.practice__set .app-button {
  width: auto;
  min-width: 8rem;
}

.practice__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.practice__skill {
  font-weight: 600;
}

.practice__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.practice__error {
  margin: 0;
  padding: 0.75rem 1rem;
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
}

.practice__badge {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 1.6rem;
  height: 1.6rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 700;
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
}

.exam {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 0;
  width: 100%;
  height: 100vh;
  min-height: 32rem;
  overflow: hidden;
  background: var(--color-bg);
}

.drill-exam__bar {
  position: sticky;
  top: 0;
  z-index: 30;
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 0.65rem;
  align-items: center;
  justify-content: space-between;
  min-height: 56px;
  padding: 0.45rem clamp(0.65rem, 2vw, 1.25rem);
  color: var(--color-exam-bar-text);
  background: var(--color-exam-header);
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.16);
}

.drill-exam__bar-left {
  display: flex;
  flex: 1 1 12rem;
  gap: 0.55rem;
  align-items: center;
  min-width: 0;
}

.drill-exam__title {
  margin: 0;
  overflow: hidden;
  color: var(--color-exam-bar-text);
  font-size: 0.95rem;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.drill-exam__skill {
  flex: 0 0 auto;
  padding: 0.1rem 0.5rem;
  color: var(--color-exam-bar-text);
  font-size: 0.78rem;
  font-weight: 600;
  background: var(--color-exam-divider);
  border-radius: 999px;
}

.drill-exam__bar-center {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
}

.drill-exam__timer {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 6rem;
  padding: 0.22rem 0.55rem;
  color: var(--color-exam-bar-text);
  font-size: 0.9rem;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  letter-spacing: 0.03em;
  background: var(--color-exam-divider);
  border-radius: var(--radius-sm);
}

.drill-exam__bar-actions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 0.35rem;
  align-items: center;
  justify-content: flex-end;
}

.drill-exam__bar-button {
  padding: 0.38rem 0.7rem;
  color: var(--color-exam-bar-text);
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
  background: transparent;
  border: 1px solid var(--color-exam-divider);
  border-radius: var(--radius-sm);
}

.drill-exam__bar-button:hover:not(:disabled) {
  background: var(--color-exam-divider);
}

.drill-exam__bar-button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.drill-exam__bar-button--primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.drill-exam__bar-button--primary:hover:not(:disabled) {
  background: var(--color-primary-hover);
}

.drill-exam__body {
  display: grid;
  flex: 1 1 auto;
  grid-template-columns: minmax(0, 1fr);
  min-height: 0;
}

.drill-exam__body--reading {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
}

.drill-exam__material {
  min-width: 0;
  padding: clamp(1rem, 2vw, 1.5rem);
  overflow-y: auto;
  overscroll-behavior: contain;
  background: var(--color-surface);
  border-right: 1px solid var(--color-border);
}

.drill-exam__material-label {
  margin: 0 0 0.75rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 700;
  letter-spacing: 0.03em;
}

.drill-exam__material-text {
  margin: 0;
  color: var(--color-text);
  font-size: 0.98rem;
  line-height: 1.8;
  white-space: pre-line;
}

.drill-exam__main {
  display: grid;
  gap: 1rem;
  align-content: start;
  min-width: 0;
  padding: clamp(0.85rem, 2vw, 1.25rem);
  overflow-y: auto;
  overscroll-behavior: contain;
}

.drill-exam__numbers {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  padding: 0.55rem 1rem 0.4rem;
  border-bottom: 1px solid var(--color-border);
}

.drill-exam__number {
  width: 2rem;
  height: 2rem;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 700;
  cursor: pointer;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
}

.drill-exam__number--answered {
  color: var(--color-surface);
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.drill-exam__number--current {
  outline: 2px solid var(--color-primary);
  outline-offset: 1px;
}

.drill-exam__progress {
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.drill-result__header {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem;
  align-items: center;
  justify-content: space-between;
}

.drill-result__summary {
  display: grid;
  gap: 0.25rem;
}

.drill-result__score {
  margin: 0;
  color: var(--color-primary);
  font-size: 1.35rem;
  font-weight: 700;
}

.drill-result__type {
  flex: 0 0 auto;
  padding: 0.15rem 0.55rem;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
  background: var(--color-primary-soft);
  border-radius: 999px;
}

.exam__audio {
  padding: 0.75rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.exam__audio-player {
  width: 100%;
}

.exam__questions {
  display: grid;
  gap: 1.25rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.exam__question {
  display: grid;
  gap: 1.25rem;
  align-items: start;
}

.exam__passage,
.exam__answer {
  padding: clamp(1rem, 2.5vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.exam__passage {
  max-height: 60vh;
  overflow-y: auto;
}

.exam__prompt-meta {
  display: flex;
  gap: 0.6rem;
  align-items: center;
  margin: 0 0 1rem;
  color: var(--color-text-subtle);
  font-size: 0.85rem;
}

.exam__prompt {
  margin: 0;
  color: var(--color-text);
  font-size: 1.0625rem;
  line-height: 1.8;
  /* 阅读长文题干内含 \n\n 与单换行，保留原始换行。 */
  white-space: pre-line;
}

.practice__options {
  display: grid;
  gap: 0.7rem;
}

.practice__options-hint {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.85rem;
}

.practice__option {
  display: flex;
  gap: 0.85rem;
  align-items: center;
  width: 100%;
  padding: 0.85rem 1rem;
  color: var(--color-text);
  text-align: left;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    border-color 0.15s ease;
}

.practice__option:hover {
  background: var(--color-exam-hover);
}

.practice__option--selected {
  color: var(--color-primary);
  font-weight: 600;
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.practice__option-badge {
  display: inline-flex;
  flex: 0 0 2rem;
  align-items: center;
  justify-content: center;
  width: 2rem;
  height: 2rem;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 700;
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
}

.practice__option--selected .practice__option-badge {
  color: var(--color-surface);
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.practice__option-text {
  flex: 1 1 auto;
  line-height: 1.6;
}

.practice__option-en {
  display: block;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 1rem;
  font-weight: 700;
  letter-spacing: 0.03em;
  text-transform: uppercase;
}

.practice__option-zh {
  display: block;
  margin-top: 0.1rem;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 400;
  line-height: 1.4;
}

.practice__option-mark {
  color: var(--color-primary);
  font-size: 0.85rem;
  white-space: nowrap;
}

.practice__input {
  width: 100%;
  padding: 0.75rem 0.9rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
}

.practice__essay,
.practice__speaking {
  display: grid;
  gap: 0.65rem;
}

.practice__field-label {
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 600;
}

.practice__textarea {
  width: 100%;
  min-height: 10rem;
  padding: 0.75rem 0.9rem;
  color: var(--color-text);
  font-family: inherit;
  font-size: 1rem;
  line-height: 1.7;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  resize: vertical;
}

.practice__textarea--essay {
  min-height: 320px;
}

.practice__wordcount {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-variant-numeric: tabular-nums;
}

.practice__wordcount-min {
  color: var(--color-text-subtle);
}

.practice__speaking-part {
  margin: 0;
  padding: 0.25rem 0.65rem;
  justify-self: start;
  color: var(--color-primary);
  font-size: 0.85rem;
  font-weight: 700;
  background: var(--color-primary-soft);
  border-radius: 999px;
}

.practice__bullets {
  display: grid;
  gap: 0.35rem;
  margin: 0;
  padding-left: 1.25rem;
  color: var(--color-text);
  line-height: 1.7;
}

.practice__speaking-timers {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
}

.practice__speaking-countdown {
  margin: 0;
  padding: 0.5rem 0.75rem;
  color: var(--color-primary);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  background: var(--color-primary-soft);
  border-radius: var(--radius-sm);
}

.exam__actions {
  position: sticky;
  bottom: 0;
  z-index: 30;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.exam__actions-inner {
  display: flex;
  gap: 0.85rem;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  padding: 0.75rem 1rem;
}

.exam__pager,
.exam__submit-wrap {
  display: flex;
  gap: 0.65rem;
  flex-wrap: wrap;
  align-items: center;
}

.exam__action-btn {
  width: auto;
  min-width: 6.5rem;
  padding: 0.6rem 1.1rem;
}

.exam__sheet-wrap {
  position: relative;
}

.exam__sheet-toggle {
  padding: 0.6rem 1.1rem;
  color: var(--color-text);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
  font-weight: 600;
  cursor: pointer;
}

.exam__sheet {
  position: absolute;
  top: 64px;
  right: clamp(0.5rem, 2vw, 1rem);
  z-index: 35;
  display: grid;
  grid-template-columns: repeat(5, 2.4rem);
  gap: 0.5rem;
  max-height: 60vh;
  padding: 0.9rem;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.exam__sheet-cell {
  width: 2.4rem;
  height: 2.4rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 700;
  cursor: pointer;
}

.exam__sheet-cell--answered {
  color: var(--color-surface);
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.exam__sheet-cell--current {
  outline: 2px solid var(--color-primary);
  outline-offset: 2px;
}

.exam__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.exam-result__summary {
  display: flex;
  gap: 1rem;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
}

.exam-result__score {
  display: flex;
  gap: 0.85rem;
  flex-wrap: wrap;
  align-items: baseline;
}

.exam-result__score strong {
  color: var(--color-primary);
  font-size: 2.25rem;
  line-height: 1.1;
}

.exam-result__bar {
  height: 0.65rem;
  overflow: hidden;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: 999px;
}

.exam-result__bar span {
  display: block;
  height: 100%;
  background: var(--color-primary);
  border-radius: 999px;
}

.exam-result__items {
  display: grid;
  gap: 1rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.exam-result__item {
  display: grid;
  gap: 0.55rem;
  padding: 1rem 1.15rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-left-width: 4px;
  border-radius: var(--radius-sm);
}

.exam-result__item--correct {
  border-left-color: var(--color-success);
}

.exam-result__item--wrong {
  border-left-color: var(--color-danger);
}

.exam-result__item--pending {
  border-left-color: var(--color-border-strong);
}

.exam-result__item-head {
  display: flex;
  gap: 0.65rem;
  align-items: flex-start;
}

.exam-result__prompt {
  flex: 1 1 auto;
  margin: 0;
  font-size: 1.0625rem;
  line-height: 1.75;
  white-space: pre-line;
}

.exam-result__answer {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.exam-result__explanation {
  margin: 0.25rem 0 0;
  padding: 0.75rem 0.9rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  line-height: 1.65;
  white-space: pre-line;
}

.practice__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
}

.practice__actions .app-button {
  width: auto;
  min-width: 9rem;
}

.practice__verdict {
  flex: 0 0 auto;
  padding: 0.15rem 0.55rem;
  font-size: 0.8rem;
  font-weight: 700;
  border-radius: 999px;
}

.practice__verdict--correct {
  color: var(--color-success);
  background: var(--color-success-soft);
}

.practice__verdict--wrong {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.practice__verdict--pending {
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
}

@media (min-width: 1024px) {
  .drill-exam__body--reading {
    grid-template-columns: minmax(0, 52%) minmax(0, 48%);
  }
}

@media (max-width: 1023px) {
  .exam {
    height: auto;
    min-height: calc(100vh - var(--app-shell-height));
    overflow: visible;
  }

  .drill-exam__body--reading {
    grid-template-columns: minmax(0, 1fr);
  }

  .drill-exam__material {
    max-height: 40vh;
    border-right: 0;
    border-bottom: 1px solid var(--color-border);
  }

  .drill-exam__main {
    overflow: visible;
  }

  .exam__actions {
    position: sticky;
    bottom: 0;
  }
}
</style>
