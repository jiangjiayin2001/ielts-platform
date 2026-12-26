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
import { playWordPronunciation } from '../utils/pronunciation'

type FolderScope = 'ALL' | 'NONE' | string
type SortKey = 'recent' | 'added' | 'alpha'

const STAGE_OPTIONS = [
  { value: 'ALL', label: '全部阶段' },
  { value: '0', label: '未开始' },
  { value: '1', label: '阶段 1' },
  { value: '2', label: '阶段 2' },
  { value: '3', label: '阶段 3' },
  { value: '4', label: '阶段 4' },
  { value: '5', label: '阶段 5' },
]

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

/** 列表内的筛选与排序都在本地做：生词本一次最多 200 条，够快也不用来回请求。 */
const keywordInput = ref('')
const stageFilter = ref('ALL')
const sortBy = ref<SortKey>('recent')
/** 展开看了用法的行（例句、搭配默认收起，列表才能保持紧凑）。 */
const expandedIds = ref<string[]>([])
/** 批量管理模式：勾选后一次性移动分类或移出生词本。 */
const batchMode = ref(false)
const selectedIds = ref<string[]>([])
const batchFolder = ref('')
const batchBusy = ref(false)

const unfiledCount = computed(() => items.value.filter((item) => !item.folderId).length)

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

function timeOf(value?: string | null): number {
  if (!value) return 0
  const stamp = Date.parse(value)
  return Number.isNaN(stamp) ? 0 : stamp
}

/** 相对时间：行内只放最短的说法，日期才展开成月-日。 */
function relativeDay(value?: string | null): string {
  if (!value) return '未学过'
  const stamp = Date.parse(value)
  if (Number.isNaN(stamp)) return '未学过'
  const days = Math.floor((Date.now() - stamp) / 86_400_000)
  if (days <= 0) return '今天'
  if (days === 1) return '昨天'
  if (days < 30) return `${days} 天前`
  return new Date(stamp).toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
}

const searchedItems = computed(() => {
  const keyword = keywordInput.value.trim().toLowerCase()
  const stage = stageFilter.value
  return items.value.filter((item) => {
    if (stage !== 'ALL' && String(item.stage) !== stage) return false
    if (!keyword) return true
    return [item.word, item.meaningZh, item.meaningEn ?? '', item.collocation ?? ''].some((field) =>
      field.toLowerCase().includes(keyword),
    )
  })
})

/** 排序：最近复习 / 添加时间（收藏时间）/ 字母；没有时间的排最后，不假装有数据。 */
const visibleItems = computed(() => {
  const list = [...searchedItems.value]
  if (sortBy.value === 'alpha') return list.sort((a, b) => a.word.localeCompare(b.word))
  if (sortBy.value === 'added') {
    return list.sort((a, b) => timeOf(b.favoritedAt) - timeOf(a.favoritedAt))
  }
  return list.sort((a, b) => timeOf(b.lastReviewedAt) - timeOf(a.lastReviewedAt))
})

const visibleCount = computed(() => visibleItems.value.length)

function isOpen(wordId: string): boolean {
  return expandedIds.value.includes(wordId)
}

function toggleOpen(wordId: string): void {
  expandedIds.value = isOpen(wordId)
    ? expandedIds.value.filter((id) => id !== wordId)
    : [...expandedIds.value, wordId]
}

function isSelected(wordId: string): boolean {
  return selectedIds.value.includes(wordId)
}

function toggleSelect(wordId: string): void {
  selectedIds.value = isSelected(wordId)
    ? selectedIds.value.filter((id) => id !== wordId)
    : [...selectedIds.value, wordId]
}

function selectAllVisible(): void {
  selectedIds.value = visibleItems.value.map((item) => item.wordId)
}

function clearSelection(): void {
  selectedIds.value = []
}

function toggleBatch(): void {
  batchMode.value = !batchMode.value
  selectedIds.value = []
  batchFolder.value = ''
}

