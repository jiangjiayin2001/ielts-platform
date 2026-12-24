<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type { AdminPaperDetail, ExamModule, PaperLicenseStatus } from '../api/types'
import {
  ADMIN_PAPER_DESCRIPTION_MAX_LENGTH,
  ADMIN_PAPER_LICENSE_STATUSES,
  ADMIN_PAPER_LICENSE_STATUS_LABELS,
  ADMIN_PAPER_MODULES,
  ADMIN_PAPER_MODULE_LABELS,
  ADMIN_PAPER_SOURCE_MAX_LENGTH,
  ADMIN_PAPER_TEXT,
  ADMIN_PAPER_TITLE_MAX_LENGTH,
  type AdminPaperFormValue,
} from '../constants/papersAdmin'
import AppButton from './AppButton.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    mode?: 'create' | 'edit'
    initial?: Partial<AdminPaperDetail> | null
    loading?: boolean
    error?: string
    fieldErrors?: Record<string, string>
  }>(),
  {
    mode: 'create',
    initial: null,
    loading: false,
    error: '',
    fieldErrors: () => ({}),
  },
)

const emit = defineEmits<{
  close: []
  submit: [value: AdminPaperFormValue]
}>()

const titleId = useId()
const sourceId = useId()
const moduleId = useId()
const licenseId = useId()
const descriptionId = useId()

const title = ref('')
const sourceLabel = ref('')
const moduleValue = ref<ExamModule | ''>('')
const licenseStatus = ref<PaperLicenseStatus>('UNRATED')
const description = ref('')
const localErrors = reactive<Record<string, string>>({})

const dialogTitle = computed(() =>
  props.mode === 'edit' ? ADMIN_PAPER_TEXT.editDialogTitle : ADMIN_PAPER_TEXT.createDialogTitle,
)
const dialogDescription = computed(() =>
  props.mode === 'edit'
    ? ADMIN_PAPER_TEXT.editDialogDescription
    : ADMIN_PAPER_TEXT.createDialogDescription,
)

function fieldError(field: string): string {
  const local = localErrors[field]
  if (local) return local
  return props.fieldErrors[field] ?? ''
}

const titleError = computed(() => fieldError('title'))
const sourceError = computed(() => fieldError('sourceLabel'))
const moduleError = computed(() => fieldError('module'))
const licenseError = computed(() => fieldError('licenseStatus'))
const descriptionError = computed(() => fieldError('description'))

