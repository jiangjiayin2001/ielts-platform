import { describe, expect, it } from 'vitest'

import type { ApiErrorCode } from '../api/types'
import {
  ERROR_CODES,
  ERROR_MESSAGES,
  formatErrorMessage,
  mapFieldErrors,
} from '../constants/errorCodes'

const CONTRACT_ERROR_CODES: ApiErrorCode[] = [
  'VALIDATION_ERROR',
  'EMAIL_ALREADY_EXISTS',
  'INVALID_CREDENTIALS',
  'UNAUTHORIZED',
  'TOKEN_EXPIRED',
  'TOKEN_REVOKED',
  'RATE_LIMITED',
  'INTERNAL_ERROR',
  'SERVICE_UNAVAILABLE',
  'NOT_FOUND',
  'METHOD_NOT_ALLOWED',
  'FORBIDDEN',
  'STUDENT_NOT_FOUND',
  'STUDENT_STATUS_CONFLICT',
  'EXPORT_TOO_LARGE',
]

describe('errorCodes 中文映射', () => {
  it('覆盖契约中的全部错误码，且均为中文文案', () => {
    for (const code of CONTRACT_ERROR_CODES) {
      expect(ERROR_MESSAGES[code]).toBeTruthy()
      expect(ERROR_MESSAGES[code]).toMatch(/[\u4e00-\u9fa5]/)
      if (code !== 'RATE_LIMITED') {
        expect(ERROR_MESSAGES[code]).not.toContain('{seconds}')
      }
    }
  })

  it('按业务要求映射登录与注册错误码', () => {
    expect(formatErrorMessage(ERROR_CODES.INVALID_CREDENTIALS)).toBe('邮箱或密码不正确')
    expect(formatErrorMessage(ERROR_CODES.EMAIL_ALREADY_EXISTS)).toBe('该邮箱已注册，去登录')
    expect(formatErrorMessage(ERROR_CODES.NETWORK_ERROR)).toBe('网络好像不太稳定，请稍后再试')
  })

  it('RATE_LIMITED 使用 Retry-After 秒数生成提示', () => {
    expect(formatErrorMessage(ERROR_CODES.RATE_LIMITED, { retryAfterSeconds: 45 })).toBe(
      '尝试过于频繁，请 45 秒后重试',
    )
    expect(formatErrorMessage(ERROR_CODES.RATE_LIMITED)).toBe('尝试过于频繁，请 60 秒后重试')
  })

  it('未知错误码回落到通用文案且不展示技术编号', () => {
    expect(formatErrorMessage('SOME_NEW_BACKEND_CODE', { traceId: 'trace-abc-123' })).toBe(
      ERROR_MESSAGES.UNKNOWN_ERROR,
    )
    expect(formatErrorMessage(undefined)).toBe(ERROR_MESSAGES.UNKNOWN_ERROR)
  })

  it('VALIDATION_ERROR details 映射到字段级中文提示，不使用后端英文原因', () => {
    const mapped = mapFieldErrors([
      { field: 'password', reason: 'Must be between 8 and 72 bytes.' },
      { field: 'email', reason: 'Invalid email format.' },
    ])
    expect(mapped.password).toBe(
      '密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）',
    )
    expect(mapped.email).toBe('请输入有效的邮箱地址')
    expect(JSON.stringify(mapped)).not.toContain('Must be between')
  })

  it('STUDENT_STATUS_CONFLICT 与 expectedStatus 字段级提示均为中文映射文案', () => {
    expect(formatErrorMessage(ERROR_CODES.STUDENT_STATUS_CONFLICT)).toBe(
      '该学员状态已被其他管理员修改，已为你刷新最新数据',
    )
    const mapped = mapFieldErrors([{ field: 'expectedStatus', reason: 'Must differ from status.' }])
    expect(mapped.expectedStatus).toBe('这个状态没有变化，无需重复操作')
    expect(JSON.stringify(mapped)).not.toContain('Must differ')
  })
})
