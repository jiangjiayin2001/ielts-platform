import { FIELD_ERROR_MESSAGES } from '../constants/errorCodes'

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** 新密码规则前后端共用：8–20 位 ASCII 可见字符，且大小写字母、数字、英文符号各至少 1 个。 */
export const PASSWORD_MIN_LENGTH = 8
export const PASSWORD_MAX_LENGTH = 20
export const DISPLAY_NAME_MAX_LENGTH = 50
export const EMAIL_MAX_LENGTH = 255

export const PASSWORD_RULE_SUMMARY = `密码需为 ${PASSWORD_MIN_LENGTH}–${PASSWORD_MAX_LENGTH} 位，且必须同时包含：大写字母（A–Z）、小写字母（a–z）、数字（0–9）、英文符号（如 ! @ # $ %）。例如 Ashore@2026`
export const PASSWORD_CHARSET_MESSAGE =
  '密码只能用英文字母、数字和英文符号（如 ! @ # $ %），不能用中文、空格或全角标点'

/** 密码只允许 ASCII 可见字符：英文大小写字母、数字与英文符号，不含中文、空格与全角标点。 */
const ASCII_PRINTABLE_PATTERN = /^[\x21-\x7E]+$/

export function isAsciiPrintable(value: string): boolean {
  return ASCII_PRINTABLE_PATTERN.test(value)
}

export interface PasswordRequirement {
  key: 'length' | 'charset' | 'upper' | 'lower' | 'digit' | 'symbol'
  label: string
  ok: boolean
}

/** 逐条列出密码规则与当前是否满足，用于输入框下方的实时清单，让用户不用猜哪里不合格。 */
export function passwordRequirements(value: string): PasswordRequirement[] {
  const length = value.length
  return [
    {
      key: 'length',
      label: `长度 ${PASSWORD_MIN_LENGTH}–${PASSWORD_MAX_LENGTH} 位（当前 ${length} 位）`,
      ok: length >= PASSWORD_MIN_LENGTH && length <= PASSWORD_MAX_LENGTH,
    },
    {
      key: 'charset',
      label: '只用英文字母、数字和英文符号，不含中文、空格、全角标点',
      ok: value.length > 0 && isAsciiPrintable(value),
    },
    { key: 'upper', label: '至少 1 个大写字母 A–Z', ok: /[A-Z]/.test(value) },
    { key: 'lower', label: '至少 1 个小写字母 a–z', ok: /[a-z]/.test(value) },
    { key: 'digit', label: '至少 1 个数字 0–9', ok: /\d/.test(value) },
    { key: 'symbol', label: '至少 1 个英文符号（如 ! @ # $ %）', ok: /[^A-Za-z0-9]/.test(value) },
  ]
}

/** 校验新密码并返回具体原因：缺什么说清楚缺什么，超长或过短会报出当前位数。 */
export function validatePassword(value: string): string | null {
  if (!value) return '请输入密码'
  if (!isAsciiPrintable(value)) return PASSWORD_CHARSET_MESSAGE
  if (value.length < PASSWORD_MIN_LENGTH || value.length > PASSWORD_MAX_LENGTH) {
    return `密码需为 ${PASSWORD_MIN_LENGTH}–${PASSWORD_MAX_LENGTH} 位，你当前输入了 ${value.length} 位`
  }
  const missing: string[] = []
  if (!/[A-Z]/.test(value)) missing.push('大写字母')
  if (!/[a-z]/.test(value)) missing.push('小写字母')
  if (!/\d/.test(value)) missing.push('数字')
  if (!/[^A-Za-z0-9]/.test(value)) missing.push('英文符号')
  if (missing.length > 0) return `密码还缺少：${missing.join('、')}。${PASSWORD_RULE_SUMMARY}`
  return null
}

export function isValidEmail(value: string): boolean {
  const trimmed = value.trim()
  return trimmed.length >= 3 && trimmed.length <= EMAIL_MAX_LENGTH && EMAIL_PATTERN.test(trimmed)
}

export function validateEmail(value: string): string | null {
  if (!value.trim()) return '请输入邮箱'
  if (!isValidEmail(value)) return FIELD_ERROR_MESSAGES.email
  return null
}

export function validateDisplayName(value: string): string | null {
  const trimmed = value.trim()
  if (!trimmed) return '请输入昵称'
  if ([...trimmed].length > DISPLAY_NAME_MAX_LENGTH) {
    return FIELD_ERROR_MESSAGES.displayName
  }
  return null
}

export function validatePasswordMatch(password: string, confirmPassword: string): string | null {
  if (!confirmPassword) return '请再次输入密码'
  return password === confirmPassword ? null : '两次输入的密码不一致'
}
