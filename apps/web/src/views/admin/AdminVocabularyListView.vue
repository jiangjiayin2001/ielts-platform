<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'

import { ApiClientError } from '../../api/http'
import type {
  AdminVocabularyBook,
  AdminVocabularyTag,
  AdminVocabularyWord,
  CreateAdminVocabularyWordRequest,
  PageMeta,
  UpdateAdminVocabularyWordRequest,
  VocabularyLevel,
} from '../../api/types'
import {
  createAdminVocabularyBook,
  createAdminVocabularyWord,
  deleteAdminVocabularyBook,
  deleteAdminVocabularyWord,
  importAdminVocabularyWords,
  listAdminVocabulary,
  listAdminVocabularyBooks,
  listAdminVocabularyTags,
  updateAdminVocabularyBook,
  updateAdminVocabularyWord,
} from '../../api/vocabulary'
import AdminVocabularyBookFormDialog from '../../components/AdminVocabularyBookFormDialog.vue'
import AdminVocabularyFormDialog from '../../components/AdminVocabularyFormDialog.vue'
import AdminVocabularyImportDialog from '../../components/AdminVocabularyImportDialog.vue'
import AdminVocabularyTagDialog from '../../components/AdminVocabularyTagDialog.vue'
import AppButton from '../../components/AppButton.vue'
import AppConfirmDialog from '../../components/AppConfirmDialog.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import {
  ADMIN_VOCAB_EXAMPLE_MAX_LENGTH,
  ADMIN_VOCAB_IMPORT_MAX_WORDS,
  ADMIN_VOCAB_LIMIT_OPTIONS,
  ADMIN_VOCAB_MEANING_CN_MAX_LENGTH,
  ADMIN_VOCAB_SEARCH_DEBOUNCE_MS,
  ADMIN_VOCAB_TEXT,
  ADMIN_VOCAB_WORD_MAX_LENGTH,
  DEFAULT_ADMIN_VOCAB_LIMIT,
  VOCAB_LEVELS,
  vocabularyLevelLabel,
  type VocabularyBookFormValue,
  type VocabularyFormValue,
} from '../../constants/vocabularyAdmin'

interface ParsedWordsResult {
  words: CreateAdminVocabularyWordRequest[]
  error: string
}

const items = ref<AdminVocabularyWord[]>([])
const pageMeta = ref<PageMeta>({
  page: 0,
  size: DEFAULT_ADMIN_VOCAB_LIMIT,
  totalElements: 0,
  totalPages: 0,
})
const page = ref(0)
const limit = ref<number>(DEFAULT_ADMIN_VOCAB_LIMIT)

const levelFilter = ref<VocabularyLevel | ''>('')
const bookFilter = ref('')
const keywordInput = ref('')
const keyword = ref('')

const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const formOpen = ref(false)
const formMode = ref<'create' | 'edit'>('create')
const editingWord = ref<AdminVocabularyWord | null>(null)
const formLoading = ref(false)
const formError = ref('')
const formFieldErrors = ref<Record<string, string>>({})

const deleteTarget = ref<AdminVocabularyWord | null>(null)
const deleting = ref(false)
const deleteError = ref('')

const importOpen = ref(false)
const importLoading = ref(false)
const importError = ref('')

/** 标签字典与词书：标签给单词编辑和筛选用，词书可在下方新建、编辑、删除。 */
const tags = ref<AdminVocabularyTag[]>([])
const books = ref<AdminVocabularyBook[]>([])
const tagDialogOpen = ref(false)

/** 词书新建 / 编辑弹窗状态。 */
const bookFormOpen = ref(false)
const bookFormMode = ref<'create' | 'edit'>('create')
const editingBook = ref<AdminVocabularyBook | null>(null)
const bookFormLoading = ref(false)
const bookFormError = ref('')
const bookFormFieldErrors = ref<Record<string, string>>({})
const bookDeleteTarget = ref<AdminVocabularyBook | null>(null)
const bookDeleting = ref(false)

let latestRequestId = 0
let filterTimer: ReturnType<typeof setTimeout> | null = null

const tagNames = computed(() => tags.value.map((tag) => tag.name))