function resetFilters(): void {
  keywordInput.value = ''
  stageFilter.value = 'ALL'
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
    selectedIds.value = []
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
    selectedIds.value = selectedIds.value.filter((id) => id !== item.wordId)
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

/** 批量移动到某个分类；未分类就传 null。 */
async function applyBatchMove(): Promise<void> {
  if (batchBusy.value || selectedIds.value.length === 0) return
  const target = batchFolder.value || null
  const targets = items.value.filter((item) => selectedIds.value.includes(item.wordId))
  if (targets.length === 0) return
  batchBusy.value = true
  actionError.value = ''
  try {
    for (const item of targets) {
      await setVocabularyFavoriteFolder(item.wordId, target)
    }
    const name = target ? folderLabelOf(target) : '未分类'
    items.value = items.value.map((entry) =>
      selectedIds.value.includes(entry.wordId)
        ? { ...entry, source: 'FAVORITE', folderId: target, folderName: target ? name : null }
        : entry,
    )
    selectedIds.value = []
    await loadFolders()
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    batchBusy.value = false
  }
}

/** 批量移出生词本（等于取消收藏）。 */
async function applyBatchRemove(): Promise<void> {
  if (batchBusy.value || selectedIds.value.length === 0) return
  const ids = [...selectedIds.value]
  batchBusy.value = true
  actionError.value = ''
  try {
    for (const wordId of ids) {
      await removeVocabularyFavorite(wordId)
    }
    items.value = items.value.filter((entry) => !ids.includes(entry.wordId))
    selectedIds.value = []
    await loadFolders()
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    batchBusy.value = false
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

/** 删分类不删词：分类下的词回到「未分类」，学生收藏的内容不会跟着没。 */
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

/** 展开区左侧标签用的主音标：优先英音，老数据只有单字段时退回它。 */
function primaryPhonetic(item: VocabularyNotebookItem): string {
  return item.phoneticUk || item.phonetic || item.phoneticUs || ''
}

/** 这个词有没有这种口音的东西可看：音标或音频任一存在就算有。 */
function hasAccent(item: VocabularyNotebookItem, accent: 'uk' | 'us'): boolean {
  return accent === 'uk'
    ? Boolean(item.phoneticUk || item.phonetic || item.audioUkUrl)
    : Boolean(item.phoneticUs || item.audioUsUrl)
}

/** 按口音单独发音：只把这一种口音的音频交给播放器，没有再走在线词典兜底。 */
function speakAccent(item: VocabularyNotebookItem, accent: 'uk' | 'us'): void {
  playWordPronunciation({
    word: item.word,
    audioUkUrl: accent === 'uk' ? item.audioUkUrl : null,
    audioUsUrl: accent === 'us' ? item.audioUsUrl : null,
  })
}

onMounted(() => {
  void reloadAll()
})
</script>

<template>
  <main class="notebook-page">
    <header class="notebook-page__header">
      <div>
        <p class="auth-eyebrow">学员空间</p>
        <h1 class="auth-title">生词本</h1>
        <p class="notebook-page__subtitle">
          这里放你主动收藏的词，可以自己建分类整理；点一行展开例句和搭配，想复习就去「每日复习」。
        </p>
      </div>
      <div class="notebook-header__actions">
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
            <span class="notebook-folders__count">{{ folder.wordCount }}</span>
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
        <p class="notebook-folders__hint">删除分类不会删掉词，词会回到「未分类」。</p>
      </div>
    </section>

    <!-- 工具条：搜索、阶段筛选、排序都放在一行，列表紧跟其后，不再堆大标题。 -->
    <section class="notebook-toolbar" aria-label="筛选与排序">
      <input
        v-model="keywordInput"
        type="search"
        class="notebook-toolbar__search"
        placeholder="搜索单词、中文或英文释义"
        aria-label="搜索单词或释义"
        data-testid="notebook-search-input"
      />
      <label class="notebook-toolbar__field">
        <span>阶段</span>
        <select v-model="stageFilter" data-testid="notebook-stage-filter">
          <option v-for="option in STAGE_OPTIONS" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </label>
      <label class="notebook-toolbar__field">
        <span>排序</span>
        <select v-model="sortBy" data-testid="notebook-sort">
          <option value="recent">最近复习</option>
          <option value="added">添加时间</option>
          <option value="alpha">字母 A–Z</option>
        </select>
      </label>
      <div class="notebook-toolbar__spacer"></div>
      <span class="notebook-toolbar__count" data-testid="notebook-count"
        >共 {{ visibleCount }} 条</span
      >
      <button
        v-if="folders.length > 0"
        type="button"
        class="notebook-toolbar__link"
        :aria-expanded="manageOpen ? 'true' : 'false'"
        data-testid="folder-manage-toggle"
        @click="manageOpen = !manageOpen"
      >
        {{ manageOpen ? '收起分类管理' : '管理分类' }}
      </button>
      <button
        type="button"
        class="notebook-toolbar__link"
        :class="{ 'notebook-toolbar__link--active': batchMode }"
        :aria-pressed="batchMode ? 'true' : 'false'"
        data-testid="notebook-batch-toggle"
        @click="toggleBatch"
      >
        {{ batchMode ? '退出批量' : '批量管理' }}
      </button>
    </section>

    <p v-if="actionError" class="form-alert" role="alert" data-testid="notebook-action-error">
      {{ actionError }}
    </p>

    <div
      v-if="batchMode && selectedIds.length > 0"
      class="notebook-batch"
      data-testid="notebook-batch"
    >
      <span class="notebook-batch__info">已选 {{ selectedIds.length }} 个</span>
      <select
        v-model="batchFolder"
        class="notebook-batch__select"
        data-testid="notebook-batch-folder"
      >
        <option value="">未分类</option>
        <option v-for="folder in folders" :key="folder.id" :value="folder.id">
          {{ folder.name }}
        </option>
      </select>
      <AppButton
        type="button"
        variant="secondary"
        class="notebook-batch__button"
        :loading="batchBusy"
        data-testid="notebook-batch-move"
        @click="applyBatchMove"
      >
        移动
      </AppButton>
      <button
        type="button"
        class="notebook-batch__danger"
        :disabled="batchBusy"
        data-testid="notebook-batch-remove"
        @click="applyBatchRemove"
      >
        移出生词本
      </button>
      <button type="button" class="notebook-batch__link" @click="clearSelection">取消选择</button>
      <button type="button" class="notebook-batch__link" @click="selectAllVisible">
        全选当前 {{ visibleCount }} 个
      </button>
    </div>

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

      <div v-else-if="visibleCount === 0" class="notebook-state" data-testid="notebook-no-match">
        <p class="notebook-state__text">没有匹配的生词，换个关键词或阶段试试。</p>
        <button
          type="button"
          class="notebook-reset"
          data-testid="notebook-reset"
          @click="resetFilters"
        >
          清除筛选
        </button>
      </div>

      <ul v-else class="notebook-list" data-testid="notebook-list">
        <li
          v-for="item in visibleItems"
          :key="item.wordId"
          class="notebook-row"
          :class="{
            'notebook-row--open': isOpen(item.wordId),
            'notebook-row--batch': batchMode,
          }"
          :data-testid="`notebook-item-${item.wordId}`"
        >
          <label v-if="batchMode" class="notebook-row__check">
            <input
              type="checkbox"
              :checked="isSelected(item.wordId)"
              :aria-label="`选择 ${item.word}`"
              :data-testid="`notebook-select-${item.wordId}`"
              @change="toggleSelect(item.wordId)"
            />
          </label>

          <button
            type="button"
            class="notebook-row__summary"
            :aria-expanded="isOpen(item.wordId) ? 'true' : 'false'"
            :data-testid="`notebook-expand-${item.wordId}`"
            @click="toggleOpen(item.wordId)"
          >
            <span class="notebook-row__word">{{ item.word }}</span>
            <span
              v-if="item.partOfSpeech"
              class="notebook-row__pos"
              :data-testid="`notebook-pos-${item.wordId}`"
              >{{ item.partOfSpeech }}</span
            >
            <span v-if="primaryPhonetic(item)" class="notebook-row__phonetic">{{
              primaryPhonetic(item)
            }}</span>
            <span class="notebook-row__meaning">{{ item.meaningZh }}</span>
          </button>

          <div class="notebook-row__meta">
            <span
              v-if="item.folderName"
              class="notebook-row__folder"
              :data-testid="`notebook-folder-tag-${item.wordId}`"
            >
              {{ item.folderName }}
            </span>
            <span class="notebook-row__stage">阶段 {{ item.stage }} / 5</span>
            <span class="notebook-row__time">{{ relativeDay(item.lastReviewedAt) }}</span>
          </div>

          <div class="notebook-row__actions">
            <select
              class="notebook-row__select"
              :disabled="movingWordId === item.wordId"
              :value="item.folderId ?? ''"
              :aria-label="`${item.word} 的分类`"
              :data-testid="`notebook-folder-select-${item.wordId}`"
              @change="moveToFolder(item, ($event.target as HTMLSelectElement).value)"
            >
              <option value="">未分类</option>
              <option v-for="folder in folders" :key="folder.id" :value="folder.id">
                {{ folder.name }}
              </option>
            </select>
            <button
              type="button"
              class="notebook-row__icon"
              :aria-label="`朗读单词 ${item.word}`"
              :data-testid="`notebook-speak-${item.wordId}`"
              @click="speak(item)"
            >
              🔊
            </button>
            <button
              v-if="item.source === 'FAVORITE'"
              type="button"
              class="notebook-row__icon notebook-row__icon--danger"
              :disabled="pendingWordId === item.wordId"
              :aria-label="`取消收藏 ${item.word}`"
              :data-testid="`notebook-unfavorite-${item.wordId}`"
              @click="cancelFavorite(item)"
            >
              ✕
            </button>
          </div>

          <div class="notebook-row__usage" :data-testid="`notebook-usage-${item.wordId}`">
            <div class="notebook-row__detail-head">
              <div
                class="notebook-row__phonetics"
                :data-testid="`notebook-phonetics-${item.wordId}`"
              >
                <span v-if="hasAccent(item, 'uk')" class="notebook-row__accent">
                  <span class="notebook-row__accent-tag">英</span>
                  <span
                    class="notebook-row__accent-ipa"
                    :data-testid="`notebook-ipa-uk-${item.wordId}`"
                    >{{ item.phoneticUk || item.phonetic || '—' }}</span
                  >
                  <button
                    type="button"
                    class="notebook-row__accent-play"
                    :aria-label="`英式发音 ${item.word}`"
                    :data-testid="`notebook-speak-uk-${item.wordId}`"
                    @click="speakAccent(item, 'uk')"
                  >
                    🔊
                  </button>
                </span>
                <span v-if="hasAccent(item, 'us')" class="notebook-row__accent">
                  <span class="notebook-row__accent-tag">美</span>
                  <span
                    class="notebook-row__accent-ipa"
                    :data-testid="`notebook-ipa-us-${item.wordId}`"
                    >{{ item.phoneticUs || '—' }}</span
                  >
                  <button
                    type="button"
                    class="notebook-row__accent-play"
                    :aria-label="`美式发音 ${item.word}`"
                    :data-testid="`notebook-speak-us-${item.wordId}`"
                    @click="speakAccent(item, 'us')"
                  >
                    🔊
                  </button>
                </span>
                <span
                  v-if="!hasAccent(item, 'uk') && !hasAccent(item, 'us')"
                  class="notebook-row__accent-ipa notebook-row__accent-ipa--none"
                  :data-testid="`notebook-ipa-none-${item.wordId}`"
                  >暂无音标</span
                >
              </div>
              <ul class="notebook-row__chips">
                <li
                  v-if="item.cefr"
                  class="notebook-row__chip"
                  :data-testid="`notebook-cefr-${item.wordId}`"
                >
                  CEFR {{ item.cefr }}
                </li>
                <li
                  v-if="item.topic"
                  class="notebook-row__chip"
                  :data-testid="`notebook-topic-${item.wordId}`"
                >
                  {{ item.topicLabel || item.topic }}
                </li>
                <li
                  v-for="tag in item.tags ?? []"
                  :key="tag"
                  class="notebook-row__chip notebook-row__chip--tag"
                  :data-testid="`notebook-tag-${item.wordId}-${tag}`"
                >
                  #{{ tag }}
                </li>
              </ul>
            </div>
            <p v-if="item.meaningEn" class="notebook-row__definition">{{ item.meaningEn }}</p>
            <p v-if="item.collocation" class="notebook-row__collocation">
              <span class="notebook-row__label">搭配</span>{{ item.collocation }}
            </p>
            <template v-if="item.exampleSentence">
              <p class="notebook-row__example">{{ item.exampleSentence }}</p>
              <p v-if="item.exampleTranslation" class="notebook-row__example-cn">
                {{ item.exampleTranslation }}
              </p>
            </template>
            <p
              v-else
              class="notebook-row__hint"
              :data-testid="`notebook-no-example-${item.wordId}`"
            >
              词库还没给这个词配例句，先按释义和搭配记住它。
            </p>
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
  gap: 0.9rem;
  width: min(100%, 62rem);
  margin: 0 auto;
  padding: clamp(1rem, 3vw, 2rem) clamp(1rem, 3vw, 2rem) var(--space-8);
}

.notebook-page__header {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-end;
  justify-content: space-between;
}

.notebook-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
}

