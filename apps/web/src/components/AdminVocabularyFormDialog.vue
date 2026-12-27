<script setup lang="ts">
import { computed, reactive, ref, useId, watch } from 'vue'

import type { AdminVocabularyBookRef, AdminVocabularyWord, VocabularyLevel } from '../api/types'
import {
  ADMIN_VOCAB_EXAMPLE_MAX_LENGTH,
  ADMIN_VOCAB_MEANING_CN_MAX_LENGTH,
  ADMIN_VOCAB_MEANING_EN_MAX_LENGTH,
  ADMIN_VOCAB_PHONETIC_MAX_LENGTH,
  ADMIN_VOCAB_POS_MAX_LENGTH,
  ADMIN_VOCAB_TAG_NAME_MAX_LENGTH,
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
    /** 管理员已维护的标签名，点一下即可加到单词上。 */
    availableTags?: string[]
    /** 管理员已维护的词书，点一下即可把单词加入该词书。 */
    availableBooks?: AdminVocabularyBookRef[]
  }>(),
  {
    mode: 'create',
    initial: null,
    loading: false,
    error: '',
    fieldErrors: () => ({}),
    availableTags: () => [],
    availableBooks: () => [],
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
const booksId = useId()
const levelId = useId()

const word = ref('')
const phonetic = ref('')
const partOfSpeech = ref('')
const meaningCn = ref('')
const meaningEn = ref('')
const exampleSentence = ref('')
const exampleTranslation = ref('')
/** 已选标签名；新建标签直接加到这里，保存时后端会自动创建。 */
const selectedTagNames = ref<string[]>([])
const newTagName = ref('')
/** 已选词书 id；提交时随单词一起保存，决定这个词会出现在哪些词书里。 */
const selectedBookIds = ref<string[]>([])
const level = ref<VocabularyLevel | ''>('')
const localErrors = reactive<Record<string, string>>({})

/** 没被选中的已有标签，避免在「已有标签」里重复出现。 */
const unselectedTags = computed(() =>
  props.availableTags.filter((name) => !selectedTagNames.value.includes(name)),
)

const selectedBooks = computed(() =>
  selectedBookIds.value
    .map((bookId) => props.availableBooks.find((book) => book.bookId === bookId))
    .filter((book): book is AdminVocabularyBookRef => Boolean(book)),
)

const unselectedBooks = computed(() =>
  props.availableBooks.filter((book) => !selectedBookIds.value.includes(book.bookId)),
)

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
const tagsError = computed(() => fieldError('tagNames'))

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
    selectedTagNames.value = [...(initial?.tagNames ?? [])]
    selectedBookIds.value = (initial?.books ?? []).map((book) => book.bookId)
    newTagName.value = ''
    level.value = initial?.level ?? ''
    for (const key of Object.keys(localErrors)) delete localErrors[key]
  },
  { immediate: true },
)

function addExistingTag(name: string): void {
  if (!selectedTagNames.value.includes(name)) selectedTagNames.value.push(name)
  clearError('tagNames')
}

function removeTag(name: string): void {
  selectedTagNames.value = selectedTagNames.value.filter((entry) => entry !== name)
}

function addNewTag(): void {
  const name = newTagName.value.trim()
  if (!name) return
  if (name.length > ADMIN_VOCAB_TAG_NAME_MAX_LENGTH) {
    localErrors.tagNames = ADMIN_VOCAB_TEXT.tagNameTooLong
    return
  }
  if (!selectedTagNames.value.includes(name)) selectedTagNames.value.push(name)
  newTagName.value = ''
  clearError('tagNames')
}

function clearError(field: string): void {
  delete localErrors[field]
}

function addBook(bookId: string): void {
  if (!selectedBookIds.value.includes(bookId)) selectedBookIds.value.push(bookId)
  clearError('bookIds')
}

