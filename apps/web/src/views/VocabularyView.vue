<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../api/http'
import type {
  FsrsRating,
  VocabularySettings,
  VocabularyStatsData,
  VocabularyStudyItem,
  VocabularyStudyMode,
  VocabularyTopicStat,
} from '../api/types'
import {
  answerVocabularyStudy,
  getVocabularyMistakeQueue,
  getVocabularySettings,
  getVocabularyStats,
  getVocabularyReviewQueue,
  getVocabularyStudyQueue,
  removeVocabularyFavorite,
  updateVocabularySettings,
} from '../api/vocabulary'
import AppButton from '../components/AppButton.vue'
import FavoriteFolderPicker from '../components/FavoriteFolderPicker.vue'
import VocabularyBookSelect from '../components/VocabularyBookSelect.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { canPronounce, playWordPronunciation, stopPronunciation } from '../utils/pronunciation'
import { buildCloze, isClozeCorrect, type ClozeBlank } from '../utils/cloze'

interface ChoiceOption {
  wordId: string
  label: string
}

/** 一次拉多少张卡：至少 20，跟着每日新词目标走，单次请求上限与后端一致（100）。 */
const MIN_QUEUE_LIMIT = 20
const MAX_QUEUE_LIMIT = 100
const REVIEW_QUEUE_LIMIT = 20
const MODE_ORDER: VocabularyStudyMode[] = [
  'MEANING_CHOICE',
  'LISTEN_CHOICE',
  'CLOZE',
  'SPELLING',
  'FLASHCARD',
]
const MODE_LABELS: Record<VocabularyStudyMode, string> = {
  MEANING_CHOICE: '看义选词',
  LISTEN_CHOICE: '听音辨词',
  SPELLING: '拼写',
  FLASHCARD: '单词卡',
  CLOZE: '语境填词',
}
/** 卡片只留一个「记住了」按钮：答对按记得记，答错按忘了记，具体档位交给 FSRS 自己算。 */
const RETENTION_OPTIONS = [0.8, 0.85, 0.9, 0.95]
const NEW_PER_DAY_PRESETS = [10, 20, 50, 100, 150, 200]
const MIN_NEW_PER_DAY = 5
const MAX_NEW_PER_DAY = 200
/** 答错的词隔几张卡再考一次（百词斩式过关）：错一次就多练一次，换题型直到答对。 */
const RETRY_GAP = 3

function emptyStats(): VocabularyStatsData {
  return {
    totalWords: 0,
    learned: 0,
    mastered: 0,
    dueToday: 0,
    newToday: 0,
    streakDays: 0,
    targetRetention: 0.9,
    newPerDay: 15,
    byState: { NEW: 0, LEARNING: 0, REVIEW: 0, RELEARNING: 0 },
    byTopic: [],
    heatmap: [],
  }
}

const items = ref<VocabularyStudyItem[]>([])
const currentIndex = ref(0)
const stats = ref<VocabularyStatsData>(emptyStats())
const settings = ref<VocabularySettings>({ newPerDay: 15, targetRetention: 0.9 })
const isLoading = ref(true)
const loadError = ref('')
const actionError = ref('')
const isSubmitting = ref(false)
const selectedOption = ref<string | null>(null)
const spellingInput = ref('')
const spellingChecked = ref(false)
const spellingCorrect = ref<boolean | null>(null)
/** 语境填词（CLOZE）的输入与判题状态。 */
const clozeInput = ref('')
const clozeChecked = ref(false)
const clozeCorrect = ref<boolean | null>(null)
const clozeInputRef = ref<HTMLInputElement | null>(null)
const revealed = ref(false)
const cardStartedAt = ref(Date.now())
/** 每张卡（按下标）对应的题型，加载队列时排好；答错插回来的重练卡会换一个题型。 */
const cardModes = ref<VocabularyStudyMode[]>([])
/** 本次学习里答错过、还没重练答对的词；重练卡上会显示「再练一次」。 */
const retryWordIds = ref<string[]>([])
const answeredCount = ref(0)
const correctCount = ref(0)
const settingsOpen = ref(false)
const settingsSaving = ref(false)
const settingsError = ref('')
const settingsForm = ref<VocabularySettings>({ newPerDay: 15, targetRetention: 0.9 })
/** 'custom' 表示用户选了「自定义」，其余存档位数字的字符串，便于直接绑定 select。 */
const newPerDayChoice = ref('custom')
const spellingInputRef = ref<HTMLInputElement | null>(null)
/** 本次队列里已在生词本的词，收藏按钮与答错引导都以它为准。 */
const favoritedIds = ref<string[]>([])
const favoriteBusy = ref(false)
const favoriteNotice = ref('')
/** 收藏时先弹出分类选择面板，选中分类才算收藏完成。 */
const favoritePickerOpen = ref(false)
const collectDeclined = ref(false)
/** 当前这张卡的发音一个地址都播不出来（离线或网络受限）时置真，听音卡据此提示换题型。 */
const audioUnavailable = ref(false)

const props = withDefaults(defineProps<{ mode?: 'study' | 'review' | 'mistakes' }>(), {
  mode: 'study',
})
/** 同一套学习卡三种用途：背新词、每日复习、错词重练。 */
const isReviewMode = computed(() => props.mode === 'review')
const isMistakesMode = computed(() => props.mode === 'mistakes')
const pageTitle = computed(() => {
  if (isMistakesMode.value) return '错词重练'
  return isReviewMode.value ? '每日复习' : '今日学习'
})
const pageHint = computed(() => {
  if (isMistakesMode.value) return '只练错词本里的词：错得越多越靠前，连续答对 2 次就移出错词本'
  return isReviewMode.value ? '从学过的词里抽一批来复习：今天到期的、答错过的排前面' : ''
})
const reviewMeta = ref<{ learnedCount: number; dueCount: number } | null>(null)
const dueReviewCount = computed(() => reviewMeta.value?.dueCount ?? stats.value.dueToday)
const finishedTitle = computed(() => {
  if (isMistakesMode.value) return '这一轮错词重练完成'
  return isReviewMode.value ? '这一轮复习完成，记得很稳' : '今日任务完成，明天再来'
})

/** 复习模式的进度按「本轮已完成张数 / 本轮总张数」算，不跟每日新词目标混在一起。 */
const reviewProgressPercent = computed(() => {
  if (items.value.length === 0) return 0
  return Math.min(100, Math.round((answeredCount.value / items.value.length) * 100))
})

/** 「学过的词 N 个 · 今天到期 M 个」，让学员知道复习池有多大。 */
const reviewPoolHint = computed(() => {
  const meta = reviewMeta.value
  if (!meta) return ''
  return `可复习的词 ${meta.learnedCount} 个 · 今天到期 ${meta.dueCount} 个`
})

const currentItem = computed<VocabularyStudyItem | null>(
  () => items.value[currentIndex.value] ?? null,
)
/** 当前这张卡的语境挖空（例句里能找到目标词或它的变形时才有）。 */
const currentCloze = computed<ClozeBlank | null>(() => {
  const item = currentItem.value
  if (!item) return null
  return buildCloze(item.exampleSentence, item.word)
})
const isFinished = computed(
  () => !isLoading.value && !loadError.value && currentIndex.value >= items.value.length,
)

/**
 * 这个词能出哪些题型：看义选词必有；能发音就加听音辨词；例句里能挖出目标词就加语境填词；
 * 再加拼写和单词卡。
 */
function modesFor(item: VocabularyStudyItem): VocabularyStudyMode[] {
  const modes: VocabularyStudyMode[] = ['MEANING_CHOICE']
  if (canPronounce(item)) modes.push('LISTEN_CHOICE')
  if (buildCloze(item.exampleSentence, item.word)) modes.push('CLOZE')
  modes.push('SPELLING', 'FLASHCARD')
  return modes
}

