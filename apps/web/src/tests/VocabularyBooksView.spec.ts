import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { VocabularyBookCatalogData, VocabularyCatalogItem } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import VocabularyBooksView from '../views/VocabularyBooksView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

/** 词书页只用 router.push 跳去学习页、useRoute 读 reason，这里接管掉真实路由。 */
const routerMock = vi.hoisted(() => ({
  push: vi.fn(),
  replace: vi.fn(),
  route: { query: {} as Record<string, string> },
}))
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRouter: () => ({ push: routerMock.push, replace: routerMock.replace }),
    useRoute: () => routerMock.route,
  }
})

const CORE_BOOK_ID = '5cb3ff6b-006d-11f2-98c8-0e39aace98a0'
const HIGH_FREQ_BOOK_ID = 'c1000000-0000-4000-8000-000000000001'
const EMPTY_BOOK_ID = 'd1000000-0000-4000-8000-000000000003'

function makeBook(overrides: Partial<VocabularyCatalogItem> = {}): VocabularyCatalogItem {
  return {
    bookId: CORE_BOOK_ID,
    name: '雅思核心词库 · 学术版',
    description: '覆盖学术场景的高频词，5040 个',
    level: 'B2',
    examType: 'IELTS',
    preset: true,
    totalWords: 5040,
    learned: 28,
    mastered: 4,
    due: 2,
    progress: 1,
    selected: false,
    active: false,
    newPerDay: null,
    reviewPerDay: null,
    targetRetention: null,
    listenEnabled: null,
    spellingEnabled: null,
    studyScope: null,
    ...overrides,
  }
}

function makeCatalog(
  overrides: Partial<VocabularyBookCatalogData> = {},
): VocabularyBookCatalogData {
  return {
    items: [
      makeBook(),
      makeBook({
        bookId: HIGH_FREQ_BOOK_ID,
        name: '雅思高频词 · 精讲 60 词',
        description: null,
        totalWords: 60,
        learned: 0,
        mastered: 0,
        due: 0,
        progress: 0,
      }),
    ],
    activeBookId: null,
    selectedBookIds: [],
    state: 'NO_BOOK',
    ...overrides,
  }
}

interface BooksScenario {
  catalog: VocabularyBookCatalogData
  selectBodies: Record<string, unknown>[]
  planBodies: { bookId: string; body: Record<string, unknown> }[]
  listUrls: string[]
}

function setupFetch(
  options: {
    catalog?: VocabularyBookCatalogData
    failList?: boolean
    failSelect?: boolean
    failPlan?: boolean
  } = {},
) {
  const scenario: BooksScenario = {
    catalog: options.catalog ?? makeCatalog(),
    selectBodies: [],
    planBodies: [],
    listUrls: [],
  }
  stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    if (url.includes('/books/') && url.includes('/settings') && method === 'PUT') {
      const bookId = url.split('/books/')[1]?.split('/')[0] ?? ''
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
      scenario.planBodies.push({ bookId, body })
      if (options.failPlan) {
        return mockResponse({
          status: 400,
          body: errorEnvelope(ERROR_CODES.VOCABULARY_PLAN_INVALID),
        })
      }
      // 计划保存成功后前端会重拉列表，这里同步把新计划写进返回的目录里。
      scenario.catalog = {
        ...scenario.catalog,
        items: scenario.catalog.items.map((book) =>
          book.bookId === bookId ? { ...book, ...(body as Partial<VocabularyCatalogItem>) } : book,
        ),
      }
      return mockResponse({ body: successEnvelope(scenario.catalog) })
    }
    if (url.endsWith('/api/v1/vocabulary/books') && method === 'PUT') {
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
      scenario.selectBodies.push(body)
      if (options.failSelect) {
        return mockResponse({
          status: 409,
          body: errorEnvelope(ERROR_CODES.VOCABULARY_BOOK_REQUIRED),
        })
      }
      const bookIds = (body.bookIds ?? []) as string[]
      const activeBookId = (body.activeBookId ?? bookIds[0] ?? null) as string | null
      scenario.catalog = {
        ...scenario.catalog,
        selectedBookIds: bookIds,
        activeBookId,
        state: bookIds.length > 0 ? 'READY' : 'NO_BOOK',
        items: scenario.catalog.items.map((book) => ({
          ...book,
          selected: bookIds.includes(book.bookId),
          active: book.bookId === activeBookId,
        })),
      }
      return mockResponse({ body: successEnvelope(scenario.catalog) })
    }
    if (url.includes('/api/v1/vocabulary/books') && method === 'GET') {
      scenario.listUrls.push(url)
      if (options.failList) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({ body: successEnvelope(scenario.catalog) })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return scenario
}

enableAutoUnmount(afterEach)

/** Teleport 打平到组件内部，抽屉和计划弹窗就能直接在 wrapper 里断言。 */
const mountPage = () =>
  mount(VocabularyBooksView, {
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, teleport: true } },
  })

