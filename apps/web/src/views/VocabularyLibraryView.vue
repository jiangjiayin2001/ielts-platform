<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type { PageMeta, VocabularyLevel, VocabularyLibraryItem, VocabularyTag } from '../api/types'
import { getVocabularyLibrary, getVocabularyTags } from '../api/vocabulary'
import FavoriteFolderPicker from '../components/FavoriteFolderPicker.vue'
import WordDetailDrawer from '../components/WordDetailDrawer.vue'
import type { WordDetailData } from '../components/WordDetailDrawer.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { dictionaryAudioUrl, playWordPronunciation } from '../utils/pronunciation'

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

/** 本地记下已经收藏成功的词：抽屉里的收藏按钮据此切换成「已收藏」。 */
const favoritedIds = ref<string[]>([])

function openDrawer(item: VocabularyLibraryItem): void {
  selectedWord.value = item
  favoriteMessage.value = ''
  favoritePickerOpen.value = false
}

function closeDrawer(): void {
  favoritePickerOpen.value = false
  selectedWord.value = null
}

const selectedIndex = computed(() =>
  selectedWord.value
    ? items.value.findIndex((item) => item.wordId === selectedWord.value?.wordId)
    : -1,
)

/**
 * 详情抽屉的数据：只用词条真实有的字段（词性、中英释义、例句、搭配、标签、CEFR），
 * 没有派生词/同根词就不显示，不拿占位内容凑版面。
 */
const detailData = computed<WordDetailData>(() => {
  const item = selectedWord.value
  if (!item) return { word: '' }
  return {
    word: item.word,
    phoneticUk: item.phoneticUk,
    phoneticUs: item.phoneticUs,
    partOfSpeech: item.partOfSpeech,
    meaningCn: item.meaningCn,
    meaningEn: item.meaningEn,
    exampleSentence: item.exampleSentence,
    exampleTranslation: item.exampleTranslation,
    collocation: item.collocation,
    tags: itemTags(item),
    cefr: item.cefr,
    illustrationUrl: item.illustrationUrl,
  }
})

/** 在同一页的词之间上下浏览，到头就禁用，不跨界假装还有下一页。 */
function step(offset: number): void {
  const target = items.value[selectedIndex.value + offset]
  if (target) openDrawer(target)
}

function onDetailSpeak(accent: 'word' | 'uk' | 'us'): void {
  const item = selectedWord.value
  if (!item) return
  playWordPronunciation({
    word: item.word,
    audioUkUrl: dictionaryAudioUrl(item.word, accent === 'us' ? 'us' : 'uk'),
  })
}

function openFavoritePicker(): void {
  if (!selectedWord.value || favoritePickerOpen.value) return
  favoriteMessage.value = ''
  favoritePickerOpen.value = true
}