const bookRefs = computed(() =>
  books.value.map((book) => ({ bookId: book.bookId, name: book.name })),
)

const hasNextPage = computed(() => page.value + 1 < pageMeta.value.totalPages)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function describeImportError(error: unknown): string {
  if (error instanceof ApiClientError) {
    if (error.code === ERROR_CODES.VALIDATION_ERROR) {
      const fieldErrors = mapFieldErrors(error.details)
      const firstFieldMessage = Object.values(fieldErrors)[0]
      if (firstFieldMessage) return `${error.message}：${firstFieldMessage}`
    }
    return error.message
  }
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

async function loadWords(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await listAdminVocabulary({
      keyword: keyword.value || undefined,
      level: levelFilter.value || undefined,
      bookId: bookFilter.value || undefined,
      page: page.value,
      pageSize: limit.value,
    })
    if (requestId !== latestRequestId) return
    items.value = data.items ?? []
    pageMeta.value = data.page ?? {
      page: 0,
      size: limit.value,
      totalElements: 0,
      totalPages: 0,
    }
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

async function loadCatalog(): Promise<void> {
  try {
    const [tagData, bookData] = await Promise.all([
      listAdminVocabularyTags(),
      listAdminVocabularyBooks(),
    ])
    tags.value = tagData.items ?? []
    books.value = bookData.items ?? []
  } catch {
    // 标签/词书加载失败不影响单词列表，下次操作会重试。
  }
}

function openTagDialog(): void {
  tagDialogOpen.value = true
}

async function onTagsChanged(): Promise<void> {
  await loadCatalog()
  await loadWords()
}

function onBookFilterChange(): void {
  page.value = 0
  void loadWords()
}

// --- 词书管理 ---

function openCreateBook(): void {
  bookFormMode.value = 'create'
  editingBook.value = null
  bookFormError.value = ''
  bookFormFieldErrors.value = {}
  bookFormOpen.value = true
}

function openEditBook(book: AdminVocabularyBook): void {
  bookFormMode.value = 'edit'
  editingBook.value = book
  bookFormError.value = ''
  bookFormFieldErrors.value = {}
  bookFormOpen.value = true
}

function closeBookForm(): void {
  if (bookFormLoading.value) return
  bookFormOpen.value = false
  bookFormError.value = ''
  bookFormFieldErrors.value = {}
}

function buildCreateBookPayload(value: VocabularyBookFormValue) {
  return {
    name: value.name,
    description: value.description || null,
    examType: value.examType,
    level: value.level || null,
    source: value.source || null,
  }
}

/** 编辑时空串表示清空该字段；省略的字段后端保持原值。 */
function buildUpdateBookPayload(value: VocabularyBookFormValue) {
  return {
    name: value.name,
    description: value.description,
    examType: value.examType,
    level: value.level,
    source: value.source,
  }
}

async function submitBook(value: VocabularyBookFormValue): Promise<void> {
  if (bookFormLoading.value) return
  bookFormLoading.value = true
  bookFormError.value = ''
  bookFormFieldErrors.value = {}
  try {
    if (bookFormMode.value === 'edit' && editingBook.value) {
      await updateAdminVocabularyBook(editingBook.value.bookId, buildUpdateBookPayload(value))
      bookFormOpen.value = false
      setNotice(ADMIN_VOCAB_TEXT.booksUpdatedNotice, 'success')
    } else {
      await createAdminVocabularyBook(buildCreateBookPayload(value))
      bookFormOpen.value = false
      setNotice(ADMIN_VOCAB_TEXT.booksCreatedNotice, 'success')
    }
    await loadCatalog()
    await loadWords()
  } catch (error) {
    bookFormError.value = toErrorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      bookFormFieldErrors.value = mapFieldErrors(error.details)
    }
  } finally {
    bookFormLoading.value = false
  }
}

function openDeleteBook(book: AdminVocabularyBook): void {
  bookDeleteTarget.value = book
}

function closeDeleteBook(): void {
  if (bookDeleting.value) return
  bookDeleteTarget.value = null
}

async function confirmDeleteBook(): Promise<void> {
  const target = bookDeleteTarget.value
  if (!target || bookDeleting.value) return
  bookDeleting.value = true
  try {
    await deleteAdminVocabularyBook(target.bookId)
    bookDeleteTarget.value = null
    if (bookFilter.value === target.bookId) bookFilter.value = ''
    setNotice(ADMIN_VOCAB_TEXT.booksDeletedNotice, 'success')
    await loadCatalog()
    await loadWords()
  } catch (error) {
    bookDeleteTarget.value = null
    setNotice(toErrorMessage(error), 'error')
  } finally {
    bookDeleting.value = false
  }
}

function clearFilterTimer(): void {
  if (filterTimer !== null) {
    clearTimeout(filterTimer)
    filterTimer = null
  }
}

function applyKeywordFilter(): void {
  clearFilterTimer()
  const nextKeyword = keywordInput.value.trim()
  if (keyword.value === nextKeyword) return
  keyword.value = nextKeyword
  page.value = 0
  void loadWords()
}

function scheduleKeywordFilter(): void {
  clearFilterTimer()
  filterTimer = setTimeout(applyKeywordFilter, ADMIN_VOCAB_SEARCH_DEBOUNCE_MS)
}

function onLevelChange(): void {
  page.value = 0
  void loadWords()
}

function onLimitChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isInteger(value) || value < 1) return
  limit.value = value
  page.value = 0
  void loadWords()
}

