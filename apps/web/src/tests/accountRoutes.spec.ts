import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

import { ROUTES } from '../constants/routes'
import { ROLE_ADMIN } from '../constants/roles'
import { createAppRouter } from '../router'
import { useAuthStore } from '../stores/auth'
import { makeSession } from './helpers/mockFetch'

async function resolvePath(target: string): Promise<string> {
  const router = createAppRouter(createMemoryHistory())
  await router.push(target)
  await router.isReady()
  return router.currentRoute.value.path
}

describe('强制改密与账号管理路由守卫', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('mustChangePassword = true 时访问 /admin/accounts 等页面都被重定向到 /change-password', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_ADMIN, true))

    expect(await resolvePath(ROUTES.ADMIN_ACCOUNTS)).toBe(ROUTES.CHANGE_PASSWORD)
    expect(await resolvePath(ROUTES.OPS_HOME)).toBe(ROUTES.CHANGE_PASSWORD)
    expect(await resolvePath(ROUTES.STUDENT_HOME)).toBe(ROUTES.CHANGE_PASSWORD)
    expect(await resolvePath(ROUTES.LOGIN)).toBe(ROUTES.CHANGE_PASSWORD)
  })

  it('mustChangePassword = false 时可正常进入 /admin/accounts', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_ADMIN, false))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.ADMIN_ACCOUNTS)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.ADMIN_ACCOUNTS)
    expect(router.currentRoute.value.name).toBe('admin-accounts')
    expect(router.currentRoute.value.meta.title).toBe('账号管理')
  })
})
