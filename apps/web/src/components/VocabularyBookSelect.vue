<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

import { ApiClientError } from '../api/http'
import type { VocabularyBook, VocabularySettings } from '../api/types'
import {
  addVocabularyBook,
  getVocabularyBooks,
  removeVocabularyBook,
  selectVocabularyBook,
  updateVocabularyBookPlan,
} from '../api/vocabulary'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import AppButton from './AppButton.vue'

/**
 * 词书管理：列出一本本雅思词书，学员把想学的加进来，每本词书有自己独立的学习计划
 * （每天学多少新词、目标记忆率）。加书时先填计划；已加的书可以设为当前、改计划、移除。
 */
const emit = defineEmits<{ (event: 'changed', bookId: string): void }>()

const NEW_PER_DAY_PRESETS = [10, 20, 50, 100, 150, 200]
const RETENTION_OPTIONS = [0.8, 0.85, 0.9, 0.95]
const MIN_NEW_PER_DAY = 5
const MAX_NEW_PER_DAY = 200

const books = ref<VocabularyBook[]>([])
const activeBookId = ref('')
const isLoading = ref(true)
const errorMessage = ref('')

const dialogOpen = ref(false)
const mutatingId = ref('')

const planOpen = ref(false)
const planMode = ref<'add' | 'edit'>('add')
const planBookId = ref('')
const planBookName = ref('')
const planSaving = ref(false)
const planError = ref('')
const planForm = ref<VocabularySettings>({ newPerDay: 15, targetRetention: 0.9 })
const newPerDayChoice = ref('custom')

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function activeBook(): VocabularyBook | undefined {
  return books.value.find((book) => book.bookId === activeBookId.value)
}

const activeSummary = computed(() => {
  const book = activeBook()
  if (!book) return ''
  const plan = book.newPerDay != null ? ` · 每天 ${book.newPerDay} 词` : ''
  return `${book.name}${plan}`
})

function retentionLabel(value: number): string {
  return `${Math.round(value * 100)}%`
}

function applyList(items: VocabularyBook[], activeId: string | null): void {
  books.value = items ?? []
  activeBookId.value = activeId ?? ''
}

