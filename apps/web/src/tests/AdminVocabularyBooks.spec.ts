import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import AdminVocabularyBookFormDialog from '../components/AdminVocabularyBookFormDialog.vue'
import type { AdminVocabularyBook } from '../api/types'
import AdminVocabularyFormDialog from '../components/AdminVocabularyFormDialog.vue'
import AdminVocabularyListView from '../views/admin/AdminVocabularyListView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

interface BookScenario {
  created: Record<string, unknown>[]
  updated: { bookId: string; body: Record<string, unknown> }[]
  deleted: string[]
  wordRequests: string[]
}

const BOOKS: AdminVocabularyBook[] = [
  {
    bookId: 'book-ielts',
    slug: 'ielts-ecdict-a1b2',
    name: '雅思核心词库 · 学术版',
    description: '按雅思真题高频词整理',
    examType: 'IELTS',
    level: 'IELTS',
    wordCount: 5040,
    source: 'ECDICT 开源词典（MIT）',
    sortOrder: 100,
    builtIn: true,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  },
  {
    bookId: 'book-band',
    slug: 'ielts-band-foundation-c3d4',
    name: '雅思核心词 · 基础段（A1–A2）',
    description: null,
    examType: 'IELTS',
    level: 'A1-A2',
    wordCount: 2120,
    source: null,
    sortOrder: 110,
    builtIn: false,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  },
]

const WORDS = [
  {
    wordId: 'word-1',
    word: 'benefit',
    phonetic: '/ˈbenɪfɪt/',
    partOfSpeech: 'n.',
    meaningCn: '益处',
    meaningEn: null,
    exampleSentence: null,
    exampleTranslation: null,
    tags: null,
    tagNames: ['教育'],
    books: [{ bookId: 'book-ielts', name: '雅思核心词库 · 学术版' }],
    level: 'B1',
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  },
  {
    wordId: 'word-2',
    word: 'climate',
    phonetic: null,
    partOfSpeech: null,
    meaningCn: '气候',
    meaningEn: null,
    exampleSentence: null,
    exampleTranslation: null,
    tags: null,
    tagNames: [],
    books: [
      { bookId: 'book-ielts', name: '雅思核心词库 · 学术版' },
      { bookId: 'book-band', name: '雅思核心词 · 基础段（A1–A2）' },
    ],
    level: 'A2',
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  },
]

function emptyPage() {
  return { page: 0, size: 20, totalElements: 0, totalPages: 0 }
}

function setupFetch(): BookScenario {
  const scenario: BookScenario = { created: [], updated: [], deleted: [], wordRequests: [] }
  stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
    if (url.includes('/api/v1/admin/vocabulary/books/') && method === 'PATCH') {
      const bookId = url.split('/').pop() ?? ''
      scenario.updated.push({ bookId, body })
      return mockResponse({
        body: successEnvelope({
          ...BOOKS[0],
          bookId,
          name: String(body.name ?? BOOKS[0].name),
          description: body.description === undefined ? BOOKS[0].description : body.description,
          level: body.level === undefined ? BOOKS[0].level : body.level,
          source: body.source === undefined ? BOOKS[0].source : body.source,
        }),
      })
    }
    if (url.includes('/api/v1/admin/vocabulary/books/') && method === 'DELETE') {
      const bookId = url.split('/').pop() ?? ''
      scenario.deleted.push(bookId)
      return mockResponse({ body: successEnvelope({ wordId: bookId }) })
    }
    if (url.endsWith('/api/v1/admin/vocabulary/books') && method === 'POST') {
      scenario.created.push(body)
      return mockResponse({
        status: 201,
        body: successEnvelope({
          ...BOOKS[1],
          bookId: 'book-new',
          name: String(body.name ?? ''),
          description: (body.description as string | null) ?? null,
          level: (body.level as string | null) ?? null,
          source: (body.source as string | null) ?? null,
          wordCount: 0,
          builtIn: false,
        }),
      })
    }
    if (url.includes('/api/v1/admin/vocabulary/books')) {
      return mockResponse({ body: successEnvelope({ items: BOOKS }) })
    }
    if (url.includes('/api/v1/admin/vocabulary/tags')) {
      return mockResponse({ body: successEnvelope({ items: [] }) })
    }
    if (url.includes('/api/v1/admin/vocabulary') && method === 'GET') {
      scenario.wordRequests.push(url)
      return mockResponse({ body: successEnvelope({ items: WORDS, page: emptyPage() }) })
    }
    return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
  })
  return scenario
}

enableAutoUnmount(afterEach)

