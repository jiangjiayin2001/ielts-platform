<script setup lang="ts">
import { onMounted, ref } from 'vue'

import { ApiClientError } from '../api/http'
import type { VocabularyBook } from '../api/types'
import { getVocabularyBooks, selectVocabularyBook } from '../api/vocabulary'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'

/**
 * 词书选择器：学员选一本词书，新词从这本书里出。
 * 自身负责拉取词书列表与切换，切换成功后通知父组件重拉队列/词库。
 */
const emit = defineEmits<{ (event: 'changed', bookId: string): void }>()

const books = ref<VocabularyBook[]>([])
const selectedId = ref('')
const isLoading = ref(true)
const isSwitching = ref(false)
const errorMessage = ref('')

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function currentBook(): VocabularyBook | undefined {
  return books.value.find((book) => book.bookId === selectedId.value)
}

async function loadBooks(): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''
  try {
    const data = await getVocabularyBooks()
    books.value = data.items ?? []
    selectedId.value = data.selectedBookId ?? books.value[0]?.bookId ?? ''
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function onSelect(): Promise<void> {
  if (!selectedId.value) return
  isSwitching.value = true
  errorMessage.value = ''
  try {
    const data = await selectVocabularyBook(selectedId.value)
    books.value = data.items ?? books.value
    emit('changed', selectedId.value)
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isSwitching.value = false
  }
}

onMounted(() => {
  void loadBooks()
})
</script>

<template>
  <div class="book-select" data-testid="vocabulary-book-select">
    <label class="book-select__field">
      <span class="book-select__label">当前词书</span>
      <select
        v-model="selectedId"
        class="book-select__input"
        :disabled="isLoading || isSwitching || books.length === 0"
        data-testid="vocabulary-book-input"
        @change="onSelect"
      >
        <option v-if="books.length === 0" value="">
          {{ isLoading ? '正在加载词书…' : '暂无词书' }}
        </option>
        <option v-for="book in books" :key="book.bookId" :value="book.bookId">
          {{ book.name }}（{{ book.wordCount }} 词）
        </option>
      </select>
    </label>
    <p v-if="currentBook()?.description" class="book-select__hint">
      {{ currentBook()?.description }}
    </p>
    <p v-if="errorMessage" class="book-select__error" role="alert">
      {{ errorMessage }}
    </p>
  </div>
</template>

<style scoped>
.book-select {
  display: grid;
  gap: 0.35rem;
}

.book-select__field {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

.book-select__label {
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
  white-space: nowrap;
}

.book-select__input {
  min-width: 12rem;
  max-width: 100%;
  padding: 0.4rem 0.7rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
}

.book-select__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.book-select__error {
  margin: 0;
  color: var(--color-danger);
  font-size: 0.8rem;
}
</style>
