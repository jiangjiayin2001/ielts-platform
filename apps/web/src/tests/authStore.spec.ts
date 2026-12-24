import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiClientError, setAuthHooks } from '../api/http'
import { ERROR_CODES, ERROR_MESSAGES } from '../constants/errorCodes'
import { ROLE_STUDENT } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import {
  errorEnvelope,
  makeSession,
  makeTokens,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

const REFRESH_KEY = 'ielts.refreshToken'

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    setAuthHooks(null)
    window.localStorage.clear()
  })

  afterEach(() => {
    setAuthHooks(null)
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('登录成功：写入内存 accessToken 与 localStorage refreshToken', async () => {
    const session = makeSession(ROLE_STUDENT)
    const fetchMock = stubFetch(async () => mockResponse({ body: successEnvelope(session) }))

    const auth = useAuthStore()
    const result = await auth.login({ email: 'learner@example.com', password: 'Ielts2026!' })

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0]
    expect(String(url)).toContain('/v1/auth/login')
    expect(init?.method).toBe('POST')
    expect(result.user.displayName).toBe('小明')
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.accessToken).toBe('access-token-1')
    expect(auth.role).toBe(ROLE_STUDENT)
    expect(auth.isAdmin).toBe(false)
    expect(auth.refreshToken).toBe('refresh-token-1')
    expect(window.localStorage.getItem(REFRESH_KEY)).toBe('refresh-token-1')
  })

  it('登录失败：抛出归一化中文错误，不展示后端英文 message，且不建立会话', async () => {
    stubFetch(async () =>
      mockResponse({ status: 401, body: errorEnvelope(ERROR_CODES.INVALID_CREDENTIALS) }),
    )

    const auth = useAuthStore()
    await expect(
      auth.login({ email: 'learner@example.com', password: 'wrong-password' }),
    ).rejects.toMatchObject({
      code: ERROR_CODES.INVALID_CREDENTIALS,
      message: ERROR_MESSAGES.INVALID_CREDENTIALS,
    })

    try {
      await auth.login({ email: 'learner@example.com', password: 'wrong-password' })
    } catch (error) {
      expect(error).toBeInstanceOf(ApiClientError)
      expect((error as ApiClientError).message).not.toContain('Sensitive English')
    }

    expect(auth.isAuthenticated).toBe(false)
    expect(auth.accessToken).toBeNull()
    expect(window.localStorage.getItem(REFRESH_KEY)).toBeNull()
  })

  it('限流错误：使用 Retry-After 生成中文提示', async () => {
    stubFetch(async () =>
      mockResponse({
        status: 429,
        body: errorEnvelope(ERROR_CODES.RATE_LIMITED),
        headers: { 'Retry-After': '30' },
      }),
    )

    const auth = useAuthStore()
    await expect(
      auth.login({ email: 'learner@example.com', password: 'Ielts2026!' }),
    ).rejects.toMatchObject({ message: '尝试过于频繁，请 30 秒后重试' })
  })

  it('刷新成功：轮换 accessToken 与 refreshToken 并同步 localStorage', async () => {
    const tokens = makeTokens('2')
    const fetchMock = stubFetch(async () => mockResponse({ body: successEnvelope(tokens) }))

    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    const ok = await auth.refresh()

    expect(ok).toBe(true)
    expect(fetchMock.mock.calls[0][0]).toContain('/v1/auth/refresh')
    expect(auth.accessToken).toBe('access-token-2')
    expect(auth.refreshToken).toBe('refresh-token-2')
    expect(window.localStorage.getItem(REFRESH_KEY)).toBe('refresh-token-2')
  })

  it('刷新失败：清空内存与 localStorage 会话', async () => {
    stubFetch(async () =>
      mockResponse({ status: 401, body: errorEnvelope(ERROR_CODES.TOKEN_REVOKED) }),
    )

    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    await expect(auth.refresh()).rejects.toMatchObject({ code: ERROR_CODES.TOKEN_REVOKED })

    expect(auth.isAuthenticated).toBe(false)
    expect(auth.accessToken).toBeNull()
    expect(auth.refreshToken).toBeNull()
    expect(window.localStorage.getItem(REFRESH_KEY)).toBeNull()
  })

  it('登出：服务端失败也清理本地会话', async () => {
    stubFetch(async () =>
      mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) }),
    )

    const auth = useAuthStore()
    auth.setSession(makeSession(ROLE_STUDENT))
    await auth.logout()

    expect(auth.isAuthenticated).toBe(false)
    expect(window.localStorage.getItem(REFRESH_KEY)).toBeNull()
  })
})
