import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { VocabularyNotebookItem } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import VocabularyNotebookView from '../views/VocabularyNotebookView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeItem(overrides: Partial<VocabularyNotebookItem> = {}): VocabularyNotebookItem {
  return {
    wordId: 'word-1',
    word: 'benefit',
    phonetic: '/ˈbenɪfɪt/',
    meaningZh: '益处；好处',
    source: 'FAVORITE',
    stage: 2,
    lastReviewedAt: '2026-12-24T08:00:00Z',
    ...overrides,
  }
}

function makeNotebookItems(): VocabularyNotebookItem[] {
  return [
    makeItem(),
    makeItem({
      wordId: 'word-2',
      word: 'climate',
      phonetic: '/ˈklaɪmət/',
      meaningZh: '气候',
      source: 'FORGOT',
      stage: 0,
      lastReviewedAt: '2026-12-23T08:00:00Z',
    }),
  ]
}

function mountNotebook() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div>vocabulary</div>' } },
      {
        path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK,
        component: { template: '<div>notebook</div>' },
      },
    ],
  })
  return mount(VocabularyNotebookView, { global: { plugins: [router] } })
}

enableAutoUnmount(afterEach)

describe('生词本页 VocabularyNotebookView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('展示全部生词，按来源标签筛选并只对收藏项显示取消收藏', async () => {
    stubFetch(async () =>
      mockResponse({ body: successEnvelope({ items: makeNotebookItems(), total: 2 }) }),
    )
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.findAll('[data-testid^="notebook-item-"]')).toHaveLength(2)
    expect(wrapper.get('[data-testid="notebook-item-word-1"]').text()).toContain('来源：收藏')
    expect(wrapper.get('[data-testid="notebook-item-word-2"]').text()).toContain('来源：忘了')
    expect(wrapper.findAll('[data-testid="notebook-unfavorite-word-1"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-unfavorite-word-2"]')).toHaveLength(0)

    await wrapper.get('[data-testid="notebook-filter-FORGOT"]').trigger('click')
    expect(wrapper.findAll('[data-testid^="notebook-item-"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="notebook-item-word-2"]').text()).toContain('climate')
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(0)

    await wrapper.get('[data-testid="notebook-filter-FAVORITE"]').trigger('click')
    expect(wrapper.findAll('[data-testid^="notebook-item-"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-item-word-2"]')).toHaveLength(0)

    await wrapper.get('[data-testid="notebook-filter-ALL"]').trigger('click')
    expect(wrapper.findAll('[data-testid^="notebook-item-"]')).toHaveLength(2)
  })

  it('没有生词时显示空态文案和去背单词按钮', async () => {
    stubFetch(async () => mockResponse({ body: successEnvelope({ items: [], total: 0 }) }))
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.get('[data-testid="notebook-empty"]').text()).toContain(
      '还没有生词，去背单词时点星标或标记忘了就会出现在这里',
    )
    const link = wrapper.get('[data-testid="notebook-go-vocabulary"]')
    expect(link.text()).toBe('去背单词')
    expect(link.attributes('href')).toBe(ROUTES.STUDENT_VOCABULARY)
  })

  it('加载失败显示错误与重试按钮，重试成功后展示列表', async () => {
    let calls = 0
    stubFetch(async () => {
      calls += 1
      if (calls === 1) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({
        body: successEnvelope({ items: makeNotebookItems(), total: 2 }),
      })
    })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.get('[data-testid="notebook-error"]').text()).toContain('服务暂时不可用')
    await wrapper.get('[data-testid="notebook-retry"]').trigger('click')
    await flushPromises()

    expect(calls).toBe(2)
    expect(wrapper.findAll('[data-testid="notebook-error"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(1)
  })

  it('取消收藏调用删除接口并把该单词移出生词本', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'DELETE') {
        return mockResponse({ status: 204 })
      }
      return mockResponse({
        body: successEnvelope({ items: makeNotebookItems(), total: 2 }),
      })
    })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="notebook-unfavorite-word-1"]').trigger('click')
    await flushPromises()

    const deleteCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'DELETE')
    expect(deleteCall).toBeTruthy()
    expect(String(deleteCall?.[0])).toContain('/api/v1/vocabulary/favorites/word-1')
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-item-word-2"]')).toHaveLength(1)
  })

  it('浏览器不支持朗读时生词本也隐藏朗读按钮', async () => {
    vi.stubGlobal('speechSynthesis', undefined)
    vi.stubGlobal('SpeechSynthesisUtterance', undefined)
    stubFetch(async () =>
      mockResponse({ body: successEnvelope({ items: makeNotebookItems(), total: 2 }) }),
    )
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="notebook-speak-word-1"]')).toHaveLength(0)
  })
})
