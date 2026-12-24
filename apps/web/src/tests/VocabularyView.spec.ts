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

interface FetchScenario {
  items: VocabularyItem[]
  todayRequests: number
  reviewBodies: Record<string, unknown>[]
  reviewedCount: number
}

function setupFetch(initialItems: VocabularyItem[] = makeTodayItems()) {
  const scenario: FetchScenario = {
    items: initialItems,
    todayRequests: 0,
    reviewBodies: [],
    reviewedCount: 0,
  }
  const fetchMock = stubFetch(async (input, init) => {
    const url = String(input)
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
    if (url.endsWith('/review') && init?.method === 'POST') {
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
    const wrapper = mount(VocabularyView)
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
    const wrapper = mount(VocabularyView)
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
    const wrapper = mount(VocabularyView)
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
    const wrapper = mount(VocabularyView)
    await flushPromises()

    expect(wrapper.get('[data-testid="vocab-error"]').text()).toContain('服务暂时不可用')
    expect(wrapper.findAll('[data-testid="vocab-retry"]')).toHaveLength(1)
  })
})
