import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { DashboardData, LearningGoals } from '../api/types'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import StudentHomeView from '../views/StudentHomeView.vue'
import {
  makeSession,
  makeUser,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

enableAutoUnmount(afterEach)

const TODAY = new Date().toISOString()
const YESTERDAY = new Date(Date.now() - 86_400_000).toISOString()

function makeGoals(overrides: Partial<LearningGoals> = {}): LearningGoals {
  return {
    targetOverall: null,
    targetListening: null,
    targetReading: null,
    targetWriting: null,
    targetSpeaking: null,
    examDate: null,
    dailyMinutes: null,
    daysUntilExam: null,
    updatedAt: null,
    ...overrides,
  }
}

function emptyDashboard(): DashboardData {
  return {
    goals: makeGoals(),
    today: { vocabReviewed: 0, vocabTarget: 20, questionsAnswered: 0, papersStarted: 0 },
    overall: { papersCompleted: 0, questionsAnswered: 0, correctRate: null },
    bySkill: [
      { skill: 'LISTENING', answered: 0, submittedSessions: 0, correct: 0, accuracy: null },
      { skill: 'READING', answered: 0, submittedSessions: 0, correct: 0, accuracy: null },
      { skill: 'WRITING', answered: 0, submittedSessions: 0, correct: 0, accuracy: null },
      { skill: 'SPEAKING', answered: 0, submittedSessions: 0, correct: 0, accuracy: null },
    ],
    recentSessions: [],
  }
}

function filledDashboard(): DashboardData {
  return {
    goals: makeGoals({
      targetOverall: 7,
      targetListening: 7,
      targetReading: 6.5,
      targetWriting: 6,
      targetSpeaking: 6,
      examDate: '2027-06-15',
      dailyMinutes: 60,
      daysUntilExam: 173,
      updatedAt: '2026-12-24T08:00:00Z',
    }),
    today: { vocabReviewed: 20, vocabTarget: 20, questionsAnswered: 12, papersStarted: 1 },
    overall: { papersCompleted: 2, questionsAnswered: 30, correctRate: 0.75 },
    bySkill: [
      { skill: 'LISTENING', answered: 10, submittedSessions: 1, correct: 8, accuracy: 0.8 },
      { skill: 'READING', answered: 10, submittedSessions: 1, correct: 7, accuracy: 0.7 },
      { skill: 'WRITING', answered: 5, submittedSessions: 2, correct: 0, accuracy: null },
      { skill: 'SPEAKING', answered: 5, submittedSessions: 2, correct: 0, accuracy: null },
    ],
    recentSessions: [
      {
        sessionId: 'session-reading',
        title: '自编模拟卷 1 · 完整一套',
        skill: 'READING',
        submittedAt: TODAY,
        scorePercent: 88,
        correctCount: 35,
        totalCount: 40,
        gradable: true,
        paperId: 'paper-1',
        questionSetId: null,
      },
      {
        sessionId: 'session-listening',
        title: '自编模拟卷 1 · 听力',
        skill: 'LISTENING',
        submittedAt: YESTERDAY,
        scorePercent: 65,
        correctCount: 26,
        totalCount: 40,
        gradable: true,
        paperId: 'paper-1',
        questionSetId: null,
      },
      {
        sessionId: 'session-writing',
        title: '写作练习',
        skill: 'WRITING',
        submittedAt: TODAY,
        scorePercent: null,
        correctCount: 0,
        totalCount: 2,
        gradable: false,
        paperId: null,
        questionSetId: 'set-writing',
      },
      {
        sessionId: 'session-speaking',
        title: '口语练习',
        skill: 'SPEAKING',
        submittedAt: YESTERDAY,
        scorePercent: null,
        correctCount: 0,
        totalCount: 5,
        gradable: false,
        paperId: null,
        questionSetId: 'set-speaking',
      },
      {
        sessionId: 'session-older',
        title: '较早的阅读练习',
        skill: 'READING',
        submittedAt: '2026-12-01T08:00:00Z',
        scorePercent: 50,
        correctCount: 20,
        totalCount: 40,
        gradable: true,
        paperId: 'paper-2',
        questionSetId: null,
      },
    ],
  }
}

function stubDashboardFetch(
  responses: Array<{ status: number; data?: DashboardData }>,
  options: { withTimezone?: boolean } = {},
) {
  let dashboardCalls = 0
  const fetchMock = stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/api/v1/dashboard')) {
      const current = responses[Math.min(dashboardCalls, responses.length - 1)]
      dashboardCalls += 1
      if (current.status >= 400) {
        return mockResponse({ status: current.status, body: {} })
      }
      return mockResponse({ body: successEnvelope(current.data ?? emptyDashboard()) })
    }
    if (url.includes('/api/v1/me') && options.withTimezone) {
      return mockResponse({ body: successEnvelope({ user: makeUser() }) })
    }
    return mockResponse({ status: 404, body: {} })
  })
  return { fetchMock, getDashboardCalls: () => dashboardCalls }
}

