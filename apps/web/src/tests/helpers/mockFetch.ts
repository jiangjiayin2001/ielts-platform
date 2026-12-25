import { vi } from 'vitest'

import type { ApiEnvelope, AuthSession, AuthTokens, MeUser } from '../../api/types'
import { ROLE_ADMIN, ROLE_STUDENT } from '../../constants/roles'

export interface MockResponseInit {
  status?: number
  body?: unknown
  headers?: Record<string, string>
}

export function mockResponse({
  status = 200,
  body,
  headers = {},
}: MockResponseInit = {}): Response {
  const text = body === undefined ? '' : JSON.stringify(body)
  // Response 规范不允许 204/205/304 带 body（哪怕是空字符串），否则构造直接抛错。
  const payload = status === 204 || status === 205 || status === 304 ? null : text
  return new Response(payload, {
    status,
    headers: { 'Content-Type': 'application/json', ...headers },
  })
}

export function successEnvelope<T>(
  data: T,
  traceId = 'b3b8f63f9c4e4a12a8d72f8e75a59f31',
): ApiEnvelope<T> {
  return { data, meta: { traceId } }
}

export function errorEnvelope(code: string, details: Record<string, unknown>[] = []) {
  return {
    error: {
      code,
      message: 'Sensitive English backend message that must never be shown',
      details,
      traceId: 'b3b8f63f9c4e4a12a8d72f8e75a59f31',
    },
  }
}

export function makeUser(role: typeof ROLE_STUDENT | typeof ROLE_ADMIN = ROLE_STUDENT): MeUser {
  return {
    id: '7f2c9e18-3b5a-4d6f-9c21-0a8e5b1d4f33',
    email: 'learner@example.com',
    displayName: '小明',
    status: 'ACTIVE',
    role,
    timezone: 'Asia/Shanghai',
    locale: 'zh-CN',
    createdAt: '2026-12-24T08:00:00Z',
  }
}

export function makeSession(
  role: typeof ROLE_STUDENT | typeof ROLE_ADMIN = ROLE_STUDENT,
): AuthSession {
  return {
    user: makeUser(role),
    accessToken: 'access-token-1',
    accessTokenExpiresIn: 900,
    refreshToken: 'refresh-token-1',
    refreshTokenExpiresAt: '2027-01-23T08:00:00Z',
  }
}

export function makeTokens(suffix = '2'): AuthTokens {
  return {
    accessToken: `access-token-${suffix}`,
    accessTokenExpiresIn: 900,
    refreshToken: `refresh-token-${suffix}`,
    refreshTokenExpiresAt: '2027-01-23T08:15:00Z',
  }
}

export function stubFetch(
  implementation: (input: RequestInfo | URL, init?: RequestInit) => Promise<Response>,
) {
  const fn = vi.fn(implementation)
  vi.stubGlobal('fetch', fn)
  return fn
}
