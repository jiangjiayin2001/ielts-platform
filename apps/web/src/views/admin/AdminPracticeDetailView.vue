<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import {
  addLibraryQuestion,
  deleteLibraryQuestion,
  getAdminQuestionSet,
  listAdminQuestions,
  updateLibraryQuestion,
} from '../../api/adminQuestionSets'
import { ApiClientError } from '../../api/http'
import type {
  AdminQuestionBody,
  AdminQuestionCreated,
  AdminQuestionSetLibraryDetail,
  AdminSpeakingPart,
  AdminTrueFalseValue,
  AdminYesNoValue,
} from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import {
  ADMIN_BULLET_POINT_MAX_COUNT,
  ADMIN_BULLET_POINT_MAX_LENGTH,
  ADMIN_COMPLETION_MAX_BLANKS,
  ADMIN_ESSAY_MIN_WORDS_MAX,
  ADMIN_ESSAY_MIN_WORDS_MIN,
  ADMIN_EXPLANATION_MAX_LENGTH,
  ADMIN_MATCHING_POOL_MAX_COUNT,
  ADMIN_MATCHING_POOL_MIN_COUNT,
  ADMIN_MULTIPLE_MAX_ANSWERS,
  ADMIN_MULTIPLE_MIN_ANSWERS,
  ADMIN_MULTIPLE_MIN_OPTIONS,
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
  ADMIN_YES_NO_LABELS,
  ADMIN_YES_NO_OPTIONS,
  adminQuestionTypeLabel,
  adminSkillLabel,
} from '../../constants/practiceAdmin'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import { ROUTES } from '../../constants/routes'
import { formatDateTime } from '../../utils/format'
import {
  analyzeCompletionPrompt,
  buildQuestionRequest,
  matchingPoolKey,
  questionPromptOf,
  questionToFormInput,
} from '../../utils/practiceAdmin'
import { formatPromptBlanks } from '../../utils/promptBlanks'

const route = useRoute()
const questionSetId = computed(() => (typeof route.params.id === 'string' ? route.params.id : ''))

const questionSet = ref<AdminQuestionSetLibraryDetail | null>(null)
const questions = ref<AdminQuestionCreated[]>([])
const isLoading = ref(true)
const loadError = ref('')
const notFound = ref(false)
const invalidLink = ref(false)
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const questionType = ref<AdminQuestionBody['type']>('SINGLE_CHOICE')
const prompt = ref('')
const options = ref<string[]>(['', ''])
const correctOption = ref('')
const trueFalseAnswer = ref<AdminTrueFalseValue | ''>('')
const yesNoAnswer = ref<AdminYesNoValue | ''>('')
const multipleAnswers = ref<string[]>([])
const matchingPool = ref<string[]>(['', ''])
const matchingAnswer = ref('')
const completionAnswers = ref<string[]>([''])
const shortAnswer = ref('')
const essayMinWords = ref('')
const speakingPart = ref<AdminSpeakingPart | ''>('')
const bulletPoints = ref<string[]>([])
const explanation = ref('')
const formErrors = reactive<Record<string, string>>({})
const formAlert = ref('')
const submitting = ref(false)
const editingQuestion = ref<AdminQuestionCreated | null>(null)
const deleteTarget = ref<AdminQuestionCreated | null>(null)
const deleting = ref(false)
const deleteError = ref('')

const completionInfo = computed(() => analyzeCompletionPrompt(prompt.value))

const completionBlankCount = computed(() =>
  completionInfo.value.valid && completionInfo.value.blankCount <= ADMIN_COMPLETION_MAX_BLANKS
    ? completionInfo.value.blankCount
    : 0,
)

interface MatchingPoolOption {
  key: string
  label: string
}

const matchingPoolOptions = computed<MatchingPoolOption[]>(() => {
  const seen = new Set<string>()
  const result: MatchingPoolOption[] = []
  for (const raw of matchingPool.value) {
    const label = raw.trim()
    if (!label) continue
    const key = matchingPoolKey(label)
    if (!key || seen.has(key)) continue
    seen.add(key)
    result.push({ key, label })
  }
  return result
})

watch(
  [prompt, questionType],
  () => {
    if (questionType.value !== 'COMPLETION') return
    const count = completionBlankCount.value
    if (count === 0) return
    const current = completionAnswers.value
    if (current.length === count) return
    completionAnswers.value = Array.from({ length: count }, (_, index) => current[index] ?? '')
  },
  { immediate: true },
)

