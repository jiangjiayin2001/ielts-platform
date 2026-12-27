import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { VocabularyLibraryItem } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import VocabularyLibraryView from '../views/VocabularyLibraryView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeItem(overrides: Partial<VocabularyLibraryItem> = {}): VocabularyLibraryItem {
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

const TAGS = [
  '教育',
  '环境',
  '健康',
  '科技',
  '社会',
  '工作',
  '旅游',
  '媒体',
  '文化',
  '政府',
  '经济',
  '生活',
]

interface LibraryScenario {
  requests: string[]
  favoriteBodies: Record<string, unknown>[]
}

function setupFetch(
  responder: (url: URL) => { items: VocabularyLibraryItem[]; totalPages?: number } | null,
) {
  const scenario: LibraryScenario = { requests: [], favoriteBodies: [] }
  stubFetch(async (input, init) => {
    const raw = String(input)
    const url = new URL(raw, 'http://localhost')
    if (url.pathname.includes('/api/v1/vocabulary/tags')) {
      return mockResponse({
        body: successEnvelope({
          items: TAGS.map((name, index) => ({
            tagId: `tag-${index}`,
            name,
            wordCount: 1,
          })),
        }),
      })
    }
    if (url.pathname.includes('/api/v1/vocabulary/books')) {
      return mockResponse({
        body: successEnvelope({
          items: [
            {
              bookId: 'book-ielts',
              name: '雅思核心词 · 精讲 60 词',
              description: null,
              level: 'B2',
              wordCount: 3,
              added: true,
              active: true,
              newPerDay: 15,
              targetRetention: 0.9,
            },
          ],
          activeBookId: 'book-ielts',
        }),
      })
    }
    if (url.pathname.includes('/api/v1/vocabulary/library')) {
      scenario.requests.push(raw)
      const result = responder(url)
      if (!result) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({
        body: successEnvelope({
          items: result.items,
          page: {
            page: Number(url.searchParams.get('page') ?? '0'),
            size: Number(url.searchParams.get('size') ?? '20'),
            totalElements: result.items.length,
            totalPages: result.totalPages ?? 1,
          },
        }),
      })
    }
    if (url.pathname.includes('/api/v1/vocabulary/folders') && init?.method !== 'POST') {
      return mockResponse({
        body: successEnvelope({
          items: [{ id: 'folder-writing', name: '写作高频', wordCount: 3 }],
          total: 1,
        }),
      })
    }
    if (url.pathname.includes('/api/v1/vocabulary/favorites/') && init?.method === 'PUT') {
      scenario.favoriteBodies.push(
        init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {},
      )
      return mockResponse({
        body: successEnvelope({
          wordId: 'word-1',
          folderId: 'folder-writing',
          folderName: '写作高频',
        }),
      })
    }
    if (url.pathname.includes('/api/v1/vocabulary/favorites') && init?.method === 'POST') {
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
      scenario.favoriteBodies.push(body)
      return mockResponse({
        body: successEnvelope({
          id: 'favorite-1',
          wordId: String(body.wordId ?? 'word-1'),
          note: null,
          createdAt: '2026-12-25T08:00:00Z',
        }),
      })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return scenario
}

enableAutoUnmount(afterEach)

const mountLibrary = () =>
  mount(VocabularyLibraryView, {
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  })

describe('词库浏览页 VocabularyLibraryView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('展示动态标签、词卡与掌握状态，点标签按 tag 重新请求', async () => {
    const scenario = setupFetch(() => ({
      items: [
        makeItem(),
        makeItem({
          wordId: 'word-2',
          word: 'climate',
          meaningCn: '气候',
          topic: 'ENVIRONMENT',
          topicLabel: '环境',
          state: 'LEARNING',
          stability: 4,
          mastered: false,
        }),
        makeItem({
          wordId: 'word-3',
          word: 'sustainable',
          meaningCn: '可持续的',
          topic: 'ENVIRONMENT',
          topicLabel: '环境',
          state: 'REVIEW',
          stability: 30,
          mastered: true,
        }),
      ],
    }))
    const wrapper = mountLibrary()
    await flushPromises()

    expect(wrapper.findAll('.library-chip')).toHaveLength(13)
    expect(wrapper.findAll('.library-card')).toHaveLength(3)
    expect(wrapper.get('[data-testid="library-card-word-1"]').text()).toContain('benefit')
    expect(wrapper.get('[data-testid="library-card-word-1"]').text()).toContain('健康')
    expect(wrapper.get('[data-testid="library-card-word-1"]').text()).toContain('未学')
    expect(wrapper.get('[data-testid="library-card-word-2"]').text()).toContain('学习中')
    expect(wrapper.get('[data-testid="library-card-word-3"]').text()).toContain('已掌握')

    await wrapper.get('[data-testid="library-tag-社会"]').trigger('click')
    await flushPromises()

    expect(decodeURIComponent(scenario.requests[scenario.requests.length - 1] ?? '')).toContain(
      'tag=社会',
    )
    expect(wrapper.get('[data-testid="library-tag-社会"]').attributes('aria-pressed')).toBe('true')
  })

  it('没有匹配单词时显示空态，点清除筛选重新请求全部', async () => {
    const scenario = setupFetch((url) => {
      if (url.searchParams.get('tag') === '媒体') return { items: [] }
      return { items: [makeItem()] }
    })
    const wrapper = mountLibrary()
    await flushPromises()

    await wrapper.get('[data-testid="library-tag-媒体"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="library-empty"]').text()).toContain('没有找到符合条件的单词')

    await wrapper.get('[data-testid="library-reset"]').trigger('click')
    await flushPromises()
    const lastRequest = scenario.requests[scenario.requests.length - 1] ?? ''
    expect(lastRequest).not.toContain('tag=')
    expect(wrapper.findAll('.library-card')).toHaveLength(1)
  })

  it('搜索框提交后携带 keyword 参数请求', async () => {
    const scenario = setupFetch(() => ({ items: [makeItem()] }))
    const wrapper = mountLibrary()
    await flushPromises()

    await wrapper.get('[data-testid="library-search-input"]').setValue('benefit')
    await wrapper.get('.library-search').trigger('submit')
    await flushPromises()

    const lastRequest = scenario.requests[scenario.requests.length - 1] ?? ''
    expect(lastRequest).toContain('keyword=benefit')
  })

  it('点击卡片打开详情抽屉，选分类后加入生词本', async () => {
    const scenario = setupFetch(() => ({ items: [makeItem()] }))
    const wrapper = mountLibrary()
    await flushPromises()

    await wrapper.get('[data-testid="library-card-word-1"]').trigger('click')
    const drawer = wrapper.get('[data-testid="library-drawer"]')
    expect(drawer.text()).toContain('益处；好处')
    expect(drawer.text()).toContain('bring benefits')
    expect(drawer.text()).toContain('Regular exercise has many benefits.')

    await wrapper.get('[data-testid="word-detail-favorite"]').trigger('click')
    await flushPromises()
    // 先亮出分类面板，还没落库
    expect(wrapper.findAll('[data-testid="favorite-folder-picker"]')).toHaveLength(1)
    expect(scenario.favoriteBodies).toEqual([])

    await wrapper.get('[data-testid="favorite-folder-folder-writing"]').trigger('click')
    await flushPromises()
    expect(scenario.favoriteBodies).toEqual([{ folderId: 'folder-writing' }])
    expect(wrapper.get('[data-testid="library-toast"]').text()).toContain('写作高频')

    await wrapper.get('[data-testid="word-detail-close"]').trigger('click')
    expect(wrapper.findAll('[data-testid="library-drawer"]')).toHaveLength(0)
  })

  it('有插图的词在卡片和详情抽屉里都显示配图，没图的词退回首字母', async () => {
    const scenario = setupFetch(() => ({
      items: [
        makeItem({
          wordId: 'word-1',
          word: 'airport',
          illustrationUrl: '/illustrations/airport.svg',
        }),
        makeItem({ wordId: 'word-2', word: 'benefit', illustrationUrl: null }),
      ],
    }))
    const wrapper = mountLibrary()
    await flushPromises()

    expect(wrapper.findAll('.library-card__image')).toHaveLength(1)
    expect(wrapper.get('.library-card__image').attributes('src')).toBe('/illustrations/airport.svg')
    expect(wrapper.findAll('.library-card__letter')).toHaveLength(1)
    expect(scenario.requests.length).toBeGreaterThan(0)

    await wrapper.get('[data-testid="library-card-word-1"]').trigger('click')
    const image = wrapper.get('[data-testid="word-detail-illustration"]')
    expect(image.attributes('src')).toBe('/illustrations/airport.svg')
  })

  it('加载失败时显示错误与重试按钮', async () => {
    setupFetch(() => null)
    const wrapper = mountLibrary()
    await flushPromises()

    expect(wrapper.get('[data-testid="library-error"]').text()).toContain('服务暂时不可用')
    expect(wrapper.findAll('[data-testid="library-retry"]')).toHaveLength(1)
  })
})
