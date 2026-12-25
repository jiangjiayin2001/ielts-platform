<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { PageMeta, VocabularyLevel, VocabularyLibraryItem, VocabularyTag } from '../api/types'
import { getVocabularyLibrary, getVocabularyTags } from '../api/vocabulary'
import FavoriteFolderPicker from '../components/FavoriteFolderPicker.vue'
import VocabularyBookSelect from '../components/VocabularyBookSelect.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { isSpeechSupported, speakEnglishWord } from '../utils/speech'

const PAGE_SIZE = 20
const CEFR_LEVELS: VocabularyLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2']

function emptyPage(): PageMeta {
  return { page: 0, size: PAGE_SIZE, totalElements: 0, totalPages: 0 }
}

const items = ref<VocabularyLibraryItem[]>([])
const pageMeta = ref<PageMeta>(emptyPage())
const tags = ref<VocabularyTag[]>([])
const tag = ref('')
const cefr = ref<VocabularyLevel | ''>('')
const keywordInput = ref('')
const keyword = ref('')
const isLoading = ref(true)
const loadError = ref('')
const selectedWord = ref<VocabularyLibraryItem | null>(null)
const favoriteMessage = ref('')
/** 点「加入生词本」先选分类，面板自己调接口落库。 */
const favoritePickerOpen = ref(false)
const canSpeak = computed(() => isSpeechSupported())

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function firstLetter(word: string): string {
  return word.trim().slice(0, 1).toUpperCase() || '?'
}

function masteryLabel(item: VocabularyLibraryItem): string {
  if (item.mastered) return '已掌握'
  if (item.state === 'NEW') return '未学'
  return '学习中'
}

function masteryClass(item: VocabularyLibraryItem): string {
  if (item.mastered) return 'library-card__status--mastered'
  if (item.state === 'NEW') return 'library-card__status--new'
  return 'library-card__status--learning'
}

function itemTags(item: VocabularyLibraryItem): string[] {
  const list = item.tags ?? []
  if (list.length > 0) return list
  return item.topicLabel ? [item.topicLabel] : []
}

