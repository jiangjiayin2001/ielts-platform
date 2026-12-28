<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type { AdminVocabularyBook, VocabularyExamType } from '../api/types'
import {
  ADMIN_BOOK_DESCRIPTION_MAX_LENGTH,
  ADMIN_BOOK_EXAM_TYPES,
  ADMIN_BOOK_LEVEL_MAX_LENGTH,
  ADMIN_BOOK_LEVEL_SUGGESTIONS,
  ADMIN_BOOK_NAME_MAX_LENGTH,
  ADMIN_BOOK_SOURCE_MAX_LENGTH,
  ADMIN_VOCAB_TEXT,
  type VocabularyBookFormValue,
} from '../constants/vocabularyAdmin'
import AppButton from './AppButton.vue'

/**
 * 新建 / 编辑词书的表单弹窗。词书是可维护的数据：名称、难度、来源、简介都能在这里改，
 * 保存后学员端的词书选择页立即可见。
 */
const props = withDefaults(
  defineProps<{
    open: boolean
    mode?: 'create' | 'edit'
    initial?: Partial<AdminVocabularyBook> | null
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
  submit: [value: VocabularyBookFormValue]
}>()

const nameId = useId()
const examTypeId = useId()
const levelId = useId()
const sourceId = useId()
const descriptionId = useId()

const name = ref('')
const examType = ref<VocabularyExamType>('IELTS')
const level = ref('')
const source = ref('')
const description = ref('')
const localErrors = reactive<Record<string, string>>({})

const dialogTitle = computed(() =>
  props.mode === 'edit'
    ? ADMIN_VOCAB_TEXT.bookDialogEditTitle
    : ADMIN_VOCAB_TEXT.bookDialogCreateTitle,
)

function fieldError(field: string): string {
  const local = localErrors[field]
  if (local) return local
  return props.fieldErrors[field] ?? ''
}

const nameError = computed(() => fieldError('name'))
const levelError = computed(() => fieldError('level'))
const sourceError = computed(() => fieldError('source'))
const descriptionError = computed(() => fieldError('description'))

watch(
  () => props.open,
  (open) => {
    if (!open) return
    const initial = props.initial
    name.value = initial?.name ?? ''
    examType.value = initial?.examType ?? 'IELTS'
    level.value = initial?.level ?? ''
    source.value = initial?.source ?? ''
    description.value = initial?.description ?? ''
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
  { immediate: true },
)

function clearError(field: string): void {
  delete localErrors[field]
}

function onSubmit(): void {
  if (props.loading) return
  for (const key of Object.keys(localErrors)) delete localErrors[key]

  const trimmedName = name.value.trim()
  if (!trimmedName) localErrors.name = ADMIN_VOCAB_TEXT.bookNameRequired
  else if (trimmedName.length > ADMIN_BOOK_NAME_MAX_LENGTH) {
    localErrors.name = ADMIN_VOCAB_TEXT.bookNameTooLong
  }
  const trimmedLevel = level.value.trim()
  if (trimmedLevel.length > ADMIN_BOOK_LEVEL_MAX_LENGTH) {
    localErrors.level = ADMIN_VOCAB_TEXT.bookLevelTooLong
  }
  const trimmedSource = source.value.trim()
  if (trimmedSource.length > ADMIN_BOOK_SOURCE_MAX_LENGTH) {
    localErrors.source = ADMIN_VOCAB_TEXT.bookSourceTooLong
  }
  const trimmedDescription = description.value.trim()
  if (trimmedDescription.length > ADMIN_BOOK_DESCRIPTION_MAX_LENGTH) {
    localErrors.description = ADMIN_VOCAB_TEXT.bookDescriptionTooLong
  }
  if (localErrors.name || localErrors.level || localErrors.source || localErrors.description) {
    return
  }
  if (!trimmedName) return

  emit('submit', {
    name: trimmedName,
    examType: examType.value,
    level: trimmedLevel,
    source: trimmedSource,
    description: trimmedDescription,
  })
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="book-form-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="book-form-title">
      <h2 id="book-form-title" class="dialog-title">{{ dialogTitle }}</h2>
      <p class="dialog-description">{{ ADMIN_VOCAB_TEXT.bookDialogDescription }}</p>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(nameError) }">
        <label class="app-field__label" :for="nameId">
          {{ ADMIN_VOCAB_TEXT.formBookName }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="nameId"
          v-model="name"
          class="app-field__input"
          type="text"
          name="name"
          :maxlength="ADMIN_BOOK_NAME_MAX_LENGTH"
          :aria-invalid="Boolean(nameError)"
          :placeholder="ADMIN_VOCAB_TEXT.formBookNamePlaceholder"
          data-testid="book-name-input"
          @input="clearError('name')"
        />
        <p v-if="nameError" class="app-field__error" role="alert" data-testid="book-name-error">
          {{ nameError }}
        </p>
      </div>

      <div class="dialog-grid">
        <div class="dialog-field">
          <label class="app-field__label" :for="examTypeId">
            {{ ADMIN_VOCAB_TEXT.formBookExamType }}
          </label>
          <select
            :id="examTypeId"
            v-model="examType"
            class="app-field__input"
            name="examType"
            data-testid="book-exam-type-select"
          >
            <option v-for="item in ADMIN_BOOK_EXAM_TYPES" :key="item" :value="item">
              {{ item }}
            </option>
          </select>
        </div>

        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(levelError) }">
          <label class="app-field__label" :for="levelId">
            {{ ADMIN_VOCAB_TEXT.formBookLevel }}
          </label>
          <input
            :id="levelId"
            v-model="level"
            class="app-field__input"
            type="text"
            name="level"
            list="book-level-suggestions"
            :maxlength="ADMIN_BOOK_LEVEL_MAX_LENGTH"
            :aria-invalid="Boolean(levelError)"
            :placeholder="ADMIN_VOCAB_TEXT.formBookLevelPlaceholder"
            data-testid="book-level-input"
            @input="clearError('level')"
          />
          <datalist id="book-level-suggestions">
            <option v-for="item in ADMIN_BOOK_LEVEL_SUGGESTIONS" :key="item" :value="item" />
          </datalist>
          <p v-if="levelError" class="app-field__error" role="alert" data-testid="book-level-error">
            {{ levelError }}
          </p>
        </div>

        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(sourceError) }">
          <label class="app-field__label" :for="sourceId">
            {{ ADMIN_VOCAB_TEXT.formBookSource }}
          </label>
          <input
            :id="sourceId"
            v-model="source"
            class="app-field__input"
            type="text"
            name="source"
            :maxlength="ADMIN_BOOK_SOURCE_MAX_LENGTH"
            :aria-invalid="Boolean(sourceError)"
            :placeholder="ADMIN_VOCAB_TEXT.formBookSourcePlaceholder"
            data-testid="book-source-input"
            @input="clearError('source')"
          />
          <p
            v-if="sourceError"
            class="app-field__error"
            role="alert"
            data-testid="book-source-error"
          >
            {{ sourceError }}
          </p>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(descriptionError) }">
        <label class="app-field__label" :for="descriptionId">
          {{ ADMIN_VOCAB_TEXT.formBookDescription }}
        </label>
        <textarea
          :id="descriptionId"
          v-model="description"
          class="app-field__input dialog-textarea"
          name="description"
          rows="3"
          :maxlength="ADMIN_BOOK_DESCRIPTION_MAX_LENGTH"
          :aria-invalid="Boolean(descriptionError)"
          :placeholder="ADMIN_VOCAB_TEXT.formBookDescriptionPlaceholder"
          data-testid="book-description-input"
          @input="clearError('description')"
        />
        <p
          v-if="descriptionError"
          class="app-field__error"
          role="alert"
          data-testid="book-description-error"
        >
          {{ descriptionError }}
        </p>
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="book-form-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="book-form-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ ADMIN_VOCAB_TEXT.formCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="book-form-submit"
          :loading="loading"
          @click="onSubmit"
        >
          {{
            mode === 'edit'
              ? ADMIN_VOCAB_TEXT.formBookSubmitEdit
              : ADMIN_VOCAB_TEXT.formBookSubmitCreate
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
  gap: 0.85rem;
  width: min(100%, 34rem);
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

.dialog-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}

.dialog-field {
  display: grid;
  gap: 0.4rem;
}

.dialog-textarea {
  min-height: 4.5rem;
  resize: vertical;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 0.35rem;
}

@media (max-width: 560px) {
  .dialog-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
