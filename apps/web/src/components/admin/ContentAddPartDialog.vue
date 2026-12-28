<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type {
  AdminPaperPart,
  AdminPracticeSkill,
  AdminQuestionBody,
  CreateAdminPaperPartRequest,
} from '../../api/types'
import {
  CONTENT_PART_AUDIO_URL_MAX_LENGTH,
  CONTENT_PART_DEFAULT_LEVEL,
  CONTENT_PART_DURATION_MAX,
  CONTENT_PART_INSTRUCTIONS_MAX_LENGTH,
  CONTENT_PART_PASSAGE_MAX_LENGTH,
  CONTENT_PART_TITLE_MAX_LENGTH,
  CONTENT_SKILLS,
  CONTENT_SKILL_LABELS,
  CONTENT_TEXT,
  contentQuestionTypeLabel,
} from '../../constants/contentAdmin'
import {
  editorStateFromQuestionBody,
  toLegacyPaperQuestionRequest,
  type EditorQuestionState,
} from '../../utils/adminContentQuestion'
import AppButton from '../AppButton.vue'
import AppFileUpload from '../AppFileUpload.vue'
import QuestionEditorDialog from './QuestionEditorDialog.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    existingParts: AdminPaperPart[]
    loading?: boolean
    error?: string
  }>(),
  {
    loading: false,
    error: '',
  },
)

const emit = defineEmits<{
  close: []
  submit: [payload: CreateAdminPaperPartRequest]
}>()

const skillId = useId()
const titleId = useId()
const instructionsId = useId()
const passageId = useId()
const durationId = useId()

const skillValue = ref<AdminPracticeSkill | ''>('')
const title = ref('')
const instructions = ref('')
const passageText = ref('')
const audioUrl = ref('')
const duration = ref('')
const draftQuestions = ref<AdminQuestionBody[]>([])
const errors = reactive<Record<string, string>>({})

const editorOpen = ref(false)
const editorInitial = ref<EditorQuestionState | null>(null)
const editingIndex = ref<number | null>(null)

watch(
  () => props.open,
  (open) => {
    if (!open) return
    skillValue.value = ''
    title.value = ''
    instructions.value = ''
    passageText.value = ''
    audioUrl.value = ''
    duration.value = ''
    draftQuestions.value = []
    editorOpen.value = false
    editorInitial.value = null
    editingIndex.value = null
    clearErrors()
  },
)

function clearErrors(): void {
  for (const key of Object.keys(errors)) delete errors[key]
}

function clearError(key: string): void {
  delete errors[key]
}

function onSkillChange(): void {
  clearError('skill')
  clearError('duration')
}

function fieldError(key: string): string {
  return errors[key] ?? ''
}

const nextPartOrder = computed<number | null>(() => {
  if (!skillValue.value) return null
  const orders = props.existingParts
    .filter((part) => part.skill === skillValue.value)
    .map((part) => part.partOrder)
    .filter((order) => order > 0)
  return orders.length === 0 ? 1 : Math.max(...orders) + 1
})

const orderDisplay = computed(() =>
  nextPartOrder.value === null
    ? CONTENT_TEXT.addPartOrderPlaceholder
    : CONTENT_TEXT.addPartOrderDisplay(nextPartOrder.value),
)

const orderHint = computed(() =>
  nextPartOrder.value === null ? '' : CONTENT_TEXT.addPartOrderHint(nextPartOrder.value),
)

const nextDraftNumber = computed<number>(() => {
  const numbers = draftQuestions.value
    .map((question) => question.number ?? 0)
    .filter((value) => Number.isInteger(value) && value > 0)
  return numbers.length === 0 ? 1 : Math.max(...numbers) + 1
})

function draftPrompt(question: AdminQuestionBody): string {
  const prompt = question.content.prompt.trim().replace(/\s+/g, ' ')
  if (!prompt) return CONTENT_TEXT.questionPromptFallback
  return prompt.length > 80 ? `${prompt.slice(0, 80)}…` : prompt
}

function openCreateQuestion(): void {
  editingIndex.value = null
  editorInitial.value = null
  editorOpen.value = true
}

function openEditQuestion(index: number): void {
  const target = draftQuestions.value[index]
  if (!target) return
  editingIndex.value = index
  editorInitial.value = editorStateFromQuestionBody(target, target.number ?? index + 1)
  editorOpen.value = true
}

function closeQuestionEditor(): void {
  editorOpen.value = false
  editorInitial.value = null
  editingIndex.value = null
}

