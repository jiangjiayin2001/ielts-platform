import { afterEach, describe, expect, it, vi } from 'vitest'

import { authApi } from '../api/auth'
import { ApiClientError, setAuthHooks, type AuthHooks } from '../api/http'
import { ERROR_CODES } from '../constants/errorCodes'
import {
  errorEnvelope,
  makeTokens,
  makeUser,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

function setupHooks(overrides: Partial<AuthHooks> = {}) {
  const hooks: AuthHooks = {
    getAccessToken: () => 'expired-access-token',
    getRefreshToken: () => 'valid-refresh-token',
    onTokensRefreshed: vi.fn(),
    onSessionExpired: vi.fn(),
    ...overrides,
  }
  setAuthHooks(hooks)
  return hooks
}

describe('http 401 拦截与自动刷新', () => {
  afterEach(() => {
    setAuthHooks(null)
    vi.unstubAllGlobals()
  })

  it('401 时自动用 refreshToken 换一次令牌并重试原请求', async () => {
    const hooks = setupHooks()
    let accessTokenAfterRefresh = ''
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      const authHeader = (init?.headers as Record<string, string> | undefined)?.Authorization
      if (url.includes('/v1/auth/refresh')) {
        return mockResponse({ body: successEnvelope(makeTokens('2')) })
      }
      if (authHeader !== 'Bearer access-token-2') {
        return mockResponse({ status: 401, body: errorEnvelope(ERROR_CODES.TOKEN_EXPIRED) })
      }
      accessTokenAfterRefresh = authHeader
      return mockResponse({ body: successEnvelope({ user: makeUser() }) })
    })

    const data = await authApi.me()

    expect(data.user.displayName).toBe('小明')
    expect(accessTokenAfterRefresh).toBe('Bearer access-token-2')
    expect(hooks.onTokensRefreshed).toHaveBeenCalledWith(makeTokens('2'))
    expect(hooks.onSessionExpired).not.toHaveBeenCalled()
    expect(fetchMock).toHaveBeenCalledTimes(3)
  })

  it('refresh 也失败时触发 onSessionExpired 并抛出归一化错误', async () => {
    const hooks = setupHooks()
    stubFetch(async (input) =>
      String(input).includes('/v1/auth/refresh')
        ? mockResponse({ status: 401, body: errorEnvelope(ERROR_CODES.TOKEN_REVOKED) })
        : mockResponse({ status: 401, body: errorEnvelope(ERROR_CODES.TOKEN_EXPIRED) }),
    )

    await expect(authApi.me()).rejects.toBeInstanceOf(ApiClientError)
    expect(hooks.onSessionExpired).toHaveBeenCalledTimes(1)
    expect(hooks.onTokensRefreshed).not.toHaveBeenCalled()
  })

  it('每个请求都带 X-Request-Id 请求头', async () => {
    setupHooks()
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ user: makeUser() }) }),
    )

    await authApi.me()
    const headers = fetchMock.mock.calls[0][1]?.headers as Record<string, string>
    expect(headers['X-Request-Id']).toMatch(/^[A-Za-z0-9._:-]+$/)
  })
})
