import { API_BASE_URL } from '../constants/config'
import { ERROR_CODES, isClientErrorCode } from '../constants/errorCodes'
import { useAuthStore } from '../stores/auth'
import { ApiClientError, fallbackCodeForStatus, request } from './http'
import type {
  ApiEnvelope,
  AssetDeleted,
  AssetItem,
  AssetKind,
  AssetListData,
  ErrorEnvelope,
} from './types'

const ADMIN_ASSETS_PATH = '/v1/admin/assets'
const UPLOAD_TIMEOUT_MS = 120_000

function adminAssetPath(assetId: string): string {
  return `${ADMIN_ASSETS_PATH}/${encodeURIComponent(assetId)}`
}

export interface AssetListParams {
  kind?: AssetKind
  keyword?: string
  page?: number
  pageSize?: number
}

export async function listAssets(params: AssetListParams = {}): Promise<AssetListData> {
  const search = new URLSearchParams()
  if (params.kind) search.set('kind', params.kind)
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  if (params.page !== undefined) search.set('page', String(params.page))
  if (params.pageSize !== undefined) search.set('pageSize', String(params.pageSize))
  const query = search.toString()
  const envelope = await request<AssetListData>(`${ADMIN_ASSETS_PATH}${query ? `?${query}` : ''}`, {
    method: 'GET',
  })
  return envelope.data
}

export async function deleteAsset(assetId: string): Promise<AssetDeleted> {
  const envelope = await request<AssetDeleted>(adminAssetPath(assetId), { method: 'DELETE' })
  return envelope.data
}

function parseJson(text: string): unknown {
  if (!text) return undefined
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

/**
 * multipart 上传要用 XHR 才能拿到真实上传进度；其余接口仍走统一的 request。
 * 不手动设置 Content-Type，让浏览器带 multipart boundary。
 */
export function uploadAsset(
  file: File,
  kind: AssetKind,
  onProgress?: (percent: number) => void,
): Promise<AssetItem> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open('POST', `${API_BASE_URL}${ADMIN_ASSETS_PATH}`)
    xhr.timeout = UPLOAD_TIMEOUT_MS
    xhr.setRequestHeader('Accept', 'application/json')
    const accessToken = useAuthStore().accessToken
    if (accessToken) xhr.setRequestHeader('Authorization', `Bearer ${accessToken}`)

    xhr.upload?.addEventListener('progress', (event) => {
      if (!event.lengthComputable || event.total <= 0) return
      const percent = Math.min(99, Math.round((event.loaded / event.total) * 100))
      onProgress?.(percent)
    })

    xhr.addEventListener('load', () => {
      const payload = parseJson(xhr.responseText)
      if (xhr.status >= 200 && xhr.status < 300) {
        const envelope = payload as ApiEnvelope<AssetItem> | undefined
        if (envelope?.data) {
          onProgress?.(100)
          resolve(envelope.data)
          return
        }
        reject(new ApiClientError({ code: ERROR_CODES.UNKNOWN_ERROR, status: xhr.status }))
        return
      }
      const error = (payload as ErrorEnvelope | undefined)?.error
      const code =
        error && isClientErrorCode(error.code) ? error.code : fallbackCodeForStatus(xhr.status)
      reject(
        new ApiClientError({
          code,
          status: xhr.status,
          details: Array.isArray(error?.details) ? error.details : [],
          traceId: error?.traceId,
        }),
      )
    })
    xhr.addEventListener('error', () =>
      reject(new ApiClientError({ code: ERROR_CODES.NETWORK_ERROR, status: 0 })),
    )
    xhr.addEventListener('timeout', () =>
      reject(new ApiClientError({ code: ERROR_CODES.NETWORK_ERROR, status: 0 })),
    )

    const form = new FormData()
    form.append('kind', kind)
    form.append('file', file)
    xhr.send(form)
  })
}

export const assetsApi = {
  listAssets,
  uploadAsset,
  deleteAsset,
}