/** 换一个题型重练：刚错的词先换拼写、语境填词，再换单词卡，听音放最后。 */
const RETRY_MODE_ORDER: VocabularyStudyMode[] = [
  'MEANING_CHOICE',
  'SPELLING',
  'CLOZE',
  'FLASHCARD',
  'LISTEN_CHOICE',
]

function nextModeFor(item: VocabularyStudyItem, used: VocabularyStudyMode): VocabularyStudyMode {
  const available = new Set(modesFor(item))
  const order = RETRY_MODE_ORDER.filter((mode) => available.has(mode))
  const nextIndex = (order.indexOf(used) + 1) % order.length
  return order[nextIndex] ?? 'FLASHCARD'
}

const currentMode = computed<VocabularyStudyMode>(
  () => cardModes.value[currentIndex.value] ?? 'FLASHCARD',
)

/** 当前这张是不是刚才答错、现在重练的卡。 */
const isRetryCard = computed(() => {
  const item = currentItem.value
  return Boolean(item && retryWordIds.value.includes(item.wordId))
})

const currentModeLabel = computed(() => MODE_LABELS[currentMode.value])

const choiceOptions = computed<ChoiceOption[]>(() => {
  const item = currentItem.value
  if (!item) return []
  const options: ChoiceOption[] = [{ wordId: item.wordId, label: item.word }]
  for (const distractor of item.distractors) {
    options.push({ wordId: distractor.wordId, label: distractor.word })
  }
  const shift = options.length > 0 ? item.wordId.length % options.length : 0
  return options.slice(shift).concat(options.slice(0, shift))
})

/**
 * 拼写卡片按字母显示格子：首字母作为提示先亮着，之后每敲一个字母填一个格子，
 * 这样学员一眼能看出这个词还剩几个字母没填。
 */
const spellingSlots = computed<string[]>(() => {
  const word = currentItem.value?.word ?? ''
  const typed = spellingInput.value
  return Array.from({ length: word.length }, (_, index) => typed[index] ?? '')
})

const spellingCaretIndex = computed(() => {
  if (spellingChecked.value) return -1
  const total = spellingSlots.value.length
  return Math.min(spellingInput.value.length, Math.max(0, total - 1))
})

