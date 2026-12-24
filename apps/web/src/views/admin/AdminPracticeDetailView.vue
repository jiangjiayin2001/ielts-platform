<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { appendQuestion, getQuestionSet } from '../../api/adminPractice'
import { ApiClientError } from '../../api/http'
import type {
  AdminPracticeQuestion,
  AdminPracticeQuestionSetDetail,
  AdminPracticeQuestionType,
  AdminSpeakingPart,
  AdminTrueFalseValue,
} from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import {
  ADMIN_BULLET_POINT_MAX_COUNT,
  ADMIN_BULLET_POINT_MAX_LENGTH,
  ADMIN_ESSAY_MIN_WORDS_MAX,
  ADMIN_ESSAY_MIN_WORDS_MIN,
  ADMIN_EXPLANATION_MAX_LENGTH,
  ADMIN_OPTION_LABELS,
  ADMIN_OPTION_MAX_COUNT,
  ADMIN_OPTION_MIN_COUNT,
  ADMIN_PRACTICE_TEXT,
  ADMIN_QUESTION_PROMPT_MAX_LENGTH,
  ADMIN_QUESTION_TYPES,
  ADMIN_QUESTION_TYPE_LABELS,
  ADMIN_SHORT_ANSWER_MAX_LENGTH,
  ADMIN_SPEAKING_PARTS,
  ADMIN_SPEAKING_PART_LABELS,
  ADMIN_TRUE_FALSE_LABELS,
  ADMIN_TRUE_FALSE_OPTIONS,
  adminLicenseStatusLabel,
  adminQuestionTypeLabel,
  adminSkillLabel,
} from '../../constants/practiceAdmin'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import { ROUTES } from '../../constants/routes'
import { formatDateTime } from '../../utils/format'
import { buildQuestionRequest, parseQuestionPrompt } from '../../utils/practiceAdmin'

const route = useRoute()
const questionSetId = computed(() => (typeof route.params.id === 'string' ? route.params.id : ''))

const questionSet = ref<AdminPracticeQuestionSetDetail | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const notFound = ref(false)
const invalidLink = ref(false)
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const questionType = ref<AdminPracticeQuestionType>('SINGLE_CHOICE')
const prompt = ref('')
const options = ref<string[]>(['', ''])
const correctOption = ref('')
const trueFalseAnswer = ref<AdminTrueFalseValue | ''>('')
const shortAnswer = ref('')
const essayMinWords = ref('')
const speakingPart = ref<AdminSpeakingPart | ''>('')
const bulletPoints = ref<string[]>([])
const explanation = ref('')
const formErrors = reactive<Record<string, string>>({})
const formAlert = ref('')
const submitting = ref(false)

const sortedQuestions = computed<AdminPracticeQuestion[]>(() =>
  [...(questionSet.value?.questions ?? [])].sort((a, b) => a.seq - b.seq),
)

function isCorrupt(question: AdminPracticeQuestion): boolean {
  return parseQuestionPrompt(question.content) === null
}

function promptOf(question: AdminPracticeQuestion): string {
  return parseQuestionPrompt(question.content) ?? ADMIN_PRACTICE_TEXT.corruptPrompt
}

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

function isSetNotFound(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND || error.status === 404)
  )
}

function isSeqConflict(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT || error.status === 409)
  )
}

async function loadQuestionSet(): Promise<void> {
  const id = questionSetId.value
  if (!id) {
    questionSet.value = null
    loadError.value = ''
    notFound.value = false
    invalidLink.value = true
    isLoading.value = false
    return
  }
  isLoading.value = true
  loadError.value = ''
  notFound.value = false
  invalidLink.value = false
  try {
    questionSet.value = await getQuestionSet(id)
  } catch (error) {
    questionSet.value = null
    if (isSetNotFound(error)) {
      notFound.value = true
    } else if (error instanceof ApiClientError && error.status === 400) {
      invalidLink.value = true
    } else {
      loadError.value = toErrorMessage(error)
    }
  } finally {
    isLoading.value = false
  }
}

