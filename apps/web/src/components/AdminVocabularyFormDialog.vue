<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type { AdminVocabularyWord, VocabularyLevel } from '../api/types'
import {
  ADMIN_VOCAB_EXAMPLE_MAX_LENGTH,
  ADMIN_VOCAB_MEANING_CN_MAX_LENGTH,
  ADMIN_VOCAB_MEANING_EN_MAX_LENGTH,
  ADMIN_VOCAB_PHONETIC_MAX_LENGTH,
  ADMIN_VOCAB_POS_MAX_LENGTH,
  ADMIN_VOCAB_TAGS_MAX_LENGTH,
  ADMIN_VOCAB_TEXT,
  ADMIN_VOCAB_WORD_MAX_LENGTH,
  VOCAB_LEVELS,
  type VocabularyFormValue,
} from '../constants/vocabularyAdmin'
import AppButton from './AppButton.vue'

const props = withDefaults(
  defineProps<{
    open: boolean
    mode?: 'create' | 'edit'
    initial?: Partial<AdminVocabularyWord> | null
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
  submit: [value: VocabularyFormValue]
}>()

const wordId = useId()
const phoneticId = useId()
const posId = useId()
const meaningCnId = useId()
const meaningEnId = useId()
const exampleId = useId()
const exampleTranslationId = useId()
const tagsId = useId()
const levelId = useId()

const word = ref('')
const phonetic = ref('')
const partOfSpeech = ref('')
const meaningCn = ref('')
const meaningEn = ref('')
const exampleSentence = ref('')
const exampleTranslation = ref('')
const tags = ref('')
const level = ref<VocabularyLevel | ''>('')
const localErrors = reactive<Record<string, string>>({})

const dialogTitle = computed(() =>
  props.mode === 'edit' ? ADMIN_VOCAB_TEXT.editDialogTitle : ADMIN_VOCAB_TEXT.createDialogTitle,
)
const dialogDescription = computed(() =>
  props.mode === 'edit'
    ? ADMIN_VOCAB_TEXT.editDialogDescription
    : ADMIN_VOCAB_TEXT.createDialogDescription,
)

function fieldError(field: string): string {
  const local = localErrors[field]
  if (local) return local
  return props.fieldErrors[field] ?? ''
}

const wordError = computed(() => fieldError('word'))
const phoneticError = computed(() => fieldError('phonetic'))
const posError = computed(() => fieldError('partOfSpeech'))
const meaningCnError = computed(() => fieldError('meaningCn'))
const meaningEnError = computed(() => fieldError('meaningEn'))
const exampleError = computed(() => fieldError('exampleSentence'))
const exampleTranslationError = computed(() => fieldError('exampleTranslation'))
const tagsError = computed(() => fieldError('tags'))

watch(
  () => props.open,
  (open) => {
    if (!open) return
    const initial = props.initial
    word.value = initial?.word ?? ''
    phonetic.value = initial?.phonetic ?? ''
    partOfSpeech.value = initial?.partOfSpeech ?? ''
    meaningCn.value = initial?.meaningCn ?? ''
    meaningEn.value = initial?.meaningEn ?? ''
    exampleSentence.value = initial?.exampleSentence ?? ''
    exampleTranslation.value = initial?.exampleTranslation ?? ''
    tags.value = initial?.tags ?? ''
    level.value = initial?.level ?? ''
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
)

function clearError(field: string): void {
  delete localErrors[field]
}

function onSubmit(): void {
  if (props.loading) return
  for (const key of Object.keys(localErrors)) delete localErrors[key]

  const trimmedWord = word.value.trim()
  if (!trimmedWord) localErrors.word = ADMIN_VOCAB_TEXT.wordRequired
  else if (trimmedWord.length > ADMIN_VOCAB_WORD_MAX_LENGTH) {
    localErrors.word = ADMIN_VOCAB_TEXT.wordTooLong
  }
  const trimmedMeaningCn = meaningCn.value.trim()
  if (!trimmedMeaningCn) localErrors.meaningCn = ADMIN_VOCAB_TEXT.meaningCnRequired
  else if (trimmedMeaningCn.length > ADMIN_VOCAB_MEANING_CN_MAX_LENGTH) {
    localErrors.meaningCn = ADMIN_VOCAB_TEXT.meaningCnTooLong
  }
  const trimmedPhonetic = phonetic.value.trim()
  if (trimmedPhonetic.length > ADMIN_VOCAB_PHONETIC_MAX_LENGTH) {
    localErrors.phonetic = ADMIN_VOCAB_TEXT.phoneticTooLong
  }
  const trimmedPos = partOfSpeech.value.trim()
  if (trimmedPos.length > ADMIN_VOCAB_POS_MAX_LENGTH) {
    localErrors.partOfSpeech = ADMIN_VOCAB_TEXT.posTooLong
  }
  const trimmedMeaningEn = meaningEn.value.trim()
  if (trimmedMeaningEn.length > ADMIN_VOCAB_MEANING_EN_MAX_LENGTH) {
    localErrors.meaningEn = ADMIN_VOCAB_TEXT.meaningEnTooLong
  }
  const trimmedExample = exampleSentence.value.trim()
  if (trimmedExample.length > ADMIN_VOCAB_EXAMPLE_MAX_LENGTH) {
    localErrors.exampleSentence = ADMIN_VOCAB_TEXT.exampleTooLong
  }
  const trimmedExampleTranslation = exampleTranslation.value.trim()
  if (trimmedExampleTranslation.length > ADMIN_VOCAB_EXAMPLE_MAX_LENGTH) {
    localErrors.exampleTranslation = ADMIN_VOCAB_TEXT.exampleTranslationTooLong
  }
  const trimmedTags = tags.value.trim()
  if (trimmedTags.length > ADMIN_VOCAB_TAGS_MAX_LENGTH) {
    localErrors.tags = ADMIN_VOCAB_TEXT.tagsTooLong
  }
  if (
    localErrors.word ||
    localErrors.meaningCn ||
    localErrors.phonetic ||
    localErrors.partOfSpeech ||
    localErrors.meaningEn ||
    localErrors.exampleSentence ||
    localErrors.exampleTranslation ||
    localErrors.tags
  ) {
    return
  }
  if (!trimmedWord || !trimmedMeaningCn) return

  emit('submit', {
    word: trimmedWord,
    phonetic: trimmedPhonetic,
    partOfSpeech: trimmedPos,
    meaningCn: trimmedMeaningCn,
    meaningEn: trimmedMeaningEn,
    exampleSentence: trimmedExample,
    exampleTranslation: trimmedExampleTranslation,
    tags: trimmedTags,
    level: level.value,
  })
}
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="vocab-form-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="vocab-form-title">
      <h2 id="vocab-form-title" class="dialog-title">{{ dialogTitle }}</h2>
      <p class="dialog-description">{{ dialogDescription }}</p>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(wordError) }">
        <label class="app-field__label" :for="wordId">
          {{ ADMIN_VOCAB_TEXT.formWord }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="wordId"
          v-model="word"
          class="app-field__input"
          type="text"
          name="word"
          :maxlength="ADMIN_VOCAB_WORD_MAX_LENGTH"
          :aria-invalid="Boolean(wordError)"
          :placeholder="ADMIN_VOCAB_TEXT.formWordPlaceholder"
          data-testid="vocab-word-input"
          @input="clearError('word')"
        />
        <p v-if="wordError" class="app-field__error" role="alert" data-testid="vocab-word-error">
          {{ wordError }}
        </p>
      </div>

      <div class="dialog-grid">
        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(phoneticError) }">
          <label class="app-field__label" :for="phoneticId">
            {{ ADMIN_VOCAB_TEXT.formPhonetic }}
          </label>
          <input
            :id="phoneticId"
            v-model="phonetic"
            class="app-field__input"
            type="text"
            name="phonetic"
            :maxlength="ADMIN_VOCAB_PHONETIC_MAX_LENGTH"
            :aria-invalid="Boolean(phoneticError)"
            :placeholder="ADMIN_VOCAB_TEXT.formPhoneticPlaceholder"
            data-testid="vocab-phonetic-input"
            @input="clearError('phonetic')"
          />
          <p
            v-if="phoneticError"
            class="app-field__error"
            role="alert"
            data-testid="vocab-phonetic-error"
          >
            {{ phoneticError }}
          </p>
        </div>

        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(posError) }">
          <label class="app-field__label" :for="posId">
            {{ ADMIN_VOCAB_TEXT.formPos }}
          </label>
          <input
            :id="posId"
            v-model="partOfSpeech"
            class="app-field__input"
            type="text"
            name="partOfSpeech"
            :maxlength="ADMIN_VOCAB_POS_MAX_LENGTH"
            :aria-invalid="Boolean(posError)"
            :placeholder="ADMIN_VOCAB_TEXT.formPosPlaceholder"
            data-testid="vocab-pos-input"
            @input="clearError('partOfSpeech')"
          />
          <p v-if="posError" class="app-field__error" role="alert" data-testid="vocab-pos-error">
            {{ posError }}
          </p>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(meaningCnError) }">
        <label class="app-field__label" :for="meaningCnId">
          {{ ADMIN_VOCAB_TEXT.formMeaningCn }}
          <span aria-hidden="true">*</span>
        </label>
        <input
          :id="meaningCnId"
          v-model="meaningCn"
          class="app-field__input"
          type="text"
          name="meaningCn"
          :maxlength="ADMIN_VOCAB_MEANING_CN_MAX_LENGTH"
          :aria-invalid="Boolean(meaningCnError)"
          :placeholder="ADMIN_VOCAB_TEXT.formMeaningCnPlaceholder"
          data-testid="vocab-meaning-cn-input"
          @input="clearError('meaningCn')"
        />
        <p
          v-if="meaningCnError"
          class="app-field__error"
          role="alert"
          data-testid="vocab-meaning-cn-error"
        >
          {{ meaningCnError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(meaningEnError) }">
        <label class="app-field__label" :for="meaningEnId">
          {{ ADMIN_VOCAB_TEXT.formMeaningEn }}
        </label>
        <input
          :id="meaningEnId"
          v-model="meaningEn"
          class="app-field__input"
          type="text"
          name="meaningEn"
          :maxlength="ADMIN_VOCAB_MEANING_EN_MAX_LENGTH"
          :aria-invalid="Boolean(meaningEnError)"
          :placeholder="ADMIN_VOCAB_TEXT.formMeaningEnPlaceholder"
          data-testid="vocab-meaning-en-input"
          @input="clearError('meaningEn')"
        />
        <p
          v-if="meaningEnError"
          class="app-field__error"
          role="alert"
          data-testid="vocab-meaning-en-error"
        >
          {{ meaningEnError }}
        </p>
      </div>

      <div class="dialog-grid">
        <div class="dialog-field">
          <label class="app-field__label" :for="levelId">
            {{ ADMIN_VOCAB_TEXT.formLevel }}
          </label>
          <select
            :id="levelId"
            v-model="level"
            class="app-field__input"
            name="level"
            data-testid="vocab-level-select"
          >
            <option value="">{{ ADMIN_VOCAB_TEXT.formLevelUnset }}</option>
            <option v-for="item in VOCAB_LEVELS" :key="item" :value="item">{{ item }}</option>
          </select>
        </div>

        <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(tagsError) }">
          <label class="app-field__label" :for="tagsId">
            {{ ADMIN_VOCAB_TEXT.formTags }}
          </label>
          <input
            :id="tagsId"
            v-model="tags"
            class="app-field__input"
            type="text"
            name="tags"
            :maxlength="ADMIN_VOCAB_TAGS_MAX_LENGTH"
            :aria-invalid="Boolean(tagsError)"
            :placeholder="ADMIN_VOCAB_TEXT.formTagsPlaceholder"
            data-testid="vocab-tags-input"
            @input="clearError('tags')"
          />
          <p v-if="tagsError" class="app-field__error" role="alert" data-testid="vocab-tags-error">
            {{ tagsError }}
          </p>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(exampleError) }">
        <label class="app-field__label" :for="exampleId">
          {{ ADMIN_VOCAB_TEXT.formExample }}
        </label>
        <textarea
          :id="exampleId"
          v-model="exampleSentence"
          class="app-field__input dialog-textarea"
          name="exampleSentence"
          rows="2"
          :maxlength="ADMIN_VOCAB_EXAMPLE_MAX_LENGTH"
          :aria-invalid="Boolean(exampleError)"
          :placeholder="ADMIN_VOCAB_TEXT.formExamplePlaceholder"
          data-testid="vocab-example-input"
          @input="clearError('exampleSentence')"
        />
        <p
          v-if="exampleError"
          class="app-field__error"
          role="alert"
          data-testid="vocab-example-error"
        >
          {{ exampleError }}
        </p>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(exampleTranslationError) }">
        <label class="app-field__label" :for="exampleTranslationId">
          {{ ADMIN_VOCAB_TEXT.formExampleTranslation }}
        </label>
        <textarea
          :id="exampleTranslationId"
          v-model="exampleTranslation"
          class="app-field__input dialog-textarea"
          name="exampleTranslation"
          rows="2"
          :maxlength="ADMIN_VOCAB_EXAMPLE_MAX_LENGTH"
          :aria-invalid="Boolean(exampleTranslationError)"
          :placeholder="ADMIN_VOCAB_TEXT.formExampleTranslationPlaceholder"
          data-testid="vocab-example-translation-input"
          @input="clearError('exampleTranslation')"
        />
        <p
          v-if="exampleTranslationError"
          class="app-field__error"
          role="alert"
          data-testid="vocab-example-translation-error"
        >
          {{ exampleTranslationError }}
        </p>
      </div>

      <p v-if="error" class="form-alert" role="alert" data-testid="vocab-form-error">
        {{ error }}
      </p>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="vocab-form-cancel"
          :disabled="loading"
          @click="emit('close')"
        >
          {{ ADMIN_VOCAB_TEXT.formCancel }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="vocab-form-submit"
          :loading="loading"
          @click="onSubmit"
        >
          {{
            mode === 'edit' ? ADMIN_VOCAB_TEXT.formSubmitEdit : ADMIN_VOCAB_TEXT.formSubmitCreate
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
  width: min(100%, 36rem);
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
  min-height: 3.5rem;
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
