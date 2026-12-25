<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { VocabularyFolder, VocabularyNotebookItem } from '../api/types'
import {
  createVocabularyFolder,
  deleteVocabularyFolder,
  getVocabularyNotebook,
  listVocabularyFolders,
  removeVocabularyFavorite,
  renameVocabularyFolder,
  setVocabularyFavoriteFolder,
} from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { formatDateTime } from '../utils/format'
import { playWordPronunciation } from '../utils/pronunciation'

type FolderScope = 'ALL' | 'NONE' | string

const items = ref<VocabularyNotebookItem[]>([])
const folders = ref<VocabularyFolder[]>([])
const folderScope = ref<FolderScope>('ALL')
const isLoading = ref(true)
const loadError = ref('')
const actionError = ref('')
const pendingWordId = ref('')
const folderDialogOpen = ref(false)
const folderDialogMode = ref<'create' | 'rename'>('create')
const folderNameInput = ref('')
const folderDialogError = ref('')
const folderSaving = ref(false)
const editingFolderId = ref('')
const movingWordId = ref('')
const manageOpen = ref(false)

const unfiledCount = computed(() => items.value.filter((item) => !item.folderId).length)

/** 当前分类下的条数。 */
const visibleCount = computed(() => items.value.length)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function folderLabelOf(folderId: string): string {
  return folders.value.find((folder) => folder.id === folderId)?.name ?? ''
}

function scopeQuery(): string | null {
  if (folderScope.value === 'ALL') return null
  if (folderScope.value === 'NONE') return 'none'
  return folderScope.value
}

async function loadFolders(): Promise<void> {
  try {
    const data = await listVocabularyFolders()
    folders.value = data.items ?? []
  } catch {
    // 分类加载失败不影响看生词，列表本身照常显示。
    folders.value = []
  }
}

