import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type {
  AdminPaperDetail,
  AdminPaperPart,
  AdminPaperQuestion,
  AdminPaperSummary,
  AdminPracticeQuestion,
  AdminPracticeQuestionSetDetail,
  AdminQuestionBody,
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
  PageMeta,
} from '../api/types'
import { ROUTES } from '../constants/routes'
import AdminContentView from '../views/admin/AdminContentView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

enableAutoUnmount(afterEach)

const PAPER_ID = 'paper-1'
const PART_ID = 'part-1'
const SET_ID = 'set-1'

function makePage(total: number): PageMeta {
  return { page: 1, size: 50, totalElements: total, totalPages: Math.max(1, Math.ceil(total / 50)) }
}

function makePaperSummary(overrides: Partial<AdminPaperSummary> = {}): AdminPaperSummary {
  return {
    id: PAPER_ID,
    title: '剑桥雅思 19 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    description: null,
    sourceLabel: '自编模拟卷 1',
    createdAt: '2026-12-24T08:00:00Z',
    skills: [{ skill: 'LISTENING', questionCount: 2, partCount: 1, durationSeconds: 1200 }],
    questionCount: 2,
    ...overrides,
  }
}

function makePaperQuestion(overrides: Partial<AdminPaperQuestion> = {}): AdminPaperQuestion {
  return {
    id: 'q-1',
    number: 1,
    seq: 1,
    type: 'SINGLE_CHOICE',
    content: JSON.stringify({
      prompt: 'What is the course name?',
      options: ['Accounting', 'Biology'],
    }),
    answer: JSON.stringify({ value: 'A' }),
    explanation: JSON.stringify({ text: '原文提到 accounting' }),
    ...overrides,
  }
}

function makeListeningPart(overrides: Partial<AdminPaperPart> = {}): AdminPaperPart {
  return {
    id: PART_ID,
    skill: 'LISTENING',
    partOrder: 1,
    partLabel: 'Part 1',
    title: 'Booking a course',
    level: 'B1',
    instructions: 'Questions 1–2. Choose the correct letter.',
    passageText: null,
    audioUrl: '/assets/uploads/audio/c20t1p1.mp3',
    durationSeconds: 1200,
    questionCount: 2,
    typeDistribution: [{ type: 'SINGLE_CHOICE', count: 1 }],
    questions: [
      makePaperQuestion(),
      makePaperQuestion({
        id: 'q-2',
        number: 2,
        seq: 2,
        type: 'COMPLETION',
        content: JSON.stringify({ prompt: 'The {{1}} is 10 weeks.', blankCount: 1 }),
        answer: JSON.stringify({ values: ['course'] }),
        explanation: null,
      }),
    ],
    ...overrides,
  }
}

function makePaperDetail(overrides: Partial<AdminPaperDetail> = {}): AdminPaperDetail {
  return {
    id: PAPER_ID,
    title: '剑桥雅思 19 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    description: null,
    sourceLabel: '自编模拟卷 1',
    createdAt: '2026-12-24T08:00:00Z',
    questionCount: 2,
    skills: [{ skill: 'LISTENING', questionCount: 2, partCount: 1, durationSeconds: 1200 }],
    parts: [makeListeningPart()],
    ...overrides,
  }
}

function makeBankSetItem(overrides: Partial<AdminQuestionSetItem> = {}): AdminQuestionSetItem {
  return {
    id: SET_ID,
    title: '听力题库题组',
    skill: 'LISTENING',
    partLabel: null,
    paperTitle: null,
    sourceLabel: null,
    scene: null,
    difficulty: null,
    published: true,
    sortOrder: 0,
    questionCount: 2,
    updatedAt: '2026-12-24T08:00:00Z',
    instructions: '听录音完成题目',
    hasAudio: false,
    ...overrides,
  }
}

function makeBankLibraryDetail(
  overrides: Partial<AdminQuestionSetLibraryDetail> = {},
): AdminQuestionSetLibraryDetail {
  return {
    id: SET_ID,
    title: '听力题库题组',
    skill: 'LISTENING',
    level: 'B1',
    partLabel: null,
    instructions: '听录音完成题目',
    passageText: null,
    audioUrl: null,
    scene: null,
    difficulty: null,
    published: true,
    sortOrder: 0,
    sourceLabel: null,
    paperTitle: null,
    questionCount: 2,
    updatedAt: '2026-12-24T08:00:00Z',
    questions: [],
    ...overrides,
  }
}