describe('词书表单 AdminVocabularyBookFormDialog', () => {
  it('新建词书：名称必填，填好后提交全部字段', async () => {
    const wrapper = mount(AdminVocabularyBookFormDialog, { props: { open: true, mode: 'create' } })
    await flushPromises()

    await wrapper.get('[data-testid="book-form-submit"]').trigger('click')
    expect(wrapper.get('[data-testid="book-name-error"]').text()).toContain('请填写词书名')
    expect(wrapper.emitted('submit')).toBeUndefined()

    await wrapper.get('[data-testid="book-name-input"]').setValue('雅思听力场景词')
    await wrapper.get('[data-testid="book-level-input"]').setValue('A2-B2')
    await wrapper.get('[data-testid="book-source-input"]').setValue('Ashore 自建')
    await wrapper.get('[data-testid="book-description-input"]').setValue('听力 Part 1 高频场景词')
    await wrapper.get('[data-testid="book-form-submit"]').trigger('click')

    expect(wrapper.emitted('submit')?.[0]?.[0]).toEqual({
      name: '雅思听力场景词',
      examType: 'IELTS',
      level: 'A2-B2',
      source: 'Ashore 自建',
      description: '听力 Part 1 高频场景词',
    })
  })

  it('新建词书：可以改适用考试，选项与后端枚举一致', async () => {
    const wrapper = mount(AdminVocabularyBookFormDialog, { props: { open: true, mode: 'create' } })
    await flushPromises()

    await wrapper.get('[data-testid="book-name-input"]').setValue('GRE 写作高频词')
    await wrapper.get('[data-testid="book-exam-type-select"]').setValue('GRE')
    await wrapper.get('[data-testid="book-form-submit"]').trigger('click')

    expect(wrapper.emitted('submit')?.[0]?.[0]).toMatchObject({
      name: 'GRE 写作高频词',
      examType: 'GRE',
    })
  })

  it('编辑词书：回填原有内容，清空简介也会随提交带出去', async () => {
    const wrapper = mount(AdminVocabularyBookFormDialog, {
      props: { open: true, mode: 'edit', initial: BOOKS[0] },
    })
    await flushPromises()

    expect((wrapper.get('[data-testid="book-name-input"]').element as HTMLInputElement).value).toBe(
      '雅思核心词库 · 学术版',
    )
    await wrapper.get('[data-testid="book-name-input"]').setValue('雅思核心词库 · 学术版（新版）')
    await wrapper.get('[data-testid="book-description-input"]').setValue('')
    await wrapper.get('[data-testid="book-form-submit"]').trigger('click')

    expect(wrapper.emitted('submit')?.[0]?.[0]).toEqual({
      name: '雅思核心词库 · 学术版（新版）',
      examType: 'IELTS',
      level: 'IELTS',
      source: 'ECDICT 开源词典（MIT）',
      description: '',
    })
  })
})

describe('单词表单的词书块 AdminVocabularyFormDialog', () => {
  it('点已有词书即可加入，提交时带 bookIds', async () => {
    const wrapper = mount(AdminVocabularyFormDialog, {
      props: {
        open: true,
        mode: 'create',
        availableBooks: [
          { bookId: 'book-ielts', name: '雅思核心词库 · 学术版' },
          { bookId: 'book-band', name: '雅思核心词 · 基础段（A1–A2）' },
        ],
      },
    })
    await flushPromises()

    await wrapper.get('[data-testid="vocab-word-input"]').setValue('benefit')
    await wrapper.get('[data-testid="vocab-meaning-cn-input"]').setValue('益处')
    await wrapper.get('[data-testid="vocab-available-book-book-band"]').trigger('click')
    await wrapper.get('[data-testid="vocab-form-submit"]').trigger('click')

    const submitted = wrapper.emitted('submit')?.[0]?.[0] as { bookIds: string[] } | undefined
    expect(submitted?.bookIds).toEqual(['book-band'])
  })

  it('编辑时可以移出已有词书', async () => {
    const wrapper = mount(AdminVocabularyFormDialog, {
      props: {
        open: true,
        mode: 'edit',
        initial: {
          word: 'climate',
          meaningCn: '气候',
          tagNames: [],
          books: [{ bookId: 'book-ielts', name: '雅思核心词库 · 学术版' }],
        } as never,
        availableBooks: [{ bookId: 'book-ielts', name: '雅思核心词库 · 学术版' }],
      },
    })
    await flushPromises()

    await wrapper.get('[data-testid="vocab-selected-book-book-ielts"]').trigger('click')
    await wrapper.get('[data-testid="vocab-form-submit"]').trigger('click')

    const submitted = wrapper.emitted('submit')?.[0]?.[0] as { bookIds: string[] } | undefined
    expect(submitted?.bookIds).toEqual([])
  })
})

