import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import AppShell from '../components/AppShell.vue'
import { ROUTES } from '../constants/routes'
import { ROLE_ADMIN, ROLE_STUDENT } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import { makeSession, mockResponse, stubFetch } from './helpers/mockFetch'

async function mountShell(path: string, role: typeof ROLE_STUDENT | typeof ROLE_ADMIN | null) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ROOT, component: { template: '<div>landing</div>' } },
      { path: ROUTES.LOGIN, component: { template: '<div>login</div>' } },
      { path: ROUTES.STUDENT_HOME, component: { template: '<div>student home</div>' } },
      { path: ROUTES.STUDENT_PRACTICE, component: { template: '<div>practice</div>' } },
      { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div>vocabulary</div>' } },
      {
        path: ROUTES.STUDENT_PRACTICE_HISTORY,
        component: { template: '<div>history</div>' },
      },
      { path: ROUTES.ADMIN_HOME, component: { template: '<div>admin home</div>' } },
      { path: ROUTES.ADMIN_STUDENTS, component: { template: '<div>students</div>' } },
      { path: `${ROUTES.ADMIN_STUDENTS}/:id`, component: { template: '<div>student</div>' } },
      { path: ROUTES.ADMIN_PRACTICE, component: { template: '<div>admin practice</div>' } },
      { path: `${ROUTES.ADMIN_PRACTICE}/:id`, component: { template: '<div>set</div>' } },
      { path: ROUTES.ADMIN_PAPERS, component: { template: '<div>admin papers</div>' } },
      { path: `${ROUTES.ADMIN_PAPERS}/:id`, component: { template: '<div>paper</div>' } },
      { path: ROUTES.ADMIN_VOCABULARY, component: { template: '<div>admin vocabulary</div>' } },
      { path: ROUTES.API_DOCS, component: { template: '<div>docs</div>' } },
      { path: ROUTES.FORBIDDEN, component: { template: '<div>403</div>' } },
    ],
  })
  await router.push(path)
  await router.isReady()
  if (role) useAuthStore(pinia).setSession(makeSession(role))
  const wrapper = mount(AppShell, {
    global: { plugins: [pinia, router] },
    slots: { default: '<p data-testid="page-content">页面内容</p>' },
  })
  await flushPromises()
  return { wrapper, router, auth: useAuthStore(pinia) }
}

describe('全站菜单栏', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('学员侧显示学员菜单与当前选中态，不出现管理入口', async () => {
    const { wrapper } = await mountShell(ROUTES.STUDENT_PRACTICE, ROLE_STUDENT)

    expect(wrapper.get('[data-testid="shell-area"]').text()).toBe('学员空间')
    expect(wrapper.get('[data-testid="shell-nickname"]').text()).toBe('小明')
    const navLabels = wrapper.findAll('[data-testid="shell-nav"] a').map((link) => link.text())
    expect(navLabels).toEqual(['真题模拟', '背单词', '历史成绩', '我的账号'])
    const practiceMenu = wrapper.get('[data-testid="shell-menu-/app/practice"]')
    expect(practiceMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.find('[data-testid="shell-menu-/admin/students"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="page-content"]').exists()).toBe(true)
  })

  it('管理员侧显示管理菜单，详情页高亮所属菜单', async () => {
    const { wrapper } = await mountShell('/admin/practice/abc', ROLE_ADMIN)

    expect(wrapper.get('[data-testid="shell-area"]').text()).toBe('管理后台')
    const navLabels = wrapper.findAll('[data-testid="shell-nav"] a').map((link) => link.text())
    expect(navLabels).toEqual(['学员管理', '单组练习', '试卷管理', '词库管理', '接口文档'])
    const practiceMenu = wrapper.get('[data-testid="shell-menu-/admin/practice"]')
    expect(practiceMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.find('[data-testid="shell-menu-/app/practice"]').exists()).toBe(false)
  })

  it('未登录访问公开接口文档时只显示站点名与登录入口', async () => {
    const { wrapper } = await mountShell(ROUTES.API_DOCS, null)

    expect(wrapper.get('[data-testid="shell-brand"]').text()).toBe('岸上雅思')
    expect(wrapper.find('[data-testid="shell-nav"] a').exists()).toBe(false)
    expect(wrapper.find('[data-testid="shell-logout"]').exists()).toBe(false)
    expect(wrapper.get('.app-shell__login').text()).toBe('登录')
  })

  it('对外首页与登录页不套菜单栏', async () => {
    const landing = await mountShell(ROUTES.ROOT, null)
    expect(landing.wrapper.find('.app-shell').exists()).toBe(false)
    expect(landing.wrapper.find('[data-testid="page-content"]').exists()).toBe(true)

    const login = await mountShell(ROUTES.LOGIN, null)
    expect(login.wrapper.find('.app-shell').exists()).toBe(false)
  })

  it('移动端点开菜单抽屉后点击菜单项自动收起', async () => {
    const { wrapper } = await mountShell(ROUTES.STUDENT_HOME, ROLE_STUDENT)

    expect(wrapper.find('[data-testid="shell-drawer"]').exists()).toBe(false)
    await wrapper.get('[data-testid="shell-menu-toggle"]').trigger('click')
    expect(wrapper.find('[data-testid="shell-drawer"]').exists()).toBe(true)
    await wrapper.get('[data-testid="shell-drawer"] a[href="/app/practice"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="shell-drawer"]').exists()).toBe(false)
  })

  it('退出登录调用后端并回到登录页', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ status: 204 }))
    const { wrapper, router, auth } = await mountShell(ROUTES.STUDENT_HOME, ROLE_STUDENT)

    await wrapper.get('[data-testid="shell-logout"]').trigger('click')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/v1/auth/logout')
    expect(auth.isAuthenticated).toBe(false)
    expect(router.currentRoute.value.path).toBe(ROUTES.LOGIN)
  })
})
