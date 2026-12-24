import { ROUTES } from './routes'

export const USER_ROLES = ['STUDENT', 'ADMIN'] as const

export type UserRole = (typeof USER_ROLES)[number]

export const ROLE_STUDENT: UserRole = 'STUDENT'
export const ROLE_ADMIN: UserRole = 'ADMIN'

export const ROLE_LABELS: Record<UserRole, string> = {
  [ROLE_STUDENT]: '学员',
  [ROLE_ADMIN]: '管理员',
}

export const LOCALES = ['zh-CN', 'en-US'] as const
export type Locale = (typeof LOCALES)[number]

export const DEFAULT_LOCALE: Locale = 'zh-CN'
export const DEFAULT_TIMEZONE = 'Asia/Shanghai'

export function isUserRole(value: unknown): value is UserRole {
  return typeof value === 'string' && (USER_ROLES as readonly string[]).includes(value)
}

export function isAdminRole(role: unknown): boolean {
  return role === ROLE_ADMIN
}

export function isStudentRole(role: unknown): boolean {
  return role === ROLE_STUDENT
}

export function homePathForRole(role: unknown): string {
  return isAdminRole(role) ? ROUTES.ADMIN_HOME : ROUTES.STUDENT_HOME
}

export function roleLabel(role: unknown): string {
  return isUserRole(role) ? ROLE_LABELS[role] : '未知角色'
}
