<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import AppButton from '../components/AppButton.vue'
import { ApiClientError } from '../api/http'
import {
  practiceApi,
  type PracticeQuestion,
  type PracticeResultData,
  type PracticeSessionData,
  type QuestionSetSummary,
  type SubmitAnswer,
} from '../api/practice'
import {
  PRACTICE_VIEW_STATE,
  questionTypeLabel,
  skillLabel,
  type PracticeViewState,
} from '../constants/practice'
import { ROUTES } from '../constants/routes'

const viewState = ref<PracticeViewState>(PRACTICE_VIEW_STATE.LIST)
const questionSets = ref<QuestionSetSummary[]>([])
const session = ref<PracticeSessionData | null>(null)
const result = ref<PracticeResultData | null>(null)
const answers = ref<Record<string, string>>({})
const isLoading = ref(false)
const errorMessage = ref('')
const startedAtMs = ref(0)

const answeredCount = computed(() =>
  session.value
    ? session.value.questions.filter((q) => (answers.value[q.id] ?? '').trim() !== '').length
    : 0,
)
const totalQuestions = computed(() => session.value?.questions.length ?? 0)
const canSubmit = computed(
  () => totalQuestions.value > 0 && answeredCount.value === totalQuestions.value,
)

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
    viewState.value = PRACTICE_VIEW_STATE.ANSWERING
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function selectOption(question: PracticeQuestion, option: string) {
  // 选项以 A/B/C 形式回传，与 answer_json 的规范答案保持一致。
  const index = question.options.indexOf(option)
  const key = index >= 0 ? String.fromCharCode(65 + index) : option
  answers.value = { ...answers.value, [question.id]: key }
}