watch(
  () => props.open,
  (open) => {
    if (!open) return
    const initial = props.initial
    title.value = initial?.title ?? ''
    sourceLabel.value = initial?.sourceLabel ?? ''
    moduleValue.value = initial?.module ?? ''
    licenseStatus.value = initial?.licenseStatus ?? 'UNRATED'
    description.value = initial?.description ?? ''
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
)

function clearError(field: string): void {
  delete localErrors[field]
}

function onSubmit(): void {
  if (props.loading) return
  for (const key of Object.keys(localErrors)) delete localErrors[key]

  const trimmedTitle = title.value.trim()
  if (!trimmedTitle) localErrors.title = ADMIN_PAPER_TEXT.titleRequired
  else if (trimmedTitle.length > ADMIN_PAPER_TITLE_MAX_LENGTH) {
    localErrors.title = ADMIN_PAPER_TEXT.titleTooLong
  }
  const trimmedSource = sourceLabel.value.trim()
  if (trimmedSource.length > ADMIN_PAPER_SOURCE_MAX_LENGTH) {
    localErrors.sourceLabel = ADMIN_PAPER_TEXT.sourceTooLong
  }
  if (!moduleValue.value) localErrors.module = ADMIN_PAPER_TEXT.moduleRequired
  const trimmedDescription = description.value.trim()
  if (trimmedDescription.length > ADMIN_PAPER_DESCRIPTION_MAX_LENGTH) {
    localErrors.description = ADMIN_PAPER_TEXT.descriptionTooLong
  }
  if (
    localErrors.title ||
    localErrors.sourceLabel ||
    localErrors.module ||
    localErrors.description
  ) {
    return
  }
  if (!trimmedTitle || !moduleValue.value) return

  emit('submit', {
    title: trimmedTitle,
    module: moduleValue.value,
    licenseStatus: licenseStatus.value,
    sourceLabel: trimmedSource,
    description: trimmedDescription,
  })
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="paper-form-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="paper-form-title">
      <h2 id="paper-form-title" class="dialog-title">{{ dialogTitle }}</h2>
      <p class="dialog-description">{{ dialogDescription }}</p>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(titleError) }">
        <label class="app-field__label" :for="titleId">
          {{ ADMIN_PAPER_TEXT.formTitle }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="titleId"
          v-model="title"
          class="app-field__input"
          type="text"
          name="title"
          :maxlength="ADMIN_PAPER_TITLE_MAX_LENGTH"
          :aria-invalid="Boolean(titleError)"
          :placeholder="ADMIN_PAPER_TEXT.formTitlePlaceholder"
          data-testid="paper-title-input"
          @input="clearError('title')"
        />
        <p v-if="titleError" class="app-field__error" role="alert" data-testid="paper-title-error">
          {{ titleError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(sourceError) }">
        <label class="app-field__label" :for="sourceId">
          {{ ADMIN_PAPER_TEXT.formSource }}
        </label>
        <input
          :id="sourceId"
          v-model="sourceLabel"
          class="app-field__input"
          type="text"
          name="sourceLabel"
          :maxlength="ADMIN_PAPER_SOURCE_MAX_LENGTH"
          :aria-invalid="Boolean(sourceError)"
          :placeholder="ADMIN_PAPER_TEXT.formSourcePlaceholder"
          data-testid="paper-source-input"
          @input="clearError('sourceLabel')"
        />
        <p
          v-if="sourceError"
          class="app-field__error"
          role="alert"
          data-testid="paper-source-error"
        >
          {{ sourceError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(moduleError) }">
        <label class="app-field__label" :for="moduleId">
          {{ ADMIN_PAPER_TEXT.formModule }}
          <span aria-hidden="true">*</span>
        </label>
        <select
          :id="moduleId"
          v-model="moduleValue"
          class="app-field__input"
          name="module"
          :aria-invalid="Boolean(moduleError)"
          data-testid="paper-module-select"
          @change="clearError('module')"
        >
          <option value="">{{ ADMIN_PAPER_TEXT.formModulePlaceholder }}</option>
          <option v-for="item in ADMIN_PAPER_MODULES" :key="item" :value="item">
            {{ ADMIN_PAPER_MODULE_LABELS[item] }}
          </option>
        </select>
        <p
          v-if="moduleError"
          class="app-field__error"
          role="alert"
          data-testid="paper-module-error"
        >
          {{ moduleError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(licenseError) }">
        <label class="app-field__label" :for="licenseId">
          {{ ADMIN_PAPER_TEXT.formLicense }}
        </label>
        <select
          :id="licenseId"
          v-model="licenseStatus"
          class="app-field__input"
          name="licenseStatus"
          :aria-invalid="Boolean(licenseError)"
          data-testid="paper-license-select"
          @change="clearError('licenseStatus')"
        >
          <option v-for="item in ADMIN_PAPER_LICENSE_STATUSES" :key="item" :value="item">
            {{ ADMIN_PAPER_LICENSE_STATUS_LABELS[item] }}
          </option>
        </select>
        <p
          v-if="licenseError"
          class="app-field__error"
          role="alert"
          data-testid="paper-license-error"
        >
          {{ licenseError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(descriptionError) }">
        <label class="app-field__label" :for="descriptionId">
          {{ ADMIN_PAPER_TEXT.formDescription }}
        </label>
        <textarea
          :id="descriptionId"
          v-model="description"
          class="app-field__input dialog-textarea"
          name="description"
          rows="3"
          :maxlength="ADMIN_PAPER_DESCRIPTION_MAX_LENGTH"
          :aria-invalid="Boolean(descriptionError)"
          :placeholder="ADMIN_PAPER_TEXT.formDescriptionPlaceholder"
          data-testid="paper-description-input"
          @input="clearError('description')"
        />
        <p
          v-if="descriptionError"
          class="app-field__error"
          role="alert"
          data-testid="paper-description-error"
        >
          {{ descriptionError }}
        </p>
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="paper-form-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="paper-form-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ ADMIN_PAPER_TEXT.formCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="paper-form-submit"
          :loading="loading"
          @click="onSubmit"
        >
          {{
            mode === 'edit' ? ADMIN_PAPER_TEXT.formSubmitEdit : ADMIN_PAPER_TEXT.formSubmitCreate
          }}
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
  gap: 0.9rem;
  width: min(100%, 32rem);
  max-height: 90vh;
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

.dialog-textarea {
  min-height: 5rem;
  resize: vertical;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.35rem;
}
</style>