function onDraftQuestionSubmit(body: AdminQuestionBody): void {
  const index = editingIndex.value
  if (index !== null && index >= 0 && index < draftQuestions.value.length) {
    const next = [...draftQuestions.value]
    next[index] = body
    draftQuestions.value = next
  } else {
    draftQuestions.value = [...draftQuestions.value, body]
  }
  clearError('questions')
  closeQuestionEditor()
}

function removeDraftQuestion(index: number): void {
  draftQuestions.value = draftQuestions.value.filter((_, itemIndex) => itemIndex !== index)
}

function onCancel(): void {
  if (props.loading) return
  emit('close')
}

function onSubmit(): void {
  if (props.loading) return
  clearErrors()
  const selectedSkill = skillValue.value
  if (!selectedSkill) errors.skill = CONTENT_TEXT.addPartSkillRequired
  const trimmedTitle = title.value.trim()
  if (!trimmedTitle) errors.title = CONTENT_TEXT.addPartTitleRequired
  else if (trimmedTitle.length > CONTENT_PART_TITLE_MAX_LENGTH) {
    errors.title = CONTENT_TEXT.addPartTitleTooLong
  }
  const trimmedInstructions = instructions.value.trim()
  if (trimmedInstructions.length > CONTENT_PART_INSTRUCTIONS_MAX_LENGTH) {
    errors.instructions = CONTENT_TEXT.addPartInstructionsTooLong
  }
  const trimmedPassage = selectedSkill === 'READING' ? passageText.value.trim() : ''
  if (trimmedPassage.length > CONTENT_PART_PASSAGE_MAX_LENGTH) {
    errors.passage = CONTENT_TEXT.addPartPassageTooLong
  }
  const trimmedAudio = selectedSkill === 'LISTENING' ? audioUrl.value.trim() : ''
  if (trimmedAudio.length > CONTENT_PART_AUDIO_URL_MAX_LENGTH) {
    errors.audio = CONTENT_TEXT.addPartAudioTooLong
  }
  let durationSeconds: number | null = null
  const durationRaw = duration.value.trim()
  if (durationRaw) {
    if (!/^\d+$/.test(durationRaw)) {
      errors.duration = CONTENT_TEXT.addPartDurationInvalid
    } else {
      const parsed = Number(durationRaw)
      if (!Number.isInteger(parsed) || parsed < 0 || parsed > CONTENT_PART_DURATION_MAX) {
        errors.duration = CONTENT_TEXT.addPartDurationInvalid
      } else {
        durationSeconds = parsed
      }
    }
  }
  if (draftQuestions.value.length === 0) errors.questions = CONTENT_TEXT.addPartAtLeastOne
  const order = nextPartOrder.value
  if (Object.keys(errors).length > 0 || !selectedSkill || order === null || !trimmedTitle) {
    return
  }
  // T58 契约 CreateAdminPaperPartRequest.questions 为 minItems: 1 且仍是 JSON 字符串题目。
  // 这里不造占位题：管理员必须先在弹窗里至少录入 1 道真实题目，才允许提交创建 Part。
  const payload: CreateAdminPaperPartRequest = {
    skill: selectedSkill,
    partOrder: order,
    title: trimmedTitle,
    level: CONTENT_PART_DEFAULT_LEVEL,
    instructions: trimmedInstructions || null,
    passageText: trimmedPassage || null,
    audioUrl: trimmedAudio || null,
    durationSeconds,
    questions: draftQuestions.value.map((body, index) =>
      toLegacyPaperQuestionRequest(body.number ?? index + 1, body),
    ),
  }
  emit('submit', payload)
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="content-add-part-dialog">
    <div
      class="dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="add-part-dialog-title"
    >
      <h2 id="add-part-dialog-title" class="dialog-title">{{ CONTENT_TEXT.addPartDialogTitle }}</h2>
      <p class="dialog-description">{{ CONTENT_TEXT.addPartDialogDescription }}</p>

      <div class="dialog-grid">
        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('skill')) }">
          <label class="app-field__label" :for="skillId">
            {{ CONTENT_TEXT.addPartSkillLabel }}
            <span aria-hidden="true">*</span>
          </label>
          <select
            :id="skillId"
            v-model="skillValue"
            class="app-field__input"
            name="skill"
            data-testid="add-part-skill-select"
            @change="onSkillChange"
          >
            <option value="">{{ CONTENT_TEXT.addPartSkillPlaceholder }}</option>
            <option v-for="item in CONTENT_SKILLS" :key="item" :value="item">
              {{ CONTENT_SKILL_LABELS[item] }}
            </option>
          </select>
          <p
            v-if="fieldError('skill')"
            class="app-field__error"
            role="alert"
            data-testid="add-part-skill-error"
          >
            {{ fieldError('skill') }}
          </p>
        </div>

        <div class="dialog-field">
          <span class="app-field__label">{{ CONTENT_TEXT.addPartOrderLabel }}</span>
          <p class="dialog-readonly" data-testid="add-part-order-value">{{ orderDisplay }}</p>
          <p v-if="orderHint" class="app-field__hint" data-testid="add-part-order-hint">
            {{ orderHint }}
          </p>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('title')) }">
        <label class="app-field__label" :for="titleId">
          {{ CONTENT_TEXT.addPartTitleLabel }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="titleId"
          v-model="title"
          class="app-field__input"
          type="text"
          name="title"
          :maxlength="CONTENT_PART_TITLE_MAX_LENGTH"
          :placeholder="CONTENT_TEXT.addPartTitlePlaceholder"
          data-testid="add-part-title-input"
          @input="clearError('title')"
        />
        <p
          v-if="fieldError('title')"
          class="app-field__error"
          role="alert"
          data-testid="add-part-title-error"
        >
          {{ fieldError('title') }}
        </p>
      </div>

      <div
        class="dialog-field"
        :class="{ 'app-field--invalid': Boolean(fieldError('instructions')) }"
      >
        <label class="app-field__label" :for="instructionsId">
          {{ CONTENT_TEXT.addPartInstructionsLabel }}
        </label>
        <textarea
          :id="instructionsId"
          v-model="instructions"
          class="app-field__input dialog-textarea"
          name="instructions"
          rows="2"
          :maxlength="CONTENT_PART_INSTRUCTIONS_MAX_LENGTH"
          :placeholder="CONTENT_TEXT.addPartInstructionsPlaceholder"
          data-testid="add-part-instructions-input"
          @input="clearError('instructions')"
        ></textarea>
        <p
          v-if="fieldError('instructions')"
          class="app-field__error"
          role="alert"
          data-testid="add-part-instructions-error"
        >
          {{ fieldError('instructions') }}
        </p>
      </div>

      <div
        v-if="skillValue === 'READING'"
        class="dialog-field"
        :class="{ 'app-field--invalid': Boolean(fieldError('passage')) }"
      >
        <label class="app-field__label" :for="passageId">
          {{ CONTENT_TEXT.addPartPassageLabel }}
        </label>
        <textarea
          :id="passageId"
          v-model="passageText"
          class="app-field__input dialog-textarea dialog-passage"
          name="passageText"
          rows="5"
          :maxlength="CONTENT_PART_PASSAGE_MAX_LENGTH"
          :placeholder="CONTENT_TEXT.addPartPassagePlaceholder"
          data-testid="add-part-passage-input"
          @input="clearError('passage')"
        ></textarea>
        <p
          v-if="fieldError('passage')"
          class="app-field__error"
          role="alert"
          data-testid="add-part-passage-error"
        >
          {{ fieldError('passage') }}
        </p>
      </div>

      <div class="dialog-grid">
        <div
          v-if="skillValue === 'LISTENING'"
          class="dialog-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('audio')) }"
        >
          <AppFileUpload
            v-model="audioUrl"
            kind="AUDIO"
            :label="CONTENT_TEXT.addPartAudioLabel"
            :allow-manual="false"
            data-testid="add-part-audio-upload"
            @update:model-value="clearError('audio')"
          />
          <p
            v-if="fieldError('audio')"
            class="app-field__error"
            role="alert"
            data-testid="add-part-audio-error"
          >
            {{ fieldError('audio') }}
          </p>
        </div>

        <div
          class="dialog-field"
          :class="{ 'app-field--invalid': Boolean(fieldError('duration')) }"
        >
          <label class="app-field__label" :for="durationId">
            {{ CONTENT_TEXT.addPartDurationLabel }}
          </label>
          <input
            :id="durationId"
            v-model="duration"
            class="app-field__input"
            type="number"
            name="durationSeconds"
            min="0"
            :max="CONTENT_PART_DURATION_MAX"
            step="1"
            :placeholder="CONTENT_TEXT.addPartDurationPlaceholder"
            data-testid="add-part-duration-input"
            @input="clearError('duration')"
          />
          <p
            v-if="fieldError('duration')"
            class="app-field__error"
            role="alert"
            data-testid="add-part-duration-error"
          >
            {{ fieldError('duration') }}
          </p>
        </div>
      </div>

      <section class="dialog-questions">
        <div class="dialog-section-head">
          <span class="app-field__label">{{ CONTENT_TEXT.addPartQuestionsLabel }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="dialog-small-button"
            data-testid="add-part-add-question"
            @click="openCreateQuestion"
          >
            + {{ CONTENT_TEXT.addPartAddQuestion }}
          </AppButton>
        </div>
        <p
          v-if="draftQuestions.length === 0"
          class="app-field__hint"
          data-testid="add-part-questions-empty"
        >
          {{ CONTENT_TEXT.addPartQuestionsEmpty }}
        </p>
        <ul v-else class="draft-list">
          <li
            v-for="(question, index) in draftQuestions"
            :key="index"
            class="draft-row"
            data-testid="add-part-draft-question"
          >
            <span class="draft-row__number">
              {{ CONTENT_TEXT.addPartQuestionNumber(question.number ?? index + 1) }}
            </span>
            <span class="draft-row__type">{{ contentQuestionTypeLabel(question.type) }}</span>
            <span class="draft-row__prompt">{{ draftPrompt(question) }}</span>
            <span class="draft-row__actions">
              <AppButton
                type="button"
                variant="secondary"
                class="dialog-small-button"
                data-testid="add-part-edit-draft"
                @click="openEditQuestion(index)"
              >
                {{ CONTENT_TEXT.questionEdit }}
              </AppButton>
              <AppButton
                type="button"
                variant="secondary"
                class="dialog-small-button"
                data-testid="add-part-remove-question"
                @click="removeDraftQuestion(index)"
              >
                {{ CONTENT_TEXT.addPartRemoveQuestion }}
              </AppButton>
            </span>
          </li>
        </ul>
        <p
          v-if="fieldError('questions')"
          class="app-field__error"
          role="alert"
          data-testid="add-part-questions-error"
        >
          {{ fieldError('questions') }}
        </p>
      </section>

      <p v-if="error" class="dialog-alert" role="alert" data-testid="add-part-error">{{ error }}</p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="add-part-cancel"
          :disabled="loading"
          @click="onCancel"
        >
          {{ CONTENT_TEXT.confirmCancel }}
        </AppButton>
        <AppButton type="button" data-testid="add-part-save" :loading="loading" @click="onSubmit">
          {{ loading ? CONTENT_TEXT.addPartSaving : CONTENT_TEXT.addPartSave }}
        </AppButton>
      </div>
    </div>

    <QuestionEditorDialog
      :open="editorOpen"
      :initial="editorInitial"
      :next-number="nextDraftNumber"
      :mode="editingIndex === null ? 'create' : 'edit'"
      @close="closeQuestionEditor"
      @submit="onDraftQuestionSubmit"
    />
  </div>
</template>

<style scoped>
.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  padding: var(--space-4);
  overflow-y: auto;
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: var(--space-3);
  width: min(100%, 44rem);
  max-height: 92vh;
  padding: var(--space-6);
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0;
  font-size: 1.15rem;
}

.dialog-description {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.dialog-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

.dialog-field {
  display: grid;
  gap: var(--space-2);
  align-content: start;
}

.dialog-readonly {
  margin: 0;
  padding: 0.6rem 0.75rem;
  color: var(--color-text);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 0.92rem;
  font-weight: 600;
}

.dialog-textarea {
  min-height: 4.5rem;
  resize: vertical;
}

.dialog-passage {
  min-height: 8rem;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 13px;
}

.dialog-questions {
  display: grid;
  gap: var(--space-2);
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.dialog-section-head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
}

.dialog-small-button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.65rem;
  font-size: 13px;
}

.draft-list {
  display: grid;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}

.draft-row {
  display: grid;
  grid-template-columns: 5rem 6rem minmax(0, 1fr) auto;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2) var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.draft-row__number,
.draft-row__type {
  color: var(--color-text-muted);
  font-size: 13px;
  white-space: nowrap;
}

.draft-row__prompt {
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.draft-row__actions {
  display: inline-flex;
  gap: var(--space-2);
}

.dialog-alert {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
  color: var(--color-danger);
  font-size: 0.86rem;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

@media (max-width: 640px) {
  .dialog-grid,
  .dialog-actions {
    grid-template-columns: minmax(0, 1fr);
  }

  .draft-row {
    grid-template-columns: 5rem 6rem minmax(0, 1fr);
  }

  .draft-row__actions {
    grid-column: 1 / -1;
  }
}
</style>
