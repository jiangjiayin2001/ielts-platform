/** 集中读取 VITE_* 前端配置，避免在业务代码中散落环境变量访问与默认值。 */
const DEFAULT_API_BASE_URL = '/api'
const DEFAULT_API_TIMEOUT_MS = 15_000

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? DEFAULT_API_BASE_URL).replace(
  /\/$/,
  '',
)

const configuredTimeout = Number(import.meta.env.VITE_API_TIMEOUT_MS)

export const API_TIMEOUT_MS =
  Number.isFinite(configuredTimeout) && configuredTimeout > 0
    ? configuredTimeout
    : DEFAULT_API_TIMEOUT_MS
