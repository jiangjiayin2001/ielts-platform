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

describe('学员首页仪表盘', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('有数据时展示倒计时、目标进度、今日任务、四科统计与最近记录', async () => {
    const { wrapper } = await mountHome([{ status: 200, data: filledDashboard() }])

    expect(wrapper.get('[data-testid="countdown-text"]').text()).toBe('距离考试还有 173 天')
    expect(wrapper.get('[data-testid="overall-goal-value"]').text()).toBe('7.0')
    expect(wrapper.get('[data-testid="latest-band-value"]').text()).toBe('8.0')
    expect(wrapper.get('[data-testid="latest-band-disclaimer"]').text()).toBe('练习参考，非官方')
    expect(wrapper.get('[data-testid="overall-gap-value"]').text()).toBe('已达标')

    const listeningRow = wrapper.get('[data-testid="goal-row-LISTENING"]')
    expect(listeningRow.text()).toContain('听力')
    expect(listeningRow.get('[data-testid="goal-row-target"]').text()).toBe('7.0')
    expect(listeningRow.get('[data-testid="goal-row-recent"]').text()).toBe('6.5')
    expect(listeningRow.get('[data-testid="goal-row-diff"]').text()).toBe('还差 0.5')

    const readingRow = wrapper.get('[data-testid="goal-row-READING"]')
    expect(readingRow.get('[data-testid="goal-row-recent"]').text()).toBe('8.0')
    expect(readingRow.get('[data-testid="goal-row-diff"]').text()).toBe('已达标')

    const writingRow = wrapper.get('[data-testid="goal-row-WRITING"]')
    expect(writingRow.get('[data-testid="goal-row-recent"]').text()).toBe('主观题，无自动判分')
    expect(writingRow.get('[data-testid="goal-row-diff"]').text()).toBe('—')

    const vocabTask = wrapper.get('[data-testid="today-task-vocab"]')
    expect(vocabTask.text()).toContain('已背 20 / 20')
    expect(vocabTask.findAll('[data-testid="task-done"]').length).toBe(1)
    expect(wrapper.get('[data-testid="today-task-practice"]').text()).toContain('今日已作答 12 题')
    expect(
      wrapper.findAll('[data-testid="today-task-writing"] [data-testid="task-done"]').length,
    ).toBe(1)
    const speakingTask = wrapper.get('[data-testid="today-task-speaking"]')
    expect(speakingTask.findAll('[data-testid="task-done"]').length).toBe(0)
    expect(speakingTask.get('[data-testid="task-action"]').attributes('href')).toBe(
      ROUTES.STUDENT_PRACTICE,
    )

    const listeningStat = wrapper.get('[data-testid="skill-stat-LISTENING"]')
    expect(listeningStat.get('[data-testid="skill-stat-answered"]').text()).toBe('作答 10 题')
    expect(listeningStat.get('[data-testid="skill-stat-accuracy"]').text()).toBe('正确率 80%')
    expect(
      wrapper.get('[data-testid="skill-stat-WRITING"] [data-testid="skill-stat-accuracy"]').text(),
    ).toBe('主观题，无自动判分')

    expect(wrapper.get('[data-testid="overall-papers"]').text()).toBe('已完成整卷 2 套')
    expect(wrapper.get('[data-testid="overall-answered"]').text()).toBe('累计作答 30 题')
    expect(wrapper.get('[data-testid="overall-rate"]').text()).toBe('可判分题目正确率 75%')

    const recentItems = wrapper.findAll('[data-testid="recent-item"]')
    expect(recentItems.length).toBe(5)
    expect(wrapper.get('[data-testid="recent-link"]').attributes('href')).toBe(
      '/app/papers/paper-1/READING/result?sessionId=session-reading',
    )
  })

  it('题型精练的记录链到精练详解页，并标注来源', async () => {
    const { wrapper } = await mountHome([{ status: 200, data: filledDashboard() }])

    const links = wrapper.findAll('[data-testid="recent-link"]')
    const writingLink = links.at(2)
    expect(writingLink?.attributes('href')).toBe(
      '/app/practice/sets?set=set-writing&result=session-writing',
    )
    expect(writingLink?.text()).toContain('题型精练')
    expect(links.at(0)?.text()).not.toContain('题型精练')
  })

  it('精练会话不参与 Band 换算，避免小题量算出误导分数', async () => {
    const data = filledDashboard()
    data.recentSessions = [
      {
        sessionId: 'drill-only',
        title: '听力 Part 1 精练',
        skill: 'LISTENING',
        submittedAt: TODAY,
        scorePercent: 0,
        correctCount: 0,
        totalCount: 10,
        gradable: true,
        paperId: null,
        questionSetId: 'set-listening',
      },
    ]
    const { wrapper } = await mountHome([{ status: 200, data }])

    expect(wrapper.get('[data-testid="latest-band-value"]').text()).toBe('还没有整卷成绩')
    expect(
      wrapper.get('[data-testid="goal-row-LISTENING"] [data-testid="goal-row-recent"]').text(),
    ).toBe('还没有成绩')
  })

  it('写作与口语统计显示已提交套数，不再显示作答 0 题', async () => {
    const { wrapper } = await mountHome([{ status: 200, data: filledDashboard() }])

    const writingStat = wrapper.get('[data-testid="skill-stat-WRITING"]')
    expect(writingStat.text()).toContain('已提交 2 套')
    expect(writingStat.text()).toContain('主观题，无自动判分')
    expect(writingStat.text()).not.toContain('作答 0 题')

    const speakingStat = wrapper.get('[data-testid="skill-stat-SPEAKING"]')
    expect(speakingStat.text()).toContain('已提交 2 套')
    expect(speakingStat.text()).toContain('主观题，无自动判分')
    expect(speakingStat.text()).not.toContain('作答 0 题')
    expect(speakingStat.get('[data-testid="skill-stat-answered"]').text()).toBe('已提交 2 套')
  })

  it('空数据时显示全 0 与空态文案，不出现占位提示', async () => {
    const { wrapper } = await mountHome([{ status: 200, data: emptyDashboard() }])

    expect(wrapper.get('[data-testid="countdown-empty"]').text()).toBe(
      '设置目标后这里会显示考试倒计时',
    )
    expect(wrapper.get('[data-testid="countdown-goal-link"]').attributes('href')).toBe(
      ROUTES.STUDENT_GOALS,
    )
    expect(wrapper.get('[data-testid="overall-goal-value"]').text()).toBe('未设置')
    expect(wrapper.get('[data-testid="latest-band-value"]').text()).toBe('还没有整卷成绩')

    const listeningRow = wrapper.get('[data-testid="goal-row-LISTENING"]')
    expect(listeningRow.get('[data-testid="goal-row-target"]').text()).toBe('未设置')
    expect(listeningRow.get('[data-testid="goal-row-recent"]').text()).toBe('还没有成绩')
    expect(listeningRow.get('[data-testid="goal-row-diff"]').text()).toBe('—')

    const writingRow = wrapper.get('[data-testid="goal-row-WRITING"]')
    expect(writingRow.get('[data-testid="goal-row-recent"]').text()).toBe('主观题，无自动判分')

    const vocabTask = wrapper.get('[data-testid="today-task-vocab"]')
    expect(vocabTask.text()).toContain('已背 0 / 20')
    expect(vocabTask.get('[data-testid="task-action"]').attributes('href')).toBe(
      ROUTES.STUDENT_VOCABULARY,
    )
    expect(wrapper.get('[data-testid="today-task-practice"]').text()).toContain('今天还没做题')
    expect(
      wrapper
        .get('[data-testid="today-task-practice"] [data-testid="task-action"]')
        .attributes('href'),
    ).toBe(ROUTES.STUDENT_PRACTICE)
    expect(wrapper.get('[data-testid="today-task-writing"]').text()).toContain('今天还没提交写作')
    expect(wrapper.get('[data-testid="today-task-speaking"]').text()).toContain('今天还没提交口语')

    expect(wrapper.findAll('[data-testid="skill-stat-answered"]').map((n) => n.text())).toEqual([
      '作答 0 题',
      '作答 0 题',
      '还没提交过',
      '还没提交过',
    ])
    expect(
      wrapper
        .get('[data-testid="skill-stat-LISTENING"] [data-testid="skill-stat-accuracy"]')
        .text(),
    ).toBe('还没有可判分的作答')
    expect(
      wrapper.get('[data-testid="skill-stat-SPEAKING"] [data-testid="skill-stat-accuracy"]').text(),
    ).toBe('主观题，无自动判分')

    expect(wrapper.get('[data-testid="recent-empty"]').text()).toBe('还没有练习记录')
    expect(wrapper.text()).not.toContain('还没接入')
    expect(wrapper.text()).not.toContain('功能准备中')
    expect(wrapper.findAll('input')).toHaveLength(0)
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
    expect(wrapper.get('[data-testid="countdown-text"]').text()).toBe('距离考试还有 173 天')
  })

  it('我的账号展示资料，缺少时区时按需读取 /me 并显示中文时区', async () => {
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
    expect(wrapper.get('[data-testid="display-name"]').text()).toBe('小明')
    expect(wrapper.get('[data-testid="account-email"]').text()).toBe('learner@example.com')
    expect(wrapper.get('[data-testid="role"]').text()).toBe('学员')
    expect(wrapper.get('[data-testid="account-timezone"]').text()).toBe('北京时间')
    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(wrapper.get('h1').text()).toBe('个人学习空间')
  })
})