describe('词书选择页 VocabularyBooksView', () => {
  beforeEach(() => {
    routerMock.push.mockClear()
    routerMock.replace.mockClear()
    routerMock.route.query = {}
  })

  afterEach(() => {
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('词书卡片把名称、考试、难度、词量、已学/已掌握/待复习/进度都摆出来', async () => {
    setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    const cards = wrapper.findAll('[data-testid="vocabulary-book-item"]')
    expect(cards).toHaveLength(2)
    expect(cards[0].text()).toContain('雅思核心词库 · 学术版')
    expect(cards[0].text()).toContain('IELTS')
    expect(cards[0].text()).toContain('B2')
    expect(cards[0].text()).toContain('5040')
    const stats = cards[0].get('[data-testid="vocabulary-book-stats"]').text()
    expect(stats).toContain('28')
    expect(stats).toContain('4')
    expect(stats).toContain('2')
    expect(cards[0].text()).toContain('预设')
  })

  it('没有选词书时不能开始学习，按钮是禁用的，并提示先选书', async () => {
    setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    const start = wrapper.get('[data-testid="vocabulary-books-start"]')
    expect(start.text()).toBe('先选一本词书')
    expect(start.attributes('disabled')).toBeDefined()
    await start.trigger('click')
    expect(routerMock.push).not.toHaveBeenCalled()
  })

  it('选择词书：勾选即提交整份集合，并可以进入学习页', async () => {
    const scenario = setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('[data-testid="vocabulary-book-toggle"]')[0].setValue(true)
    await flushPromises()

    expect(scenario.selectBodies[0]).toEqual({
      bookIds: [CORE_BOOK_ID],
      activeBookId: CORE_BOOK_ID,
    })
    expect(wrapper.get('[data-testid="vocabulary-books-selected"]').text()).toContain('已选 1 本')
    expect(wrapper.get('[data-testid="vocabulary-books-start"]').text()).toBe('开始学习')

    await wrapper.get('[data-testid="vocabulary-books-start"]').trigger('click')
    expect(routerMock.push).toHaveBeenCalledWith(ROUTES.STUDENT_VOCABULARY)
  })

  it('多选词书：提交的集合里两本都在，生效书保持第一本', async () => {
    const scenario = setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    const toggles = wrapper.findAll('[data-testid="vocabulary-book-toggle"]')
    await toggles[0].setValue(true)
    await flushPromises()
    await wrapper.findAll('[data-testid="vocabulary-book-toggle"]')[1].setValue(true)
    await flushPromises()

    expect(scenario.selectBodies[1]).toEqual({
      bookIds: [CORE_BOOK_ID, HIGH_FREQ_BOOK_ID],
      activeBookId: CORE_BOOK_ID,
    })
    expect(wrapper.get('[data-testid="vocabulary-books-selected"]').text()).toContain('已选 2 本')
  })

  it('取消选择：生效书自动交给剩下的那本，全取消后回到未选状态', async () => {
    const scenario = setupFetch({
      catalog: makeCatalog({
        selectedBookIds: [CORE_BOOK_ID, HIGH_FREQ_BOOK_ID],
        activeBookId: CORE_BOOK_ID,
        state: 'READY',
        items: [
          makeBook({ selected: true, active: true, newPerDay: 20 }),
          makeBook({ bookId: HIGH_FREQ_BOOK_ID, name: '雅思高频词 · 精讲 60 词', selected: true }),
        ],
      }),
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('[data-testid="vocabulary-book-toggle"]')[0].setValue(false)
    await flushPromises()
    expect(scenario.selectBodies[0]).toEqual({
      bookIds: [HIGH_FREQ_BOOK_ID],
      activeBookId: HIGH_FREQ_BOOK_ID,
    })

    // 再取消剩下这本（列表第一张已变回未选，所以取第二张）。
    await wrapper.findAll('[data-testid="vocabulary-book-toggle"]')[1].setValue(false)
    await flushPromises()
    expect(scenario.selectBodies[1]).toEqual({ bookIds: [], activeBookId: null })
    expect(wrapper.get('[data-testid="vocabulary-books-start"]').text()).toBe('先选一本词书')
  })

  it('从学习页被踢过来时给出「先挑一本」的原因横幅', async () => {
    routerMock.route.query = { reason: 'no-book' }
    setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-testid="vocabulary-books-no-book"]').text()).toContain('先挑一本')
  })

  it('搜索与考试类型筛选会带参数重拉列表', async () => {
    const scenario = setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-books-search"]').setValue('核心')
    await wrapper.get('.books-search').trigger('submit')
    await flushPromises()
    expect(scenario.listUrls.at(-1)).toContain('keyword=')

    await wrapper.get('[data-testid="vocabulary-books-exam"]').setValue('IELTS')
    await flushPromises()
    expect(scenario.listUrls.at(-1)).toContain('examType=IELTS')
  })

  it('查看详情抽屉里给出词书简介与统计', async () => {
    setupFetch()
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('[data-testid="vocabulary-book-detail"]')[0].trigger('click')
    const panel = wrapper.get('[data-testid="vocabulary-book-detail-panel"]')
    expect(panel.text()).toContain('雅思核心词库 · 学术版')
    expect(panel.text()).toContain('5040')
  })

  it('学习计划：改每日新词与复习数量后提交到该词书的设置接口', async () => {
    const scenario = setupFetch({
      catalog: makeCatalog({
        selectedBookIds: [CORE_BOOK_ID],
        activeBookId: CORE_BOOK_ID,
        state: 'READY',
        items: [
          makeBook({
            selected: true,
            active: true,
            newPerDay: 15,
            reviewPerDay: 200,
            targetRetention: 0.9,
            listenEnabled: true,
            spellingEnabled: true,
            studyScope: 'ALL',
          }),
        ],
      }),
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-edit"]').trigger('click')
    await wrapper.get('[data-testid="vocabulary-plan-new-per-day"]').setValue('30')
    await wrapper.get('[data-testid="vocabulary-plan-review-per-day"]').setValue(150)
    await wrapper.get('[data-testid="vocabulary-plan-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.planBodies).toHaveLength(1)
    expect(scenario.planBodies[0].bookId).toBe(CORE_BOOK_ID)
    expect(scenario.planBodies[0].body).toMatchObject({ newPerDay: 30, reviewPerDay: 150 })
    expect(wrapper.findAll('[data-testid="vocabulary-plan-dialog"]')).toHaveLength(0)
  })

  it('学习计划填了超范围的新词数量时不提交，直接给中文提示', async () => {
    const scenario = setupFetch({
      catalog: makeCatalog({
        selectedBookIds: [CORE_BOOK_ID],
        activeBookId: CORE_BOOK_ID,
        state: 'READY',
        items: [makeBook({ selected: true, active: true, newPerDay: 15, reviewPerDay: 200 })],
      }),
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.get('[data-testid="vocabulary-book-edit"]').trigger('click')
    await wrapper.get('[data-testid="vocabulary-plan-new-per-day"]').setValue('custom')
    await wrapper.get('[data-testid="vocabulary-plan-custom-input"]').setValue(500)
    await wrapper.get('[data-testid="vocabulary-plan-form"]').trigger('submit')
    await flushPromises()

    expect(scenario.planBodies).toHaveLength(0)
    expect(wrapper.get('[data-testid="vocabulary-plan-dialog"]').text()).toContain(
      '每日新词请填 5–200 之间的整数',
    )
  })

  it('选择失败时显示中文错误并回到服务端真实状态', async () => {
    const scenario = setupFetch({ failSelect: true })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('[data-testid="vocabulary-book-toggle"]')[0].setValue(true)
    await flushPromises()

    expect(wrapper.get('[data-testid="vocabulary-books-error"]').text()).toBe(
      '请先选择至少一本词书，再开始背单词。',
    )
    // 失败后按服务端重拉，本地勾选不再保留。
    expect(scenario.listUrls.length).toBe(2)
    expect(wrapper.get('[data-testid="vocabulary-books-selected"]').text()).toContain('已选 0 本')
  })

  it('加载失败时给出错误态与重试', async () => {
    setupFetch({ failList: true })
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-testid="vocabulary-books-load-error"]').text()).toContain(
      '服务暂时不可用',
    )
  })

  it('筛选无结果时提示换关键词并给清空入口', async () => {
    setupFetch({ catalog: makeCatalog({ items: [] }) })
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-testid="vocabulary-books-empty"]').text()).toContain('没有匹配的词书')
  })

  it('空词书也允许选择，但学习页会拦下来（这里只校验可选中）', async () => {
    const scenario = setupFetch({
      catalog: makeCatalog({
        items: [
          makeBook({
            bookId: EMPTY_BOOK_ID,
            name: '雅思冲刺段 · 583 词',
            totalWords: 0,
            learned: 0,
            mastered: 0,
            due: 0,
            progress: 0,
          }),
        ],
      }),
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('[data-testid="vocabulary-book-toggle"]')[0].setValue(true)
    await flushPromises()
    expect(scenario.selectBodies[0]).toEqual({
      bookIds: [EMPTY_BOOK_ID],
      activeBookId: EMPTY_BOOK_ID,
    })
  })
})