watch(
  questionSetId,
  () => {
    void loadQuestionSet()
  },
  { immediate: true },
)

function resetForm(): void {
  questionType.value = 'SINGLE_CHOICE'
  prompt.value = ''
  options.value = ['', '']
  correctOption.value = ''
  trueFalseAnswer.value = ''
  shortAnswer.value = ''
  essayMinWords.value = ''
  speakingPart.value = ''
  bulletPoints.value = []
  explanation.value = ''
  for (const key of Object.keys(formErrors)) delete formErrors[key]
  formAlert.value = ''
}

function addBulletPoint(): void {
  if (bulletPoints.value.length >= ADMIN_BULLET_POINT_MAX_COUNT) return
  bulletPoints.value = [...bulletPoints.value, '']
}

function removeBulletPoint(index: number): void {
  bulletPoints.value = bulletPoints.value.filter((_, current) => current !== index)
}

function addOption(): void {
  if (options.value.length >= ADMIN_OPTION_MAX_COUNT) return
  options.value = [...options.value, '']
}

function removeOption(index: number): void {
  if (options.value.length <= ADMIN_OPTION_MIN_COUNT) return
  const removedLabel = ADMIN_OPTION_LABELS[index]
  options.value = options.value.filter((_, current) => current !== index)
  if (correctOption.value === removedLabel) correctOption.value = ''
}

function validateForm(): boolean {
  for (const key of Object.keys(formErrors)) delete formErrors[key]
  formAlert.value = ''

  const trimmedPrompt = prompt.value.trim()
  if (!trimmedPrompt) {
    formErrors.prompt = ADMIN_PRACTICE_TEXT.promptRequired
  } else if (trimmedPrompt.length > ADMIN_QUESTION_PROMPT_MAX_LENGTH) {
    formErrors.prompt = ADMIN_PRACTICE_TEXT.promptTooLong
  }

  if (questionType.value === 'SINGLE_CHOICE') {
    const validOptions =
      options.value.length >= ADMIN_OPTION_MIN_COUNT &&
      options.value.every((option) => option.trim() !== '')
    if (!validOptions) formErrors.options = ADMIN_PRACTICE_TEXT.optionsRequired
    const selectedIndex = ADMIN_OPTION_LABELS.indexOf(
      correctOption.value as (typeof ADMIN_OPTION_LABELS)[number],
    )
    if (!correctOption.value || selectedIndex < 0 || selectedIndex >= options.value.length) {
      formErrors.answer = ADMIN_PRACTICE_TEXT.correctOptionRequired
    }
  } else if (questionType.value === 'TRUE_FALSE_NOT_GIVEN') {
    if (!trueFalseAnswer.value) formErrors.answer = ADMIN_PRACTICE_TEXT.trueFalseRequired
  } else if (questionType.value === 'ESSAY') {
    const rawMinWords = essayMinWords.value.trim()
    if (rawMinWords !== '') {
      const parsed = Number(rawMinWords)
      if (
        !Number.isInteger(parsed) ||
        parsed < ADMIN_ESSAY_MIN_WORDS_MIN ||
        parsed > ADMIN_ESSAY_MIN_WORDS_MAX
      ) {
        formErrors.minWords = ADMIN_PRACTICE_TEXT.essayMinWordsInvalid
      }
    }
  } else if (questionType.value === 'SPEAKING_PROMPT') {
    const trimmedBullets = bulletPoints.value.map((point) => point.trim())
    if (trimmedBullets.length > ADMIN_BULLET_POINT_MAX_COUNT) {
      formErrors.bulletPoints = ADMIN_PRACTICE_TEXT.bulletPointsTooMany
    } else if (
      trimmedBullets.some((point) => point === '' || point.length > ADMIN_BULLET_POINT_MAX_LENGTH)
    ) {
      formErrors.bulletPoints = ADMIN_PRACTICE_TEXT.bulletPointsInvalid
    }
  } else {
    const trimmedAnswer = shortAnswer.value.trim()
    if (!trimmedAnswer) {
      formErrors.answer = ADMIN_PRACTICE_TEXT.shortAnswerRequired
    } else if (trimmedAnswer.length > ADMIN_SHORT_ANSWER_MAX_LENGTH) {
      formErrors.answer = ADMIN_PRACTICE_TEXT.shortAnswerTooLong
    }
  }

  if (explanation.value.trim().length > ADMIN_EXPLANATION_MAX_LENGTH) {
    formErrors.explanation = ADMIN_PRACTICE_TEXT.explanationTooLong
  }

  return Object.keys(formErrors).length === 0
}

