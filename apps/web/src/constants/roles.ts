import { ROUTES } from './routes'

export const USER_ROLES = ['STUDENT', 'ADMIN', 'OPS'] as const

export type UserRole = (typeof USER_ROLES)[number]

export const ROLE_STUDENT: UserRole = 'STUDENT'
export const ROLE_ADMIN: UserRole = 'ADMIN'
export const ROLE_OPS: UserRole = 'OPS'

export const ROLE_LABELS: Record<UserRole, string> = {
  [ROLE_STUDENT]: '学员',
  [ROLE_ADMIN]: '管理员',
  [ROLE_OPS]: '运维',
}

export const LOCALES = ['zh-CN', 'en-US'] as const
export type Locale = (typeof LOCALES)[number]

export const DEFAULT_LOCALE: Locale = 'zh-CN'
export const DEFAULT_TIMEZONE = 'Asia/Shanghai'

/** 语言的中文说法；界面不直接暴露 zh-CN / en-US 这类代码。 */
export const LOCALE_LABELS: Record<Locale, string> = {
  'zh-CN': '中文',
  'en-US': '英文',
}

/**
 * 注册页可选的常用时区。值仍是 IANA 名称（后端按 IANA 存储），用户看到的是中文说法，
 * 这样既避免硬编码散落在模板里，也不让普通用户手填 Asia/Shanghai。
 */
export const TIMEZONE_OPTIONS = [
  { value: 'Asia/Shanghai', label: '北京时间' },
  { value: 'Asia/Hong_Kong', label: '香港时间' },
  { value: 'Asia/Taipei', label: '台北时间' },
  { value: 'Asia/Tokyo', label: '东京时间' },
  { value: 'Asia/Singapore', label: '新加坡时间' },
  { value: 'Europe/London', label: '伦敦时间' },
  { value: 'America/New_York', label: '纽约时间' },
  { value: 'Australia/Sydney', label: '悉尼时间' },
] as const

export function isUserRole(value: unknown): value is UserRole {
  return typeof value === 'string' && (USER_ROLES as readonly string[]).includes(value)
}

export function isAdminRole(role: unknown): boolean {
  return role === ROLE_ADMIN
}

export function isStudentRole(role: unknown): boolean {
  return role === ROLE_STUDENT
}

export function isOpsRole(role: unknown): boolean {
  return role === ROLE_OPS
}

export function homePathForRole(role: unknown): string {
  if (isOpsRole(role)) return ROUTES.OPS_HOME
  if (isAdminRole(role)) return ROUTES.ADMIN_HOME
  return ROUTES.STUDENT_HOME
}

export function roleLabel(role: unknown): string {
  return isUserRole(role) ? ROLE_LABELS[role] : '未知角色'
}
