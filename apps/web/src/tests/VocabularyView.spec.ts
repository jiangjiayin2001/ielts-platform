import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type {
  VocabularyEntryState,
  VocabularyFolder,
  VocabularyLibraryItem,
  VocabularySettings,
  VocabularyStatsData,
  VocabularyStudyItem,
} from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import VocabularyView from '../views/VocabularyView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

/** 学习页只用 router.replace 做「没选词书 → 去词书选择页」，这里接管掉真实路由。 */
const routerMock = vi.hoisted(() => ({ replace: vi.fn(), push: vi.fn() }))
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRouter: () => routerMock }
})

/** 收藏面板里出现的分类。 */
const FOLDER: VocabularyFolder = { id: 'folder-writing', name: '写作高频', wordCount: 3 }
/** 词书选择器默认选中的词书。 */
const BOOK_ID = 'c1000000-0000-4000-8000-000000000001'

function makeItem(overrides: Partial<VocabularyStudyItem> = {}): VocabularyStudyItem {
  return {
    wordId: 'word-1',
    word: 'benefit',
    phoneticUk: '/ˈbenɪfɪt/',
    phoneticUs: '/ˈbenɪfɪt/',
    partOfSpeech: 'n.',
    meaningCn: '益处；好处',
    meaningEn: 'an advantage or profit',
    exampleSentence: 'Regular exercise has many benefits.',
    exampleTranslation: '规律运动有很多益处。',
    topic: 'HEALTH',
    topicLabel: '健康',
    cefr: 'B2',
    collocation: 'bring benefits',
    illustrationUrl: null,
    audioUkUrl: null,
    audioUsUrl: null,
    isNew: true,
    dueAt: null,
    tags: ['健康'],
    distractors: [
      { wordId: 'd-1', word: 'climate', meaningCn: '气候' },
      { wordId: 'd-2', word: 'society', meaningCn: '社会' },
      { wordId: 'd-3', word: 'economy', meaningCn: '经济' },
    ],
    ...overrides,
  }
}

function makeStats(overrides: Partial<VocabularyStatsData> = {}): VocabularyStatsData {
  return {
    totalWords: 60,
    learned: 12,
    mastered: 4,
    dueToday: 3,
    newToday: 2,
    streakDays: 5,
    targetRetention: 0.9,
    newPerDay: 15,
    byState: { NEW: 48, LEARNING: 4, REVIEW: 8, RELEARNING: 0 },
    byTopic: [
      { topic: 'HEALTH', label: '健康', total: 10, mastered: 3 },
      { topic: 'SOCIETY', label: '社会', total: 8, mastered: 2 },
    ],
    heatmap: Array.from({ length: 30 }, (_, index) => ({
      date: `2026-12-${String(index + 1).padStart(2, '0')}`,
      count: index % 12,
    })),
    ...overrides,
  }
}

function makeSettings(overrides: Partial<VocabularySettings> = {}): VocabularySettings {
  return { newPerDay: 15, targetRetention: 0.9, ...overrides }
}

function makeLibraryItem(overrides: Partial<VocabularyLibraryItem> = {}): VocabularyLibraryItem {
  return {
    wordId: 'word-1',
    word: 'benefit',
    phoneticUk: '/ˈbenɪfɪt/',
    phoneticUs: '/ˈbenɪfɪt/',
    partOfSpeech: 'n.',
    meaningCn: '益处；好处',
    meaningEn: 'an advantage or profit',
    exampleSentence: 'Regular exercise has many benefits.',
    exampleTranslation: '规律运动有很多益处。',
    topic: 'HEALTH',
    topicLabel: '健康',
    cefr: 'B2',
    collocation: 'bring benefits',
    illustrationUrl: null,
    audioUkUrl: null,
    audioUsUrl: null,
    state: 'NEW',
    stability: 0,
    mastered: false,
    tags: ['健康'],
    ...overrides,
  }
}

interface StudyScenario {
  items: VocabularyStudyItem[]
  answerBodies: Record<string, unknown>[]
  settingsBodies: Record<string, unknown>[]
  queueRequests: number
  statsRequests: number
  settings: VocabularySettings
}