describe('管理端词库页的词书管理 AdminVocabularyListView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('词书卡片显示词数、难度、简介，单词行显示所属词书', async () => {
    setupFetch()
    const wrapper = mount(AdminVocabularyListView)
    await flushPromises()

    const card = wrapper.get('[data-testid="book-card-book-ielts"]')
    expect(card.text()).toContain('雅思核心词库 · 学术版')
    expect(card.text()).toContain('5040 词')
    expect(card.text()).toContain('IELTS')
    expect(card.text()).toContain('按雅思真题高频词整理')
    expect(card.text()).toContain('来源：ECDICT 开源词典（MIT）')
    expect(card.text()).toContain('预置')

    const secondCard = wrapper.get('[data-testid="book-card-book-band"]')
    expect(secondCard.text()).toContain('A1-A2')
    expect(secondCard.text()).not.toContain('预置')

    const rows = wrapper.findAll('[data-testid="vocab-row"]')
    expect(rows[0]?.findAll('[data-testid="cell-book-chip"]')).toHaveLength(1)
    expect(rows[1]?.findAll('[data-testid="cell-book-chip"]')).toHaveLength(2)
    expect(rows[1]?.text()).toContain('雅思核心词 · 基础段（A1–A2）')
  })

  it('按词书筛选会把 bookId 传给列表接口', async () => {
    const scenario = setupFetch()
    const wrapper = mount(AdminVocabularyListView)
    await flushPromises()
    scenario.wordRequests.length = 0

    await wrapper.get('[data-testid="vocab-book-filter"]').setValue('book-band')
    await flushPromises()

    expect(scenario.wordRequests).toHaveLength(1)
    expect(scenario.wordRequests[0]).toContain('bookId=book-band')
  })

  it('可以新建词书', async () => {
    const scenario = setupFetch()
    const wrapper = mount(AdminVocabularyListView)
    await flushPromises()

    await wrapper.get('[data-testid="create-book-button"]').trigger('click')
    await wrapper.get('[data-testid="book-name-input"]').setValue('雅思写作高频词')
    await wrapper.get('[data-testid="book-level-input"]').setValue('B2')
    await wrapper.get('[data-testid="book-form-submit"]').trigger('click')
    await flushPromises()

    expect(scenario.created).toEqual([
      { name: '雅思写作高频词', description: null, examType: 'IELTS', level: 'B2', source: null },
    ])
    expect(wrapper.get('[data-testid="vocab-notice"]').text()).toContain('已新建词书')
  })

  it('可以编辑词书', async () => {
    const scenario = setupFetch()
    const wrapper = mount(AdminVocabularyListView)
    await flushPromises()

    await wrapper.findAll('[data-testid="edit-book-button"]')[0]!.trigger('click')
    await wrapper.get('[data-testid="book-name-input"]').setValue('雅思核心词库 · 学术版 2027')
    await wrapper.get('[data-testid="book-form-submit"]').trigger('click')
    await flushPromises()

    expect(scenario.updated).toHaveLength(1)
    expect(scenario.updated[0]?.bookId).toBe('book-ielts')
    expect(scenario.updated[0]?.body).toEqual({
      name: '雅思核心词库 · 学术版 2027',
      description: '按雅思真题高频词整理',
      examType: 'IELTS',
      level: 'IELTS',
      source: 'ECDICT 开源词典（MIT）',
    })
    expect(wrapper.get('[data-testid="vocab-notice"]').text()).toContain('已保存词书')
  })

  it('可以删除词书，并清掉指向它的筛选条件', async () => {
    const scenario = setupFetch()
    const wrapper = mount(AdminVocabularyListView)
    await flushPromises()

    await wrapper.get('[data-testid="vocab-book-filter"]').setValue('book-band')
    await flushPromises()
    scenario.wordRequests.length = 0

    await wrapper.findAll('[data-testid="delete-book-button"]')[1]!.trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()

    expect(scenario.deleted).toEqual(['book-band'])
    expect(wrapper.get('[data-testid="vocab-notice"]').text()).toContain('已删除词书')
    expect(scenario.wordRequests.length).toBeGreaterThan(0)
    expect(scenario.wordRequests.every((url) => !url.includes('bookId=book-band'))).toBe(true)
  })
})