async function loadNotebook(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  actionError.value = ''
  try {
    const data = await getVocabularyNotebook(200, scopeQuery())
    items.value = data.items ?? []
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function reloadAll(): Promise<void> {
  await Promise.all([loadNotebook(), loadFolders()])
}

function selectScope(scope: FolderScope): void {
  folderScope.value = scope
  void loadNotebook()
}

async function cancelFavorite(item: VocabularyNotebookItem): Promise<void> {
  if (item.source !== 'FAVORITE' || pendingWordId.value) return
  pendingWordId.value = item.wordId
  actionError.value = ''
  try {
    await removeVocabularyFavorite(item.wordId)
    items.value = items.value.filter((entry) => entry.wordId !== item.wordId)
    await loadFolders()
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    pendingWordId.value = ''
  }
}

/** 改了分类马上生效，同时刷新各分类的词数。 */
async function moveToFolder(item: VocabularyNotebookItem, folderId: string): Promise<void> {
  if (movingWordId.value) return
  const target = folderId || null
  if ((item.folderId ?? '') === (target ?? '')) return
  movingWordId.value = item.wordId
  actionError.value = ''
  try {
    await setVocabularyFavoriteFolder(item.wordId, target)
    items.value = items.value.map((entry) =>
      entry.wordId === item.wordId
        ? {
            ...entry,
            source: 'FAVORITE',
            folderId: target,
            folderName: target ? folderLabelOf(target) : null,
          }
        : entry,
    )
    await loadFolders()
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    movingWordId.value = ''
  }
}

function openCreateFolder(): void {
  folderDialogMode.value = 'create'
  editingFolderId.value = ''
  folderNameInput.value = ''
  folderDialogError.value = ''
  folderDialogOpen.value = true
}

function openRenameFolder(folder: VocabularyFolder): void {
  folderDialogMode.value = 'rename'
  editingFolderId.value = folder.id
  folderNameInput.value = folder.name
  folderDialogError.value = ''
  folderDialogOpen.value = true
}

function closeFolderDialog(): void {
  if (folderSaving.value) return
  folderDialogOpen.value = false
}

async function submitFolder(): Promise<void> {
  const name = folderNameInput.value.trim()
  if (!name) {
    folderDialogError.value = '给分类起个名字吧'
    return
  }
  folderSaving.value = true
  folderDialogError.value = ''
  try {
    if (folderDialogMode.value === 'create') {
      const created = await createVocabularyFolder(name)
      folders.value = [...folders.value, created]
    } else {
      const renamed = await renameVocabularyFolder(editingFolderId.value, name)
      folders.value = folders.value.map((folder) =>
        folder.id === renamed.id ? { ...folder, name: renamed.name } : folder,
      )
      items.value = items.value.map((entry) =>
        entry.folderId === renamed.id ? { ...entry, folderName: renamed.name } : entry,
      )
    }
    folderDialogOpen.value = false
  } catch (error) {
    folderDialogError.value = toErrorMessage(error)
  } finally {
    folderSaving.value = false
  }
}

async function removeFolder(folder: VocabularyFolder): Promise<void> {
  if (folderSaving.value) return
  folderSaving.value = true
  actionError.value = ''
  try {
    await deleteVocabularyFolder(folder.id)
    folders.value = folders.value.filter((entry) => entry.id !== folder.id)
    if (folderScope.value === folder.id) {
      folderScope.value = 'ALL'
      await loadNotebook()
    } else {
      items.value = items.value.map((entry) =>
        entry.folderId === folder.id ? { ...entry, folderId: null, folderName: null } : entry,
      )
    }
    await loadFolders()
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    folderSaving.value = false
  }
}

function speak(item: VocabularyNotebookItem): void {
  playWordPronunciation({ word: item.word })
}

onMounted(() => {
  void reloadAll()
})
</script>

<template>
  <main class="notebook-page">
    <header class="notebook-page__header">
      <p class="auth-eyebrow">学员空间</p>
      <h1 class="auth-title">生词本</h1>
      <p class="notebook-page__subtitle">
        这里放你主动收藏的词，可以自己建分类整理；每天想复习就去「每日复习」。
      </p>
    </header>

    <section class="notebook-folders" aria-label="生词分类">
      <div class="notebook-folders__bar">
        <button
          type="button"
          class="notebook-chip"
          :class="{ 'notebook-chip--active': folderScope === 'ALL' }"
          data-testid="folder-scope-ALL"
          @click="selectScope('ALL')"
        >
          全部
          <span class="notebook-chip__count">{{ items.length }}</span>
        </button>
        <button
          type="button"
          class="notebook-chip"
          :class="{ 'notebook-chip--active': folderScope === 'NONE' }"
          data-testid="folder-scope-NONE"
          @click="selectScope('NONE')"
        >
          未分类
          <span class="notebook-chip__count">{{ unfiledCount }}</span>
        </button>
        <button
          v-for="folder in folders"
          :key="folder.id"
          type="button"
          class="notebook-chip"
          :class="{ 'notebook-chip--active': folderScope === folder.id }"
          :data-testid="`folder-scope-${folder.id}`"
          @click="selectScope(folder.id)"
        >
          {{ folder.name }}
          <span class="notebook-chip__count">{{ folder.wordCount }}</span>
        </button>
        <button
          type="button"
          class="notebook-chip notebook-chip--add"
          data-testid="folder-create"
          @click="openCreateFolder"
        >
          <span class="notebook-chip__plus" aria-hidden="true">+</span>
          新建分类
        </button>
      </div>

      <div v-if="folders.length > 0 && manageOpen" class="notebook-folders__manage">
        <div class="notebook-folders__manage-list">
          <span v-for="folder in folders" :key="folder.id" class="notebook-folders__item">
            {{ folder.name }}
            <button
              type="button"
              class="notebook-folders__link"
              :data-testid="`folder-rename-${folder.id}`"
              @click="openRenameFolder(folder)"
            >
              重命名
            </button>
            <button
              type="button"
              class="notebook-folders__link notebook-folders__link--danger"
              :data-testid="`folder-delete-${folder.id}`"
              @click="removeFolder(folder)"
            >
              删除
            </button>
          </span>
        </div>
      </div>
    </section>

    <div class="notebook-summary">
      <span data-testid="notebook-count">共 {{ visibleCount }} 条</span>
      <div class="notebook-summary__actions">
        <button
          v-if="folders.length > 0"
          type="button"
          class="notebook-summary__manage"
          :aria-expanded="manageOpen ? 'true' : 'false'"
          data-testid="folder-manage-toggle"
          @click="manageOpen = !manageOpen"
        >
          {{ manageOpen ? '收起分类管理' : '管理分类' }}
        </button>
        <RouterLink
          class="notebook-summary__review"
          :to="ROUTES.STUDENT_VOCABULARY_REVIEW"
          data-testid="notebook-review-link"
        >
          去每日复习
        </RouterLink>
        <RouterLink
          class="notebook-summary__review"
          :to="ROUTES.STUDENT_VOCABULARY_MISTAKES"
          data-testid="notebook-mistakes-link"
        >
          错词本
        </RouterLink>
        <RouterLink
          class="notebook-summary__review"
          :to="ROUTES.STUDENT_VOCABULARY_REPORT"
          data-testid="notebook-report-link"
        >
          学习报告
        </RouterLink>
      </div>
    </div>

    <p v-if="actionError" class="form-alert" role="alert" data-testid="notebook-action-error">
      {{ actionError }}
    </p>

    <section class="notebook-stage" aria-label="生词本列表">
      <div v-if="isLoading" class="notebook-state" role="status" data-testid="notebook-loading">
        正在加载生词本…
      </div>

      <div
        v-else-if="loadError"
        class="notebook-state notebook-state--error"
        role="alert"
        data-testid="notebook-error"
      >
        <p class="notebook-state__text">{{ loadError }}</p>
        <AppButton
          type="button"
          variant="secondary"
          class="notebook-inline-button"
          data-testid="notebook-retry"
          @click="reloadAll"
        >
          重试
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="notebook-state" data-testid="notebook-empty">
        <p class="notebook-state__text">
          {{
            folderScope === 'ALL'
              ? '还没有收藏的生词，去背单词时点「收藏」就会出现在这里'
              : '这个分类下还没有单词'
          }}
        </p>
        <RouterLink
          class="notebook-empty__action"
          :to="ROUTES.STUDENT_VOCABULARY"
          data-testid="notebook-go-vocabulary"
        >
          去背单词
        </RouterLink>
      </div>

      <ul v-else class="notebook-list" data-testid="notebook-list">
        <li
          v-for="item in items"
          :key="item.wordId"
          class="notebook-item"
          :data-testid="`notebook-item-${item.wordId}`"
        >
          <div class="notebook-item__main">
            <div class="notebook-item__title-row">
              <h2 class="notebook-item__word">{{ item.word }}</h2>
              <span
                v-if="item.folderName"
                class="notebook-item__folder"
                :data-testid="`notebook-folder-tag-${item.wordId}`"
              >
                {{ item.folderName }}
              </span>
            </div>
            <p v-if="item.phonetic" class="notebook-item__phonetic">{{ item.phonetic }}</p>
            <p class="notebook-item__meaning">{{ item.meaningZh }}</p>
            <div
              v-if="item.meaningEn || item.collocation || item.exampleSentence"
              class="notebook-item__usage"
              :data-testid="`notebook-usage-${item.wordId}`"
            >
              <p v-if="item.meaningEn" class="notebook-item__definition">{{ item.meaningEn }}</p>
              <p v-if="item.collocation" class="notebook-item__collocation">
                <span class="notebook-item__usage-label">搭配</span>{{ item.collocation }}
              </p>
              <p v-if="item.exampleSentence" class="notebook-item__example">
                {{ item.exampleSentence }}
              </p>
              <p v-if="item.exampleTranslation" class="notebook-item__example-cn">
                {{ item.exampleTranslation }}
              </p>
            </div>
            <p class="notebook-item__meta">
              阶段 {{ item.stage }} / 5 ·
              {{
                item.lastReviewedAt
                  ? `最近学习 ${formatDateTime(item.lastReviewedAt)}`
                  : '还没开始学'
              }}
            </p>
          </div>

          <div class="notebook-item__actions">
            <label class="notebook-item__select">
              <span class="notebook-item__select-label">分类</span>
              <select
                class="notebook-item__select-input"
                :disabled="movingWordId === item.wordId"
                :value="item.folderId ?? ''"
                :data-testid="`notebook-folder-select-${item.wordId}`"
                @change="moveToFolder(item, ($event.target as HTMLSelectElement).value)"
              >
                <option value="">未分类</option>
                <option v-for="folder in folders" :key="folder.id" :value="folder.id">
                  {{ folder.name }}
                </option>
              </select>
            </label>
            <button
              type="button"
              class="notebook-item__button"
              :aria-label="`朗读单词 ${item.word}`"
              :data-testid="`notebook-speak-${item.wordId}`"
              @click="speak(item)"
            >
              朗读
            </button>
            <button
              v-if="item.source === 'FAVORITE'"
              type="button"
              class="notebook-item__button notebook-item__button--danger"
              :disabled="pendingWordId === item.wordId"
              :aria-label="`取消收藏 ${item.word}`"
              :data-testid="`notebook-unfavorite-${item.wordId}`"
              @click="cancelFavorite(item)"
            >
              取消收藏
            </button>
          </div>
        </li>
      </ul>
    </section>

    <div
      v-if="folderDialogOpen"
      class="notebook-modal"
      role="dialog"
      aria-modal="true"
      aria-labelledby="notebook-folder-title"
      data-testid="folder-dialog"
    >
      <div class="notebook-modal__backdrop" @click="closeFolderDialog"></div>
      <form class="notebook-modal__panel" @submit.prevent="submitFolder">
        <h2 id="notebook-folder-title" class="notebook-modal__title">
          {{ folderDialogMode === 'create' ? '新建分类' : '重命名分类' }}
        </h2>
        <label class="notebook-modal__field">
          <span>分类名</span>
          <input
            v-model="folderNameInput"
            type="text"
            maxlength="40"
            placeholder="例如：科技、教育、写作高频"
            data-testid="folder-dialog-input"
          />
        </label>
        <p v-if="folderDialogError" class="form-alert" role="alert">
          {{ folderDialogError }}
        </p>
        <div class="notebook-modal__actions">
          <button type="button" class="notebook-modal__cancel" @click="closeFolderDialog">
            取消
          </button>
          <AppButton type="submit" :loading="folderSaving" data-testid="folder-dialog-submit">
            {{ folderDialogMode === 'create' ? '创建' : '保存' }}
          </AppButton>
        </div>
      </form>
    </div>
  </main>
</template>

<style scoped>
.notebook-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.notebook-page__header {
  text-align: left;
}

.notebook-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.notebook-folders {
  display: grid;
  gap: 0.6rem;
}

/* 分类做成「卡片胶囊」：白底细边、图标位 + 名字 + 数量徽章，选中换成渐变主色，
   比原来的灰胶囊更像 App 里的收藏夹入口。 */
.notebook-folders__bar {
  display: flex;
  flex-wrap: wrap;
  gap: 0.55rem;
}

.notebook-chip {
  display: inline-flex;
  gap: 0.45rem;
  align-items: center;
  padding: 0.55rem 1rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.9rem;
  font-weight: 650;
  box-shadow: 0 1px 2px rgb(16 24 40 / 4%);
  cursor: pointer;
  transition:
    transform 0.16s ease,
    box-shadow 0.16s ease,
    border-color 0.16s ease;
}

.notebook-chip:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
  box-shadow: 0 6px 16px rgb(47 111 237 / 12%);
  transform: translateY(-1px);
}

.notebook-chip--active {
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #6366f1);
  border-color: transparent;
  box-shadow: 0 8px 20px rgb(59 130 246 / 28%);
}

.notebook-chip__count {
  min-width: 1.55rem;
  padding: 0 0.4rem;
  color: #2f6fed;
  background: rgb(59 130 246 / 12%);
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
  line-height: 1.35rem;
  text-align: center;
}

.notebook-chip--active .notebook-chip__count {
  color: #fff;
  background: rgb(255 255 255 / 26%);
}

.notebook-chip--add {
  color: var(--color-primary);
  background: rgb(59 130 246 / 6%);
  border-style: dashed;
  border-color: rgb(59 130 246 / 45%);
  box-shadow: none;
}

.notebook-chip__plus {
  font-size: 1rem;
  font-weight: 700;
  line-height: 1;
}

.notebook-folders__manage {
  display: grid;
  gap: 0.45rem;
  justify-items: start;
}

.notebook-folders__manage-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem 0.9rem;
}

