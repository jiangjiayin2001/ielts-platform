import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PracticeQuestionSetFacetsData, QuestionSetSummary } from '../api/practice'
import { ROUTES } from '../constants/routes'
import { ROLE_STUDENT } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import { formatDateTime } from '../utils/format'
import DrillCenterView from '../views/DrillCenterView.vue'
import { makeSession, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeFacets(): PracticeQuestionSetFacetsData {
  return {
    sources: [{ value: '自编模拟卷 1', label: '自编模拟卷 1', count: 2 }],
    scenes: [{ value: '旅游', label: '旅游', count: 1 }],
    types: [{ value: 'COMPLETION', label: '填空题', count: 1 }],
    total: 2,
  }
}

function makeSet(overrides: Partial<QuestionSetSummary> = {}): QuestionSetSummary {
  return {
    id: 'set-1',
    title: 'Part 1',
    skill: 'LISTENING',
    level: 'B1',
    scene: '旅游',
    difficulty: 'MEDIUM',
    questionCount: 10,
    questionTypes: ['COMPLETION'],
    paperId: 'paper-1',
    paperTitle: '自编模拟卷 1 · 完整一套',
    sourceLabel: '自编模拟卷 1',
    paperTestLabel: 'Test 1',
    partLabel: 'Part 1',
    published: true,
    attempts: 0,
    lastResult: null,
    inProgressSessionId: null,
    bestPercent: null,
    ...overrides,
  }
}

interface MockOptions {
  items?: QuestionSetSummary[]
  facets?: PracticeQuestionSetFacetsData
}

function mockApi(options: MockOptions = {}) {
  const items = options.items ?? [makeSet()]
  const facets = options.facets ?? makeFacets()
  return stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/api/v1/practice/question-sets/facets')) {
      return mockResponse({ body: successEnvelope(facets) })
    }
    return mockResponse({ body: successEnvelope({ items }) })
  })
}

function listUrls(fetchMock: ReturnType<typeof stubFetch>): URL[] {
  return fetchMock.mock.calls
    .map(([input]) => String(input))
    .filter((url) => !url.includes('/facets'))
    .map((url) => new URL(url, 'http://localhost'))
}