async function loadLibrary(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await getVocabularyLibrary({
      tag: tag.value,
      cefr: cefr.value,
      keyword: keyword.value,
      page: pageMeta.value.page,
      size: PAGE_SIZE,
    })
    items.value = data.items ?? []
    pageMeta.value = data.page
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function loadTags(): Promise<void> {
  try {
    const data = await getVocabularyTags()
    tags.value = data.items ?? []
  } catch {
    tags.value = []
  }
}

function applyFilters(): void {
  keyword.value = keywordInput.value.trim()
  pageMeta.value = { ...pageMeta.value, page: 0 }
  void loadLibrary()
}

function selectTag(name: string): void {
  tag.value = name
  pageMeta.value = { ...pageMeta.value, page: 0 }
  void loadLibrary()
}

function onCefrChange(): void {
  pageMeta.value = { ...pageMeta.value, page: 0 }
  void loadLibrary()
}

function onBookChanged(): void {
  pageMeta.value = { ...pageMeta.value, page: 0 }
  void loadLibrary()
}

function resetFilters(): void {
  tag.value = ''
  cefr.value = ''
  keywordInput.value = ''
  keyword.value = ''
  pageMeta.value = { ...pageMeta.value, page: 0 }
  void loadLibrary()
}

function goPage(next: number): void {
  if (next < 0 || next >= pageMeta.value.totalPages) return
  pageMeta.value = { ...pageMeta.value, page: next }
  void loadLibrary()
}

function openDrawer(item: VocabularyLibraryItem): void {
  selectedWord.value = item
  favoriteMessage.value = ''
  favoritePickerOpen.value = false
}

function closeDrawer(): void {
  favoritePickerOpen.value = false
  selectedWord.value = null
}

function speak(item: VocabularyLibraryItem): void {
  speakEnglishWord(item.word)
}

function openFavoritePicker(): void {
  if (!selectedWord.value || favoritePickerOpen.value) return
  favoriteMessage.value = ''
  favoritePickerOpen.value = true
}

/** 分类选择面板回调：收藏已由面板完成，这里只更新提示。 */
function onFavoritePicked(folderName: string | null): void {
  favoritePickerOpen.value = false
  favoriteMessage.value = folderName ? `已收藏到「${folderName}」` : '已加入生词本（未分类）'
}

onMounted(() => {
  void loadTags()
  void loadLibrary()
})
</script>

<template>
  <main class="library-page">
    <header class="library-header">
      <div>
        <p class="auth-eyebrow">学员空间</p>
        <h1 class="auth-title">词库</h1>
        <p class="library-header__subtitle">按话题和难度浏览全部单词，点开卡片查看例句和搭配。</p>
      </div>
      <RouterLink
        class="library-header__link"
        :to="ROUTES.STUDENT_VOCABULARY"
        data-testid="library-back-link"
      >
        回到今日学习
      </RouterLink>
    </header>

    <section class="library-filters" aria-label="词库筛选">
      <VocabularyBookSelect @changed="onBookChanged" />

      <form class="library-search" @submit.prevent="applyFilters">
        <input
          v-model="keywordInput"
          type="search"
          class="library-search__input"
          placeholder="搜索单词或中文释义"
          aria-label="搜索单词或中文释义"
          data-testid="library-search-input"
        />
        <button type="submit" class="library-search__button" data-testid="library-search-submit">
          搜索
        </button>
      </form>

      <div class="library-topics" role="group" aria-label="按标签筛选">
        <button
          type="button"
          class="library-chip"
          :class="{ 'library-chip--active': tag === '' }"
          :aria-pressed="tag === '' ? 'true' : 'false'"
          data-testid="library-tag-ALL"
          @click="selectTag('')"
        >
          全部
        </button>
        <button
          v-for="entry in tags"
          :key="entry.tagId"
          type="button"
          class="library-chip"
          :class="{ 'library-chip--active': tag === entry.name }"
          :aria-pressed="tag === entry.name ? 'true' : 'false'"
          :data-testid="`library-tag-${entry.name}`"
          @click="selectTag(entry.name)"
        >
          {{ entry.name }}
        </button>
      </div>

      <label class="library-cefr">
        <span>难度筛选</span>
        <select
          v-model="cefr"
          class="library-cefr__select"
          data-testid="library-cefr"
          @change="onCefrChange"
        >
          <option value="">全部难度</option>
          <option v-for="level in CEFR_LEVELS" :key="level" :value="level">{{ level }}</option>
        </select>
      </label>
    </section>

    <section class="library-stage" aria-label="词库列表">
      <div v-if="isLoading" class="library-state" role="status" data-testid="library-loading">
        正在加载词库…
      </div>

      <div
        v-else-if="loadError"
        class="library-state library-state--error"
        role="alert"
        data-testid="library-error"
      >
        <p class="library-state__text">{{ loadError }}</p>
        <button
          type="button"
          class="library-reset"
          data-testid="library-retry"
          @click="loadLibrary"
        >
          重试
        </button>
      </div>

      <div v-else-if="items.length === 0" class="library-state" data-testid="library-empty">
        <p class="library-state__text">没有找到符合条件的单词，换个筛选条件试试。</p>
        <button
          type="button"
          class="library-reset"
          data-testid="library-reset"
          @click="resetFilters"
        >
          清除筛选
        </button>
      </div>

      <div v-else class="library-grid" data-testid="library-grid">
        <article
          v-for="item in items"
          :key="item.wordId"
          class="library-card"
          role="button"
          tabindex="0"
          :data-testid="`library-card-${item.wordId}`"
          @click="openDrawer(item)"
          @keydown.enter="openDrawer(item)"
        >
          <div class="library-card__cover">
            <img
              v-if="item.illustrationUrl"
              :src="item.illustrationUrl"
              :alt="`${item.word} 的配图`"
              class="library-card__image"
            />
            <span v-else class="library-card__letter" aria-hidden="true">
              {{ firstLetter(item.word) }}
            </span>
          </div>
          <div class="library-card__body">
            <div class="library-card__title-row">
              <h2 class="library-card__word">{{ item.word }}</h2>
              <span
                class="library-card__status"
                :class="masteryClass(item)"
                :data-testid="`library-status-${item.wordId}`"
              ></span>
            </div>
            <p v-if="item.phoneticUs || item.phoneticUk" class="library-card__phonetic">
              {{ item.phoneticUs || item.phoneticUk }}
            </p>
            <p class="library-card__meaning">{{ item.meaningCn }}</p>
            <div class="library-card__tags">
              <span v-for="name in itemTags(item)" :key="name" class="library-card__tag">
                {{ name }}
              </span>
              <span v-if="item.cefr" class="library-card__tag">{{ item.cefr }}</span>
            </div>
            <p class="library-card__mastery-text">{{ masteryLabel(item) }}</p>
          </div>
        </article>
      </div>
    </section>

    <nav v-if="pageMeta.totalPages > 1" class="library-pagination" aria-label="分页">
      <button
        type="button"
        class="library-page-button"
        :disabled="pageMeta.page <= 0"
        data-testid="library-prev"
        @click="goPage(pageMeta.page - 1)"
      >
        上一页
      </button>
      <span class="library-pagination__info" data-testid="library-page-info">
        第 {{ pageMeta.page + 1 }} / {{ pageMeta.totalPages }} 页
      </span>
      <button
        type="button"
        class="library-page-button"
        :disabled="pageMeta.page + 1 >= pageMeta.totalPages"
        data-testid="library-next"
        @click="goPage(pageMeta.page + 1)"
      >
        下一页
      </button>
    </nav>

    <aside
      v-if="selectedWord"
      class="library-drawer"
      role="dialog"
      aria-modal="true"
      aria-label="单词详情"
      data-testid="library-drawer"
    >
      <div class="library-drawer__backdrop" @click="closeDrawer"></div>
      <div class="library-drawer__panel">
        <header class="library-drawer__header">
          <div>
            <p class="library-drawer__topic">
              {{ itemTags(selectedWord).join(' · ') }}
              <span v-if="selectedWord.cefr"> · 难度 {{ selectedWord.cefr }}</span>
            </p>
            <h2 class="library-drawer__word">{{ selectedWord.word }}</h2>
            <p
              v-if="selectedWord.phoneticUk || selectedWord.phoneticUs"
              class="library-drawer__phonetic"
            >
              <span v-if="selectedWord.phoneticUk">英 {{ selectedWord.phoneticUk }}</span>
              <span v-if="selectedWord.phoneticUs">美 {{ selectedWord.phoneticUs }}</span>
            </p>
          </div>
          <button
            type="button"
            class="library-drawer__close"
            aria-label="关闭详情"
            data-testid="library-drawer-close"
            @click="closeDrawer"
          >
            关闭
          </button>
        </header>

        <div class="library-drawer__content">
          <p class="library-drawer__meaning">{{ selectedWord.meaningCn }}</p>
          <p v-if="selectedWord.meaningEn" class="library-drawer__meaning-en">
            {{ selectedWord.meaningEn }}
          </p>
          <p v-if="selectedWord.partOfSpeech" class="library-drawer__meta">
            词性：{{ selectedWord.partOfSpeech }}
          </p>
          <p v-if="selectedWord.collocation" class="library-drawer__meta">
            常用搭配：{{ selectedWord.collocation }}
          </p>
          <div v-if="selectedWord.exampleSentence" class="library-drawer__example">
            <p class="library-drawer__example-sentence">{{ selectedWord.exampleSentence }}</p>
            <p v-if="selectedWord.exampleTranslation" class="library-drawer__example-cn">
              {{ selectedWord.exampleTranslation }}
            </p>
          </div>
          <p class="library-drawer__meta">掌握状态：{{ masteryLabel(selectedWord) }}</p>
          <div class="library-drawer__actions">
            <button
              v-if="canSpeak"
              type="button"
              class="library-drawer__button"
              :aria-label="`朗读单词 ${selectedWord.word}`"
              data-testid="library-speak"
              @click="speak(selectedWord)"
            >
              朗读发音
            </button>
            <button
              type="button"
              class="library-drawer__button library-drawer__button--primary"
              data-testid="library-add-favorite"
              @click="openFavoritePicker"
            >
              加入生词本
            </button>
          </div>
          <FavoriteFolderPicker
            v-if="favoritePickerOpen"
            :word-id="selectedWord.wordId"
            :word="selectedWord.word"
            inline
            @done="onFavoritePicked"
            @close="favoritePickerOpen = false"
          />
          <p v-if="favoriteMessage" class="library-drawer__success" role="status">
            {{ favoriteMessage }}
          </p>
        </div>
      </div>
    </aside>
  </main>
</template>

<style scoped>
.library-page {
  display: grid;
  gap: var(--space-5);
  width: min(100%, 66rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.library-header {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
}

.library-header__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.library-header__link {
  display: inline-flex;
  align-items: center;
  padding: 0.45rem 0.9rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}

.library-header__link:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.library-filters {
  display: grid;
  gap: var(--space-3);
  padding: var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.library-search {
  display: flex;
  gap: var(--space-2);
}

.library-search__input {
  flex: 1 1 auto;
  min-width: 0;
  padding: 0.65rem 0.9rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
}

.library-search__button {
  padding: 0.65rem 1.2rem;
  color: var(--color-surface);
  background: var(--color-primary);
  border: 1px solid var(--color-primary);
  border-radius: var(--radius-sm);
  font-size: 0.92rem;
  font-weight: 600;
  cursor: pointer;
}

.library-search__button:hover {
  background: var(--color-primary-hover);
}

.library-topics {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.library-chip {
  padding: 0.35rem 0.8rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.library-chip:hover {
  color: var(--color-primary);
  background: var(--color-surface-muted);
}

.library-chip--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.library-cefr {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.library-cefr__select {
  padding: 0.4rem 0.7rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
}

.library-stage {
  display: grid;
  min-height: 16rem;
}

.library-state {
  display: grid;
  gap: var(--space-3);
  justify-items: center;
  align-self: center;
  width: min(100%, 32rem);
  margin: 0 auto;
  padding: var(--space-7) var(--space-6);
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  text-align: center;
}

.library-state--error {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
}

.library-state__text {
  margin: 0;
  line-height: 1.6;
}

.library-reset {
  padding: 0.5rem 1.1rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary);
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.library-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-4);
}

.library-card {
  display: grid;
  overflow: hidden;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  cursor: pointer;
  text-align: left;
}

.library-card:hover,
.library-card:focus-visible {
  border-color: var(--color-primary);
  outline: none;
}

.library-card__cover {
  display: grid;
  height: 120px;
  place-items: center;
  background: var(--color-primary-soft);
}

.library-card__image {
  width: 100%;
  height: 120px;
  object-fit: cover;
}

.library-card__letter {
  color: var(--color-primary);
  font-size: 2.4rem;
  font-weight: 700;
}

.library-card__body {
  display: grid;
  gap: 0.35rem;
  padding: var(--space-3);
}

.library-card__title-row {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
}

.library-card__word {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 700;
}

.library-card__status {
  width: 0.65rem;
  height: 0.65rem;
  border-radius: 999px;
  flex: 0 0 auto;
}

.library-card__status--new {
  background: var(--color-text-subtle);
}

.library-card__status--learning {
  background: var(--color-primary);
}

.library-card__status--mastered {
  background: var(--color-success);
}

.library-card__phonetic {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.library-card__meaning {
  margin: 0;
  color: var(--color-text);
  font-size: 0.88rem;
  line-height: 1.5;
}

.library-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-1);
}

.library-card__tag {
  padding: 0.1rem 0.45rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 600;
}

.library-card__mastery-text {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.75rem;
}

.library-pagination {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: center;
}

.library-page-button {
  padding: 0.45rem 0.95rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.library-page-button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.library-pagination__info {
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.library-drawer {
  position: fixed;
  inset: 0;
  z-index: 80;
  display: flex;
  justify-content: flex-end;
}

.library-drawer__backdrop {
  position: absolute;
  inset: 0;
  background: var(--color-backdrop);
}

.library-drawer__panel {
  position: relative;
  display: flex;
  flex-direction: column;
  width: min(100%, 24rem);
  height: 100%;
  padding: var(--space-5);
  overflow-y: auto;
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
}

.library-drawer__header {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--color-border);
}

.library-drawer__topic {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 600;
}

.library-drawer__word {
  margin: 0.2rem 0 0;
  font-size: 1.7rem;
}

.library-drawer__phonetic {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin: 0.3rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.library-drawer__close {
  padding: 0.35rem 0.75rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.library-drawer__content {
  display: grid;
  gap: var(--space-3);
  padding-top: var(--space-4);
}

.library-drawer__meaning {
  margin: 0;
  font-size: 1.1rem;
  font-weight: 700;
}

.library-drawer__meaning-en {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.library-drawer__meta {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.library-drawer__example {
  display: grid;
  gap: var(--space-1);
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.library-drawer__example-sentence {
  margin: 0;
  font-size: 0.92rem;
  line-height: 1.6;
}

.library-drawer__example-cn {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  line-height: 1.6;
}

.library-drawer__actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-2);
}

.library-drawer__button {
  padding: 0.55rem 0.9rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.library-drawer__button--primary {
  color: var(--color-surface);
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.library-drawer__button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.library-drawer__success {
  margin: 0;
  color: var(--color-success);
  font-size: 0.86rem;
  font-weight: 600;
}

@media (max-width: 900px) {
  .library-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .library-header {
    flex-direction: column;
  }

  .library-search {
    flex-direction: column;
  }
}
</style>
