<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type {
  AdminPracticeLevel,
  CreateAdminPaperPartRequest,
  CreateAdminPaperQuestionRequest,
  PaperQuestionType,
  PaperSkill,
  PaperSpeakingPart,
} from '../api/types'
import {
  PAPER_JUDGEMENT_LABELS,
  PAPER_OPTION_LABELS,
  PAPER_QUESTION_TYPES,
  matchingPoolKey,
  paperQuestionTypeLabel,
  paperSkillLabel,
} from '../constants/papers'
import { ADMIN_LEVELS, ADMIN_LEVEL_LABELS } from '../constants/practiceAdmin'
import {
  ADMIN_PAPER_SKILLS,
  ADMIN_PAPER_TEXT,
  ADMIN_PART_AUDIO_URL_MAX_LENGTH,
  ADMIN_PART_DURATION_MAX_SECONDS,
  ADMIN_PART_INSTRUCTIONS_MAX_LENGTH,
  ADMIN_PART_LABEL_MAX_LENGTH,
  ADMIN_PART_TITLE_MAX_LENGTH,
  ADMIN_QUESTION_EXPLANATION_MAX_LENGTH,
  ADMIN_QUESTION_PROMPT_MAX_LENGTH,
} from '../constants/papersAdmin'
import { describeQuestionRequest, validateAdminPaperQuestionBatch } from '../utils/adminPaperBatch'
import AppButton from './AppButton.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    nextPartOrder?: number
    loading?: boolean
    error?: string
    fieldErrors?: Record<string, string>
  }>(),
  {
    nextPartOrder: 1,
    loading: false,
    error: '',
    fieldErrors: () => ({}),
  },
)

const emit = defineEmits<{
  close: []
  submit: [payload: CreateAdminPaperPartRequest]
}>()

const skillId = useId()
const orderId = useId()
const labelId = useId()
const titleId = useId()
const levelId = useId()
const instructionsId = useId()
const passageId = useId()
const audioId = useId()
const durationId = useId()
const questionNumberId = useId()
const questionTypeId = useId()
const questionPromptId = useId()
const questionExplanationId = useId()

const mode = ref<'single' | 'batch'>('single')
const skill = ref<PaperSkill | ''>('')
const partOrder = ref('1')
const partLabel = ref('')
const title = ref('')
const level = ref<AdminPracticeLevel | ''>('B1')
const instructions = ref('')
const passageText = ref('')
const audioUrl = ref('')
const durationSeconds = ref('')
const localErrors = reactive<Record<string, string>>({})

const pendingQuestions = ref<CreateAdminPaperQuestionRequest[]>([])
const batchText = ref('')
const singleError = ref('')
const singleNotice = ref('')

const questionNumber = ref('1')
const questionType = ref<PaperQuestionType>('SINGLE_CHOICE')
const prompt = ref('')
const options = ref<string[]>(['', ''])
const correctOption = ref('')
const multiCorrect = ref<string[]>([])
const judgementAnswer = ref('')
const matchingPoolText = ref('')
const matchingAnswer = ref('')
const blankCount = ref('1')
const completionAnswers = ref<string[]>([''])
const shortAnswer = ref('')
const essayMinWords = ref('')
const speakingPart = ref<PaperSpeakingPart | ''>('')
const bulletPoints = ref<string[]>([])
const groupKey = ref('')
const groupTitle = ref('')
const groupInstructions = ref('')
const sharedText = ref('')
const imageUrl = ref('')
const explanation = ref('')

const batchValidation = computed(() => validateAdminPaperQuestionBatch(batchText.value))
const invalidRows = computed(() =>
  batchValidation.value.rows.filter((row) => row.errors.length > 0),
)
const optionCount = computed(() => options.value.length)
const canAddOption = computed(
  () =>
    optionCount.value < PAPER_OPTION_LABELS.length &&
    (questionType.value === 'SINGLE_CHOICE' || questionType.value === 'MULTIPLE_ANSWER'),
)

const matchingPoolLines = computed(() =>
  matchingPoolText.value
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line !== ''),
)

const matchingKeys = computed(() =>
  matchingPoolLines.value.map((entry) => matchingPoolKey(entry)).filter((key) => key !== ''),
)

const completionHint = '题干中请用 {{1}}、{{2}} 标注空位，数量与空数一致。'

const blankCountNumber = computed(() => {
  const parsed = Number(blankCount.value)
  return Number.isInteger(parsed) && parsed >= 1 && parsed <= 20 ? parsed : 1
})

const blankIndexes = computed(() =>
  Array.from({ length: blankCountNumber.value }, (_, index) => index),
)

const judgementOptions = computed(() =>
  questionType.value === 'TRUE_FALSE_NOT_GIVEN'
    ? ['TRUE', 'FALSE', 'NOT GIVEN']
    : ['YES', 'NO', 'NOT GIVEN'],
)

