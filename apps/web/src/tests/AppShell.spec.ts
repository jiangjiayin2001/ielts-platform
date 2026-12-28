import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import AppShell from '../components/AppShell.vue'
import { ROUTES } from '../constants/routes'
import { ROLE_ADMIN, ROLE_OPS, ROLE_STUDENT, type UserRole } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import { makeSession, mockResponse, stubFetch } from './helpers/mockFetch'

async function mountShell(path: string, role: UserRole | null) {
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
        name: 'student-practice-history',
      },
      { path: ROUTES.ADMIN_HOME, component: { template: '<div>admin home</div>' } },
      { path: ROUTES.ADMIN_ACCOUNTS, component: { template: '<div>admin accounts</div>' } },
      { path: ROUTES.CHANGE_PASSWORD, component: { template: '<div>change password</div>' } },
      { path: ROUTES.ADMIN_STUDENTS, component: { template: '<div>students</div>' } },
      { path: `${ROUTES.ADMIN_STUDENTS}/:id`, component: { template: '<div>student</div>' } },
      { path: ROUTES.ADMIN_PRACTICE, component: { template: '<div>admin practice</div>' } },
      { path: `${ROUTES.ADMIN_PRACTICE}/:id`, component: { template: '<div>set</div>' } },
      { path: ROUTES.ADMIN_PAPERS, component: { template: '<div>admin papers</div>' } },
      { path: `${ROUTES.ADMIN_PAPERS}/:id`, component: { template: '<div>paper</div>' } },
      { path: ROUTES.ADMIN_QUESTION_SETS, component: { template: '<div>question sets</div>' } },
      {
        path: ROUTES.ADMIN_CONTENT,
        name: 'admin-content',
        component: { template: '<div>admin content</div>' },
      },
      { path: ROUTES.ADMIN_VOCABULARY, component: { template: '<div>admin vocabulary</div>' } },
      { path: ROUTES.ADMIN_ASSETS, component: { template: '<div>admin assets</div>' } },
      { path: ROUTES.OPS_HOME, component: { template: '<div>ops overview</div>' } },
      { path: ROUTES.OPS_EVENTS, component: { template: '<div>ops events</div>' } },
      { path: ROUTES.OPS_HEALTH, component: { template: '<div>ops health</div>' } },
      { path: ROUTES.OPS_API_DOCS, component: { template: '<div>ops docs</div>' } },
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