function makeBankQuestions(): AdminPracticeQuestion[] {
  return [
    {
      id: 'bank-q-1',
      seq: 1,
      type: 'SINGLE_CHOICE',
      content: JSON.stringify({ prompt: '题库单选题干', options: ['选项一', '选项二'] }),
      answer: JSON.stringify({ value: 'A' }),
      explanation: null,
    },
    {
      id: 'bank-q-2',
      seq: 2,
      type: 'SHORT_ANSWER',
      content: JSON.stringify({ prompt: '题库简答题干' }),
      answer: JSON.stringify({ value: 'sample' }),
      explanation: null,
    },
  ]
}

function makePracticeSetDetail(
  bankDetail: AdminQuestionSetLibraryDetail,
  questions: AdminPracticeQuestion[],
): AdminPracticeQuestionSetDetail {
  return {
    id: bankDetail.id,
    title: bankDetail.title,
    skill: bankDetail.skill,
    level: bankDetail.level,
    audioUrl: bankDetail.audioUrl,
    questionCount: questions.length,
    licenseStatus: 'UNRATED',
    createdAt: '2026-12-24T08:00:00Z',
    questions,
  }
}

interface ApiOverrides {
  papers?: AdminPaperSummary[]
  paperDetail?: AdminPaperDetail
  bankSets?: AdminQuestionSetItem[]
  bankDetail?: AdminQuestionSetLibraryDetail
  bankQuestions?: AdminPracticeQuestion[]
  onRequest?: (url: string, method: string, init?: RequestInit) => Response | null
}

function mockApi(overrides: ApiOverrides = {}) {
  const papers = overrides.papers ?? [makePaperSummary()]
  const paperDetail = overrides.paperDetail ?? makePaperDetail()
  const bankSets = overrides.bankSets ?? [makeBankSetItem()]
  const bankDetail = overrides.bankDetail ?? makeBankLibraryDetail()
  const bankQuestions = overrides.bankQuestions ?? makeBankQuestions()
  return stubFetch(async (input, init) => {
    const url = String(input)
    const method = (init?.method ?? 'GET').toUpperCase()
    const custom = overrides.onRequest?.(url, method, init)
    if (custom) return custom
    const path = url.split('?')[0]
    if (method === 'GET' && path.endsWith('/api/v1/admin/papers')) {
      return mockResponse({
        body: successEnvelope({ items: papers, page: makePage(papers.length) }),
      })
    }
    if (method === 'GET' && path.endsWith(`/api/v1/admin/papers/${paperDetail.id}`)) {
      return mockResponse({ body: successEnvelope({ paper: paperDetail }) })
    }
    if (
      method === 'POST' &&
      path.endsWith(`/api/v1/admin/papers/${paperDetail.id}/parts/${PART_ID}/questions/q-1/extract`)
    ) {
      return mockResponse({
        body: successEnvelope({
          questionSetId: 'set-extracted',
          title: 'What is the course name?',
        }),
      })
    }
    if (method === 'GET' && path.endsWith('/api/v1/admin/question-sets')) {
      return mockResponse({
        body: successEnvelope({
          items: bankSets,
          page: 1,
          pageSize: 50,
          total: bankSets.length,
        }),
      })
    }
    if (method === 'GET' && path.endsWith(`/api/v1/admin/question-sets/${bankDetail.id}`)) {
      return mockResponse({ body: successEnvelope(bankDetail) })
    }
    if (
      method === 'GET' &&
      path.endsWith(`/api/v1/admin/practice/question-sets/${bankDetail.id}`)
    ) {
      return mockResponse({
        body: successEnvelope({
          questionSet: makePracticeSetDetail(bankDetail, bankQuestions),
        }),
      })
    }
    return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
  })
}

