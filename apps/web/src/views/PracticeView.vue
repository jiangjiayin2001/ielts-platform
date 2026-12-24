<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'

import AppButton from '../components/AppButton.vue'
import { ApiClientError } from '../api/http'
import {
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
import { EMPTY_PLACEHOLDER, formatElapsedSeconds } from '../utils/format'

const route = useRoute()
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
const canSubmit = computed(() => totalQuestions.value > 0 && unansweredCount.value === 0)
const activeSet = computed(
  () => questionSets.value.find((set) => set.id === session.value?.session.questionSetId) ?? null,
)
const activeSetTitle = computed(() => activeSet.value?.title ?? '正在练习')
const activeSetAudioUrl = computed(() => activeSet.value?.audioUrl ?? '')
const questionsById = computed(() => {
  const map = new Map<string, PracticeQuestion>()
  for (const question of session.value?.questions ?? []) map.set(question.id, question)
  return map
})
const gradableCount = computed(
  () => result.value?.items.filter((item) => item.gradable).length ?? 0,
)

function displayAnswer(answer: string | null, questionId: string): string {
  return formatPracticeAnswer(answer, questionsById.value.get(questionId))
}

function optionBadge(index: number): string {
  return PRACTICE_OPTION_LABELS[index] ?? String.fromCharCode(65 + index)
}

function judgementLabel(option: string): string {
  return PRACTICE_JUDGEMENT_LABELS[option] ?? option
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

function scorePercentText(value: number | null): string {
  return value === null ? PRACTICE_TEXT.noAutoScore : `正确率 ${value}%`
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

watch(viewState, (state) => {
  if (state !== PRACTICE_VIEW_STATE.ANSWERING) {
    stopTimer()
    stopSpeakingTimer()
  }
})

watch(currentIndex, () => {
  stopSpeakingTimer()
  speakTimerRemaining.value = 0
})

onUnmounted(() => {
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

function selectOption(question: PracticeQuestion, option: string) {
  // 选项以 A/B/C 形式回传，与 answer_json 的规范答案保持一致。
  const index = question.options.indexOf(option)
  const key = index >= 0 ? optionBadge(index) : option
  answers.value = { ...answers.value, [question.id]: key }
}

function isOptionSelected(question: PracticeQuestion, option: string): boolean {
  const index = question.options.indexOf(option)
  const key = index >= 0 ? optionBadge(index) : option
  return (answers.value[question.id] ?? '') === key
}

function setFreeText(questionId: string, value: string) {
  answers.value = { ...answers.value, [questionId]: value }
}

async function submitPractice() {
  if (!session.value || !canSubmit.value) return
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

onMounted(async () => {
  await loadQuestionSets()
  const autoStartId = typeof route.query.set === 'string' ? route.query.set : ''
  if (
    autoStartId &&
    questionSets.value.some((set) => set.id === autoStartId && set.questionCount > 0)
  ) {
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
      class="exam"
      aria-labelledby="exam-title"
      data-testid="practice-answering"
    >
      <header class="exam__status">
        <div class="exam__status-inner">
          <h1 id="exam-title" class="exam__title" data-testid="exam-title">{{ activeSetTitle }}</h1>
          <div class="exam__status-right">
            <span class="exam__timer" data-testid="exam-timer">
              {{ PRACTICE_TEXT.elapsedTimer(formatElapsedSeconds(elapsedSeconds)) }}
            </span>
            <span class="exam__progress" data-testid="exam-progress">
              已答 {{ answeredCount }} / {{ totalQuestions }}
            </span>
          </div>
        </div>
      </header>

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
          <div class="exam__passage">
            <p class="exam__prompt-meta">
              <span class="practice__badge">{{ question.seq }}</span>
              <span>{{ questionTypeLabel(question.type) }}</span>
            </p>
            <p class="exam__prompt">{{ question.prompt }}</p>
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
                {{ PRACTICE_TEXT.essayBelowMin(question.minWords, essayWordCount(question.id)) }}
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
              <p v-if="question.part" class="practice__speaking-part" data-testid="speaking-part">
                {{ speakingPartLabel(question.part) }}
              </p>
              <ul
                v-if="(question.bulletPoints ?? []).length > 0"
                class="practice__bullets"
                data-testid="speaking-bullets"
              >
                <li v-for="(point, pointIndex) in question.bulletPoints ?? []" :key="pointIndex">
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

            <div v-else-if="question.options.length > 0" class="practice__options">
              <button
                v-for="(option, optionIndex) in question.options"
                :key="option"
                type="button"
                class="practice__option"
                :class="{ 'practice__option--selected': isOptionSelected(question, option) }"
                :aria-pressed="isOptionSelected(question, option)"
                @click="selectOption(question, option)"
              >
                <span
                  v-if="question.type === 'SINGLE_CHOICE'"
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
                  <template v-else>{{ option }}</template>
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

      <footer class="exam__actions">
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

          <div class="exam__sheet-wrap">
            <button
              type="button"
              class="exam__sheet-toggle"
              :aria-expanded="answerSheetOpen"
              data-testid="exam-sheet-toggle"
              @click="answerSheetOpen = !answerSheetOpen"
            >
              答题卡
            </button>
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
          </div>

          <div class="exam__submit-wrap">
            <AppButton
              type="button"
              class="exam__action-btn"
              :loading="isLoading"
              :disabled="!canSubmit"
              data-testid="practice-submit"
              @click="submitPractice"
            >
              交卷
            </AppButton>
            <p v-if="!canSubmit" class="exam__hint" data-testid="exam-unanswered">
              还有 {{ unansweredCount }} 题未作答
            </p>
          </div>
        </div>
      </footer>
    </section>

    <section
      v-else-if="viewState === PRACTICE_VIEW_STATE.RESULT && result"
      class="home-card exam-result"
      aria-labelledby="result-title"
      data-testid="practice-result"
    >
      <div class="exam-result__summary">
        <div>
          <p class="auth-eyebrow">练习结果</p>
          <h1 id="result-title" class="auth-title">本次成绩</h1>
        </div>
        <div class="exam-result__score">
          <strong data-testid="practice-score">
            <!-- 写作/口语这类不可判分的题不算“答对 0 题”，直接给占位符，避免学员误以为全错。 -->
            {{
              gradableCount > 0
                ? `${result.result.correctCount} / ${gradableCount}`
                : EMPTY_PLACEHOLDER
            }}
          </strong>
          <span class="practice__meta" data-testid="result-percent">
            {{ scorePercentText(result.result.scorePercent) }}
          </span>
          <span class="practice__meta" data-testid="result-gradable">
            {{ PRACTICE_TEXT.gradableSummary(gradableCount, result.result.totalQuestions) }}
          </span>
        </div>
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
          data-testid="practice-result-item"
        >
          <div class="exam-result__item-head">
            <span class="practice__badge">{{ item.seq }}</span>
            <p class="exam-result__prompt">{{ item.prompt }}</p>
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
          <p v-if="item.explanation" class="exam-result__explanation">{{ item.explanation }}</p>
        </li>
      </ol>

      <div class="practice__actions">
        <AppButton type="button" data-testid="practice-again" @click="backToList">
          再练一组
        </AppButton>
      </div>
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
  display: grid;
  gap: 1rem;
}

.exam__status {
  position: sticky;
  top: var(--app-shell-height);
  z-index: 30;
  color: var(--color-exam-bar-text);
  background: var(--color-exam-bar);
  border-radius: var(--radius-md);
}

.exam__status-inner {
  display: flex;
  gap: 1rem;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  padding: 0.85rem 1.25rem;
}

.exam__title {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 700;
}

.exam__status-right {
  display: flex;
  gap: 1.25rem;
  flex-wrap: wrap;
  align-items: center;
  font-size: 0.92rem;
  font-variant-numeric: tabular-nums;
}

.exam__timer {
  color: var(--color-exam-bar-muted);
}

.exam__progress {
  font-weight: 700;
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
  right: 0;
  bottom: calc(100% + 0.6rem);
  z-index: 35;
  display: grid;
  grid-template-columns: repeat(5, 2.4rem);
  gap: 0.5rem;
  padding: 0.9rem;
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

@media (min-width: 900px) {
  .exam__question {
    grid-template-columns: minmax(0, 1.2fr) minmax(20rem, 0.8fr);
    gap: 1.5rem;
  }
}
</style>
