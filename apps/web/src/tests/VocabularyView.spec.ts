import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { ReviewResult, VocabularyItem, VocabularyProgressData } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import VocabularyView from '../views/VocabularyView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeItem(overrides: Partial<VocabularyItem> = {}): VocabularyItem {
  return {
    wordId: 'word-1',
    word: 'benefit',
    phonetic: '/ˈbenɪfɪt/',
    partOfSpeech: 'n.',
    meaningCn: '益处；好处',
    meaningEn: 'an advantage or profit',
    exampleSentence: 'Regular exercise has many benefits.',
    exampleTranslation: '规律运动有很多益处。',
    tags: 'health',
    level: 'B2',
    stage: 0,
    dueNow: false,
    favorited: false,
    ...overrides,
  }
}

function makeTodayItems(): VocabularyItem[] {
  return [
    makeItem(),
    makeItem({
      wordId: 'word-2',
      word: 'climate',
      phonetic: '/ˈklaɪmət/',
      partOfSpeech: 'n.',
      meaningCn: '气候',
      meaningEn: 'the general weather conditions of an area',
      exampleSentence: 'Climate change affects every country.',
      exampleTranslation: '气候变化影响每个国家。',
      tags: 'environment',
      level: 'B1',
    }),
  ]
}

function makeProgress(overrides: Partial<VocabularyProgressData> = {}): VocabularyProgressData {
  return {
    totalWords: 2,
    learningCount: 0,
    masteredCount: 0,
    dueCount: 0,
    todayReviewedCount: 0,
    ...overrides,
  }
}

interface FavoriteCall {
  method: string
  wordId: string
}

interface FetchScenario {
  items: VocabularyItem[]
  todayRequests: number
  reviewBodies: Record<string, unknown>[]
  reviewedCount: number
  favoriteCalls: FavoriteCall[]
  favoriteTotal: number
  notebookTotal: number
}