function removeBook(bookId: string): void {
  selectedBookIds.value = selectedBookIds.value.filter((entry) => entry !== bookId)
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
  const trimmedTags = newTagName.value.trim()
  if (trimmedTags.length > ADMIN_VOCAB_TAG_NAME_MAX_LENGTH) {
    localErrors.tagNames = ADMIN_VOCAB_TEXT.tagNameTooLong
  }
  if (
    localErrors.word ||
    localErrors.meaningCn ||
    localErrors.phonetic ||
    localErrors.partOfSpeech ||
    localErrors.meaningEn ||
    localErrors.exampleSentence ||
    localErrors.exampleTranslation ||
    localErrors.tagNames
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
    tagNames: [...selectedTagNames.value],
    bookIds: [...selectedBookIds.value],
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
      </div>

      <div class="dialog-field">
        <span class="app-field__label" :id="booksId">{{ ADMIN_VOCAB_TEXT.formBooks }}</span>
        <div
          v-if="availableBooks.length === 0"
          class="book-editor__empty"
          data-testid="vocab-books-empty"
        >
          {{ ADMIN_VOCAB_TEXT.formBooksEmpty }}
        </div>
        <div v-else class="tag-editor" role="group" :aria-labelledby="booksId">
          <div v-if="selectedBooks.length > 0" class="tag-editor__group">
            <span class="tag-editor__group-label">{{ ADMIN_VOCAB_TEXT.formBooksSelected }}</span>
            <div class="tag-editor__chips">
              <button
                v-for="book in selectedBooks"
                :key="book.bookId"
                type="button"
                class="tag-chip tag-chip--selected"
                :aria-label="`${ADMIN_VOCAB_TEXT.formBooksRemove} ${book.name}`"
                :data-testid="`vocab-selected-book-${book.bookId}`"
                @click="removeBook(book.bookId)"
              >
                {{ book.name }} <span aria-hidden="true">×</span>
              </button>
            </div>
          </div>

          <div v-if="unselectedBooks.length > 0" class="tag-editor__group">
            <span class="tag-editor__group-label">{{ ADMIN_VOCAB_TEXT.formBooksAvailable }}</span>
            <div class="tag-editor__chips">
              <button
                v-for="book in unselectedBooks"
                :key="book.bookId"
                type="button"
                class="tag-chip"
                :data-testid="`vocab-available-book-${book.bookId}`"
                @click="addBook(book.bookId)"
              >
                {{ book.name }}
              </button>
            </div>
          </div>
        </div>
      </div>

      <div class="dialog-field" :class="{ 'app-field--invalid': Boolean(tagsError) }">
        <label class="app-field__label" :for="tagsId">{{ ADMIN_VOCAB_TEXT.formTags }}</label>
        <div class="tag-editor">
          <div class="tag-editor__row">
            <input
              :id="tagsId"
              v-model="newTagName"
              class="app-field__input"
              type="text"
              name="newTag"
              :maxlength="ADMIN_VOCAB_TAG_NAME_MAX_LENGTH"
              :placeholder="ADMIN_VOCAB_TEXT.formTagsPlaceholder"
              data-testid="vocab-new-tag-input"
              @input="clearError('tagNames')"
              @keyup.enter.prevent="addNewTag"
            />
            <AppButton
              type="button"
              variant="secondary"
              class="tag-editor__add"
              data-testid="vocab-new-tag-add"
              @click="addNewTag"
            >
              {{ ADMIN_VOCAB_TEXT.formTagsAdd }}
            </AppButton>
          </div>

          <div v-if="selectedTagNames.length > 0" class="tag-editor__group">
            <span class="tag-editor__group-label">{{ ADMIN_VOCAB_TEXT.formTagsSelected }}</span>
            <div class="tag-editor__chips">
              <button
                v-for="name in selectedTagNames"
                :key="name"
                type="button"
                class="tag-chip tag-chip--selected"
                :aria-label="`${ADMIN_VOCAB_TEXT.formTagsRemove} ${name}`"
                :data-testid="`vocab-selected-tag-${name}`"
                @click="removeTag(name)"
              >
                {{ name }} <span aria-hidden="true">×</span>
              </button>
            </div>
          </div>

          <div v-if="unselectedTags.length > 0" class="tag-editor__group">
            <span class="tag-editor__group-label">{{ ADMIN_VOCAB_TEXT.formTagsAvailable }}</span>
            <div class="tag-editor__chips">
              <button
                v-for="name in unselectedTags"
                :key="name"
                type="button"
                class="tag-chip"
                :data-testid="`vocab-available-tag-${name}`"
                @click="addExistingTag(name)"
              >
                {{ name }}
              </button>
            </div>
          </div>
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

.tag-editor {
  display: grid;
  gap: 0.6rem;
}

.book-editor__empty {
  padding: 0.55rem 0.7rem;
  color: var(--color-text-subtle);
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  font-size: 0.84rem;
}

.tag-editor__row {
  display: flex;
  gap: 0.5rem;
}

.tag-editor__add {
  flex: 0 0 auto;
  width: auto;
  padding: 0.5rem 1rem;
}

.tag-editor__group {
  display: grid;
  gap: 0.35rem;
}

.tag-editor__group-label {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.tag-editor__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
}

.tag-chip {
  padding: 0.25rem 0.7rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.tag-chip:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.tag-chip--selected {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

@media (max-width: 560px) {
  .dialog-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