watch(questionType, (next) => {
  if (next === 'MULTIPLE_ANSWER' && options.value.length < ADMIN_MULTIPLE_MIN_OPTIONS) {
    options.value = Array.from(
      { length: ADMIN_MULTIPLE_MIN_OPTIONS },
      (_, index) => options.value[index] ?? '',
    )
  }
})

const sortedQuestions = computed<AdminQuestionCreated[]>(() =>
  [...questions.value].sort((a, b) => a.seq - b.seq),
)

const isEditing = computed(() => editingQuestion.value !== null)

const formTitle = computed(() =>
  editingQuestion.value
    ? ADMIN_PRACTICE_TEXT.editQuestionTitle(editingQuestion.value.seq)
    : ADMIN_PRACTICE_TEXT.addQuestionTitle,
)

function isCorrupt(question: AdminQuestionCreated): boolean {
  return questionPromptOf(question.content) === null
}

function promptOf(question: AdminQuestionCreated): string {
  return questionPromptOf(question.content) ?? ADMIN_PRACTICE_TEXT.corruptPrompt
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

function isQuestionNotFound(error: unknown): boolean {
  return (
    error instanceof ApiClientError && error.code === ERROR_CODES.ADMIN_PRACTICE_QUESTION_NOT_FOUND
  )
}

async function loadQuestionSet(): Promise<void> {
  const id = questionSetId.value
  if (!id) {
    questionSet.value = null
    questions.value = []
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
    const [detail, list] = await Promise.all([getAdminQuestionSet(id), listAdminQuestions(id)])
    questionSet.value = detail
    questions.value = list
  } catch (error) {
    questionSet.value = null
    questions.value = []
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
  editingQuestion.value = null
  questionType.value = 'SINGLE_CHOICE'
  prompt.value = ''
  options.value = ['', '']
  correctOption.value = ''
  trueFalseAnswer.value = ''
  yesNoAnswer.value = ''
  multipleAnswers.value = []
  matchingPool.value = ['', '']
  matchingAnswer.value = ''
  completionAnswers.value = ['']
  shortAnswer.value = ''
  essayMinWords.value = ''
  speakingPart.value = ''
  bulletPoints.value = []
  explanation.value = ''
  for (const key of Object.keys(formErrors)) delete formErrors[key]
  formAlert.value = ''
}

function startEdit(question: AdminQuestionCreated): void {
  const input = questionToFormInput(question)
  if (!input) {
    setNotice(ADMIN_PRACTICE_TEXT.corruptPrompt, 'error')
    return
  }
  resetForm()
  editingQuestion.value = question
  questionType.value = input.type
  prompt.value = input.prompt
  options.value = [...input.options]
  correctOption.value = input.correctOption
  trueFalseAnswer.value = input.trueFalseAnswer
  yesNoAnswer.value = input.yesNoAnswer ?? ''
  multipleAnswers.value = [...(input.multipleAnswers ?? [])]
  matchingPool.value = [...(input.matchingPool ?? ['', ''])]
  matchingAnswer.value = input.matchingAnswer ?? ''
  completionAnswers.value = [...(input.completionAnswers ?? [''])]
  shortAnswer.value = input.shortAnswer
  essayMinWords.value = input.minWords ?? ''
  speakingPart.value = (input.speakingPart ?? '') as AdminSpeakingPart | ''
  bulletPoints.value = [...(input.bulletPoints ?? [])]
  explanation.value = input.explanation
  notice.value = ''
}

function cancelEdit(): void {
  resetForm()
  notice.value = ''
}

function openDeleteDialog(question: AdminQuestionCreated): void {
  deleteTarget.value = question
  deleteError.value = ''
}

function closeDeleteDialog(): void {
  if (deleting.value) return
  deleteTarget.value = null
  deleteError.value = ''
}

async function confirmDelete(): Promise<void> {
  const target = deleteTarget.value
  if (!target || deleting.value) return
  deleting.value = true
  deleteError.value = ''
  try {
    await deleteLibraryQuestion(questionSetId.value, target.id)
    deleteTarget.value = null
    if (editingQuestion.value?.id === target.id) resetForm()
    setNotice(ADMIN_PRACTICE_TEXT.deletedNotice, 'success')
    await loadQuestionSet()
  } catch (error) {
    if (isQuestionNotFound(error)) {
      deleteTarget.value = null
      if (editingQuestion.value?.id === target.id) resetForm()
      setNotice(toErrorMessage(error), 'error')
      await loadQuestionSet()
    } else {
      const message = toErrorMessage(error)
      deleteError.value = message
      setNotice(message, 'error')
    }
  } finally {
    deleting.value = false
  }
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
  options.value = options.value.filter((_, current) => current !== index)
  const shiftLabel = (label: string): string => {
    const labelIndex = ADMIN_OPTION_LABELS.indexOf(label as (typeof ADMIN_OPTION_LABELS)[number])
    if (labelIndex < 0) return label
    if (labelIndex === index) return ''
    if (labelIndex > index) return ADMIN_OPTION_LABELS[labelIndex - 1] ?? ''
    return label
  }
  if (correctOption.value) correctOption.value = shiftLabel(correctOption.value)
  multipleAnswers.value = multipleAnswers.value
    .map((label) => shiftLabel(label))
    .filter((label) => label !== '')
}

function addMatchingPoolEntry(): void {
  if (matchingPool.value.length >= ADMIN_MATCHING_POOL_MAX_COUNT) return
  matchingPool.value = [...matchingPool.value, '']
}

function removeMatchingPoolEntry(index: number): void {
  if (matchingPool.value.length <= ADMIN_MATCHING_POOL_MIN_COUNT) return
  const removedEntry = matchingPool.value[index] ?? ''
  const removedKey = removedEntry.trim() ? matchingPoolKey(removedEntry) : ''
  matchingPool.value = matchingPool.value.filter((_, current) => current !== index)
  if (removedKey && matchingAnswer.value === removedKey) matchingAnswer.value = ''
}

function currentCompletionAnswers(): string[] {
  const count = completionBlankCount.value
  return Array.from({ length: count }, (_, index) => completionAnswers.value[index] ?? '')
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
  } else if (questionType.value === 'MULTIPLE_ANSWER') {
    const validOptions =
      options.value.length >= ADMIN_MULTIPLE_MIN_OPTIONS &&
      options.value.every((option) => option.trim() !== '')
    if (!validOptions) formErrors.options = ADMIN_PRACTICE_TEXT.multiOptionsRequired
    const selected = [...new Set(multipleAnswers.value)]
    const allWithinRange = selected.every((label) => {
      const labelIndex = ADMIN_OPTION_LABELS.indexOf(label as (typeof ADMIN_OPTION_LABELS)[number])
      return labelIndex >= 0 && labelIndex < options.value.length
    })
    if (
      selected.length < ADMIN_MULTIPLE_MIN_ANSWERS ||
      selected.length > ADMIN_MULTIPLE_MAX_ANSWERS ||
      !allWithinRange
    ) {
      formErrors.answer = ADMIN_PRACTICE_TEXT.multiAnswersRequired
    }
  } else if (questionType.value === 'TRUE_FALSE_NOT_GIVEN') {
    if (!trueFalseAnswer.value) formErrors.answer = ADMIN_PRACTICE_TEXT.trueFalseRequired
  } else if (questionType.value === 'YES_NO_NOT_GIVEN') {
    if (!yesNoAnswer.value) formErrors.answer = ADMIN_PRACTICE_TEXT.yesNoRequired
  } else if (questionType.value === 'MATCHING') {
    const trimmedPool = matchingPool.value.map((entry) => entry.trim())
    const nonEmptyPool = trimmedPool.filter((entry) => entry !== '')
    const keys = nonEmptyPool.map((entry) => matchingPoolKey(entry))
    const uniqueKeys = new Set(keys.filter((key) => key !== ''))
    if (trimmedPool.length > ADMIN_MATCHING_POOL_MAX_COUNT) {
      formErrors.options = ADMIN_PRACTICE_TEXT.matchingPoolTooMany
    } else if (
      nonEmptyPool.length < ADMIN_MATCHING_POOL_MIN_COUNT ||
      nonEmptyPool.length !== trimmedPool.length ||
      keys.some((key) => key === '')
    ) {
      formErrors.options = ADMIN_PRACTICE_TEXT.matchingPoolRequired
    } else if (uniqueKeys.size !== keys.length) {
      formErrors.options = ADMIN_PRACTICE_TEXT.matchingPoolDuplicate
    }
    if (!matchingAnswer.value || !uniqueKeys.has(matchingPoolKey(matchingAnswer.value))) {
      formErrors.answer = ADMIN_PRACTICE_TEXT.matchingAnswerRequired
    }
  } else if (questionType.value === 'COMPLETION') {
    if (!formErrors.prompt) {
      if (!completionInfo.value.valid) {
        formErrors.prompt = ADMIN_PRACTICE_TEXT.completionPlaceholderRequired
      } else if (completionInfo.value.blankCount > ADMIN_COMPLETION_MAX_BLANKS) {
        formErrors.prompt = ADMIN_PRACTICE_TEXT.completionBlankTooMany
      }
    }
    if (
      completionInfo.value.valid &&
      completionInfo.value.blankCount <= ADMIN_COMPLETION_MAX_BLANKS
    ) {
      const answers = currentCompletionAnswers()
      if (
        answers.length !== completionInfo.value.blankCount ||
        answers.some((value) => value.trim() === '')
      ) {
        formErrors.answer = ADMIN_PRACTICE_TEXT.completionAnswerRequired
      }
    }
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
      yesNoAnswer: yesNoAnswer.value,
      multipleAnswers: multipleAnswers.value,
      matchingPool: matchingPool.value,
      matchingAnswer: matchingAnswer.value,
      completionAnswers: currentCompletionAnswers(),
      shortAnswer: shortAnswer.value,
      explanation: explanation.value,
      minWords: essayMinWords.value,
      speakingPart: speakingPart.value,
      bulletPoints: bulletPoints.value,
    })
    const editing = editingQuestion.value
    if (editing) {
      const updated = await updateLibraryQuestion(questionSetId.value, editing.id, body)
      const seq = Number.isFinite(updated.seq) ? updated.seq : editing.seq
      resetForm()
      setNotice(ADMIN_PRACTICE_TEXT.updatedNotice(seq), 'success')
      await loadQuestionSet()
    } else {
      const created = await addLibraryQuestion(questionSetId.value, body)
      questions.value = [...questions.value, created]
      const seq = Number.isFinite(created.seq) ? created.seq : questions.value.length
      resetForm()
      setNotice(`已添加第 ${seq} 题`, 'success')
    }
  } catch (error) {
    if (isQuestionNotFound(error)) {
      resetForm()
      setNotice(toErrorMessage(error), 'error')
      await loadQuestionSet()
    } else if (isSeqConflict(error)) {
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
          else if (field === 'content.pool') formErrors.options = message
          else if (field === 'content.blankCount') formErrors.prompt = message
          else if (field === 'content.minWords') formErrors.minWords = message
          else if (field === 'content.bulletPoints') formErrors.bulletPoints = message
          else if (field === 'answer.value') formErrors.answer = message
          else if (field === 'answer.values') formErrors.answer = message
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
    <RouterLink
      class="detail-link back-link"
      :to="ROUTES.ADMIN_QUESTION_SETS"
      data-testid="back-to-question-sets"
    >
      返回题库管理
    </RouterLink>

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
      <RouterLink class="detail-link detail-link--strong" :to="ROUTES.ADMIN_QUESTION_SETS">
        返回题库管理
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
            :class="`status-badge--${questionSet.published ? 'published' : 'draft'}`"
            data-testid="detail-published"
          >
            {{ questionSet.published ? '已发布' : '未发布' }}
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
            <dt>发布状态</dt>
            <dd>{{ questionSet.published ? '已发布' : '未发布' }}</dd>
          </div>
          <div class="detail-row">
            <dt>题目数</dt>
            <dd data-testid="detail-questionCount">{{ sortedQuestions.length }} 题</dd>
          </div>
          <div v-if="questionSet.audioUrl" class="detail-row">
            <dt>听力音频</dt>
            <dd data-testid="detail-audioUrl">{{ questionSet.audioUrl }}</dd>
          </div>
          <div class="detail-row">
            <dt>更新时间</dt>
            <dd data-testid="detail-updatedAt">{{ formatDateTime(questionSet.updatedAt) }}</dd>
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
              {{ formatPromptBlanks(promptOf(question)) }}
            </span>
            <div class="question-row__actions">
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
              <AppButton
                v-else
                type="button"
                variant="secondary"
                class="inline-button"
                data-testid="admin-question-edit"
                @click="startEdit(question)"
              >
                {{ ADMIN_PRACTICE_TEXT.editButton }}
              </AppButton>
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                data-testid="admin-question-delete"
                @click="openDeleteDialog(question)"
              >
                {{ ADMIN_PRACTICE_TEXT.deleteButton }}
              </AppButton>
            </div>
          </li>
        </ol>
      </section>

      <section class="detail-card" aria-labelledby="add-question-title">
        <h2 id="add-question-title" class="section-title" data-testid="question-form-title">
          {{ formTitle }}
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
            v-else-if="questionType === 'MULTIPLE_ANSWER'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.options || formErrors.answer) }"
            data-testid="multiple-answer-fields"
          >
            <span class="app-field__label">
              {{ ADMIN_PRACTICE_TEXT.formOptionsLabel }}
              <span aria-hidden="true">*</span>
            </span>
            <p class="app-field__hint" data-testid="multiple-answer-hint">
              {{ ADMIN_PRACTICE_TEXT.formCorrectOptionsHint }}
            </p>
            <div
              v-for="(_option, index) in options"
              :key="index"
              class="option-row"
              data-testid="multiple-option-row"
            >
              <label class="option-row__choice">
                <input
                  v-model="multipleAnswers"
                  type="checkbox"
                  name="multiple-answers"
                  :value="ADMIN_OPTION_LABELS[index]"
                  :aria-label="`把选项 ${ADMIN_OPTION_LABELS[index]} 设为正确答案`"
                  :data-testid="`multiple-answer-${ADMIN_OPTION_LABELS[index]}`"
                />
                <span>{{ ADMIN_OPTION_LABELS[index] }}</span>
              </label>
              <input
                v-model="options[index]"
                class="app-field__input"
                type="text"
                :name="`multiple-option-${ADMIN_OPTION_LABELS[index]}`"
                placeholder="请输入选项内容"
                :data-testid="`multiple-option-input-${index}`"
              />
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :disabled="options.length <= ADMIN_MULTIPLE_MIN_OPTIONS"
                :data-testid="`remove-multiple-option-${index}`"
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
                data-testid="add-multiple-option"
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
            v-else-if="questionType === 'YES_NO_NOT_GIVEN'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.answer) }"
            data-testid="yes-no-fields"
          >
            <span class="app-field__label">
              {{ ADMIN_PRACTICE_TEXT.formCorrectLabel }}
              <span aria-hidden="true">*</span>
            </span>
            <div class="radio-group">
              <label
                v-for="(value, index) in ADMIN_YES_NO_OPTIONS"
                :key="value"
                class="radio-option"
              >
                <input
                  v-model="yesNoAnswer"
                  type="radio"
                  name="yes-no-answer"
                  :value="value"
                  :data-testid="`yes-no-option-${index}`"
                />
                <span>{{ ADMIN_YES_NO_LABELS[value] }}</span>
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
            v-else-if="questionType === 'MATCHING'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.options || formErrors.answer) }"
            data-testid="matching-fields"
          >
            <span class="app-field__label">
              {{ ADMIN_PRACTICE_TEXT.formMatchingPoolLabel }}
              <span aria-hidden="true">*</span>
            </span>
            <p class="app-field__hint">{{ ADMIN_PRACTICE_TEXT.formMatchingPoolHint }}</p>
            <div
              v-for="(_entry, index) in matchingPool"
              :key="index"
              class="option-row"
              data-testid="matching-pool-row"
            >
              <input
                v-model="matchingPool[index]"
                class="app-field__input"
                type="text"
                :name="`matching-pool-${index}`"
                :placeholder="ADMIN_PRACTICE_TEXT.formMatchingPoolPlaceholder"
                :data-testid="`matching-pool-input-${index}`"
              />
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :disabled="matchingPool.length <= ADMIN_MATCHING_POOL_MIN_COUNT"
                :data-testid="`remove-matching-pool-${index}`"
                @click="removeMatchingPoolEntry(index)"
              >
                {{ ADMIN_PRACTICE_TEXT.formMatchingPoolRemove }}
              </AppButton>
            </div>
            <div class="option-actions">
              <AppButton
                type="button"
                variant="secondary"
                class="inline-button"
                :disabled="matchingPool.length >= ADMIN_MATCHING_POOL_MAX_COUNT"
                data-testid="add-matching-pool"
                @click="addMatchingPoolEntry"
              >
                {{ ADMIN_PRACTICE_TEXT.formMatchingPoolAdd }}
              </AppButton>
              <span class="option-actions__hint">
                {{ matchingPool.length }} / {{ ADMIN_MATCHING_POOL_MAX_COUNT }}
              </span>
            </div>
            <label class="app-field__label" for="matching-answer">
              {{ ADMIN_PRACTICE_TEXT.formMatchingAnswerLabel }}
              <span aria-hidden="true">*</span>
            </label>
            <select
              id="matching-answer"
              v-model="matchingAnswer"
              class="app-field__input"
              name="matchingAnswer"
              data-testid="matching-answer"
            >
              <option value="">{{ ADMIN_PRACTICE_TEXT.formMatchingAnswerPlaceholder }}</option>
              <option v-for="option in matchingPoolOptions" :key="option.key" :value="option.key">
                {{ option.label }}
              </option>
            </select>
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
            v-else-if="questionType === 'COMPLETION'"
            class="form-field"
            :class="{ 'app-field--invalid': Boolean(formErrors.answer) }"
            data-testid="completion-fields"
          >
            <p class="app-field__hint" data-testid="completion-hint">
              {{ ADMIN_PRACTICE_TEXT.formCompletionHint }}
            </p>
            <span class="app-field__label">
              {{ ADMIN_PRACTICE_TEXT.formCompletionAnswerLabel }}
              <span aria-hidden="true">*</span>
            </span>
            <template v-if="completionBlankCount > 0">
              <div
                v-for="index in completionBlankCount"
                :key="index"
                class="option-row"
                data-testid="completion-blank-row"
              >
                <span class="option-row__choice">{{ index }}</span>
                <input
                  v-model="completionAnswers[index - 1]"
                  class="app-field__input"
                  type="text"
                  :name="`completion-answer-${index - 1}`"
                  :placeholder="`第 ${index} 空的答案`"
                  :data-testid="`completion-answer-${index - 1}`"
                />
              </div>
            </template>
            <p v-else class="app-field__hint" data-testid="completion-empty-hint">
              {{ ADMIN_PRACTICE_TEXT.completionPlaceholderRequired }}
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
              {{ isEditing ? ADMIN_PRACTICE_TEXT.saveEdit : ADMIN_PRACTICE_TEXT.formSubmit }}
            </AppButton>
            <AppButton
              v-if="isEditing"
              type="button"
              variant="secondary"
              class="inline-button"
              :disabled="submitting"
              data-testid="question-edit-cancel"
              @click="cancelEdit"
            >
              {{ ADMIN_PRACTICE_TEXT.cancelEdit }}
            </AppButton>
          </div>
        </form>
      </section>

      <div
        v-if="deleteTarget"
        class="dialog-backdrop"
        data-testid="admin-question-delete-dialog"
        @click.self="closeDeleteDialog"
      >
        <div
          class="dialog-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="question-delete-title"
        >
          <div>
            <h2 id="question-delete-title" class="dialog-title">
              {{ ADMIN_PRACTICE_TEXT.deleteDialogTitle }}
            </h2>
            <p class="dialog-description" data-testid="admin-question-delete-message">
              {{ ADMIN_PRACTICE_TEXT.deleteConfirmMessage(deleteTarget.seq) }}
            </p>
          </div>
          <p
            v-if="deleteError"
            class="form-alert"
            role="alert"
            data-testid="admin-question-delete-error"
          >
            {{ deleteError }}
          </p>
          <div class="dialog-actions">
            <AppButton
              type="button"
              variant="secondary"
              data-testid="admin-question-delete-cancel"
              :disabled="deleting"
              @click="closeDeleteDialog"
            >
              {{ ADMIN_PRACTICE_TEXT.deleteCancel }}
            </AppButton>
            <AppButton
              type="button"
              data-testid="admin-question-delete-confirm"
              :loading="deleting"
              @click="confirmDelete"
            >
              {{ ADMIN_PRACTICE_TEXT.deleteConfirmButton }}
            </AppButton>
          </div>
        </div>
      </div>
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

.status-badge--published {
  background: var(--color-success-soft);
  color: var(--color-success);
}

.status-badge--draft {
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

.question-row__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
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
  flex-wrap: wrap;
  gap: 0.75rem;
  justify-content: flex-start;
}

.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 45;
  display: grid;
  padding: 1rem;
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: 0.9rem;
  width: min(100%, 26rem);
  padding: 1.5rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0;
  font-size: 1.1rem;
}

.dialog-description {
  margin: 0.35rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}
</style>
