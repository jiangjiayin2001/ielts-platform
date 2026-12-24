/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** API 前缀，默认 /api（经由 Vite dev 代理转发到网关） */
  readonly VITE_API_BASE_URL?: string
  /** 单次 HTTP 请求超时毫秒数，默认 15000 */
  readonly VITE_API_TIMEOUT_MS?: string
  /** Vite dev 代理目标（网关地址），默认 http://localhost:8080 */
  readonly VITE_API_PROXY_TARGET?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