async function onSubmit(): Promise<void> {
  const current = questionSet.value
  if (!current || submitting.value) return
  if (!validateForm()) return

  submitting.value = true
  try {
    const body = buildQuestionRequest({
      type: questionType.value,
      prompt: prompt.value,
      options: options.value,
      correctOption: correctOption.value,
      trueFalseAnswer: trueFalseAnswer.value,
      shortAnswer: shortAnswer.value,
      explanation: explanation.value,
      minWords: essayMinWords.value,
      speakingPart: speakingPart.value,
      bulletPoints: bulletPoints.value,
    })
    const created = await appendQuestion(questionSetId.value, body)
    const nextQuestions = [...current.questions, created]
    questionSet.value = {
      ...current,
      questionCount: current.questionCount + 1,
      questions: nextQuestions,
    }
    const seq = Number.isFinite(created.seq) ? created.seq : nextQuestions.length
    resetForm()
    setNotice(`已添加第 ${seq} 题`, 'success')
  } catch (error) {
    if (isSeqConflict(error)) {
      setNotice(formatErrorMessage(ERROR_CODES.ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT), 'error')
      await loadQuestionSet()
    } else if (isSetNotFound(error)) {
      questionSet.value = null
      notFound.value = true
    } else {
      formAlert.value = toErrorMessage(error)
      if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
        const details = mapFieldErrors(error.details)
        for (const [field, message] of Object.entries(details)) {
          if (field === 'content.prompt') formErrors.prompt = message
          else if (field === 'content.options') formErrors.options = message
          else if (field === 'content.minWords') formErrors.minWords = message
          else if (field === 'content.bulletPoints') formErrors.bulletPoints = message
          else if (field === 'answer.value') formErrors.answer = message
          else if (field === 'explanation.text') formErrors.explanation = message
        }
      }
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="detail-page">
    <section
      v-if="isLoading"
      class="detail-card state-block"
      role="status"
      data-testid="detail-loading"
    >
      正在加载题目集…
    </section>

    <section
      v-else-if="notFound || invalidLink"
      class="detail-card state-block"
      role="alert"
      :data-testid="invalidLink ? 'detail-invalid-link' : 'detail-not-found'"
    >
      <p class="auth-eyebrow">{{ invalidLink ? '链接有问题' : '没有找到' }}</p>
      <h1 class="auth-title">{{ invalidLink ? '链接不完整' : '未找到题目集' }}</h1>
      <p class="auth-subtitle">
        {{
          invalidLink
            ? ADMIN_PRACTICE_TEXT.detailInvalidIdMessage
            : ADMIN_PRACTICE_TEXT.detailNotFoundMessage
        }}
      </p>
      <RouterLink class="detail-link detail-link--strong" :to="ROUTES.ADMIN_PRACTICE">
        返回题库列表
      </RouterLink>
    </section>

    <section
      v-else-if="loadError"
      class="detail-card state-block state-block--error"
      role="alert"
      data-testid="detail-error"
    >
      <span>{{ loadError }}</span>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="detail-retry"
        @click="loadQuestionSet"
      >
        {{ ADMIN_PRACTICE_TEXT.retry }}
      </AppButton>
    </section>

    <template v-else-if="questionSet">
      <section class="detail-card" aria-labelledby="question-set-title">
        <header class="detail-header">
          <div>
            <p class="auth-eyebrow">{{ ADMIN_PRACTICE_TEXT.detailEyebrow }}</p>
            <h1 id="question-set-title" class="auth-title" data-testid="detail-title">
              {{ questionSet.title }}
            </h1>
          </div>
          <span
            class="status-badge"
            :class="`status-badge--${questionSet.licenseStatus.toLowerCase()}`"
            data-testid="detail-licenseStatus"
          >
            {{ adminLicenseStatusLabel(questionSet.licenseStatus) }}
          </span>
        </header>

        <div
          v-if="notice"
          class="page-notice"
          :class="`page-notice--${noticeKind}`"
          :role="noticeKind === 'error' ? 'alert' : 'status'"
          data-testid="detail-notice"
        >
          {{ notice }}
        </div>

        <dl class="detail-grid">
          <div class="detail-row">
            <dt>技能</dt>
            <dd data-testid="detail-skill">{{ adminSkillLabel(questionSet.skill) }}</dd>
          </div>
          <div class="detail-row">
            <dt>等级</dt>
            <dd data-testid="detail-level">{{ questionSet.level }}</dd>
          </div>
          <div class="detail-row">
            <dt>许可状态</dt>
            <dd>{{ adminLicenseStatusLabel(questionSet.licenseStatus) }}</dd>
          </div>
          <div class="detail-row">
            <dt>题目数</dt>
            <dd data-testid="detail-questionCount">{{ questionSet.questionCount }} 题</dd>
          </div>
          <div v-if="questionSet.audioUrl" class="detail-row">
            <dt>听力音频</dt>
            <dd data-testid="detail-audioUrl">{{ questionSet.audioUrl }}</dd>
          </div>
          <div class="detail-row">
            <dt>创建时间</dt>
            <dd data-testid="detail-createdAt">{{ formatDateTime(questionSet.createdAt) }}</dd>
          </div>
        </dl>
      </section>

      <section class="detail-card" aria-labelledby="question-list-title">
        <h2 id="question-list-title" class="section-title">
          {{ ADMIN_PRACTICE_TEXT.questionListTitle }}
        </h2>
        <p
          v-if="sortedQuestions.length === 0"
          class="placeholder-card"
          data-testid="question-empty"
        >
          {{ ADMIN_PRACTICE_TEXT.questionEmpty }}
        </p>
        <ol v-else class="question-list" data-testid="question-list">
          <li
            v-for="question in sortedQuestions"
            :key="question.id"
            class="question-row"
            data-testid="question-row"
            :data-seq="question.seq"
          >
            <span class="question-row__seq">{{ question.seq }}</span>
            <span class="question-row__type">{{ adminQuestionTypeLabel(question.type) }}</span>
            <span
              class="question-row__prompt"
              :class="{ 'question-row__prompt--corrupt': isCorrupt(question) }"
              data-testid="question-prompt"
            >
              {{ promptOf(question) }}
            </span>
            <AppButton
              v-if="isCorrupt(question)"
              type="button"
              variant="secondary"
              class="inline-button"
              disabled
              data-testid="question-edit-disabled"
            >
              {{ ADMIN_PRACTICE_TEXT.corruptEditDisabled }}
            </AppButton>
          </li>
        </ol>
      </section>

      <section class="detail-card" aria-labelledby="add-question-title">
        <h2 id="add-question-title" class="section-title">
          {{ ADMIN_PRACTICE_TEXT.addQuestionTitle }}
        </h2>

        <form class="question-form" novalidate @submit.prevent="onSubmit">
          <div class="form-field">
            <label class="app-field__label" for="question-type">题型</label>
            <select
              id="question-type"
              v-model="questionType"
              class="app-field__input"
              name="type"
              data-testid="question-type"
            >
              <option v-for="type in ADMIN_QUESTION_TYPES" :key="type" :value="type">
                {{ ADMIN_QUESTION_TYPE_LABELS[type] }}
              </option>
            </select>
          </div>

          <div class="form-field" :class="{ 'app-field--invalid': Boolean(formErrors.prompt) }">
            <label class="app-field__label" for="question-prompt">
              {{ ADMIN_PRACTICE_TEXT.formPromptLabel }}
              <span aria-hidden="true">*</span>
            </label>
            <textarea
              id="question-prompt"
              v-model="prompt"
              class="app-field__input form-textarea"
              name="prompt"
              rows="3"
              :maxlength="ADMIN_QUESTION_PROMPT_MAX_LENGTH"
              :aria-invalid="Boolean(formErrors.prompt)"
              placeholder="请输入题干内容"
              data-testid="question-prompt-input"
            />
            <p
              v-if="formErrors.prompt"
              class="app-field__error"
              role="alert"
              data-testid="prompt-error"
            >
              {{ formErrors.prompt }}
            </p>
          </div>

          <div
            v-if="questionType === 'SINGLE_CHOICE'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.options || formErrors.answer) }"
            data-testid="single-choice-fields"
          >
            <span class="app-field__label">
              {{ ADMIN_PRACTICE_TEXT.formOptionsLabel }}
              <span aria-hidden="true">*</span>
            </span>
            <p class="app-field__hint" data-testid="correct-option-hint">
              {{ ADMIN_PRACTICE_TEXT.formCorrectOptionHint }}
            </p>
            <div
              v-for="(_option, index) in options"
              :key="index"
              class="option-row"
              data-testid="option-row"
            >
              <label class="option-row__choice">
                <input
                  v-model="correctOption"
                  type="radio"
                  name="correct-option"
                  :value="ADMIN_OPTION_LABELS[index]"
                  :aria-label="`把选项 ${ADMIN_OPTION_LABELS[index]} 设为正确答案`"
                  :data-testid="`correct-option-${ADMIN_OPTION_LABELS[index]}`"
                />
                <span>{{ ADMIN_OPTION_LABELS[index] }}</span>
              </label>
              <input
                v-model="options[index]"
                class="app-field__input"
                type="text"
                :name="`option-${ADMIN_OPTION_LABELS[index]}`"
                placeholder="请输入选项内容"
                :data-testid="`option-input-${index}`"
              />
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :disabled="options.length <= ADMIN_OPTION_MIN_COUNT"
                :data-testid="`remove-option-${index}`"
                @click="removeOption(index)"
              >
                {{ ADMIN_PRACTICE_TEXT.formRemoveOption }}
              </AppButton>
            </div>
            <div class="option-actions">
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :disabled="options.length >= ADMIN_OPTION_MAX_COUNT"
                data-testid="add-option"
                @click="addOption"
              >
                {{ ADMIN_PRACTICE_TEXT.formAddOption }}
              </AppButton>
              <span class="option-actions__hint">
                {{ options.length }} / {{ ADMIN_OPTION_MAX_COUNT }}
              </span>
            </div>
            <p
              v-if="formErrors.options"
              class="app-field__error"
              role="alert"
              data-testid="options-error"
            >
              {{ formErrors.options }}
            </p>
            <p
              v-if="formErrors.answer"
              class="app-field__error"
              role="alert"
              data-testid="answer-error"
            >
              {{ formErrors.answer }}
            </p>
          </div>

          <div
            v-else-if="questionType === 'TRUE_FALSE_NOT_GIVEN'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.answer) }"
            data-testid="true-false-fields"
          >
            <span class="app-field__label">
              {{ ADMIN_PRACTICE_TEXT.formCorrectLabel }}
              <span aria-hidden="true">*</span>
            </span>
            <div class="radio-group">
              <label
                v-for="(value, index) in ADMIN_TRUE_FALSE_OPTIONS"
                :key="value"
                class="radio-option"
              >
                <input
                  v-model="trueFalseAnswer"
                  type="radio"
                  name="true-false-answer"
                  :value="value"
                  :data-testid="`true-false-option-${index}`"
                />
                <span>{{ ADMIN_TRUE_FALSE_LABELS[value] }}</span>
              </label>
            </div>
            <p
              v-if="formErrors.answer"
              class="app-field__error"
              role="alert"
              data-testid="answer-error"
            >
              {{ formErrors.answer }}
            </p>
          </div>

          <div
            v-else-if="questionType === 'ESSAY'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.minWords) }"
            data-testid="essay-fields"
          >
            <label class="app-field__label" for="essay-min-words">
              {{ ADMIN_PRACTICE_TEXT.essayMinWordsLabel }}
            </label>
            <input
              id="essay-min-words"
              v-model="essayMinWords"
              class="app-field__input"
              type="number"
              name="minWords"
              min="50"
              max="1000"
              :aria-invalid="Boolean(formErrors.minWords)"
              :placeholder="ADMIN_PRACTICE_TEXT.essayMinWordsPlaceholder"
              data-testid="essay-min-words"
            />
            <p class="app-field__hint">{{ ADMIN_PRACTICE_TEXT.essayAnswerHint }}</p>
            <p
              v-if="formErrors.minWords"
              class="app-field__error"
              role="alert"
              data-testid="min-words-error"
            >
              {{ formErrors.minWords }}
            </p>
            <p
              v-if="formErrors.answer"
              class="app-field__error"
              role="alert"
              data-testid="answer-error"
            >
              {{ formErrors.answer }}
            </p>
          </div>

          <div
            v-else-if="questionType === 'SPEAKING_PROMPT'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.bulletPoints) }"
            data-testid="speaking-fields"
          >
            <label class="app-field__label" for="speaking-part">
              {{ ADMIN_PRACTICE_TEXT.speakingPartLabel }}
            </label>
            <select
              id="speaking-part"
              v-model="speakingPart"
              class="app-field__input"
              name="part"
              data-testid="speaking-part"
            >
              <option value="">{{ ADMIN_PRACTICE_TEXT.speakingPartNone }}</option>
              <option v-for="part in ADMIN_SPEAKING_PARTS" :key="part" :value="part">
                {{ ADMIN_SPEAKING_PART_LABELS[part] }}
              </option>
            </select>
            <span class="app-field__label">{{ ADMIN_PRACTICE_TEXT.bulletPointsLabel }}</span>
            <div
              v-for="(_point, index) in bulletPoints"
              :key="index"
              class="bullet-row"
              data-testid="bullet-point-row"
            >
              <input
                v-model="bulletPoints[index]"
                class="app-field__input"
                type="text"
                :name="`bullet-${index}`"
                :maxlength="ADMIN_BULLET_POINT_MAX_LENGTH"
                :placeholder="ADMIN_PRACTICE_TEXT.bulletPointsPlaceholder"
                :data-testid="`bullet-point-input-${index}`"
              />
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :data-testid="`remove-bullet-${index}`"
                @click="removeBulletPoint(index)"
              >
                {{ ADMIN_PRACTICE_TEXT.bulletPointsRemove }}
              </AppButton>
            </div>
            <div class="option-actions">
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :disabled="bulletPoints.length >= ADMIN_BULLET_POINT_MAX_COUNT"
                data-testid="add-bullet"
                @click="addBulletPoint"
              >
                {{ ADMIN_PRACTICE_TEXT.bulletPointsAdd }}
              </AppButton>
              <span class="option-actions__hint">
                {{ bulletPoints.length }} / {{ ADMIN_BULLET_POINT_MAX_COUNT }}
              </span>
            </div>
            <p class="app-field__hint">{{ ADMIN_PRACTICE_TEXT.speakingAnswerHint }}</p>
            <p
              v-if="formErrors.bulletPoints"
              class="app-field__error"
              role="alert"
              data-testid="bullet-points-error"
            >
              {{ formErrors.bulletPoints }}
            </p>
            <p
              v-if="formErrors.answer"
              class="app-field__error"
              role="alert"
              data-testid="answer-error"
            >
              {{ formErrors.answer }}
            </p>
          </div>

          <div
            v-else
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.answer) }"
            data-testid="short-answer-fields"
          >
            <label class="app-field__label" for="short-answer-input">
              {{ ADMIN_PRACTICE_TEXT.formCorrectLabel }}
              <span aria-hidden="true">*</span>
            </label>
            <input
              id="short-answer-input"
              v-model="shortAnswer"
              class="app-field__input"
              type="text"
              name="shortAnswer"
              :maxlength="ADMIN_SHORT_ANSWER_MAX_LENGTH"
              :aria-invalid="Boolean(formErrors.answer)"
              placeholder="请输入参考答案"
              data-testid="short-answer-input"
            />
            <p
              v-if="formErrors.answer"
              class="app-field__error"
              role="alert"
              data-testid="answer-error"
            >
              {{ formErrors.answer }}
            </p>
          </div>

          <div
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.explanation) }"
          >
            <label class="app-field__label" for="question-explanation">
              {{ ADMIN_PRACTICE_TEXT.formExplanationLabel }}
            </label>
            <textarea
              id="question-explanation"
              v-model="explanation"
              class="app-field__input form-textarea"
              name="explanation"
              rows="3"
              :maxlength="ADMIN_EXPLANATION_MAX_LENGTH"
              :aria-invalid="Boolean(formErrors.explanation)"
              placeholder="填写后会展示给学员"
              data-testid="question-explanation"
            />
            <p
              v-if="formErrors.explanation"
              class="app-field__error"
              role="alert"
              data-testid="explanation-error"
            >
              {{ formErrors.explanation }}
            </p>
          </div>

          <p v-if="formAlert" class="form-alert" role="alert" data-testid="question-form-error">
            {{ formAlert }}
          </p>

          <div class="form-actions">
            <AppButton
              type="submit"
              class="inline-button"
              :loading="submitting"
              data-testid="question-submit"
            >
              {{ ADMIN_PRACTICE_TEXT.formSubmit }}
            </AppButton>
          </div>
        </form>
      </section>
    </template>
  </main>
