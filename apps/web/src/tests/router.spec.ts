import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

import { ROUTES } from '../constants/routes'
import { ROLE_ADMIN, ROLE_STUDENT, type UserRole } from '../constants/roles'
import { createAppRouter } from '../router'
import { useAuthStore } from '../stores/auth'
import ForbiddenView from '../views/ForbiddenView.vue'
import { makeSession } from './helpers/mockFetch'

describe('路由守卫', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('未登录访问 /app 时跳转 /login 并携带 redirect 原路径', async () => {
    const router = createAppRouter(createMemoryHistory())
    await router.push(ROUTES.STUDENT_HOME)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.LOGIN)
    expect(router.currentRoute.value.query.redirect).toBe(ROUTES.STUDENT_HOME)
  })

  it('未登录访问 /admin 时跳转 /login?redirect=/admin', async () => {
    const router = createAppRouter(createMemoryHistory())
    await router.push(ROUTES.ADMIN_HOME)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.LOGIN)
    expect(router.currentRoute.value.query.redirect).toBe(ROUTES.ADMIN_HOME)
  })

  it('已登录访问 /login 或 /register 时跳转角色首页', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.LOGIN)
    await router.isReady()
    expect(router.currentRoute.value.path).toBe(ROUTES.STUDENT_HOME)

    await router.push(ROUTES.REGISTER)
    expect(router.currentRoute.value.path).toBe(ROUTES.STUDENT_HOME)
  })

  it('STUDENT 访问 /admin 被拦截到无权限页，ADMIN 可正常进入', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.ADMIN_HOME)
    await router.isReady()
    expect(router.currentRoute.value.path).toBe(ROUTES.FORBIDDEN)
    expect(router.currentRoute.value.query.required).toBe(ROLE_ADMIN)

    auth.setSession(makeSession(ROLE_ADMIN))
    await router.push(ROUTES.ADMIN_HOME)
    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_HOME)
  })

  it('ADMIN 访问学员页被拦截到 /403，不会渲染练习页内容', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_ADMIN))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.STUDENT_PRACTICE)
    await router.isReady()
    expect(router.currentRoute.value.path).toBe(ROUTES.FORBIDDEN)
    expect(router.currentRoute.value.query.required).toBe(ROLE_STUDENT)

    await router.push(ROUTES.STUDENT_HOME)
    expect(router.currentRoute.value.path).toBe(ROUTES.FORBIDDEN)
    expect(router.currentRoute.value.query.required).toBe(ROLE_STUDENT)

    await router.push(ROUTES.STUDENT_PRACTICE_HISTORY)
    expect(router.currentRoute.value.path).toBe(ROUTES.FORBIDDEN)
    expect(router.currentRoute.value.query.required).toBe(ROLE_STUDENT)
  })

  it('无权限页按角色区分文案与返回按钮', async () => {
    async function mountForbidden(required: UserRole | null, role: UserRole) {
      const pinia = createPinia()
      setActivePinia(pinia)
      const router = createAppRouter(createMemoryHistory())
      useAuthStore(pinia).setSession(makeSession(role))
      await router.push(
        required ? { path: ROUTES.FORBIDDEN, query: { required } } : { path: ROUTES.FORBIDDEN },
      )
      await router.isReady()
      const wrapper = mount(ForbiddenView, { global: { plugins: [pinia, router] } })
      await flushPromises()
      return wrapper
    }

    const studentBlocked = await mountForbidden(ROLE_ADMIN, ROLE_STUDENT)
    expect(studentBlocked.text()).toContain('这是管理功能，你的账号是学员')
    expect(studentBlocked.get('a').text()).toBe('回到我的练习')
    expect(studentBlocked.get('a').attributes('href')).toBe(ROUTES.STUDENT_PRACTICE)

    const adminBlocked = await mountForbidden(ROLE_STUDENT, ROLE_ADMIN)
    expect(adminBlocked.text()).toContain('这是学员功能，你的账号是管理员')
    expect(adminBlocked.get('a').text()).toBe('回到管理后台')
    expect(adminBlocked.get('a').attributes('href')).toBe(ROUTES.ADMIN_HOME)

    const generic = await mountForbidden(null, ROLE_STUDENT)
    expect(generic.text()).toContain('当前账号无权访问该页面')
    expect(generic.get('a').text()).toBe('返回首页')
  })
})
