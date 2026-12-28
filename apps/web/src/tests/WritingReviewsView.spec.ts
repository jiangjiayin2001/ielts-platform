import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { WritingReviewListItem } from '../api/types'
import { ROUTES, writingReviewDetailPath } from '../constants/routes'
import WritingReviewsView from '../views/WritingReviewsView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeItem(overrides: Partial<WritingReviewListItem> = {}): WritingReviewListItem {
  return {
    id: 'review-1',
    status: 'PENDING',
    taskType: 'TASK2',
    wordCount: 260,
    version: 1,
    createdAt: '2026-12-24T08:00:00Z',
    overallEstimate: null,
    ...overrides,
  }
}

async function mountList() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_WRITING_REVIEWS, component: WritingReviewsView },
      {
        path: `${ROUTES.STUDENT_WRITING_REVIEWS}/:id`,
        component: { template: '<div>detail</div>' },
      },
      { path: ROUTES.STUDENT_PRACTICE, component: { template: '<div>practice</div>' } },
    ],
  })
  await router.push(ROUTES.STUDENT_WRITING_REVIEWS)
  await router.isReady()
  const wrapper = mount(WritingReviewsView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('写作批改列表页', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('展示批改记录的状态、任务类型、词数与预估分', async () => {
    const items = [
      makeItem(),
      makeItem({
        id: 'review-2',
        status: 'COMPLETED',
        taskType: 'TASK1',
        wordCount: 170,
        version: 2,
        overallEstimate: 5.5,
      }),
      makeItem({ id: 'review-3', status: 'FAILED', version: 3 }),
    ]
    const fetchMock = stubFetch(async () => {
      return mockResponse({ body: successEnvelope({ items }) })
    })
    const { wrapper } = await mountList()

    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/v1/writing/reviews?limit=20')
    expect(fetchMock.mock.calls[0][1]?.method).toBe('GET')

    const rendered = wrapper.findAll('[data-testid="writing-review-item"]')
    expect(rendered).toHaveLength(3)
    expect(rendered[0].text()).toContain('Task 2 议论文')
    expect(rendered[0].text()).toContain('批改中')
    expect(rendered[0].attributes('href')).toBe(writingReviewDetailPath('review-1'))
    expect(rendered[1].text()).toContain('已完成')
    expect(rendered[2].text()).toContain('失败')
    expect(wrapper.findAll('[data-testid="writing-review-score"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="writing-review-score"]').text()).toContain('5.5')
  })

  it('没有记录时给出空态与去练习入口', async () => {
    stubFetch(async () => {
      return mockResponse({ body: successEnvelope({ items: [] }) })
    })
    const { wrapper } = await mountList()

    expect(wrapper.get('[data-testid="writing-reviews-empty"]').text()).toContain('还没有批改记录')
    expect(wrapper.get('[data-testid="writing-reviews-go-practice"]').attributes('href')).toBe(
      ROUTES.STUDENT_PRACTICE,
    )
  })

  it('加载失败时展示中文提示，不暴露后端英文信息', async () => {
    stubFetch(async () => {
      return mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') })
    })
    const { wrapper } = await mountList()

    expect(wrapper.get('[data-testid="writing-reviews-error"]').text()).toBe(
      '服务暂时不可用，请稍后重试',
    )
  })
})