function goPrevPage(): void {
  if (page.value <= 0 || isLoading.value) return
  page.value -= 1
  void loadWords()
}

function goNextPage(): void {
  if (!hasNextPage.value || isLoading.value) return
  page.value += 1
  void loadWords()
}

function openCreateDialog(): void {
  formMode.value = 'create'
  editingWord.value = null
  formError.value = ''
  formFieldErrors.value = {}
  formOpen.value = true
}

function openEditDialog(word: AdminVocabularyWord): void {
  formMode.value = 'edit'
  editingWord.value = word
  formError.value = ''
  formFieldErrors.value = {}
  formOpen.value = true
}

function closeFormDialog(): void {
  if (formLoading.value) return
  formOpen.value = false
  formError.value = ''
  formFieldErrors.value = {}
}

function buildPayload(value: VocabularyFormValue): CreateAdminVocabularyWordRequest {
  return {
    word: value.word,
    phonetic: value.phonetic,
    partOfSpeech: value.partOfSpeech,
    meaningCn: value.meaningCn,
    meaningEn: value.meaningEn,
    exampleSentence: value.exampleSentence,
    exampleTranslation: value.exampleTranslation,
    tagNames: value.tagNames,
    bookIds: value.bookIds,
    level: value.level === '' ? null : value.level,
  }
}

function buildUpdatePayload(value: VocabularyFormValue): UpdateAdminVocabularyWordRequest {
  return {
    word: value.word,
    phonetic: value.phonetic,
    partOfSpeech: value.partOfSpeech,
    meaningCn: value.meaningCn,
    meaningEn: value.meaningEn,
    exampleSentence: value.exampleSentence,
    exampleTranslation: value.exampleTranslation,
    tagNames: value.tagNames,
    bookIds: value.bookIds,
    // 空等级以空串提交，后端据此清空等级列；省略或 null 会保留原值。
    level: value.level,
  }
}

async function submitForm(value: VocabularyFormValue): Promise<void> {
  if (formLoading.value) return
  formLoading.value = true
  formError.value = ''
  formFieldErrors.value = {}
  try {
    if (formMode.value === 'edit' && editingWord.value) {
      await updateAdminVocabularyWord(editingWord.value.wordId, buildUpdatePayload(value))
      formOpen.value = false
      setNotice(ADMIN_VOCAB_TEXT.updatedNotice, 'success')
    } else {
      await createAdminVocabularyWord(buildPayload(value))
      formOpen.value = false
      setNotice(ADMIN_VOCAB_TEXT.createdNotice, 'success')
    }
    await loadWords()
  } catch (error) {
    formError.value = toErrorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      formFieldErrors.value = mapFieldErrors(error.details)
    }
  } finally {
    formLoading.value = false
  }
}