async function loadBooks(): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''
  try {
    const data = await getVocabularyBooks()
    applyList(data.items ?? [], data.activeBookId)
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function activate(book: VocabularyBook): Promise<void> {
  if (!book.bookId || mutatingId.value) return
  mutatingId.value = book.bookId
  errorMessage.value = ''
  try {
    const data = await selectVocabularyBook(book.bookId)
    applyList(data.items ?? [], data.activeBookId)
    emit('changed', activeBookId.value)
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    mutatingId.value = ''
  }
}

async function removeBook(book: VocabularyBook): Promise<void> {
  if (!book.bookId || mutatingId.value) return
  mutatingId.value = book.bookId
  errorMessage.value = ''
  try {
    const data = await removeVocabularyBook(book.bookId)
    applyList(data.items ?? [], data.activeBookId)
    emit('changed', activeBookId.value)
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    mutatingId.value = ''
  }
}

function syncNewPerDayChoice(value: number): void {
  newPerDayChoice.value = NEW_PER_DAY_PRESETS.includes(value) ? String(value) : 'custom'
}

function openAdd(book: VocabularyBook): void {
  planMode.value = 'add'
  planBookId.value = book.bookId
  planBookName.value = book.name
  planForm.value = { newPerDay: 15, targetRetention: 0.9 }
  syncNewPerDayChoice(15)
  planError.value = ''
  planOpen.value = true
}

function openEdit(book: VocabularyBook): void {
  planMode.value = 'edit'
  planBookId.value = book.bookId
  planBookName.value = book.name
  planForm.value = {
    newPerDay: book.newPerDay ?? 15,
    targetRetention: book.targetRetention ?? 0.9,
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
  const newPerDay = resolvedNewPerDay()
  if (!Number.isInteger(newPerDay) || newPerDay < MIN_NEW_PER_DAY || newPerDay > MAX_NEW_PER_DAY) {
    planError.value = `每日新词数量请填 ${MIN_NEW_PER_DAY}–${MAX_NEW_PER_DAY} 之间的整数`
    return
  }
  planSaving.value = true
  planError.value = ''
  try {
    const payload: VocabularySettings = {
      newPerDay,
      targetRetention: Number(planForm.value.targetRetention),
    }
    const data =
      planMode.value === 'add'
        ? await addVocabularyBook(planBookId.value, payload)
        : await updateVocabularyBookPlan(planBookId.value, payload)
    applyList(data.items ?? [], data.activeBookId)
    planOpen.value = false
    emit('changed', activeBookId.value)
  } catch (error) {
    planError.value = toErrorMessage(error)
  } finally {
    planSaving.value = false
  }
}

onMounted(() => {
  void loadBooks()
})
</script>

<template>
  <div class="book-bar" data-testid="vocabulary-book-select">
    <span class="book-bar__label">当前词书</span>
    <span class="book-bar__value" data-testid="vocabulary-book-current">
      {{ isLoading ? '正在加载词书…' : activeSummary || '暂无词书' }}
    </span>
    <AppButton
      type="button"
      variant="secondary"
      data-testid="vocabulary-book-manage"
      @click="dialogOpen = true"
    >
      管理词书
    </AppButton>
  </div>

  <Teleport to="body">
    <div
      v-if="dialogOpen"
      class="book-dialog"
      role="dialog"
      aria-modal="true"
      aria-label="词书管理"
      data-testid="vocabulary-book-dialog"
    >
      <div class="book-dialog__backdrop" @click="dialogOpen = false"></div>
      <section class="book-dialog__panel">
        <header class="book-dialog__head">
          <h2 class="book-dialog__title">我的词书</h2>
          <button
            type="button"
            class="book-dialog__close"
            aria-label="关闭"
            @click="dialogOpen = false"
          >
            ×
          </button>
        </header>

        <p class="book-dialog__hint">每本词书有自己的学习计划，加进来后可以随时调整。</p>

        <div v-if="isLoading" class="book-dialog__status">正在加载词书…</div>
        <p
          v-else-if="errorMessage"
          class="book-dialog__status book-dialog__status--error"
          role="alert"
        >
          {{ errorMessage }}
        </p>

        <ul v-else class="book-list" data-testid="vocabulary-book-list">
          <li
            v-for="book in books"
            :key="book.bookId"
            class="book-item"
            :class="{ 'book-item--active': book.active }"
            data-testid="vocabulary-book-item"
          >
            <div class="book-item__main">
              <div class="book-item__title-row">
                <span class="book-item__name">{{ book.name }}</span>
                <span v-if="book.active" class="book-item__badge">正在学</span>
                <span class="book-item__count">{{ book.wordCount }} 词</span>
              </div>
              <p v-if="book.description" class="book-item__desc">{{ book.description }}</p>
              <p v-if="book.added" class="book-item__plan">
                每天 {{ book.newPerDay }} 个新词 · 目标记忆率
                {{ retentionLabel(book.targetRetention ?? 0.9) }}
              </p>
            </div>

            <div class="book-item__actions">
              <template v-if="book.added">
                <AppButton
                  v-if="!book.active"
                  type="button"
                  variant="secondary"
                  :loading="mutatingId === book.bookId"
                  data-testid="vocabulary-book-activate"
                  @click="activate(book)"
                >
                  设为当前
                </AppButton>
                <AppButton
                  type="button"
                  variant="secondary"
                  :loading="mutatingId === book.bookId"
                  data-testid="vocabulary-book-edit"
                  @click="openEdit(book)"
                >
                  调整计划
                </AppButton>
                <AppButton
                  type="button"
                  variant="secondary"
                  :loading="mutatingId === book.bookId"
                  data-testid="vocabulary-book-remove"
                  @click="removeBook(book)"
                >
                  移除
                </AppButton>
              </template>
              <AppButton
                v-else
                type="button"
                :loading="mutatingId === book.bookId"
                data-testid="vocabulary-book-add"
                @click="openAdd(book)"
              >
                添加词书
              </AppButton>
            </div>
          </li>
        </ul>
      </section>
    </div>

    <div
      v-if="planOpen"
      class="plan-dialog"
      role="dialog"
      aria-modal="true"
      aria-labelledby="vocabulary-plan-title"
      data-testid="vocabulary-plan-dialog"
    >
      <div class="plan-dialog__backdrop" @click="closePlan"></div>
      <form
        class="plan-dialog__panel"
        data-testid="vocabulary-plan-form"
        @submit.prevent="savePlan"
      >
        <h2 id="vocabulary-plan-title" class="plan-dialog__title">
          {{ planMode === 'add' ? `添加词书 · ${planBookName}` : `调整计划 · ${planBookName}` }}
        </h2>

        <label class="plan-field">
          <span>每天学多少新词</span>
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
          <span v-if="newPerDayChoice === 'custom'" class="plan-field__hint">
            自己填一个数（{{ MIN_NEW_PER_DAY }}–{{ MAX_NEW_PER_DAY }}）
          </span>
        </label>

        <label v-if="newPerDayChoice === 'custom'" class="plan-field">
          <span>自定义每天新词数量</span>
          <input
            v-model.number="planForm.newPerDay"
            type="number"
            :min="MIN_NEW_PER_DAY"
            :max="MAX_NEW_PER_DAY"
            step="1"
            class="plan-input"
            data-testid="vocabulary-plan-custom-input"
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

        <p v-if="planError" class="plan-dialog__error" role="alert">{{ planError }}</p>

        <div class="plan-dialog__actions">
          <AppButton type="button" variant="secondary" :disabled="planSaving" @click="closePlan">
            取消
          </AppButton>
          <AppButton type="submit" :loading="planSaving" data-testid="vocabulary-plan-save">
            {{ planMode === 'add' ? '加入学习' : '保存' }}
          </AppButton>
        </div>
      </form>
    </div>
  </Teleport>
</template>

<style scoped>
.book-bar {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 0.5rem 0;
}

.book-bar__label {
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
  white-space: nowrap;
}

.book-bar__value {
  flex: 1;
  min-width: 0;
  color: var(--color-text);
  font-size: 0.9rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.book-dialog,
.plan-dialog {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: grid;
  place-items: center;
  padding: 1rem;
}

.book-dialog__backdrop,
.plan-dialog__backdrop {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.4);
}

.book-dialog__panel,
.plan-dialog__panel {
  position: relative;
  width: min(40rem, 100%);
  max-height: 85vh;
  overflow: auto;
  padding: 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.18);
}

.book-dialog__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 0.25rem;
}

