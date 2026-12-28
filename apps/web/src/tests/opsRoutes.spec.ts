import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

import { ROLE_OPS, ROLE_STUDENT } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { createAppRouter } from '../router'
import { useAuthStore } from '../stores/auth'
import { makeSession } from './helpers/mockFetch'

vi.mock('swagger-ui-dist', () => ({ default: { SwaggerUIBundle: () => undefined } }))
vi.mock('swagger-ui-dist/swagger-ui.css', () => ({}))

describe('运维端路由守卫', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('STUDENT 访问 /ops 被重定向到无权限页', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.OPS_HOME)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.FORBIDDEN)
    expect(router.currentRoute.value.query.required).toBe(ROLE_OPS)
  })

  it('OPS 访问 /ops/events 正常通过', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_OPS))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.OPS_EVENTS)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.OPS_EVENTS)
    expect(router.currentRoute.value.name).toBe('ops-events')
  })

  it('OPS 访问 /ops/system 与 /ops/audit 正常通过', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_OPS))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.OPS_SYSTEM)
    await router.isReady()
    expect(router.currentRoute.value.name).toBe('ops-system')

    await router.push(ROUTES.OPS_AUDIT)
    await router.isReady()
    expect(router.currentRoute.value.name).toBe('ops-audit')
  })

  it('/docs 重定向到 /ops/api-docs', async () => {
    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_OPS))
    const router = createAppRouter(createMemoryHistory())

    await router.push(ROUTES.API_DOCS)
    await router.isReady()

    expect(router.currentRoute.value.path).toBe(ROUTES.OPS_API_DOCS)
  })
})