function openDeleteDialog(word: AdminVocabularyWord): void {
  deleteError.value = ''
  deleteTarget.value = word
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
    await deleteAdminVocabularyWord(target.wordId)
    deleteTarget.value = null
    setNotice(ADMIN_VOCAB_TEXT.deletedNotice, 'success')
    await loadWords()
  } catch (error) {
    deleteError.value = toErrorMessage(error)
  } finally {
    deleting.value = false
  }
}

function openImportDialog(): void {
  importError.value = ''
  importOpen.value = true
}

function closeImportDialog(): void {
  if (importLoading.value) return
  importOpen.value = false
  importError.value = ''
}

function readOptionalText(record: Record<string, unknown>, field: string): string | null {
  const value = record[field]
  return typeof value === 'string' ? value.trim() : null
}

/** 导入的 tags 既接受 ["环境","写作"] 也接受 "环境,写作"。 */
function readTagNames(record: Record<string, unknown>): string[] {
  const value = record.tagNames ?? record.tags
  if (Array.isArray(value)) {
    return value
      .filter((entry): entry is string => typeof entry === 'string')
      .map((entry) => entry.trim())
      .filter((entry) => entry.length > 0)
  }
  if (typeof value === 'string') {
    return value
      .split(/[,，]/)
      .map((entry) => entry.trim())
      .filter((entry) => entry.length > 0)
  }
  return []
}

