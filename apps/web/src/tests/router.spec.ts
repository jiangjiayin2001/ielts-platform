import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

import { ROUTES } from '../constants/routes'
import { ROLE_ADMIN, ROLE_STUDENT } from '../constants/roles'
import { createAppRouter } from '../router'
import { useAuthStore } from '../stores/auth'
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

    auth.setSession(makeSession(ROLE_ADMIN))
    await router.push(ROUTES.ADMIN_HOME)
    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_HOME)
  })
})
