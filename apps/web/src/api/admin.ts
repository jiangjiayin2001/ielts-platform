import { STUDENT_STATUS_SUSPENDED } from '../constants/admin'
import { ERROR_CODES } from '../constants/errorCodes'
import { ApiClientError, request } from './http'
import type { PracticeHistoryData } from './practice'
import type {
  StudentDetail,
  StudentListData,
  StudentStatus,
  StudentStatusUpdateRequest,
} from './types'

export interface StudentListParams {
  page?: number
  size?: number
  query?: string
  status?: StudentStatus
  sort?: string
}

export interface StudentExportParams {
  query?: string
  status?: StudentStatus
}

/** 空值不进入查询串，避免向后端发送空筛选条件。 */
function buildQuery(params: object): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (typeof value !== 'string' && typeof value !== 'number') continue
    if (value === '') continue
    search.set(key, String(value))
  }
  const encoded = search.toString()
  return encoded ? `?${encoded}` : ''
}

function parseExportFilename(disposition: string | null): string | null {
  if (!disposition) return null
  const extended = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(disposition)?.[1]
  if (extended) {
    try {
      return decodeURIComponent(extended.trim().replace(/^"|"$/g, '')) || null
    } catch {
      // 非法百分号编码时回落到普通 filename 解析。
    }
  }
  const plain = /filename\s*=\s*(?:"([^"]+)"|([^;]+))/i.exec(disposition)
  const filename = (plain?.[1] ?? plain?.[2])?.trim()
  return filename || null
}

function fallbackExportFilename(): string {
  const date = new Date().toISOString().slice(0, 10).replace(/-/g, '')
  return `students-${date}.csv`
}

function triggerBlobDownload(blob: Blob, filename: string): void {
  if (typeof URL.createObjectURL !== 'function') return
  const objectUrl = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = objectUrl
  anchor.download = filename
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  try {
    anchor.click()
  } finally {
    anchor.remove()
    URL.revokeObjectURL?.(objectUrl)
  }
}

/** 管理员学员管理接口，路径与字段严格对齐 contracts/openapi/platform.yaml 的 Admin tag。 */
export const adminApi = {
  async listStudents(params: StudentListParams = {}): Promise<StudentListData> {
    const envelope = await request<StudentListData>(`/v1/admin/students${buildQuery(params)}`, {
      method: 'GET',
    })
    return envelope.data
  },

  async getStudent(id: string): Promise<StudentDetail> {
    const envelope = await request<{ student: StudentDetail }>(
      `/v1/admin/students/${encodeURIComponent(id)}`,
      { method: 'GET' },
    )
    return envelope.data.student
  },

  async getStudentPracticeHistory(id: string): Promise<PracticeHistoryData> {
    const envelope = await request<PracticeHistoryData>(
      `/v1/admin/students/${encodeURIComponent(id)}/practice-history`,
      { method: 'GET' },
    )
    return envelope.data
  },

  async updateStudentStatus(id: string, body: StudentStatusUpdateRequest): Promise<StudentDetail> {
    const reason = body.reason?.trim()
    if (body.status === STUDENT_STATUS_SUSPENDED && !reason) {
      throw new ApiClientError({ code: ERROR_CODES.VALIDATION_ERROR, status: 400 })
    }
    const payload: StudentStatusUpdateRequest = { status: body.status }
    if (reason) payload.reason = reason
    // 仅当调用方显式提供旧状态时才发送；不传时保持旧契约兼容行为。
    if (body.expectedStatus !== undefined) payload.expectedStatus = body.expectedStatus
    const envelope = await request<{ student: StudentDetail }>(
      `/v1/admin/students/${encodeURIComponent(id)}/status`,
      { method: 'PATCH', body: payload },
    )
    return envelope.data.student
  },

  async exportStudents(params: StudentExportParams = {}): Promise<string> {
    let disposition: string | null = null
    const envelope = await request<Blob>(`/v1/admin/students/export${buildQuery(params)}`, {
      method: 'GET',
      headers: { Accept: 'text/csv' },
      responseType: 'blob',
      onResponse: (response) => {
        disposition = response.headers.get('Content-Disposition')
      },
    })
    const filename = parseExportFilename(disposition) ?? fallbackExportFilename()
    triggerBlobDownload(envelope.data, filename)
    return filename
  },
}
