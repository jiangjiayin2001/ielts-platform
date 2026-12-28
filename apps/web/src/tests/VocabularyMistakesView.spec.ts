import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type {
  VocabularyDiagnosisData,
  VocabularyMistakeItem,
  VocabularyMistakeListData,
} from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import VocabularyMistakesView from '../views/VocabularyMistakesView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeMistake(overrides: Partial<VocabularyMistakeItem> = {}): VocabularyMistakeItem {
  return {
    wordId: 'word-1',
    word: 'benefit',
    phonetic: '/ˈbenɪfɪt/',
    meaningZh: '益处；好处',
    meaningEn: 'an advantage or profit',
    collocation: 'bring benefits',
    exampleSentence: 'Regular exercise has many benefits.',
    exampleTranslation: '规律运动有很多益处。',
    cefr: 'B2',
    audioUkUrl: null,
    audioUsUrl: null,
    illustrationUrl: null,
    wrongCount: 2,
    correctStreak: 0,
    lastWrongAt: '2026-12-25T08:00:00Z',
    lastReviewedAt: '2026-12-25T08:00:00Z',
    mastered: false,
    favorited: false,
    tags: ['健康'],
    ...overrides,
  }
}

function makeDiagnosis(overrides: Partial<VocabularyDiagnosisData> = {}): VocabularyDiagnosisData {
  return {
    totalLearned: 20,
    activeMistakes: 1,
    clearedMistakes: 3,
    attempts: 10,
    correctAnswers: 6,
    accuracyPercent: 60,
    weakTags: [
      {
        tag: '科技',
        totalWords: 30,
        learned: 12,
        mastered: 2,
        wrongWords: 2,
        attempts: 5,
        wrongAnswers: 3,
        accuracyPercent: 40,
      },
    ],
    weakWords: [{ wordId: 'word-1', word: 'benefit', meaningZh: '益处；好处', wrongCount: 2 }],
    ...overrides,
  }
}

function makeList(overrides: Partial<VocabularyMistakeListData> = {}): VocabularyMistakeListData {
  return { items: [makeMistake()], total: 1, clearedCount: 3, ...overrides }
}

interface StubConfig {
  mistakes?: VocabularyMistakeListData
  diagnosis?: VocabularyDiagnosisData
  failOnce?: boolean
}

function stubMistakesApi(config: StubConfig = {}) {
  let mistakeCalls = 0
  const fetchMock = stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/vocabulary/notebook/mistakes/queue')) {
      return mockResponse({ status: 404, body: errorEnvelope(ERROR_CODES.NOT_FOUND) })
    }
    if (url.includes('/vocabulary/notebook/mistakes')) {
      mistakeCalls += 1
      if (config.failOnce && mistakeCalls === 1) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({ body: successEnvelope(config.mistakes ?? makeList()) })
    }
    if (url.includes('/vocabulary/notebook/diagnosis')) {
      return mockResponse({ body: successEnvelope(config.diagnosis ?? makeDiagnosis()) })
    }
    return mockResponse({ status: 404, body: errorEnvelope(ERROR_CODES.NOT_FOUND) })
  })
  return { fetchMock, mistakeCalls: () => mistakeCalls }
}

async function mountMistakes() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_VOCABULARY_MISTAKES, component: VocabularyMistakesView },
      { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div />' } },
      { path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK, component: { template: '<div />' } },
      { path: ROUTES.STUDENT_VOCABULARY_REPORT, component: { template: '<div />' } },
      { path: ROUTES.STUDENT_VOCABULARY_MISTAKES_PRACTICE, component: { template: '<div />' } },
    ],
  })
  await router.push(ROUTES.STUDENT_VOCABULARY_MISTAKES)
  await router.isReady()
  return mount(VocabularyMistakesView, { global: { plugins: [router] } })
}

enableAutoUnmount(afterEach)

describe('错词本 VocabularyMistakesView', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  afterEach(() => {
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('展示薄弱词诊断、错词列表和重练入口', async () => {
    stubMistakesApi()
    const wrapper = await mountMistakes()
    await flushPromises()

    expect(wrapper.get('[data-testid="mistakes-total"]').text()).toContain('1')
    const practiceLink = wrapper.get('[data-testid="mistakes-practice-link"]')
    expect(practiceLink.attributes('href')).toBe(ROUTES.STUDENT_VOCABULARY_MISTAKES_PRACTICE)
    expect(practiceLink.text()).toContain('重练错词（1）')

    expect(wrapper.get('[data-testid="diagnosis-active-mistakes"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="diagnosis-cleared-mistakes"]').text()).toBe('3')
    expect(wrapper.get('[data-testid="diagnosis-accuracy"]').text()).toBe('60%')
    expect(wrapper.get('[data-testid="diagnosis-weak-tag-0"]').text()).toContain('科技')
    expect(wrapper.get('[data-testid="diagnosis-weak-tag-0"]').text()).toContain('正确率 40%')
    expect(wrapper.get('[data-testid="diagnosis-weak-tag-0"]').text()).toContain('答错 3 次')

    const item = wrapper.get('[data-testid="mistakes-item-word-1"]')
    expect(item.text()).toContain('benefit')
    expect(item.text()).toContain('错过 2 次')
    expect(item.text()).toContain('再连续答对 2 次移出')
    expect(item.text()).toContain('Regular exercise has many benefits.')
    expect(item.text()).toContain('健康')
  })

  it('有配图的错词显示小图，无图（抽象词）不渲染图片节点', async () => {
    stubMistakesApi({
      mistakes: makeList({
        items: [
          makeMistake({ illustrationUrl: '/illustrations/1fa91.svg' }),
          makeMistake({ wordId: 'word-2', word: 'climate', illustrationUrl: null }),
        ],
        total: 2,
      }),
    })
    const wrapper = await mountMistakes()
    await flushPromises()

    const img = wrapper.get('[data-testid="mistakes-illustration-word-1"]')
    expect(img.attributes('src')).toBe('/illustrations/1fa91.svg')
    expect(wrapper.findAll('[data-testid="mistakes-illustration-word-2"]')).toHaveLength(0)
  })

  it('错词本为空时展示空状态与去背单词入口', async () => {
    stubMistakesApi({
      mistakes: makeList({ items: [], total: 0, clearedCount: 0 }),
      diagnosis: makeDiagnosis({
        activeMistakes: 0,
        clearedMistakes: 0,
        attempts: 0,
        correctAnswers: 0,
        accuracyPercent: null,
        weakTags: [],
        weakWords: [],
      }),
    })
    const wrapper = await mountMistakes()
    await flushPromises()

    expect(wrapper.find('[data-testid="mistakes-practice-link"]').exists()).toBe(false)
    expect(wrapper.findAll('[data-testid="mistakes-empty"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="diagnosis-accuracy"]').text()).toBe('—')
    expect(wrapper.get('[data-testid="diagnosis-weak-empty"]').text()).toContain(
      '还没有明显的薄弱话题',
    )
  })

  it('加载失败时显示中文错误并可以重试', async () => {
    const { mistakeCalls } = stubMistakesApi({ failOnce: true })
    const wrapper = await mountMistakes()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="mistakes-error"]')).toHaveLength(1)
    await wrapper.get('[data-testid="mistakes-retry"]').trigger('click')
    await flushPromises()

    expect(mistakeCalls()).toBe(2)
    expect(wrapper.findAll('[data-testid="mistakes-error"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="mistakes-list"]')).toHaveLength(1)
  })
})
