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

async function mountHome() {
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

  it('学习概览三个指标全部显示 —，不含任何编造数字或进度条', async () => {
    const { wrapper } = await mountHome()
    const values = wrapper.findAll('[data-testid="metric-value"]')
    expect(values).toHaveLength(3)
    expect(values.map((item) => item.text())).toEqual(['—', '—', '—'])

    const labels = wrapper.findAll('.metric-label').map((item) => item.text())
    expect(labels).toEqual(['词汇', '阅读', '口语'])

    const overview = wrapper.get('[data-testid="overview-card"]')
    expect(overview.text()).not.toContain('更多学习功能正在准备中')
    expect(overview.text()).not.toMatch(/\d/)
    expect(overview.find('progress').exists()).toBe(false)
    expect(overview.find('meter').exists()).toBe(false)
    expect(overview.find('[role="progressbar"]').exists()).toBe(false)
  })

  it('概览卡片给一个可用的练习入口，不是死按钮', async () => {
    const { wrapper } = await mountHome()

    const link = wrapper.get('[data-testid="overview-practice-link"]')
    expect(link.text()).toBe('去练习中心开始一套')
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
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ user: makeUser() }) }),
    )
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

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/v1/me')
    expect(wrapper.get('[data-testid="account-timezone"]').text()).toBe('北京时间')
  })
})
