<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type {
  AdminQuestionBody,
  AdminPracticeQuestionType,
  AdminTrueFalseValue,
  AdminYesNoValue,
} from '../../api/types'
import {
  CONTENT_BLANK_MAX,
  CONTENT_BLANK_MIN,
  CONTENT_BULLET_MAX_COUNT,
  CONTENT_BULLET_TEXT_MAX_LENGTH,
  CONTENT_MATCHING_MAX_POOL,
  CONTENT_MULTIPLE_MIN_OPTIONS,
  CONTENT_OPTION_LABELS,
  CONTENT_OPTION_MAX_COUNT,
  CONTENT_OPTION_MIN_COUNT,
  CONTENT_OPTION_TEXT_MAX_LENGTH,
  CONTENT_QUESTION_NUMBER_MAX,
  CONTENT_QUESTION_TYPE_LABELS,
  CONTENT_QUESTION_TYPE_OPTIONS,
  CONTENT_SPEAKING_PARTS,
  CONTENT_SPEAKING_PART_LABELS,
  CONTENT_TEXT,
  CONTENT_TRUE_FALSE_CAPTIONS,
  CONTENT_TRUE_FALSE_OPTIONS,
  CONTENT_YES_NO_CAPTIONS,
  CONTENT_YES_NO_OPTIONS,
} from '../../constants/contentAdmin'
import {
  createEditorState,
  validateEditorState,
  type EditorFieldKey,
  type EditorQuestionState,
} from '../../utils/adminContentQuestion'
import { matchingPoolKey } from '../../utils/practiceAdmin'
import AppButton from '../AppButton.vue'
import AppFileUpload from '../AppFileUpload.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    initial?: EditorQuestionState | null
    nextNumber?: number
    loading?: boolean
    error?: string
    mode?: 'create' | 'edit'
  }>(),
  {
    initial: null,
    nextNumber: 1,
    loading: false,
    error: '',
    mode: 'create',
  },
)

const emit = defineEmits<{
  close: []
  submit: [body: AdminQuestionBody]
}>()

const typeId = useId()
const numberId = useId()
const promptId = useId()
const explanationId = useId()
const groupTitleId = useId()
const groupInstructionsId = useId()
const sharedTextId = useId()
const blankCountId = useId()
const shortAnswerId = useId()
const minWordsId = useId()
const speakingPartId = useId()
const matchingAnswerId = useId()
const radioGroupName = useId()

const form = reactive<EditorQuestionState>(createEditorState())
const localErrors = reactive<Partial<Record<EditorFieldKey, string>>>({})
const attempted = ref(false)

function cloneState(source: EditorQuestionState): EditorQuestionState {
  return {
    ...source,
    options: [...source.options],
    multipleCorrectIndexes: [...source.multipleCorrectIndexes],
    matchingPool: source.matchingPool.map((row) => ({ ...row })),
    completionAnswers: [...source.completionAnswers],
    bulletPoints: [...source.bulletPoints],
  }
}

function clearError(key: EditorFieldKey): void {
  delete localErrors[key]
}

function clearAllErrors(): void {
  for (const key of Object.keys(localErrors) as EditorFieldKey[]) delete localErrors[key]
}

function resetTypeSpecific(type: AdminPracticeQuestionType | ''): void {
  form.correctOptionIndex = -1
  form.multipleCorrectIndexes = []
  form.trueFalseAnswer = ''
  form.yesNoAnswer = ''
  form.matchingPool = [
    { key: 'A', text: '' },
    { key: 'B', text: '' },
  ]
  form.matchingAnswer = ''
  form.blankCount = 1
  form.completionAnswers = ['']
  form.shortAnswer = ''
  form.minWords = ''
  form.speakingPart = ''
  form.bulletPoints = []
  if (type === 'MULTIPLE_ANSWER') form.options = ['', '', '']
  else form.options = ['', '']
}

watch(
  () => props.open,
  (open) => {
    if (!open) return
    attempted.value = false
    clearAllErrors()
    const initial = props.initial
    if (initial) {
      Object.assign(form, cloneState(initial))
    } else {
      Object.assign(form, createEditorState('', props.nextNumber))
    }
  },
  { immediate: true },
)