function parseWords(raw: string): ParsedWordsResult {
  const trimmed = raw.trim()
  if (!trimmed) {
    return { words: [], error: ADMIN_VOCAB_TEXT.importEmpty }
  }
  let parsed: unknown
  try {
    parsed = JSON.parse(trimmed)
  } catch {
    return { words: [], error: ADMIN_VOCAB_TEXT.importInvalidJson }
  }
  if (!Array.isArray(parsed)) {
    return { words: [], error: ADMIN_VOCAB_TEXT.importNotArray }
  }
  if (parsed.length === 0) {
    return { words: [], error: ADMIN_VOCAB_TEXT.importEmpty }
  }
  if (parsed.length > ADMIN_VOCAB_IMPORT_MAX_WORDS) {
    return { words: [], error: ADMIN_VOCAB_TEXT.importTooMany }
  }
  const words: CreateAdminVocabularyWordRequest[] = []
  for (const [index, entry] of parsed.entries()) {
    const prefix = ADMIN_VOCAB_TEXT.importRowPrefix(index + 1)
    if (typeof entry !== 'object' || entry === null || Array.isArray(entry)) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.importEntryNotObject}` }
    }
    const record = entry as Record<string, unknown>
    const word = typeof record.word === 'string' ? record.word.trim() : ''
    if (!word) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.importWordMissing}` }
    }
    if (word.length > ADMIN_VOCAB_WORD_MAX_LENGTH) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.importWordTooLong}` }
    }
    const meaningCn = typeof record.meaningCn === 'string' ? record.meaningCn.trim() : ''
    if (!meaningCn) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.importMeaningMissing}` }
    }
    if (meaningCn.length > ADMIN_VOCAB_MEANING_CN_MAX_LENGTH) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.importMeaningTooLong}` }
    }
    const exampleSentence = readOptionalText(record, 'exampleSentence')
    if (exampleSentence !== null && exampleSentence.length > ADMIN_VOCAB_EXAMPLE_MAX_LENGTH) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.exampleTooLong}` }
    }
    const exampleTranslation = readOptionalText(record, 'exampleTranslation')
    if (exampleTranslation !== null && exampleTranslation.length > ADMIN_VOCAB_EXAMPLE_MAX_LENGTH) {
      return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.exampleTranslationTooLong}` }
    }
    const levelValue = readOptionalText(record, 'level')
    let level: VocabularyLevel | null = null
    if (levelValue) {
      if (!(VOCAB_LEVELS as readonly string[]).includes(levelValue)) {
        return { words: [], error: `${prefix}${ADMIN_VOCAB_TEXT.importLevelInvalid}` }
      }
      level = levelValue as VocabularyLevel
    }
    words.push({
      word,
      meaningCn,
      phonetic: readOptionalText(record, 'phonetic'),
      partOfSpeech: readOptionalText(record, 'partOfSpeech'),
      meaningEn: readOptionalText(record, 'meaningEn'),
      exampleSentence,
      exampleTranslation,
      tagNames: readTagNames(record),
      level,
    })
  }
  return { words, error: '' }
}

async function submitImport(raw: string): Promise<void> {
  if (importLoading.value) return
  const result = parseWords(raw)
  if (result.error) {
    importError.value = result.error
    return
  }
  importError.value = ''
  importLoading.value = true
  try {
    const imported = await importAdminVocabularyWords(result.words)
    importOpen.value = false
    setNotice(ADMIN_VOCAB_TEXT.importResult(imported.imported, imported.skipped), 'success')
    await loadWords()
  } catch (error) {
    importError.value = describeImportError(error)
  } finally {
    importLoading.value = false
  }
}

onBeforeUnmount(clearFilterTimer)
void loadCatalog()
void loadWords()
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">管理后台</p>
        <h1 class="auth-title">{{ ADMIN_VOCAB_TEXT.pageTitle }}</h1>
        <p class="admin-page__subtitle">{{ ADMIN_VOCAB_TEXT.pageSubtitle }}</p>
      </div>
    </header>

    <div
      v-if="notice"
      class="page-notice"
      :class="`page-notice--${noticeKind}`"
      :role="noticeKind === 'error' ? 'alert' : 'status'"
      data-testid="vocab-notice"
    >
      <span>{{ notice }}</span>
    </div>

    <section class="admin-card" aria-label="单词筛选与操作">
      <div class="admin-toolbar">
        <label class="toolbar-field toolbar-field--book">
          <span class="app-field__label">{{ ADMIN_VOCAB_TEXT.bookFilterLabel }}</span>
          <select
            v-model="bookFilter"
            class="app-field__input"
            name="bookFilter"
            data-testid="vocab-book-filter"
            @change="onBookFilterChange"
          >
            <option value="">{{ ADMIN_VOCAB_TEXT.bookFilterAll }}</option>
            <option v-for="book in books" :key="book.bookId" :value="book.bookId">
              {{ book.name }}
            </option>
          </select>
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_VOCAB_TEXT.levelLabel }}</span>
          <select
            v-model="levelFilter"
            class="app-field__input"
            name="level"
            data-testid="vocab-level-filter"
            @change="onLevelChange"
          >
            <option value="">{{ ADMIN_VOCAB_TEXT.filterAll }}</option>
            <option v-for="item in VOCAB_LEVELS" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>

        <label class="toolbar-field">
          <span class="app-field__label">{{ ADMIN_VOCAB_TEXT.keywordLabel }}</span>
          <input
            v-model="keywordInput"
            class="app-field__input"
            type="search"
            name="keyword"
            maxlength="100"
            :placeholder="ADMIN_VOCAB_TEXT.keywordPlaceholder"
            data-testid="vocab-keyword-input"
            @input="scheduleKeywordFilter"
            @keyup.enter="applyKeywordFilter"
          />
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_VOCAB_TEXT.pageSizeLabel }}</span>
          <select
            class="app-field__input"
            name="pageSize"
            data-testid="vocab-page-size"
            :value="limit"
            @change="onLimitChange"
          >
            <option v-for="size in ADMIN_VOCAB_LIMIT_OPTIONS" :key="size" :value="size">
              {{ ADMIN_VOCAB_TEXT.pageSizeOption(size) }}
            </option>
          </select>
        </label>

        <div class="toolbar-actions">
          <AppButton
            type="button"
            variant="secondary"
            class="toolbar-button"
            data-testid="manage-tags-button"
            @click="openTagDialog"
          >
            {{ ADMIN_VOCAB_TEXT.tagsManageButton }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="toolbar-button"
            data-testid="import-vocab-button"
            @click="openImportDialog"
          >
            {{ ADMIN_VOCAB_TEXT.importButton }}
          </AppButton>
          <AppButton
            type="button"
            class="toolbar-button"
            data-testid="create-vocab-button"
            @click="openCreateDialog"
          >
            {{ ADMIN_VOCAB_TEXT.createButton }}
          </AppButton>
        </div>
      </div>
    </section>

    <section class="admin-card" aria-label="词书">
      <div class="books-head">
        <div>
          <h2 class="books-title">{{ ADMIN_VOCAB_TEXT.booksTitle }}</h2>
          <p class="books-subtitle">{{ ADMIN_VOCAB_TEXT.booksSubtitle }}</p>
        </div>
        <AppButton
          type="button"
          variant="secondary"
          class="toolbar-button"
          data-testid="create-book-button"
          @click="openCreateBook"
        >
          {{ ADMIN_VOCAB_TEXT.booksCreateButton }}
        </AppButton>
      </div>
      <p v-if="books.length === 0" class="books-empty" data-testid="book-empty">
        {{ ADMIN_VOCAB_TEXT.booksEmpty }}
      </p>
      <ul v-else class="book-grid" data-testid="book-list">
        <li
          v-for="book in books"
          :key="book.bookId"
          class="book-card"
          :data-testid="`book-card-${book.bookId}`"
        >
          <div class="book-card__head">
            <h3 class="book-card__name">{{ book.name }}</h3>
            <span v-if="book.builtIn" class="book-card__badge">
              {{ ADMIN_VOCAB_TEXT.booksBuiltIn }}
            </span>
          </div>
          <div class="book-card__meta">
            <span class="book-card__count">
              {{ ADMIN_VOCAB_TEXT.booksWordCount(book.wordCount) }}
            </span>
            <span class="book-card__level">
              {{ book.level || ADMIN_VOCAB_TEXT.booksLevelUnset }}
            </span>
          </div>
          <p v-if="book.description" class="book-card__desc">{{ book.description }}</p>
          <p v-if="book.source" class="book-card__source">
            {{ ADMIN_VOCAB_TEXT.booksSourceLabel(book.source) }}
          </p>
          <div class="book-card__actions">
            <button
              type="button"
              class="table-action"
              data-testid="edit-book-button"
              @click="openEditBook(book)"
            >
              {{ ADMIN_VOCAB_TEXT.booksEditButton }}
            </button>
            <button
              type="button"
              class="table-action table-action--danger"
              data-testid="delete-book-button"
              @click="openDeleteBook(book)"
            >
              {{ ADMIN_VOCAB_TEXT.booksDeleteButton }}
            </button>
          </div>
        </li>
      </ul>
    </section>

    <section class="admin-card" aria-label="单词列表">
      <div v-if="isLoading" class="state-block" role="status" data-testid="vocab-loading">
        {{ ADMIN_VOCAB_TEXT.loading }}
      </div>

      <div
        v-else-if="loadError"
        class="state-block state-block--error"
        role="alert"
        data-testid="vocab-list-error"
      >
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="vocab-list-retry"
          @click="loadWords"
        >
          {{ ADMIN_VOCAB_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="vocab-empty">
        <p class="state-block__text">{{ ADMIN_VOCAB_TEXT.empty }}</p>
        <AppButton
          type="button"
          class="inline-button"
          data-testid="empty-create-vocab-button"
          @click="openCreateDialog"
        >
          {{ ADMIN_VOCAB_TEXT.createButton }}
        </AppButton>
      </div>

      <template v-else>
        <p class="list-summary" data-testid="vocab-total">
          {{ ADMIN_VOCAB_TEXT.totalPrefix }} {{ pageMeta.totalElements }}
          {{ ADMIN_VOCAB_TEXT.totalSuffix }}
        </p>
        <div class="table-wrapper">
          <table class="data-table" data-testid="vocab-table">
            <thead>
              <tr>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tableWord }}</th>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tablePhonetic }}</th>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tablePos }}</th>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tableMeaningCn }}</th>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tableLevel }}</th>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tableBooks }}</th>
                <th scope="col">{{ ADMIN_VOCAB_TEXT.tableTags }}</th>
                <th scope="col" class="col-actions">{{ ADMIN_VOCAB_TEXT.tableActions }}</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in items"
                :key="item.wordId"
                data-testid="vocab-row"
                :data-word-id="item.wordId"
              >
                <td data-testid="cell-word">{{ item.word }}</td>
                <td data-testid="cell-phonetic">
                  {{ item.phonetic || ADMIN_VOCAB_TEXT.emptyCell }}
                </td>
                <td data-testid="cell-pos">
                  {{ item.partOfSpeech || ADMIN_VOCAB_TEXT.emptyCell }}
                </td>
                <td data-testid="cell-meaning-cn">{{ item.meaningCn }}</td>
                <td data-testid="cell-level">{{ vocabularyLevelLabel(item.level) }}</td>
                <td data-testid="cell-books">
                  <div v-if="item.books?.length" class="book-chips">
                    <span
                      v-for="book in item.books"
                      :key="book.bookId"
                      class="book-chip"
                      data-testid="cell-book-chip"
                    >
                      {{ book.name }}
                    </span>
                  </div>
                  <template v-else>{{ ADMIN_VOCAB_TEXT.emptyCell }}</template>
                </td>
                <td data-testid="cell-tags">
                  {{
                    item.tagNames?.length ? item.tagNames.join('、') : ADMIN_VOCAB_TEXT.emptyCell
                  }}
                </td>
                <td class="col-actions">
                  <div class="row-actions">
                    <button
                      type="button"
                      class="table-action"
                      data-testid="edit-vocab-button"
                      @click="openEditDialog(item)"
                    >
                      {{ ADMIN_VOCAB_TEXT.editButton }}
                    </button>
                    <button
                      type="button"
                      class="table-action table-action--danger"
                      data-testid="delete-vocab-button"
                      @click="openDeleteDialog(item)"
                    >
                      {{ ADMIN_VOCAB_TEXT.deleteButton }}
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>

      <div v-if="pageMeta.totalPages > 1" class="pager" data-testid="vocab-pager">
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="vocab-prev-page"
          :disabled="page <= 0 || isLoading"
          @click="goPrevPage"
        >
          {{ ADMIN_VOCAB_TEXT.prevPage }}
        </AppButton>
        <span class="pager__label">
          {{ ADMIN_VOCAB_TEXT.pageLabel(page + 1, pageMeta.totalPages) }}
        </span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="vocab-next-page"
          :disabled="!hasNextPage || isLoading"
          @click="goNextPage"
        >
          {{ ADMIN_VOCAB_TEXT.nextPage }}
        </AppButton>
      </div>
    </section>

    <AdminVocabularyFormDialog
      :open="formOpen"
      :mode="formMode"
      :initial="editingWord"
      :loading="formLoading"
      :error="formError"
      :field-errors="formFieldErrors"
      :available-tags="tagNames"
      :available-books="bookRefs"
      @close="closeFormDialog"
      @submit="submitForm"
    />

    <AdminVocabularyTagDialog
      :open="tagDialogOpen"
      @close="tagDialogOpen = false"
      @changed="onTagsChanged"
    />

    <AdminVocabularyBookFormDialog
      :open="bookFormOpen"
      :mode="bookFormMode"
      :initial="editingBook"
      :loading="bookFormLoading"
      :error="bookFormError"
      :field-errors="bookFormFieldErrors"
      @close="closeBookForm"
      @submit="submitBook"
    />

    <AppConfirmDialog
      :open="bookDeleteTarget !== null"
      :title="ADMIN_VOCAB_TEXT.confirmDeleteBookTitle(bookDeleteTarget?.name ?? '')"
      :description="ADMIN_VOCAB_TEXT.confirmDeleteBookDescription"
      :confirm-text="ADMIN_VOCAB_TEXT.booksDeleteButton"
      :cancel-text="ADMIN_VOCAB_TEXT.confirmDeleteCancel"
      :loading="bookDeleting"
      @confirm="confirmDeleteBook"
      @cancel="closeDeleteBook"
    />

    <AdminVocabularyImportDialog
      :open="importOpen"
      :loading="importLoading"
      :error="importError"
      @close="closeImportDialog"
      @submit="submitImport"
    />

    <AppConfirmDialog
      :open="deleteTarget !== null"
      :title="ADMIN_VOCAB_TEXT.confirmDeleteTitle"
      :description="ADMIN_VOCAB_TEXT.confirmDeleteDescription"
      :confirm-text="ADMIN_VOCAB_TEXT.confirmDeleteOk"
      :cancel-text="ADMIN_VOCAB_TEXT.confirmDeleteCancel"
      :loading="deleting"
      @confirm="confirmDelete"
      @cancel="closeDeleteDialog"
    />

    <p v-if="deleteError" class="form-alert" role="alert" data-testid="delete-vocab-error">
      {{ deleteError }}
    </p>
  </main>
</template>

<style scoped>
.admin-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 76rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.admin-page__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: flex-end;
  justify-content: space-between;
}

.admin-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.admin-card {
  min-width: 0;
  max-width: 100%;
  padding: clamp(1rem, 2.5vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.admin-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 0.85rem;
  align-items: flex-end;
}

.toolbar-field {
  display: grid;
  flex: 1 1 12rem;
  gap: 0.4rem;
}

.toolbar-field--narrow {
  flex: 0 0 9.5rem;
}

.toolbar-field--book {
  flex: 0 0 15rem;
}

.toolbar-actions {
  display: flex;
  flex: 0 0 auto;
  gap: 0.6rem;
}

.toolbar-button,
.inline-button {
  width: auto;
  padding: 0.55rem 1.15rem;
}

.page-notice {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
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

.state-block {
  display: grid;
  gap: 0.9rem;
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.state-block--error {
  color: var(--color-danger);
}

.state-block__text {
  margin: 0;
}

.list-summary {
  margin: 0 0 0.75rem;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.table-wrapper {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
}

.data-table {
  width: 100%;
  min-width: 1080px;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.93rem;
}

.data-table th,
.data-table td {
  padding: 0.75rem 0.6rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  white-space: nowrap;
}

.data-table th {
  color: var(--color-text-subtle);
  font-size: 0.85rem;
  font-weight: 600;
}

.data-table th.col-actions,
.data-table td.col-actions {
  position: sticky;
  right: 0;
  background: var(--color-surface);
  border-left: 1px solid var(--color-border);
  box-shadow: -6px 0 10px -8px rgba(15, 23, 42, 0.35);
}

.data-table th.col-actions {
  z-index: 2;
}

.data-table td.col-actions {
  z-index: 1;
}

.row-actions {
  display: flex;
  gap: 0.65rem;
  align-items: center;
}

.table-action {
  padding: 0;
  background: transparent;
  border: 0;
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.table-action--danger {
  color: var(--color-danger);
}

.pager {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  justify-content: flex-end;
  margin-top: 0.9rem;
}

.pager__label {
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.books-head {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: flex-start;
  justify-content: space-between;
}

.books-title {
  margin: 0;
  font-size: 1rem;
}

.books-subtitle {
  margin: 0.25rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.books-empty {
  margin: 0.9rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.book-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 15.5rem), 1fr));
  gap: 0.75rem;
  margin: 1rem 0 0;
  padding: 0;
  list-style: none;
}

.book-card {
  display: grid;
  gap: 0.4rem;
  align-content: start;
  padding: 0.9rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.book-card__head {
  display: flex;
  gap: 0.45rem;
  align-items: flex-start;
  justify-content: space-between;
}

.book-card__name {
  margin: 0;
  font-size: 0.95rem;
  line-height: 1.4;
}

.book-card__badge {
  flex: 0 0 auto;
  padding: 0.05rem 0.45rem;
  color: var(--color-text-subtle);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 600;
}

.book-card__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
}

.book-card__count {
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 700;
}

.book-card__level {
  padding: 0.05rem 0.45rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border-radius: 999px;
  font-size: 0.74rem;
  font-weight: 600;
}

.book-card__desc {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  line-height: 1.55;
}

.book-card__source {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
}

.book-card__actions {
  display: flex;
  gap: 0.9rem;
  align-items: center;
  margin-top: 0.2rem;
  padding-top: 0.5rem;
  border-top: 1px solid var(--color-border);
}

.book-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 0.3rem;
  max-width: 18rem;
  white-space: normal;
}

.book-chip {
  padding: 0.05rem 0.5rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 600;
}
</style>
