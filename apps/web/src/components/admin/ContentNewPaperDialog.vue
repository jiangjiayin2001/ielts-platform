<script setup lang="ts">
import { reactive, ref, useId, watch } from 'vue'

import type { AdminQuestionSetDifficulty, ExamModule } from '../../api/types'
import {
  CONTENT_DIFFICULTIES,
  CONTENT_DIFFICULTY_LABELS,
  CONTENT_PAPER_MODULE_LABELS,
  CONTENT_PAPER_MODULES,
  CONTENT_TEXT,
  type NewPaperFormValue,
} from '../../constants/contentAdmin'
import {
  ADMIN_PAPER_SOURCE_MAX_LENGTH,
  ADMIN_PAPER_TITLE_MAX_LENGTH,
} from '../../constants/papersAdmin'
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
  submit: [value: NewPaperFormValue]
}>()

const titleId = useId()
const moduleId = useId()
const sourceId = useId()
const difficultyId = useId()

const title = ref('')
const moduleValue = ref<ExamModule | ''>('')
const sourceLabel = ref('')
const difficulty = ref<AdminQuestionSetDifficulty | ''>('MEDIUM')
const localErrors = reactive<Record<string, string>>({})

watch(
  () => props.open,
  (open) => {
    if (!open) return
    title.value = ''
    moduleValue.value = ''
    sourceLabel.value = ''
    difficulty.value = 'MEDIUM'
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
  if (!trimmedTitle) localErrors.title = CONTENT_TEXT.titleRequired
  else if (trimmedTitle.length > ADMIN_PAPER_TITLE_MAX_LENGTH) {
    localErrors.title = CONTENT_TEXT.titleTooLong
  }
  if (!moduleValue.value) localErrors.module = CONTENT_TEXT.newPaperModuleRequired
  if (Object.keys(localErrors).length > 0 || !moduleValue.value) return
  emit('submit', {
    title: trimmedTitle,
    module: moduleValue.value,
    sourceLabel: sourceLabel.value.trim().slice(0, ADMIN_PAPER_SOURCE_MAX_LENGTH),
    difficulty: difficulty.value,
  })
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="content-new-paper-dialog">
    <div
      class="dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="content-new-paper-title"
    >
      <h2 id="content-new-paper-title" class="dialog-title">
        {{ CONTENT_TEXT.newPaperDialogTitle }}
      </h2>
      <p class="dialog-description">{{ CONTENT_TEXT.newPaperDialogDescription }}</p>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('title')) }">
        <label class="app-field__label" :for="titleId">
          {{ CONTENT_TEXT.newPaperTitleLabel }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="titleId"
          v-model="title"
          class="app-field__input"
          type="text"
          name="title"
          :maxlength="ADMIN_PAPER_TITLE_MAX_LENGTH"
          :placeholder="CONTENT_TEXT.newPaperTitlePlaceholder"
          data-testid="new-paper-title-input"
          @input="clearError('title')"
        />
        <p
          v-if="fieldError('title')"
          class="app-field__error"
          role="alert"
          data-testid="new-paper-title-error"
        >
          {{ fieldError('title') }}
        </p>
      </div>

      <div class="dialog-grid">
        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(fieldError('module')) }">
          <label class="app-field__label" :for="moduleId">
            {{ CONTENT_TEXT.newPaperModuleLabel }}
            <span aria-hidden="true">*</span>
          </label>
          <select
            :id="moduleId"
            v-model="moduleValue"
            class="app-field__input"
            name="module"
            data-testid="new-paper-module-select"
            @change="clearError('module')"
          >
            <option value="">{{ CONTENT_TEXT.newPaperModulePlaceholder }}</option>
            <option v-for="item in CONTENT_PAPER_MODULES" :key="item" :value="item">
              {{ CONTENT_PAPER_MODULE_LABELS[item] }}
            </option>
          </select>
          <p
            v-if="fieldError('module')"
            class="app-field__error"
            role="alert"
            data-testid="new-paper-module-error"
          >
            {{ fieldError('module') }}
          </p>
        </div>

        <div class="dialog-field">
          <label class="app-field__label" :for="sourceId">
            {{ CONTENT_TEXT.newPaperSourceLabel }}
          </label>
          <input
            :id="sourceId"
            v-model="sourceLabel"
            class="app-field__input"
            type="text"
            name="sourceLabel"
            :maxlength="ADMIN_PAPER_SOURCE_MAX_LENGTH"
            :placeholder="CONTENT_TEXT.newPaperSourcePlaceholder"
            data-testid="new-paper-source-input"
          />
        </div>
      </div>

      <div class="dialog-field">
        <label class="app-field__label" :for="difficultyId">
          {{ CONTENT_TEXT.newPaperDifficultyLabel }}
        </label>
        <select
          :id="difficultyId"
          v-model="difficulty"
          class="app-field__input"
          name="difficulty"
          data-testid="new-paper-difficulty-select"
        >
          <option value="">{{ CONTENT_TEXT.newPaperDifficultyPlaceholder }}</option>
          <option v-for="item in CONTENT_DIFFICULTIES" :key="item" :value="item">
            {{ CONTENT_DIFFICULTY_LABELS[item] }}
          </option>
        </select>
        <p class="app-field__hint">{{ CONTENT_TEXT.newPaperDifficultyNote }}</p>
      </div>

      <p v-if="error" class="dialog-alert" role="alert" data-testid="new-paper-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="new-paper-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ CONTENT_TEXT.confirmCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="new-paper-submit"
          :loading="loading"
          @click="onSubmit"
        >
          {{ CONTENT_TEXT.newPaperCreate }}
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
  width: min(100%, 30rem);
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
