import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { authApi } from '../api/auth'
import type {
  AuthSession,
  AuthTokens,
  LoginRequest,
  MeUser,
  RegisterRequest,
  UserSummary,
} from '../api/types'
import { isAdminRole, isUserRole, type UserRole } from '../constants/roles'

const REFRESH_TOKEN_STORAGE_KEY = 'ielts.refreshToken'
const MUST_CHANGE_PASSWORD_STORAGE_KEY = 'ielts.mustChangePassword'

/**
 * 令牌存储权衡：
 * - accessToken 只放内存（Pinia），页面刷新即消失，缩小 XSS 窃取短期凭据的窗口；
 * - refreshToken 放 localStorage，保证页面刷新后仍可续期（当前后端契约要求放 JSON body）。
 * 代价是 localStorage 可被同源 XSS 读取；后续迁移计划：改为服务端签发的
 * httpOnly + Secure + SameSite=Lax Cookie，前端仅通过 credentials 携带，
 * 不再接触 refreshToken 明文，同时把 refresh/logout 调整为无 body 的 Cookie 流程。
 */
function readRefreshToken(): string | null {
  if (typeof window === 'undefined') return null
  try {
    return window.localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)
  } catch {
    return null
  }
}

function writeRefreshToken(token: string | null): void {
  if (typeof window === 'undefined') return
  try {
    if (token) {
      window.localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, token)
    } else {
      window.localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY)
    }
  } catch {
    // 存储不可用时退化为纯内存会话，不影响当前页面内的登录态。
  }
}

/** 强制改密标记与 refreshToken 一样存 localStorage，刷新页面后仍能拦住未改密的账号。 */
function readMustChangePassword(): boolean {
  if (typeof window === 'undefined') return false
  try {
    return window.localStorage.getItem(MUST_CHANGE_PASSWORD_STORAGE_KEY) === 'true'
  } catch {
    return false
  }
}

function writeMustChangePassword(value: boolean): void {
  if (typeof window === 'undefined') return
  try {
    if (value) {
      window.localStorage.setItem(MUST_CHANGE_PASSWORD_STORAGE_KEY, 'true')
    } else {
      window.localStorage.removeItem(MUST_CHANGE_PASSWORD_STORAGE_KEY)
    }
  } catch {
    // 存储不可用时退化为纯内存标记。
  }
}

export const useAuthStore = defineStore('auth', () => {
  const user = ref<UserSummary | MeUser | null>(null)
  const accessToken = ref<string | null>(null)
  const refreshToken = ref<string | null>(readRefreshToken())
  const mustChangePassword = ref<boolean>(readMustChangePassword())
  const isLoading = ref(false)

  const isAuthenticated = computed(() => Boolean(accessToken.value && user.value))
  const hasRefreshToken = computed(() => Boolean(refreshToken.value))
  const role = computed<UserRole | null>(() =>
    isUserRole(user.value?.role) ? user.value.role : null,
  )
  const isAdmin = computed(() => isAdminRole(role.value))
  const displayName = computed(() => user.value?.displayName ?? '')

  /** 同时应用 accessToken（内存）与 refreshToken（localStorage）。 */
  function applyTokens(tokens: AuthTokens): void {
    accessToken.value = tokens.accessToken
    refreshToken.value = tokens.refreshToken
    writeRefreshToken(tokens.refreshToken)
  }

  function setSession(session: AuthSession): void {
    user.value = session.user
    mustChangePassword.value = Boolean(session.mustChangePassword)
    writeMustChangePassword(mustChangePassword.value)
    applyTokens(session)
  }

  function clearSession(): void {
    user.value = null
    accessToken.value = null
    refreshToken.value = null
    mustChangePassword.value = false
    writeRefreshToken(null)
    writeMustChangePassword(false)
  }

  /** 改密成功后清掉强制改密标记，调用方随后主动登出并按角色回首页。 */
  function clearMustChangePassword(): void {
    mustChangePassword.value = false
    writeMustChangePassword(false)
  }

  async function login(payload: LoginRequest): Promise<AuthSession> {
    if (isLoading.value) throw new Error('auth request already in progress')
    isLoading.value = true
    try {
      const session = await authApi.login(payload)
      setSession(session)
      return session
    } finally {
      isLoading.value = false
    }
  }

  async function register(payload: RegisterRequest): Promise<AuthSession> {
    if (isLoading.value) throw new Error('auth request already in progress')
    isLoading.value = true
    try {
      const session = await authApi.register(payload)
      setSession(session)
      return session
    } finally {
      isLoading.value = false
    }
  }

  async function refresh(): Promise<boolean> {
    if (!refreshToken.value) return false
    try {
      const tokens = await authApi.refresh({ refreshToken: refreshToken.value })
      applyTokens(tokens)
      return true
    } catch (error) {
      clearSession()
      throw error
    }
  }

  async function loadMe(): Promise<MeUser> {
    const data = await authApi.me()
    user.value = data.user
    return data.user
  }

  /** 页面刷新后内存 accessToken 丢失，凭 localStorage 中的 refreshToken 恢复会话。 */
  async function restoreSession(): Promise<boolean> {
    if (isAuthenticated.value) return true
    if (!refreshToken.value) return false
    try {
      await refresh()
      await loadMe()
      return isAuthenticated.value
    } catch {
      clearSession()
      return false
    }
  }

  async function logout(): Promise<void> {
    const token = refreshToken.value
    const bearer = accessToken.value
    if (!token || !bearer) {
      clearSession()
      return
    }
    isLoading.value = true
    try {
      await authApi.logout({ refreshToken: token })
    } catch {
      // 服务端撤销失败也必须清理本地会话，避免用户被困在已失效页面。
    } finally {
      clearSession()
      isLoading.value = false
    }
  }

  return {
    user,
    accessToken,
    refreshToken,
    mustChangePassword,
    isLoading,
    isAuthenticated,
    hasRefreshToken,
    role,
    isAdmin,
    displayName,
    applyTokens,
    setSession,
    clearSession,
    clearMustChangePassword,
    login,
    register,
    refresh,
    loadMe,
    restoreSession,
    logout,
  }
})