function onTypeSelect(event: Event): void {
  const value = (event.target as HTMLSelectElement).value as AdminPracticeQuestionType | ''
  form.type = value
  clearError('type')
  resetTypeSpecific(form.type)
  if (attempted.value) runValidation()
}

function onBlankCountInput(event: Event): void {
  const value = Number((event.target as HTMLInputElement).value)
  if (!Number.isInteger(value) || value < CONTENT_BLANK_MIN || value > CONTENT_BLANK_MAX) {
    return
  }
  form.blankCount = value
  const next = Array.from({ length: value }, (_, index) => form.completionAnswers[index] ?? '')
  form.completionAnswers = next
  clearError('blankCount')
  clearError('completionAnswers')
}

function addOption(): void {
  if (form.options.length >= CONTENT_OPTION_MAX_COUNT) return
  form.options.push('')
}

function setTrueFalse(value: AdminTrueFalseValue): void {
  form.trueFalseAnswer = value
  clearError('trueFalse')
}

function setYesNo(value: AdminYesNoValue): void {
  form.yesNoAnswer = value
  clearError('yesNo')
}

function removeOption(index: number): void {
  const minCount =
    form.type === 'MULTIPLE_ANSWER' ? CONTENT_MULTIPLE_MIN_OPTIONS : CONTENT_OPTION_MIN_COUNT
  if (form.options.length <= minCount) return
  form.options.splice(index, 1)
  if (form.correctOptionIndex === index) form.correctOptionIndex = -1
  else if (form.correctOptionIndex > index) form.correctOptionIndex -= 1
  form.multipleCorrectIndexes = form.multipleCorrectIndexes
    .filter((item) => item !== index)
    .map((item) => (item > index ? item - 1 : item))
}

function toggleMultiple(index: number): void {
  const current = new Set(form.multipleCorrectIndexes)
  if (current.has(index)) current.delete(index)
  else current.add(index)
  form.multipleCorrectIndexes = [...current].sort((a, b) => a - b)
  clearError('multipleAnswers')
}

function addMatchingRow(): void {
  if (form.matchingPool.length >= CONTENT_MATCHING_MAX_POOL) return
  const nextLabel = String.fromCharCode(65 + (form.matchingPool.length % 26))
  form.matchingPool.push({ key: nextLabel, text: '' })
}

function removeMatchingRow(index: number): void {
  if (form.matchingPool.length <= 1) return
  form.matchingPool.splice(index, 1)
}

function addBulletPoint(): void {
  if (form.bulletPoints.length >= CONTENT_BULLET_MAX_COUNT) return
  form.bulletPoints.push('')
}

function removeBulletPoint(index: number): void {
  form.bulletPoints.splice(index, 1)
}

const matchingOptions = computed(() => {
  const seen = new Set<string>()
  const result: { value: string; label: string }[] = []
  for (const row of form.matchingPool) {
    const key = matchingPoolKey(row.key)
    if (!key || seen.has(key)) continue
    seen.add(key)
    result.push({
      value: key,
      label: row.text.trim() ? `${row.key.trim()}. ${row.text.trim()}` : row.key.trim(),
    })
  }
  return result
})

function fieldError(key: EditorFieldKey): string {
  return localErrors[key] ?? ''
}

function runValidation(): void {
  const result = validateEditorState(form)
  clearAllErrors()
  for (const key of Object.keys(result.errors) as EditorFieldKey[]) {
    const message = result.errors[key]
    if (message) localErrors[key] = message
  }
  if (result.body) {
    emit('submit', result.body)
  }
}

function onSubmit(): void {
  if (props.loading) return
  attempted.value = true
  runValidation()
}

function onCancel(): void {
  if (props.loading) return
  emit('close')
}