</template>

<style scoped>
.detail-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 60rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.detail-link {
  font-size: 0.92rem;
  font-weight: 600;
}

.detail-link--strong {
  margin-top: 0.5rem;
}

.detail-card {
  display: grid;
  gap: 1rem;
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.detail-header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
}

.inline-button {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.state-block {
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.state-block--error {
  color: var(--color-danger);
}

.detail-grid {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 1.1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.detail-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  justify-content: space-between;
  font-size: 0.94rem;
}

.detail-row dt {
  color: var(--color-text-subtle);
}

.detail-row dd {
  margin: 0;
  font-weight: 600;
}

.section-title {
  margin: 0;
  font-size: 1.1rem;
}

.placeholder-card {
  margin: 0;
  padding: 1.5rem 1rem;
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  text-align: center;
}

.status-badge {
  display: inline-block;
  padding: 0.18rem 0.6rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 700;
}

.status-badge--licensed {
  background: var(--color-success-soft);
  color: var(--color-success);
}

.status-badge--internal {
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.page-notice {
  margin: 0;
  padding: 0.75rem 0.9rem;
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
  color: var(--color-success);
  font-size: 0.92rem;
}

.page-notice--error {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.question-list {
  display: grid;
  gap: 0.65rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.question-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  padding: 0.8rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 0.93rem;
}

.question-row__seq {
  color: var(--color-primary);
  font-weight: 700;
}

.question-row__type {
  padding: 0.15rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
}

.question-row__prompt {
  flex: 1 1 18rem;
  color: var(--color-text);
  line-height: 1.55;
  white-space: pre-line;
}

.question-row__prompt--corrupt {
  color: var(--color-danger);
}

.question-form {
  display: grid;
  gap: 1rem;
}

.form-field {
  display: grid;
  gap: 0.4rem;
}

.form-textarea {
  min-height: 5.5rem;
  resize: vertical;
}

.option-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.55rem;
  align-items: center;
}

.option-row .app-field__input {
  flex: 1 1 14rem;
}

.option-row__choice {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  min-width: 3rem;
  font-weight: 700;
}

.option-actions {
  display: flex;
  gap: 0.75rem;
  align-items: center;
}

.option-actions__hint {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.radio-group {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem;
}

.radio-option {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  font-size: 0.94rem;
}

.bullet-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.55rem;
  align-items: center;
}

.bullet-row .app-field__input {
  flex: 1 1 14rem;
}

.form-actions {
  display: flex;
  justify-content: flex-start;
}
</style>
