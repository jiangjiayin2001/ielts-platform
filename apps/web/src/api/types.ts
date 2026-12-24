import type { Locale, UserRole } from '../constants/roles'

/** 与 contracts/openapi/platform.yaml 的 ErrorCode 枚举逐项对齐。 */
export type ApiErrorCode =
  | 'VALIDATION_ERROR'
  | 'EMAIL_ALREADY_EXISTS'
  | 'INVALID_CREDENTIALS'
  | 'UNAUTHORIZED'
  | 'TOKEN_EXPIRED'
  | 'TOKEN_REVOKED'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR'
  | 'SERVICE_UNAVAILABLE'
  | 'NOT_FOUND'
  | 'METHOD_NOT_ALLOWED'
  | 'FORBIDDEN'
  | 'STUDENT_NOT_FOUND'
  | 'STUDENT_STATUS_CONFLICT'
  | 'EXPORT_TOO_LARGE'
  | 'PRACTICE_QUESTION_SET_NOT_FOUND'
  | 'PRACTICE_SESSION_NOT_FOUND'
  | 'PRACTICE_SESSION_ALREADY_SUBMITTED'
  | 'PRACTICE_SESSION_NOT_SUBMITTED'
  | 'PRACTICE_DATA_CORRUPT'

export interface ApiMeta {
  traceId: string
}

export interface ApiEnvelope<T> {
  data: T
  meta: ApiMeta
}

export interface ApiErrorDetail {
  field?: string
  reason?: string
  [key: string]: unknown
}

export interface ApiErrorPayload {
  code: ApiErrorCode
  message: string
  details: ApiErrorDetail[]
  traceId: string
}

export interface ErrorEnvelope {
  error: ApiErrorPayload
}

export interface UserSummary {
  id: string
  email: string
  displayName: string
  status: string
  role: UserRole
  createdAt: string
}

export interface MeUser extends UserSummary {
  timezone: string
  locale: Locale
}

export interface MeResponse {
  user: MeUser
}

export interface AuthTokens {
  accessToken: string
  accessTokenExpiresIn: number
  refreshToken: string
  refreshTokenExpiresAt: string
}

export interface AuthSession extends AuthTokens {
  user: UserSummary
}

export interface RegisterRequest {
  email: string
  password: string
  displayName: string
  timezone?: string
  locale?: Locale
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RefreshRequest {
  refreshToken: string
}

export interface LogoutRequest {
  refreshToken: string
}

/** 管理员学员管理；字段与 contracts/openapi/platform.yaml 的 Admin tag 逐项对齐。 */
export type StudentStatus = 'ACTIVE' | 'SUSPENDED'

export interface StudentSummary {
  id: string
  emailMasked: string
  displayName: string
  status: StudentStatus
  role: UserRole
  createdAt: string
  lastLoginAt?: string
}

export interface StudentDetail {
  id: string
  emailMasked: string
  displayName: string
  status: StudentStatus
  role: UserRole
  timezone: string
  locale: Locale
  createdAt: string
  lastLoginAt?: string
  activeSessionCount: number
}

export interface PageMeta {
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface StudentListData {
  items: StudentSummary[]
  page: PageMeta
}

export interface StudentStatusUpdateRequest {
  status: StudentStatus
  reason?: string
  /** 打开弹窗时页面渲染的旧状态；与库中旧状态不一致时服务端返回 409 STUDENT_STATUS_CONFLICT。 */
  expectedStatus?: StudentStatus
}
