import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PaperSkill, PaperSkillSummary, PaperSummary } from '../api/types'
import { ROUTES } from '../constants/routes'
import { ROLE_STUDENT } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import PaperCenterView from '../views/PaperCenterView.vue'
import {
  errorEnvelope,
  makeSession,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

function skillSummary(
  skill: PaperSkill,
  overrides: Partial<PaperSkillSummary> = {},
): PaperSkillSummary {
  return {
    skill,
    questionCount: 40,
    partCount: 4,
    durationSeconds: 2400,
    attempts: 0,
    lastResult: null,
    inProgressSessionId: null,
    ...overrides,
  }
}

function makePaper(overrides: Partial<PaperSummary> = {}): PaperSummary {
  return {
    id: 'paper-1',
    title: '剑桥雅思 19 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    sourceLabel: '自编模拟卷 1',
    skills: [skillSummary('READING')],
    ...overrides,
  }
}

const PAPERS: PaperSummary[] = [
  makePaper({
    id: 'paper-listening',
    title: '剑桥雅思 19 Test 1',
    sourceLabel: '自编模拟卷 1',
    skills: [
      skillSummary('LISTENING', {
        questionCount: 40,
        durationSeconds: 2400,
        attempts: 1,
        lastResult: {
          correct: 6,
          total: 40,
          percent: 15,
          band: 3,
          submittedAt: '2026-12-25T02:11:00Z',
        },
      }),
      skillSummary('READING', { questionCount: 40, durationSeconds: 3600 }),
    ],
  }),
  makePaper({
    id: 'paper-writing',
    title: '自编写作卷',
    sourceLabel: '自编模拟卷 2',
    skills: [skillSummary('WRITING', { questionCount: 2, durationSeconds: 3600 })],
  }),
]

function papersResponse(items: PaperSummary[] = PAPERS): Response {
  return mockResponse({ body: successEnvelope({ items }) })
}

async function mountCenter() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_PRACTICE, component: PaperCenterView },
      { path: ROUTES.STUDENT_PAPER_EXAM, component: { template: '<div>exam</div>' } },
      { path: ROUTES.STUDENT_PAPER_RESULT, component: { template: '<div>result</div>' } },
    ],
  })
  await router.push(ROUTES.STUDENT_PRACTICE)
  await router.isReady()
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession(ROLE_STUDENT))
  const wrapper = mount(PaperCenterView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('真题模拟中心 PaperCenterView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('按试卷分组渲染技能卡片，包含题量、上次成绩、最近成绩摘要与状态操作', async () => {
    stubFetch(async () => papersResponse())
    const { wrapper } = await mountCenter()

    expect(wrapper.get('[data-testid="paper-center-title"]').text()).toBe('真题模拟')
    expect(wrapper.get('[data-testid="paper-hint-bar"]').text()).toBe(
      '整套按真实考试时长计时，中途可暂停；交卷后进入详解',
    )
    const groups = wrapper.findAll('[data-testid="paper-group"]')
    expect(groups).toHaveLength(2)
    expect(groups[0].get('[data-testid="paper-group-title"]').text()).toBe('剑桥雅思 19 Test 1')
    expect(groups[0].get('[data-testid="paper-group-source"]').text()).toBe('自编模拟卷 1')
    expect(groups[0].get('[data-testid="paper-group-total"]').text()).toContain('80')

    const rows = groups[0].findAll('[data-testid="paper-skill-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0].get('[data-testid="row-test-label"]').text()).toBe('Test 1')
    expect(rows[0].get('[data-testid="row-skill"]').text()).toBe('听力')
    expect(rows[0].get('[data-testid="row-question-count"]').text()).toBe('40 题 · 40 分钟')
    expect(rows[0].get('[data-testid="row-last-result"]').text()).toBe(
      '答对 6/40 · 正确率 15% · 预估 Band 3',
    )
    expect(rows[0].get('[data-testid="row-recent-summary"]').text()).toBe('最近 3.0 · 已练 1 次')
    expect(rows[0].get('[data-testid="row-status"]').text()).toBe('已完成')
    expect(rows[0].get('[data-testid="row-status"]').classes()).toContain(
      'paper-card__badge--success',
    )
    expect(rows[0].get('[data-testid="row-action"]').text()).toBe('再练一次')
    expect(rows[0].get('[data-testid="row-review-action"]').text()).toBe('查看解析')

    expect(rows[1].get('[data-testid="row-skill"]').text()).toBe('阅读')
    expect(rows[1].get('[data-testid="row-question-count"]').text()).toBe('40 题 · 60 分钟')
    expect(rows[1].get('[data-testid="row-last-result"]').text()).toBe('—')
    expect(rows[1].findAll('[data-testid="row-recent-summary"]').length).toBe(0)
    expect(rows[1].get('[data-testid="row-status"]').text()).toBe('未开始')
    expect(rows[1].get('[data-testid="row-status"]').classes()).toContain(
      'paper-card__badge--neutral',
    )
    expect(rows[1].get('[data-testid="row-action"]').text()).toBe('开始练习')
    expect(rows[1].findAll('[data-testid="row-review-action"]').length).toBe(0)
  })

  it('切到写作技能后只显示有写作的试卷卡片', async () => {
    stubFetch(async () => papersResponse())
    const { wrapper } = await mountCenter()

    await wrapper.get('[data-testid="skill-pill-WRITING"]').trigger('click')

    const groups = wrapper.findAll('[data-testid="paper-group"]')
    expect(groups).toHaveLength(1)
    expect(groups[0].get('[data-testid="paper-group-title"]').text()).toBe('自编写作卷')
    expect(groups[0].findAll('[data-testid="paper-skill-row"]')).toHaveLength(1)
    expect(groups[0].get('[data-testid="row-skill"]').text()).toBe('写作')
  })

  it('进行中的技能显示进行中与「继续答题」，点击后带上会话编号跳到答题页', async () => {
    stubFetch(async () =>
      papersResponse([
        makePaper({
          id: 'paper-listening',
          title: '剑桥雅思 19 Test 1',
          sourceLabel: '自编模拟卷 1',
          skills: [
            skillSummary('LISTENING', {
              questionCount: 40,
              inProgressSessionId: 'session-active-1',
            }),
          ],
        }),
      ]),
    )
    const { wrapper, router } = await mountCenter()

    const row = wrapper.get('[data-testid="paper-skill-row"]')
    expect(row.get('[data-testid="row-status"]').text()).toBe('进行中')
    expect(row.get('[data-testid="row-status"]').classes()).toContain('paper-card__badge--primary')
    expect(row.get('[data-testid="row-last-result"]').text()).toBe('—')
    expect(row.get('[data-testid="row-action"]').text()).toBe('继续答题')
    expect(row.findAll('[data-testid="row-status-continue"]').length).toBe(0)

    await row.get('[data-testid="row-action"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/app/papers/paper-listening/LISTENING')
    expect(router.currentRoute.value.query.sessionId).toBe('session-active-1')
  })

  it('已完成状态点「再练一次」会调用创建会话接口并跳到答题页', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (url.includes('/api/v1/papers/') && url.includes('/sessions')) {
        return mockResponse({
          body: successEnvelope({
            sessionId: 'session-recreated-1',
            paperId: 'paper-listening',
            paperTitle: '剑桥雅思 19 Test 1',
            skill: 'LISTENING',
            timeLimitSeconds: 2400,
            startedAt: '2026-12-25T03:00:00Z',
            parts: [],
            answers: [],
          }),
        })
      }
      if (init?.method === 'POST') {
        return mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') })
      }
      return papersResponse()
    })
    const { wrapper, router } = await mountCenter()

    const row = wrapper.get('[data-testid="paper-skill-row"]')
    expect(row.get('[data-testid="row-action"]').text()).toBe('再练一次')
    await row.get('[data-testid="row-action"]').trigger('click')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find((call) => call[1]?.method === 'POST')
    expect(postCall).toBeDefined()
    expect(String(postCall?.[0])).toContain('/api/v1/papers/paper-listening/sessions')
    expect(JSON.parse(String(postCall?.[1]?.body ?? '{}'))).toEqual({ skill: 'LISTENING' })
    expect(router.currentRoute.value.path).toBe('/app/papers/paper-listening/LISTENING')
    expect(router.currentRoute.value.query.sessionId).toBe('session-recreated-1')
  })

  it('已完成的「查看解析」带本地记录编号跳到结果页', async () => {
    stubFetch(async () => papersResponse())
    window.localStorage.setItem('paper-result:paper-listening:LISTENING', 'session-result-1')
    const { wrapper, router } = await mountCenter()

    const row = wrapper.get('[data-testid="paper-skill-row"]')
    await row.get('[data-testid="row-review-action"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/app/papers/paper-listening/LISTENING/result')
    expect(router.currentRoute.value.query.sessionId).toBe('session-result-1')
  })

  it('「查看解析」优先使用接口返回的作答记录编号，本地缓存过期也不影响', async () => {
    stubFetch(async () =>
      papersResponse([
        makePaper({
          id: 'paper-listening',
          title: '剑桥雅思 19 Test 1',
          skills: [
            skillSummary('LISTENING', {
              attempts: 1,
              lastResult: {
                correct: 6,
                total: 40,
                percent: 15,
                band: 3,
                submittedAt: '2026-12-25T02:11:00Z',
                sessionId: 'session-from-api',
              },
            }),
          ],
        }),
      ]),
    )
    window.localStorage.setItem('paper-result:paper-listening:LISTENING', 'session-stale-1')
    const { wrapper, router } = await mountCenter()

    const row = wrapper.get('[data-testid="paper-skill-row"]')
    await row.get('[data-testid="row-review-action"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/app/papers/paper-listening/LISTENING/result')
    expect(router.currentRoute.value.query.sessionId).toBe('session-from-api')
  })

  it('题库没有试卷时显示空态文案', async () => {
    stubFetch(async () => papersResponse([]))
    const { wrapper } = await mountCenter()

    expect(wrapper.get('[data-testid="paper-empty"]').text()).toContain(
      '题库还没有上架的试卷，请联系管理员',
    )
  })

  it('加载失败时给出重新加载按钮，重试后恢复列表', async () => {
    let calls = 0
    stubFetch(async () => {
      calls += 1
      if (calls === 1) {
        return mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') })
      }
      return papersResponse()
    })
    const { wrapper } = await mountCenter()

    expect(wrapper.get('[data-testid="paper-error"]').text()).toContain('服务暂时不可用')
    expect(wrapper.get('[data-testid="paper-retry"]').text()).toBe('重新加载')

    await wrapper.get('[data-testid="paper-retry"]').trigger('click')
    await flushPromises()

    expect(wrapper.findAll('[data-testid="paper-group"]').length).toBeGreaterThan(0)
  })
})
