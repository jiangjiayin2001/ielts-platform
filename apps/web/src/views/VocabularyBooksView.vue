<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import type {
  VocabularyBookCatalogData,
  VocabularyCatalogItem,
  VocabularyCustomBookWordItem,
  VocabularyExamType,
  VocabularyLibraryItem,
  VocabularySettings,
  VocabularyStudyScope,
} from '../api/types'
import {
  addVocabularyCustomBookWords,
  createVocabularyCustomBook,
  deleteVocabularyCustomBook,
  getVocabularyBooks,
  getVocabularyCustomBookWords,
  getVocabularyLibrary,
  removeVocabularyCustomBookWord,
  selectVocabularyBooks,
  updateVocabularyBookPlan,
  updateVocabularyCustomBook,
} from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'

/**
 * 词书选择页：进入词汇模块的第一站。
 *
 * <p>没选词书之前不允许开始背单词，所以这一页承担「选书 → 确认学习计划 → 开始学习」的全流程。
 * 选择是幂等覆盖（提交什么集合就是最终集合），勾选即保存，不再需要单独点「保存选择」；
 * 取消选择只删计划行，历史学习记录保留，重新选回来进度还在。
 */
const router = useRouter()
const route = useRoute()

const NEW_PER_DAY_MIN = 5
const NEW_PER_DAY_MAX = 200
const REVIEW_PER_DAY_MIN = 20
const REVIEW_PER_DAY_MAX = 1000
const NEW_PER_DAY_PRESETS = [10, 15, 20, 30, 50, 100]
const RETENTION_OPTIONS = [0.8, 0.85, 0.9, 0.95]
const SCOPE_OPTIONS: { value: VocabularyStudyScope; label: string; hint: string }[] = [
  { value: 'ALL', label: '整本书', hint: '书里所有词都可能出现' },
  { value: 'UNLEARNED', label: '只学没学过的', hint: '已学过的词不进新词队列' },
  { value: 'FAVORITES', label: '只学收藏的词', hint: '只练自己加进生词本的词' },
]

const books = ref<VocabularyCatalogItem[]>([])
const selectedBookIds = ref<string[]>([])
const activeBookId = ref<string | null>(null)
const entryState = ref<VocabularyBookCatalogData['state']>('NO_BOOK')
const isLoading = ref(true)
const loadError = ref('')
const actionError = ref('')
const busyBookId = ref('')

const keyword = ref('')
const examType = ref('')

const detailBook = ref<VocabularyCatalogItem | null>(null)

const planOpen = ref(false)
const planBook = ref<VocabularyCatalogItem | null>(null)
const planSaving = ref(false)
const planError = ref('')
const planForm = ref<Required<VocabularySettings>>({
  newPerDay: 15,
  reviewPerDay: 200,
  targetRetention: 0.9,
  listenEnabled: true,
  spellingEnabled: true,
  studyScope: 'ALL',
})
const newPerDayChoice = ref('15')

/** 自建词书（T71）：新建/改名共用同一个表单弹窗，book 为 null 表示新建。 */
const customFormOpen = ref(false)
const customFormBook = ref<VocabularyCatalogItem | null>(null)
const customSaving = ref(false)
const customError = ref('')
const customForm = ref<{
  name: string
  description: string
  level: string
  examType: VocabularyExamType
}>({
  name: '',
  description: '',
  level: '',
  examType: 'IELTS',
})

/** 加词弹窗：从平台词库搜词，勾选后批量加进自建词书。 */
const pickerOpen = ref(false)
const pickerBook = ref<VocabularyCatalogItem | null>(null)
const pickerKeyword = ref('')
const pickerLoading = ref(false)
const pickerSaving = ref(false)
const pickerError = ref('')
const pickerResults = ref<VocabularyLibraryItem[]>([])
const pickerSelected = ref<string[]>([])

/** 详情抽屉里的书内词表（仅自建书加载）。 */
const detailWords = ref<VocabularyCustomBookWordItem[]>([])
const detailWordsLoading = ref(false)
const detailWordsError = ref('')

/** 从学习页被踢过来时说明原因（情况 A：没有选词书）。 */
const redirectedForNoBook = computed(() => route.query.reason === 'no-book')
const selectedCount = computed(() => selectedBookIds.value.length)
const canStart = computed(() => selectedCount.value > 0)
const presetCount = computed(() => books.value.filter((book) => book.preset).length)
const ownCount = computed(() => books.value.length - presetCount.value)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function retentionLabel(value: number): string {
  return `${Math.round(value * 100)}%`
}

function applyCatalog(data: VocabularyBookCatalogData): void {
  books.value = data.items ?? []
  selectedBookIds.value = data.selectedBookIds ?? []
  activeBookId.value = data.activeBookId ?? null
  entryState.value = data.state
}

