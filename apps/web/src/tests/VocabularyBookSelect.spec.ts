import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { VocabularyBook } from '../api/types'
import VocabularyBookSelect from '../components/VocabularyBookSelect.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function book(overrides: Partial<VocabularyBook> = {}): VocabularyBook {
  return {
    bookId: 'book-1',
    name: '雅思核心词 · 精讲 60 词',
    description: '先背这 60 个高频词',
    level: 'B2',
    wordCount: 60,
    added: false,
    active: false,
    newPerDay: null,
    targetRetention: null,
    ...overrides,
  }
}

interface Scenario {
  calls: { method: string; url: string }[]
}

function setupFetch(options: { failList?: boolean } = {}) {
  const scenario: Scenario = { calls: [] }
  const state = {
    items: [
      book({
        bookId: 'book-1',
        added: true,
        active: true,
        newPerDay: 20,
        targetRetention: 0.9,
      }),
      book({ bookId: 'book-2', name: '雅思真题高频词', wordCount: 1200, added: true }),
      book({ bookId: 'book-3', name: '雅思冲刺词', wordCount: 500 }),
    ],
    activeBookId: 'book-1',
  }

  stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    scenario.calls.push({ method, url })

    if (url.includes('/api/v1/vocabulary/books/') && method === 'POST') {
      const bookId = url.split('/').pop() ?? ''
      state.items = state.items.map((b) => ({
        ...b,
        added: b.bookId === bookId ? true : b.added,
        active: b.bookId === bookId,
        newPerDay: b.bookId === bookId ? 15 : b.newPerDay,
        targetRetention: b.bookId === bookId ? 0.9 : b.targetRetention,
      }))
      state.activeBookId = bookId
      return mockResponse({ body: successEnvelope(state) })
    }
    if (url.includes('/api/v1/vocabulary/books/') && method === 'PUT') {
      const bookId = url.split('/').pop() ?? ''
      state.items = state.items.map((b) => ({ ...b, active: b.bookId === bookId }))
      state.activeBookId = bookId
      return mockResponse({ body: successEnvelope(state) })
    }
    if (url.includes('/api/v1/vocabulary/books')) {
      if (options.failList) {
        return mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') })
      }
      return mockResponse({ body: successEnvelope(state) })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return scenario
}

enableAutoUnmount(afterEach)

const mountSelect = () => mount(VocabularyBookSelect, { global: { stubs: { teleport: true } } })

describe('词书管理 VocabularyBookSelect', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('加载词书并显示当前词书及其计划', async () => {
    setupFetch()
    const wrapper = mountSelect()
    await flushPromises()

    expect(wrapper.get('[data-testid="vocabulary-book-current"]').text()).toContain('精讲 60 词')
    expect(wrapper.get('[data-testid="vocabulary-book-current"]').text()).toContain('每天 20 词')
  })

  it('管理弹窗列出每本词书：已加的可设为当前/调整计划/移除，未加的可添加', async () => {
    setupFetch()
    const wrapper = mountSelect()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-manage"]').trigger('click')
    await flushPromises()

    const items = wrapper.findAll('[data-testid="vocabulary-book-item"]')
    expect(items).toHaveLength(3)
    // 已加且未激活的 book-2 有「设为当前」
    expect(items[1].find('[data-testid="vocabulary-book-activate"]').exists()).toBe(true)
    expect(items[1].find('[data-testid="vocabulary-book-edit"]').exists()).toBe(true)
    expect(items[1].find('[data-testid="vocabulary-book-remove"]').exists()).toBe(true)
    // 未加的 book-3 有「添加词书」
    expect(items[2].find('[data-testid="vocabulary-book-add"]').exists()).toBe(true)
  })

  it('添加词书会先填学习计划，保存后调用接口并通知父组件', async () => {
    const scenario = setupFetch()
    const wrapper = mountSelect()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-manage"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('[data-testid="vocabulary-book-add"]')[0].trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="vocabulary-plan-dialog"]').text()).toContain('添加词书')
    await wrapper.get('[data-testid="vocabulary-plan-new-per-day"]').setValue('20')
    await wrapper.get('[data-testid="vocabulary-plan-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.calls.some((c) => c.method === 'POST')).toBe(true)
    expect(wrapper.emitted('changed')).toEqual([['book-3']])
  })

  it('设为当前会调用接口并通知父组件', async () => {
    const scenario = setupFetch()
    const wrapper = mountSelect()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-manage"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('[data-testid="vocabulary-book-activate"]')[0].trigger('click')
    await flushPromises()

    expect(scenario.calls.some((c) => c.method === 'PUT' && c.url.includes('/books/book-2'))).toBe(
      true,
    )
    expect(wrapper.emitted('changed')).toEqual([['book-2']])
  })

  it('加载失败时提示错误', async () => {
    setupFetch({ failList: true })
    const wrapper = mountSelect()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-manage"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('服务暂时不可用')
  })
})