/** 分类选择面板回调：收藏已由面板完成，这里只更新提示与按钮状态。 */
function onFavoritePicked(folderName: string | null): void {
  favoritePickerOpen.value = false
  const wordId = selectedWord.value?.wordId
  if (wordId && !favoritedIds.value.includes(wordId)) {
    favoritedIds.value = [...favoritedIds.value, wordId]
  }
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
      <RouterLink
        class="library-book-link"
        :to="ROUTES.STUDENT_VOCABULARY_BOOKS"
        data-testid="library-books-link"
      >
        我的词书
      </RouterLink>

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
          <div class="library-card__head">
            <span class="library-card__avatar" aria-hidden="true">
              <img
                v-if="item.illustrationUrl"
                :src="item.illustrationUrl"
                alt=""
                class="library-card__image"
              />
              <span v-else class="library-card__letter">{{ firstLetter(item.word) }}</span>
            </span>
            <h2 class="library-card__word">{{ item.word }}</h2>
            <span
              class="library-card__status"
              :class="masteryClass(item)"
              :data-testid="`library-status-${item.wordId}`"
              :title="masteryLabel(item)"
            ></span>
          </div>
          <p v-if="item.phoneticUs || item.phoneticUk" class="library-card__phonetic">
            {{ item.phoneticUs || item.phoneticUk }}
          </p>
          <p class="library-card__meaning">{{ item.meaningCn }}</p>
          <div class="library-card__foot">
            <div class="library-card__tags">
              <span v-for="name in itemTags(item)" :key="name" class="library-card__tag">
                {{ name }}
              </span>
              <span v-if="item.cefr" class="library-card__tag">{{ item.cefr }}</span>
            </div>
            <span class="library-card__mastery-text">{{ masteryLabel(item) }}</span>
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

    <!-- 详情直接复用单词详情抽屉：右上关闭、上一个/下一个、收藏，字段都来自词条本身。 -->
    <div v-if="selectedWord" data-testid="library-drawer">
      <WordDetailDrawer
        :detail="detailData"
        :favorited="favoritedIds.includes(selectedWord.wordId)"
        :busy="favoritePickerOpen"
        :has-prev="selectedIndex > 0"
        :has-next="selectedIndex >= 0 && selectedIndex < items.length - 1"
        :stage-label="masteryLabel(selectedWord)"
        @close="closeDrawer"
        @speak="onDetailSpeak"
        @favorite="openFavoritePicker"
        @prev="step(-1)"
        @next="step(1)"
      >
        <template #extra>
          <FavoriteFolderPicker
            v-if="favoritePickerOpen"
            :word-id="selectedWord.wordId"
            :word="selectedWord.word"
            inline
            @done="onFavoritePicked"
            @close="favoritePickerOpen = false"
          />
        </template>
      </WordDetailDrawer>
    </div>

    <p class="library-credit" data-testid="library-illustration-credit">
      部分词条配图来自 Twemoji（CC-BY 4.0），仅为帮助记忆，不代表词义全貌。
    </p>

    <p v-if="favoriteMessage" class="library-toast" role="status" data-testid="library-toast">
      {{ favoriteMessage }}
    </p>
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

/* 「我的词书」：词库页只留一个入口，选书与计划统一在词书页里做。 */
.library-book-link {
  justify-self: start;
  padding: 0.2rem 0.65rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 600;
  text-decoration: none;
}

.library-book-link:hover {
  color: var(--color-primary);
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

/* 词卡：一张卡里放「首字母徽章 + 单词 + 掌握点 + 音标 + 释义 + 标签」，
   不再给每个词一块 120px 的巨字母封面——20 个 A 只是噪声。 */
.library-card {
  display: grid;
  gap: 0.3rem;
  align-content: start;
  padding: 0.7rem 0.8rem 0.65rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  cursor: pointer;
  text-align: left;
  transition:
    border-color 0.14s ease,
    box-shadow 0.14s ease;
}

.library-card:hover,
.library-card:focus-visible {
  border-color: var(--color-primary);
  box-shadow: 0 6px 16px rgb(37 99 235 / 10%);
  outline: none;
}

.library-card__head {
  display: flex;
  gap: 0.5rem;
  align-items: center;
}

.library-card__avatar {
  display: grid;
  flex: 0 0 auto;
  width: 2.5rem;
  height: 2.5rem;
  overflow: hidden;
  place-items: center;
  background: var(--color-primary-soft);
  border-radius: 10px;
}

.library-card__image {
  width: 100%;
  height: 100%;
  padding: 0.15rem;
  object-fit: contain;
}

.library-card__letter {
  color: var(--color-primary);
  font-size: 1rem;
  font-weight: 700;
}

.library-card__word {
  min-width: 0;
  margin: 0;
  font-size: 1rem;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.library-card__status {
  flex: 0 0 auto;
  width: 0.6rem;
  height: 0.6rem;
  margin-left: auto;
  border-radius: 999px;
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
  font-size: 0.76rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.library-card__meaning {
  margin: 0;
  color: var(--color-text);
  font-size: 0.84rem;
  line-height: 1.45;
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.library-card__foot {
  display: flex;
  gap: 0.35rem;
  align-items: center;
  justify-content: space-between;
  margin-top: 0.1rem;
}

.library-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem;
  min-width: 0;
}

.library-card__tag {
  padding: 0.05rem 0.4rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 600;
}

.library-card__mastery-text {
  flex: 0 0 auto;
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.7rem;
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

/* 收藏成功的提示：轻提示条，不打断浏览。 */
.library-credit {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.78rem;
  text-align: right;
}

.library-toast {
  position: fixed;
  bottom: 1.5rem;
  left: 50%;
  z-index: 100;
  margin: 0;
  padding: 0.55rem 1.1rem;
  color: var(--color-surface);
  background: rgba(15, 23, 42, 0.92);
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  transform: translateX(-50%);
  animation: fade-in 0.16s ease-out;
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