async function mountDrill() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_DRILLS, component: DrillCenterView },
      { path: ROUTES.STUDENT_PRACTICE_SETS, component: { template: '<div>sets</div>' } },
    ],
  })
  await router.push(ROUTES.STUDENT_DRILLS)
  await router.isReady()
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession(ROLE_STUDENT))
  const wrapper = mount(DrillCenterView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('题型精练 DrillCenterView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('三个子模式切换后按规则显示题源 / 题型 / 场景 chips', async () => {
    mockApi()
    const { wrapper } = await mountDrill()

    expect(wrapper.get('[data-testid="drill-title"]').text()).toBe('题型精练')
    expect(wrapper.find('[data-testid="drill-source-row"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="drill-type-row"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="drill-scene-row"]').exists()).toBe(false)

    await wrapper.get('[data-testid="drill-mode-type"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="drill-type-row"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="drill-scene-row"]').exists()).toBe(false)

    await wrapper.get('[data-testid="drill-mode-scene"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="drill-scene-row"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="drill-type-row"]').exists()).toBe(false)
  })

  it('筛选条件拼装成正确的请求参数并在摘要条显示当前筛选', async () => {
    const fetchMock = mockApi()
    const { wrapper } = await mountDrill()

    await wrapper.get('[data-testid="drill-skill-READING"]').trigger('click')
    await flushPromises()
    const afterSkill = listUrls(fetchMock).at(-1)
    expect(afterSkill?.searchParams.get('skill')).toBe('READING')

    await wrapper.get('[data-testid="drill-source-自编模拟卷 1"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="drill-mode-scene"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="drill-scene-旅游"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="drill-status-COMPLETED"]').trigger('click')
    await flushPromises()

    const params = listUrls(fetchMock).at(-1)?.searchParams
    expect(params?.get('skill')).toBe('READING')
    expect(params?.get('sourceLabel')).toBe('自编模拟卷 1')
    expect(params?.get('scene')).toBe('旅游')
    expect(params?.get('status')).toBe('COMPLETED')
    expect(params?.get('questionType')).toBeNull()
    expect(wrapper.get('[data-testid="drill-summary"]').text()).toBe(
      '为您筛选：场景练习 · 旅游 · 练过',
    )

    await wrapper.get('[data-testid="drill-mode-type"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="drill-type-COMPLETION"]').trigger('click')
    await flushPromises()
    const typeParams = listUrls(fetchMock).at(-1)?.searchParams
    expect(typeParams?.get('questionType')).toBe('COMPLETION')
    expect(typeParams?.get('scene')).toBeNull()
  })

  it('行内「详解」在无记录时不可点，有记录时可点并跳最近一次结果', async () => {
    mockApi({
      items: [
        makeSet({
          id: 'set-done',
          partLabel: 'Part 1',
          title: '听力 Part 1',
          attempts: 2,
          lastResult: {
            correct: 3,
            total: 10,
            percent: 30,
            submittedAt: '2026-12-25T02:11:00Z',
            sessionId: 'session-done-1',
          },
        }),
        makeSet({
          id: 'set-new',
          partLabel: 'Part 2',
          title: '听力 Part 2',
          attempts: 0,
          lastResult: null,
        }),
      ],
    })
    const { wrapper, router } = await mountDrill()

    const rows = wrapper.findAll('[data-testid="drill-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0].get('[data-testid="drill-row-title"]').text()).toBe('Part 1 · 听力 Part 1')
    expect(rows[0].get('[data-testid="drill-row-attempts"]').text()).toContain('练过 2 次')
    expect(rows[0].get('[data-testid="drill-row-attempts-time"]').text()).toBe(
      formatDateTime('2026-12-25T02:11:00Z'),
    )
    expect(rows[0].get('[data-testid="drill-row-last-result"]').text()).toContain('3 / 10')
    expect(rows[0].get('[data-testid="drill-row-last-result-percent"]').text()).toBe('30%')

    const doneDetail = rows[0].get('[data-testid="drill-detail"]')
    expect(doneDetail.attributes('disabled')).toBeUndefined()
    const newDetail = rows[1].get('[data-testid="drill-detail"]')
    expect(newDetail.attributes('disabled')).toBeDefined()
    expect(rows[1].get('[data-testid="drill-row-attempts"]').text()).toBe('—')
    expect(rows[1].get('[data-testid="drill-row-last-result"]').text()).toBe('—')
    expect(rows[1].find('[data-testid="drill-row-attempts-time"]').exists()).toBe(false)
    expect(rows[1].find('[data-testid="drill-row-last-result-percent"]').exists()).toBe(false)

    await doneDetail.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe(ROUTES.STUDENT_PRACTICE_SETS)
    expect(router.currentRoute.value.query.set).toBe('set-done')
    expect(router.currentRoute.value.query.result).toBe('session-done-1')
  })

  it('进行中的题组显示「继续作答」并带上会话编号', async () => {
    mockApi({
      items: [
        makeSet({
          id: 'set-active',
          title: 'Part 1',
          inProgressSessionId: 'session-active',
        }),
      ],
    })
    const { wrapper, router } = await mountDrill()

    const row = wrapper.get('[data-testid="drill-row"]')
    expect(row.get('[data-testid="drill-row-attempts"]').text()).toBe('有进行中的练习')
    expect(row.get('[data-testid="drill-row-last-result"]').text()).toBe('进行中')
    expect(wrapper.get('[data-testid="drill-group-title"]').text()).toBe('自编模拟卷 1 · Test 1')

    await row.get('[data-testid="drill-continue"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe(ROUTES.STUDENT_PRACTICE_SETS)
    expect(router.currentRoute.value.query.sessionId).toBe('session-active')
  })

  it('没有符合条件题组时显示空态', async () => {
    mockApi({ items: [], facets: { sources: [], scenes: [], types: [], total: 0 } })
    const { wrapper } = await mountDrill()

    expect(wrapper.get('[data-testid="drill-empty"]').text()).toContain('换个条件试试')
  })
})