const optionAddDisabled = computed(() => form.options.length >= CONTENT_OPTION_MAX_COUNT)
const optionRemoveDisabled = computed(() => {
  const min =
    form.type === 'MULTIPLE_ANSWER' ? CONTENT_MULTIPLE_MIN_OPTIONS : CONTENT_OPTION_MIN_COUNT
  return form.options.length <= min
})
const matchingAddDisabled = computed(() => form.matchingPool.length >= CONTENT_MATCHING_MAX_POOL)
const matchingRemoveDisabled = computed(() => form.matchingPool.length <= 1)
const bulletAddDisabled = computed(() => form.bulletPoints.length >= CONTENT_BULLET_MAX_COUNT)
</script>

<template>
  <div v-if="open" class="editor-backdrop" data-testid="question-editor-dialog">
    <div
      class="editor-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="question-editor-title"
    >
      <h2 id="question-editor-title" class="editor-title">
        {{ mode === 'edit' ? CONTENT_TEXT.editorTitleEdit : CONTENT_TEXT.editorTitleCreate }}
      </h2>

      <div class="editor-grid">
        <div class="editor-field" :class="{ 'app-field--invalid': Boolean(fieldError('type')) }">
          <label class="app-field__label" :for="typeId">{{ CONTENT_TEXT.editorTypeLabel }}</label>
          <select
            :id="typeId"
            :value="form.type"
            class="app-field__input"
            name="type"
            data-testid="question-type-select"
            @change="onTypeSelect"
          >
            <option value="">{{ CONTENT_TEXT.editorTypePlaceholder }}</option>
            <option v-for="item in CONTENT_QUESTION_TYPE_OPTIONS" :key="item" :value="item">
              {{ CONTENT_QUESTION_TYPE_LABELS[item] }}
            </option>
          </select>
          <p class="app-field__hint">{{ CONTENT_TEXT.editorTypeHint }}</p>
          <p
            v-if="fieldError('type')"
            class="app-field__error"
            role="alert"
            data-testid="question-error-type"
          >
            {{ fieldError('type') }}
          </p>
        </div>

        <div class="editor-field" :class="{ 'app-field--invalid': Boolean(fieldError('number')) }">
          <label class="app-field__label" :for="numberId">
            {{ CONTENT_TEXT.editorNumberLabel }}
          </label>
          <input
            :id="numberId"
            v-model="form.number"
            class="app-field__input"
            type="number"
            name="number"
            min="1"
            :max="CONTENT_QUESTION_NUMBER_MAX"
            step="1"
            data-testid="question-number-input"
            @input="clearError('number')"
          />
          <p
            v-if="fieldError('number')"
            class="app-field__error"
            role="alert"
            data-testid="question-error-number"
          >
            {{ fieldError('number') }}
          </p>
        </div>
      </div>

      <div class="editor-field" :class="{ 'app-field--invalid': Boolean(fieldError('prompt')) }">
        <label class="app-field__label" :for="promptId">{{ CONTENT_TEXT.editorPromptLabel }}</label>
        <textarea
          :id="promptId"
          v-model="form.prompt"
          class="app-field__input editor-textarea"
          name="prompt"
          rows="4"
          :placeholder="
            form.type === 'ESSAY'
              ? CONTENT_TEXT.editorEssayPromptPlaceholder
              : form.type === 'SPEAKING_PROMPT'
                ? CONTENT_TEXT.editorSpeakingPromptPlaceholder
                : CONTENT_TEXT.editorPromptPlaceholder
          "
          data-testid="question-prompt-input"
          @input="clearError('prompt')"
        ></textarea>
        <p v-if="form.type === 'COMPLETION'" class="app-field__hint">
          {{ CONTENT_TEXT.editorCompletionPromptHint }}
        </p>
        <p
          v-if="fieldError('prompt')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-prompt"
        >
          {{ fieldError('prompt') }}
        </p>
      </div>

      <div v-if="form.type === 'SINGLE_CHOICE'" class="editor-section">
        <div class="editor-section__head">
          <span class="app-field__label">{{ CONTENT_TEXT.editorOptionsLabel }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="editor-small-button"
            :disabled="optionAddDisabled"
            data-testid="question-add-option"
            @click="addOption"
          >
            {{ CONTENT_TEXT.editorOptionAdd }}
          </AppButton>
        </div>
        <div
          class="editor-table"
          role="table"
          :aria-label="CONTENT_TEXT.editorOptionsLabel"
          data-testid="question-options-table"
        >
          <div
            v-for="(_option, index) in form.options"
            :key="index"
            class="editor-table__row"
            role="row"
            data-testid="question-option-row"
          >
            <span class="editor-table__label" role="cell">{{ CONTENT_OPTION_LABELS[index] }}</span>
            <input
              v-model="form.options[index]"
              class="app-field__input editor-table__input"
              type="text"
              :name="`option-${index}`"
              :maxlength="CONTENT_OPTION_TEXT_MAX_LENGTH"
              :placeholder="
                CONTENT_TEXT.editorOptionPlaceholder(CONTENT_OPTION_LABELS[index] ?? '')
              "
              data-testid="question-option-input"
              @input="clearError('options')"
            />
            <label class="editor-correct-label">
              <input
                v-model="form.correctOptionIndex"
                type="radio"
                :name="radioGroupName"
                :value="index"
                data-testid="question-correct-radio"
                @change="clearError('correct')"
              />
              <span>{{ CONTENT_TEXT.editorCorrectOptionLabel }}</span>
            </label>
            <AppButton
              type="button"
              variant="secondary"
              class="editor-small-button"
              :disabled="optionRemoveDisabled"
              data-testid="question-remove-option"
              @click="removeOption(index)"
            >
              {{ CONTENT_TEXT.editorOptionRemove }}
            </AppButton>
          </div>
        </div>
        <p
          v-if="fieldError('options')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-options"
        >
          {{ fieldError('options') }}
        </p>
        <p
          v-if="fieldError('correct')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-correct"
        >
          {{ fieldError('correct') }}
        </p>
      </div>

      <div v-else-if="form.type === 'MULTIPLE_ANSWER'" class="editor-section">
        <div class="editor-section__head">
          <span class="app-field__label">{{ CONTENT_TEXT.editorOptionsLabel }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="editor-small-button"
            :disabled="optionAddDisabled"
            data-testid="question-add-option"
            @click="addOption"
          >
            {{ CONTENT_TEXT.editorOptionAdd }}
          </AppButton>
        </div>
        <p class="app-field__hint">{{ CONTENT_TEXT.editorMultipleHint }}</p>
        <div
          class="editor-table"
          role="table"
          :aria-label="CONTENT_TEXT.editorOptionsLabel"
          data-testid="question-options-table"
        >
          <div
            v-for="(_option, index) in form.options"
            :key="index"
            class="editor-table__row editor-table__row--multiple"
            role="row"
            data-testid="question-option-row"
          >
            <label class="editor-correct-label">
              <input
                type="checkbox"
                :checked="form.multipleCorrectIndexes.includes(index)"
                :aria-label="`把选项 ${CONTENT_OPTION_LABELS[index]} 设为正确答案`"
                data-testid="question-multiple-checkbox"
                @change="toggleMultiple(index)"
              />
            </label>
            <span class="editor-table__label" role="cell">{{ CONTENT_OPTION_LABELS[index] }}</span>
            <input
              v-model="form.options[index]"
              class="app-field__input editor-table__input"
              type="text"
              :name="`option-${index}`"
              :maxlength="CONTENT_OPTION_TEXT_MAX_LENGTH"
              :placeholder="
                CONTENT_TEXT.editorOptionPlaceholder(CONTENT_OPTION_LABELS[index] ?? '')
              "
              data-testid="question-option-input"
              @input="clearError('options')"
            />
            <AppButton
              type="button"
              variant="secondary"
              class="editor-small-button"
              :disabled="optionRemoveDisabled"
              data-testid="question-remove-option"
              @click="removeOption(index)"
            >
              {{ CONTENT_TEXT.editorOptionRemove }}
            </AppButton>
          </div>
        </div>
        <p
          v-if="fieldError('options')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-options"
        >
          {{ fieldError('options') }}
        </p>
        <p
          v-if="fieldError('multipleAnswers')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-multiple-answers"
        >
          {{ fieldError('multipleAnswers') }}
        </p>
      </div>

      <div
        v-else-if="form.type === 'TRUE_FALSE_NOT_GIVEN' || form.type === 'YES_NO_NOT_GIVEN'"
        class="editor-section"
      >
        <span class="app-field__label">{{ CONTENT_TEXT.editorTrueFalseLabel }}</span>
        <div
          v-if="form.type === 'TRUE_FALSE_NOT_GIVEN'"
          class="editor-judgement"
          role="radiogroup"
          :aria-label="CONTENT_TEXT.editorTrueFalseLabel"
        >
          <button
            v-for="item in CONTENT_TRUE_FALSE_OPTIONS"
            :key="item"
            type="button"
            class="editor-judgement__button"
            :class="{ 'editor-judgement__button--active': form.trueFalseAnswer === item }"
            role="radio"
            :aria-checked="form.trueFalseAnswer === item"
            :data-testid="`question-tf-option-${item.replace(' ', '-')}`"
            @click="setTrueFalse(item)"
          >
            <span class="editor-judgement__main">{{ item }}</span>
            <span class="editor-judgement__sub">{{ CONTENT_TRUE_FALSE_CAPTIONS[item] }}</span>
          </button>
        </div>
        <div
          v-else
          class="editor-judgement"
          role="radiogroup"
          :aria-label="CONTENT_TEXT.editorTrueFalseLabel"
        >
          <button
            v-for="item in CONTENT_YES_NO_OPTIONS"
            :key="item"
            type="button"
            class="editor-judgement__button"
            :class="{ 'editor-judgement__button--active': form.yesNoAnswer === item }"
            role="radio"
            :aria-checked="form.yesNoAnswer === item"
            :data-testid="`question-yn-option-${item.replace(' ', '-')}`"
            @click="setYesNo(item)"
          >
            <span class="editor-judgement__main">{{ item }}</span>
            <span class="editor-judgement__sub">{{ CONTENT_YES_NO_CAPTIONS[item] }}</span>
          </button>
        </div>
        <p
          v-if="fieldError('trueFalse')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-judgement"
        >
          {{ fieldError('trueFalse') }}
        </p>
        <p
          v-if="fieldError('yesNo')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-judgement"
        >
          {{ fieldError('yesNo') }}
        </p>
      </div>

      <div v-else-if="form.type === 'MATCHING'" class="editor-section">
        <div class="editor-section__head">
          <span class="app-field__label">{{ CONTENT_TEXT.editorMatchingPoolLabel }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="editor-small-button"
            :disabled="matchingAddDisabled"
            data-testid="question-add-pool-row"
            @click="addMatchingRow"
          >
            {{ CONTENT_TEXT.editorMatchingPoolAdd }}
          </AppButton>
        </div>
        <div class="editor-table">
          <div
            v-for="(row, index) in form.matchingPool"
            :key="index"
            class="editor-table__row editor-table__row--pool"
            data-testid="question-pool-row"
          >
            <input
              v-model="row.key"
              class="app-field__input editor-pool-key"
              type="text"
              :placeholder="CONTENT_TEXT.editorMatchingPoolKeyPlaceholder"
              :aria-label="`第 ${index + 1} 项编号`"
              data-testid="question-pool-key-input"
              @input="clearError('pool')"
            />
            <input
              v-model="row.text"
              class="app-field__input editor-table__input"
              type="text"
              :placeholder="CONTENT_TEXT.editorMatchingPoolTextPlaceholder"
              :aria-label="`第 ${index + 1} 项文本`"
              data-testid="question-pool-text-input"
              @input="clearError('pool')"
            />
            <AppButton
              type="button"
              variant="secondary"
              class="editor-small-button"
              :disabled="matchingRemoveDisabled"
              data-testid="question-remove-pool-row"
              @click="removeMatchingRow(index)"
            >
              {{ CONTENT_TEXT.editorOptionRemove }}
            </AppButton>
          </div>
        </div>
        <p
          v-if="fieldError('pool')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-pool"
        >
          {{ fieldError('pool') }}
        </p>
        <div class="editor-field">
          <label class="app-field__label" :for="matchingAnswerId">
            {{ CONTENT_TEXT.editorMatchingAnswerLabel }}
          </label>
          <select
            :id="matchingAnswerId"
            v-model="form.matchingAnswer"
            class="app-field__input"
            name="matchingAnswer"
            data-testid="question-matching-answer-select"
            @change="clearError('matchingAnswer')"
          >
            <option value="">{{ CONTENT_TEXT.editorMatchingAnswerPlaceholder }}</option>
            <option v-for="option in matchingOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </option>
          </select>
          <p
            v-if="fieldError('matchingAnswer')"
            class="app-field__error"
            role="alert"
            data-testid="question-error-matching-answer"
          >
            {{ fieldError('matchingAnswer') }}
          </p>
        </div>
      </div>

      <div v-else-if="form.type === 'COMPLETION'" class="editor-section">
        <div
          class="editor-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('blankCount')) }"
        >
          <label class="app-field__label" :for="blankCountId">
            {{ CONTENT_TEXT.editorBlankCountLabel }}
          </label>
          <input
            :id="blankCountId"
            class="app-field__input editor-blank-count"
            type="number"
            name="blankCount"
            :min="CONTENT_BLANK_MIN"
            :max="CONTENT_BLANK_MAX"
            step="1"
            :value="form.blankCount"
            data-testid="question-blank-count-input"
            @input="onBlankCountInput"
          />
          <p class="app-field__hint">{{ CONTENT_TEXT.editorBlankCountHint }}</p>
          <p
            v-if="fieldError('blankCount')"
            class="app-field__error"
            role="alert"
            data-testid="question-error-blank-count"
          >
            {{ fieldError('blankCount') }}
          </p>
        </div>
        <div class="editor-blanks">
          <div v-for="index in form.blankCount" :key="index" class="editor-field">
            <label class="app-field__label">{{ CONTENT_TEXT.editorBlankAnswerLabel(index) }}</label>
            <input
              v-model="form.completionAnswers[index - 1]"
              class="app-field__input"
              type="text"
              :name="`blank-${index}`"
              :placeholder="CONTENT_TEXT.editorBlankAnswerPlaceholder"
              :data-testid="`question-blank-answer-input-${index}`"
              @input="clearError('completionAnswers')"
            />
          </div>
        </div>
        <p
          v-if="fieldError('completionAnswers')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-completion-answers"
        >
          {{ fieldError('completionAnswers') }}
        </p>
      </div>

      <div v-else-if="form.type === 'SHORT_ANSWER'" class="editor-section">
        <div
          class="editor-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('shortAnswer')) }"
        >
          <label class="app-field__label" :for="shortAnswerId">
            {{ CONTENT_TEXT.editorShortAnswerLabel }}
          </label>
          <input
            :id="shortAnswerId"
            v-model="form.shortAnswer"
            class="app-field__input"
            type="text"
            name="shortAnswer"
            :placeholder="CONTENT_TEXT.editorShortAnswerPlaceholder"
            data-testid="question-short-answer-input"
            @input="clearError('shortAnswer')"
          />
          <p class="app-field__hint">{{ CONTENT_TEXT.editorShortAnswerHint }}</p>
          <p
            v-if="fieldError('shortAnswer')"
            class="app-field__error"
            role="alert"
            data-testid="question-error-short-answer"
          >
            {{ fieldError('shortAnswer') }}
          </p>
        </div>
      </div>

      <div v-else-if="form.type === 'ESSAY'" class="editor-section">
        <div
          class="editor-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('minWords')) }"
        >
          <label class="app-field__label" :for="minWordsId">
            {{ CONTENT_TEXT.editorEssayMinWordsLabel }}
          </label>
          <input
            :id="minWordsId"
            v-model="form.minWords"
            class="app-field__input editor-min-words"
            type="number"
            name="minWords"
            min="50"
            max="1000"
            step="1"
            :placeholder="CONTENT_TEXT.editorEssayMinWordsPlaceholder"
            data-testid="question-min-words-input"
            @input="clearError('minWords')"
          />
          <p class="app-field__hint">{{ CONTENT_TEXT.editorEssayHint }}</p>
          <p
            v-if="fieldError('minWords')"
            class="app-field__error"
            role="alert"
            data-testid="question-error-min-words"
          >
            {{ fieldError('minWords') }}
          </p>
        </div>
      </div>

      <div v-else-if="form.type === 'SPEAKING_PROMPT'" class="editor-section">
        <div class="editor-field">
          <label class="app-field__label" :for="speakingPartId">
            {{ CONTENT_TEXT.editorSpeakingPartLabel }}
          </label>
          <select
            :id="speakingPartId"
            v-model="form.speakingPart"
            class="app-field__input"
            name="speakingPart"
            data-testid="question-speaking-part-select"
          >
            <option value="">{{ CONTENT_TEXT.editorSpeakingPartNone }}</option>
            <option v-for="item in CONTENT_SPEAKING_PARTS" :key="item" :value="item">
              {{ CONTENT_SPEAKING_PART_LABELS[item] }}
            </option>
          </select>
        </div>
        <div class="editor-section__head">
          <span class="app-field__label">{{ CONTENT_TEXT.editorBulletPointsLabel }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="editor-small-button"
            :disabled="bulletAddDisabled"
            data-testid="question-add-bullet"
            @click="addBulletPoint"
          >
            {{ CONTENT_TEXT.editorBulletPointsAdd }}
          </AppButton>
        </div>
        <div v-for="(_point, index) in form.bulletPoints" :key="index" class="editor-bullet-row">
          <input
            v-model="form.bulletPoints[index]"
            class="app-field__input"
            type="text"
            :maxlength="CONTENT_BULLET_TEXT_MAX_LENGTH"
            :placeholder="CONTENT_TEXT.editorBulletPointsPlaceholder"
            :aria-label="`提示点 ${index + 1}`"
            data-testid="question-bullet-input"
            @input="clearError('bulletPoints')"
          />
          <AppButton
            type="button"
            variant="secondary"
            class="editor-small-button"
            data-testid="question-remove-bullet"
            @click="removeBulletPoint(index)"
          >
            {{ CONTENT_TEXT.editorBulletPointsRemove }}
          </AppButton>
        </div>
        <p
          v-if="fieldError('bulletPoints')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-bullets"
        >
          {{ fieldError('bulletPoints') }}
        </p>
      </div>

      <details class="editor-shared" data-testid="question-shared-details">
        <summary class="editor-shared__summary">{{ CONTENT_TEXT.editorSharedSummary }}</summary>
        <div class="editor-shared__body">
          <div class="editor-grid">
            <div class="editor-field">
              <label class="app-field__label" :for="groupTitleId">
                {{ CONTENT_TEXT.editorGroupTitleLabel }}
              </label>
              <input
                :id="groupTitleId"
                v-model="form.groupTitle"
                class="app-field__input"
                type="text"
                name="groupTitle"
                :placeholder="CONTENT_TEXT.editorGroupTitlePlaceholder"
                data-testid="question-group-title-input"
                @input="clearError('groupTitle')"
              />
            </div>
            <div class="editor-field">
              <label class="app-field__label" :for="groupInstructionsId">
                {{ CONTENT_TEXT.editorGroupInstructionsLabel }}
              </label>
              <input
                :id="groupInstructionsId"
                v-model="form.groupInstructions"
                class="app-field__input"
                type="text"
                name="groupInstructions"
                :placeholder="CONTENT_TEXT.editorGroupInstructionsPlaceholder"
                data-testid="question-group-instructions-input"
                @input="clearError('groupInstructions')"
              />
            </div>
          </div>
          <div class="editor-field">
            <label class="app-field__label" :for="sharedTextId">
              {{ CONTENT_TEXT.editorSharedTextLabel }}
            </label>
            <textarea
              :id="sharedTextId"
              v-model="form.sharedText"
              class="app-field__input editor-textarea"
              name="sharedText"
              rows="3"
              :placeholder="CONTENT_TEXT.editorSharedTextPlaceholder"
              data-testid="question-shared-text-input"
              @input="clearError('sharedText')"
            ></textarea>
          </div>
          <div class="editor-field">
            <AppFileUpload
              v-model="form.imageUrl"
              kind="IMAGE"
              :label="CONTENT_TEXT.editorImageLabel"
              :allow-manual="false"
              data-testid="question-image-upload"
              @update:model-value="clearError('imageUrl')"
            />
          </div>
        </div>
      </details>

      <div
        class="editor-field"
        :class="{ 'app-field--invalid': Boolean(fieldError('explanation')) }"
      >
        <label class="app-field__label" :for="explanationId">
          {{ CONTENT_TEXT.editorExplanationLabel }}
        </label>
        <textarea
          :id="explanationId"
          v-model="form.explanation"
          class="app-field__input editor-textarea"
          name="explanation"
          rows="2"
          :placeholder="CONTENT_TEXT.editorExplanationPlaceholder"
          data-testid="question-explanation-input"
          @input="clearError('explanation')"
        ></textarea>
        <p
          v-if="fieldError('explanation')"
          class="app-field__error"
          role="alert"
          data-testid="question-error-explanation"
        >
          {{ fieldError('explanation') }}
        </p>
      </div>

      <p v-if="error" class="editor-alert" role="alert" data-testid="question-editor-error">
        {{ error }}
      </p>

      <div class="editor-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="question-editor-cancel"
          :disabled="loading"
          @click="onCancel"
        >
          {{ CONTENT_TEXT.editorCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="question-editor-submit"
          :loading="loading"
          @click="onSubmit"
        >
          {{ CONTENT_TEXT.editorSave }}
        </AppButton>
      </div>
    </div>
  </div>
</template>

<style scoped>
.editor-backdrop {
  position: fixed;
  inset: 0;
  z-index: 50;
  display: grid;
  padding: var(--space-4);
  background: var(--color-backdrop);
  place-items: center;
}

.editor-panel {
  display: grid;
  gap: var(--space-3);
  width: min(100%, 42rem);
  max-height: 92vh;
  padding: var(--space-6);
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
  box-shadow: var(--shadow-card);
}

.editor-title {
  margin: 0;
  font-size: 1.15rem;
}

.editor-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

.editor-field {
  display: grid;
  gap: var(--space-2);
}

.editor-textarea {
  min-height: 5rem;
  resize: vertical;
}

.editor-section {
  display: grid;
  gap: var(--space-2);
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.editor-section__head {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
}

.editor-table {
  display: grid;
  gap: var(--space-2);
}

.editor-table__row {
  display: grid;
  grid-template-columns: 1.5rem minmax(0, 1fr) auto auto;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2);
  border-radius: 10px;
}

.editor-table__row--multiple {
  grid-template-columns: auto 1.5rem minmax(0, 1fr) auto;
}

.editor-table__row--pool {
  grid-template-columns: 5rem minmax(0, 1fr) auto;
}

.editor-table__label {
  color: var(--color-text-muted);
  font-weight: 700;
  text-align: center;
}

.editor-table__input {
  min-width: 0;
}

.editor-pool-key {
  text-align: center;
}

.editor-correct-label {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  white-space: nowrap;
  cursor: pointer;
}

.editor-correct-label input {
  accent-color: var(--color-primary);
}

.editor-small-button {
  min-height: 32px;
  padding: 0.25rem 0.6rem;
  font-size: 13px;
}

.editor-judgement {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-2);
}

.editor-judgement__button {
  display: grid;
  gap: 0.2rem;
  padding: var(--space-3);
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 10px;
  cursor: pointer;
}

.editor-judgement__button:hover {
  background: var(--color-primary-soft);
}

.editor-judgement__button--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.editor-judgement__main {
  font-size: 0.95rem;
  font-weight: 700;
}

.editor-judgement__sub {
  color: var(--color-text-muted);
  font-size: 0.78rem;
}

.editor-blank-count {
  max-width: 8rem;
}

.editor-blanks {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-2);
}

.editor-min-words {
  max-width: 10rem;
}

.editor-bullet-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: var(--space-2);
  align-items: center;
}

.editor-shared {
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.editor-shared__summary {
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.editor-shared__body {
  display: grid;
  gap: var(--space-3);
  margin-top: var(--space-3);
}

.editor-alert {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
  color: var(--color-danger);
  font-size: 0.86rem;
}

.editor-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

@media (max-width: 640px) {
  .editor-grid,
  .editor-blanks,
  .editor-judgement {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