function setupFetch(
  items: VocabularyStudyItem[] = [makeItem()],
  options: {
    stats?: VocabularyStatsData
    settings?: VocabularySettings
    libraryItems?: VocabularyLibraryItem[]
    failQueue?: boolean
    /** 入口状态：默认 READY（已选词书、有可学任务）。 */
    entryState?: VocabularyEntryState
    newDone?: number
    reviewDone?: number
    dueReviews?: number
    /** 队列直接返回业务错误码，用来验证前端兜底（后端 409 时也不能出题）。 */
    queueErrorCode?: string
  } = {},
) {
  const scenario: StudyScenario = {
    items,
    answerBodies: [],
    settingsBodies: [],
    queueRequests: 0,
    statsRequests: 0,
    settings: options.settings ?? makeSettings(),
  }
  const fetchMock = stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    if (url.includes('/api/v1/vocabulary/study/review/queue')) {
      scenario.queueRequests += 1
      if (options.failQueue) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({
        body: successEnvelope({
          learnedCount: 42,
          dueCount: 7,
          items: scenario.items,
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/study/queue')) {
      scenario.queueRequests += 1
      if (options.failQueue) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      if (options.queueErrorCode) {
        return mockResponse({ status: 409, body: errorEnvelope(options.queueErrorCode) })
      }
      const dueCount = options.dueReviews ?? 4
      return mockResponse({
        body: successEnvelope({
          source: dueCount > 0 ? 'MIXED' : 'NEW',
          dueCount,
          newCount: scenario.items.length,
          dailyNewLimit: scenario.settings.newPerDay,
          dailyReviewLimit: 200,
          newDoneToday: options.newDone ?? 2,
          reviewDoneToday: options.reviewDone ?? 5,
          items: scenario.items,
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/entry')) {
      const state = options.entryState ?? 'READY'
      if (state === 'NO_BOOK') {
        return mockResponse({
          body: successEnvelope({
            state,
            selectedBookIds: [],
            activeBookId: null,
            activeBookName: null,
            plan: null,
            available: null,
            totals: { totalWords: 0, learned: 0, mastered: 0, dueToday: 0 },
          }),
        })
      }
      return mockResponse({
        body: successEnvelope({
          state,
          selectedBookIds: [BOOK_ID],
          activeBookId: BOOK_ID,
          activeBookName: '雅思核心词 · 精讲 60 词',
          plan: {
            newPerDay: scenario.settings.newPerDay,
            newDone: options.newDone ?? 2,
            reviewPerDay: 200,
            reviewDone: options.reviewDone ?? 5,
            targetRetention: scenario.settings.targetRetention,
            listenEnabled: true,
            spellingEnabled: true,
            studyScope: 'ALL',
          },
          available: {
            newWords: options.entryState === 'ALL_DONE' ? 0 : 9,
            dueReviews: options.dueReviews ?? 4,
            mistakes: 7,
            masteredDue: 0,
          },
          totals: { totalWords: 60, learned: 12, mastered: 4, dueToday: 9 },
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/study/answer') && method === 'POST') {
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
      scenario.answerBodies.push(body)
      return mockResponse({
        body: successEnvelope({
          state: 'LEARNING',
          stability: 3.173,
          difficulty: 5,
          intervalDays: 3,
          dueAt: '2026-12-28T00:00:00Z',
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/stats')) {
      scenario.statsRequests += 1
      return mockResponse({
        body: successEnvelope(
          options.stats ?? makeStats({ newPerDay: scenario.settings.newPerDay }),
        ),
      })
    }
    if (url.includes('/api/v1/vocabulary/settings')) {
      if (method === 'PUT') {
        const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
        scenario.settingsBodies.push(body)
        scenario.settings = {
          newPerDay: Number(body.newPerDay),
          targetRetention: Number(body.targetRetention),
        }
        return mockResponse({ body: successEnvelope(scenario.settings) })
      }
      return mockResponse({ body: successEnvelope(scenario.settings) })
    }
    if (url.includes('/api/v1/vocabulary/library')) {
      const items = options.libraryItems ?? [makeLibraryItem()]
      return mockResponse({
        body: successEnvelope({
          items,
          page: { page: 0, size: 20, totalElements: items.length, totalPages: 1 },
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/folders') && method === 'POST') {
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
      return mockResponse({
        body: successEnvelope({
          folder: { id: 'folder-new', name: String(body.name ?? '新分类'), wordCount: 0 },
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/folders') && method === 'GET') {
      return mockResponse({
        body: successEnvelope({ items: [FOLDER], total: 1 }),
      })
    }
    if (url.includes('/api/v1/vocabulary/favorites/') && method === 'PUT') {
      return mockResponse({
        body: successEnvelope({
          wordId: 'word-1',
          folderId: FOLDER.id,
          folderName: FOLDER.name,
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/favorites') && method === 'POST') {
      return mockResponse({
        body: successEnvelope({
          id: 'favorite-1',
          wordId: 'word-1',
          note: null,
          createdAt: '2026-12-25T08:00:00Z',
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/favorites/') && method === 'DELETE') {
      return mockResponse({ status: 204 })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return { fetchMock, scenario }
}

function stubRandom(value: number): void {
  vi.spyOn(Math, 'random').mockReturnValue(value)
}

/** 假音频：记录每次播放请求的地址，可手动触发 error 模拟加载失败（jsdom 不会真的放声音）。 */
class FakeAudio {
  static instances: FakeAudio[] = []
  src: string
  play = vi.fn(() => Promise.resolve())
  pause = vi.fn()
  private handlers: Record<string, Array<() => void>> = {}

  constructor(src: string) {
    this.src = src
    FakeAudio.instances.push(this)
  }

  addEventListener(type: string, handler: () => void): void {
    const list = this.handlers[type] ?? []
    list.push(handler)
    this.handlers[type] = list
  }

  emit(type: string): void {
    for (const handler of this.handlers[type] ?? []) handler()
  }

  static reset(): void {
    FakeAudio.instances = []
  }
}

/** 所有发音地址都加载失败（模拟断网）。 */
class BrokenAudio extends FakeAudio {
  play = vi.fn(() =>
    Promise.reject(Object.assign(new Error('load failed'), { name: 'NotSupportedError' })),
  )
}

enableAutoUnmount(afterEach)

const mountView = () =>
  mount(VocabularyView, {
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  })

const mountReview = () =>
  mount(VocabularyView, {
    props: { mode: 'review' },
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  })

describe('今日学习页 VocabularyView', () => {
  beforeEach(() => {
    window.localStorage.clear()
    FakeAudio.reset()
    routerMock.replace.mockClear()
    routerMock.push.mockClear()
    vi.stubGlobal('Audio', FakeAudio)
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('看义选词模式：选答案出反馈，点评分触发 study/answer 并自动进入下一张', async () => {
    stubRandom(0)
    const items = [makeItem(), makeItem({ wordId: 'word-2', word: 'climate', meaningCn: '气候' })]
    const { scenario } = setupFetch(items)
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-meaning-choice"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="study-meaning-cn"]').text()).toContain('益处；好处')
    expect(wrapper.findAll('.study-option')).toHaveLength(4)
    expect(wrapper.findAll('[data-testid="study-actions"]')).toHaveLength(0)

    await wrapper.get('[data-testid="study-choice-word-1"]').trigger('click')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答对了')
    expect(wrapper.findAll('[data-testid="study-actions"]')).toHaveLength(1)

    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    expect(scenario.answerBodies).toHaveLength(1)
    expect(scenario.answerBodies[0]).toMatchObject({
      wordId: 'word-1',
      rating: 'GOOD',
      mode: 'MEANING_CHOICE',
    })
    expect(wrapper.get('[data-testid="study-counter"]').text()).toContain('第 2 / 2 张')
  })

  it('听音辨词模式：卡片一出现就自动读，优先播词库自带音频', async () => {
    stubRandom(0.25)
    const { scenario } = setupFetch([
      makeItem({ audioUkUrl: '/audio/benefit-uk.mp3', audioUsUrl: '/audio/benefit-us.mp3' }),
    ])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-listen-choice"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="study-speak"]')).toHaveLength(1)
    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual(['/audio/benefit-uk.mp3'])

    // 点「再听一遍」会再播一次。
    await wrapper.get('[data-testid="study-speak"]').trigger('click')
    expect(FakeAudio.instances).toHaveLength(2)

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答错了')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    expect(scenario.answerBodies[0]).toMatchObject({
      wordId: 'word-1',
      rating: 'AGAIN',
      mode: 'LISTEN_CHOICE',
    })
  })

  it('词库没有自带音频时，听音卡自动播在线词典发音', async () => {
    stubRandom(0.25)
    setupFetch([makeItem({ audioUkUrl: null, audioUsUrl: null })])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-listen-choice"]')).toHaveLength(1)
    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual([
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    ])
  })

  it('听音卡所有发音地址都放不出来时提示换题型，点了就变成看义选词', async () => {
    vi.stubGlobal('Audio', BrokenAudio)
    stubRandom(0.25)
    setupFetch([makeItem({ audioUkUrl: null, audioUsUrl: null })])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="study-audio-unavailable"]').text()).toContain('发音加载失败')
    // 词库没带音频时只剩在线词典这一个地址，断网就会走到「听不了」的提示。
    expect(BrokenAudio.instances).toHaveLength(1)

    await wrapper.get('[data-testid="study-switch-meaning"]').trigger('click')
    expect(wrapper.findAll('[data-testid="study-meaning-choice"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="study-listen-choice"]')).toHaveLength(0)
  })

  it('拼写模式：按字母显示格子，边输入边回显并显示已填数量', async () => {
    stubRandom(0.6)
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-spelling"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="study-spelling-hint"]').text()).toBe(
      '共 7 个字母，首字母 b，已填 0 个',
    )
    // 7 个字母对应 7 个格子，首字母作为提示先亮着。
    const slots = wrapper
      .get('[data-testid="study-spelling-slots"]')
      .findAll('.study-spelling-slot')
    expect(slots).toHaveLength(7)
    expect(slots[0].text()).toBe('b')

    await wrapper.get('[data-testid="study-spelling-input"]').setValue('bene')
    expect(wrapper.get('[data-testid="study-spelling-hint"]').text()).toContain('已填 4 个')
    const typedSlots = wrapper
      .get('[data-testid="study-spelling-slots"]')
      .findAll('.study-spelling-slot')
    expect(typedSlots.map((slot) => slot.text()).join('')).toBe('bene')

    await wrapper.get('[data-testid="study-spelling-input"]').setValue('benefit')
    await wrapper.get('.study-spelling-form').trigger('submit')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答对了')
    // 检查过之后按钮收起来，只留「记住了」，避免同一个动作摆两次。
    expect(wrapper.findAll('[data-testid="study-check-spelling"]')).toHaveLength(0)

    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()
    expect(scenario.answerBodies[0]).toMatchObject({
      wordId: 'word-1',
      rating: 'GOOD',
      mode: 'SPELLING',
    })
  })

  it('拼写输入只收英文字母，中文和数字会被丢掉', async () => {
    stubRandom(0.6)
    setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    const input = wrapper.get('[data-testid="study-spelling-input"]')
    await input.setValue('词')
    expect((input.element as HTMLInputElement).value).toBe('')
    expect(wrapper.get('[data-testid="study-spelling-hint"]').text()).toContain('已填 0 个')

    await input.setValue('be词ne1')
    expect((input.element as HTMLInputElement).value).toBe('bene')
    expect(wrapper.get('[data-testid="study-spelling-hint"]').text()).toContain('已填 4 个')
    const slots = wrapper
      .get('[data-testid="study-spelling-slots"]')
      .findAll('.study-spelling-slot')
    expect(slots.map((slot) => slot.text()).join('')).toBe('bene')

    // 超过单词长度也不会往格子里多塞字母。
    await input.setValue('benefitbenefit')
    expect((input.element as HTMLInputElement).value).toBe('benefit')
  })

  it('收藏先选分类：选中分类后落库，再点一次取消收藏', async () => {
    stubRandom(0)
    const { fetchMock } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="study-favorite"]').text()).toContain('收藏')
    await wrapper.get('[data-testid="study-favorite"]').trigger('click')
    await flushPromises()

    // 点「收藏」先把分类面板亮出来，此时还没写库
    expect(wrapper.findAll('[data-testid="favorite-folder-picker"]')).toHaveLength(1)
    expect(
      fetchMock.mock.calls.some(
        ([input, init]) =>
          String(input).endsWith('/api/v1/vocabulary/favorites') && init?.method === 'POST',
      ),
    ).toBe(false)

    await wrapper.get(`[data-testid="favorite-folder-${FOLDER.id}"]`).trigger('click')
    await flushPromises()

    const putCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(putCall).toBeTruthy()
    expect(JSON.parse(String(putCall?.[1]?.body))).toEqual({ folderId: FOLDER.id })
    expect(wrapper.findAll('[data-testid="favorite-folder-picker"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="study-favorite"]').text()).toContain('已收藏')
    expect(wrapper.get('[data-testid="study-favorite-notice"]').text()).toContain('写作高频')

    await wrapper.get('[data-testid="study-favorite"]').trigger('click')
    await flushPromises()
    const deleteCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'DELETE')
    expect(deleteCall).toBeTruthy()
    expect(wrapper.get('[data-testid="study-favorite"]').text()).not.toContain('已收藏')
  })

  it('分类面板里可以选「未分类」，走普通收藏接口', async () => {
    stubRandom(0)
    const { fetchMock } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-favorite"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="favorite-folder-none"]').trigger('click')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith('/api/v1/vocabulary/favorites') && init?.method === 'POST',
    )
    expect(postCall).toBeTruthy()
    expect(wrapper.get('[data-testid="study-favorite-notice"]').text()).toContain('未分类')
  })

  it('分类面板里可以现场新建分类并直接收藏进去', async () => {
    stubRandom(0)
    const { fetchMock } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-favorite"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="favorite-folder-new-toggle"]').trigger('click')
    await wrapper.get('[data-testid="favorite-folder-new-input"]').setValue('听力场景')
    await wrapper.get('.folder-picker__create').trigger('submit')
    await flushPromises()

    const postFolder = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith('/api/v1/vocabulary/folders') && init?.method === 'POST',
    )
    expect(postFolder).toBeTruthy()
    const putCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith('/api/v1/vocabulary/favorites/word-1/folder') &&
        init?.method === 'PUT',
    )
    expect(putCall).toBeTruthy()
    expect(JSON.parse(String(putCall?.[1]?.body))).toEqual({ folderId: 'folder-new' })
    expect(wrapper.get('[data-testid="study-favorite-notice"]').text()).toContain('听力场景')
  })

  it('答错后主动问要不要加入生词本，选加入并挑分类即收藏', async () => {
    stubRandom(0)
    const { fetchMock } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    const prompt = wrapper.get('[data-testid="study-collect-prompt"]')
    expect(prompt.text()).toContain('这个词要加入生词本吗？')

    await wrapper.get('[data-testid="study-collect-accept"]').trigger('click')
    await flushPromises()
    await wrapper.get(`[data-testid="favorite-folder-${FOLDER.id}"]`).trigger('click')
    await flushPromises()

    const putCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(putCall).toBeTruthy()
    expect(wrapper.findAll('[data-testid="study-collect-prompt"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="study-favorite"]').text()).toContain('已收藏')
  })

  it('答错后选不用了就不再追问，答对也不追问', async () => {
    stubRandom(0)
    setupFetch([makeItem(), makeItem({ wordId: 'word-2', word: 'climate' })])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    await wrapper.get('[data-testid="study-collect-decline"]').trigger('click')
    expect(wrapper.findAll('[data-testid="study-collect-prompt"]')).toHaveLength(0)

    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    // 第二张是听音辨词，选对了不应该出现追问。
    await wrapper.get('[data-testid="study-choice-word-2"]').trigger('click')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答对了')
    expect(wrapper.findAll('[data-testid="study-collect-prompt"]')).toHaveLength(0)
  })

  it('答错的词换题型插回队列后面，直到答对才算过关', async () => {
    stubRandom(0)
    const items = [
      makeItem(),
      makeItem({ wordId: 'word-2', word: 'climate', meaningCn: '气候' }),
      makeItem({ wordId: 'word-3', word: 'society', meaningCn: '社会' }),
    ]
    const { scenario } = setupFetch(items)
    const wrapper = mountView()
    await flushPromises()

    // 第 1 张 benefit 看义选词选错：给提示，评「记得」也不算过关，词会插回队列。
    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    expect(wrapper.get('[data-testid="study-retry-hint"]').text()).toContain('再考一次')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="study-counter"]').text()).toContain('第 2 / 4 张')
    expect(wrapper.findAll('[data-testid="study-retry-badge"]')).toHaveLength(0)

    // 第 2 张 climate 听音辨词答对过关，不插回。
    await wrapper.get('[data-testid="study-choice-word-2"]').trigger('click')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="study-counter"]').text()).toContain('第 3 / 4 张')

    // 第 3 张 society 拼写答对过关，不插回。
    await wrapper.get('[data-testid="study-spelling-input"]').setValue('society')
    await wrapper.get('.study-spelling-form').trigger('submit')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    // 第 4 张是 benefit 的重练卡：带「再练一次」标记，题型换成拼写。
    expect(wrapper.get('[data-testid="study-counter"]').text()).toContain('第 4 / 4 张')
    expect(wrapper.findAll('[data-testid="study-retry-badge"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="study-spelling"]')).toHaveLength(1)
    await wrapper.get('[data-testid="study-spelling-input"]').setValue('benefit')
    await wrapper.get('.study-spelling-form').trigger('submit')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答对了')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-finished"]')).toHaveLength(1)
    expect(scenario.answerBodies).toHaveLength(4)
    expect(scenario.answerBodies[3]).toMatchObject({
      wordId: 'word-1',
      rating: 'GOOD',
      mode: 'SPELLING',
    })
    // 答对率按实际答题次数算：4 次里错 1 次。
    expect(wrapper.get('[data-testid="study-accuracy"]').text()).toContain('今日答对率 75%')
  })

  it('重练卡再答错会继续换题型插回，直到答对才结束', async () => {
    stubRandom(0)
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    // 只剩一个词时重练卡紧接在后面，换成拼写题。
    expect(wrapper.get('[data-testid="study-counter"]').text()).toContain('第 2 / 2 张')
    expect(wrapper.findAll('[data-testid="study-retry-badge"]')).toHaveLength(1)
    await wrapper.get('[data-testid="study-spelling-input"]').setValue('benifit')
    await wrapper.get('.study-spelling-form').trigger('submit')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答错了')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    // 第二次答错：再插回一张，题型换成语境填词。
    expect(wrapper.get('[data-testid="study-counter"]').text()).toContain('第 3 / 3 张')
    expect(wrapper.findAll('[data-testid="study-cloze"]')).toHaveLength(1)
    await wrapper.get('[data-testid="study-cloze-input"]').setValue('benefits')
    await wrapper.get('[data-testid="study-cloze-form"]').trigger('submit')
    expect(wrapper.get('[data-testid="study-feedback"]').text()).toContain('答对了')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-finished"]')).toHaveLength(1)
    expect(scenario.answerBodies).toHaveLength(3)
  })

  it('复习模式答错同样当场重练，本轮张数随之增加', async () => {
    stubRandom(0)
    const { scenario } = setupFetch([makeItem({ isNew: false })])
    const wrapper = mount(VocabularyView, {
      props: { mode: 'review' },
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    expect(scenario.answerBodies[0]).toMatchObject({ wordId: 'word-1', rating: 'AGAIN' })
    expect(wrapper.get('[data-testid="study-progress-text"]').text()).toContain(
      '本轮已复习 1 / 2 张',
    )
    expect(wrapper.findAll('[data-testid="study-retry-badge"]')).toHaveLength(1)
  })

  it('单词卡模式：翻面前只有「翻面」按钮，翻面后展示释义、例句与搭配，再点「记住了」进下一张', async () => {
    stubRandom(0.85)
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-flashcard"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="study-word"]').text()).toBe('benefit')
    expect(wrapper.findAll('[data-testid="study-actions"]')).toHaveLength(0)
    // 单词卡一出现就自动读，单词旁边有喇叭按钮可以重听。
    expect(wrapper.findAll('[data-testid="study-speak"]')).toHaveLength(1)
    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual([
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    ])

    await wrapper.get('[data-testid="study-reveal"]').trigger('click')
    // 翻面看释义不再重复读一次。
    expect(FakeAudio.instances).toHaveLength(1)
    const back = wrapper.get('[data-testid="study-flashcard-back"]')
    expect(back.text()).toContain('益处；好处')
    expect(back.text()).toContain('bring benefits')
    expect(back.text()).toContain('Regular exercise has many benefits.')

    const next = wrapper.get('[data-testid="study-next"]')
    expect(next.text()).toBe('记住了')
    await next.trigger('click')
    await flushPromises()
    expect(scenario.answerBodies[0]).toMatchObject({
      wordId: 'word-1',
      rating: 'GOOD',
      mode: 'FLASHCARD',
    })
  })

  it('有配图的具体名词在单词卡上出图，无图（抽象词）不占位', async () => {
    stubRandom(0.85)
    setupFetch([
      makeItem({
        word: 'airport',
        illustrationUrl: '/illustrations/1f6eb.svg',
        exampleSentence: 'The airport was crowded at dawn.',
      }),
    ])
    const withImage = mountView()
    await flushPromises()
    const img = withImage.get('[data-testid="study-illustration"]')
    expect(img.attributes('src')).toBe('/illustrations/1f6eb.svg')
    expect(withImage.findAll('[data-testid="study-word"]')).toHaveLength(1)

    stubRandom(0.85)
    setupFetch([makeItem({ word: 'benefit', illustrationUrl: null })])
    const withoutImage = mountView()
    await flushPromises()
    expect(withoutImage.findAll('[data-testid="study-illustration"]')).toHaveLength(0)
  })

  it('看义选词答题前不读，答完才读一遍并出反馈里的喇叭按钮', async () => {
    stubRandom(0)
    setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    // 答题前读出来等于把答案念给学员听，所以一张卡都不该播。
    expect(FakeAudio.instances).toHaveLength(0)

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    await flushPromises()

    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual([
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    ])
    expect(wrapper.findAll('[data-testid="study-feedback-speak"]')).toHaveLength(1)
  })

  it('复习模式里单词卡同样一出现就自动读', async () => {
    stubRandom(0.85)
    setupFetch([makeItem({ isNew: false })])
    const wrapper = mountReview()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-flashcard"]')).toHaveLength(1)
    expect(FakeAudio.instances.map((audio) => audio.src)).toEqual([
      'https://dict.youdao.com/dictvoice?audio=benefit&type=1',
    ])
    expect(wrapper.findAll('[data-testid="study-speak"]')).toHaveLength(1)
  })

  it('队列空时显示完成页、今日答对率和生词本/词库入口', async () => {
    setupFetch([])
    const wrapper = mountView()
    await flushPromises()

    const finished = wrapper.get('[data-testid="study-finished"]')
    expect(finished.text()).toContain('今日任务完成，明天再来')
    expect(wrapper.get('[data-testid="study-accuracy"]').text()).toContain('今日答对率 0%')
    expect(wrapper.findAll('[data-testid="study-notebook-link"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="study-finished-library-link"]')).toHaveLength(1)
  })

  it('复习模式只拉复习队列，标题与进度按本轮抽词显示', async () => {
    stubRandom(0)
    const { fetchMock, scenario } = setupFetch([
      makeItem({ isNew: false }),
      makeItem({ wordId: 'word-2', word: 'climate', meaningCn: '气候', isNew: false }),
    ])
    const wrapper = mount(VocabularyView, {
      props: { mode: 'review' },
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()

    // 复习模式不再请求学习队列
    const urls = fetchMock.mock.calls.map(([input]) => String(input))
    expect(urls.some((url) => url.includes('/study/review/queue'))).toBe(true)
    expect(urls.some((url) => url.includes('/study/queue'))).toBe(false)
    expect(wrapper.get('.auth-title').text()).toBe('每日复习')
    expect(wrapper.get('[data-testid="study-header-hint"]').text()).toContain('从学过的词里抽')
    const progress = wrapper.get('[data-testid="study-progress-text"]').text()
    expect(progress).toContain('本轮已复习 0 / 2 张')
    expect(wrapper.get('[data-testid="study-review-pool"]').text()).toBe(
      '可复习的词 42 个 · 今天到期 7 个',
    )
    expect(wrapper.findAll('[data-testid="study-review-link"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="study-new-words-link"]')).toHaveLength(1)
    // 复习页只留四个数字，热力图和话题分布留在背单词页，避免下面一片花。
    expect(wrapper.findAll('[data-testid="stats-heatmap"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="stats-topic-bars"]')).toHaveLength(0)

    await wrapper.get('[data-testid="study-choice-word-1"]').trigger('click')
    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()

    expect(scenario.answerBodies).toHaveLength(1)
    expect(wrapper.get('[data-testid="study-progress-text"]').text()).toContain(
      '本轮已复习 1 / 2 张',
    )
  })

  it('背新词页在有学过的词时给出「复习」入口', async () => {
    setupFetch([makeItem()], { stats: makeStats({ learned: 12, dueToday: 3 }) })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="study-review-link"]').text()).toBe('复习 · 3')
  })

  it('展示学习统计：四个数字和话题掌握条', async () => {
    setupFetch([makeItem()], { stats: makeStats() })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="stat-learned"]').text()).toBe('12')
    expect(wrapper.get('[data-testid="stat-mastered"]').text()).toBe('4')
    expect(wrapper.get('[data-testid="stat-due"]').text()).toBe('3')
    expect(wrapper.get('[data-testid="stat-streak"]').text()).toBe('5')
    // 热力图已下线，不再渲染。
    expect(wrapper.findAll('[data-testid="stats-heatmap"]')).toHaveLength(0)
    expect(wrapper.findAll('.heatmap__cell')).toHaveLength(0)
    const topicPanel = wrapper.get('[data-testid="stats-topic-bars"]')
    expect(topicPanel.text()).toContain('健康')
    expect(topicPanel.text()).toContain('3 / 10')
  })

  it('设置弹窗可以修改每日新词数量与目标记忆率', async () => {
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-settings-open"]').trigger('click')
    expect(wrapper.findAll('[data-testid="study-settings-dialog"]')).toHaveLength(1)

    await wrapper.get('[data-testid="study-settings-new-per-day"]').setValue('20')
    await wrapper.get('[data-testid="study-settings-retention"]').setValue(0.85)
    await wrapper.get('[data-testid="study-settings-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.settingsBodies).toHaveLength(1)
    expect(scenario.settingsBodies[0]).toEqual({ newPerDay: 20, targetRetention: 0.85 })
    expect(wrapper.findAll('[data-testid="study-settings-dialog"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="study-progress-text"]').text()).toContain('2 / 20')
  })

  it('每日新词数量是档位选择，选自定义才出现手填框', async () => {
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-settings-open"]').trigger('click')
    const preset = wrapper.get('[data-testid="study-settings-new-per-day"]')
    expect(preset.element.tagName).toBe('SELECT')
    expect(preset.findAll('option').map((option) => option.text())).toEqual([
      '10 个',
      '20 个',
      '50 个',
      '100 个',
      '150 个',
      '200 个',
      '自定义…',
    ])
    expect(wrapper.findAll('[data-testid="study-settings-custom-input"]')).toHaveLength(1)

    // 当前是一个档位（15 不在档位里，先把 select 拨到 20）时手填框要收起。
    await preset.setValue('20')
    expect(wrapper.findAll('[data-testid="study-settings-custom-input"]')).toHaveLength(0)

    await preset.setValue('custom')
    expect(wrapper.findAll('[data-testid="study-settings-custom-input"]')).toHaveLength(1)

    await wrapper.get('[data-testid="study-settings-custom-input"]').setValue(37)
    await wrapper.get('[data-testid="study-settings-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.settingsBodies[0]).toMatchObject({ newPerDay: 37 })
  })

  it('自定义数量超出 5–200 时不提交并给出提示', async () => {
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-settings-open"]').trigger('click')
    await wrapper.get('[data-testid="study-settings-new-per-day"]').setValue('custom')
    await wrapper.get('[data-testid="study-settings-custom-input"]').setValue(500)
    await wrapper.get('[data-testid="study-settings-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.settingsBodies).toHaveLength(0)
    expect(wrapper.get('[data-testid="study-settings-dialog"]').text()).toContain(
      '每日新词数量请填 5–200 之间的整数',
    )
  })

  it('调高每日新词目标后立刻重拉队列，多出来的词马上能背', async () => {
    stubRandom(0)
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()
    expect(scenario.queueRequests).toBe(1)

    await wrapper.get('[data-testid="study-settings-open"]').trigger('click')
    await wrapper.get('[data-testid="study-settings-new-per-day"]').setValue('20')
    await wrapper.get('[data-testid="study-settings-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.queueRequests).toBe(2)
    expect(wrapper.findAll('[data-testid="study-meaning-choice"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="study-counter"]')).toHaveLength(1)
  })

  it('加载失败时显示中文错误与重试按钮', async () => {
    setupFetch([makeItem()], { failQueue: true })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="study-error"]').text()).toContain('服务暂时不可用')
    expect(wrapper.findAll('[data-testid="study-retry"]')).toHaveLength(1)
  })

  it('顶部同时给出当前词书、今日新词与今日复习两条进度', async () => {
    stubRandom(0)
    setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('.study-progress__book').text()).toContain('精讲 60 词')
    const lines = wrapper.findAll('.study-progress__line')
    expect(lines).toHaveLength(2)
    // 新词进度按「今日已学 / 每日目标」，复习进度按「今日已复习 / 今天到期」，互不混算。
    expect(lines[0].text()).toContain('今日新词')
    expect(lines[0].text()).toContain('2 / 15')
    expect(lines[1].text()).toContain('今日复习')
    expect(lines[1].text()).toContain('5 / 9')
  })

  it('答错时词形只出现在反馈区的正确答案里，答对才把单词摆到卡片顶部', async () => {
    stubRandom(0)
    setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-word"]')).toHaveLength(0)
    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    expect(wrapper.findAll('[data-testid="study-word"]')).toHaveLength(0)
    const feedback = wrapper.get('[data-testid="study-feedback"]')
    expect(feedback.text()).toContain('benefit')
    expect(feedback.text()).toContain('/ˈbenɪfɪt/')
    expect(feedback.text()).toContain('n.')

    await wrapper.get('[data-testid="study-next"]').trigger('click')
    await flushPromises()
    // 第二张是同一个词的重练卡（拼写），答对后词形出现在顶部。
    await wrapper.get('[data-testid="study-spelling-input"]').setValue('benefit')
    await wrapper.get('.study-spelling-form').trigger('submit')
    expect(wrapper.findAll('[data-testid="study-word"]')).toHaveLength(1)
  })

  it('反馈区可以打开单词详情抽屉，抽屉里给英/美发音、释义、例句与搭配', async () => {
    stubRandom(0)
    setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-choice-d-1"]').trigger('click')
    await wrapper.get('[data-testid="study-open-detail"]').trigger('click')

    const drawer = wrapper.get('[data-testid="word-detail"]')
    expect(drawer.text()).toContain('benefit')
    expect(drawer.get('[data-testid="word-detail-meaning"]').text()).toContain('益处；好处')
    expect(drawer.get('[data-testid="word-detail-en"]').text()).toContain('an advantage')
    expect(drawer.get('[data-testid="word-detail-example"]').text()).toContain(
      'Regular exercise has many benefits.',
    )
    expect(drawer.get('[data-testid="word-detail-collocation"]').text()).toContain('bring benefits')
    expect(wrapper.findAll('[data-testid="word-detail-speak-uk"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="word-detail-speak-us"]')).toHaveLength(1)

    await wrapper.get('[data-testid="word-detail-close"]').trigger('click')
    expect(wrapper.findAll('[data-testid="word-detail"]')).toHaveLength(0)
  })

  it('拼错时逐个字母标出填错的位置', async () => {
    stubRandom(0.6)
    setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="study-spelling-input"]').setValue('benifit')
    await wrapper.get('.study-spelling-form').trigger('submit')

    const slots = wrapper
      .get('[data-testid="study-spelling-slots"]')
      .findAll('.study-spelling-slot')
    const wrong = slots.filter((slot) => slot.classes().includes('study-spelling-slot--wrong'))
    expect(wrong.length).toBeGreaterThan(0)
    expect(wrong[0].text()).toBe('i')
  })
})

describe('学习页的词书入口守卫', () => {
  beforeEach(() => {
    window.localStorage.clear()
    FakeAudio.reset()
    routerMock.replace.mockClear()
    routerMock.push.mockClear()
    vi.stubGlobal('Audio', FakeAudio)
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('情况 A：没选词书时不背单词，直接跳到词书选择页', async () => {
    const { scenario } = setupFetch([makeItem()], { entryState: 'NO_BOOK' })
    const wrapper = mountView()
    await flushPromises()

    expect(routerMock.replace).toHaveBeenCalledWith({
      path: ROUTES.STUDENT_VOCABULARY_BOOKS,
      query: { reason: 'no-book' },
    })
    // 一张卡都不许出，也不能去拉队列。
    expect(wrapper.findAll('[data-testid="study-meaning-choice"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="study-flashcard"]')).toHaveLength(0)
    expect(scenario.queueRequests).toBe(0)
  })

  it('情况 B：词书为空时提示该词书暂无单词，并给换书入口', async () => {
    const { scenario } = setupFetch([], { entryState: 'BOOK_EMPTY' })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="study-book-empty"]').text()).toContain('这本词书里还没有单词')
    expect(wrapper.findAll('[data-testid="study-book-empty-link"]')).toHaveLength(1)
    expect(scenario.queueRequests).toBe(0)
  })

  it('情况 C：全部学完时显示学完状态，而不是「明天再来」', async () => {
    setupFetch([], { entryState: 'ALL_DONE', dueReviews: 0 })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="study-finished"]').text()).toContain('这些词书已经学完了')
    // 学完给的是复习与换书出口，不再给「再练一轮」。
    expect(wrapper.get('[data-testid="study-finished-library-link"]').text()).toContain(
      '再复习一轮',
    )
    expect(wrapper.findAll('[data-testid="study-practice-again"]')).toHaveLength(0)
  })

  it('后端 409 兜底：队列返回词书校验错误时同样跳回词书选择页', async () => {
    setupFetch([makeItem()], { queueErrorCode: ERROR_CODES.VOCABULARY_BOOK_REQUIRED })
    mountView()
    await flushPromises()

    expect(routerMock.replace).toHaveBeenCalledWith({
      path: ROUTES.STUDENT_VOCABULARY_BOOKS,
      query: { reason: 'no-book' },
    })
  })

  it('队列返回「词书为空」错误码时显示空词书态，不显示英文错误', async () => {
    setupFetch([makeItem()], { queueErrorCode: ERROR_CODES.VOCABULARY_BOOK_EMPTY })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="study-book-empty"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="study-error"]')).toHaveLength(0)
  })

  it('情况 E：只有新词没有到期复习时，只学新词并标注任务来源', async () => {
    stubRandom(0)
    setupFetch([makeItem()], { dueReviews: 0, newDone: 0, reviewDone: 0 })
    const wrapper = mountView()
    await flushPromises()

    const hint = wrapper.get('[data-testid="study-source-hint"]').text()
    expect(hint).toContain('只学新词')
    expect(hint).toContain('今日新词 0/15')
    expect(wrapper.findAll('[data-testid="study-meaning-choice"]')).toHaveLength(1)
  })
})