.notebook-header__actions {
  display: inline-flex;
  gap: 1rem;
  align-items: center;
  padding-bottom: 0.2rem;
}

.notebook-folders {
  display: grid;
  gap: 0.5rem;
}

.notebook-folders__bar {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
}

/* 分类胶囊：白底细边 + 名字 + 数量徽章，选中换成主色实心，一眼看出当前分类。 */
.notebook-chip {
  display: inline-flex;
  gap: 0.4rem;
  align-items: center;
  padding: 0.38rem 0.85rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.85rem;
  font-weight: 600;
  cursor: pointer;
  transition:
    color 0.14s ease,
    border-color 0.14s ease,
    background-color 0.14s ease;
}

.notebook-chip:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.notebook-chip--active {
  color: var(--color-surface);
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.notebook-chip__count {
  min-width: 1.4rem;
  padding: 0 0.35rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 700;
  line-height: 1.25rem;
  text-align: center;
}

.notebook-chip--active .notebook-chip__count {
  color: var(--color-primary);
  background: var(--color-surface);
}

.notebook-chip--add {
  color: var(--color-primary);
  background: transparent;
  border-style: dashed;
  border-color: color-mix(in srgb, var(--color-primary) 45%, transparent);
}

.notebook-chip__plus {
  font-size: 0.95rem;
  font-weight: 700;
  line-height: 1;
}

.notebook-folders__manage {
  display: grid;
  gap: 0.35rem;
  padding: 0.5rem 0.75rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.notebook-folders__manage-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 1rem;
}

.notebook-folders__item {
  display: inline-flex;
  gap: 0.35rem;
  align-items: center;
  color: var(--color-text);
  font-size: 0.82rem;
  font-weight: 600;
}

.notebook-folders__count {
  color: var(--color-text-subtle);
  font-size: 0.75rem;
  font-weight: 600;
}

.notebook-folders__link {
  padding: 0;
  color: var(--color-primary);
  background: none;
  border: none;
  font-family: inherit;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-folders__link--danger {
  color: var(--color-danger);
}

.notebook-folders__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
}

/* 工具条：搜索 + 阶段 + 排序 + 计数 + 管理入口，一行排开。 */
.notebook-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.75rem;
  align-items: center;
  padding: 0.55rem 0.75rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.notebook-toolbar__search {
  flex: 1 1 14rem;
  min-width: 0;
  padding: 0.45rem 0.7rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
}

.notebook-toolbar__field {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 600;
}

.notebook-toolbar__field select {
  padding: 0.35rem 0.5rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.82rem;
}

.notebook-toolbar__spacer {
  flex: 1 1 auto;
}

.notebook-toolbar__count {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.notebook-toolbar__link {
  padding: 0.15rem 0;
  color: var(--color-primary);
  background: none;
  border: none;
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-toolbar__link--active {
  color: var(--color-danger);
}

.notebook-summary__review {
  color: var(--color-primary);
  font-size: 0.84rem;
  font-weight: 600;
  text-decoration: none;
}

.notebook-summary__review:hover {
  text-decoration: underline;
}

/* 批量操作条：勾选后浮在列表上方，动作一目了然。 */
.notebook-batch {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.75rem;
  align-items: center;
  padding: 0.5rem 0.75rem;
  background: var(--color-primary-soft);
  border: 1px solid color-mix(in srgb, var(--color-primary) 35%, transparent);
  border-radius: var(--radius-sm);
}

.notebook-batch__info {
  color: var(--color-primary);
  font-size: 0.84rem;
  font-weight: 700;
}

.notebook-batch__select {
  padding: 0.3rem 0.5rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.82rem;
}

.notebook-batch__button {
  width: auto;
  padding: 0.35rem 0.9rem;
  font-size: 0.82rem;
}

.notebook-batch__danger {
  padding: 0.35rem 0.8rem;
  color: var(--color-danger);
  background: var(--color-surface);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-batch__link {
  padding: 0;
  color: var(--color-text-muted);
  background: none;
  border: none;
  font-family: inherit;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-batch__link:hover {
  color: var(--color-primary);
}

.notebook-stage {
  display: grid;
  gap: 0.6rem;
  min-height: 12rem;
}

.notebook-state {
  display: grid;
  gap: 0.8rem;
  justify-items: center;
  width: min(100%, 30rem);
  margin: 0 auto;
  padding: 1.75rem 1.5rem;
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

.notebook-reset {
  padding: 0.45rem 1rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary);
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.notebook-empty__action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.6rem 1.3rem;
  color: var(--color-surface);
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  font-size: 0.92rem;
  font-weight: 600;
  text-decoration: none;
}

.notebook-empty__action:hover {
  color: var(--color-surface);
  background: var(--color-primary-hover);
}

/* 紧凑列表：整块一张卡，行与行之间只用细线分隔，鼠标移上去才亮次要操作。 */
.notebook-list {
  display: grid;
  margin: 0;
  padding: 0;
  overflow: hidden;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  list-style: none;
}

.notebook-row {
  display: grid;
  grid-template-areas: 'summary meta actions';
  grid-template-columns: minmax(0, 1fr) auto auto;
  gap: 0.15rem 0.75rem;
  align-items: center;
  padding: 0.5rem 0.85rem;
  border-bottom: 1px solid var(--color-border);
  transition: background-color 0.14s ease;
}

/* 批量模式多出勾选列，用命名区域排，避免勾选框出现/消失时列错位。 */
.notebook-row--batch {
  grid-template-areas: 'check summary meta actions';
  grid-template-columns: auto minmax(0, 1fr) auto auto;
}

.notebook-row:last-child {
  border-bottom: none;
}

.notebook-row:hover {
  background: var(--color-surface-muted);
}

.notebook-row--open {
  background: var(--color-surface-muted);
}

.notebook-row__check {
  display: inline-flex;
  grid-area: check;
  align-items: center;
}

.notebook-row__check input {
  width: 1rem;
  height: 1rem;
  accent-color: var(--color-primary);
  cursor: pointer;
}

.notebook-row__summary {
  display: flex;
  grid-area: summary;
  gap: 0.5rem;
  align-items: baseline;
  min-width: 0;
  padding: 0;
  color: inherit;
  background: none;
  border: none;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.notebook-row__word {
  flex: 0 0 auto;
  color: var(--color-text);
  font-size: 1rem;
  font-weight: 700;
}

.notebook-row__phonetic {
  flex: 0 0 auto;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
}

.notebook-row__pos {
  flex: 0 0 auto;
  padding: 0 0.3rem;
  color: var(--color-text-subtle);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 4px;
  font-size: 0.68rem;
  font-weight: 600;
}

.notebook-row__meaning {
  min-width: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.notebook-row__meta {
  display: flex;
  flex-wrap: wrap;
  grid-area: meta;
  gap: 0.35rem;
  align-items: center;
  justify-content: flex-end;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  white-space: nowrap;
}

.notebook-row__folder {
  padding: 0.05rem 0.45rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-weight: 700;
}

.notebook-row__stage {
  padding: 0.05rem 0.45rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-weight: 600;
}

.notebook-row__actions {
  display: flex;
  grid-area: actions;
  gap: 0.3rem;
  align-items: center;
  opacity: 0;
  transition: opacity 0.14s ease;
}

.notebook-row:hover .notebook-row__actions,
.notebook-row:focus-within .notebook-row__actions {
  opacity: 1;
}

.notebook-row__select {
  max-width: 7.5rem;
  padding: 0.2rem 0.35rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 6px;
  font-family: inherit;
  font-size: 0.76rem;
}

.notebook-row__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.6rem;
  height: 1.6rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.72rem;
  cursor: pointer;
}

.notebook-row__icon:hover:not(:disabled) {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.notebook-row__icon--danger:hover:not(:disabled) {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
}

.notebook-row__icon:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

/* 用法区：默认收起，点行才展开；DOM 里始终在，读屏与单测都能拿到内容。 */
.notebook-row__usage {
  display: none;
  grid-column: 1 / -1;
  gap: 0.15rem;
  margin: 0.25rem 0 0.3rem;
  padding-left: 0.7rem;
  border-left: 2px solid var(--color-border);
}

.notebook-row--open .notebook-row__usage {
  display: grid;
}

.notebook-row__definition {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  line-height: 1.55;
}

.notebook-row__collocation {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  align-items: baseline;
  margin: 0;
  color: var(--color-primary);
  font-size: 0.84rem;
  font-weight: 600;
}

.notebook-row__label {
  padding: 0 0.35rem;
  color: var(--color-text-subtle);
  background: var(--color-surface);
  border-radius: 4px;
  font-size: 0.7rem;
  font-weight: 600;
}

.notebook-row__example {
  margin: 0;
  font-size: 0.86rem;
  line-height: 1.55;
}

.notebook-row__example-cn {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  line-height: 1.5;
}

/* 展开区顶部：左双音标发音，右词性/CEFR/主题/标签，一眼看到词条全貌。 */
.notebook-row__detail-head {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem 0.9rem;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 0.2rem;
}

.notebook-row__phonetics {
  display: flex;
  flex-wrap: wrap;
  gap: 0.2rem 0.75rem;
  align-items: center;
}

.notebook-row__accent {
  display: inline-flex;
  gap: 0.28rem;
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.8rem;
}

.notebook-row__accent-tag {
  padding: 0 0.28rem;
  color: var(--color-text-subtle);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 4px;
  font-size: 0.68rem;
  font-weight: 600;
}

.notebook-row__accent-ipa {
  font-family: var(--font-mono, inherit);
  letter-spacing: 0.01em;
}

.notebook-row__accent-ipa--none {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
}

.notebook-row__accent-play {
  padding: 0 0.1rem;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  line-height: 1;
  background: none;
  border: none;
  cursor: pointer;
}

.notebook-row__accent-play:hover {
  color: var(--color-primary);
}

.notebook-row__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 0.3rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.notebook-row__chip {
  padding: 0.05rem 0.45rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 600;
}

.notebook-row__chip--tag {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: transparent;
}

.notebook-row__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  font-style: italic;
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
  font-family: inherit;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
}

@media (max-width: 720px) {
  .notebook-page__header {
    align-items: flex-start;
    flex-direction: column;
  }

  /* 手机：单词占一整行，元信息与操作放第二行，避免把释义挤成省略号。 */
  .notebook-row {
    grid-template-areas:
      'summary summary'
      'meta actions';
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 0.3rem 0.5rem;
  }

  .notebook-row--batch {
    grid-template-areas:
      'check summary'
      'meta actions';
    grid-template-columns: auto minmax(0, 1fr);
  }

  .notebook-row__meta {
    justify-content: flex-start;
  }

  .notebook-row__actions {
    opacity: 1;
  }

  .notebook-row__select {
    max-width: 6rem;
  }
}

/* 窄屏再省一层：分类与阶段够用，时间先让位，保证每行只有两行高。 */
@media (max-width: 480px) {
  .notebook-row__time {
    display: none;
  }

  .notebook-row__meta {
    flex-wrap: nowrap;
    overflow: hidden;
  }
}
</style>
