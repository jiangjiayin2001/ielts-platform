<script setup lang="ts">
import { reactive, ref, useId, watch } from 'vue'

import type { AdminPracticeLevel, AdminPracticeSkill } from '../../api/types'
import {
  CONTENT_LEVELS,
  CONTENT_SKILLS,
  CONTENT_SKILL_LABELS,
  CONTENT_TEXT,
  type NewQuestionSetFormValue,
} from '../../constants/contentAdmin'
import { ADMIN_QUESTION_SET_TITLE_MAX_LENGTH } from '../../constants/questionSetsAdmin'
import AppButton from '../AppButton.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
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
  submit: [value: NewQuestionSetFormValue]
}>()

const skillId = useId()
const titleId = useId()
const levelId = useId()
const instructionsId = useId()
const addQuestionId = useId()

const skill = ref<AdminPracticeSkill | ''>('')
const title = ref('')
const level = ref<AdminPracticeLevel>('B1')
const instructions = ref('')
const addQuestion = ref(false)
const localErrors = reactive<Record<string, string>>({})

watch(
  () => props.open,
  (open) => {
    if (!open) return
    skill.value = ''
    title.value = ''
    level.value = 'B1'
    instructions.value = ''
    addQuestion.value = false
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
)

function fieldError(field: string): string {
  return localErrors[field] ?? ''
}

function clearError(field: string): void {
  delete localErrors[field]
}

function onSubmit(): void {
  if (props.loading) return
  for (const key of Object.keys(localErrors)) delete localErrors[key]
  const trimmedTitle = title.value.trim()
  if (!trimmedTitle) localErrors.title = CONTENT_TEXT.newSetTitleRequired
  else if (trimmedTitle.length > ADMIN_QUESTION_SET_TITLE_MAX_LENGTH) {
    localErrors.title = CONTENT_TEXT.titleTooLong
  }
  if (!skill.value) localErrors.skill = CONTENT_TEXT.newSetSkillRequired
  if (!level.value) localErrors.level = CONTENT_TEXT.newSetLevelRequired
  if (Object.keys(localErrors).length > 0 || !skill.value) return
  emit('submit', {
    skill: skill.value,
    title: trimmedTitle,
    level: level.value,
    instructions: instructions.value.trim(),
    addQuestion: addQuestion.value,
  })
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="content-new-set-dialog">
    <div
      class="dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="content-new-set-title"
    >
      <h2 id="content-new-set-title" class="dialog-title">
        {{ CONTENT_TEXT.newSetDialogTitle }}
      </h2>
      <p class="dialog-description">{{ CONTENT_TEXT.newSetDialogDescription }}</p>

      <div class="dialog-grid">
        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('skill')) }">
          <label class="app-field__label" :for="skillId">
            {{ CONTENT_TEXT.newSetSkillLabel }}
            <span aria-hidden="true">*</span>
          </label>
          <select
            :id="skillId"
            v-model="skill"
            class="app-field__input"
            name="skill"
            data-testid="new-set-skill-select"
            @change="clearError('skill')"
          >
            <option value="">{{ CONTENT_TEXT.newSetSkillPlaceholder }}</option>
            <option v-for="item in CONTENT_SKILLS" :key="item" :value="item">
              {{ CONTENT_SKILL_LABELS[item] }}
            </option>
          </select>
          <p
            v-if="fieldError('skill')"
            class="app-field__error"
            role="alert"
            data-testid="new-set-skill-error"
          >
            {{ fieldError('skill') }}
          </p>
        </div>

        <div class="dialog-field">
          <label class="app-field__label" :for="levelId">
            {{ CONTENT_TEXT.newSetLevelLabel }}
          </label>
          <select
            :id="levelId"
            v-model="level"
            class="app-field__input"
            name="level"
            data-testid="new-set-level-select"
          >
            <option v-for="item in CONTENT_LEVELS" :key="item" :value="item">{{ item }}</option>
          </select>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('title')) }">
        <label class="app-field__label" :for="titleId">
          {{ CONTENT_TEXT.newSetTitleLabel }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="titleId"
          v-model="title"
          class="app-field__input"
          type="text"
          name="title"
          :maxlength="ADMIN_QUESTION_SET_TITLE_MAX_LENGTH"
          :placeholder="CONTENT_TEXT.newSetTitlePlaceholder"
          data-testid="new-set-title-input"
          @input="clearError('title')"
        />
        <p
          v-if="fieldError('title')"
          class="app-field__error"
          role="alert"
          data-testid="new-set-title-error"
        >
          {{ fieldError('title') }}
        </p>
      </div>

      <div class="dialog-field">
        <label class="app-field__label" :for="instructionsId">
          {{ CONTENT_TEXT.newSetInstructionsLabel }}
        </label>
        <textarea
          :id="instructionsId"
          v-model="instructions"
          class="app-field__input dialog-textarea"
          name="instructions"
          rows="3"
          :placeholder="CONTENT_TEXT.newSetInstructionsPlaceholder"
          data-testid="new-set-instructions-input"
        ></textarea>
      </div>

      <label class="dialog-check">
        <input
          :id="addQuestionId"
          v-model="addQuestion"
          type="checkbox"
          data-testid="new-set-add-question-checkbox"
        />
        <span>{{ CONTENT_TEXT.newSetAddQuestionLabel }}</span>
      </label>

      <p v-if="error" class="dialog-alert" role="alert" data-testid="new-set-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="new-set-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ CONTENT_TEXT.confirmCancel }}
        </AppButton>
        <AppButton type="button" data-testid="new-set-submit" :loading="loading" @click="onSubmit">
          {{ CONTENT_TEXT.newSetCreate }}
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
  padding: var(--space-4);
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: var(--space-3);
  width: min(100%, 32rem);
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
}

.dialog-textarea {
  min-height: 5rem;
  resize: vertical;
}

.dialog-check {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
  font-size: 0.92rem;
  font-weight: 600;
  cursor: pointer;
}

.dialog-check input {
  accent-color: var(--color-primary);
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

@media (max-width: 520px) {
  .dialog-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
