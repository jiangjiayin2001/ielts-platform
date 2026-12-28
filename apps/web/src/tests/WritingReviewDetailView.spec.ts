import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { WritingComparison, WritingReport, WritingReviewStatusData } from '../api/types'
import { ROUTES, writingReviewDetailPath } from '../constants/routes'
import WritingReviewDetailView from '../views/WritingReviewDetailView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeReport(overrides: Partial<WritingReport> = {}): WritingReport {
  return {
    overallEstimate: 6.5,
    confidenceOrLimitations: '规则引擎按词数、结构做启发式预估，不等同雅思官方评分。',
    wordCount: 260,
    paragraphCount: 4,
    criteria: [
      {
        criterion: 'TASK_ACHIEVEMENT',
        label: '任务完成度',
        estimate: 6.5,
        comment: '任务回应完整',
      },
      {
        criterion: 'COHERENCE_COHESION',
        label: '连贯与衔接',
        estimate: 6.5,
        comment: '分段清晰',
      },
      {
        criterion: 'LEXICAL_RESOURCE',
        label: '词汇丰富度',
        estimate: 6.0,
        comment: '词汇较丰富',
      },
      {
        criterion: 'GRAMMATICAL_RANGE_ACCURACY',
        label: '语法多样性与准确性',
        estimate: 6.5,
        comment: '句式多样',
      },
    ],
    strengths: ['结构清楚'],
    issues: [
      {
        criterion: 'LEXICAL_RESOURCE',
        message: '同一个词反复出现',
        evidence: 'people ... people',
      },
    ],
    actionableSuggestions: ['多用连接词'],
    languageExamples: [
      {
        original: 'Nowadays many students study English every day.',
        suggestion: 'Today, many students study English daily.',
        reason: '用词更简洁',
      },
      {
        original: 'I think it is more better.',
        suggestion: 'I think it is better.',
        reason: 'more better 是比较级重复',
      },
    ],
    ...overrides,
  }
}

function makeReview(overrides: Partial<WritingReviewStatusData> = {}): WritingReviewStatusData {
  return {
    id: 'review-1',
    status: 'PENDING',
    taskType: 'TASK2',
    wordCount: 260,
    version: 1,
    rootId: null,
    createdAt: '2026-12-24T08:00:00Z',
    completedAt: null,
    report: null,
    ...overrides,
  }
}

function completedReview(
  overrides: Partial<WritingReviewStatusData> = {},
): WritingReviewStatusData {
  return makeReview({
    status: 'COMPLETED',
    completedAt: '2026-12-24T08:00:05Z',
    report: makeReport(),
    ...overrides,
  })
}

const NO_COMPARISON: WritingComparison = { current: null, previous: null, deltas: null }

async function settle(): Promise<void> {
  for (let tick = 0; tick < 60; tick += 1) {
    await Promise.resolve()
  }
  if (vi.isFakeTimers()) {
    await vi.advanceTimersByTimeAsync(0)
  } else {
    await flushPromises()
  }
}

function makeComparison(): WritingComparison {
  return {
    current: {
      version: 2,
      overallEstimate: 7,
      wordCount: 240,
      criteria: [
        { criterion: 'TASK_ACHIEVEMENT', label: '任务完成度', estimate: 6.5 },
        { criterion: 'COHERENCE_COHESION', label: '连贯与衔接', estimate: 6 },
        { criterion: 'LEXICAL_RESOURCE', label: '词汇丰富度', estimate: 6 },
        { criterion: 'GRAMMATICAL_RANGE_ACCURACY', label: '语法多样性与准确性', estimate: 6.5 },
      ],
    },
    previous: {
      version: 1,
      overallEstimate: 6.5,
      wordCount: 260,
      criteria: [
        { criterion: 'TASK_ACHIEVEMENT', label: '任务完成度', estimate: 6 },
        { criterion: 'COHERENCE_COHESION', label: '连贯与衔接', estimate: 6.5 },
        { criterion: 'LEXICAL_RESOURCE', label: '词汇丰富度', estimate: 6 },
        { criterion: 'GRAMMATICAL_RANGE_ACCURACY', label: '语法多样性与准确性', estimate: 6.5 },
      ],
    },
    deltas: {
      overall: 0.5,
      wordCount: -20,
      criteria: [
        { criterion: 'TASK_ACHIEVEMENT', from: 6, to: 6.5 },
        { criterion: 'COHERENCE_COHESION', from: 6.5, to: 6 },
        { criterion: 'LEXICAL_RESOURCE', from: 6, to: 6 },
        { criterion: 'GRAMMATICAL_RANGE_ACCURACY', from: null, to: 6.5 },
      ],
    },
  }
}