watch(
  () => props.open,
  (open) => {
    if (!open) return
    mode.value = 'single'
    skill.value = ''
    partOrder.value = String(props.nextPartOrder ?? 1)
    partLabel.value = ''
    title.value = ''
    level.value = 'B1'
    instructions.value = ''
    passageText.value = ''
    audioUrl.value = ''
    durationSeconds.value = ''
    pendingQuestions.value = []
    batchText.value = ''
    singleError.value = ''
    singleNotice.value = ''
    resetQuestionForm()
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
)

function fieldError(field: string): string {
  return localErrors[field] ?? props.fieldErrors[field] ?? ''
}

function clearLocalError(field: string): void {
  delete localErrors[field]
}

function optionLabel(index: number): string {
  return PAPER_OPTION_LABELS[index] ?? String.fromCharCode(65 + index)
}

function resetQuestionForm(): void {
  const nextNumber =
    pendingQuestions.value.length > 0
      ? Math.max(...pendingQuestions.value.map((item) => item.number)) + 1
      : 1
  questionNumber.value = String(nextNumber)
  questionType.value = 'SINGLE_CHOICE'
  prompt.value = ''
  options.value = ['', '']
  correctOption.value = ''
  multiCorrect.value = []
  judgementAnswer.value = ''
  matchingPoolText.value = ''
  matchingAnswer.value = ''
  blankCount.value = '1'
  completionAnswers.value = ['']
  shortAnswer.value = ''
  essayMinWords.value = ''
  speakingPart.value = ''
  bulletPoints.value = []
  groupKey.value = ''
  groupTitle.value = ''
  groupInstructions.value = ''
  sharedText.value = ''
  imageUrl.value = ''
  explanation.value = ''
  singleError.value = ''
}

function onQuestionTypeChange(): void {
  correctOption.value = ''
  multiCorrect.value = []
  judgementAnswer.value = ''
  matchingAnswer.value = ''
  singleError.value = ''
  if (questionType.value === 'SINGLE_CHOICE') {
    if (options.value.length < 2) options.value = ['', '']
  } else if (questionType.value === 'MULTIPLE_ANSWER') {
    if (options.value.length < 3) {
      const missing = Array.from({ length: 3 - options.value.length }, () => '')
      options.value = [...options.value, ...missing]
    }
  }
}

function addOption(): void {
  if (!canAddOption.value) return
  options.value = [...options.value, '']
}

function removeOption(index: number): void {
  if (questionType.value !== 'SINGLE_CHOICE' && questionType.value !== 'MULTIPLE_ANSWER') return
  if (options.value.length <= 2) return
  options.value = options.value.filter((_, current) => current !== index)
  correctOption.value = ''
  multiCorrect.value = []
}

function toggleMultiCorrect(index: number): void {
  const label = optionLabel(index)
  if (multiCorrect.value.includes(label)) {
    multiCorrect.value = multiCorrect.value.filter((item) => item !== label)
  } else if (multiCorrect.value.length < 4) {
    multiCorrect.value = [...multiCorrect.value, label]
  }
}

function isMultiCorrectChecked(index: number): boolean {
  return multiCorrect.value.includes(optionLabel(index))
}

function isMultiCorrectDisabled(index: number): boolean {
  return !isMultiCorrectChecked(index) && multiCorrect.value.length >= 4
}

function addBulletPoint(): void {
  if (bulletPoints.value.length >= 5) return
  bulletPoints.value = [...bulletPoints.value, '']
}

function removeBulletPoint(index: number): void {
  bulletPoints.value = bulletPoints.value.filter((_, current) => current !== index)
}

function setCompletionAnswer(index: number, event: Event): void {
  const value = (event.target as HTMLInputElement).value
  const next = [...completionAnswers.value]
  next[index] = value
  completionAnswers.value = next
}

function judgementText(value: string): string {
  return PAPER_JUDGEMENT_LABELS[value] ?? value
}

function buildSingleQuestion(): CreateAdminPaperQuestionRequest | null {
  singleError.value = ''
  singleNotice.value = ''
  const number = Number(questionNumber.value)
  if (!Number.isInteger(number) || number < 1 || number > 40) {
    singleError.value = ADMIN_PAPER_TEXT.questionNumberInvalid
    return null
  }
  if (pendingQuestions.value.some((item) => item.number === number)) {
    singleError.value = ADMIN_PAPER_TEXT.questionNumberDuplicate
    return null
  }
  if (pendingQuestions.value.length >= 200) {
    singleError.value = '一次最多添加 200 道题目'
    return null
  }

  const trimmedPrompt = prompt.value.trim()
  if (!trimmedPrompt) {
    singleError.value = ADMIN_PAPER_TEXT.questionPromptRequired
    return null
  }
  if (trimmedPrompt.length > ADMIN_QUESTION_PROMPT_MAX_LENGTH) {
    singleError.value = '题干不能超过 2000 个字'
    return null
  }
  const trimmedImageUrl = imageUrl.value.trim()
  if (trimmedImageUrl.length > 512) {
    singleError.value = ADMIN_PAPER_TEXT.questionImageUrlTooLong
    return null
  }
  const trimmedExplanation = explanation.value.trim()
  if (trimmedExplanation.length > ADMIN_QUESTION_EXPLANATION_MAX_LENGTH) {
    singleError.value = ADMIN_PAPER_TEXT.questionExplanationTooLong
    return null
  }

  const content: Record<string, unknown> = { prompt: trimmedPrompt }
  const answer: Record<string, unknown> = {}

  if (questionType.value === 'SINGLE_CHOICE' || questionType.value === 'MULTIPLE_ANSWER') {
    content.options = options.value.map((option) => option.trim())
  }
  if (questionType.value === 'SINGLE_CHOICE') {
    answer.value = correctOption.value
  } else if (questionType.value === 'MULTIPLE_ANSWER') {
    answer.values = [...multiCorrect.value]
  } else if (
    questionType.value === 'TRUE_FALSE_NOT_GIVEN' ||
    questionType.value === 'YES_NO_NOT_GIVEN'
  ) {
    answer.value = judgementAnswer.value
  } else if (questionType.value === 'MATCHING') {
    content.pool = matchingPoolLines.value
    answer.value = matchingAnswer.value
  } else if (questionType.value === 'COMPLETION') {
    content.blankCount = blankCount.value.trim() === '' ? 1 : Number(blankCount.value)
    answer.values = blankIndexes.value.map((index) => (completionAnswers.value[index] ?? '').trim())
  } else if (questionType.value === 'SHORT_ANSWER') {
    answer.value = shortAnswer.value.trim()
  } else if (questionType.value === 'ESSAY') {
    if (essayMinWords.value.trim() !== '') content.minWords = Number(essayMinWords.value)
  } else if (questionType.value === 'SPEAKING_PROMPT') {
    if (speakingPart.value) content.part = speakingPart.value
    const points = bulletPoints.value.map((point) => point.trim()).filter((point) => point !== '')
    if (points.length > 0) content.bulletPoints = points
  }

  if (groupKey.value.trim()) content.groupKey = groupKey.value.trim()
  if (groupTitle.value.trim()) content.groupTitle = groupTitle.value.trim()
  if (groupInstructions.value.trim()) content.groupInstructions = groupInstructions.value.trim()
  if (sharedText.value.trim()) content.sharedText = sharedText.value
  if (trimmedImageUrl) content.imageUrl = trimmedImageUrl

  const rawQuestion: Record<string, unknown> = {
    number,
    type: questionType.value,
    content: JSON.stringify(content),
    answer: JSON.stringify(answer),
  }
  if (trimmedExplanation) rawQuestion.explanation = JSON.stringify({ text: trimmedExplanation })

  const validation = validateAdminPaperQuestionBatch(JSON.stringify([rawQuestion]))
  if (!validation.ok || validation.requests.length !== 1) {
    const messages = [...validation.generalErrors, ...validation.rows.flatMap((row) => row.errors)]
    singleError.value = messages.join('；') || '题目校验未通过'
    return null
  }
  return validation.requests[0]
}

function addQuestionToList(): void {
  const request = buildSingleQuestion()
  if (!request) return
  pendingQuestions.value = [...pendingQuestions.value, request]
  singleNotice.value = ADMIN_PAPER_TEXT.questionAdded
  clearLocalError('questions')
  resetQuestionForm()
}

function removePendingQuestion(index: number): void {
  pendingQuestions.value = pendingQuestions.value.filter((_, current) => current !== index)
}

function validatePart(): boolean {
  for (const key of Object.keys(localErrors)) delete localErrors[key]
  if (!skill.value) localErrors.skill = ADMIN_PAPER_TEXT.partSkillPlaceholder
  const order = Number(partOrder.value)
  if (!partOrder.value.trim() || !Number.isInteger(order) || order < 1) {
    localErrors.partOrder = ADMIN_PAPER_TEXT.partOrderInvalid
  }
  if (partLabel.value.trim().length > ADMIN_PART_LABEL_MAX_LENGTH) {
    localErrors.partLabel = ADMIN_PAPER_TEXT.partLabelTooLong
  }
  const trimmedTitle = title.value.trim()
  if (!trimmedTitle) localErrors.title = ADMIN_PAPER_TEXT.partTitleRequired
  else if (trimmedTitle.length > ADMIN_PART_TITLE_MAX_LENGTH) {
    localErrors.title = ADMIN_PAPER_TEXT.partTitleTooLong
  }
  if (!level.value) localErrors.level = '请选择等级'
  if (instructions.value.trim().length > ADMIN_PART_INSTRUCTIONS_MAX_LENGTH) {
    localErrors.instructions = ADMIN_PAPER_TEXT.partInstructionsTooLong
  }
  if (audioUrl.value.trim().length > ADMIN_PART_AUDIO_URL_MAX_LENGTH) {
    localErrors.audioUrl = ADMIN_PAPER_TEXT.partAudioTooLong
  }
  if (durationSeconds.value.trim() !== '') {
    const duration = Number(durationSeconds.value)
    if (!Number.isInteger(duration) || duration < 0 || duration > ADMIN_PART_DURATION_MAX_SECONDS) {
      localErrors.durationSeconds = ADMIN_PAPER_TEXT.partDurationInvalid
    }
  }
  const questions = mode.value === 'batch' ? batchValidation.value.requests : pendingQuestions.value
  if (questions.length === 0) {
    localErrors.questions = ADMIN_PAPER_TEXT.atLeastOneQuestion
  }
  return Object.keys(localErrors).length === 0
}

function submitPart(): void {
  if (props.loading) return
  if (!validatePart()) return
  if (!skill.value || !level.value) return
  const questions = mode.value === 'batch' ? batchValidation.value.requests : pendingQuestions.value
  if (questions.length === 0) return
  const payload: CreateAdminPaperPartRequest = {
    skill: skill.value,
    partOrder: Number(partOrder.value),
    title: title.value.trim(),
    level: level.value,
    questions: questions.map((question) => ({ ...question })),
  }
  const trimmedLabel = partLabel.value.trim()
  if (trimmedLabel) payload.partLabel = trimmedLabel
  const trimmedInstructions = instructions.value.trim()
  if (trimmedInstructions) payload.instructions = trimmedInstructions
  const trimmedPassage = passageText.value.trim()
  if (trimmedPassage) payload.passageText = passageText.value
  const trimmedAudio = audioUrl.value.trim()
  if (trimmedAudio) payload.audioUrl = trimmedAudio
  if (durationSeconds.value.trim() !== '') payload.durationSeconds = Number(durationSeconds.value)
  emit('submit', payload)
}

function closeDialog(): void {
  if (props.loading) return
  emit('close')
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="add-part-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="add-part-title">
      <h2 id="add-part-title" class="dialog-title">{{ ADMIN_PAPER_TEXT.batchPartDialogTitle }}</h2>
      <p class="dialog-description">{{ ADMIN_PAPER_TEXT.batchPartDialogDescription }}</p>

      <div class="form-grid">
        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('skill')) }">
          <label class="app-field__label" :for="skillId">
            {{ ADMIN_PAPER_TEXT.partSkill }}
            <span aria-hidden="true">*</span>
          </label>
          <select
            :id="skillId"
            v-model="skill"
            class="app-field__input"
            name="skill"
            data-testid="part-skill-select"
            @change="clearLocalError('skill')"
          >
            <option value="">{{ ADMIN_PAPER_TEXT.partSkillPlaceholder }}</option>
            <option v-for="item in ADMIN_PAPER_SKILLS" :key="item" :value="item">
              {{ paperSkillLabel(item) }}
            </option>
          </select>
          <p v-if="fieldError('skill')" class="app-field__error" role="alert">
            {{ fieldError('skill') }}
          </p>
        </div>

        <div
          class="dialog-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('partOrder')) }"
        >
          <label class="app-field__label" :for="orderId">
            {{ ADMIN_PAPER_TEXT.partOrder }}
            <span aria-hidden="true">*</span>
          </label>
          <input
            :id="orderId"
            v-model="partOrder"
            class="app-field__input"
            type="number"
            min="1"
            name="partOrder"
            data-testid="part-order"
            @input="clearLocalError('partOrder')"
          />
          <p v-if="fieldError('partOrder')" class="app-field__error" role="alert">
            {{ fieldError('partOrder') }}
          </p>
        </div>

        <div
          class="dialog-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('partLabel')) }"
        >
          <label class="app-field__label" :for="labelId">
            {{ ADMIN_PAPER_TEXT.partLabel }}
          </label>
          <input
            :id="labelId"
            v-model="partLabel"
            class="app-field__input"
            type="text"
            name="partLabel"
            :maxlength="ADMIN_PART_LABEL_MAX_LENGTH"
            :placeholder="ADMIN_PAPER_TEXT.partLabelPlaceholder"
            data-testid="part-label"
            @input="clearLocalError('partLabel')"
          />
          <p v-if="fieldError('partLabel')" class="app-field__error" role="alert">
            {{ fieldError('partLabel') }}
          </p>
        </div>

        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('level')) }">
          <label class="app-field__label" :for="levelId">
            {{ ADMIN_PAPER_TEXT.partLevel }}
            <span aria-hidden="true">*</span>
          </label>
          <select
            :id="levelId"
            v-model="level"
            class="app-field__input"
            name="level"
            data-testid="part-level"
            @change="clearLocalError('level')"
          >
            <option v-for="item in ADMIN_LEVELS" :key="item" :value="item">
              {{ ADMIN_LEVEL_LABELS[item] }}
            </option>
          </select>
          <p v-if="fieldError('level')" class="app-field__error" role="alert">
            {{ fieldError('level') }}
          </p>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('title')) }">
        <label class="app-field__label" :for="titleId">
          {{ ADMIN_PAPER_TEXT.partTitle }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="titleId"
          v-model="title"
          class="app-field__input"
          type="text"
          name="title"
          :maxlength="ADMIN_PART_TITLE_MAX_LENGTH"
          :placeholder="ADMIN_PAPER_TEXT.partTitlePlaceholder"
          data-testid="part-title-input"
          @input="clearLocalError('title')"
        />
        <p v-if="fieldError('title')" class="app-field__error" role="alert">
          {{ fieldError('title') }}
        </p>
      </div>

      <div
        class="dialog-field"
        :class="{ 'app-field--invalid': Boolean(fieldError('instructions')) }"
      >
        <label class="app-field__label" :for="instructionsId">
          {{ ADMIN_PAPER_TEXT.partInstructions }}
        </label>
        <textarea
          :id="instructionsId"
          v-model="instructions"
          class="app-field__input dialog-textarea"
          name="instructions"
          rows="2"
          :maxlength="ADMIN_PART_INSTRUCTIONS_MAX_LENGTH"
          :placeholder="ADMIN_PAPER_TEXT.partInstructionsPlaceholder"
          data-testid="part-instructions"
          @input="clearLocalError('instructions')"
        />
        <p v-if="fieldError('instructions')" class="app-field__error" role="alert">
          {{ fieldError('instructions') }}
        </p>
      </div>

      <div
        class="dialog-field"
        :class="{ 'app-field--invalid': Boolean(fieldError('passageText')) }"
      >
        <label class="app-field__label" :for="passageId">
          {{ ADMIN_PAPER_TEXT.partPassageText }}
        </label>
        <textarea
          :id="passageId"
          v-model="passageText"
          class="app-field__input dialog-textarea dialog-textarea--large"
          name="passageText"
          rows="4"
          :placeholder="ADMIN_PAPER_TEXT.partPassageTextPlaceholder"
          data-testid="part-passage-text"
          @input="clearLocalError('passageText')"
        />
        <p v-if="fieldError('passageText')" class="app-field__error" role="alert">
          {{ fieldError('passageText') }}
        </p>
      </div>

      <div class="form-grid">
        <div
          class="dialog-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('audioUrl')) }"
        >
          <label class="app-field__label" :for="audioId">
            {{ ADMIN_PAPER_TEXT.partAudioUrl }}
          </label>
          <input
            :id="audioId"
            v-model="audioUrl"
            class="app-field__input"
            type="text"
            name="audioUrl"
            :maxlength="ADMIN_PART_AUDIO_URL_MAX_LENGTH"
            :placeholder="ADMIN_PAPER_TEXT.partAudioUrlPlaceholder"
            data-testid="part-audio-url"
            @input="clearLocalError('audioUrl')"
          />
          <p v-if="fieldError('audioUrl')" class="app-field__error" role="alert">
            {{ fieldError('audioUrl') }}
          </p>
        </div>

        <div
          class="dialog-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('durationSeconds')) }"
        >
          <label class="app-field__label" :for="durationId">
            {{ ADMIN_PAPER_TEXT.partDuration }}
          </label>
          <input
            :id="durationId"
            v-model="durationSeconds"
            class="app-field__input"
            type="number"
            min="0"
            :max="ADMIN_PART_DURATION_MAX_SECONDS"
            name="durationSeconds"
            :placeholder="ADMIN_PAPER_TEXT.partDurationPlaceholder"
            data-testid="part-duration"
            @input="clearLocalError('durationSeconds')"
          />
          <p v-if="fieldError('durationSeconds')" class="app-field__error" role="alert">
            {{ fieldError('durationSeconds') }}
          </p>
        </div>
      </div>

      <section class="question-section" aria-labelledby="part-questions-title">
        <h3 id="part-questions-title" class="section-title">
          {{ ADMIN_PAPER_TEXT.questionEntryMode }}
        </h3>
        <div class="mode-tabs" role="tablist">
          <button
            type="button"
            role="tab"
            class="mode-tab"
            :class="{ 'mode-tab--active': mode === 'single' }"
            :aria-selected="mode === 'single'"
            data-testid="part-mode-single"
            @click="mode = 'single'"
          >
            {{ ADMIN_PAPER_TEXT.modeSingle }}
          </button>
          <button
            type="button"
            role="tab"
            class="mode-tab"
            :class="{ 'mode-tab--active': mode === 'batch' }"
            :aria-selected="mode === 'batch'"
            data-testid="part-mode-batch"
            @click="mode = 'batch'"
          >
            {{ ADMIN_PAPER_TEXT.modeBatch }}
          </button>
        </div>

        <template v-if="mode === 'single'">
          <div class="form-grid">
            <div class="dialog-field">
              <label class="app-field__label" :for="questionNumberId">
                {{ ADMIN_PAPER_TEXT.questionNumber }}
              </label>
              <input
                :id="questionNumberId"
                v-model="questionNumber"
                class="app-field__input"
                type="number"
                min="1"
                max="40"
                name="number"
                data-testid="question-number"
                @input="singleError = ''"
              />
            </div>

            <div class="dialog-field">
              <label class="app-field__label" :for="questionTypeId">
                {{ ADMIN_PAPER_TEXT.questionType }}
              </label>
              <select
                :id="questionTypeId"
                v-model="questionType"
                class="app-field__input"
                name="type"
                data-testid="question-type"
                @change="onQuestionTypeChange"
              >
                <option v-for="item in PAPER_QUESTION_TYPES" :key="item" :value="item">
                  {{ paperQuestionTypeLabel(item) }}
                </option>
              </select>
            </div>
          </div>

          <div class="dialog-field">
            <label class="app-field__label" :for="questionPromptId">
              {{ ADMIN_PAPER_TEXT.questionPrompt }}
              <span aria-hidden="true">*</span>
            </label>
            <textarea
              :id="questionPromptId"
              v-model="prompt"
              class="app-field__input dialog-textarea"
              name="prompt"
              rows="2"
              :maxlength="ADMIN_QUESTION_PROMPT_MAX_LENGTH"
              :placeholder="ADMIN_PAPER_TEXT.questionPromptPlaceholder"
              data-testid="question-prompt"
              @input="singleError = ''"
            />
          </div>

          <div
            v-if="questionType === 'SINGLE_CHOICE' || questionType === 'MULTIPLE_ANSWER'"
            class="dialog-field"
            data-testid="question-options"
          >
            <span class="app-field__label">{{ ADMIN_PAPER_TEXT.questionOptions }}</span>
            <div v-for="(_option, index) in options" :key="index" class="option-row">
              <span class="option-row__badge">{{ optionLabel(index) }}</span>
              <label v-if="questionType === 'SINGLE_CHOICE'" class="option-row__choice">
                <input
                  v-model="correctOption"
                  type="radio"
                  name="correct-option"
                  :value="optionLabel(index)"
                  :aria-label="`把选项 ${optionLabel(index)} 设为正确答案`"
                  :data-testid="`correct-option-${optionLabel(index)}`"
                  @change="singleError = ''"
                />
                <span>{{ ADMIN_PAPER_TEXT.questionCorrectOption }}</span>
              </label>
              <label v-else class="option-row__choice">
                <input
                  type="checkbox"
                  :checked="isMultiCorrectChecked(index)"
                  :disabled="isMultiCorrectDisabled(index)"
                  :aria-label="`把选项 ${optionLabel(index)} 设为正确答案`"
                  :data-testid="`multi-correct-${optionLabel(index)}`"
                  @change="toggleMultiCorrect(index)"
                />
                <span>正确</span>
              </label>
              <input
                v-model="options[index]"
                class="app-field__input"
                type="text"
                :name="`option-${optionLabel(index)}`"
                placeholder="选项内容"
                :data-testid="`option-input-${index}`"
                @input="singleError = ''"
              />
              <button
                type="button"
                class="mini-button"
                :disabled="options.length <= 2"
                :data-testid="`remove-option-${index}`"
                @click="removeOption(index)"
              >
                {{ ADMIN_PAPER_TEXT.questionRemoveOption }}
              </button>
            </div>
            <div class="option-actions">
              <button
                type="button"
                class="mini-button"
                :disabled="!canAddOption"
                data-testid="add-option-button"
                @click="addOption"
              >
                {{ ADMIN_PAPER_TEXT.questionAddOption }}
              </button>
              <span class="option-actions__hint">{{ options.length }} / 6</span>
            </div>
          </div>

          <div
            v-else-if="
              questionType === 'TRUE_FALSE_NOT_GIVEN' || questionType === 'YES_NO_NOT_GIVEN'
            "
            class="dialog-field"
            data-testid="judgement-fields"
          >
            <span class="app-field__label">{{ ADMIN_PAPER_TEXT.questionTrueFalse }}</span>
            <div class="radio-group">
              <label v-for="value in judgementOptions" :key="value" class="radio-option">
                <input
                  v-model="judgementAnswer"
                  type="radio"
                  name="judgement-answer"
                  :value="value"
                  :data-testid="`judgement-option-${value}`"
                  @change="singleError = ''"
                />
                <span>{{ value }}（{{ judgementText(value) }}）</span>
              </label>
            </div>
          </div>

          <div
            v-else-if="questionType === 'MATCHING'"
            class="dialog-field"
            data-testid="matching-fields"
          >
            <label class="app-field__label" for="matching-pool">
              {{ ADMIN_PAPER_TEXT.questionMatchingPool }}
            </label>
            <textarea
              id="matching-pool"
              v-model="matchingPoolText"
              class="app-field__input dialog-textarea"
              rows="3"
              placeholder="A. Libraries are quiet&#10;B. Museums are free"
              data-testid="matching-pool"
              @input="singleError = ''"
            />
            <label class="app-field__label" for="matching-answer">
              {{ ADMIN_PAPER_TEXT.questionMatchingAnswer }}
            </label>
            <select
              id="matching-answer"
              v-model="matchingAnswer"
              class="app-field__input"
              data-testid="matching-answer"
              @change="singleError = ''"
            >
              <option value="">请选择正确匹配项</option>
              <option v-for="key in matchingKeys" :key="key" :value="key">{{ key }}</option>
            </select>
          </div>

          <div
            v-else-if="questionType === 'COMPLETION'"
            class="dialog-field"
            data-testid="completion-fields"
          >
            <p class="app-field__hint">{{ completionHint }}</p>
            <label class="app-field__label" for="blank-count">空数</label>
            <input
              id="blank-count"
              v-model="blankCount"
              class="app-field__input"
              type="number"
              min="1"
              max="20"
              data-testid="blank-count"
              @input="singleError = ''"
            />
            <span class="app-field__label">{{ ADMIN_PAPER_TEXT.questionCompletionAnswers }}</span>
            <div v-for="index in blankIndexes" :key="index" class="option-row">
              <span class="option-row__badge">{{ index + 1 }}</span>
              <input
                class="app-field__input"
                type="text"
                :value="completionAnswers[index] ?? ''"
                :data-testid="`completion-answer-${index}`"
                @input="setCompletionAnswer(index, $event)"
              />
            </div>
          </div>

          <div v-else-if="questionType === 'SHORT_ANSWER'" class="dialog-field">
            <label class="app-field__label" for="short-answer">
              {{ ADMIN_PAPER_TEXT.questionShortAnswer }}
            </label>
            <input
              id="short-answer"
              v-model="shortAnswer"
              class="app-field__input"
              type="text"
              data-testid="short-answer"
              @input="singleError = ''"
            />
          </div>

          <div v-else-if="questionType === 'ESSAY'" class="dialog-field">
            <label class="app-field__label" for="essay-min-words">
              {{ ADMIN_PAPER_TEXT.questionEssayMinWords }}
            </label>
            <input
              id="essay-min-words"
              v-model="essayMinWords"
              class="app-field__input"
              type="number"
              min="50"
              max="1000"
              data-testid="essay-min-words"
            />
          </div>

          <div v-else-if="questionType === 'SPEAKING_PROMPT'" class="dialog-field">
            <label class="app-field__label" for="speaking-part">
              {{ ADMIN_PAPER_TEXT.questionSpeakingPart }}
            </label>
            <select
              id="speaking-part"
              v-model="speakingPart"
              class="app-field__input"
              data-testid="speaking-part"
            >
              <option value="">{{ ADMIN_PAPER_TEXT.questionSpeakingPartNone }}</option>
              <option value="PART1">Part 1</option>
              <option value="PART2">Part 2</option>
              <option value="PART3">Part 3</option>
            </select>
            <span class="app-field__label">{{ ADMIN_PAPER_TEXT.questionBulletPoints }}</span>
            <div v-for="(_point, index) in bulletPoints" :key="index" class="option-row">
              <input
                v-model="bulletPoints[index]"
                class="app-field__input"
                type="text"
                :data-testid="`bullet-point-input-${index}`"
              />
              <button type="button" class="mini-button" @click="removeBulletPoint(index)">
                {{ ADMIN_PAPER_TEXT.questionRemove }}
              </button>
            </div>
            <button
              type="button"
              class="mini-button"
              :disabled="bulletPoints.length >= 5"
              data-testid="add-bullet-button"
              @click="addBulletPoint"
            >
              {{ ADMIN_PAPER_TEXT.questionBulletAdd }}
            </button>
          </div>

          <details class="advanced-panel">
            <summary>题组字段与配图（可选）</summary>
            <div class="advanced-grid">
              <input
                v-model="groupKey"
                class="app-field__input"
                type="text"
                placeholder="题组 key，同组题目共用"
                data-testid="group-key"
              />
              <input
                v-model="groupTitle"
                class="app-field__input"
                type="text"
                placeholder="题组标题"
                data-testid="group-title"
              />
              <textarea
                v-model="groupInstructions"
                class="app-field__input dialog-textarea"
                rows="2"
                placeholder="题组说明"
                data-testid="group-instructions"
              />
              <textarea
                v-model="sharedText"
                class="app-field__input dialog-textarea"
                rows="2"
                placeholder="题组共用文本"
                data-testid="shared-text"
              />
              <input
                v-model="imageUrl"
                class="app-field__input"
                type="text"
                placeholder="配图地址（可选）"
                data-testid="image-url"
              />
            </div>
          </details>

          <div class="dialog-field">
            <label class="app-field__label" :for="questionExplanationId">
              {{ ADMIN_PAPER_TEXT.questionExplanation }}
            </label>
            <textarea
              :id="questionExplanationId"
              v-model="explanation"
              class="app-field__input dialog-textarea"
              rows="2"
              data-testid="question-explanation"
            />
          </div>

          <p v-if="singleError" class="form-alert" role="alert" data-testid="single-question-error">
            {{ singleError }}
          </p>
          <p
            v-if="singleNotice"
            class="single-notice"
            role="status"
            data-testid="single-question-notice"
          >
            {{ singleNotice }}
          </p>

          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="add-question-to-list"
            @click="addQuestionToList"
          >
            {{ ADMIN_PAPER_TEXT.questionAddToList }}
          </AppButton>

          <div class="pending-block">
            <h4 class="section-subtitle">{{ ADMIN_PAPER_TEXT.questionListTitle }}</h4>
            <p v-if="pendingQuestions.length === 0" class="app-field__hint">
              {{ ADMIN_PAPER_TEXT.questionListEmpty }}
            </p>
            <ol v-else class="pending-list" data-testid="pending-question-list">
              <li
                v-for="(item, index) in pendingQuestions"
                :key="`${item.number}-${index}`"
                class="pending-item"
                data-testid="pending-question-item"
              >
                <span class="option-row__badge">{{ item.number }}</span>
                <span class="pending-item__type">{{ paperQuestionTypeLabel(item.type) }}</span>
                <span class="pending-item__prompt">{{ describeQuestionRequest(item) }}</span>
                <button
                  type="button"
                  class="mini-button"
                  :data-testid="`remove-pending-${index}`"
                  @click="removePendingQuestion(index)"
                >
                  {{ ADMIN_PAPER_TEXT.questionRemove }}
                </button>
              </li>
            </ol>
          </div>
        </template>

        <template v-else>
          <div class="dialog-field">
            <label class="app-field__label" for="batch-json">questions JSON 数组</label>
            <textarea
              id="batch-json"
              v-model="batchText"
              class="app-field__input dialog-textarea dialog-textarea--code"
              rows="8"
              :placeholder="ADMIN_PAPER_TEXT.batchPlaceholder"
              data-testid="batch-json-input"
            />
            <p class="app-field__hint">
              粘贴完整 questions 数组；前端会校验题号连续、题型白名单与 COMPLETION 占位。
            </p>
          </div>

          <div
            v-if="batchText.trim() !== ''"
            class="batch-validation"
            data-testid="batch-validation-panel"
          >
            <p
              v-if="batchValidation.ok"
              class="batch-validation__ok"
              role="status"
              data-testid="batch-validation-ok"
            >
              {{ ADMIN_PAPER_TEXT.batchValidateOk }}：共 {{ batchValidation.requests.length }} 题
            </p>
            <template v-else>
              <p class="batch-validation__failed" role="alert">
                {{ ADMIN_PAPER_TEXT.batchValidateFailed }}
              </p>
              <ul class="batch-validation__list" data-testid="batch-validation-errors">
                <li
                  v-for="(message, index) in batchValidation.generalErrors"
                  :key="`general-${index}`"
                  data-testid="batch-validation-general-error"
                >
                  {{ ADMIN_PAPER_TEXT.batchGeneralPrefix }}{{ message }}
                </li>
                <li
                  v-for="row in invalidRows"
                  :key="`row-${row.index}`"
                  data-testid="batch-validation-row-error"
                >
                  {{ ADMIN_PAPER_TEXT.batchRowPrefix(row.index + 1) }}（{{
                    ADMIN_PAPER_TEXT.batchNumberLabel(row.number)
                  }}）：{{ row.errors.join('；') }}
                </li>
              </ul>
            </template>
          </div>
        </template>

        <p
          v-if="fieldError('questions')"
          class="app-field__error"
          role="alert"
          data-testid="part-questions-error"
        >
          {{ fieldError('questions') }}
        </p>
      </section>

      <p v-if="error" class="form-alert" role="alert" data-testid="add-part-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="cancel-part-button"
          :disabled="loading"
          @click="closeDialog"
        >
          {{ ADMIN_PAPER_TEXT.formCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="submit-part-button"
          :loading="loading"
          :disabled="loading || (mode === 'batch' && !batchValidation.ok)"
          @click="submitPart"
        >
          {{ ADMIN_PAPER_TEXT.submitPart }}
        </AppButton>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  padding: 1rem;
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: 0.85rem;
  width: min(100%, 44rem);
  max-height: 92vh;
  padding: 1.5rem;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0;
  font-size: 1.15rem;
}

.dialog-description {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.dialog-field {
  display: grid;
  gap: 0.4rem;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}

.dialog-textarea {
  min-height: 4rem;
  resize: vertical;
}

.dialog-textarea--large {
  min-height: 6rem;
}

.dialog-textarea--code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.82rem;
}

.question-section {
  display: grid;
  gap: 0.75rem;
  padding: 0.9rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.section-title,
.section-subtitle {
  margin: 0;
  font-size: 0.98rem;
}

.mode-tabs {
  display: flex;
  gap: 0.5rem;
}

.mode-tab {
  padding: 0.4rem 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.mode-tab--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.option-row {
  display: grid;
  grid-template-columns: auto auto minmax(0, 1fr) auto;
  gap: 0.5rem;
  align-items: center;
}

.option-row__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.55rem;
  height: 1.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
}

.option-row__choice {
  display: inline-flex;
  gap: 0.25rem;
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  white-space: nowrap;
}

.option-actions {
  display: flex;
  gap: 0.6rem;
  align-items: center;
}

.option-actions__hint {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.mini-button {
  padding: 0.3rem 0.65rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.mini-button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.radio-group {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.radio-option {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0.35rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 0.82rem;
}

.inline-button {
  width: auto;
  justify-self: start;
  padding: 0.45rem 0.9rem;
  font-size: 0.86rem;
}

.single-notice {
  margin: 0;
  padding: 0.45rem 0.65rem;
  background: var(--color-success-soft);
  border-radius: var(--radius-sm);
  color: var(--color-success);
  font-size: 0.84rem;
}

.pending-block {
  display: grid;
  gap: 0.5rem;
}

.pending-list {
  display: grid;
  gap: 0.45rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.pending-item {
  display: grid;
  grid-template-columns: auto auto minmax(0, 1fr) auto;
  gap: 0.5rem;
  align-items: center;
  padding: 0.45rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 0.84rem;
}

.pending-item__type {
  color: var(--color-text-subtle);
}

.pending-item__prompt {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.batch-validation {
  display: grid;
  gap: 0.4rem;
  padding: 0.65rem 0.75rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.batch-validation__ok {
  margin: 0;
  color: var(--color-success);
  font-size: 0.86rem;
  font-weight: 600;
}

.batch-validation__failed {
  margin: 0;
  color: var(--color-danger);
  font-size: 0.86rem;
  font-weight: 600;
}

.batch-validation__list {
  display: grid;
  gap: 0.3rem;
  margin: 0;
  padding-left: 1.1rem;
  color: var(--color-danger);
  font-size: 0.82rem;
  line-height: 1.55;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.25rem;
}
</style>