.notebook-folders__item {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.notebook-folders__link {
  padding: 0;
  color: var(--color-primary);
  background: none;
  border: none;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-folders__link--danger {
  color: var(--color-danger);
}

.notebook-summary {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
  font-weight: 600;
}

.notebook-summary__actions {
  display: inline-flex;
  gap: 1rem;
  align-items: center;
}

.notebook-summary__manage {
  padding: 0;
  color: var(--color-text-subtle);
  background: none;
  border: none;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-summary__manage:hover {
  color: var(--color-primary);
}

.notebook-summary__review {
  color: var(--color-primary);
  font-weight: 650;
  text-decoration: none;
}

.notebook-summary__review:hover {
  text-decoration: underline;
}

.notebook-stage {
  display: grid;
  gap: 0.9rem;
  min-height: 15rem;
}

.notebook-state {
  display: grid;
  gap: 0.9rem;
  justify-items: center;
  width: min(100%, 32rem);
  margin: 0 auto;
  padding: 2rem 1.5rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  text-align: center;
}

.notebook-state--error {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
}

.notebook-state__text {
  margin: 0;
  line-height: 1.6;
}

.notebook-inline-button {
  width: auto;
  padding: 0.55rem 1.4rem;
}

.notebook-empty__action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.7rem 1.4rem;
  color: var(--color-surface);
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
  font-weight: 600;
  text-decoration: none;
}

.notebook-empty__action:hover {
  color: var(--color-surface);
  background: var(--color-primary-hover);
}

.notebook-list {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.notebook-item {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 1rem 1.25rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.notebook-item__main {
  min-width: 0;
  flex: 1 1 18rem;
}

.notebook-item__title-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
  align-items: center;
}

.notebook-item__word {
  margin: 0;
  font-size: 1.2rem;
  font-weight: 700;
}

.notebook-item__folder {
  padding: 0.1rem 0.5rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
}

.notebook-item__phonetic {
  margin: 0.2rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.notebook-item__meaning {
  margin: 0.25rem 0 0;
  font-weight: 600;
}

.notebook-item__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

/* 例句区：左侧一道浅色竖线，和单词释义区分开，避免整块糊成一团。 */
.notebook-item__usage {
  display: grid;
  gap: 0.15rem;
  margin: 0.5rem 0 0;
  padding-left: 0.7rem;
  border-left: 2px solid var(--color-border);
}

.notebook-item__definition {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.55;
}

.notebook-item__collocation {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  align-items: baseline;
  margin: 0;
  color: var(--color-primary);
  font-size: 0.88rem;
  font-weight: 600;
}

.notebook-item__usage-label {
  padding: 0 0.35rem;
  color: var(--color-text-subtle);
  background: var(--color-surface-muted, rgba(15, 23, 42, 0.04));
  border-radius: 4px;
  font-size: 0.72rem;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.notebook-item__example {
  margin: 0;
  font-size: 0.92rem;
  line-height: 1.6;
}

.notebook-item__example-cn {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.6;
}

.notebook-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
}

.notebook-item__select {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.notebook-item__select-input {
  padding: 0.35rem 0.6rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.82rem;
}

.notebook-item__button {
  padding: 0.4rem 0.8rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-item__button:hover:not(:disabled) {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.notebook-item__button--danger:hover:not(:disabled) {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
}

.notebook-item__button:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}

.notebook-modal {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  place-items: center;
}

.notebook-modal__backdrop {
  position: absolute;
  inset: 0;
  background: rgb(15 23 42 / 45%);
}

.notebook-modal__panel {
  position: relative;
  display: grid;
  gap: 0.9rem;
  width: min(100% - 2rem, 24rem);
  padding: 1.4rem;
  background: var(--color-surface);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.notebook-modal__title {
  margin: 0;
  font-size: 1.05rem;
}

.notebook-modal__field {
  display: grid;
  gap: 0.35rem;
  font-size: 0.86rem;
  font-weight: 600;
}

.notebook-modal__field input {
  padding: 0.6rem 0.75rem;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
  font-weight: 500;
}

.notebook-modal__actions {
  display: flex;
  gap: 0.6rem;
  justify-content: flex-end;
}

.notebook-modal__cancel {
  padding: 0.5rem 1rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
}

@media (max-width: 640px) {
  .notebook-item {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
