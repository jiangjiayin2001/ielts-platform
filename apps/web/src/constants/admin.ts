import type { StudentStatus } from '../api/types'

/** 管理员学员页的枚举、限额与默认视图参数，与契约的查询参数约束保持一致。 */
export const STUDENT_STATUS_ACTIVE: StudentStatus = 'ACTIVE'
export const STUDENT_STATUS_SUSPENDED: StudentStatus = 'SUSPENDED'

export const STUDENT_STATUSES: readonly StudentStatus[] = [
  STUDENT_STATUS_ACTIVE,
  STUDENT_STATUS_SUSPENDED,
]

export const STUDENT_STATUS_LABELS: Record<StudentStatus, string> = {
  [STUDENT_STATUS_ACTIVE]: '正常',
  [STUDENT_STATUS_SUSPENDED]: '已停用',
}

export const PAGE_SIZE_OPTIONS = [20, 50, 100] as const
export const DEFAULT_PAGE_SIZE = 20
export const DEFAULT_SORT = '-createdAt'

export const SORTABLE_COLUMNS = ['displayName', 'createdAt', 'lastLoginAt'] as const
export type SortableColumn = (typeof SORTABLE_COLUMNS)[number]

export const SORT_KEYS = [
  'createdAt',
  '-createdAt',
  'lastLoginAt',
  '-lastLoginAt',
  'displayName',
  '-displayName',
] as const

export const SEARCH_DEBOUNCE_MS = 300
export const SUSPEND_REASON_MAX_LENGTH = 200

export function isStudentStatus(value: unknown): value is StudentStatus {
  return typeof value === 'string' && (STUDENT_STATUSES as readonly string[]).includes(value)
}

export function isPageSize(value: unknown): value is (typeof PAGE_SIZE_OPTIONS)[number] {
  return typeof value === 'number' && (PAGE_SIZE_OPTIONS as readonly number[]).includes(value)
}

export function isSortKey(value: unknown): value is (typeof SORT_KEYS)[number] {
  return typeof value === 'string' && (SORT_KEYS as readonly string[]).includes(value)
}