async function mountDetail(reviewId = 'review-1') {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_WRITING_REVIEWS, component: { template: '<div>list</div>' } },
      { path: `${ROUTES.STUDENT_WRITING_REVIEWS}/:id`, component: WritingReviewDetailView },
    ],
  })
  await router.push(writingReviewDetailPath(reviewId))
  await router.isReady()
  const wrapper = mount(WritingReviewDetailView, { global: { plugins: [pinia, router] } })
  await settle()
  return { wrapper, router }
}

describe('写作批改详情页', () => {
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('完成后展示预估分、免责声明、四维评分、问题原文与改写示例', async () => {
    const fetchMock = stubFetch(async (input) => {
      const url = String(input)
      if (url.endsWith('/comparison')) {
        return mockResponse({ body: successEnvelope(NO_COMPARISON) })
      }
      return mockResponse({ body: successEnvelope(completedReview()) })
    })
    const { wrapper } = await mountDetail()

    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/v1/writing/reviews/review-1')
    expect(fetchMock.mock.calls[0][1]?.method).toBe('GET')
    expect(wrapper.get('[data-testid="writing-overall"]').text()).toBe('6.5')
    expect(wrapper.get('[data-testid="writing-disclaimer"]').text()).toBe(
      '规则引擎预估，不等同雅思官方评分',
    )
    expect(wrapper.findAll('.writing-detail__criterion')).toHaveLength(4)
    expect(wrapper.get('[data-testid="writing-issues"]').text()).toContain('原文片段：people')
    expect(wrapper.findAll('.writing-detail__example')).toHaveLength(2)
    expect(wrapper.text()).toContain('这是第一版批改，提交修订稿后可以和这一版对比')
  })

  it('批改失败时展示重新提交入口并高亮修订稿输入框', async () => {
    stubFetch(async () => mockResponse({ body: successEnvelope(makeReview({ status: 'FAILED' })) }))
    const { wrapper } = await mountDetail()

    const failed = wrapper.get('[data-testid="writing-failed"]')
    expect(failed.text()).toContain('这次批改没有成功完成')

    const textarea = wrapper.get('[data-testid="writing-revise-input"]')
    expect(textarea.classes()).not.toContain('writing-detail__textarea--active')

    await wrapper.get('[data-testid="writing-resubmit"]').trigger('click')

    expect(wrapper.get('[data-testid="writing-revise-input"]').classes()).toContain(
      'writing-detail__textarea--active',
    )
  })

  it('持续批改中时每 2 秒查询一次，30 次后停止并提示稍后刷新', async () => {
    vi.useFakeTimers()
    const fetchMock = stubFetch(async () => mockResponse({ body: successEnvelope(makeReview()) }))
    const { wrapper } = await mountDetail()

    expect(wrapper.find('[data-testid="writing-pending"]').exists()).toBe(true)
    expect(fetchMock).toHaveBeenCalledTimes(1)

    for (let attempt = 1; attempt <= 30; attempt += 1) {
      await vi.advanceTimersByTimeAsync(2000)
      await settle()
    }

    expect(fetchMock).toHaveBeenCalledTimes(31)
    expect(wrapper.get('[data-testid="writing-poll-stopped"]').text()).toBe(
      '批改时间较长，可稍后刷新',
    )

    await vi.advanceTimersByTimeAsync(6000)
    await settle()
    expect(fetchMock).toHaveBeenCalledTimes(31)
  })

  it('轮询到完成后加载报告并请求版本对比', async () => {
    vi.useFakeTimers()
    let reviewCalls = 0
    const fetchMock = stubFetch(async (input) => {
      const url = String(input)
      if (url.endsWith('/comparison')) {
        return mockResponse({ body: successEnvelope(NO_COMPARISON) })
      }
      reviewCalls += 1
      const body = reviewCalls === 1 ? makeReview() : completedReview()
      return mockResponse({ body: successEnvelope(body) })
    })
    const { wrapper } = await mountDetail()

    expect(wrapper.find('[data-testid="writing-report"]').exists()).toBe(false)

    await vi.advanceTimersByTimeAsync(2000)
    await settle()

    expect(wrapper.find('[data-testid="writing-pending"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="writing-overall"]').text()).toBe('6.5')
    const comparisonCall = fetchMock.mock.calls.find(([input]) =>
      String(input).endsWith('/comparison'),
    )
    expect(String(comparisonCall?.[0])).toContain('/api/v1/writing/reviews/review-1/comparison')
    expect(comparisonCall?.[1]?.method).toBe('GET')

    await vi.advanceTimersByTimeAsync(6000)
    await settle()
    const reviewGets = fetchMock.mock.calls.filter(([input]) =>
      String(input).endsWith('/reviews/review-1'),
    )
    expect(reviewGets).toHaveLength(2)
  })

  it('第二版完成后展示与上一版的涨跌对比', async () => {
    const comparison = makeComparison()
    stubFetch(async (input) => {
      const url = String(input)
      if (url.endsWith('/comparison')) {
        return mockResponse({ body: successEnvelope(comparison) })
      }
      return mockResponse({
        body: successEnvelope(
          completedReview({
            id: 'review-2',
            version: 2,
            report: makeReport({ overallEstimate: 7, wordCount: 240 }),
          }),
        ),
      })
    })
    const { wrapper } = await mountDetail('review-2')

    const block = wrapper.get('[data-testid="writing-comparison"]')
    expect(block.text()).toContain('总分提高 0.5 分')
    expect(block.text()).toContain('+0.5')
    expect(block.text()).toContain('词数减少 20 词')
    expect(block.text()).toContain('-20')
    expect(block.findAll('.delta--up').length).toBeGreaterThan(0)
    expect(block.findAll('.delta--down').length).toBeGreaterThan(0)
    expect(block.findAll('.delta--same').length).toBeGreaterThan(0)
    expect(block.text()).toContain('提高 0.5 分')
    expect(block.text()).toContain('降低 0.5 分')
    expect(block.text()).toContain('持平')
    expect(block.text()).toContain('暂无对比')
    expect(block.findAll('li')).toHaveLength(4)
  })

  it('第二版完成但上一版未完成时提示暂无法对比', async () => {
    stubFetch(async (input) => {
      const url = String(input)
      if (url.endsWith('/comparison')) {
        return mockResponse({ body: successEnvelope(NO_COMPARISON) })
      }
      return mockResponse({
        body: successEnvelope(completedReview({ id: 'review-2', version: 2 })),
      })
    })
    const { wrapper } = await mountDetail('review-2')

    expect(wrapper.get('[data-testid="writing-comparison-pending"]').text()).toBe(
      '上一版还没有完成批改，暂时无法对比',
    )
    expect(wrapper.find('[data-testid="writing-comparison"]').exists()).toBe(false)
  })

  it('修订稿不足 30 词时按钮禁用，写满后提交并跳转到新版本详情', async () => {
    const ESSAY =
      'Students should practise writing every day because regular practice improves vocabulary ' +
      'grammar and confidence in exams and it also helps them express ideas clearly in daily ' +
      'life so teachers often give extra writing homework after class to help learners develop ' +
      'good habits over time'
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      if (method === 'POST' && url.endsWith('/revise')) {
        return mockResponse({
          status: 202,
          body: successEnvelope({ reviewId: 'review-2', status: 'PENDING' }),
        })
      }
      if (url.endsWith('/comparison')) {
        return mockResponse({ body: successEnvelope(NO_COMPARISON) })
      }
      if (url.endsWith('/reviews/review-2')) {
        return mockResponse({
          body: successEnvelope(completedReview({ id: 'review-2', version: 2 })),
        })
      }
      return mockResponse({ body: successEnvelope(completedReview()) })
    })
    const { wrapper, router } = await mountDetail()

    const submitButton = () =>
      wrapper.get('[data-testid="writing-revise-submit"]').element as HTMLButtonElement

    expect(submitButton().disabled).toBe(true)

    const textarea = wrapper.get('[data-testid="writing-revise-input"]')
    await textarea.setValue('Too short essay with only seven words')
    expect(wrapper.get('[data-testid="writing-revise-word-count"]').text()).toBe(
      '已写 7 词（至少 30 词）',
    )
    expect(submitButton().disabled).toBe(true)

    await textarea.setValue(ESSAY)
    expect(submitButton().disabled).toBe(false)

    await wrapper.get('[data-testid="writing-revise-submit"]').trigger('click')
    await flushPromises()
    await settle()

    const postCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(postCall).toBeDefined()
    expect(String(postCall?.[0])).toContain('/api/v1/writing/reviews/review-1/revise')
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({ essayText: ESSAY })
    expect(router.currentRoute.value.path).toBe(writingReviewDetailPath('review-2'))
    expect(wrapper.get('[data-testid="writing-status"]').text()).toBe('已完成')
  })

  it('加载失败时显示中文错误提示而不暴露后端英文信息', async () => {
    stubFetch(async () => mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') }))
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="writing-detail-error"]').text()).toBe('没有找到你要看的内容')
    expect(wrapper.text()).not.toContain('Sensitive English backend message')
  })
})