/** 拼写题只收拉丁字母，允许词内连字符、撇号和空格（well-being / o'clock）。 */
const SPELLING_DISALLOWED = /[^A-Za-z'\- ]/g

function applySpellingInput(raw: string, el?: HTMLInputElement | null): void {
  const maxLength = currentItem.value?.word.length ?? 40
  const cleaned = raw.replace(SPELLING_DISALLOWED, '').slice(0, maxLength)
  spellingInput.value = cleaned
  if (el && el.value !== cleaned) {
    el.value = cleaned
  }
}

function onSpellingInput(event: Event): void {
  const target = event.target as HTMLInputElement
  applySpellingInput(target.value, target)
}

/** 语境填词要填的是原句里那个词（可能是复数 / 过去式），格子数按原句里的词长算。 */
const clozeAnswer = computed(() => currentCloze.value?.answer ?? '')

const clozeSlots = computed<string[]>(() => {
  const answer = clozeAnswer.value
  const typed = clozeInput.value
  return Array.from({ length: answer.length }, (_, index) => typed[index] ?? '')
})

const clozeCaretIndex = computed(() => {
  if (clozeChecked.value) return -1
  const total = clozeSlots.value.length
  return Math.min(clozeInput.value.length, Math.max(0, total - 1))
})

const clozeHint = computed(() => {
  const answer = clozeAnswer.value
  if (!answer) return ''
  const typed = Math.min(clozeInput.value.length, answer.length)
  return `共 ${answer.length} 个字母，首字母 ${answer.slice(0, 1)}，已填 ${typed} 个`
})

function onClozeInput(event: Event): void {
  const target = event.target as HTMLInputElement
  const maxLength = Math.max(1, clozeAnswer.value.length)
  const cleaned = target.value.replace(SPELLING_DISALLOWED, '').slice(0, maxLength)
  clozeInput.value = cleaned
  if (target.value !== cleaned) {
    target.value = cleaned
  }
}

function focusClozeInput(): void {
  clozeInputRef.value?.focus()
}

const spellingHint = computed(() => {
  const word = currentItem.value?.word ?? ''
  if (!word) return ''
  const typed = Math.min(spellingInput.value.length, word.length)
  return `共 ${word.length} 个字母，首字母 ${word.slice(0, 1)}，已填 ${typed} 个`
})

const currentFavorited = computed(() => {
  const item = currentItem.value
  return Boolean(item && favoritedIds.value.includes(item.wordId))
})

/** 答错后主动问一句要不要收进生词本（单词卡不算答错）。 */
const showCollectPrompt = computed(
  () =>
    hasAnswered.value &&
    !selectedCorrect.value &&
    currentMode.value !== 'FLASHCARD' &&
    !currentFavorited.value &&
    !collectDeclined.value,
)

const hasAnswered = computed(() => {
  if (currentMode.value === 'FLASHCARD') return revealed.value
  if (currentMode.value === 'SPELLING') return spellingChecked.value
  if (currentMode.value === 'CLOZE') return clozeChecked.value
  return selectedOption.value !== null
})

const selectedCorrect = computed(() => {
  const item = currentItem.value
  if (!item) return false
  if (currentMode.value === 'SPELLING') return spellingCorrect.value === true
  if (currentMode.value === 'CLOZE') return clozeCorrect.value === true
  if (currentMode.value === 'FLASHCARD') return true
  return selectedOption.value === item.wordId
})

const progressPercent = computed(() => {
  const target = Math.max(1, settings.value.newPerDay)
  return Math.min(100, Math.round((stats.value.newToday / target) * 100))
})

const accuracyPercent = computed(() => {
  if (answeredCount.value === 0) return 0
  return Math.round((correctCount.value / answeredCount.value) * 100)
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function resetCardState(): void {
  selectedOption.value = null
  spellingInput.value = ''
  spellingChecked.value = false
  spellingCorrect.value = null
  clozeInput.value = ''
  clozeChecked.value = false
  clozeCorrect.value = null
  revealed.value = false
  favoriteNotice.value = ''
  favoritePickerOpen.value = false
  collectDeclined.value = false
  audioUnavailable.value = false
  cardStartedAt.value = Date.now()
  if (currentMode.value === 'SPELLING') {
    void nextTick(() => spellingInputRef.value?.focus())
  }
  if (currentMode.value === 'CLOZE') {
    void nextTick(() => clozeInputRef.value?.focus())
  }
}

function focusSpellingInput(): void {
  spellingInputRef.value?.focus()
}

/** 收藏/取消收藏当前词；答错后的「加入生词本」也走这里。 */
async function toggleFavorite(): Promise<boolean> {
  const item = currentItem.value
  if (!item || favoriteBusy.value) return false
  if (!favoritedIds.value.includes(item.wordId)) {
    // 还没收藏：先让学员选分类，选中后由选择面板自己调接口。
    favoritePickerOpen.value = true
    return false
  }
  favoriteBusy.value = true
  actionError.value = ''
  try {
    await removeVocabularyFavorite(item.wordId)
    favoritedIds.value = favoritedIds.value.filter((id) => id !== item.wordId)
    favoriteNotice.value = '已从生词本移除'
    return true
  } catch (error) {
    actionError.value = toErrorMessage(error)
    return false
  } finally {
    favoriteBusy.value = false
  }
}

/** 分类选择面板回调：收藏完成，把词标成已收藏并提示落在哪个分类。 */
function onFavoritePicked(folderName: string | null): void {
  const item = currentItem.value
  favoritePickerOpen.value = false
  if (!item) return
  if (!favoritedIds.value.includes(item.wordId)) {
    favoritedIds.value = [...favoritedIds.value, item.wordId]
  }
  favoriteNotice.value = folderName ? `已收藏到「${folderName}」` : '已加入生词本（未分类）'
}

async function collectWord(): Promise<void> {
  await toggleFavorite()
}

function declineCollect(): void {
  collectDeclined.value = true
}

async function refreshStats(): Promise<void> {
  try {
    stats.value = await getVocabularyStats()
  } catch {
    // 统计刷新失败不打断背单词流程，下一次操作会再次刷新。
  }
}

/** 换词书后重拉队列：新词改为从新词书里出，统计也跟着刷新。 */
function onBookChanged(): void {
  void loadQueue()
}

/** 队列容量：至少 20 张，随每日新词目标放大，单次不超过后端上限 100。 */
function queueLimit(newPerDay: number): number {
  return Math.min(MAX_QUEUE_LIMIT, Math.max(MIN_QUEUE_LIMIT, newPerDay))
}

/**
 * 一批学完但今天还没达到目标（每日 50/100/200 词时一批拉不完）就自动补下一批，
 * 这样「今日任务完成」只在真的学完当天目标后出现，而不是学到 20 个就结束。
 */
async function loadMoreIfNeeded(): Promise<void> {
  if (isReviewMode.value || isMistakesMode.value) return
  const seen = new Set(items.value.map((item) => item.wordId))
  try {
    const queue = await getVocabularyStudyQueue(queueLimit(settings.value.newPerDay))
    const fresh = (queue.items ?? []).filter((item) => !seen.has(item.wordId))
    if (fresh.length === 0) return
    const offset = Math.floor(Math.random() * MODE_ORDER.length)
    fresh.forEach((item, index) => {
      items.value.push(item)
      const modes = modesFor(item)
      cardModes.value.push(modes[(index + offset) % modes.length] ?? 'FLASHCARD')
    })
    const added = fresh.filter((item) => item.favorited).map((item) => item.wordId)
    if (added.length > 0) {
      favoritedIds.value = [...new Set([...favoritedIds.value, ...added])]
    }
  } catch {
    // 补批失败不打断本轮：用户还能点「再复习一轮」重新拉取。
  }
}

async function loadQueue(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  actionError.value = ''
  try {
    const reviewMode = isReviewMode.value
    const mistakesMode = isMistakesMode.value
    const settingsData = await getVocabularySettings()
    settings.value = settingsData
    settingsForm.value = {
      newPerDay: settingsData.newPerDay,
      targetRetention: settingsData.targetRetention,
    }
    const limit =
      reviewMode || mistakesMode ? REVIEW_QUEUE_LIMIT : queueLimit(settingsData.newPerDay)
    const queueRequest = mistakesMode
      ? getVocabularyMistakeQueue(limit)
      : reviewMode
        ? getVocabularyReviewQueue(limit)
        : getVocabularyStudyQueue(limit)
    const [queue, statsData] = await Promise.all([queueRequest, getVocabularyStats()])
    items.value = queue.items ?? []
    reviewMeta.value =
      'learnedCount' in queue
        ? { learnedCount: queue.learnedCount, dueCount: queue.dueCount }
        : null
    favoritedIds.value = (queue.items ?? [])
      .filter((item) => item.favorited)
      .map((item) => item.wordId)
    stats.value = statsData
    currentIndex.value = 0
    answeredCount.value = 0
    correctCount.value = 0
    retryWordIds.value = []
    // 第一个词随机轮换一种题型，后面的词按各自可用题型顺延，让整轮题型分布均匀。
    const offset = Math.floor(Math.random() * MODE_ORDER.length)
    cardModes.value = items.value.map((item, index) => {
      const modes = modesFor(item)
      return modes[(index + offset) % modes.length] ?? 'FLASHCARD'
    })
    resetCardState()
  } catch (error) {
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

function selectOption(wordId: string): void {
  if (hasAnswered.value || isSubmitting.value) return
  selectedOption.value = wordId
}

function checkSpelling(): void {
  const item = currentItem.value
  if (!item || spellingChecked.value) return
  spellingCorrect.value =
    spellingInput.value.trim().toLowerCase() === item.word.trim().toLowerCase()
  spellingChecked.value = true
}

/** 语境填词：填的是原句里那个词（可能是复数 / 过去式），不区分大小写。 */
function checkCloze(): void {
  const cloze = currentCloze.value
  if (!cloze || clozeChecked.value) return
  const typed = clozeInput.value
  clozeCorrect.value = isClozeCorrect(typed, cloze.answer)
  clozeChecked.value = true
}

function revealCard(): void {
  if (!currentItem.value || isSubmitting.value) return
  revealed.value = true
}

/** 读当前词：词库自带音频 → 在线词典发音 → 浏览器英文语音，都播不了就把卡片标成「听不了」。 */
function playAudio(): void {
  const item = currentItem.value
  if (!item) return
  playWordPronunciation(item, {
    onUnavailable: () => {
      if (currentItem.value?.wordId === item.wordId) audioUnavailable.value = true
    },
  })
}

/** 听音卡实在放不出声音时换成看义选词，别让学员对着没声音的卡片干瞪眼。 */
function switchToMeaningChoice(): void {
  if (!currentItem.value) return
  cardModes.value[currentIndex.value] = 'MEANING_CHOICE'
  resetCardState()
}

/**
 * 卡片一出现就自动读：听音辨词、单词卡在出现时读；看义选词、拼写在答完后读，
 * 答题前不读是为了不提前把答案念给学员听。
 */
function autoPlayForCard(): void {
  if (!currentItem.value || isFinished.value) return
  if (currentMode.value === 'LISTEN_CHOICE' || currentMode.value === 'FLASHCARD') {
    playAudio()
  }
}

const cardKey = computed(() => {
  const item = currentItem.value
  if (!item) return ''
  return `${currentIndex.value}:${item.wordId}:${currentMode.value}`
})

watch(cardKey, autoPlayForCard, { immediate: true, flush: 'post' })

watch(hasAnswered, (answered) => {
  if (!answered || !currentItem.value) return
  if (currentMode.value === 'FLASHCARD' || currentMode.value === 'LISTEN_CHOICE') return
  playAudio()
})

/**
 * 答错的词当场重练（百词斩式过关）：把这张卡复制一份插到后面第 RETRY_GAP 张之后，换一种题型，
 * 直到答对为止；答对后从重练名单里移除，卡片上的「再练一次」标记随之消失。
 */
function scheduleRetry(item: VocabularyStudyItem, usedMode: VocabularyStudyMode): void {
  const insertAt = Math.min(currentIndex.value + 1 + RETRY_GAP, items.value.length)
  items.value.splice(insertAt, 0, { ...item })
  cardModes.value.splice(insertAt, 0, nextModeFor(item, usedMode))
  if (!retryWordIds.value.includes(item.wordId)) {
    retryWordIds.value = [...retryWordIds.value, item.wordId]
  }
}

/** 一个按钮走到底：客观题答对＝记得，答错＝忘了；单词卡翻面后点「记住了」即为记得。 */
const answerRating = computed<FsrsRating>(() =>
  currentMode.value === 'FLASHCARD' || selectedCorrect.value ? 'GOOD' : 'AGAIN',
)
const nextButtonLabel = computed(() =>
  currentMode.value === 'FLASHCARD' || selectedCorrect.value ? '记住了' : '下一个',
)

async function advance(): Promise<void> {
  const item = currentItem.value
  if (!item || isSubmitting.value || !hasAnswered.value) return
  isSubmitting.value = true
  actionError.value = ''
  const mode = currentMode.value
  const rating = answerRating.value
  const elapsedMs = Math.max(0, Date.now() - cardStartedAt.value)
  const correct = mode === 'FLASHCARD' || selectedCorrect.value
  try {
    await answerVocabularyStudy({ wordId: item.wordId, rating, mode, elapsedMs })
    answeredCount.value += 1
    if (correct) correctCount.value += 1
    if (!correct) {
      scheduleRetry(item, mode)
    } else {
      retryWordIds.value = retryWordIds.value.filter((id) => id !== item.wordId)
    }
    currentIndex.value += 1
    resetCardState()
    await refreshStats()
    if (currentIndex.value >= items.value.length) {
      await loadMoreIfNeeded()
    }
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    isSubmitting.value = false
  }
}

function syncNewPerDayChoice(value: number): void {
  newPerDayChoice.value = NEW_PER_DAY_PRESETS.includes(value) ? String(value) : 'custom'
}

function onNewPerDayChoiceChange(): void {
  if (newPerDayChoice.value === 'custom') {
    if (!Number.isInteger(settingsForm.value.newPerDay)) {
      settingsForm.value.newPerDay = 15
    }
    return
  }
  settingsForm.value.newPerDay = Number(newPerDayChoice.value)
}

function openSettings(): void {
  settingsForm.value = { ...settings.value }
  syncNewPerDayChoice(settingsForm.value.newPerDay)
  settingsError.value = ''
  settingsOpen.value = true
}

function closeSettings(): void {
  if (settingsSaving.value) return
  settingsOpen.value = false
}

async function saveSettings(): Promise<void> {
  const newPerDay =
    newPerDayChoice.value === 'custom'
      ? Number(settingsForm.value.newPerDay)
      : Number(newPerDayChoice.value)
  if (!Number.isInteger(newPerDay) || newPerDay < MIN_NEW_PER_DAY || newPerDay > MAX_NEW_PER_DAY) {
    settingsError.value = `每日新词数量请填 ${MIN_NEW_PER_DAY}–${MAX_NEW_PER_DAY} 之间的整数`
    return
  }
  settingsSaving.value = true
  settingsError.value = ''
  const targetChanged = newPerDay !== settings.value.newPerDay
  try {
    const saved = await updateVocabularySettings({
      newPerDay,
      targetRetention: Number(settingsForm.value.targetRetention),
    })
    settings.value = saved
    settingsForm.value = { ...saved }
    syncNewPerDayChoice(saved.newPerDay)
    settingsOpen.value = false
    // 调高每日新词目标（比如从 20 调到 50）要立刻把多出来的词拉进来，不然还停在「今日任务完成」。
    if (targetChanged && !isReviewMode.value && !isMistakesMode.value) {
      await loadQueue()
    } else {
      await refreshStats()
    }
  } catch (error) {
    settingsError.value = toErrorMessage(error)
  } finally {
    settingsSaving.value = false
  }
}

function topicBarWidth(topic: VocabularyTopicStat): string {
  if (topic.total <= 0) return '0%'
  return `${Math.min(100, Math.round((topic.mastered / topic.total) * 100))}%`
}

function retentionLabel(value: number): string {
  return `${Math.round(value * 100)}%`
}

function onKeydown(event: KeyboardEvent): void {
  if (event.repeat) return
  const target = event.target as HTMLElement | null
  if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return
  if (event.code === 'Space' || event.key === ' ') {
    if (!currentItem.value || isFinished.value) return
    event.preventDefault()
    playAudio()
    return
  }
  if (!hasAnswered.value || !currentItem.value) return
  // 答完直接按回车/空格进入下一张，不用去点按钮。
  if (event.key === 'Enter') {
    event.preventDefault()
    void advance()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  void loadQueue()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  stopPronunciation()
})
</script>

<template>
  <main class="study-page">
    <header class="study-header">
      <div>
        <p class="auth-eyebrow">学员空间</p>
        <h1 class="auth-title">{{ pageTitle }}</h1>
        <p v-if="pageHint" class="study-header__hint" data-testid="study-header-hint">
          {{ pageHint }}
        </p>
      </div>
      <div class="study-header__actions">
        <RouterLink
          v-if="isReviewMode"
          class="study-header__link"
          :to="ROUTES.STUDENT_VOCABULARY"
          data-testid="study-new-words-link"
        >
          背新词
        </RouterLink>
        <RouterLink
          v-else-if="stats.learned > 0"
          class="study-header__link study-header__link--accent"
          :to="ROUTES.STUDENT_VOCABULARY_REVIEW"
          data-testid="study-review-link"
        >
          复习{{ dueReviewCount > 0 ? ` · ${dueReviewCount}` : '' }}
        </RouterLink>
        <RouterLink
          v-if="!isMistakesMode"
          class="study-header__link"
          :to="ROUTES.STUDENT_VOCABULARY_MISTAKES"
          data-testid="study-mistakes-link"
        >
          错词本
        </RouterLink>
        <RouterLink
          v-if="!isMistakesMode"
          class="study-header__link"
          :to="ROUTES.STUDENT_VOCABULARY_REPORT"
          data-testid="study-report-link"
        >
          学习报告
        </RouterLink>
        <RouterLink
          v-if="!isMistakesMode"
          class="study-header__link"
          :to="ROUTES.STUDENT_VOCABULARY_LIBRARY"
          data-testid="study-library-link"
        >
          词库
        </RouterLink>
        <button
          v-if="!isMistakesMode"
          type="button"
          class="study-header__button"
          data-testid="study-settings-open"
          @click="openSettings"
        >
          设置
        </button>
      </div>
    </header>

    <VocabularyBookSelect v-if="!isReviewMode && !isMistakesMode" @changed="onBookChanged" />

    <section class="study-progress-card" aria-label="今日进度">
      <div class="study-progress-card__row">
        <span v-if="isMistakesMode" data-testid="study-progress-text">
          <template v-if="items.length"
            >本轮已练 {{ answeredCount }} / {{ items.length }} 张</template
          >
          <template v-else>错词重练准备中…</template>
        </span>
        <span v-else-if="isReviewMode" data-testid="study-progress-text">
          <template v-if="items.length"
            >本轮已复习 {{ answeredCount }} / {{ items.length }} 张</template
          >
          <template v-else>今日复习任务准备中…</template>
        </span>
        <span v-else data-testid="study-progress-text">
          今日已学 {{ stats.newToday }} / 目标 {{ settings.newPerDay }}
        </span>
        <span
          v-if="(!isReviewMode && !isMistakesMode) || items.length"
          class="study-progress-card__percent"
        >
          {{ isReviewMode || isMistakesMode ? reviewProgressPercent : progressPercent }}%
        </span>
      </div>
      <div
        class="study-progress-bar"
        role="progressbar"
        :aria-valuenow="isReviewMode || isMistakesMode ? reviewProgressPercent : progressPercent"
        aria-valuemin="0"
        aria-valuemax="100"
      >
        <span
          class="study-progress-bar__fill"
          :style="{
            width: `${isReviewMode || isMistakesMode ? reviewProgressPercent : progressPercent}%`,
          }"
        ></span>
      </div>
      <p
        v-if="isReviewMode && reviewPoolHint"
        class="study-progress-card__hint"
        data-testid="study-review-pool"
      >
        {{ reviewPoolHint }}
      </p>
    </section>

    <section class="study-stage" aria-label="学习卡片">
      <div v-if="isLoading" class="study-state" role="status" data-testid="study-loading">
        正在准备今天的学习内容…
      </div>

      <div
        v-else-if="loadError"
        class="study-state study-state--error"
        role="alert"
        data-testid="study-error"
      >
        <p class="study-state__text">{{ loadError }}</p>
        <AppButton
          type="button"
          variant="secondary"
          class="study-inline-button"
          data-testid="study-retry"
          @click="loadQueue"
        >
          重试
        </AppButton>
      </div>

      <div v-else-if="isFinished" class="study-state" data-testid="study-finished">
        <p class="study-state__title">{{ finishedTitle }}</p>
        <p class="study-state__text" data-testid="study-accuracy">
          今日答对率 {{ accuracyPercent }}%
        </p>
        <div class="study-finished__actions">
          <RouterLink
            v-if="isMistakesMode"
            class="study-link-button"
            :to="ROUTES.STUDENT_VOCABULARY_MISTAKES"
            data-testid="study-finished-mistakes-link"
          >
            回错词本
          </RouterLink>
          <RouterLink
            v-else
            class="study-link-button"
            :to="ROUTES.STUDENT_VOCABULARY_NOTEBOOK"
            data-testid="study-notebook-link"
          >
            去生词本
          </RouterLink>
          <button
            v-if="isMistakesMode"
            type="button"
            class="study-link-button study-link-button--primary"
            data-testid="study-practice-again"
            @click="loadQueue"
          >
            再练一轮
          </button>
          <RouterLink
            v-else
            class="study-link-button study-link-button--primary"
            :to="isReviewMode ? ROUTES.STUDENT_VOCABULARY : ROUTES.STUDENT_VOCABULARY_REVIEW"
            data-testid="study-finished-library-link"
          >
            {{ isReviewMode ? '去背新词' : '再复习一轮' }}
          </RouterLink>
        </div>
      </div>

      <template v-else-if="currentItem">
        <article
          class="study-card"
          :data-testid="`study-card-${currentMode.toLowerCase()}`"
          :data-mode="currentMode"
        >
          <div class="study-card__meta">
            <span class="study-card__badge">{{ currentModeLabel }}</span>
            <span
              v-for="name in currentItem.tags ?? []"
              :key="name"
              class="study-card__badge study-card__badge--soft"
            >
              {{ name }}
            </span>
            <span v-if="currentItem.cefr" class="study-card__badge study-card__badge--soft">
              难度 {{ currentItem.cefr }}
            </span>
            <span
              v-if="isRetryCard"
              class="study-card__badge study-card__badge--retry"
              data-testid="study-retry-badge"
            >
              再练一次
            </span>
            <span class="study-card__counter" data-testid="study-counter">
              第 {{ currentIndex + 1 }} / {{ items.length }} 张
            </span>
            <div class="study-card__favorite-slot">
              <button
                type="button"
                class="study-card__favorite"
                :class="{ 'study-card__favorite--on': currentFavorited }"
                :disabled="favoriteBusy"
                :aria-pressed="currentFavorited ? 'true' : 'false'"
                :aria-label="currentFavorited ? '从生词本移除' : '加入生词本'"
                data-testid="study-favorite"
                @click="toggleFavorite"
              >
                <span aria-hidden="true">{{ currentFavorited ? '★' : '☆' }}</span>
                {{ currentFavorited ? '已收藏' : '收藏' }}
              </button>
              <FavoriteFolderPicker
                v-if="favoritePickerOpen && currentItem"
                :word-id="currentItem.wordId"
                :word="currentItem.word"
                @done="onFavoritePicked"
                @close="favoritePickerOpen = false"
              />
            </div>
          </div>

          <p
            v-if="favoriteNotice"
            class="study-card__favorite-notice"
            role="status"
            data-testid="study-favorite-notice"
          >
            {{ favoriteNotice }}
          </p>

          <section
            v-if="currentMode === 'MEANING_CHOICE'"
            class="study-prompt"
            data-testid="study-meaning-choice"
          >
            <p class="study-prompt__label">看中文释义，选出对应的单词</p>
            <p class="study-prompt__meaning" data-testid="study-meaning-cn">
              {{ currentItem.meaningCn }}
            </p>
            <div class="study-options">
              <button
                v-for="option in choiceOptions"
                :key="option.wordId"
                type="button"
                class="study-option"
                :class="{
                  'study-option--selected': selectedOption === option.wordId,
                  'study-option--correct': hasAnswered && option.wordId === currentItem.wordId,
                  'study-option--wrong':
                    hasAnswered &&
                    selectedOption === option.wordId &&
                    option.wordId !== currentItem.wordId,
                }"
                :aria-pressed="selectedOption === option.wordId ? 'true' : 'false'"
                :disabled="hasAnswered"
                :data-testid="`study-choice-${option.wordId}`"
                @click="selectOption(option.wordId)"
              >
                {{ option.label }}
              </button>
            </div>
          </section>

          <section
            v-else-if="currentMode === 'LISTEN_CHOICE'"
            class="study-prompt"
            data-testid="study-listen-choice"
          >
            <p class="study-prompt__label">听发音，选出你听到的单词</p>
            <button
              type="button"
              class="study-speak"
              aria-label="播放单词发音"
              data-testid="study-speak"
              @click="playAudio"
            >
              <span aria-hidden="true">🔊</span>
              再听一遍
            </button>
            <div
              v-if="audioUnavailable"
              class="study-audio-fallback"
              role="alert"
              data-testid="study-audio-unavailable"
            >
              <p class="study-audio-fallback__text">发音加载失败，可能是网络不通。</p>
              <button
                type="button"
                class="study-collect__skip"
                data-testid="study-switch-meaning"
                @click="switchToMeaningChoice"
              >
                换成看义选词
              </button>
            </div>
            <div class="study-options">
              <button
                v-for="option in choiceOptions"
                :key="option.wordId"
                type="button"
                class="study-option"
                :class="{
                  'study-option--selected': selectedOption === option.wordId,
                  'study-option--correct': hasAnswered && option.wordId === currentItem.wordId,
                  'study-option--wrong':
                    hasAnswered &&
                    selectedOption === option.wordId &&
                    option.wordId !== currentItem.wordId,
                }"
                :aria-pressed="selectedOption === option.wordId ? 'true' : 'false'"
                :disabled="hasAnswered"
                :data-testid="`study-choice-${option.wordId}`"
                @click="selectOption(option.wordId)"
              >
                {{ option.label }}
              </button>
            </div>
          </section>

          <section
            v-else-if="currentMode === 'CLOZE'"
            class="study-prompt"
            data-testid="study-cloze"
          >
            <p class="study-prompt__label">读句子，结合中文释义把句子里缺的词填出来</p>
            <p class="study-prompt__meaning">{{ currentItem.meaningCn }}</p>
            <p class="study-cloze-sentence" data-testid="study-cloze-sentence">
              <template v-if="currentCloze">
                {{ currentCloze.before
                }}<span
                  class="study-cloze-blank"
                  :class="{
                    'study-cloze-blank--correct': clozeChecked && selectedCorrect,
                    'study-cloze-blank--wrong': clozeChecked && !selectedCorrect,
                  }"
                  data-testid="study-cloze-blank"
                  >{{ clozeChecked ? currentCloze.answer : '____' }}</span
                >{{ currentCloze.after }}
              </template>
            </p>
            <p class="study-prompt__hint" data-testid="study-cloze-hint">{{ clozeHint }}</p>
            <form
              class="study-spelling-form"
              data-testid="study-cloze-form"
              @submit.prevent="checkCloze"
            >
              <div
                class="study-spelling-field"
                :class="{ 'study-spelling-field--checked': clozeChecked }"
                data-testid="study-cloze-field"
                @click="focusClozeInput"
              >
                <div
                  class="study-spelling-slots"
                  data-testid="study-cloze-slots"
                  aria-hidden="true"
                >
                  <span
                    v-for="(letter, index) in clozeSlots"
                    :key="index"
                    class="study-spelling-slot"
                    :class="{
                      'study-spelling-slot--filled': Boolean(letter),
                      'study-spelling-slot--hint': index === 0 && !letter,
                      'study-spelling-slot--caret': index === clozeCaretIndex,
                    }"
                  >
                    {{ letter || (index === 0 ? clozeAnswer.slice(0, 1) : '') }}
                  </span>
                </div>
                <input
                  ref="clozeInputRef"
                  :value="clozeInput"
                  type="text"
                  class="study-spelling-capture"
                  :disabled="clozeChecked"
                  placeholder="在这里填入句子里缺的词"
                  aria-label="填入句子里缺的词"
                  autocomplete="off"
                  autocapitalize="off"
                  spellcheck="false"
                  lang="en"
                  data-testid="study-cloze-input"
                  @input="onClozeInput"
                />
              </div>
              <AppButton
                v-if="!clozeChecked"
                type="submit"
                class="study-inline-button"
                :disabled="!clozeInput.trim()"
                data-testid="study-check-cloze"
              >
                检查
              </AppButton>
            </form>
          </section>

          <section
            v-else-if="currentMode === 'SPELLING'"
            class="study-prompt"
            data-testid="study-spelling"
          >
            <p class="study-prompt__label">根据中文释义和首字母拼写单词</p>
            <p class="study-prompt__meaning">{{ currentItem.meaningCn }}</p>
            <p class="study-prompt__hint" data-testid="study-spelling-hint">{{ spellingHint }}</p>
            <form class="study-spelling-form" @submit.prevent="checkSpelling">
              <div
                class="study-spelling-field"
                :class="{ 'study-spelling-field--checked': spellingChecked }"
                data-testid="study-spelling-field"
                @click="focusSpellingInput"
              >
                <div
                  class="study-spelling-slots"
                  data-testid="study-spelling-slots"
                  aria-hidden="true"
                >
                  <span
                    v-for="(letter, index) in spellingSlots"
                    :key="index"
                    class="study-spelling-slot"
                    :class="{
                      'study-spelling-slot--filled': Boolean(letter),
                      'study-spelling-slot--hint': index === 0 && !letter,
                      'study-spelling-slot--caret': index === spellingCaretIndex,
                    }"
                  >
                    {{ letter || (index === 0 ? currentItem.word.slice(0, 1) : '') }}
                  </span>
                </div>
                <input
                  ref="spellingInputRef"
                  :value="spellingInput"
                  type="text"
                  class="study-spelling-capture"
                  :disabled="spellingChecked"
                  placeholder="在这里输入整个单词"
                  aria-label="输入完整单词"
                  autocomplete="off"
                  autocapitalize="off"
                  spellcheck="false"
                  lang="en"
                  data-testid="study-spelling-input"
                  @input="onSpellingInput"
                />
              </div>
              <AppButton
                v-if="!spellingChecked"
                type="submit"
                class="study-inline-button"
                :disabled="!spellingInput.trim()"
                data-testid="study-check-spelling"
              >
                检查
              </AppButton>
            </form>
          </section>

          <section v-else class="study-prompt" data-testid="study-flashcard">
            <p class="study-prompt__label">先回忆，再翻面查看</p>
            <div class="study-card__word-row">
              <p class="study-card__word" data-testid="study-word">{{ currentItem.word }}</p>
              <button
                type="button"
                class="study-speak study-speak--icon"
                aria-label="播放单词发音"
                data-testid="study-speak"
                @click="playAudio"
              >
                <span aria-hidden="true">🔊</span>
              </button>
            </div>
            <p v-if="currentItem.phoneticUs || currentItem.phoneticUk" class="study-card__phonetic">
              {{ currentItem.phoneticUs || currentItem.phoneticUk }}
            </p>
            <div v-if="!revealed" class="study-card__actions">
              <AppButton
                type="button"
                class="study-inline-button"
                data-testid="study-reveal"
                @click="revealCard"
              >
                翻面查看释义
              </AppButton>
            </div>
            <div v-else class="study-flashcard-back" data-testid="study-flashcard-back">
              <p class="study-prompt__meaning">{{ currentItem.meaningCn }}</p>
              <p v-if="currentItem.meaningEn" class="study-card__sub">
                {{ currentItem.meaningEn }}
              </p>
              <p v-if="currentItem.collocation" class="study-card__collocation">
                搭配：{{ currentItem.collocation }}
              </p>
              <p v-if="currentItem.exampleSentence" class="study-card__example">
                {{ currentItem.exampleSentence }}
              </p>
              <p v-if="currentItem.exampleTranslation" class="study-card__example-cn">
                {{ currentItem.exampleTranslation }}
              </p>
            </div>
          </section>

          <div
            v-if="hasAnswered && currentMode !== 'FLASHCARD'"
            class="study-feedback"
            :class="{
              'study-feedback--correct': selectedCorrect,
              'study-feedback--wrong': !selectedCorrect,
            }"
            data-testid="study-feedback"
          >
            <p class="study-feedback__result">{{ selectedCorrect ? '答对了' : '答错了' }}</p>
            <p v-if="!selectedCorrect" class="study-feedback__retry" data-testid="study-retry-hint">
              这个词稍后会换一种题型再考一次
            </p>
            <p class="study-feedback__meaning">
              {{ currentItem.word }} · {{ currentItem.meaningCn }}
              <button
                type="button"
                class="study-speak study-speak--icon"
                aria-label="播放单词发音"
                data-testid="study-feedback-speak"
                @click="playAudio"
              >
                <span aria-hidden="true">🔊</span>
              </button>
            </p>
            <p v-if="currentItem.exampleSentence" class="study-feedback__example">
              {{ currentItem.exampleSentence }}
            </p>
            <p v-if="currentItem.exampleTranslation" class="study-feedback__example-cn">
              {{ currentItem.exampleTranslation }}
            </p>
            <div
              v-if="showCollectPrompt"
              class="study-collect"
              role="group"
              aria-label="是否加入生词本"
              data-testid="study-collect-prompt"
            >
              <p class="study-collect__text">这个词要加入生词本吗？</p>
              <div class="study-collect__actions">
                <AppButton
                  type="button"
                  class="study-inline-button"
                  :loading="favoriteBusy"
                  data-testid="study-collect-accept"
                  @click="collectWord"
                >
                  加入生词本
                </AppButton>
                <button
                  type="button"
                  class="study-collect__skip"
                  data-testid="study-collect-decline"
                  @click="declineCollect"
                >
                  不用了
                </button>
              </div>
            </div>
          </div>

          <div v-if="hasAnswered" class="study-actions" data-testid="study-actions">
            <AppButton
              type="button"
              class="study-next-button"
              :loading="isSubmitting"
              :disabled="isSubmitting"
              data-testid="study-next"
              @click="advance"
            >
              {{ nextButtonLabel }}
            </AppButton>
          </div>
        </article>

        <p
          v-if="actionError"
          class="form-alert study-action-error"
          role="alert"
          data-testid="study-action-error"
        >
          {{ actionError }}
        </p>
      </template>
    </section>

    <section class="study-stats" aria-label="学习统计" data-testid="vocab-stats">
      <div class="study-stat-grid">
        <article class="study-stat">
          <p class="study-stat__label">已学</p>
          <p class="study-stat__value" data-testid="stat-learned">{{ stats.learned }}</p>
        </article>
        <article class="study-stat">
          <p class="study-stat__label">已掌握</p>
          <p class="study-stat__value" data-testid="stat-mastered">{{ stats.mastered }}</p>
        </article>
        <article class="study-stat">
          <p class="study-stat__label">今日到期</p>
          <p class="study-stat__value" data-testid="stat-due">{{ stats.dueToday }}</p>
        </article>
        <article class="study-stat">
          <p class="study-stat__label">连续天数</p>
          <p class="study-stat__value" data-testid="stat-streak">{{ stats.streakDays }}</p>
        </article>
      </div>

      <div v-if="!isReviewMode" class="study-panel" data-testid="stats-topic-bars">
        <h2 class="study-panel__title">话题掌握情况</h2>
        <ul class="topic-bars">
          <li v-for="topic in stats.byTopic" :key="topic.topic" class="topic-bars__item">
            <span class="topic-bars__label">{{ topic.label }}</span>
            <span class="topic-bars__track">
              <span class="topic-bars__fill" :style="{ width: topicBarWidth(topic) }"></span>
            </span>
            <span class="topic-bars__value">{{ topic.mastered }} / {{ topic.total }}</span>
          </li>
        </ul>
      </div>
    </section>

    <div
      v-if="settingsOpen"
      class="study-modal"
      role="dialog"
      aria-modal="true"
      aria-labelledby="study-settings-title"
      data-testid="study-settings-dialog"
    >
      <div class="study-modal__backdrop" @click="closeSettings"></div>
      <form
        class="study-modal__panel"
        data-testid="study-settings-form"
        @submit.prevent="saveSettings"
      >
        <h2 id="study-settings-title" class="study-modal__title">学习设置</h2>
        <label class="study-field">
          <span>每日新词数量</span>
          <select
            v-model="newPerDayChoice"
            class="study-input"
            data-testid="study-settings-new-per-day"
            @change="onNewPerDayChoiceChange"
          >
            <option v-for="preset in NEW_PER_DAY_PRESETS" :key="preset" :value="String(preset)">
              {{ preset }} 个
            </option>
            <option value="custom">自定义…</option>
          </select>
          <span v-if="newPerDayChoice === 'custom'" class="study-field__hint">
            自己填一个数（{{ MIN_NEW_PER_DAY }}–{{ MAX_NEW_PER_DAY }}）
          </span>
        </label>
        <label v-if="newPerDayChoice === 'custom'" class="study-field">
          <span>自定义每日新词数量</span>
          <input
            v-model.number="settingsForm.newPerDay"
            type="number"
            :min="MIN_NEW_PER_DAY"
            :max="MAX_NEW_PER_DAY"
            step="1"
            class="study-input"
            data-testid="study-settings-custom-input"
          />
        </label>
        <label class="study-field">
          <span>目标记忆率</span>
          <select
            v-model.number="settingsForm.targetRetention"
            class="study-input"
            data-testid="study-settings-retention"
          >
            <option v-for="option in RETENTION_OPTIONS" :key="option" :value="option">
              {{ retentionLabel(option) }}
            </option>
          </select>
        </label>
        <p v-if="settingsError" class="form-alert" role="alert">{{ settingsError }}</p>
        <div class="study-modal__actions">
          <AppButton
            type="button"
            variant="secondary"
            :disabled="settingsSaving"
            @click="closeSettings"
          >
            取消
          </AppButton>
          <AppButton type="submit" :loading="settingsSaving" data-testid="study-settings-save">
            保存
          </AppButton>
        </div>
      </form>
    </div>
  </main>
