import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

import { ROLE_ADMIN, ROLE_STUDENT } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { createAppRouter } from '../router'
import { useAuthStore } from '../stores/auth'
import { makeSession } from './helpers/mockFetch'

const STUDENT_ID = '7f2c9e18-3b5a-4d6f-9c21-0a8e5b1d4f33'

describe('管理员学员路由守卫', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('无权限页路由统一为 /403', () => {
    expect(ROUTES.FORBIDDEN).toBe('/403')
  })

  it('STUDENT 访问 /admin/students 与详情页均被导向 /403，ADMIN 可正常进入', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.ADMIN_STUDENTS)
    await router.isReady()
    expect(router.currentRoute.value.path).toBe('/403')
    expect(router.currentRoute.value.path).toBe(ROUTES.FORBIDDEN)

    await router.push(`${ROUTES.ADMIN_STUDENTS}/${STUDENT_ID}`)
    expect(router.currentRoute.value.path).toBe('/403')

    auth.setSession(makeSession(ROLE_ADMIN))
    await router.push(ROUTES.ADMIN_STUDENTS)
    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_STUDENTS)

    await router.push(`${ROUTES.ADMIN_STUDENTS}/${STUDENT_ID}`)
    expect(router.currentRoute.value.path).toBe(`${ROUTES.ADMIN_STUDENTS}/${STUDENT_ID}`)
  })

  it('未登录访问 /admin/students 跳转 /login 并携带 redirect', async () => {
    const router = createAppRouter(createMemoryHistory())
    await router.push(ROUTES.ADMIN_STUDENTS)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.LOGIN)
    expect(router.currentRoute.value.query.redirect).toBe(ROUTES.ADMIN_STUDENTS)
  })

  it('/admin/papers 重定向到 /admin/content?tab=papers', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_ADMIN))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.ADMIN_PAPERS)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_CONTENT)
    expect(router.currentRoute.value.query.tab).toBe('papers')
  })

  it('/admin/question-sets 重定向到 /admin/content?tab=bank', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_ADMIN))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.ADMIN_QUESTION_SETS)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_CONTENT)
    expect(router.currentRoute.value.query.tab).toBe('bank')
  })

  it('/admin/practice 重定向到 /admin/content?tab=bank', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_ADMIN))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.ADMIN_PRACTICE)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_CONTENT)
    expect(router.currentRoute.value.query.tab).toBe('bank')
  })
})
