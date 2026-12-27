import { API_BASE_URL, API_TIMEOUT_MS } from '../constants/config'
import {
  ERROR_CODES,
  formatErrorMessage,
  isClientErrorCode,
  type ClientErrorCode,
} from '../constants/errorCodes'
import type { ApiEnvelope, ApiErrorDetail, AuthTokens, ErrorEnvelope } from './types'

export interface ApiClientErrorOptions {
  code: ClientErrorCode
  status: number
  details?: ApiErrorDetail[]
  traceId?: string
  retryAfterSeconds?: number
}

/** 归一化后的前端错误对象；message 一律来自 errorCodes 中文映射，不展示后端原始 message。 */
export class ApiClientError extends Error {
  readonly code: ClientErrorCode
  readonly status: number
  readonly details: ApiErrorDetail[]
  readonly traceId?: string
  readonly retryAfterSeconds?: number
  readonly isNetworkError: boolean

  constructor(options: ApiClientErrorOptions) {
    super(
      formatErrorMessage(options.code, {
        retryAfterSeconds: options.retryAfterSeconds,
        traceId: options.traceId,
      }),
    )
    this.name = 'ApiClientError'
    this.code = options.code
    this.status = options.status
    this.details = options.details ?? []
    this.traceId = options.traceId
    this.retryAfterSeconds = options.retryAfterSeconds
    this.isNetworkError = options.code === ERROR_CODES.NETWORK_ERROR
  }
}

export interface AuthHooks {
  getAccessToken: () => string | null
  getRefreshToken: () => string | null
  onTokensRefreshed: (tokens: AuthTokens) => void
  onSessionExpired: () => void
}

let authHooks: AuthHooks | null = null

/** 由 main.ts 在 pinia/router 就绪后注入，避免 api 层反向依赖 store 与 router。 */
export function setAuthHooks(hooks: AuthHooks | null): void {
  authHooks = hooks
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  headers?: Record<string, string>
  signal?: AbortSignal
  /** 是否作为受保护请求处理（默认 true） */
  auth?: boolean
  /** 401 时是否跳过自动刷新（用于 refresh/login/register 自身） */
  skipAuthRefresh?: boolean
  /** 二进制响应（如 CSV 导出）跳过 JSON 解析 */
  responseType?: 'blob'
  /** 成功响应回调，用于读取 Content-Disposition 等响应头 */
  onResponse?: (response: Response) => void
}

function createRequestId(): string {
  const generated = globalThis.crypto?.randomUUID?.()
  if (generated) return generated
  return `web-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`
}

function parseRetryAfter(value: string | null): number | undefined {
  if (!value) return undefined
  const seconds = Number(value)
  return Number.isInteger(seconds) && seconds >= 1 ? seconds : undefined
}

export function fallbackCodeForStatus(status: number): ClientErrorCode {
  switch (status) {
    case 400:
      return ERROR_CODES.VALIDATION_ERROR
    case 401:
      return ERROR_CODES.UNAUTHORIZED
    case 403:
      return ERROR_CODES.FORBIDDEN
    case 404:
      return ERROR_CODES.NOT_FOUND
    case 405:
      return ERROR_CODES.METHOD_NOT_ALLOWED
    case 429:
      return ERROR_CODES.RATE_LIMITED
    case 500:
      return ERROR_CODES.INTERNAL_ERROR
    case 503:
      return ERROR_CODES.SERVICE_UNAVAILABLE
    default:
      return ERROR_CODES.UNKNOWN_ERROR
  }
}

function isErrorEnvelope(payload: unknown): payload is ErrorEnvelope {
  return (
    typeof payload === 'object' &&
    payload !== null &&
    'error' in payload &&
    typeof (payload as ErrorEnvelope).error === 'object' &&
    (payload as ErrorEnvelope).error !== null
  )
}

