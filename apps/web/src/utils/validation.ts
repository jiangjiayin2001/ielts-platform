import { FIELD_ERROR_MESSAGES } from '../constants/errorCodes'

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export const PASSWORD_MIN_BYTES = 8
export const PASSWORD_MAX_BYTES = 72
export const DISPLAY_NAME_MAX_LENGTH = 50
export const EMAIL_MAX_LENGTH = 255

/** 按 UTF-8 字节计算长度，与 BCrypt 的 8–72 字节密码约束保持一致。 */
export function utf8ByteLength(value: string): number {
  return new TextEncoder().encode(value).length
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

export function validatePasswordBytes(value: string): string | null {
  const bytes = utf8ByteLength(value)
  if (bytes < PASSWORD_MIN_BYTES || bytes > PASSWORD_MAX_BYTES) {
    return FIELD_ERROR_MESSAGES.password
  }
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
