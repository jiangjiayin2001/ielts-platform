<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

import { ApiClientError } from '../api/http'
import type { VocabularyFolder } from '../api/types'
import {
  addVocabularyFavorite,
  createVocabularyFolder,
  listVocabularyFolders,
  setVocabularyFavoriteFolder,
} from '../api/vocabulary'
import AppButton from './AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'

/**
 * 收藏时顺手选分类的小面板。
 *
 * 点「收藏」不再直接塞进生词本，而是先问一句「收藏到哪个分类」：
 * 未分类 / 已有分类 / 现场新建都行，选中后一次请求就落库
 * （后端 PUT /favorites/{wordId}/folder 本身就带「没收藏就先收藏」的语义）。
 */
const props = defineProps<{ wordId: string; word?: string; inline?: boolean }>()

const emit = defineEmits<{
  (event: 'done', folderName: string | null): void
  (event: 'close'): void
}>()

const folders = ref<VocabularyFolder[]>([])
const loading = ref(true)
const saving = ref('')
const error = ref('')
const creating = ref(false)
const newFolderName = ref('')
const createError = ref('')

function toErrorMessage(value: unknown): string {
  if (value instanceof ApiClientError) {
    return formatErrorMessage(value.code)
  }
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadFolders(): Promise<void> {
  loading.value = true
  try {
    const data = await listVocabularyFolders()
    folders.value = data.items ?? []
  } catch (value) {
    error.value = toErrorMessage(value)
  } finally {
    loading.value = false
  }
}

async function saveTo(folder: VocabularyFolder | null): Promise<void> {
  if (saving.value) return
  saving.value = folder ? folder.id : 'NONE'
  error.value = ''
  try {
    if (folder) {
      await setVocabularyFavoriteFolder(props.wordId, folder.id)
      emit('done', folder.name)
    } else {
      await addVocabularyFavorite(props.wordId)
      emit('done', null)
    }
  } catch (value) {
    error.value = toErrorMessage(value)
  } finally {
    saving.value = ''
  }
}

async function createAndSave(): Promise<void> {
  const name = newFolderName.value.trim()
  if (!name) {
    createError.value = '给分类起个名字吧'
    return
  }
  createError.value = ''
  saving.value = 'CREATE'
  try {
    const created = await createVocabularyFolder(name)
    await setVocabularyFavoriteFolder(props.wordId, created.id)
    emit('done', created.name)
  } catch (value) {
    createError.value = toErrorMessage(value)
  } finally {
    saving.value = ''
  }
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    emit('close')
  }
}

onMounted(() => {
  void loadFolders()
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <div
    class="folder-picker"
    :class="{ 'folder-picker--inline': inline }"
    data-testid="favorite-folder-picker"
  >
    <div v-if="!inline" class="folder-picker__backdrop" @click="emit('close')"></div>
    <div class="folder-picker__panel" role="dialog" aria-label="收藏到哪个分类">
      <p class="folder-picker__title">
        收藏<span v-if="word">「{{ word }}」</span>到
      </p>

      <div v-if="loading" class="folder-picker__hint" role="status">正在加载分类…</div>

      <div v-else class="folder-picker__options">
        <button
          type="button"
          class="folder-picker__option"
          :disabled="saving !== ''"
          data-testid="favorite-folder-none"
          @click="saveTo(null)"
        >
          未分类
        </button>
        <button
          v-for="folder in folders"
          :key="folder.id"
          type="button"
          class="folder-picker__option"
          :disabled="saving !== ''"
          :data-testid="`favorite-folder-${folder.id}`"
          @click="saveTo(folder)"
        >
          <span class="folder-picker__name">{{ folder.name }}</span>
          <span class="folder-picker__count">{{ folder.wordCount }}</span>
        </button>
      </div>

      <p v-if="!loading && folders.length === 0" class="folder-picker__hint">
        还没有分类，可以在下面新建一个
      </p>

      <form v-if="creating" class="folder-picker__create" @submit.prevent="createAndSave">
        <input
          v-model="newFolderName"
          type="text"
          maxlength="20"
          placeholder="分类名，如 写作高频"
          class="folder-picker__input"
          data-testid="favorite-folder-new-input"
        />
        <AppButton
          type="submit"
          :loading="saving === 'CREATE'"
          data-testid="favorite-folder-new-save"
        >
          新建并收藏
        </AppButton>
      </form>
      <button
        v-else
        type="button"
        class="folder-picker__new"
        data-testid="favorite-folder-new-toggle"
        @click="creating = true"
      >
        + 新建分类
      </button>

      <p v-if="createError" class="folder-picker__error" role="alert">{{ createError }}</p>
      <p v-if="error" class="folder-picker__error" role="alert" data-testid="favorite-folder-error">
        {{ error }}
      </p>
    </div>
  </div>
</template>

<style scoped>
.folder-picker {
  position: absolute;
  top: calc(100% + 0.4rem);
  right: 0;
  z-index: 30;
}

.folder-picker__backdrop {
  position: fixed;
  inset: 0;
  background: transparent;
}

/* 抽屉里没有足够悬停空间，改成直接铺在按钮下方的一块面板。 */
.folder-picker--inline {
  position: static;
  display: block;
}

.folder-picker--inline .folder-picker__panel {
  width: 100%;
}

.folder-picker__panel {
  position: relative;
  display: grid;
  gap: 0.5rem;
  width: 15rem;
  padding: 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: 0 18px 40px rgba(15, 23, 42, 0.16);
  text-align: left;
}

.folder-picker__title {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.folder-picker__options {
  display: grid;
  gap: 0.3rem;
  max-height: 11rem;
  overflow-y: auto;
}

.folder-picker__option {
  display: flex;
  gap: 0.5rem;
  align-items: center;
  justify-content: space-between;
  padding: 0.45rem 0.6rem;
  color: var(--color-text);
  background: var(--color-surface-soft, rgba(15, 23, 42, 0.03));
  border: 1px solid transparent;
  border-radius: 0.55rem;
  font-size: 0.9rem;
  text-align: left;
  cursor: pointer;
}

.folder-picker__option:hover:not(:disabled) {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.folder-picker__option:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.folder-picker__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.folder-picker__count {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
}

.folder-picker__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.folder-picker__create {
  display: grid;
  gap: 0.4rem;
}

.folder-picker__input {
  width: 100%;
  padding: 0.45rem 0.6rem;
  border: 1px solid var(--color-border);
  border-radius: 0.55rem;
  font-size: 0.88rem;
}

.folder-picker__new {
  justify-self: start;
  padding: 0.25rem 0;
  color: var(--color-primary);
  background: none;
  border: none;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.folder-picker__error {
  margin: 0;
  color: var(--color-danger, #dc2626);
  font-size: 0.78rem;
}
</style>
