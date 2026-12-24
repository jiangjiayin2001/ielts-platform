import { request } from './http'
import type {
  AuthSession,
  AuthTokens,
  LoginRequest,
  LogoutRequest,
  MeResponse,
  RefreshRequest,
  RegisterRequest,
} from './types'

const PUBLIC_OPTIONS = { auth: false, skipAuthRefresh: true } as const

/** 五个认证/个人空间接口，路径与字段严格对齐 contracts/openapi/platform.yaml。 */
export const authApi = {
  async register(payload: RegisterRequest): Promise<AuthSession> {
    const envelope = await request<AuthSession>('/v1/auth/register', {
      method: 'POST',
      body: payload,
      ...PUBLIC_OPTIONS,
    })
    return envelope.data
  },

  async login(payload: LoginRequest): Promise<AuthSession> {
    const envelope = await request<AuthSession>('/v1/auth/login', {
      method: 'POST',
      body: payload,
      ...PUBLIC_OPTIONS,
    })
    return envelope.data
  },

  async refresh(payload: RefreshRequest): Promise<AuthTokens> {
    const envelope = await request<AuthTokens>('/v1/auth/refresh', {
      method: 'POST',
      body: payload,
      ...PUBLIC_OPTIONS,
    })
    return envelope.data
  },

  async logout(payload: LogoutRequest): Promise<void> {
    await request<void>('/v1/auth/logout', {
      method: 'POST',
      body: payload,
    })
  },

  async me(): Promise<MeResponse> {
    const envelope = await request<MeResponse>('/v1/me', { method: 'GET' })
    return envelope.data
  },
}