async function load(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await getVocabularyBooks({ examType: examType.value, keyword: keyword.value })
    applyCatalog(data)
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function isSelected(book: VocabularyCatalogItem): boolean {
  return selectedBookIds.value.includes(book.bookId)
}

/** 勾选状态以本地选择集合为唯一真相，避免列表里的 selected 与服务端返回值打架。 */
function isChecked(book: VocabularyCatalogItem): boolean {
  return isSelected(book)
}

/** 勾选/取消：整份选择集合一次性覆盖提交，服务端幂等。 */
async function toggleBook(book: VocabularyCatalogItem): Promise<void> {
  if (busyBookId.value) return
  busyBookId.value = book.bookId
  actionError.value = ''
  try {
    const nextIds = isSelected(book)
      ? selectedBookIds.value.filter((id) => id !== book.bookId)
      : [...selectedBookIds.value, book.bookId]
    // 取消掉当前生效书时，把生效书交给剩下的第一本；一本都不剩就置空。
    const nextActive = nextIds.includes(activeBookId.value ?? '')
      ? activeBookId.value
      : (nextIds[0] ?? null)
    const data = await selectVocabularyBooks({ bookIds: nextIds, activeBookId: nextActive })
    applyCatalog(data)
  } catch (error) {
    actionError.value = toErrorMessage(error)
    // 选择失败要回到服务端真实状态，不能只靠本地猜测。
    await load()
  } finally {
    busyBookId.value = ''
  }
}

function openDetail(book: VocabularyCatalogItem): void {
  detailBook.value = book
  detailWords.value = []
  detailWordsError.value = ''
  if (book.editable) void loadDetailWords(book)
}

async function loadDetailWords(book: VocabularyCatalogItem): Promise<void> {
  detailWordsLoading.value = true
  detailWordsError.value = ''
  try {
    const data = await getVocabularyCustomBookWords(book.bookId)
    // 抽屉可能已经被关掉/换成别的书，回填前确认还是同一本。
    if (detailBook.value?.bookId === book.bookId) detailWords.value = data.items
  } catch (error) {
    detailWordsError.value = toErrorMessage(error)
  } finally {
    detailWordsLoading.value = false
  }
}

async function removeDetailWord(wordId: string): Promise<void> {
  const book = detailBook.value
  if (!book) return
  try {
    applyCatalog(await removeVocabularyCustomBookWord(book.bookId, wordId))
    detailWords.value = detailWords.value.filter((item) => item.wordId !== wordId)
  } catch (error) {
    detailWordsError.value = toErrorMessage(error)
  }
}

function closeDetail(): void {
  detailBook.value = null
}

function syncNewPerDayChoice(value: number): void {
  newPerDayChoice.value = NEW_PER_DAY_PRESETS.includes(value) ? String(value) : 'custom'
}

function openPlan(book: VocabularyCatalogItem): void {
  planBook.value = book
  planForm.value = {
    newPerDay: book.newPerDay ?? 15,
    reviewPerDay: book.reviewPerDay ?? 200,
    targetRetention: book.targetRetention ?? 0.9,
    listenEnabled: book.listenEnabled ?? true,
    spellingEnabled: book.spellingEnabled ?? true,
    studyScope: book.studyScope ?? 'ALL',
  }
  syncNewPerDayChoice(planForm.value.newPerDay)
  planError.value = ''
  planOpen.value = true
}

function closePlan(): void {
  if (planSaving.value) return
  planOpen.value = false
}

function resolvedNewPerDay(): number {
  return newPerDayChoice.value === 'custom'
    ? Number(planForm.value.newPerDay)
    : Number(newPerDayChoice.value)
}

async function savePlan(): Promise<void> {
  const book = planBook.value
  if (!book) return
  const newPerDay = resolvedNewPerDay()
  if (!Number.isInteger(newPerDay) || newPerDay < NEW_PER_DAY_MIN || newPerDay > NEW_PER_DAY_MAX) {
    planError.value = `每日新词请填 ${NEW_PER_DAY_MIN}–${NEW_PER_DAY_MAX} 之间的整数`
    return
  }
  const reviewPerDay = Number(planForm.value.reviewPerDay)
  if (
    !Number.isInteger(reviewPerDay) ||
    reviewPerDay < REVIEW_PER_DAY_MIN ||
    reviewPerDay > REVIEW_PER_DAY_MAX
  ) {
    planError.value = `每日复习请填 ${REVIEW_PER_DAY_MIN}–${REVIEW_PER_DAY_MAX} 之间的整数`
    return
  }
  planSaving.value = true
  planError.value = ''
  try {
    await updateVocabularyBookPlan(book.bookId, {
      newPerDay,
      reviewPerDay,
      targetRetention: Number(planForm.value.targetRetention),
      listenEnabled: planForm.value.listenEnabled,
      spellingEnabled: planForm.value.spellingEnabled,
      studyScope: planForm.value.studyScope,
    })
    planOpen.value = false
    await load()
  } catch (error) {
    planError.value = toErrorMessage(error)
  } finally {
    planSaving.value = false
  }
}

function startLearning(): void {
  if (!canStart.value) return
  void router.push(ROUTES.STUDENT_VOCABULARY)
}

// ---- 学员自建词书（T71）：建/改/删 + 从词库加词/移词 ----

function openCustomCreate(): void {
  customFormBook.value = null
  customForm.value = { name: '', description: '', level: '', examType: 'IELTS' }
  customError.value = ''
  customFormOpen.value = true
}

function openCustomRename(book: VocabularyCatalogItem): void {
  customFormBook.value = book
  customForm.value = {
    name: book.name,
    description: book.description ?? '',
    level: book.level ?? '',
    examType: book.examType,
  }
  customError.value = ''
  customFormOpen.value = true
}

function closeCustomForm(): void {
  if (customSaving.value) return
  customFormOpen.value = false
}

async function saveCustomBook(): Promise<void> {
  const name = customForm.value.name.trim()
  if (!name) {
    customError.value = '词书名不能为空'
    return
  }
  customSaving.value = true
  customError.value = ''
  try {
    const body = {
      name,
      description: customForm.value.description.trim(),
      level: customForm.value.level.trim(),
      examType: customForm.value.examType,
    }
    const editing = customFormBook.value
    const data = editing
      ? await updateVocabularyCustomBook(editing.bookId, body)
      : await createVocabularyCustomBook(body)
    applyCatalog(data)
    customFormOpen.value = false
  } catch (error) {
    customError.value = toErrorMessage(error)
  } finally {
    customSaving.value = false
  }
}

async function deleteCustomBook(book: VocabularyCatalogItem): Promise<void> {
  if (busyBookId.value) return
  const confirmed = window.confirm(
    `删除自建词书「${book.name}」？书里的词只是从词库挑出来的引用，平台词库不受影响；这本的学习记录会保留。`,
  )
  if (!confirmed) return
  busyBookId.value = book.bookId
  actionError.value = ''
  try {
    applyCatalog(await deleteVocabularyCustomBook(book.bookId))
    if (detailBook.value?.bookId === book.bookId) detailBook.value = null
  } catch (error) {
    actionError.value = toErrorMessage(error)
    await load()
  } finally {
    busyBookId.value = ''
  }
}

function openWordPicker(book: VocabularyCatalogItem): void {
  pickerBook.value = book
  pickerKeyword.value = ''
  pickerResults.value = []
  pickerSelected.value = []
  pickerError.value = ''
  pickerOpen.value = true
  void searchPickerWords()
}

function closeWordPicker(): void {
  if (pickerSaving.value) return
  pickerOpen.value = false
}

async function searchPickerWords(): Promise<void> {
  pickerLoading.value = true
  pickerError.value = ''
  try {
    const data = await getVocabularyLibrary({
      keyword: pickerKeyword.value.trim(),
      page: 0,
      size: 20,
    })
    pickerResults.value = data.items ?? []
  } catch (error) {
    pickerError.value = toErrorMessage(error)
  } finally {
    pickerLoading.value = false
  }
}

function togglePickerWord(wordId: string): void {
  pickerSelected.value = pickerSelected.value.includes(wordId)
    ? pickerSelected.value.filter((id) => id !== wordId)
    : [...pickerSelected.value, wordId]
}

async function submitPickerWords(): Promise<void> {
  const book = pickerBook.value
  if (!book || pickerSelected.value.length === 0) {
    pickerError.value = '先勾选要加入的单词'
    return
  }
  pickerSaving.value = true
  pickerError.value = ''
  try {
    applyCatalog(await addVocabularyCustomBookWords(book.bookId, pickerSelected.value))
    pickerOpen.value = false
  } catch (error) {
    pickerError.value = toErrorMessage(error)
  } finally {
    pickerSaving.value = false
  }
}

function search(): void {
  void load()
}

function resetFilters(): void {
  keyword.value = ''
  examType.value = ''
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <main class="books-page">
    <header class="books-header">
      <div class="books-header__titles">
        <p class="auth-eyebrow">学员空间 · 词汇</p>
        <h1 class="auth-title">选择词书</h1>
        <p class="books-header__hint">
          先选要学的词书，再开始背单词。每本词书有自己的学习计划和进度，选几本都不会互相覆盖。
        </p>
      </div>
      <div class="books-header__actions">
        <button
          type="button"
          class="books-link-button books-link-button--primary"
          data-testid="vocabulary-custom-book-create"
          @click="openCustomCreate"
        >
          新建我的词书
        </button>
        <RouterLink
          class="books-header__link"
          :to="ROUTES.STUDENT_VOCABULARY_REPORT"
          data-testid="books-report-link"
        >
          学习报告
        </RouterLink>
        <RouterLink
          class="books-header__link"
          :to="ROUTES.STUDENT_VOCABULARY_LIBRARY"
          data-testid="books-library-link"
        >
          词库
        </RouterLink>
      </div>
    </header>

    <p
      v-if="redirectedForNoBook"
      class="books-banner"
      role="status"
      data-testid="vocabulary-books-no-book"
    >
      还没有选择词书，先挑一本（或几本）再开始学。
    </p>

    <section class="books-toolbar" aria-label="筛选词书">
      <form class="books-search" @submit.prevent="search">
        <input
          v-model="keyword"
          type="search"
          class="books-search__input"
          placeholder="搜词书名称，如「核心」"
          aria-label="搜索词书"
          data-testid="vocabulary-books-search"
        />
        <AppButton
          type="submit"
          variant="secondary"
          class="books-search__submit"
          data-testid="vocabulary-books-search-submit"
        >
          搜索
        </AppButton>
      </form>
      <label class="books-filter">
        <span>考试类型</span>
        <select
          v-model="examType"
          class="books-filter__select"
          data-testid="vocabulary-books-exam"
          @change="search"
        >
          <option value="">全部</option>
          <option value="IELTS">IELTS</option>
        </select>
      </label>
      <span class="books-toolbar__count" data-testid="vocabulary-books-selected">
        已选 {{ selectedCount }} 本
      </span>
    </section>

    <p v-if="actionError" class="books-alert" role="alert" data-testid="vocabulary-books-error">
      {{ actionError }}
    </p>

    <div v-if="isLoading" class="books-status" role="status" data-testid="vocabulary-books-loading">
      正在加载词书…
    </div>

    <div
      v-else-if="loadError"
      class="books-status books-status--error"
      role="alert"
      data-testid="vocabulary-books-load-error"
    >
      <p>{{ loadError }}</p>
      <AppButton type="button" variant="secondary" @click="load">重试</AppButton>
    </div>

    <template v-else>
      <p v-if="books.length === 0" class="books-status" data-testid="vocabulary-books-empty">
        没有匹配的词书，换个关键词或清空筛选试试。
        <button type="button" class="books-link-button" @click="resetFilters">清空筛选</button>
      </p>

      <ul v-else class="books-grid">
        <li
          v-for="book in books"
          :key="book.bookId"
          class="book-card"
          :class="{ 'book-card--selected': isChecked(book) }"
          data-testid="vocabulary-book-item"
        >
          <div class="book-card__head">
            <label class="book-card__check">
              <input
                type="checkbox"
                :checked="isChecked(book)"
                :disabled="busyBookId === book.bookId"
                :aria-label="`选择词书 ${book.name}`"
                data-testid="vocabulary-book-toggle"
                @change="toggleBook(book)"
              />
              <span class="book-card__name">{{ book.name }}</span>
            </label>
            <span class="book-card__badges">
              <span v-if="book.active" class="book-card__badge book-card__badge--active">默认</span>
              <span v-if="book.preset" class="book-card__badge">预设</span>
              <span v-else class="book-card__badge book-card__badge--own">自建</span>
            </span>
          </div>

          <p v-if="book.description" class="book-card__desc">{{ book.description }}</p>

          <dl class="book-card__meta">
            <div>
              <dt>适用考试</dt>
              <dd>{{ book.examType }}</dd>
            </div>
            <div>
              <dt>难度</dt>
              <dd>{{ book.level || '—' }}</dd>
            </div>
            <div>
              <dt>总词汇量</dt>
              <dd>{{ book.totalWords }}</dd>
            </div>
          </dl>

          <dl class="book-card__stats" data-testid="vocabulary-book-stats">
            <div>
              <dt>已学习</dt>
              <dd>{{ book.learned }}</dd>
            </div>
            <div>
              <dt>已掌握</dt>
              <dd>{{ book.mastered }}</dd>
            </div>
            <div>
              <dt>待复习</dt>
              <dd>{{ book.due }}</dd>
            </div>
            <div>
              <dt>进度</dt>
              <dd>{{ book.progress }}%</dd>
            </div>
          </dl>

          <div class="book-card__bar" aria-hidden="true">
            <span class="book-card__bar-fill" :style="{ width: `${book.progress}%` }"></span>
          </div>

          <p v-if="isChecked(book)" class="book-card__plan">
            每天 {{ book.newPerDay ?? 15 }} 个新词 · 复习 {{ book.reviewPerDay ?? 200 }} 个 ·
            目标记忆率
            {{ retentionLabel(book.targetRetention ?? 0.9) }}
          </p>

          <div class="book-card__actions">
            <button
              type="button"
              class="books-link-button"
              data-testid="vocabulary-book-detail"
              @click="openDetail(book)"
            >
              查看详情
            </button>
            <button
              v-if="isChecked(book)"
              type="button"
              class="books-link-button"
              data-testid="vocabulary-book-edit"
              @click="openPlan(book)"
            >
              学习计划
            </button>
            <template v-if="book.editable">
              <button
                type="button"
                class="books-link-button"
                data-testid="vocabulary-custom-book-rename"
                @click="openCustomRename(book)"
              >
                改名
              </button>
              <button
                type="button"
                class="books-link-button"
                data-testid="vocabulary-custom-book-words"
                @click="openWordPicker(book)"
              >
                添加单词
              </button>
              <button
                type="button"
                class="books-link-button books-link-button--danger"
                data-testid="vocabulary-custom-book-delete"
                @click="deleteCustomBook(book)"
              >
                删除
              </button>
            </template>
            <AppButton
              type="button"
              :variant="isChecked(book) ? 'secondary' : 'primary'"
              :loading="busyBookId === book.bookId"
              class="book-card__cta"
              data-testid="vocabulary-book-select"
              @click="toggleBook(book)"
            >
              {{ isChecked(book) ? '取消选择' : '选择这本' }}
            </AppButton>
          </div>
        </li>
      </ul>

      <footer class="books-footer">
        <span class="books-footer__summary">
          已选 {{ selectedCount }} 本（预设 {{ presetCount }} · 自建 {{ ownCount }}）
        </span>
        <AppButton
          type="button"
          :disabled="!canStart"
          class="books-footer__cta"
          data-testid="vocabulary-books-start"
          @click="startLearning"
        >
          {{ canStart ? '开始学习' : '先选一本词书' }}
        </AppButton>
      </footer>
    </template>

    <Teleport to="body">
      <div
        v-if="detailBook"
        class="books-drawer"
        role="dialog"
        aria-modal="true"
        aria-label="词书详情"
        data-testid="vocabulary-book-detail-panel"
      >
        <div class="books-drawer__backdrop" @click="closeDetail"></div>
        <section class="books-drawer__panel">
          <header class="books-drawer__head">
            <h2 class="books-drawer__title">{{ detailBook.name }}</h2>
            <button
              type="button"
              class="books-drawer__close"
              aria-label="关闭"
              @click="closeDetail"
            >
              ×
            </button>
          </header>
          <p class="books-drawer__desc">{{ detailBook.description || '这本词书还没有简介。' }}</p>
          <dl class="books-drawer__list">
            <div>
              <dt>适用考试</dt>
              <dd>{{ detailBook.examType }}</dd>
            </div>
            <div>
              <dt>难度</dt>
              <dd>{{ detailBook.level || '—' }}</dd>
            </div>
            <div>
              <dt>来源</dt>
              <dd>{{ detailBook.preset ? '预设词书' : '我自建的词书' }}</dd>
            </div>
            <div>
              <dt>总词汇量</dt>
              <dd>{{ detailBook.totalWords }} 词</dd>
            </div>
            <div>
              <dt>已学习 / 已掌握 / 待复习</dt>
              <dd>{{ detailBook.learned }} / {{ detailBook.mastered }} / {{ detailBook.due }}</dd>
            </div>
            <div>
              <dt>学习进度</dt>
              <dd>{{ detailBook.progress }}%</dd>
            </div>
          </dl>
          <p v-if="!isChecked(detailBook)" class="books-drawer__hint">
            这本还没选进学习列表，选上之后才会出现在每日任务里。
          </p>

          <section
            v-if="detailBook.editable"
            class="drawer-words"
            data-testid="vocabulary-custom-book-word-list"
          >
            <header class="drawer-words__head">
              <h3>书内单词（{{ detailBook.totalWords }}）</h3>
              <button
                type="button"
                class="books-link-button"
                data-testid="vocabulary-custom-book-open-picker"
                @click="openWordPicker(detailBook)"
              >
                添加单词
              </button>
            </header>
            <p v-if="detailWordsLoading" class="drawer-words__status">正在加载单词…</p>
            <p v-else-if="detailWordsError" class="books-alert" role="alert">
              {{ detailWordsError }}
            </p>
            <p v-else-if="detailWords.length === 0" class="drawer-words__status">
              还没有单词，先从词库里挑几个加进来。
            </p>
            <ul v-else class="drawer-words__list">
              <li v-for="item in detailWords" :key="item.wordId" class="drawer-words__item">
                <span class="drawer-words__word">{{ item.word }}</span>
                <span class="drawer-words__pos">{{ item.partOfSpeech || '' }}</span>
                <span class="drawer-words__meaning">{{ item.meaningCn }}</span>
                <button
                  type="button"
                  class="books-link-button"
                  data-testid="vocabulary-custom-book-word-remove"
                  @click="removeDetailWord(item.wordId)"
                >
                  移除
                </button>
              </li>
            </ul>
          </section>
          <div class="books-drawer__actions">
            <AppButton
              type="button"
              :variant="isChecked(detailBook) ? 'secondary' : 'primary'"
              @click="toggleBook(detailBook)"
            >
              {{ isChecked(detailBook) ? '取消选择' : '选择这本' }}
            </AppButton>
          </div>
        </section>
      </div>

      <div
        v-if="planOpen && planBook"
        class="books-drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="vocabulary-plan-title"
        data-testid="vocabulary-plan-dialog"
      >
        <div class="books-drawer__backdrop" @click="closePlan"></div>
        <form
          class="books-drawer__panel"
          data-testid="vocabulary-plan-form"
          @submit.prevent="savePlan"
        >
          <h2 id="vocabulary-plan-title" class="books-drawer__title">
            学习计划 · {{ planBook.name }}
          </h2>
          <p class="books-drawer__hint">
            计划只对这一本词书生效，改完自动保存，下次进来不用再设一遍。
          </p>

          <label class="plan-field">
            <span>每天学多少新词（{{ NEW_PER_DAY_MIN }}–{{ NEW_PER_DAY_MAX }}）</span>
            <select
              v-model="newPerDayChoice"
              class="plan-input"
              data-testid="vocabulary-plan-new-per-day"
            >
              <option v-for="preset in NEW_PER_DAY_PRESETS" :key="preset" :value="String(preset)">
                {{ preset }} 个
              </option>
              <option value="custom">自定义…</option>
            </select>
          </label>
          <label v-if="newPerDayChoice === 'custom'" class="plan-field">
            <span>自定义新词数量</span>
            <input
              v-model.number="planForm.newPerDay"
              type="number"
              :min="NEW_PER_DAY_MIN"
              :max="NEW_PER_DAY_MAX"
              step="1"
              class="plan-input"
              data-testid="vocabulary-plan-custom-input"
            />
          </label>

          <label class="plan-field">
            <span>每天复习多少（{{ REVIEW_PER_DAY_MIN }}–{{ REVIEW_PER_DAY_MAX }}）</span>
            <input
              v-model.number="planForm.reviewPerDay"
              type="number"
              :min="REVIEW_PER_DAY_MIN"
              :max="REVIEW_PER_DAY_MAX"
              step="10"
              class="plan-input"
              data-testid="vocabulary-plan-review-per-day"
            />
          </label>

          <label class="plan-field">
            <span>目标记忆率</span>
            <select
              v-model.number="planForm.targetRetention"
              class="plan-input"
              data-testid="vocabulary-plan-retention"
            >
              <option v-for="option in RETENTION_OPTIONS" :key="option" :value="option">
                {{ retentionLabel(option) }}
              </option>
            </select>
          </label>

          <label class="plan-field">
            <span>学习范围</span>
            <select
              v-model="planForm.studyScope"
              class="plan-input"
              data-testid="vocabulary-plan-scope"
            >
              <option v-for="item in SCOPE_OPTIONS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>

          <label class="plan-toggle">
            <input
              v-model="planForm.listenEnabled"
              type="checkbox"
              data-testid="vocabulary-plan-listen"
            />
            <span>开启听音练习</span>
          </label>
          <label class="plan-toggle">
            <input
              v-model="planForm.spellingEnabled"
              type="checkbox"
              data-testid="vocabulary-plan-spelling"
            />
            <span>开启拼写练习</span>
          </label>

          <p v-if="planError" class="books-alert" role="alert">{{ planError }}</p>

          <div class="books-drawer__actions">
            <AppButton type="button" variant="secondary" :disabled="planSaving" @click="closePlan">
              取消
            </AppButton>
            <AppButton type="submit" :loading="planSaving" data-testid="vocabulary-plan-save">
              保存计划
            </AppButton>
          </div>
        </form>
      </div>
      <div
        v-if="customFormOpen"
        class="books-drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="vocabulary-custom-book-title"
        data-testid="vocabulary-custom-book-dialog"
      >
        <div class="books-drawer__backdrop" @click="closeCustomForm"></div>
        <form
          class="books-drawer__panel"
          data-testid="vocabulary-custom-book-form"
          @submit.prevent="saveCustomBook"
        >
          <h2 id="vocabulary-custom-book-title" class="books-drawer__title">
            {{ customFormBook ? '编辑我的词书' : '新建我的词书' }}
          </h2>
          <p class="books-drawer__hint">
            自建词书只是把平台词库里的词挑出来分组，删书不会删词，也不会动平台词库。
          </p>

          <label class="plan-field">
            <span>词书名（1–40 字）</span>
            <input
              v-model="customForm.name"
              type="text"
              maxlength="40"
              class="plan-input"
              data-testid="vocabulary-custom-book-name"
            />
          </label>
          <label class="plan-field">
            <span>简介（可选，最多 200 字）</span>
            <input
              v-model="customForm.description"
              type="text"
              maxlength="200"
              class="plan-input"
              data-testid="vocabulary-custom-book-description"
            />
          </label>
          <label class="plan-field">
            <span>难度（可选）</span>
            <input
              v-model="customForm.level"
              type="text"
              maxlength="24"
              placeholder="如 A2–B1"
              class="plan-input"
              data-testid="vocabulary-custom-book-level"
            />
          </label>
          <label class="plan-field">
            <span>适用考试</span>
            <select
              v-model="customForm.examType"
              class="plan-input"
              data-testid="vocabulary-custom-book-exam"
            >
              <option value="IELTS">IELTS</option>
            </select>
          </label>

          <p v-if="customError" class="books-alert" role="alert">{{ customError }}</p>

          <div class="books-drawer__actions">
            <AppButton
              type="button"
              variant="secondary"
              :disabled="customSaving"
              @click="closeCustomForm"
            >
              取消
            </AppButton>
            <AppButton
              type="submit"
              :loading="customSaving"
              data-testid="vocabulary-custom-book-submit"
            >
              {{ customFormBook ? '保存' : '创建' }}
            </AppButton>
          </div>
        </form>
      </div>

      <div
        v-if="pickerOpen && pickerBook"
        class="books-drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="vocabulary-picker-title"
        data-testid="vocabulary-custom-book-picker"
      >
        <div class="books-drawer__backdrop" @click="closeWordPicker"></div>
        <section class="books-drawer__panel">
          <h2 id="vocabulary-picker-title" class="books-drawer__title">
            往「{{ pickerBook.name }}」加词
          </h2>
          <p class="books-drawer__hint">
            从平台词库里搜词，勾选后一次性加入；同一个词重复加会被忽略。
          </p>

          <form class="books-search" @submit.prevent="searchPickerWords">
            <input
              v-model="pickerKeyword"
              type="search"
              class="books-search__input"
              placeholder="搜单词，如 abandon"
              aria-label="搜索单词"
              data-testid="vocabulary-custom-book-word-search"
            />
            <AppButton
              type="submit"
              variant="secondary"
              class="books-search__submit"
              data-testid="vocabulary-custom-book-word-search-submit"
            >
              搜索
            </AppButton>
          </form>

          <p v-if="pickerLoading" class="drawer-words__status">正在搜索…</p>
          <p v-else-if="pickerError" class="books-alert" role="alert">{{ pickerError }}</p>
          <p v-else-if="pickerResults.length === 0" class="drawer-words__status">
            没有匹配的单词，换个拼写试试。
          </p>
          <ul v-else class="drawer-words__list">
            <li v-for="word in pickerResults" :key="word.wordId" class="drawer-words__item">
              <label class="drawer-words__check">
                <input
                  type="checkbox"
                  :checked="pickerSelected.includes(word.wordId)"
                  data-testid="vocabulary-custom-book-word-option"
                  @change="togglePickerWord(word.wordId)"
                />
                <span class="drawer-words__word">{{ word.word }}</span>
              </label>
              <span class="drawer-words__pos">{{ word.partOfSpeech || '' }}</span>
              <span class="drawer-words__meaning">{{ word.meaningCn }}</span>
            </li>
          </ul>

          <div class="books-drawer__actions">
            <AppButton
              type="button"
              variant="secondary"
              :disabled="pickerSaving"
              @click="closeWordPicker"
            >
              关闭
            </AppButton>
            <AppButton
              type="button"
              :loading="pickerSaving"
              :disabled="pickerSelected.length === 0"
              data-testid="vocabulary-custom-book-word-submit"
              @click="submitPickerWords"
            >
              加入 {{ pickerSelected.length }} 个词
            </AppButton>
          </div>
        </section>
      </div>
    </Teleport>
  </main>
</template>

<style scoped>
.books-page {
  display: grid;
  gap: var(--space-4);
  width: min(100%, 68rem);
  margin: 0 auto;
  /* 底部预留 sticky footer 的高度，避免最后一行卡片被压住 */
  padding: var(--space-6) var(--space-5) calc(var(--space-8) + 3.5rem);
}

.books-header {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
}

.books-header__hint {
  margin: 0.4rem 0 0;
  max-width: 44rem;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.6;
}

.books-header__actions {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
}

.books-header__link {
  padding: 0.3rem 0.75rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 600;
  text-decoration: none;
}

.books-header__link:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.books-banner {
  margin: 0;
  padding: 0.7rem 0.9rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: var(--radius-sm);
  font-size: 0.86rem;
  font-weight: 600;
}

.books-toolbar {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  flex-wrap: wrap;
}

.books-search {
  display: flex;
  gap: 0.5rem;
  flex: 1 1 22rem;
  max-width: 34rem;
}

.books-search__input {
  flex: 1 1 auto;
  min-width: 0;
  padding: 0.5rem 0.75rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
}

/* AppButton 默认 width:100%，搜索/卡片/底部三处需要按内容宽度收缩 */
.books-search__submit,
.book-card__cta,
.books-footer__cta {
  flex: 0 0 auto;
  width: auto;
  padding: 0.55rem 1.1rem;
}

.books-footer__cta {
  min-width: 11rem;
}

.books-filter {
  display: flex;
  gap: 0.45rem;
  align-items: center;
  margin-left: auto;
  color: var(--color-text-muted);
  font-size: 0.82rem;
  font-weight: 600;
}

.books-filter__select {
  padding: 0.45rem 0.6rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.86rem;
}

.books-toolbar__count {
  color: var(--color-text-muted);
  font-size: 0.82rem;
  font-variant-numeric: tabular-nums;
}

.books-alert {
  margin: 0;
  color: var(--color-danger);
  font-size: 0.84rem;
}

.books-status {
  display: grid;
  gap: var(--space-3);
  justify-items: start;
  padding: var(--space-5);
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  font-size: 0.88rem;
}

.books-status--error {
  color: var(--color-danger);
}

.books-link-button {
  padding: 0;
  color: var(--color-primary);
  background: none;
  border: 0;
  font-family: inherit;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

/* 自建词书（T71）：新建入口做成按钮外观，危险操作单独一色，其余沿用文字链。 */
.books-link-button--primary {
  padding: 0.4rem 0.85rem;
  border: 1px solid var(--color-primary);
  border-radius: 999px;
}

.books-link-button--danger {
  color: #b42318;
}

.drawer-words {
  display: grid;
  gap: var(--space-2);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-border);
}

.drawer-words__head {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
}

.drawer-words__head h3 {
  margin: 0;
  font-size: 0.95rem;
}

.drawer-words__status {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.drawer-words__list {
  display: grid;
  gap: var(--space-1);
  max-height: 18rem;
  margin: 0;
  padding: 0;
  overflow-y: auto;
  list-style: none;
}

.drawer-words__item {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) auto minmax(0, 1.6fr) auto;
  gap: var(--space-2);
  align-items: center;
  padding: 0.35rem 0;
  border-bottom: 1px solid var(--color-border);
  font-size: 0.86rem;
}

.drawer-words__check {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

.drawer-words__word {
  font-weight: 600;
}

.drawer-words__pos {
  color: var(--color-text-muted);
}

.drawer-words__meaning {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.books-grid {
  list-style: none;
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fill, minmax(19rem, 1fr));
  align-items: stretch;
  margin: 0;
  padding: 0;
}

.book-card {
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
  height: 100%;
  padding: var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.book-card--selected {
  border-color: var(--color-primary);
  box-shadow: 0 0.4rem 1.2rem rgba(37, 99, 235, 0.12);
}

.book-card__head {
  display: flex;
  gap: 0.4rem;
  align-items: flex-start;
  flex-wrap: nowrap;
}

.book-card__badges {
  display: flex;
  gap: 0.3rem;
  flex: 0 0 auto;
  padding-top: 0.1rem;
}

.book-card__check {
  display: flex;
  gap: 0.5rem;
  align-items: flex-start;
  flex: 1 1 auto;
  min-width: 0;
  cursor: pointer;
}

.book-card__check input {
  flex: 0 0 auto;
  margin-top: 0.25rem;
}

.book-card__name {
  color: var(--color-text);
  font-size: 1rem;
  font-weight: 700;
  line-height: 1.35;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.book-card__badge {
  flex: 0 0 auto;
  padding: 0.05rem 0.45rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 600;
}

.book-card__badge--active {
  color: #fff;
  background: var(--color-primary);
}

.book-card__badge--own {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.book-card__desc {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
  line-height: 1.55;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 基础信息（考试 / 难度 / 总量）与学习数据（已学 / 已掌握 / 待复习 / 进度）分成两层，
   避免 7 组小字挤成一坨看不清。 */
.book-card__meta,
.book-card__stats {
  display: flex;
  gap: 0.35rem 0.9rem;
  flex-wrap: wrap;
  margin: 0;
}

.book-card__meta {
  padding: 0.45rem 0.6rem;
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
}

.book-card__meta div,
.book-card__stats div {
  display: flex;
  gap: 0.3rem;
  align-items: baseline;
}

.book-card__stats {
  gap: 0.35rem 1.1rem;
}

.book-card__meta dt,
.book-card__stats dt {
  color: var(--color-text-subtle);
  font-size: 0.74rem;
  font-weight: 600;
}

.book-card__meta dd,
.book-card__stats dd {
  margin: 0;
  color: var(--color-text);
  font-size: 0.88rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.book-card__bar {
  height: 0.45rem;
  overflow: hidden;
  background: var(--color-border);
  border-radius: 999px;
}

.book-card__bar-fill {
  display: block;
  height: 100%;
  background: var(--color-primary);
  border-radius: 999px;
  transition: width 0.25s ease;
}

.book-card__plan {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  line-height: 1.5;
}

.book-card__actions {
  display: flex;
  gap: 0.5rem 0.75rem;
  align-items: center;
  flex-wrap: wrap;
  margin-top: auto;
  padding-top: 0.6rem;
  border-top: 1px solid var(--color-border);
}

.book-card__actions > :last-child {
  margin-left: auto;
}

.books-footer {
  position: sticky;
  bottom: var(--space-3);
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  padding: 0.7rem 0.9rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: 0 -0.4rem 1.2rem rgba(15, 23, 42, 0.06);
}

.books-footer__summary {
  flex: 1 1 auto;
  color: var(--color-text-muted);
  font-size: 0.84rem;
}

.books-drawer {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: grid;
  place-items: center;
  padding: 1rem;
}

.books-drawer__backdrop {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.4);
}

.books-drawer__panel {
  position: relative;
  display: grid;
  gap: 0.7rem;
  width: min(30rem, 100%);
  max-height: 86vh;
  overflow: auto;
  padding: 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.18);
}

.books-drawer__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}

.books-drawer__title {
  margin: 0;
  font-size: 1.05rem;
}

.books-drawer__close {
  border: 0;
  background: transparent;
  color: var(--color-text-muted);
  font-size: 1.4rem;
  line-height: 1;
  cursor: pointer;
}

.books-drawer__desc {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.6;
}

.books-drawer__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  line-height: 1.6;
}

.books-drawer__list {
  display: grid;
  gap: 0.45rem;
  margin: 0;
}

.books-drawer__list div {
  display: flex;
  gap: 0.75rem;
  justify-content: space-between;
  font-size: 0.84rem;
}

.books-drawer__list dt {
  color: var(--color-text-subtle);
}

.books-drawer__list dd {
  margin: 0;
  color: var(--color-text);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.books-drawer__actions {
  display: flex;
  gap: 0.5rem;
  justify-content: flex-end;
}

.plan-field {
  display: grid;
  gap: 0.3rem;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 600;
}

.plan-input {
  width: 100%;
  padding: 0.45rem 0.7rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
}

.plan-toggle {
  display: flex;
  gap: 0.45rem;
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.85rem;
}

@media (max-width: 560px) {
  .books-page {
    padding: var(--space-4) var(--space-3) calc(var(--space-7) + 4.5rem);
  }

  .books-grid {
    grid-template-columns: 1fr;
  }

  .books-search {
    max-width: none;
  }

  .books-filter {
    margin-left: 0;
  }

  /* 手机上「考试类型 + 已选」换到第二行，不再和搜索框抢宽度 */
  .books-toolbar {
    gap: 0.6rem;
  }

  .books-toolbar__count {
    margin-left: auto;
  }

  .book-card__actions > :last-child {
    width: 100%;
    margin-left: 0;
  }

  .books-footer {
    flex-direction: column;
    align-items: stretch;
    gap: 0.5rem;
    bottom: var(--space-2);
  }

  .books-footer__cta {
    width: 100%;
  }
}
</style>
