<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import type {
  FsrsRating,
  VocabularyEntryData,
  VocabularySettings,
  VocabularyStatsData,
  VocabularyStudyItem,
  VocabularyStudyMode,
  VocabularyTaskSource,
  VocabularyTopicStat,
} from '../api/types'
import {
  answerVocabularyStudy,
  getVocabularyEntry,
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
import WordDetailDrawer from '../components/WordDetailDrawer.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import {
  canPronounce,
  dictionaryAudioUrl,
  playWordPronunciation,
  stopPronunciation,
} from '../utils/pronunciation'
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
/** 单词卡翻面后学员的选择：true=记住了，false=没记住（决定这次按 GOOD 还是 AGAIN 记）。 */
const flashKnown = ref(true)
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

/** 顶部进度用的词库名与「今日复习」进度；取不到不打断背词流程。 */
const activeBookName = ref('')
const reviewProgress = ref<{ reviewed: number; due: number }>({ reviewed: 0, due: 0 })
/**
 * 入口状态：NO_BOOK 时不能背单词（直接去词书选择页），BOOK_EMPTY 时提示换书，
 * ALL_DONE 时结束语改成「这本书学完了」。state 由后端算，前端不自己拼。
 */
const entry = ref<VocabularyEntryData | null>(null)
const bookEmpty = ref(false)
/** 本次队列的任务来源与配额使用情况，用来在页面上说清「这批卡从哪来」。 */
const queueMeta = ref<{
  source: VocabularyTaskSource
  dueCount: number
  newCount: number
  dailyNewLimit: number
  dailyReviewLimit: number
  newDoneToday: number
  reviewDoneToday: number
} | null>(null)
/** 单词详情抽屉：从反馈区点「查看详细释义」打开。 */
const detailOpen = ref(false)
/** 话题掌握条默认收起：首屏留给卡片，想看再展开。 */
const topicOpen = ref(false)

const props = withDefaults(defineProps<{ mode?: 'study' | 'review' | 'mistakes' }>(), {
  mode: 'study',
})
const router = useRouter()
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
  if (isReviewMode.value) return '这一轮复习完成，记得很稳'
  // 情况 C：整本（或已选词书）全部学完、今天也没有到期复习。
  if (entry.value?.state === 'ALL_DONE') return '这些词书已经学完了'
  return '今日任务完成，明天再来'
})

/** 本次任务的来源标签：新词、到期复习，还是两者混排。 */
const sourceLabel = computed(() => {
  const source = queueMeta.value?.source
  if (!source) return ''
  if (source === 'NEW') return '只学新词'
  if (source === 'REVIEW') return '只做到期复习'
  return '到期复习 + 新词'
})

/** 「本次 复习 2 · 新词 4（今日新词 11/20，复习 1/200）」，把任务来源与配额都摆出来。 */
const quotaHint = computed(() => {
  const meta = queueMeta.value
  if (!meta) return ''
  const parts = [`本次 ${sourceLabel.value}`]
  if (meta.dueCount > 0) parts.push(`到期复习 ${meta.dueCount} 个`)
  if (meta.newCount > 0) parts.push(`新词 ${meta.newCount} 个`)
  parts.push(
    `今日新词 ${meta.newDoneToday}/${meta.dailyNewLimit}、复习 ${meta.reviewDoneToday}/${meta.dailyReviewLimit}`,
  )
  return parts.join(' · ')
})

