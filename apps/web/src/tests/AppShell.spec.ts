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
      { path: ROUTES.STUDENT_GOALS, component: { template: '<div>goals</div>' } },
      { path: ROUTES.STUDENT_PRACTICE, component: { template: '<div>practice</div>' } },
      { path: ROUTES.STUDENT_DRILLS, component: { template: '<div>drills</div>' } },
      { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div>vocabulary</div>' } },
      {
        path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK,
        component: { template: '<div>notebook</div>' },
      },
      {
        path: ROUTES.STUDENT_WRITING_REVIEWS,
        component: { template: '<div>writing reviews</div>' },
      },
      {
        path: `${ROUTES.STUDENT_WRITING_REVIEWS}/:id`,
        component: { template: '<div>writing review detail</div>' },
      },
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
      { path: ROUTES.ADMIN_QUESTION_SETS, component: { template: '<div>question sets</div>' } },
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
    expect(navLabels).toEqual([
      '仪表盘',
      '真题模拟',
      '题型精练',
      '背单词',
      '生词本',
      '写作批改',
      '学习目标',
      '我的账号',
    ])
    const practiceMenu = wrapper.get('[data-testid="shell-menu-/app/practice"]')
    expect(practiceMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.get('[data-testid="shell-menu-/app/drills"]').attributes('href')).toBe(
      ROUTES.STUDENT_DRILLS,
    )
    expect(wrapper.findAll('[data-testid="shell-menu-/app/practice/history"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-menu-/admin/students"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="page-content"]').length).toBe(1)
  })

  it('学员菜单包含学习目标入口并指向 /app/goals', async () => {
    const { wrapper } = await mountShell(ROUTES.STUDENT_GOALS, ROLE_STUDENT)

    const goalsMenu = wrapper.get('[data-testid="shell-menu-/app/goals"]')
    expect(goalsMenu.text()).toBe('学习目标')
    expect(goalsMenu.attributes('href')).toBe(ROUTES.STUDENT_GOALS)
    expect(goalsMenu.attributes('aria-current')).toBe('page')
    const dashboardMenu = wrapper.get('[data-testid="shell-menu-/app"]')
    expect(dashboardMenu.text()).toBe('仪表盘')
    expect(dashboardMenu.attributes('aria-current')).toBeUndefined()
  })

  it('管理员侧显示管理菜单，详情页高亮所属菜单', async () => {
    const { wrapper } = await mountShell('/admin/question-sets', ROLE_ADMIN)

    expect(wrapper.get('[data-testid="shell-area"]').text()).toBe('管理后台')
    const navLabels = wrapper.findAll('[data-testid="shell-nav"] a').map((link) => link.text())
    expect(navLabels).toEqual(['学员管理', '试卷管理', '题库管理', '词库管理', '接口文档'])
    expect(wrapper.get('[data-testid="shell-menu-/admin/question-sets"]').attributes('href')).toBe(
      ROUTES.ADMIN_QUESTION_SETS,
    )
    const questionSetsMenu = wrapper.get('[data-testid="shell-menu-/admin/question-sets"]')
    expect(questionSetsMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.findAll('[data-testid="shell-menu-/app/practice"]').length).toBe(0)
  })

  it('未登录访问公开接口文档时只显示站点名与登录入口', async () => {
    const { wrapper } = await mountShell(ROUTES.API_DOCS, null)

    expect(wrapper.get('[data-testid="shell-brand"]').text()).toBe('岸上雅思')
    expect(wrapper.findAll('[data-testid="shell-nav"] a').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-logout"]').length).toBe(0)
    expect(wrapper.get('.app-shell__login').text()).toBe('登录')
  })

  it('对外首页与登录页不套菜单栏', async () => {
    const landing = await mountShell(ROUTES.ROOT, null)
    expect(landing.wrapper.findAll('.app-shell').length).toBe(0)
    expect(landing.wrapper.findAll('[data-testid="page-content"]').length).toBe(1)

    const login = await mountShell(ROUTES.LOGIN, null)
    expect(login.wrapper.findAll('.app-shell').length).toBe(0)
  })

  it('移动端点开菜单抽屉后点击菜单项自动收起', async () => {
    const { wrapper } = await mountShell(ROUTES.STUDENT_HOME, ROLE_STUDENT)

    expect(wrapper.findAll('[data-testid="shell-drawer"]').length).toBe(0)
    await wrapper.get('[data-testid="shell-menu-toggle"]').trigger('click')
    expect(wrapper.findAll('[data-testid="shell-drawer"]').length).toBe(1)
    await wrapper.get('[data-testid="shell-drawer"] a[href="/app/practice"]').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('[data-testid="shell-drawer"]').length).toBe(0)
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