function isOptionSelected(question: PracticeQuestion, option: string): boolean {
  const index = question.options.indexOf(option)
  const key = index >= 0 ? String.fromCharCode(65 + index) : option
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
    const elapsedSeconds = Math.max(1, Math.round((Date.now() - startedAtMs.value) / 1000))
    result.value = await practiceApi.submitSession(
      session.value.session.id,
      payload,
      elapsedSeconds,
    )
    viewState.value = PRACTICE_VIEW_STATE.RESULT
  } catch (error) {
    errorMessage.value = resolveErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function backToList() {
  viewState.value = PRACTICE_VIEW_STATE.LIST
  session.value = null
  result.value = null
  answers.value = {}
  errorMessage.value = ''
  void loadQuestionSets()
}

onMounted(loadQuestionSets)
</script>

<template>
  <main class="practice">
    <header class="practice__header">
      <RouterLink class="practice__back" :to="ROUTES.STUDENT_HOME">← 返回个人空间</RouterLink>
      <div class="practice__nav">
        <h1 class="auth-title">练习中心</h1>
        <RouterLink
          class="practice__history-entry"
          :to="ROUTES.STUDENT_PRACTICE_HISTORY"
          data-testid="practice-history-entry"
        >
          查看历史成绩
        </RouterLink>
      </div>
    </header>

    <p v-if="errorMessage" class="practice__error" role="alert" data-testid="practice-error">
      {{ errorMessage }}
    </p>

    <section
      v-if="viewState === PRACTICE_VIEW_STATE.LIST"
      class="home-card"
      aria-labelledby="sets-title"
      data-testid="practice-set-list"
    >
      <h2 id="sets-title" class="home-card__title">选择练习</h2>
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
              {{ skillLabel(set.skill) }} · {{ set.level }} · {{ set.questionCount }} 题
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
      class="home-card"
      aria-labelledby="answering-title"
      data-testid="practice-answering"
    >
      <h2 id="answering-title" class="home-card__title">
        答题进度 {{ answeredCount }} / {{ totalQuestions }}
      </h2>

      <ol class="practice__questions">
        <li
          v-for="question in session.questions"
          :key="question.id"
          class="practice__question"
          data-testid="practice-question"
        >
          <p class="practice__prompt">
            <span class="practice__badge">{{ question.seq }}</span>
            {{ question.prompt }}
            <small class="practice__type">{{ questionTypeLabel(question.type) }}</small>
          </p>
          <div v-if="question.options.length > 0" class="practice__options">
            <button
              v-for="option in question.options"
              :key="option"
              type="button"
              class="practice__option"
              :class="{ 'practice__option--selected': isOptionSelected(question, option) }"
              @click="selectOption(question, option)"
            >
              {{ option }}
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
        </li>
      </ol>

      <div class="practice__actions">
        <AppButton
          type="button"
          :loading="isLoading"
          :disabled="!canSubmit"
          data-testid="practice-submit"
          @click="submitPractice"
        >
          提交答案
        </AppButton>
        <p v-if="!canSubmit" class="practice__hint">请先完成全部题目再提交</p>
      </div>
    </section>

    <section
      v-else-if="viewState === PRACTICE_VIEW_STATE.RESULT && result"
      class="home-card"
      aria-labelledby="result-title"
      data-testid="practice-result"
    >
      <h2 id="result-title" class="home-card__title">练习结果</h2>
      <div class="practice__score">
        <strong data-testid="practice-score"
          >{{ result.result.correctCount }} / {{ result.result.totalQuestions }}</strong
        >
        <span class="practice__meta">正确率 {{ result.result.scorePercent }}%</span>
      </div>

      <ol class="practice__questions">
        <li
          v-for="item in result.items"
          :key="item.questionId"
          class="practice__question"
          data-testid="practice-result-item"
        >
          <p class="practice__prompt">
            <span class="practice__badge">{{ item.seq }}</span>
            {{ item.prompt }}
            <span
              class="practice__verdict"
              :class="item.correct ? 'practice__verdict--correct' : 'practice__verdict--wrong'"
            >
              {{ item.correct ? '正确' : '错误' }}
            </span>
          </p>
          <p class="practice__meta">你的答案：{{ item.givenAnswer ?? '未作答' }}</p>
          <p v-if="!item.correct" class="practice__meta">正确答案：{{ item.correctAnswer }}</p>
          <p v-if="item.explanation" class="practice__explanation">{{ item.explanation }}</p>
        </li>
      </ol>

      <div class="practice__actions">
        <AppButton type="button" data-testid="practice-again" @click="backToList"
          >再练一组</AppButton
        >
      </div>
    </section>
  </main>
</template>

<style scoped>
.practice {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 52rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.practice__header {
  display: grid;
  gap: 0.4rem;
}

.practice__back {
  color: var(--color-text-subtle);
  font-size: 0.88rem;
  text-decoration: none;
}

.practice__back:hover {
  color: var(--color-text);
}

.practice__nav {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
}

.practice__history-entry {
  color: var(--color-accent, #4f46e5);
  font-size: 0.9rem;
  font-weight: 600;
  text-decoration: none;
}

.practice__history-entry:hover {
  text-decoration: underline;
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

.home-card__title {
  margin: 0;
  font-size: 1.1rem;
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

.practice__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.practice__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.practice__error {
  margin: 0;
  padding: 0.75rem 1rem;
  color: var(--color-danger, #b42318);
  background: var(--color-danger-surface, #fef3f2);
  border: 1px solid var(--color-danger-border, #fecdca);
  border-radius: var(--radius-md);
}

.practice__questions {
  display: grid;
  gap: 1rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.practice__question {
  display: grid;
  gap: 0.6rem;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.practice__prompt {
  display: flex;
  gap: 0.5rem;
  align-items: baseline;
  margin: 0;
  line-height: 1.6;
}

.practice__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.5rem;
  height: 1.5rem;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  border: 1px solid var(--color-border);
  border-radius: 999px;
}

.practice__type {
  color: var(--color-text-subtle);
  font-size: 0.78rem;
}

.practice__options {
  display: grid;
  gap: 0.5rem;
}

.practice__option {
  padding: 0.6rem 0.85rem;
  color: var(--color-text);
  text-align: left;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  cursor: pointer;
}

.practice__option:hover {
  border-color: var(--color-border-strong, #cbd5e1);
}

.practice__option--selected {
  background: var(--color-accent-surface, #eef2ff);
  border-color: var(--color-accent, #4f46e5);
}

.practice__input {
  padding: 0.6rem 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.practice__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
}

.practice__score {
  display: flex;
  gap: 0.75rem;
  align-items: baseline;
}

.practice__score strong {
  font-size: 1.8rem;
}

.practice__verdict {
  padding: 0.1rem 0.5rem;
  font-size: 0.78rem;
  border-radius: 999px;
}

.practice__verdict--correct {
  color: #067647;
  background: #ecfdf3;
}

.practice__verdict--wrong {
  color: #b42318;
  background: #fef3f2;
}

.practice__explanation {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
  line-height: 1.6;
}
</style>