</template>

<style scoped>
.study-page {
  display: grid;
  gap: var(--space-5);
  width: min(100%, 60rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.study-header {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
}

.study-header__actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  flex-wrap: wrap;
}

.study-header__hint {
  margin: 0.35rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.study-header__link--accent {
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #6366f1);
  border-color: transparent;
}

.study-header__link--accent:hover {
  color: #fff;
  background: linear-gradient(135deg, #2f6fed, #4f46e5);
  border-color: transparent;
}

.study-header__link,
.study-header__button {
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
  cursor: pointer;
}

.study-header__link:hover,
.study-header__button:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.study-progress-card {
  display: grid;
  gap: var(--space-2);
  padding: var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.study-progress-card__row {
  display: flex;
  justify-content: space-between;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  font-weight: 600;
}

.study-progress-card__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.study-progress-bar {
  height: 0.5rem;
  overflow: hidden;
  background: var(--color-surface-muted);
  border-radius: 999px;
}

.study-progress-bar__fill {
  display: block;
  height: 100%;
  background: var(--color-primary);
  border-radius: 999px;
}

.study-stage {
  display: grid;
  gap: var(--space-4);
  align-content: start;
  place-items: center;
}

.study-state {
  display: grid;
  gap: var(--space-3);
  justify-items: center;
  width: min(100%, 32rem);
  padding: var(--space-7) var(--space-6);
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  text-align: center;
}

.study-state--error {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
}

.study-state__title {
  margin: 0;
  color: var(--color-success);
  font-size: 1.3rem;
  font-weight: 700;
}

.study-state__text {
  margin: 0;
  line-height: 1.6;
}

.study-finished__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  justify-content: center;
}

.study-link-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.65rem 1.3rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.92rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.study-link-button--primary {
  color: var(--color-surface);
  background: var(--color-primary);
  border-color: var(--color-primary);
}

.study-link-button:hover {
  border-color: var(--color-primary);
}

.study-card {
  display: grid;
  gap: var(--space-4);
  width: min(100%, 40rem);
  padding: clamp(1.25rem, 4vw, 2.25rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.study-card__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.study-card__badge {
  padding: 0.15rem 0.55rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
}

.study-card__badge--soft {
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
}

/* 答错后重新出现的重练卡标记。 */
.study-card__badge--retry {
  color: var(--color-warning);
  background: var(--color-warning-soft);
}

.study-card__counter {
  margin-left: auto;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.study-card__favorite-slot {
  position: relative;
  display: inline-flex;
}

.study-card__favorite {
  display: inline-flex;
  gap: 0.25rem;
  align-items: center;
  padding: 0.3rem 0.75rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 700;
  cursor: pointer;
}

.study-card__favorite:hover:not(:disabled) {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.study-card__favorite--on {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.study-card__favorite:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.study-card__favorite-notice {
  margin: 0.5rem 0 0;
  color: var(--color-success);
  font-size: 0.84rem;
  font-weight: 600;
}

.study-collect {
  display: grid;
  gap: 0.6rem;
  justify-items: center;
  width: 100%;
  margin-top: 0.75rem;
  padding: 0.85rem 1rem;
  background: var(--color-primary-soft);
  border-radius: var(--radius-md);
}

.study-collect__text {
  margin: 0;
  color: var(--color-text);
  font-size: 0.9rem;
  font-weight: 600;
}

.study-collect__actions {
  display: flex;
  gap: 0.6rem;
  align-items: center;
}

.study-collect__skip {
  padding: 0.45rem 0.9rem;
  color: var(--color-text-muted);
  background: transparent;
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.85rem;
  font-weight: 600;
  cursor: pointer;
}

.study-prompt {
  display: grid;
  gap: var(--space-3);
  justify-items: center;
  text-align: center;
}

.study-prompt__label {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
  font-weight: 600;
}

.study-prompt__meaning {
  margin: 0;
  font-size: 1.5rem;
  font-weight: 700;
  line-height: 1.5;
}

.study-prompt__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
  font-weight: 600;
  letter-spacing: 0;
}

/* 语境填词：把例句里的目标词挖空，答完把正确形式填回去并标色。 */
.study-cloze-sentence {
  margin: 0;
  padding: 0.85rem 1rem;
  color: var(--color-text);
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  font-size: 1.02rem;
  line-height: 1.8;
}

.study-cloze-blank {
  display: inline-block;
  min-width: 3.5rem;
  padding: 0 0.35rem;
  color: var(--color-primary);
  border-bottom: 2px solid var(--color-primary);
  font-weight: 700;
  text-align: center;
  letter-spacing: 0.04em;
}

.study-cloze-blank--correct {
  color: var(--color-success);
  border-bottom-color: var(--color-success);
}

.study-cloze-blank--wrong {
  color: var(--color-danger);
  border-bottom-color: var(--color-danger);
}

.study-options {
  display: grid;
  gap: var(--space-2);
  width: 100%;
  margin-top: var(--space-2);
}

.study-option {
  width: 100%;
  padding: 0.85rem 1rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 1.05rem;
  font-weight: 600;
  cursor: pointer;
}

.study-option:hover:not(:disabled) {
  background: var(--color-surface-muted);
  border-color: var(--color-primary);
}

.study-option--selected {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.study-option--correct {
  color: var(--color-success);
  background: var(--color-success-soft);
  border-color: var(--color-success);
}

.study-option--wrong {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-color: var(--color-danger);
}

.study-option:disabled {
  cursor: default;
}

.study-speak {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
  padding: 0.75rem 1.4rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-primary);
  border-radius: 999px;
  font-size: 1rem;
  font-weight: 700;
  cursor: pointer;
}

.study-speak:hover {
  background: var(--color-surface-muted);
}

/* 单词旁边的小喇叭：只放图标，别再摆一排大按钮抢「记住了」的位置。 */
.study-speak--icon {
  padding: 0.25rem;
  font-size: 1.15rem;
  line-height: 1;
  background: transparent;
  border-color: transparent;
  border-radius: 999px;
  vertical-align: middle;
}

button.study-speak--icon {
  display: inline-flex;
  min-width: 2rem;
  min-height: 2rem;
  justify-content: center;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: transparent;
}

.study-card__word-row {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  justify-content: center;
}

.study-audio-fallback {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  justify-content: center;
  padding: 0.5rem 0.9rem;
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
}

.study-audio-fallback__text {
  margin: 0;
}

.study-spelling-form {
  display: flex;
  gap: var(--space-2);
  width: 100%;
  align-items: center;
}

.study-spelling-field {
  position: relative;
  flex: 1;
  min-width: 0;
  padding: 0.35rem 0.5rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  cursor: text;
}

.study-spelling-field:focus-within {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

.study-spelling-field--checked {
  background: var(--color-surface-muted);
  border-color: var(--color-primary);
}

.study-spelling-slots {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  align-items: center;
  justify-content: flex-start;
  padding: 0.2rem 0 0.2rem 0.15rem;
}

.study-spelling-slot {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.9rem;
  height: 2.3rem;
  color: var(--color-text);
  background: var(--color-surface-muted);
  border-bottom: 2px solid var(--color-border-strong);
  border-radius: var(--radius-xs, 4px);
  font-size: 1.15rem;
  font-weight: 700;
  text-transform: lowercase;
}

.study-spelling-slot--filled {
  background: var(--color-primary-soft);
  border-bottom-color: var(--color-primary);
}

.study-spelling-slot--hint {
  color: var(--color-primary);
  border-bottom-color: var(--color-primary);
}

.study-spelling-slot--caret {
  border-bottom-color: var(--color-primary);
  box-shadow: inset 0 -2px 0 var(--color-primary);
}

.study-spelling-capture {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  padding: 0;
  color: transparent;
  background: transparent;
  border: none;
  outline: none;
  caret-color: transparent;
  font-size: 1rem;
}

.study-spelling-capture::placeholder {
  color: transparent;
}

.study-inline-button {
  width: auto;
  padding: 0.6rem 1.2rem;
  white-space: nowrap;
}

.study-card__word {
  margin: 0;
  font-size: clamp(2rem, 6vw, 2.8rem);
  font-weight: 700;
  letter-spacing: -0.02em;
}

.study-card__phonetic {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 1rem;
}

.study-card__sub {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.study-card__collocation {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.92rem;
  font-weight: 600;
}

.study-card__example {
  margin: 0;
  font-size: 0.95rem;
  line-height: 1.6;
}

.study-card__example-cn {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.study-card__actions {
  display: grid;
  justify-items: center;
  margin-top: var(--space-2);
}

.study-flashcard-back {
  display: grid;
  gap: var(--space-2);
  width: 100%;
  padding: var(--space-4);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.study-feedback {
  display: grid;
  gap: var(--space-2);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  text-align: left;
}

.study-feedback--correct {
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
}

.study-feedback--wrong {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
}

.study-feedback__result {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 700;
}

.study-feedback--correct .study-feedback__result {
  color: var(--color-success);
}

.study-feedback--wrong .study-feedback__result {
  color: var(--color-danger);
}

/* 答错后的提醒：这个词稍后会换题型再考一次，让学员知道还没过关。 */
.study-feedback__retry {
  margin: 0;
  color: var(--color-warning);
  font-size: 0.85rem;
  font-weight: 600;
}

.study-feedback__meaning {
  margin: 0;
  font-weight: 600;
}

.study-feedback__example {
  margin: 0;
  font-size: 0.92rem;
  line-height: 1.6;
}

.study-feedback__example-cn {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.6;
}

.study-actions {
  display: grid;
}

/* 一个按钮走到底：答完就点它进下一张。 */
.study-next-button {
  width: 100%;
  min-height: 2.9rem;
  font-size: 1rem;
  font-weight: 700;
}

.study-action-error {
  width: min(100%, 40rem);
}

.study-stats {
  display: grid;
  gap: var(--space-4);
}

.study-stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
}

.study-stat {
  padding: var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  text-align: center;
}

.study-stat__label {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.study-stat__value {
  margin: 0.35rem 0 0;
  color: var(--color-primary);
  font-size: 1.6rem;
  font-weight: 700;
}

.study-panel {
  display: grid;
  gap: var(--space-3);
  padding: var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.study-panel__title {
  margin: 0;
  font-size: 1rem;
}

.topic-bars {
  display: grid;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}

.topic-bars__item {
  display: grid;
  grid-template-columns: 4rem 1fr 4rem;
  gap: var(--space-2);
  align-items: center;
  font-size: 0.85rem;
}

.topic-bars__label {
  color: var(--color-text-muted);
  font-weight: 600;
}

.topic-bars__track {
  height: 0.5rem;
  overflow: hidden;
  background: var(--color-surface-muted);
  border-radius: 999px;
}

.topic-bars__fill {
  display: block;
  height: 100%;
  background: var(--color-success);
  border-radius: 999px;
}

.topic-bars__value {
  color: var(--color-text-subtle);
  text-align: right;
}

.study-modal {
  position: fixed;
  inset: 0;
  z-index: 80;
  display: grid;
  place-items: center;
  padding: var(--space-4);
}

.study-modal__backdrop {
  position: absolute;
  inset: 0;
  background: var(--color-backdrop);
}

.study-modal__panel {
  position: relative;
  display: grid;
  gap: var(--space-4);
  width: min(100%, 24rem);
  padding: var(--space-6);
  background: var(--color-surface);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.study-modal__title {
  margin: 0;
  font-size: 1.15rem;
}

.study-field {
  display: grid;
  gap: var(--space-2);
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 600;
}

.study-field__hint {
  color: var(--color-text-subtle, var(--color-text-muted));
  font-size: 0.8rem;
  font-weight: 500;
}

.study-modal__actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

@media (max-width: 720px) {
  .study-stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .study-header {
    flex-direction: column;
  }
}
</style>