async function mountHome(
  responses: Array<{ status: number; data?: DashboardData }>,
  options: { withTimezone?: boolean } = {},
) {
  const { fetchMock, getDashboardCalls } = stubDashboardFetch(responses, options)
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_HOME, component: StudentHomeView },
      { path: ROUTES.STUDENT_GOALS, component: { template: '<div>goals</div>' } },
      { path: ROUTES.STUDENT_PRACTICE, component: { template: '<div>practice</div>' } },
      { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div>vocab</div>' } },
      { path: ROUTES.STUDENT_PAPER_RESULT, component: { template: '<div>result</div>' } },
      { path: ROUTES.CHANGE_PASSWORD, component: { template: '<div>change password</div>' } },
      { path: ROUTES.LOGIN, component: { template: '<div>login</div>' } },
    ],
  })
  await router.push(ROUTES.STUDENT_HOME)
  await router.isReady()
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession())
  const wrapper = mount(StudentHomeView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  await flushPromises()
  return { wrapper, router, auth, fetchMock, getDashboardCalls }
}

describe('学员「我的」页', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('有学习目标时显示目标分与考试日期，并展示今日学习、四科技能与最近三条练习', async () => {
    const { wrapper } = await mountHome([{ status: 200, data: filledDashboard() }])

    expect(wrapper.get('h1').text()).toContain('小明')
    expect(wrapper.get('[data-testid="display-name"]').text()).toBe('小明')
    expect(wrapper.get('[data-testid="goal-hint"]').text()).toBe('目标分 7.0 · 考试日期 2027-06-15')
    expect(wrapper.findAll('h1')).toHaveLength(1)

    expect(wrapper.get('[data-testid="today-practice"]').text()).toContain('12 题')
    expect(wrapper.get('[data-testid="today-done"]').text()).toContain('12 题')
    expect(wrapper.get('[data-testid="today-streak"]').text()).toContain('—')

    const goalCard = wrapper.get('[data-testid="goal-entry-card"]')
    expect(goalCard.attributes('href')).toBe(ROUTES.STUDENT_GOALS)
    expect(goalCard.text()).toContain('学习计划')
    expect(goalCard.text()).toContain('设定目标分、考试日期和每周学习时长')
    expect(wrapper.get('[data-testid="goal-entry-action"]').text()).toBe('查看计划 ›')

    const listeningCard = wrapper.get('[data-testid="skill-card-LISTENING"]')
    expect(listeningCard.text()).toContain('听力')
    expect(listeningCard.text()).toContain('作答 10 题')
    expect(listeningCard.text()).toContain('正确率 80%')
    expect(listeningCard.attributes('href')).toBe('/app/practice?skill=LISTENING')
    const writingCard = wrapper.get('[data-testid="skill-card-WRITING"]')
    expect(writingCard.text()).toContain('已提交 2 套')
    expect(writingCard.text()).toContain('主观题，无自动判分')
    expect(wrapper.findAll('[data-testid="skill-card-WRITING"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="skill-overview"]').text()).toContain('口语')

    const recentItems = wrapper.findAll('[data-testid="recent-item"]')
    expect(recentItems).toHaveLength(3)
    expect(wrapper.get('[data-testid="recent-link"]').attributes('href')).toBe(
      '/app/papers/paper-1/READING/result?sessionId=session-reading',
    )
    const links = wrapper.findAll('[data-testid="recent-link"]')
    expect(links.at(2)?.attributes('href')).toBe(
      '/app/practice/sets?set=set-writing&result=session-writing',
    )
    expect(links.at(2)?.text()).toContain('题型精练')

    expect(wrapper.get('[data-testid="account-email"]').text()).toBe('learner@example.com')
    expect(wrapper.get('[data-testid="role"]').text()).toBe('学员')
    expect(wrapper.get('[data-testid="account-timezone"]').text()).toBe('北京时间')
    expect(wrapper.get('[data-testid="home-change-password"]').attributes('href')).toBe(
      ROUTES.CHANGE_PASSWORD,
    )
    expect(wrapper.findAll('[data-testid="home-logout"]').length).toBe(1)
  })

  it('无目标时显示去设置入口卡片与最近练习空态', async () => {
    const { wrapper } = await mountHome([{ status: 200, data: emptyDashboard() }])

    expect(wrapper.get('[data-testid="goal-hint"]').text()).toBe('还没设学习目标')
    expect(wrapper.get('[data-testid="goal-entry-action"]').text()).toBe('去设置 ›')
    expect(wrapper.get('[data-testid="goal-entry-card"]').attributes('href')).toBe(
      ROUTES.STUDENT_GOALS,
    )

    expect(wrapper.get('[data-testid="today-practice"]').text()).toContain('0 题')
    expect(wrapper.get('[data-testid="today-streak"]').text()).toContain('—')

    const empty = wrapper.get('[data-testid="recent-empty"]')
    expect(empty.text()).toContain('还没有练习记录，去真题模拟开始第一次')
    expect(wrapper.get('[data-testid="recent-empty-action"]').attributes('href')).toBe(
      ROUTES.STUDENT_PRACTICE,
    )
    expect(wrapper.text()).not.toContain('功能准备中')
  })

  it('账号区显示邮箱，缺少时区时按需读取 /me 并显示中文时区', async () => {
    const session = makeSession()
    const user = makeUser()
    const summaryUser = {
      id: user.id,
      email: user.email,
      displayName: user.displayName,
      status: user.status,
      role: user.role,
      createdAt: user.createdAt,
    }
    const { fetchMock, getDashboardCalls } = stubDashboardFetch(
      [{ status: 200, data: emptyDashboard() }],
      { withTimezone: true },
    )
    const pinia = createPinia()
    setActivePinia(pinia)
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: ROUTES.STUDENT_HOME, component: StudentHomeView },
        { path: ROUTES.STUDENT_GOALS, component: { template: '<div>goals</div>' } },
        { path: ROUTES.STUDENT_PRACTICE, component: { template: '<div>practice</div>' } },
        { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div>vocab</div>' } },
        { path: ROUTES.LOGIN, component: { template: '<div>login</div>' } },
      ],
    })
    await router.push(ROUTES.STUDENT_HOME)
    await router.isReady()
    useAuthStore(pinia).setSession({ ...session, user: summaryUser })
    const wrapper = mount(StudentHomeView, { global: { plugins: [pinia, router] } })
    await flushPromises()
    await flushPromises()
    expect(getDashboardCalls()).toBe(1)

    const requestedUrls = fetchMock.mock.calls.map((call) => String(call[0]))
    expect(requestedUrls.some((url) => url.includes('/api/v1/me'))).toBe(true)
    expect(wrapper.get('[data-testid="account-email"]').text()).toBe('learner@example.com')
    expect(wrapper.get('[data-testid="account-timezone"]').text()).toBe('北京时间')
  })

  it('接口失败显示提示与重试按钮，点击重试后重新加载数据', async () => {
    const { wrapper, getDashboardCalls } = await mountHome([
      { status: 500 },
      { status: 200, data: filledDashboard() },
    ])

    expect(wrapper.get('[data-testid="dashboard-error"]').text()).toContain(
      '暂时取不到数据，可稍后刷新',
    )
    expect(wrapper.get('[data-testid="dashboard-retry"]').text()).toBe('重试')
    expect(getDashboardCalls()).toBe(1)

    await wrapper.get('[data-testid="dashboard-retry"]').trigger('click')
    await flushPromises()
    await flushPromises()

    expect(getDashboardCalls()).toBe(2)
    expect(wrapper.findAll('[data-testid="dashboard-error"]').length).toBe(0)
    expect(wrapper.get('[data-testid="goal-hint"]').text()).toBe('目标分 7.0 · 考试日期 2027-06-15')
  })
})
