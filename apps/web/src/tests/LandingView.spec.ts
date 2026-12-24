import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import { ROLE_STUDENT } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import LandingView from '../views/LandingView.vue'
import { makeSession } from './helpers/mockFetch'

const observerInstances: IntersectionObserverStub[] = []

class IntersectionObserverStub {
  readonly root = null
  readonly rootMargin = ''
  readonly thresholds: number[] = []
  observe = vi.fn()
  unobserve = vi.fn()
  disconnect = vi.fn()
  takeRecords = vi.fn(() => [])

  constructor() {
    observerInstances.push(this)
  }
}

async function mountLanding() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ROOT, component: LandingView },
      { path: ROUTES.LOGIN, component: { template: '<div>login</div>' } },
      { path: ROUTES.REGISTER, component: { template: '<div>register</div>' } },
      { path: ROUTES.STUDENT_HOME, component: { template: '<div>student home</div>' } },
    ],
  })
  await router.push(ROUTES.ROOT)
  await router.isReady()
  const wrapper = mount(LandingView, { global: { plugins: [pinia, router] } })
  return { wrapper, router, auth: useAuthStore(pinia) }
}

describe('对外首页 LandingView', () => {
  beforeEach(() => {
    observerInstances.length = 0
    vi.stubGlobal('IntersectionObserver', IntersectionObserverStub)
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('首屏主标题渲染出来', async () => {
    const { wrapper } = await mountLanding()
    expect(wrapper.get('h1').text()).toBe('每天 20 分钟，练一套真题')
    expect(wrapper.text()).toContain('做完马上知道对错和原因，分数自己算清楚，不用对着答案表核。')
  })

  it('未登录时注册按钮指向注册页', async () => {
    const { wrapper } = await mountLanding()
    const registerLink = wrapper.findAll('a').find((link) => link.text() === '免费注册，开始第一套')
    expect(registerLink).toBeDefined()
    expect(registerLink?.attributes('href')).toBe(ROUTES.REGISTER)
    expect(wrapper.text()).toContain('我已经有账号')
  })

  it('三个卖点标题都存在，文案覆盖听说读写', async () => {
    const { wrapper } = await mountLanding()
    expect(wrapper.text()).toContain('真题随手挑')
    expect(wrapper.text()).toContain('交卷立刻有解析')
    expect(wrapper.text()).toContain('练过的都留在记录里')
    expect(wrapper.text()).toContain('听力、阅读、写作、口语都能练')
    expect(wrapper.text()).not.toContain('判断题、单选题')
  })

  it('已登录学员时主按钮改为继续我的练习并隐藏次按钮', async () => {
    const { wrapper, auth } = await mountLanding()
    auth.setSession(makeSession(ROLE_STUDENT))
    await nextTick()

    const continueLink = wrapper.findAll('a').find((link) => link.text() === '继续我的练习')
    expect(continueLink).toBeDefined()
    expect(continueLink?.attributes('href')).toBe(ROUTES.STUDENT_HOME)
    expect(wrapper.text()).not.toContain('我已经有账号')
  })

  it('页脚包含版权文字', async () => {
    const { wrapper } = await mountLanding()
    expect(wrapper.get('footer').text()).toContain('© 2026 雅思练习平台')
  })

  it('卸载时释放滚动观察器', async () => {
    const { wrapper } = await mountLanding()
    expect(observerInstances).toHaveLength(1)
    expect(observerInstances[0].observe).toHaveBeenCalledTimes(5)
    wrapper.unmount()
    expect(observerInstances[0].disconnect).toHaveBeenCalledTimes(1)
  })
})