async function performRequest<T>(
  path: string,
  options: RequestOptions = {},
): Promise<ApiEnvelope<T>> {
  const url = `${API_BASE_URL}${path.startsWith('/') ? path : `/${path}`}`
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'X-Request-Id': createRequestId(),
    ...options.headers,
  }

  const token = options.auth === false ? null : (authHooks?.getAccessToken() ?? null)
  // 401 重试时显式传入的 Authorization 优先，避免被尚未同步的旧内存令牌覆盖。
  if (token && !headers.Authorization) {
    headers.Authorization = `Bearer ${token}`
  }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  const controller = new AbortController()
  const timeoutId = setTimeout(() => controller.abort(), API_TIMEOUT_MS)
  const onExternalAbort = () => controller.abort()
  if (options.signal) {
    if (options.signal.aborted) {
      controller.abort()
    } else {
      options.signal.addEventListener('abort', onExternalAbort, { once: true })
    }
  }

  let response: Response
  try {
    response = await fetch(url, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: controller.signal,
      credentials: 'same-origin',
    })
  } catch {
    throw new ApiClientError({ code: ERROR_CODES.NETWORK_ERROR, status: 0 })
  } finally {
    clearTimeout(timeoutId)
    options.signal?.removeEventListener('abort', onExternalAbort)
  }

  const traceId = response.headers.get('X-Trace-Id') ?? undefined
  const retryAfterSeconds = parseRetryAfter(response.headers.get('Retry-After'))

  if (!response.ok) {
    let payload: unknown
    try {
      const text = await response.text()
      payload = text ? JSON.parse(text) : undefined
    } catch {
      payload = undefined
    }
    const body = isErrorEnvelope(payload) ? payload.error : undefined
    const code = isClientErrorCode(body?.code) ? body.code : fallbackCodeForStatus(response.status)
    throw new ApiClientError({
      code,
      status: response.status,
      details: Array.isArray(body?.details) ? body.details : [],
      traceId: body?.traceId ?? traceId,
      retryAfterSeconds,
    })
  }

  options.onResponse?.(response)

  if (options.responseType === 'blob') {
    return { data: (await response.blob()) as T, meta: { traceId: traceId ?? '' } }
  }

  let payload: unknown
  try {
    const text = await response.text()
    payload = text ? JSON.parse(text) : undefined
  } catch {
    payload = undefined
  }

  if (response.status === 204 || payload === undefined) {
    return { data: undefined as T, meta: { traceId: traceId ?? '' } }
  }

  return payload as ApiEnvelope<T>
}

/** 合并并发 401 的刷新请求，避免重复轮换 refresh token 触发整族撤销。 */
let inFlightRefresh: Promise<string> | null = null

function refreshAccessTokenOnce(): Promise<string> {
  if (inFlightRefresh) return inFlightRefresh

  const hooks = authHooks
  const refreshToken = hooks?.getRefreshToken() ?? null
  if (!hooks || !refreshToken) {
    hooks?.onSessionExpired()
    return Promise.reject(new ApiClientError({ code: ERROR_CODES.UNAUTHORIZED, status: 401 }))
  }

  inFlightRefresh = (async () => {
    try {
      const envelope = await performRequest<AuthTokens>('/v1/auth/refresh', {
        method: 'POST',
        body: { refreshToken },
        auth: false,
        skipAuthRefresh: true,
      })
      hooks.onTokensRefreshed(envelope.data)
      return envelope.data.accessToken
    } catch (error) {
      hooks.onSessionExpired()
      throw error
    } finally {
      inFlightRefresh = null
    }
  })()

  return inFlightRefresh
}

/** 统一请求入口：JSON、超时、X-Request-Id、错误归一化与 401 自动刷新重试一次。 */
export async function request<T>(
  path: string,
  options: RequestOptions = {},
): Promise<ApiEnvelope<T>> {
  try {
    return await performRequest<T>(path, options)
  } catch (error) {
    const canRefresh =
      error instanceof ApiClientError &&
      error.status === 401 &&
      options.auth !== false &&
      options.skipAuthRefresh !== true

    if (!canRefresh) throw error

    // refresh 失败时 refreshAccessTokenOnce 会触发 onSessionExpired（清空会话并跳 /login）。
    const accessToken = await refreshAccessTokenOnce()
    return performRequest<T>(path, {
      ...options,
      headers: { ...options.headers, Authorization: `Bearer ${accessToken}` },
    })
  }
}