/** 入口卡片提示：还没开始学、已掌握待复习、错词待强化，都在这里说清下一步点哪。 */
const entryHint = computed(() => {
  const data = entry.value
  if (!data?.available) return ''
  const bits: string[] = []
  if (data.available.newWords === 0 && data.available.dueReviews === 0) {
    bits.push('今天的任务已经清空')
  }
  if (data.available.masteredDue > 0) bits.push(`已掌握待复习 ${data.available.masteredDue} 个`)
  if (data.available.mistakes > 0) bits.push(`错词待强化 ${data.available.mistakes} 个`)
  return bits.join(' · ')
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

/** 今日新词进度：以后端 plan.newDone 为准（/entry 已扣掉今天用掉的配额），没有就用统计兜底。 */
const progressPercent = computed(() => {
  const plan = entry.value?.plan
  const done = plan ? plan.newDone : stats.value.newToday
  const target = Math.max(1, plan ? plan.newPerDay : (settings.value.newPerDay ?? 15))
  return Math.min(100, Math.round((done / target) * 100))
})

/** 「今日复习」进度：已复习 / 今天到期；到期数为 0 时避免除零。 */
const todayReviewPercent = computed(() => {
  const due = Math.max(1, reviewProgress.value.due)
  return Math.min(100, Math.round((reviewProgress.value.reviewed / due) * 100))
})

/** 当前这张卡是「新词」还是「复习」：还没学过的词算新词，其余算复习。 */
const currentStageLabel = computed(() => {
  const item = currentItem.value
  if (!item) return ''
  return item.isNew ? '新词' : '复习'
})

/**
 * 什么时候把词形摆到卡片最上面：单词卡一直摆着；其余题型只在答对后摆，
 * 答错时词形放进反馈区的「正确答案」里，避免同一张卡上出现两遍。
 */
const showWordFace = computed(() => {
  if (currentMode.value === 'FLASHCARD') return true
  return hasAnswered.value && selectedCorrect.value
})

/** 题面已经给过中文释义的题型，反馈里不再重复一遍；听音辨词看不到释义，所以要保留。 */
const showFeedbackMeaning = computed(() => currentMode.value === 'LISTEN_CHOICE')

/** 答错后逐格标红：只有填了字母且和正确答案对不上才算错。 */
function letterMismatch(letter: string, index: number, answer: string): boolean {
  if (!letter) return false
  return letter.toLowerCase() !== (answer[index] ?? '').toLowerCase()
}

function openDetail(): void {
  if (!currentItem.value) return
  detailOpen.value = true
}

/** 详情抽屉里的发音：整词 / 英音 / 美音都走同一套兜底。 */
function onDetailSpeak(accent: 'word' | 'uk' | 'us'): void {
  if (accent === 'word') {
    playAudio()
    return
  }
  playAccent(accent)
}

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
  detailOpen.value = false
  collectDeclined.value = false
  audioUnavailable.value = false
  flashKnown.value = true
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

/** 每答完一张就重拉入口状态：今日新词/复习的已用量以后端为准。 */
async function refreshEntry(): Promise<void> {
  try {
    applyEntry(await getVocabularyEntry())
  } catch {
    // 入口状态刷新失败不影响本轮，下一次操作会再拉。
  }
}

/**
 * 顶部词库名与今日进度全部来自 /entry：词书名、每日配额、今天已学多少都由后端算，
 * 不再调 /progress 那个读旧表的接口，避免进度条永远 0。
 */
function applyEntry(data: VocabularyEntryData): void {
  entry.value = data
  activeBookName.value = data.activeBookName ?? ''
  reviewProgress.value = {
    reviewed: data.plan?.reviewDone ?? 0,
    due: (data.plan?.reviewDone ?? 0) + (data.available?.dueReviews ?? 0),
  }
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
    const queue = await getVocabularyStudyQueue({
      limit: queueLimit(settings.value.newPerDay ?? 15),
    })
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
  bookEmpty.value = false
  actionError.value = ''
  try {
    // 第一步永远先问后端「现在能不能学」：没选词书就不出题，直接去词书选择页。
    const entryData = await getVocabularyEntry()
    applyEntry(entryData)
    if (entryData.state === 'NO_BOOK') {
      await router.replace({
        path: ROUTES.STUDENT_VOCABULARY_BOOKS,
        query: { reason: 'no-book' },
      })
      return
    }

    const reviewMode = isReviewMode.value
    const mistakesMode = isMistakesMode.value
    if (!reviewMode && !mistakesMode) {
      // 学习计划以服务端为准（每本书一份），前端只读不猜。
      const settingsData = await getVocabularySettings()
      settings.value = {
        newPerDay: settingsData.newPerDay,
        targetRetention: settingsData.targetRetention,
      }
      settingsForm.value = {
        newPerDay: settingsData.newPerDay,
        targetRetention: settingsData.targetRetention,
      }
    }
    if (entryData.state === 'BOOK_EMPTY') {
      bookEmpty.value = true
      items.value = []
      return
    }

    const limit =
      reviewMode || mistakesMode ? REVIEW_QUEUE_LIMIT : queueLimit(settings.value.newPerDay ?? 15)
    const queueRequest = mistakesMode
      ? getVocabularyMistakeQueue(limit)
      : reviewMode
        ? getVocabularyReviewQueue(limit)
        : getVocabularyStudyQueue({ limit })
    const [queue, statsData] = await Promise.all([queueRequest, getVocabularyStats()])
    items.value = queue.items ?? []
    queueMeta.value =
      'source' in queue
        ? {
            source: queue.source,
            dueCount: queue.dueCount,
            newCount: queue.newCount,
            dailyNewLimit: queue.dailyNewLimit,
            dailyReviewLimit: queue.dailyReviewLimit,
            newDoneToday: queue.newDoneToday,
            reviewDoneToday: queue.reviewDoneToday,
          }
        : null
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
    if (error instanceof ApiClientError) {
      // 后端业务校验兜底：前端守卫漏了也不会在没词书时出题。
      if (error.code === 'VOCABULARY_BOOK_REQUIRED') {
        await router.replace({
          path: ROUTES.STUDENT_VOCABULARY_BOOKS,
          query: { reason: 'no-book' },
        })
        return
      }
      if (error.code === 'VOCABULARY_BOOK_EMPTY') {
        bookEmpty.value = true
        items.value = []
        return
      }
    }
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

/** 单词主体里的英音 / 美音分口：优先词库自带音频，没有就走在线词典对应口音。 */
function playAccent(accent: 'uk' | 'us'): void {
  const item = currentItem.value
  if (!item) return
  stopPronunciation()
  const url =
    accent === 'uk'
      ? (item.audioUkUrl ?? dictionaryAudioUrl(item.word, 'uk'))
      : (item.audioUsUrl ?? dictionaryAudioUrl(item.word, 'us'))
  const audio = new Audio(url)
  void audio.play().catch(() => {
    // 单独口音放不出来就退回整词发音，尽量别让按钮变成「点了没反应」。
    playWordPronunciation(item)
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

/** 客观题答对＝记得，答错＝忘了；单词卡翻面后由学员自己点「记住了 / 没记住」。 */
const answerRating = computed<FsrsRating>(() => {
  if (currentMode.value === 'FLASHCARD') return flashKnown.value ? 'GOOD' : 'AGAIN'
  return selectedCorrect.value ? 'GOOD' : 'AGAIN'
})
const nextButtonLabel = computed(() =>
  currentMode.value === 'FLASHCARD' || selectedCorrect.value ? '记住了' : '下一个',
)

/** 单词卡的两个出口：记住按 GOOD、没记住按 AGAIN，别让「翻面即记得」污染正确率。 */
async function advanceFlash(known: boolean): Promise<void> {
  flashKnown.value = known
  await advance()
}

async function advance(): Promise<void> {
  const item = currentItem.value
  if (!item || isSubmitting.value || !hasAnswered.value) return
  isSubmitting.value = true
  actionError.value = ''
  const mode = currentMode.value
  const rating = answerRating.value
  const elapsedMs = Math.max(0, Date.now() - cardStartedAt.value)
  const correct = rating === 'GOOD'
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
    void refreshEntry()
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
  syncNewPerDayChoice(settingsForm.value.newPerDay ?? 15)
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
      <div class="study-header__titles">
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
          class="study-header__link study-header__link--primary"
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
        <RouterLink
          v-if="!isMistakesMode"
          class="study-header__link"
          :to="ROUTES.STUDENT_VOCABULARY_BOOKS"
          data-testid="study-books-link"
        >
          我的词书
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

    <!-- 顶部进度：词书名 + 管理入口 + 阶段/序号 + 新词与复习两条独立进度，整体压在一张卡里。 -->
    <section class="study-progress" aria-label="今日进度">
      <div class="study-progress__head">
        <span class="study-progress__book-wrap">
          <span class="study-progress__book-label">词书</span>
          <span v-if="activeBookName" class="study-progress__book" data-testid="study-book-name">{{
            activeBookName
          }}</span>
          <RouterLink
            v-if="!isReviewMode && !isMistakesMode"
            class="study-progress__book-link"
            :to="ROUTES.STUDENT_VOCABULARY_BOOKS"
            data-testid="study-book-manage"
          >
            更换
          </RouterLink>
        </span>
        <span v-if="currentItem" class="study-progress__stage">{{ currentStageLabel }}</span>
        <span v-if="items.length && !isFinished" class="study-progress__order">
          第 {{ currentIndex + 1 }} / {{ items.length }} 个
        </span>
        <span v-if="isReviewMode || isMistakesMode" class="study-progress__percent">
          {{ reviewProgressPercent }}%
        </span>
      </div>

      <div v-if="isReviewMode || isMistakesMode" class="study-progress__lines">
        <div class="study-progress__line">
          <span class="study-progress__label">{{ isMistakesMode ? '本轮错词' : '本轮复习' }}</span>
          <span class="study-progress__track">
            <span
              class="study-progress__fill"
              :style="{ width: `${reviewProgressPercent}%` }"
            ></span>
          </span>
          <span class="study-progress__value" data-testid="study-progress-text">
            <template v-if="items.length">
              本轮已{{ isMistakesMode ? '练' : '复习' }} {{ answeredCount }} / {{ items.length }} 张
            </template>
            <template v-else>{{
              isMistakesMode ? '错词重练准备中…' : '今日复习任务准备中…'
            }}</template>
          </span>
        </div>
      </div>
      <div v-else class="study-progress__lines">
        <div class="study-progress__line">
          <span class="study-progress__label">今日新词</span>
          <span class="study-progress__track">
            <span class="study-progress__fill" :style="{ width: `${progressPercent}%` }"></span>
          </span>
          <span class="study-progress__value" data-testid="study-progress-text">
            {{ entry?.plan?.newDone ?? stats.newToday }} / {{ entry?.plan?.newPerDay ?? 15 }}
          </span>
        </div>
        <div class="study-progress__line">
          <span class="study-progress__label">今日复习</span>
          <span class="study-progress__track">
            <span
              class="study-progress__fill study-progress__fill--review"
              :style="{ width: `${todayReviewPercent}%` }"
            ></span>
          </span>
          <span class="study-progress__value"
            >{{ reviewProgress.reviewed }} / {{ reviewProgress.due }}</span
          >
        </div>
      </div>

      <p
        v-if="isReviewMode && reviewPoolHint"
        class="study-progress__hint"
        data-testid="study-review-pool"
      >
        {{ reviewPoolHint }}
      </p>
      <!-- 任务来源与配额：这批卡是新词、到期复习还是混排，说清楚，别让人以为是一条随机队列。 -->
      <p
        v-if="!isReviewMode && !isMistakesMode && quotaHint"
        class="study-progress__hint"
        data-testid="study-source-hint"
      >
        {{ quotaHint }}
      </p>
      <p
        v-if="!isReviewMode && !isMistakesMode && entryHint"
        class="study-progress__hint study-progress__hint--soft"
        data-testid="study-entry-hint"
      >
        {{ entryHint }}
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

      <!-- 情况 B：选了词书，但书里一个词都没有，生成不了任务，只能换书。 -->
      <div v-else-if="bookEmpty" class="study-state" data-testid="study-book-empty">
        <p class="study-state__title">这本词书里还没有单词</p>
        <p class="study-state__text">换一本词书就能继续背，之前学到哪都还在。</p>
        <div class="study-finished__actions">
          <RouterLink
            class="study-link-button study-link-button--primary"
            :to="ROUTES.STUDENT_VOCABULARY_BOOKS"
            data-testid="study-book-empty-link"
          >
            换一本词书
          </RouterLink>
        </div>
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
          :class="`study-card--${currentMode.toLowerCase()}`"
          :data-testid="`study-card-${currentMode.toLowerCase()}`"
          :data-mode="currentMode"
        >
          <header class="card-bar">
            <span class="card-bar__mode">{{ currentModeLabel }}</span>
            <span v-if="isRetryCard" class="card-bar__retry" data-testid="study-retry-badge">
              再练一次
            </span>
            <span v-for="name in currentItem.tags ?? []" :key="name" class="card-bar__tag">
              {{ name }}
            </span>
            <span v-if="currentItem.cefr" class="card-bar__tag">{{ currentItem.cefr }}</span>
            <span class="card-bar__spacer"></span>
            <span class="card-bar__counter" data-testid="study-counter">
              第 {{ currentIndex + 1 }} / {{ items.length }} 张
            </span>
            <div class="card-bar__favorite">
              <button
                type="button"
                class="favorite-button"
                :class="{ 'favorite-button--on': currentFavorited }"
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
          </header>

          <p
            v-if="favoriteNotice"
            class="card-notice"
            role="status"
            data-testid="study-favorite-notice"
          >
            {{ favoriteNotice }}
          </p>

          <!-- 单词主体：词形只在「不会被提前泄题」的时机出现，答错时正确答案放进反馈区。 -->
          <div v-if="showWordFace" class="word-face">
            <div class="word-face__line">
              <img
                v-if="currentItem.illustrationUrl"
                class="word-face__illustration"
                :src="currentItem.illustrationUrl"
                alt=""
                data-testid="study-illustration"
              />
              <h2 class="word-face__word" data-testid="study-word">{{ currentItem.word }}</h2>
              <button
                type="button"
                class="word-face__speak"
                aria-label="播放单词发音"
                data-testid="study-speak"
                @click="playAudio"
              >
                <span aria-hidden="true">🔊</span>
              </button>
            </div>
            <div class="word-face__meta">
              <button
                v-if="currentItem.phoneticUk"
                type="button"
                class="accent-button"
                aria-label="播放英式发音"
                data-testid="study-speak-uk"
                @click="playAccent('uk')"
              >
                <span class="accent-button__tag">英</span>
                <span class="accent-button__ipa">{{ currentItem.phoneticUk }}</span>
              </button>
              <button
                v-if="currentItem.phoneticUs"
                type="button"
                class="accent-button"
                aria-label="播放美式发音"
                data-testid="study-speak-us"
                @click="playAccent('us')"
              >
                <span class="accent-button__tag">美</span>
                <span class="accent-button__ipa">{{ currentItem.phoneticUs }}</span>
              </button>
              <span v-if="currentItem.partOfSpeech" class="word-face__pos">
                {{ currentItem.partOfSpeech }}
              </span>
            </div>
          </div>

          <section
            v-if="currentMode === 'MEANING_CHOICE'"
            class="prompt prompt--lead"
            data-testid="study-meaning-choice"
          >
            <p class="prompt__label">看中文释义，选出对应的单词</p>
            <p class="prompt__lead" data-testid="study-meaning-cn">{{ currentItem.meaningCn }}</p>
            <div class="options">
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
            class="prompt"
            data-testid="study-listen-choice"
          >
            <p class="prompt__label">听发音，选出你听到的单词</p>
            <button
              type="button"
              class="listen-button"
              aria-label="播放单词发音"
              data-testid="study-speak"
              @click="playAudio"
            >
              <span aria-hidden="true">🔊</span>
              再听一遍
            </button>
            <div
              v-if="audioUnavailable"
              class="audio-warn"
              role="alert"
              data-testid="study-audio-unavailable"
            >
              <p class="audio-warn__text">发音加载失败，可能是网络不通。</p>
              <button
                type="button"
                class="ghost-button"
                data-testid="study-switch-meaning"
                @click="switchToMeaningChoice"
              >
                换成看义选词
              </button>
            </div>
            <div class="options">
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

          <section v-else-if="currentMode === 'CLOZE'" class="prompt" data-testid="study-cloze">
            <p class="prompt__label">读句子，结合中文释义把句子里缺的词填出来</p>
            <p class="prompt__sentence" data-testid="study-cloze-sentence">
              <template v-if="currentCloze">
                {{ currentCloze.before
                }}<span
                  class="cloze-blank"
                  :class="{
                    'cloze-blank--correct': clozeChecked && selectedCorrect,
                    'cloze-blank--wrong': clozeChecked && !selectedCorrect,
                  }"
                  data-testid="study-cloze-blank"
                  >{{ clozeChecked ? currentCloze.answer : '____' }}</span
                >{{ currentCloze.after }}
              </template>
            </p>
            <p class="prompt__gloss">{{ currentItem.meaningCn }}</p>
            <p class="prompt__hint" data-testid="study-cloze-hint">{{ clozeHint }}</p>
            <form class="answer-line" data-testid="study-cloze-form" @submit.prevent="checkCloze">
              <div
                class="answer-line__field"
                :class="{ 'answer-line__field--checked': clozeChecked }"
                data-testid="study-cloze-field"
                @click="focusClozeInput"
              >
                <div class="slots" data-testid="study-cloze-slots" aria-hidden="true">
                  <span
                    v-for="(letter, index) in clozeSlots"
                    :key="index"
                    class="study-spelling-slot"
                    :class="{
                      'study-spelling-slot--filled': Boolean(letter),
                      'study-spelling-slot--hint': index === 0 && !letter,
                      'study-spelling-slot--caret': index === clozeCaretIndex,
                      'study-spelling-slot--wrong':
                        clozeChecked &&
                        !selectedCorrect &&
                        letterMismatch(letter, index, clozeAnswer),
                    }"
                  >
                    {{ letter || (index === 0 ? clozeAnswer.slice(0, 1) : '') }}
                  </span>
                </div>
                <input
                  ref="clozeInputRef"
                  :value="clozeInput"
                  type="text"
                  class="slots__capture"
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
            class="prompt"
            data-testid="study-spelling"
          >
            <p class="prompt__label">根据中文释义和首字母拼写单词</p>
            <p class="prompt__gloss">{{ currentItem.meaningCn }}</p>
            <p class="prompt__hint" data-testid="study-spelling-hint">{{ spellingHint }}</p>
            <form class="answer-line study-spelling-form" @submit.prevent="checkSpelling">
              <div
                class="answer-line__field"
                :class="{ 'answer-line__field--checked': spellingChecked }"
                data-testid="study-spelling-field"
                @click="focusSpellingInput"
              >
                <div class="slots" data-testid="study-spelling-slots" aria-hidden="true">
                  <span
                    v-for="(letter, index) in spellingSlots"
                    :key="index"
                    class="study-spelling-slot"
                    :class="{
                      'study-spelling-slot--filled': Boolean(letter),
                      'study-spelling-slot--hint': index === 0 && !letter,
                      'study-spelling-slot--caret': index === spellingCaretIndex,
                      'study-spelling-slot--wrong':
                        spellingChecked &&
                        !selectedCorrect &&
                        letterMismatch(letter, index, currentItem.word),
                    }"
                  >
                    {{ letter || (index === 0 ? currentItem.word.slice(0, 1) : '') }}
                  </span>
                </div>
                <input
                  ref="spellingInputRef"
                  :value="spellingInput"
                  type="text"
                  class="slots__capture"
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

          <section v-else class="prompt prompt--flash" data-testid="study-flashcard">
            <p v-if="!revealed" class="prompt__label">先回忆，再翻面查看</p>
            <div v-if="!revealed" class="prompt__center">
              <AppButton type="button" data-testid="study-reveal" @click="revealCard">
                翻面查看释义
              </AppButton>
            </div>
            <div v-else class="flash" data-testid="study-flashcard-back">
              <p class="flash__meaning">{{ currentItem.meaningCn }}</p>
              <p v-if="currentItem.meaningEn" class="flash__en">{{ currentItem.meaningEn }}</p>
              <p v-if="currentItem.collocation" class="flash__collocation">
                搭配 · {{ currentItem.collocation }}
              </p>
              <div v-if="currentItem.exampleSentence" class="example">
                <p class="example__en">{{ currentItem.exampleSentence }}</p>
                <p v-if="currentItem.exampleTranslation" class="example__cn">
                  {{ currentItem.exampleTranslation }}
                </p>
              </div>
            </div>
          </section>

          <!-- 反馈：答对只留一条轻状态 + 例句；答错把正确答案分层摆出来，不用整块红底压过来。 -->
          <div
            v-if="hasAnswered && currentMode !== 'FLASHCARD'"
            class="result"
            :class="selectedCorrect ? 'result--ok' : 'result--no'"
            data-testid="study-feedback"
          >
            <p class="result__status">
              <span class="result__dot" aria-hidden="true"></span>
              {{ selectedCorrect ? '答对了' : '答错了' }}
            </p>
            <p v-if="!selectedCorrect" class="result__note" data-testid="study-retry-hint">
              这个词稍后会换一种题型再考一次
            </p>

            <div v-if="!selectedCorrect" class="result__answer">
              <p class="result__word">{{ currentItem.word }}</p>
              <p v-if="currentItem.phoneticUk || currentItem.phoneticUs" class="result__phonetic">
                {{ currentItem.phoneticUs || currentItem.phoneticUk }}
              </p>
              <p v-if="currentItem.partOfSpeech" class="result__pos">
                {{ currentItem.partOfSpeech }}
              </p>
            </div>
            <p v-if="showFeedbackMeaning" class="result__meaning">{{ currentItem.meaningCn }}</p>

            <div v-if="currentItem.exampleSentence" class="example">
              <p class="example__en">{{ currentItem.exampleSentence }}</p>
              <p v-if="currentItem.exampleTranslation" class="example__cn">
                {{ currentItem.exampleTranslation }}
              </p>
            </div>

            <div class="result__actions">
              <button
                v-if="!selectedCorrect"
                type="button"
                class="ghost-button"
                aria-label="播放单词发音"
                data-testid="study-feedback-speak"
                @click="playAudio"
              >
                <span aria-hidden="true">🔊</span> 播放发音
              </button>
              <button
                type="button"
                class="ghost-button"
                data-testid="study-open-detail"
                @click="openDetail"
              >
                查看详细释义
              </button>
            </div>

            <div
              v-if="showCollectPrompt"
              class="collect"
              role="group"
              aria-label="是否加入生词本"
              data-testid="study-collect-prompt"
            >
              <p class="collect__text">这个词要加入生词本吗？</p>
              <div class="collect__actions">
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
                  class="ghost-button"
                  data-testid="study-collect-decline"
                  @click="declineCollect"
                >
                  不用了
                </button>
              </div>
            </div>
          </div>

          <div v-if="hasAnswered" class="card-next" data-testid="study-actions">
            <!-- 单词卡自己不知道学员记没记住：给两个出口，别一律按「记得」记账。 -->
            <button
              v-if="currentMode === 'FLASHCARD'"
              type="button"
              class="ghost-button card-next__forgot"
              :disabled="isSubmitting"
              data-testid="study-flash-forgot"
              @click="advanceFlash(false)"
            >
              没记住
            </button>
            <AppButton
              type="button"
              class="next-button"
              :loading="isSubmitting"
              :disabled="isSubmitting"
              data-testid="study-next"
              @click="currentMode === 'FLASHCARD' ? advanceFlash(true) : advance()"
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

    <!-- 统计只留一行数字；话题掌握条默认收起，不跟卡片抢首屏。 -->
    <section class="study-stats" aria-label="学习统计" data-testid="vocab-stats">
      <div class="study-stat-grid">
        <article class="study-stat">
          <span class="study-stat__label">已学</span>
          <span class="study-stat__value" data-testid="stat-learned">{{ stats.learned }}</span>
        </article>
        <article class="study-stat">
          <span class="study-stat__label">已掌握</span>
          <span class="study-stat__value" data-testid="stat-mastered">{{ stats.mastered }}</span>
        </article>
        <article class="study-stat">
          <span class="study-stat__label">今日到期</span>
          <span class="study-stat__value" data-testid="stat-due">{{ stats.dueToday }}</span>
        </article>
        <article class="study-stat">
          <span class="study-stat__label">连续天数</span>
          <span class="study-stat__value" data-testid="stat-streak">{{ stats.streakDays }}</span>
        </article>
      </div>

      <div
        v-if="!isReviewMode"
        class="study-panel"
        :class="{ 'study-panel--open': topicOpen }"
        data-testid="stats-topic-bars"
      >
        <button
          type="button"
          class="study-panel__toggle"
          :aria-expanded="topicOpen ? 'true' : 'false'"
          @click="topicOpen = !topicOpen"
        >
          <span class="study-panel__title">话题掌握情况</span>
          <span class="study-panel__chevron" aria-hidden="true">{{
            topicOpen ? '收起' : '展开'
          }}</span>
        </button>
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

    <WordDetailDrawer
      v-if="detailOpen && currentItem"
      :detail="currentItem"
      :favorited="currentFavorited"
      :busy="favoriteBusy"
      @close="detailOpen = false"
      @speak="onDetailSpeak"
      @favorite="toggleFavorite"
    />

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
/* 学习页：内容居中但不满屏，纵向按「标题 → 进度 → 卡片」三段排。 */
.study-page {
  display: grid;
  gap: var(--space-3);
  width: min(100%, 66rem);
  margin: 0 auto;
  padding: clamp(0.8rem, 1.8vw, 1.35rem) clamp(1rem, 3vw, 2rem) var(--space-6);
}

.study-header {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
}

.study-header__hint {
  margin: 0.35rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.85rem;
}

.study-header__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.study-header__link,
.study-header__button {
  display: inline-flex;
  align-items: center;
  padding: 0.4rem 0.85rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.85rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
  transition:
    color 0.15s ease,
    border-color 0.15s ease,
    background-color 0.15s ease;
}

.study-header__link:hover,
.study-header__button:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.study-header__link--primary {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: color-mix(in srgb, var(--color-primary) 40%, transparent);
}

/* 手机竖屏：五个入口收一档宽度，避免「设置」被挤到第二行孤零零一个。 */
@media (max-width: 430px) {
  .study-header__actions {
    gap: 0.35rem;
  }

  .study-header__link,
  .study-header__button {
    padding: 0.32rem 0.6rem;
    font-size: 0.78rem;
  }
}

/* 顶部进度：一张卡里放「词书 + 管理」+ 两条进度，窄屏两行、宽屏并排。 */
.study-progress {
  display: grid;
  gap: 0.45rem;
  padding: 0.6rem var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.study-progress__head {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem var(--space-2);
  align-items: center;
  font-size: 0.85rem;
  font-weight: 600;
}

.study-progress__book-wrap {
  display: inline-flex;
  gap: 0.45rem;
  align-items: center;
  min-width: 0;
  max-width: 100%;
}

.study-progress__book-label {
  flex: 0 0 auto;
  color: var(--color-text-subtle);
  font-size: 0.75rem;
  font-weight: 600;
}

.study-progress__book {
  color: var(--color-text);
  max-width: 20rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 「更换」词书：一个小圆角链接，点进词书选择页，不再弹管理弹窗。 */
.study-progress__book-link {
  flex: 0 0 auto;
  padding: 0.1rem 0.55rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}

.study-progress__book-link:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.study-progress__stage,
.study-progress__order {
  flex: 0 0 auto;
  padding: 0.05rem 0.5rem;
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.75rem;
}

.study-progress__percent {
  margin-left: auto;
  color: var(--color-primary);
  font-variant-numeric: tabular-nums;
}

.study-progress__lines {
  display: grid;
  gap: 0.4rem var(--space-5);
}

.study-progress__line {
  display: grid;
  grid-template-columns: 4rem minmax(3rem, 1fr) 4.4rem;
  gap: 0.6rem;
  align-items: center;
}

/* 宽屏两条进度并排，省下一整行高度。 */
@media (min-width: 1000px) {
  .study-progress__lines {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .study-progress__line:only-child {
    grid-column: 1 / -1;
    max-width: 32rem;
  }
}

.study-progress__label {
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 600;
  white-space: nowrap;
}

/* 进度条加粗一档，0/N 时也要看得见轨道。 */
.study-progress__track {
  height: 0.5rem;
  overflow: hidden;
  background: color-mix(in srgb, var(--color-border-strong) 55%, transparent);
  border-radius: 999px;
}

.study-progress__fill {
  display: block;
  height: 100%;
  background: var(--color-primary);
  border-radius: 999px;
  transition: width 0.28s ease;
}

.study-progress__fill--review {
  background: #0f766e;
}

.study-progress__value {
  color: var(--color-text-muted);
  font-size: 0.78rem;
  font-variant-numeric: tabular-nums;
  text-align: right;
  white-space: nowrap;
}

.study-progress__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

/* 入口提示（已掌握待复习 / 错词待强化）比任务来源弱一级。 */
.study-progress__hint--soft {
  color: var(--color-text-muted);
  font-size: 0.78rem;
}

.study-stage {
  display: grid;
  gap: var(--space-3);
  justify-items: center;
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
  border-radius: var(--radius-md);
  box-shadow: 0 0.75rem 2rem rgba(15, 23, 42, 0.06);
  text-align: center;
}

.study-state--error {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
}

.study-state__title {
  margin: 0;
  color: var(--color-success);
  font-size: 1.25rem;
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
  padding: 0.6rem 1.25rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.9rem;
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

/* 学习卡片：按题型给不同宽度——选择类更宽好读，拼写/单词卡收紧居中。 */
.study-card {
  display: grid;
  gap: 0.75rem;
  width: min(100%, 45rem);
  padding: clamp(0.85rem, 1.6vw, 1.25rem) clamp(1rem, 2vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: 0 0.75rem 2rem rgba(15, 23, 42, 0.06);
}

.study-card--meaning_choice,
.study-card--listen_choice {
  width: min(100%, 49rem);
}

.study-card--spelling,
.study-card--cloze {
  width: min(100%, 44rem);
}

.study-card--flashcard {
  width: min(100%, 40rem);
}

.card-bar {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  padding-bottom: 0.5rem;
  border-bottom: 1px solid var(--color-border);
}

.card-bar__mode {
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
}

.card-bar__retry {
  padding: 0.05rem 0.45rem;
  color: var(--color-warning);
  background: var(--color-warning-soft);
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 700;
}

.card-bar__tag {
  color: var(--color-text-subtle);
  font-size: 0.75rem;
}

.card-bar__spacer {
  flex: 1;
}

.card-bar__counter {
  color: var(--color-text-subtle);
  font-size: 0.78rem;
  font-variant-numeric: tabular-nums;
}

.card-bar__favorite {
  position: relative;
  display: inline-flex;
}

.favorite-button {
  display: inline-flex;
  gap: 0.2rem;
  align-items: center;
  padding: 0.2rem 0.6rem;
  color: var(--color-text-muted);
  background: transparent;
  border: 1px solid transparent;
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  transition:
    color 0.15s ease,
    background-color 0.15s ease;
}

.favorite-button:hover:not(:disabled) {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.favorite-button--on {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.favorite-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.card-notice {
  margin: 0;
  color: var(--color-success);
  font-size: 0.82rem;
  font-weight: 600;
}

/* 单词主体：英文单词最大，音标与口音排在下一层。 */
.word-face {
  display: grid;
  gap: 0.35rem;
  min-height: 3.5rem;
  animation: fade-in 0.16s ease-out;
}

.word-face__line {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
}

/* 只有具体名词才有配图；它跟词形同排，作为记忆锚点，不占额外行高。 */
.word-face__illustration {
  flex: 0 0 auto;
  width: 2.4rem;
  height: 2.4rem;
  object-fit: contain;
  padding: 0.15rem;
  background: #f8f4ea;
  border-radius: 10px;
  align-self: center;
}

.word-face__word {
  margin: 0;
  font-size: clamp(1.7rem, 3.2vw, 2.2rem);
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.15;
}

.word-face__speak {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.9rem;
  height: 1.9rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: none;
  border-radius: 999px;
  font-size: 0.95rem;
  cursor: pointer;
}

.word-face__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
}

.accent-button {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0.1rem 0.35rem;
  color: var(--color-text-muted);
  background: transparent;
  border: none;
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 0.9rem;
  cursor: pointer;
  transition: color 0.15s ease;
}

.accent-button:hover {
  color: var(--color-primary);
}

.accent-button__tag {
  padding: 0.02rem 0.3rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-radius: 4px;
  font-size: 0.7rem;
  font-weight: 700;
}

.accent-button__ipa {
  font-variant-numeric: tabular-nums;
}

.word-face__pos {
  color: var(--color-text-subtle);
  font-size: 0.85rem;
  font-style: italic;
}

/* 答题区：按题型各自排版，不再所有题型共用一套居中大卡。 */
.prompt {
  display: grid;
  gap: 0.6rem;
  animation: fade-in 0.16s ease-out;
}

.prompt--lead,
.prompt--flash {
  justify-items: center;
  text-align: center;
}

.prompt__label {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.prompt__lead {
  margin: 0;
  font-size: clamp(1.4rem, 2.6vw, 1.85rem);
  font-weight: 700;
  line-height: 1.4;
}

.prompt__gloss {
  margin: 0;
  color: var(--color-text);
  font-size: 1rem;
  font-weight: 600;
}

.prompt__center {
  display: flex;
  justify-content: center;
  padding: var(--space-2) 0;
}

.prompt__sentence {
  margin: 0;
  padding: 0.7rem 0.95rem;
  color: var(--color-text);
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  font-size: 1.02rem;
  line-height: 1.7;
}

.prompt__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.cloze-blank {
  display: inline-block;
  min-width: 3.2rem;
  padding: 0 0.3rem;
  color: var(--color-primary);
  border-bottom: 2px solid var(--color-primary);
  font-weight: 700;
  text-align: center;
  letter-spacing: 0.03em;
}

.cloze-blank--correct {
  color: var(--color-success);
  border-bottom-color: var(--color-success);
}

.cloze-blank--wrong {
  color: var(--color-danger);
  border-bottom-color: var(--color-danger);
}

/* 选项：桌面两列、手机一列，间距一致。 */
.options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.55rem;
  width: 100%;
}

.study-option {
  padding: 0.85rem 1rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-family: inherit;
  font-size: 1.05rem;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
  transition:
    border-color 0.12s ease,
    background-color 0.12s ease,
    color 0.12s ease;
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

.listen-button {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
  justify-self: start;
  padding: 0.55rem 1.1rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid color-mix(in srgb, var(--color-primary) 35%, transparent);
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.9rem;
  font-weight: 700;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.listen-button:hover {
  background: var(--color-surface-muted);
}

.audio-warn {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2) var(--space-3);
  color: var(--color-warning);
  background: var(--color-warning-soft);
  border-radius: var(--radius-sm);
  font-size: 0.85rem;
}

.audio-warn__text {
  margin: 0;
}

/* 拼写 / 语境填词的字母格子：格子在上、检查按钮在下，别挤成一行。 */
.answer-line {
  display: grid;
  gap: 0.6rem;
  width: 100%;
  justify-items: start;
}

.answer-line__field {
  position: relative;
  width: fit-content;
  max-width: 100%;
  min-width: 0;
  padding: 0.1rem;
  border-radius: var(--radius-sm);
  cursor: text;
}

.answer-line__field:focus-within {
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

.slots {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  align-items: center;
}

/* 窄屏字母格按可用宽度等比缩小，长词不会只剩一个格子孤零零换行。 */
@media (max-width: 560px) {
  .slots {
    flex-wrap: nowrap;
    gap: 0.25rem;
  }

  .study-spelling-slot {
    flex: 1 1 0;
    width: auto;
    min-width: 0;
    height: 2.2rem;
    font-size: 0.95rem;
  }
}

.study-spelling-slot {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2rem;
  height: 2.5rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 7px;
  font-size: 1.15rem;
  font-weight: 600;
  text-transform: lowercase;
  transition:
    border-color 0.12s ease,
    background-color 0.12s ease,
    color 0.12s ease;
}

.study-spelling-slot--filled {
  border-color: color-mix(in srgb, var(--color-primary) 45%, transparent);
}

.study-spelling-slot--hint {
  color: var(--color-text-subtle);
  background: var(--color-surface-muted);
}

.study-spelling-slot--caret {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

/* 答错后逐个字母标出填错的位置：浅红底 + 红色下划线，比只变红字清楚。 */
.study-spelling-slot--wrong {
  color: var(--color-danger);
  background: color-mix(in srgb, var(--color-danger) 18%, #fff);
  border-color: color-mix(in srgb, var(--color-danger) 55%, transparent);
  border-bottom: 3px solid var(--color-danger);
  font-weight: 700;
}

.slots__capture {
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

.slots__capture::placeholder {
  color: transparent;
}

.study-inline-button {
  width: auto;
  padding: 0.55rem 1.15rem;
  white-space: nowrap;
}

/* 单词卡翻面。 */
.flash {
  display: grid;
  gap: var(--space-2);
  width: 100%;
  padding: var(--space-4);
  background: var(--color-surface-muted);
  border-radius: var(--radius-sm);
  text-align: left;
  animation: fade-in 0.16s ease-out;
}

.flash__meaning {
  margin: 0;
  font-size: 1.15rem;
  font-weight: 700;
}

.flash__en {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.flash__collocation {
  margin: 0;
  color: var(--color-text);
  font-size: 0.86rem;
  font-weight: 500;
  line-height: 1.6;
}

.example {
  display: grid;
  gap: 0.15rem;
  padding-left: var(--space-3);
  border-left: 2px solid var(--color-border);
}

.example__en {
  margin: 0;
  color: var(--color-text);
  font-size: 0.9rem;
  line-height: 1.55;
}

.example__cn {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  line-height: 1.5;
}

/* 反馈：只用一条左侧色条和一行状态，不再整块铺色。 */
.result {
  display: grid;
  gap: 0.4rem;
  padding: 0.55rem 0 0 var(--space-4);
  border-left: 3px solid var(--color-border-strong);
  animation: fade-in 0.16s ease-out;
}

.result--ok {
  border-left-color: var(--color-success);
}

.result--no {
  border-left-color: var(--color-danger);
}

.result__status {
  display: flex;
  gap: 0.4rem;
  align-items: center;
  margin: 0;
  font-size: 0.92rem;
  font-weight: 700;
}

.result--ok .result__status {
  color: var(--color-success);
}

.result--no .result__status {
  color: var(--color-danger);
}

.result__dot {
  width: 0.45rem;
  height: 0.45rem;
  background: currentcolor;
  border-radius: 999px;
}

.result__note {
  margin: 0;
  color: var(--color-warning);
  font-size: 0.8rem;
  font-weight: 600;
}

.result__answer {
  display: flex;
  flex-wrap: wrap;
  gap: 0.2rem 0.55rem;
  align-items: baseline;
}

/* 正确答案明显压过释义与例句：整张卡里字号最大的一行。 */
.result__word {
  margin: 0;
  font-size: clamp(1.7rem, 3.2vw, 2.05rem);
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.2;
}

.result__phonetic {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.85rem;
}

.result__pos {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-style: italic;
}

.result__meaning {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 500;
}

.result__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.ghost-button {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0.35rem 0.75rem;
  color: var(--color-text-muted);
  background: transparent;
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-family: inherit;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
  transition:
    color 0.15s ease,
    border-color 0.15s ease;
}

.ghost-button:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.collect {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2) var(--space-3);
  background: var(--color-primary-soft);
  border-radius: var(--radius-sm);
}

.collect__text {
  margin: 0;
  color: var(--color-text);
  font-size: 0.85rem;
  font-weight: 600;
}

.collect__actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

/* 下一题：单一主操作，限宽居中，不再通栏。 */
.card-next {
  display: flex;
  gap: 0.6rem;
  align-items: center;
  justify-content: center;
  padding-top: var(--space-1);
}

/* 单词卡的「没记住」：比主按钮轻，但必须一眼看到。 */
.card-next__forgot {
  padding: 0.55rem 1.2rem;
  color: var(--color-text-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
}

.next-button {
  min-width: 11rem;
  width: auto;
  padding: 0.6rem 2.2rem;
  font-size: 0.95rem;
  font-weight: 700;
}

.study-action-error {
  width: min(100%, 44rem);
}

/* 统计：一行四个数字，不铺卡片、不占高度。 */
.study-stats {
  display: grid;
  gap: 0.5rem;
}

.study-stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-2);
  padding: 0.55rem var(--space-4);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.study-stat {
  display: flex;
  gap: 0.35rem;
  align-items: baseline;
  justify-content: center;
}

.study-stat__label {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  font-weight: 600;
  white-space: nowrap;
}

.study-stat__value {
  margin: 0;
  color: var(--color-text);
  font-size: 1rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.study-panel {
  display: grid;
  gap: 0.45rem;
  padding: 0.4rem var(--space-4) 0.6rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.study-panel__toggle {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
  padding: 0.1rem 0;
  color: var(--color-text-muted);
  background: none;
  border: none;
  font-family: inherit;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}

.study-panel__title {
  margin: 0;
  font-size: 0.8rem;
}

.study-panel__chevron {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  font-weight: 600;
}

/* 收起时不渲染高度，展开才把话题条推出来。 */
.study-panel:not(.study-panel--open) .topic-bars {
  display: none;
}

.topic-bars {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.35rem var(--space-4);
  margin: 0;
  padding: 0;
  list-style: none;
}

.topic-bars__item {
  display: grid;
  grid-template-columns: 3.6rem 1fr 3.6rem;
  gap: 0.4rem;
  align-items: center;
  font-size: 0.76rem;
}

.topic-bars__label {
  color: var(--color-text-muted);
  font-weight: 600;
}

.topic-bars__track {
  height: 0.35rem;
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
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 500;
}

.study-modal__actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}

@keyframes fade-in {
  from {
    opacity: 0;
    transform: translateY(4px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .word-face,
  .prompt,
  .flash,
  .result,
  .study-progress__fill {
    animation: none;
    transition: none;
  }
}

/* 中等屏幕：卡片少留白，进度条更紧凑。 */
@media (max-width: 900px) {
  .study-card,
  .study-card--meaning_choice,
  .study-card--listen_choice,
  .study-card--spelling,
  .study-card--cloze,
  .study-card--flashcard {
    width: 100%;
  }

  .study-progress__line {
    grid-template-columns: 3.8rem minmax(3rem, 1fr) 4.2rem;
  }
}

@media (max-width: 720px) {
  .study-page {
    gap: var(--space-3);
    padding: var(--space-3) var(--space-3) var(--space-6);
  }

  .study-header {
    flex-direction: column;
    gap: var(--space-2);
  }

  .study-header__actions {
    width: 100%;
  }

  .options {
    grid-template-columns: minmax(0, 1fr);
  }

  .study-stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .topic-bars {
    grid-template-columns: minmax(0, 1fr);
  }

  .prompt__sentence {
    padding: var(--space-3);
    font-size: 1rem;
  }

  .study-spelling-slot {
    width: 1.7rem;
    height: 2.1rem;
    font-size: 1rem;
  }

  .next-button {
    width: 100%;
  }

  .word-face__word {
    font-size: 1.75rem;
  }
}
</style>
