import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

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

const VOCAB_PROGRESS = {
  totalWords: 100,
  learningCount: 10,
  masteredCount: 42,
  dueCount: 5,
  todayReviewedCount: 12,
}

function historyItems() {
  return [
    {
      sessionId: 's1',
      questionSetTitle: '整卷 · 剑桥真题 1',
      paperId: 'paper-1',
      paperTitle: '剑桥真题 1',
      skill: 'LISTENING',
      submittedAt: '2026-12-20T08:00:00Z',
      totalQuestions: 10,
      correctCount: 7,
      scorePercent: 70,
      elapsedSeconds: 600,
    },
    {
      sessionId: 's2',
      questionSetTitle: '整卷 · 剑桥真题 2',
      paperId: 'paper-2',
      paperTitle: '剑桥真题 2',
      skill: 'READING',
      submittedAt: '2026-12-24T08:00:00Z',
      totalQuestions: 10,
      correctCount: 8,
      scorePercent: 80,
      elapsedSeconds: 720,
    },
    {
      sessionId: 's3',
      questionSetTitle: '整卷 · 剑桥真题 2',
      paperId: 'paper-2',
      paperTitle: '剑桥真题 2',
      skill: 'READING',
      submittedAt: '2026-12-21T08:00:00Z',
      totalQuestions: 10,
      correctCount: 6,
      scorePercent: 60,
      elapsedSeconds: 700,
    },
  ]
}

function stubHomeApis(history: unknown[] = historyItems(), fail = false) {
  return stubFetch(async (input) => {
    const url = String(input)
    if (fail) {
      return mockResponse({ status: 500, body: {} })
    }
    if (url.includes('/api/v1/vocabulary/progress')) {
      return mockResponse({ body: successEnvelope(VOCAB_PROGRESS) })
    }
    if (url.includes('/api/v1/practice/history')) {
      return mockResponse({ body: successEnvelope({ items: history }) })
    }
    return mockResponse({ status: 404, body: {} })
  })
}

async function mountHome() {
  stubHomeApis()
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_HOME, component: StudentHomeView },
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
  return { wrapper, router, auth }
}

describe('学员首页仪表盘', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('学习概览展示词汇进度、整卷模考套数与最近成绩真实数据', async () => {
    const { wrapper } = await mountHome()
    const values = wrapper.findAll('[data-testid="metric-value"]')
    expect(values).toHaveLength(3)
    expect(values.map((item) => item.text())).toEqual([
      '今日已背 12 / 已掌握 42',
      '已完成整卷模考 2 套',
      '阅读 · 得分 8 / 10 · 正确率 80%',
    ])

    const labels = wrapper.findAll('.metric-label').map((item) => item.text())
    expect(labels).toEqual(['词汇', '模考', '最近成绩'])

    const overview = wrapper.get('[data-testid="overview-card"]')
    expect(overview.text()).not.toContain('还没接入')
    expect(overview.text()).not.toContain('更多学习功能正在准备中')
    expect(overview.find('progress').exists()).toBe(false)
    expect(overview.find('meter').exists()).toBe(false)
    expect(overview.find('[role="progressbar"]').exists()).toBe(false)
  })

  it('没有模考记录时显示还没有模考记录', async () => {
    stubHomeApis([])
    const pinia = createPinia()
    setActivePinia(pinia)
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: ROUTES.STUDENT_HOME, component: StudentHomeView }],
    })
    await router.push(ROUTES.STUDENT_HOME)
    await router.isReady()
    useAuthStore(pinia).setSession(makeSession())
    const wrapper = mount(StudentHomeView, { global: { plugins: [pinia, router] } })
    await flushPromises()
    await flushPromises()

    const values = wrapper.findAll('[data-testid="metric-value"]').map((item) => item.text())
    expect(values[1]).toBe('已完成整卷模考 0 套')
    expect(values[2]).toBe('还没有模考记录')
  })

  it('接口失败时展示可刷新提示，不出现空白或报错', async () => {
    stubHomeApis([], true)
    const pinia = createPinia()
    setActivePinia(pinia)
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: ROUTES.STUDENT_HOME, component: StudentHomeView }],
    })
    await router.push(ROUTES.STUDENT_HOME)
    await router.isReady()
    useAuthStore(pinia).setSession(makeSession())
    const wrapper = mount(StudentHomeView, { global: { plugins: [pinia, router] } })
    await flushPromises()
    await flushPromises()

    const values = wrapper.findAll('[data-testid="metric-value"]').map((item) => item.text())
    expect(values).toEqual([
      '暂时取不到数据，可稍后刷新',
      '暂时取不到数据，可稍后刷新',
      '暂时取不到数据，可稍后刷新',
    ])
    expect(wrapper.text()).not.toContain('还没接入')
  })

  it('概览卡片给一个可用的练习入口，不是死按钮', async () => {
    const { wrapper } = await mountHome()

    const link = wrapper.get('[data-testid="overview-practice-link"]')
    expect(link.text()).toBe('去真题模拟做一套')
    expect(link.attributes('href')).toBe(ROUTES.STUDENT_PRACTICE)
  })

  it('页内只保留个人学习空间标题，不重复站点名', async () => {
    const { wrapper } = await mountHome()

    expect(wrapper.findAll('h1')).toHaveLength(1)
    expect(wrapper.get('h1').text()).toBe('个人学习空间')
    expect(wrapper.text()).not.toContain('雅思练习平台')
  })

  it('不再展示快捷入口死按钮与重复的练习入口链接', async () => {
    const { wrapper } = await mountHome()

    expect(wrapper.find('[data-testid="quick-actions-card"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="practice-entry-card"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="practice-entry"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="quick-action"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('快捷入口')
    expect(wrapper.text()).not.toContain('进入练习中心')
    expect(wrapper.text()).not.toContain('开始背单词')
  })

  it('我的账号展示资料，时区显示中文名', async () => {
    const { wrapper } = await mountHome()

    expect(wrapper.get('[data-testid="display-name"]').text()).toBe('小明')
    expect(wrapper.get('[data-testid="account-email"]').text()).toBe('learner@example.com')
    expect(wrapper.get('[data-testid="role"]').text()).toBe('学员')
    expect(wrapper.get('[data-testid="account-timezone"]').text()).toBe('北京时间')
  })

  it('注册后会话资料缺少时区时按需读取 /me 并展示中文时区', async () => {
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
    const fetchMock = stubFetch(async (input) => {
      const url = String(input)
      if (url.includes('/api/v1/me')) {
        return mockResponse({ body: successEnvelope({ user: makeUser() }) })
      }
      if (url.includes('/api/v1/vocabulary/progress')) {
        return mockResponse({ body: successEnvelope(VOCAB_PROGRESS) })
      }
      if (url.includes('/api/v1/practice/history')) {
        return mockResponse({ body: successEnvelope({ items: [] }) })
      }
      return mockResponse({ status: 404, body: {} })
    })
    const pinia = createPinia()
    setActivePinia(pinia)
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: ROUTES.STUDENT_HOME, component: StudentHomeView }],
    })
    await router.push(ROUTES.STUDENT_HOME)
    await router.isReady()
    useAuthStore(pinia).setSession({ ...session, user: summaryUser })
    const wrapper = mount(StudentHomeView, { global: { plugins: [pinia, router] } })
    await flushPromises()
    await flushPromises()

    const requestedUrls = fetchMock.mock.calls.map((call) => String(call[0]))
    expect(requestedUrls.some((url) => url.includes('/api/v1/me'))).toBe(true)
    expect(wrapper.get('[data-testid="account-timezone"]').text()).toBe('北京时间')
  })
})
