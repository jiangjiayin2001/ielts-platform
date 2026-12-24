import type { ApiErrorCode, ApiErrorDetail } from '../api/types'

/** 客户端归一化后的错误码：后端固定错误码 + 网络/未知兜底。 */
export type ClientErrorCode = ApiErrorCode | 'NETWORK_ERROR' | 'UNKNOWN_ERROR'

/** error.code → 中文提示的唯一映射表；禁止在组件中直接展示后端 message。 */
export const ERROR_MESSAGES: Record<ClientErrorCode, string> = {
  VALIDATION_ERROR: '提交的信息有误，请检查后重试',
  EMAIL_ALREADY_EXISTS: '该邮箱已注册，去登录',
  INVALID_CREDENTIALS: '邮箱或密码不正确',
  UNAUTHORIZED: '登录状态已失效，请重新登录',
  TOKEN_EXPIRED: '登录状态已过期，请重新登录',
  TOKEN_REVOKED: '登录状态已失效，请重新登录',
  RATE_LIMITED: '尝试过于频繁，请 {seconds} 秒后重试',
  INTERNAL_ERROR: '服务暂时不可用，请稍后重试',
  SERVICE_UNAVAILABLE: '服务暂时不可用，请稍后重试',
  NOT_FOUND: '请求的资源不存在',
  METHOD_NOT_ALLOWED: '不支持该请求方式',
  FORBIDDEN: '无权限访问该资源',
  STUDENT_NOT_FOUND: '该学员不存在或已被移除',
  STUDENT_STATUS_CONFLICT: '该学员状态已被其他管理员修改，已为你刷新最新数据',
  EXPORT_TOO_LARGE: '数据量过大，请先缩小筛选范围',
  PRACTICE_QUESTION_SET_NOT_FOUND: '该练习组不存在或已下架',
  PRACTICE_SESSION_NOT_FOUND: '该练习记录不存在',
  PRACTICE_SESSION_ALREADY_SUBMITTED: '这套题已经提交过，不能重复提交',
  PRACTICE_SESSION_NOT_SUBMITTED: '这套题还没有提交，先完成答题',
  PRACTICE_DATA_CORRUPT: '题目内容异常，请联系管理员',
  NETWORK_ERROR: '网络连接异常，请检查网络后重试',
  UNKNOWN_ERROR: '操作失败，请稍后重试',
}

/** 字段级校验错误中文提示（按 details[].field 定位，不展示后端英文 reason）。 */
export const FIELD_ERROR_MESSAGES: Record<string, string> = {
  email: '请输入有效的邮箱地址',
  password: '密码需为 8–72 字节（UTF-8）',
  displayName: '昵称需为 1–50 个字符',
  timezone: '请选择有效的时区',
  locale: '请选择有效的语言',
  refreshToken: '登录状态已失效，请重新登录',
  status: '请选择有效的学员状态',
  reason: '请填写 1–200 字的停用原因',
  expectedStatus: '请求的状态与当前状态一致，无需变更',
  questionSetId: '请选择有效的练习组',
  sessionId: '练习记录无效，请重新开始',
  answers: '请完成全部题目后再提交',
  'answers.questionId': '题目与当前练习组不匹配',
  'answers.answer': '答案不能为空，且不超过 500 字',
  elapsedSeconds: '答题用时无效',
}

export const ERROR_CODES = {
  VALIDATION_ERROR: 'VALIDATION_ERROR',
  EMAIL_ALREADY_EXISTS: 'EMAIL_ALREADY_EXISTS',
  INVALID_CREDENTIALS: 'INVALID_CREDENTIALS',
  UNAUTHORIZED: 'UNAUTHORIZED',
  TOKEN_EXPIRED: 'TOKEN_EXPIRED',
  TOKEN_REVOKED: 'TOKEN_REVOKED',
  RATE_LIMITED: 'RATE_LIMITED',
  INTERNAL_ERROR: 'INTERNAL_ERROR',
  SERVICE_UNAVAILABLE: 'SERVICE_UNAVAILABLE',
  NOT_FOUND: 'NOT_FOUND',
  METHOD_NOT_ALLOWED: 'METHOD_NOT_ALLOWED',
  FORBIDDEN: 'FORBIDDEN',
  STUDENT_NOT_FOUND: 'STUDENT_NOT_FOUND',
  STUDENT_STATUS_CONFLICT: 'STUDENT_STATUS_CONFLICT',
  EXPORT_TOO_LARGE: 'EXPORT_TOO_LARGE',
  PRACTICE_QUESTION_SET_NOT_FOUND: 'PRACTICE_QUESTION_SET_NOT_FOUND',
  PRACTICE_SESSION_NOT_FOUND: 'PRACTICE_SESSION_NOT_FOUND',
  PRACTICE_SESSION_ALREADY_SUBMITTED: 'PRACTICE_SESSION_ALREADY_SUBMITTED',
  PRACTICE_SESSION_NOT_SUBMITTED: 'PRACTICE_SESSION_NOT_SUBMITTED',
  PRACTICE_DATA_CORRUPT: 'PRACTICE_DATA_CORRUPT',
  NETWORK_ERROR: 'NETWORK_ERROR',
  UNKNOWN_ERROR: 'UNKNOWN_ERROR',
} as const satisfies Record<ClientErrorCode, ClientErrorCode>

export function isClientErrorCode(code: unknown): code is ClientErrorCode {
  return typeof code === 'string' && code in ERROR_MESSAGES
}

export interface FormatMessageOptions {
  retryAfterSeconds?: number
  traceId?: string
}

/** 把后端错误码统一映射为中文文案；未知错误回落到通用文案并附 traceId。 */
export function formatErrorMessage(code: unknown, options: FormatMessageOptions = {}): string {
  const known = isClientErrorCode(code)
  const resolvedCode: ClientErrorCode = known ? code : 'UNKNOWN_ERROR'
  const template = ERROR_MESSAGES[resolvedCode]
  const seconds = options.retryAfterSeconds ?? 60
  const message = template.replace('{seconds}', String(seconds))

  if (known && resolvedCode !== 'UNKNOWN_ERROR') {
    return message
  }

  return options.traceId ? `${message}（traceId: ${options.traceId}）` : message
}

/** 从 VALIDATION_ERROR 的 details 中提取字段 → 中文提示映射。 */
export function mapFieldErrors(details: ApiErrorDetail[] = []): Record<string, string> {
  const result: Record<string, string> = {}
  for (const detail of details) {
    if (typeof detail.field === 'string' && detail.field.length > 0) {
      result[detail.field] =
        FIELD_ERROR_MESSAGES[detail.field] ?? ERROR_MESSAGES[ERROR_CODES.VALIDATION_ERROR]
    }
  }
  return result
}