describe('全站左侧栏菜单', () => {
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
    expect(navLabels).toEqual(['我的', '真题模拟', '题型精练', '背单词', '生词本', '写作批改'])
    expect(navLabels).not.toContain('仪表盘')
    expect(navLabels).not.toContain('我的账号')
    const practiceMenu = wrapper.get('[data-testid="shell-menu-/app/practice"]')
    expect(practiceMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.get('[data-testid="shell-menu-/app/drills"]').attributes('href')).toBe(
      ROUTES.STUDENT_DRILLS,
    )
    expect(wrapper.findAll('[data-testid="shell-menu-/app/goals"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-menu-/app/practice/history"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-menu-/admin/students"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="page-content"]').length).toBe(1)
  })

  it('学员菜单第一项是我的并指向 /app；/app/goals 仍可访问但不在菜单里', async () => {
    const home = await mountShell(ROUTES.STUDENT_HOME, ROLE_STUDENT)
    const homeLabels = home.wrapper
      .findAll('[data-testid="shell-nav"] a')
      .map((link) => link.text())
    expect(homeLabels[0]).toBe('我的')
    const myMenu = home.wrapper.get('[data-testid="shell-menu-/app"]')
    expect(myMenu.attributes('href')).toBe(ROUTES.STUDENT_HOME)
    expect(myMenu.attributes('aria-current')).toBe('page')

    const goals = await mountShell(ROUTES.STUDENT_GOALS, ROLE_STUDENT)
    expect(goals.wrapper.findAll('[data-testid="shell-menu-/app/goals"]').length).toBe(0)
    expect(goals.wrapper.get('[data-testid="shell-menu-/app"]').attributes('aria-current')).toBe(
      'page',
    )
  })

  it('管理员侧只保留一个「题库与试卷」入口，不再有试卷管理/题库管理菜单', async () => {
    const { wrapper } = await mountShell(ROUTES.ADMIN_CONTENT, ROLE_ADMIN)

    expect(wrapper.get('[data-testid="shell-area"]').text()).toBe('管理后台')
    const navLabels = wrapper.findAll('[data-testid="shell-nav"] a').map((link) => link.text())
    expect(navLabels).toEqual(['总览', '学员管理', '账号管理', '题库与试卷', '词库管理', '素材库'])
    expect(navLabels).not.toContain('接口文档')
    expect(navLabels).not.toContain('试卷管理')
    expect(navLabels).not.toContain('题库管理')
    expect(wrapper.findAll('[data-testid="shell-menu-/docs"]').length).toBe(0)
    expect(wrapper.get('[data-testid="shell-menu-/admin"]').attributes('href')).toBe(
      ROUTES.ADMIN_HOME,
    )
    const contentMenu = wrapper.get(`[data-testid="shell-menu-${ROUTES.ADMIN_CONTENT}"]`)
    expect(contentMenu.attributes('href')).toBe(ROUTES.ADMIN_CONTENT)
    expect(contentMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.findAll('[data-testid="shell-menu-/admin/papers"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-menu-/admin/question-sets"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-menu-/app/practice"]').length).toBe(0)
  })

  it('运维角色显示运维菜单与选中态，不出现管理或学员入口', async () => {
    const { wrapper } = await mountShell(ROUTES.OPS_EVENTS, ROLE_OPS)

    expect(wrapper.get('[data-testid="shell-area"]').text()).toBe('运维中心')
    const navLabels = wrapper.findAll('[data-testid="shell-nav"] a').map((link) => link.text())
    expect(navLabels).toEqual([
      '监控总览',
      '消息流',
      '系统健康',
      '系统与容量',
      '审计日志',
      '接口文档',
    ])
    expect(wrapper.get('[data-testid="shell-menu-/ops"]').attributes('href')).toBe(ROUTES.OPS_HOME)
    expect(wrapper.get('[data-testid="shell-menu-/ops/events"]').attributes('aria-current')).toBe(
      'page',
    )
    expect(wrapper.get('[data-testid="shell-menu-/ops/health"]').attributes('href')).toBe(
      ROUTES.OPS_HEALTH,
    )
    expect(wrapper.get('[data-testid="shell-menu-/ops/api-docs"]').attributes('href')).toBe(
      ROUTES.OPS_API_DOCS,
    )
    expect(wrapper.findAll('[data-testid="shell-menu-/admin/students"]').length).toBe(0)
    expect(wrapper.findAll('[data-testid="shell-menu-/app/practice"]').length).toBe(0)
  })

  it('未登录时不显示菜单项，只显示站点名与登录入口', async () => {
    const { wrapper } = await mountShell(ROUTES.STUDENT_HOME, null)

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

  it('移动端点击汉堡后侧栏抽屉滑出，点击菜单项自动收起', async () => {
    const { wrapper } = await mountShell(ROUTES.STUDENT_HOME, ROLE_STUDENT)

    const drawer = wrapper.get('[data-testid="shell-drawer"]')
    expect(drawer.classes()).not.toContain('app-shell__sidebar--open')
    const toggle = wrapper.get('[data-testid="shell-menu-toggle"]')
    expect(toggle.attributes('aria-expanded')).toBe('false')

    await toggle.trigger('click')
    expect(drawer.classes()).toContain('app-shell__sidebar--open')
    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect(wrapper.findAll('.app-shell__backdrop').length).toBe(1)

    await wrapper.get('[data-testid="shell-drawer"] a[href="/app/practice"]').trigger('click')
    await flushPromises()
    expect(drawer.classes()).not.toContain('app-shell__sidebar--open')
    expect(toggle.attributes('aria-expanded')).toBe('false')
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
