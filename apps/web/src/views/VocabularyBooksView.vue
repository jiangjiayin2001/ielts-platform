<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import type {
  VocabularyBookCatalogData,
  VocabularyCatalogItem,
  VocabularySettings,
  VocabularyStudyScope,
} from '../api/types'
import {
  getVocabularyBooks,
  selectVocabularyBooks,
  updateVocabularyBookPlan,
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
