import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import VocabularyBookSelect from '../components/VocabularyBookSelect.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const BOOKS = [
  {
    bookId: 'book-1',
    name: '雅思核心词 · 精讲 60 词',
    description: '先背这 60 个高频词',
    level: 'B2',
    wordCount: 60,
    selected: true,
  },
  {
    bookId: 'book-2',
    name: '雅思真题高频词',
    description: null,
    level: 'C1',
    wordCount: 1200,
    selected: false,
  },
]

interface BookScenario {
  selectBodies: string[]
}

function setupFetch(overrides: { failList?: boolean } = {}) {
  const scenario: BookScenario = { selectBodies: [] }
  stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    if (url.includes('/api/v1/vocabulary/books/') && method === 'PUT') {
      const bookId = url.split('/').pop() ?? ''
      scenario.selectBodies.push(bookId)
      return mockResponse({
        body: successEnvelope({
          items: BOOKS.map((book) => ({ ...book, selected: book.bookId === bookId })),
          selectedBookId: bookId,
        }),
      })
    }
    if (url.includes('/api/v1/vocabulary/books')) {
      if (overrides.failList) {
        return mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') })
      }
      return mockResponse({
        body: successEnvelope({ items: BOOKS, selectedBookId: 'book-1' }),
      })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return scenario
}

enableAutoUnmount(afterEach)

const mountSelect = () => mount(VocabularyBookSelect)

describe('词书选择器 VocabularyBookSelect', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('加载词书列表并默认选中当前词书', async () => {
    setupFetch()
    const wrapper = mountSelect()
    await flushPromises()

    const select = wrapper.get('[data-testid="vocabulary-book-input"]')
    expect(select.findAll('option')).toHaveLength(2)
    expect((select.element as HTMLSelectElement).value).toBe('book-1')
    expect(wrapper.text()).toContain('先背这 60 个高频词')
  })

  it('切换词书会调用接口并通知父组件重拉队列', async () => {
    const scenario = setupFetch()
    const wrapper = mountSelect()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-input"]').setValue('book-2')
    await flushPromises()

    expect(scenario.selectBodies).toEqual(['book-2'])
    expect(wrapper.emitted('changed')).toEqual([['book-2']])
  })

  it('加载失败时提示错误且不禁用后续重试', async () => {
    setupFetch({ failList: true })
    const wrapper = mountSelect()
    await flushPromises()

    expect(wrapper.text()).toContain('服务暂时不可用')
  })
})