function setupFetch(
  initialItems: VocabularyItem[] = makeTodayItems(),
  options: { failFavorite?: boolean } = {},
) {
  const scenario: FetchScenario = {
    items: initialItems,
    todayRequests: 0,
    reviewBodies: [],
    reviewedCount: 0,
    favoriteCalls: [],
    favoriteTotal: initialItems.filter((item) => item.favorited).length,
    notebookTotal: initialItems.filter((item) => item.favorited).length,
  }
  const fetchMock = stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    if (url.includes('/api/v1/vocabulary/favorites')) {
      if (method === 'POST') {
        const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
        const wordId = String(body.wordId ?? '')
        scenario.favoriteCalls.push({ method: 'POST', wordId })
        if (options.failFavorite) {
          return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
        }
        scenario.favoriteTotal += 1
        return mockResponse({
          body: successEnvelope({
            id: 'favorite-1',
            wordId,
            note: null,
            createdAt: '2026-12-25T08:00:00Z',
          }),
        })
      }
      if (method === 'DELETE') {
        const wordId = decodeURIComponent(url.split('/').pop() ?? '')
        scenario.favoriteCalls.push({ method: 'DELETE', wordId })
        if (options.failFavorite) {
          return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
        }
        scenario.favoriteTotal = Math.max(0, scenario.favoriteTotal - 1)
        scenario.notebookTotal = Math.max(0, scenario.notebookTotal - 1)
        return mockResponse({ status: 204 })
      }
      return mockResponse({
        body: successEnvelope({ items: [], total: scenario.favoriteTotal }),
      })
    }
    if (url.includes('/api/v1/vocabulary/notebook')) {
      return mockResponse({
        body: successEnvelope({ items: [], total: scenario.notebookTotal }),
      })
    }
    if (url.includes('/api/v1/vocabulary/today')) {
      scenario.todayRequests += 1
      return mockResponse({
        body: successEnvelope({
          items: scenario.items,
          dueCount: Math.max(0, scenario.items.length - 2),
          newCount: scenario.items.length,
          learnedCount: scenario.reviewedCount,
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/progress')) {
      return mockResponse({
        body: successEnvelope(makeProgress({ todayReviewedCount: scenario.reviewedCount })),
      })
    }
    if (url.endsWith('/review') && method === 'POST') {
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
      scenario.reviewBodies.push(body)
      scenario.reviewedCount += 1
      const result = body.result as ReviewResult
      return mockResponse({
        body: successEnvelope({
          wordId: url.split('/').slice(-2)[0],
          stage: result === 'KNOWN' ? 1 : 0,
          nextReviewAt: '2026-12-25T08:00:00Z',
          correctCount: result === 'KNOWN' ? 1 : 0,
          wrongCount: result === 'KNOWN' ? 0 : 1,
        }),
      })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return { fetchMock, scenario }
}

enableAutoUnmount(afterEach)

const mountView = () =>
  mount(VocabularyView, {
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  })

describe('背单词页 VocabularyView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('显示释义 → 点认识 → 进度前进到下一个单词', async () => {
    const { fetchMock, scenario } = setupFetch()
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="word-text"]').text()).toBe('benefit')
    expect(wrapper.get('[data-testid="vocab-progress"]').text()).toContain('第 1 / 2')
    expect(wrapper.get('[data-testid="stat-today"]').text()).toBe('0')
    expect(wrapper.findAll('[data-testid="word-details"]')).toHaveLength(0)

    await wrapper.get('[data-testid="reveal-button"]').trigger('click')
    expect(wrapper.get('[data-testid="word-details"]').text()).toContain('益处；好处')
    expect(wrapper.get('[data-testid="word-meaning-en"]').text()).toContain('an advantage')
    expect(wrapper.get('[data-testid="word-example"]').text()).toContain(
      'Regular exercise has many benefits.',
    )
    expect(wrapper.get('[data-testid="word-example-translation"]').text()).toContain(
      '规律运动有很多益处。',
    )

    await wrapper.get('[data-testid="review-known"]').trigger('click')
    await flushPromises()

    const reviewCall = fetchMock.mock.calls.find(
      ([input, init]) => init?.method === 'POST' && String(input).includes('/review'),
    )
    expect(reviewCall).toBeTruthy()
    expect(String(reviewCall?.[0])).toContain('/api/v1/vocabulary/word-1/review')
    expect(scenario.reviewBodies).toEqual([{ result: 'KNOWN' }])
    expect(wrapper.get('[data-testid="word-text"]').text()).toBe('climate')
    expect(wrapper.get('[data-testid="vocab-progress"]').text()).toContain('第 2 / 2')
    expect(wrapper.findAll('[data-testid="word-details"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="stat-today"]').text()).toBe('1')
  })

  it('空格显示释义，数字键 1 对应认识', async () => {
    const { scenario } = setupFetch()
    const wrapper = mountView()
    await flushPromises()

    window.dispatchEvent(new KeyboardEvent('keydown', { key: ' ', code: 'Space' }))
    await flushPromises()
    expect(wrapper.get('[data-testid="word-details"]').text()).toContain('益处；好处')

    window.dispatchEvent(new KeyboardEvent('keydown', { key: '1', code: 'Digit1' }))
    await flushPromises()
    expect(scenario.reviewBodies).toEqual([{ result: 'KNOWN' }])
    expect(wrapper.get('[data-testid="word-text"]').text()).toBe('climate')
  })

  it('一批背完后显示完成态，点再来一组重新拉取今日单词', async () => {
    const { scenario } = setupFetch([makeItem()])
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="reveal-button"]').trigger('click')
    await wrapper.get('[data-testid="review-forgot"]').trigger('click')
    await flushPromises()

    expect(scenario.reviewBodies).toEqual([{ result: 'FORGOT' }])
    expect(wrapper.get('[data-testid="vocab-finished"]').text()).toContain('今日已背完，明天再来')
    expect(wrapper.findAll('[data-testid="vocab-progress"]')).toHaveLength(0)

    const requestsBefore = scenario.todayRequests
    await wrapper.get('[data-testid="vocab-next-batch"]').trigger('click')
    await flushPromises()

    expect(scenario.todayRequests).toBe(requestsBefore + 1)
    expect(wrapper.get('[data-testid="word-text"]').text()).toBe('benefit')
  })

  it('加载失败时显示中文错误与重试按钮', async () => {
    stubFetch(async () =>
      mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) }),
    )
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="vocab-error"]').text()).toContain('服务暂时不可用')
    expect(wrapper.findAll('[data-testid="vocab-retry"]')).toHaveLength(1)
  })

  it('星标点击即时切换收藏状态，再点一次取消收藏', async () => {
    const { scenario } = setupFetch()
    const wrapper = mountView()
    await flushPromises()

    const toggle = wrapper.get('[data-testid="favorite-toggle"]')
    expect(toggle.attributes('aria-pressed')).toBe('false')
    expect(toggle.text()).toContain('收藏')
    expect(toggle.text()).not.toContain('已收藏')

    await toggle.trigger('click')
    await flushPromises()

    expect(scenario.favoriteCalls).toEqual([{ method: 'POST', wordId: 'word-1' }])
    expect(wrapper.get('[data-testid="favorite-toggle"]').attributes('aria-pressed')).toBe('true')
    expect(wrapper.get('[data-testid="favorite-toggle"]').text()).toContain('已收藏')
    expect(wrapper.get('[data-testid="vocab-notebook-link"]').text()).toContain('已收藏 1 个')

    await wrapper.get('[data-testid="favorite-toggle"]').trigger('click')
    await flushPromises()

    expect(scenario.favoriteCalls).toEqual([
      { method: 'POST', wordId: 'word-1' },
      { method: 'DELETE', wordId: 'word-1' },
    ])
    expect(wrapper.get('[data-testid="favorite-toggle"]').attributes('aria-pressed')).toBe('false')
  })

  it('收藏失败时回滚星标状态并提示错误', async () => {
    const { scenario } = setupFetch(makeTodayItems(), { failFavorite: true })
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="favorite-toggle"]').trigger('click')
    await flushPromises()

    expect(scenario.favoriteCalls).toEqual([{ method: 'POST', wordId: 'word-1' }])
    expect(wrapper.get('[data-testid="favorite-toggle"]').attributes('aria-pressed')).toBe('false')
    expect(wrapper.get('[data-testid="favorite-toggle"]').text()).not.toContain('已收藏')
    expect(wrapper.get('[data-testid="vocab-action-error"]').text()).toContain('服务暂时不可用')
  })

  it('浏览器不支持朗读时隐藏朗读按钮', async () => {
    vi.stubGlobal('speechSynthesis', undefined)
    vi.stubGlobal('SpeechSynthesisUtterance', undefined)
    setupFetch()
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="speak-button"]')).toHaveLength(0)
  })

  it('浏览器支持朗读时点击朗读按钮以英文朗读当前单词', async () => {
    const speak = vi.fn()
    const cancel = vi.fn()
    class FakeUtterance {
      lang = ''
      rate = 1
      constructor(readonly text: string) {}
    }
    vi.stubGlobal('speechSynthesis', { speak, cancel })
    vi.stubGlobal('SpeechSynthesisUtterance', FakeUtterance)
    setupFetch()
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-testid="speak-button"]').trigger('click')

    expect(speak).toHaveBeenCalledTimes(1)
    const utterance = speak.mock.calls[0][0] as FakeUtterance
    expect(utterance.text).toBe('benefit')
    expect(utterance.lang).toBe('en-US')
    expect(utterance.rate).toBe(0.9)
  })
})