.book-dialog__title,
.plan-dialog__title {
  margin: 0;
  font-size: 1.05rem;
}

.book-dialog__close {
  border: 0;
  background: transparent;
  color: var(--color-text-muted);
  font-size: 1.4rem;
  line-height: 1;
  cursor: pointer;
}

.book-dialog__hint {
  margin: 0 0 0.75rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.book-dialog__status {
  padding: 1rem 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.book-dialog__status--error {
  color: var(--color-danger);
}

.book-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 0.6rem;
}

.book-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding: 0.75rem 0.9rem;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.book-item--active {
  border-color: var(--color-primary);
  background: var(--color-surface);
}

.book-item__main {
  min-width: 0;
}

.book-item__title-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}

.book-item__name {
  font-weight: 600;
  color: var(--color-text);
}

.book-item__badge {
  padding: 0.05rem 0.45rem;
  border-radius: 999px;
  background: var(--color-primary);
  color: #fff;
  font-size: 0.72rem;
}

.book-item__count {
  color: var(--color-text-muted);
  font-size: 0.78rem;
}

.book-item__desc {
  margin: 0.2rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.book-item__plan {
  margin: 0.2rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.8rem;
}

.book-item__actions {
  display: flex;
  gap: 0.4rem;
  flex-shrink: 0;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.plan-dialog__panel {
  width: min(26rem, 100%);
}

.plan-field {
  display: grid;
  gap: 0.3rem;
  margin-bottom: 0.75rem;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.plan-field__hint {
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  font-weight: 400;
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

.plan-dialog__error {
  margin: 0 0 0.75rem;
  color: var(--color-danger);
  font-size: 0.82rem;
}

.plan-dialog__actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.5rem;
}

@media (max-width: 560px) {
  .book-item {
    flex-direction: column;
    align-items: stretch;
  }

  .book-item__actions {
    justify-content: flex-start;
  }
}
</style>
