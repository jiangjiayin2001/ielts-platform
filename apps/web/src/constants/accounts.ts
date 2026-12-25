import { ApiClientError } from '../api/http'
import type { AccountRole, AccountStatus } from '../api/types'
import { ERROR_CODES, formatErrorMessage } from './errorCodes'

/** 账号管理（T54）的枚举、文案与错误码映射；字段与契约 AdminAccount tag 对齐。 */
export const ACCOUNT_ROLES: readonly AccountRole[] = ['ADMIN', 'STUDENT']

export const ACCOUNT_ROLE_LABELS: Record<AccountRole, string> = {
  ADMIN: '管理员',
  STUDENT: '学员',
}

export const ACCOUNT_ROLE_FILTERS: readonly { value: AccountRole | ''; label: string }[] = [
  { value: '', label: '全部' },
  { value: 'ADMIN', label: '管理员' },
  { value: 'STUDENT', label: '学员' },
]

export const ACCOUNT_CREATE_ROLE_OPTIONS: readonly { value: AccountRole; label: string }[] = [
  { value: 'STUDENT', label: '学员' },
  { value: 'ADMIN', label: '管理员' },
]

export const ACCOUNT_STATUSES: readonly AccountStatus[] = [
  'PENDING',
  'ACTIVE',
  'DISABLED',
  'LOCKED',
]

export const ACCOUNT_STATUS_LABELS: Record<AccountStatus, string> = {
  PENDING: '待激活',
  ACTIVE: '正常',
  DISABLED: '已停用',
  LOCKED: '已锁定',
}

export const ACCOUNT_PAGE_SIZES = [20, 50, 100] as const
export const DEFAULT_ACCOUNT_PAGE_SIZE = 20
export const ACCOUNT_DISPLAY_NAME_MAX_LENGTH = 40

export const ACCOUNT_PAGE_TEXT = {
  eyebrow: '管理后台',
  title: '账号管理',
  subtitle: '创建管理员与学员账号、停用离任账号、重置密码；运维账号不在本页管理。',
  searchLabel: '搜邮箱或姓名',
  searchPlaceholder: '搜邮箱或姓名',
  query: '查询',
  reset: '重置',
  create: '新建账号',
  loading: '正在加载账号列表…',
  retry: '重试',
  empty: '还没有符合条件的账号',
  clearFilters: '清空筛选',
  prevPage: '上一页',
  nextPage: '下一页',
  selfDisabledTitle: '不能操作自己的账号',
  pendingPassword: '待改密',
  noValue: '—',
  counts: {
    pending: '待激活',
    active: '正常',
    disabled: '已停用',
    locked: '已锁定',
  },
} as const

export const ACCOUNT_ACTION_TEXT = {
  disable: '停用',
  enable: '启用',
  promoteAdmin: '设为管理员',
  demoteStudent: '设为学员',
  resetPassword: '重置密码',
  revokeSessions: '强制下线',
  disableTitle: '停用账号',
  roleTitle: '修改角色',
  resetTitle: '重置密码',
  revokeTitle: '强制下线',
  disableDescription: '停用后该账号无法登录，且会立即退出所有设备。',
  roleDescription: '角色变更后该账号会立即退出所有设备，需要重新登录。',
  resetDescription: '重置后该账号会立即退出所有设备，并生成一个新的初始密码（只显示一次）。',
  revokeDescription: '将立即让该账号所有设备退出登录。',
  confirmDisable: '确认停用',
  confirmRole: '确认修改',
  confirmReset: '确认重置',
  confirmRevoke: '确认下线',
  resetDialogTitle: '新的初始密码',
  resetDialogHint: (name: string) => `请把下面的初始密码交给 ${name}。`,
  disabledNotice: (name: string) => `已停用「${name}」`,
  enabledNotice: (name: string) => `已启用「${name}」`,
  roleNotice: (name: string, roleLabel: string) => `已将「${name}」设为${roleLabel}`,
  revokedNotice: '已强制下线',
} as const

/** 管理端账号页的错误码 → 中文映射；未知错误码回落到全局兜底文案。 */
export const ACCOUNT_ERROR_MESSAGES: Record<string, string> = {
  ACCOUNT_NOT_FOUND: '账号不存在，可能已被删除，请刷新列表',
  ACCOUNT_NOT_MANAGEABLE: '运维账号不能在管理端操作',
  ACCOUNT_SELF_OPERATION: '不能操作自己的账号，请让另一位管理员处理',
  ACCOUNT_ROLE_NOT_ALLOWED: '不支持的角色',
  ACCOUNT_STATUS_NOT_ALLOWED: '不支持的状态变更',
  LAST_ADMIN_PROTECTED: '这是最后一个可用的管理员，不能停用或降级',
  EMAIL_ALREADY_EXISTS: '该邮箱已被注册',
  WEAK_PASSWORD:
    '密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）',
  PASSWORD_UNCHANGED: '新密码不能和原密码相同',
}

export function accountErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) {
    return ACCOUNT_ERROR_MESSAGES[error.code] ?? error.message
  }
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

export type PasswordStrength = 'weak' | 'medium' | 'strong'

export const PASSWORD_STRENGTH_LABELS: Record<PasswordStrength, string> = {
  weak: '弱',
  medium: '中',
  strong: '强',
}

export const CHANGE_PASSWORD_TEXT = {
  eyebrow: '账号安全',
  title: '修改密码',
  subtitle: '修改成功后所有设备都需要用新密码重新登录。',
  forcedBanner: '为了账号安全，请先设置新密码',
  currentLabel: '原密码',
  currentPlaceholder: '请输入现在的密码',
  newLabel: '新密码',
  newPlaceholder: '8–20 位，含大小写字母、数字和符号，如 Ashore@2026',
  confirmLabel: '确认新密码',
  confirmPlaceholder: '再次输入新密码',
  submit: '确认修改',
  submitting: '正在修改…',
  strengthPrefix: '密码强度：',
  successNotice: '密码已更新，请用新密码重新登录',
} as const