async function mountContent(path = `${ROUTES.ADMIN_CONTENT}?tab=papers`) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: ROUTES.ADMIN_CONTENT, name: 'admin-content', component: AdminContentView }],
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(AdminContentView, { global: { plugins: [router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('管理端「题库与试卷」页 AdminContentView', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('试卷列表第一页按契约发送 0 基页索引，避免第一页空白', async () => {
    const fetchMock = mockApi()
    await mountContent()

    const listCall = fetchMock.mock.calls.find((call) =>
      String(call[0]).includes('/api/v1/admin/papers?'),
    )
    expect(listCall).toBeDefined()
    const url = new URL(String(listCall?.[0]), 'http://127.0.0.1:5173')
    expect(url.searchParams.get('page')).toBe('0')
  })

  it('左栏显示试卷摘要，点击试卷后右栏渲染 Part 卡片与题目行', async () => {
    mockApi()
    const { wrapper } = await mountContent()

    const item = wrapper.get('[data-testid="paper-list-item"]')
    expect(item.text()).toContain('剑桥雅思 19 Test 1')
    expect(item.text()).toContain('听力 · 1 个 Part · 2 题')
    expect(wrapper.get('[data-testid="detail-empty"]').text()).toBe('从左侧选一个试卷开始')

    await item.trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="paper-detail"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="part-card-header"]').text()).toBe('Part 1 · 听力 · 2 题')
    expect(wrapper.get('[data-testid="part-card-title"]').text()).toBe('Booking a course')
    expect(wrapper.find('[data-testid="part-audio-player"]').exists()).toBe(true)

    const rows = wrapper.findAll('[data-testid="content-question-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0].get('[data-testid="question-row-number"]').text()).toBe('1')
    expect(rows[0].get('[data-testid="question-row-type"]').text()).toBe('单选')
    expect(rows[0].get('[data-testid="question-row-prompt"]').text()).toBe(
      'What is the course name?',
    )
    expect(rows[1].get('[data-testid="question-row-type"]').text()).toBe('填空')
  })

  it('空态：列表显示「还没有试卷，点右上角新建」，右栏显示「从左侧选一个试卷开始」', async () => {
    mockApi({ papers: [] })
    const { wrapper } = await mountContent()

    expect(wrapper.get('[data-testid="list-empty"]').text()).toContain('还没有试卷，点右上角新建')
    expect(wrapper.find('[data-testid="list-empty-create"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="detail-empty"]').text()).toBe('从左侧选一个试卷开始')
  })

  it('题库页签列表项显示「技能 · N 题」，右栏题目行没有「存入题库」', async () => {
    mockApi()
    const { wrapper } = await mountContent(`${ROUTES.ADMIN_CONTENT}?tab=bank`)

    const item = wrapper.get('[data-testid="bank-list-item"]')
    expect(item.text()).toContain('听力题库题组')
    expect(item.text()).toContain('听力 · 2 题')
    expect(wrapper.get('[data-testid="detail-empty"]').text()).toBe('从左侧选一个题组开始')

    await item.trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="bank-detail-title"]').text()).toBe('听力题库题组')
    expect(wrapper.get('[data-testid="bank-detail-meta"]').text()).toContain('听力 · 2 题')
    expect(wrapper.findAll('[data-testid="content-question-row"]')).toHaveLength(2)
    expect(wrapper.findAll('[data-testid="question-row-extract"]')).toHaveLength(0)
    expect(wrapper.find('[data-testid="bank-edit-meta-button"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="bank-delete-set-button"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="bank-add-question-button"]').exists()).toBe(true)
  })

  it('题库按试卷分组：同一份试卷的 Part 1→4 排在一起，独立题组排最后', async () => {
    mockApi({
      bankSets: [
        makeBankSetItem({
          id: 'set-p2',
          title: 'A talk about a city farm',
          partLabel: 'Part 2',
          paperTitle: '剑桥雅思 19 Test 1',
          sortOrder: 2,
        }),
        makeBankSetItem({
          id: 'set-p1',
          title: 'Booking a course',
          partLabel: 'Part 1',
          paperTitle: '剑桥雅思 19 Test 1',
          sortOrder: 1,
        }),
        makeBankSetItem({ id: 'set-solo', title: '阅读独立题组', skill: 'READING' }),
      ],
    })
    const { wrapper } = await mountContent(`${ROUTES.ADMIN_CONTENT}?tab=bank`)

    const groups = wrapper.findAll('[data-testid="bank-group"]')
    expect(groups).toHaveLength(2)
    expect(groups[0]!.get('[data-testid="bank-group-title"]').text()).toBe('剑桥雅思 19 Test 1')
    expect(groups[0]!.get('[data-testid="bank-group-meta"]').text()).toBe('2 个部分 · 4 题')
    expect(groups[1]!.get('[data-testid="bank-group-title"]').text()).toBe('独立题组')

    const paperItems = groups[0]!.findAll('[data-testid="bank-list-item"]')
    expect(paperItems).toHaveLength(2)
    // 同一份试卷内按 Part 编号排序，即使接口先返回 Part 2
    expect(paperItems[0]!.get('[data-testid="bank-list-meta"]').text()).toBe('Part 1 · 听力 · 2 题')
    expect(paperItems[1]!.get('[data-testid="bank-list-meta"]').text()).toBe('Part 2 · 听力 · 2 题')

    const soloItem = groups[1]!.get('[data-testid="bank-list-item"]')
    expect(soloItem.get('[data-testid="bank-list-meta"]').text()).toBe('阅读 · 2 题')
  })

  it('点击「存入题库」调用 extract 接口，成功后显示中文提示与「去看看」链接', async () => {
    const fetchMock = mockApi()
    const { wrapper, router } = await mountContent()
    await wrapper.get('[data-testid="paper-list-item"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="question-row-extract"]').trigger('click')
    await flushPromises()

    const extractCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith(
          `/api/v1/admin/papers/${PAPER_ID}/parts/${PART_ID}/questions/q-1/extract`,
        ) && init?.method === 'POST',
    )
    expect(extractCall).toBeTruthy()

    const notice = wrapper.get('[data-testid="extract-success-notice"]')
    expect(notice.text()).toContain('已存入题库："What is the course name?"')
    const link = wrapper.get('[data-testid="extract-success-link"]')
    expect(link.text()).toBe('去看看')
    expect(link.attributes('href')).toBe(`${ROUTES.ADMIN_CONTENT}?tab=bank`)

    await link.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_CONTENT)
    expect(router.currentRoute.value.query.tab).toBe('bank')
  })

  it('删除 Part 弹二次确认，取消不调接口，确认后才发送 DELETE', async () => {
    const fetchMock = mockApi({
      onRequest: (url, method) => {
        if (
          method === 'DELETE' &&
          url.endsWith(`/api/v1/admin/papers/${PAPER_ID}/parts/${PART_ID}`)
        ) {
          return mockResponse({ body: successEnvelope({ partId: PART_ID, deleted: true }) })
        }
        return null
      },
    })
    const { wrapper } = await mountContent()
    await wrapper.get('[data-testid="paper-list-item"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="part-delete-button"]').trigger('click')
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true)
    const confirmText = wrapper.get('[data-testid="confirm-dialog"]').text()
    expect(confirmText).toContain('会从试卷里移除')
    expect(confirmText).toContain('题库里的原件不受影响')
    expect(confirmText).toContain('Part 1 里的 2 道题目')

    await wrapper.get('[data-testid="confirm-dialog-cancel"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(false)
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false)

    await wrapper.get('[data-testid="part-delete-button"]').trigger('click')
    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(true)
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(false)
  })

  it('列表接口失败时页面顶部显示红色中文提示条，不展示后端英文消息', async () => {
    stubFetch(async () => mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') }))
    const { wrapper } = await mountContent()

    const alert = wrapper.get('[data-testid="page-error"]')
    expect(alert.classes()).toContain('content-banner--error')
    expect(alert.text()).toBe('服务暂时不可用，请稍后重试')
    expect(wrapper.text()).not.toContain('Sensitive English backend message')
    expect(wrapper.find('[data-testid="list-retry"]').exists()).toBe(true)
  })

  it('新建试卷提交后自动选中并展示新试卷，请求体不包含界面收集的难度', async () => {
    const newDetail = makePaperDetail({
      id: 'paper-new',
      title: '剑桥雅思 20 Test 1',
      skills: [],
      parts: [],
      questionCount: 0,
    })
    const fetchMock = mockApi({
      onRequest: (url, method, init) => {
        if (method === 'POST' && url.endsWith('/api/v1/admin/papers')) {
          const body = JSON.parse(String(init?.body)) as { title: string }
          return mockResponse({
            status: 201,
            body: successEnvelope({ paper: { ...newDetail, title: body.title } }),
          })
        }
        return null
      },
    })
    const { wrapper } = await mountContent()

    await wrapper.get('[data-testid="content-head-primary"]').trigger('click')
    expect(wrapper.find('[data-testid="content-new-paper-dialog"]').exists()).toBe(true)

    await wrapper.get('[data-testid="new-paper-title-input"]').setValue('剑桥雅思 20 Test 1')
    await wrapper.get('[data-testid="new-paper-module-select"]').setValue('ACADEMIC')
    await wrapper.get('[data-testid="new-paper-source-input"]').setValue('自编模拟卷 3')
    await wrapper.get('[data-testid="new-paper-difficulty-select"]').setValue('HARD')
    await wrapper.get('[data-testid="new-paper-submit"]').trigger('click')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(
      ([input, init]) => String(input).endsWith('/api/v1/admin/papers') && init?.method === 'POST',
    )
    expect(postCall).toBeTruthy()
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({
      title: '剑桥雅思 20 Test 1',
      module: 'ACADEMIC',
      sourceLabel: '自编模拟卷 3',
    })
    expect(wrapper.find('[data-testid="content-new-paper-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="paper-detail"]').text()).toContain('剑桥雅思 20 Test 1')
  })

  it('添加 Part 弹窗：听力音频只能上传不能手填，未录入题目时保存提示至少 1 题', async () => {
    const fetchMock = mockApi()
    const { wrapper } = await mountContent()
    await wrapper.get('[data-testid="paper-list-item"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="paper-add-part-button"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="content-add-part-dialog"]').exists()).toBe(true)

    await wrapper.get('[data-testid="add-part-skill-select"]').setValue('LISTENING')
    await flushPromises()
    expect(wrapper.find('[data-testid="add-part-audio-upload"]').exists()).toBe(true)
    expect(
      wrapper
        .find('[data-testid="add-part-audio-upload"] [data-testid="file-upload-dropzone"]')
        .exists(),
    ).toBe(true)
    expect(wrapper.find('[data-testid="file-upload-manual-input"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="add-part-order-value"]').text()).toBe('Part 2')

    await wrapper.get('[data-testid="add-part-title-input"]').setValue('Listening Part 2')
    await wrapper.get('[data-testid="add-part-save"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="add-part-questions-error"]').text()).toBe(
      '请至少为这个 Part 添加 1 道题目',
    )
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)

    await wrapper.get('[data-testid="add-part-add-question"]').trigger('click')
    await flushPromises()
    const editor = wrapper.get('[data-testid="question-editor-dialog"]')
    const fields = editor.findAll('input, textarea')
    expect(
      fields.some((node) =>
        `${node.attributes('name') ?? ''} ${node.attributes('placeholder') ?? ''}`
          .toUpperCase()
          .includes('JSON'),
      ),
    ).toBe(false)
  })

  it('手工加一题保存时提交对象结构的 AdminQuestionBody 并刷新详情', async () => {
    let added = false
    const fetchMock = mockApi({
      onRequest: (url, method, init) => {
        if (
          method === 'POST' &&
          url.endsWith(`/api/v1/admin/papers/${PAPER_ID}/parts/${PART_ID}/questions`)
        ) {
          added = true
          const body = JSON.parse(String(init?.body)) as AdminQuestionBody
          return mockResponse({
            status: 201,
            body: successEnvelope({
              id: 'q-new',
              number: body.number ?? 3,
              seq: 3,
              type: body.type,
              content: body.content,
              answer: body.answer,
              explanation: body.explanation ?? null,
            }),
          })
        }
        return null
      },
    })
    const { wrapper } = await mountContent()
    await wrapper.get('[data-testid="paper-list-item"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="part-add-question-manual"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="question-editor-dialog"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="question-number-input"]').element).toHaveProperty(
      'value',
      '3',
    )

    await wrapper.get('[data-testid="question-type-select"]').setValue('SINGLE_CHOICE')
    await flushPromises()
    await wrapper
      .get('[data-testid="question-prompt-input"]')
      .setValue('Which city is the course in?')
    const optionInputs = wrapper.findAll('[data-testid="question-option-input"]')
    await optionInputs[0].setValue('London')
    await optionInputs[1].setValue('Paris')
    await wrapper.findAll('[data-testid="question-correct-radio"]')[0].setValue()
    await wrapper.get('[data-testid="question-editor-submit"]').trigger('click')
    await flushPromises()

    expect(added).toBe(true)
    const postCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith(`/api/v1/admin/papers/${PAPER_ID}/parts/${PART_ID}/questions`) &&
        init?.method === 'POST',
    )
    expect(postCall).toBeTruthy()
    const sentBody = JSON.parse(String(postCall?.[1]?.body)) as AdminQuestionBody
    expect(sentBody.number).toBe(3)
    expect(sentBody.type).toBe('SINGLE_CHOICE')
    expect(sentBody.content).toMatchObject({
      prompt: 'Which city is the course in?',
      options: ['London', 'Paris'],
      bulletPoints: [],
      pool: [],
    })
    expect(sentBody.answer).toEqual({ value: 'A' })
    expect(wrapper.find('[data-testid="question-editor-dialog"]').exists()).toBe(false)
  })

  it('点击页签把 query tab 切到 bank 并加载题库列表', async () => {
    mockApi()
    const { wrapper, router } = await mountContent(`${ROUTES.ADMIN_CONTENT}?tab=papers`)
    expect(wrapper.findAll('[data-testid="paper-list-item"]')).toHaveLength(1)

    await wrapper.get('[data-testid="content-tab-bank"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_CONTENT)
    expect(router.currentRoute.value.query.tab).toBe('bank')
    expect(wrapper.findAll('[data-testid="bank-list-item"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="content-tab-bank"]').attributes('aria-selected')).toBe('true')
  })
})
