import { afterEach, describe, expect, it, vi } from 'vitest'

import { adminApi } from '../api/admin'
import { ApiClientError, setAuthHooks } from '../api/http'
import { ERROR_CODES } from '../constants/errorCodes'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const STUDENT_ID = '7f2c9e18-3b5a-4d6f-9c21-0a8e5b1d4f33'

function setupAuthHooks() {
  setAuthHooks({
    getAccessToken: () => 'access-token-1',
    getRefreshToken: () => null,
    onTokensRefreshed: vi.fn(),
    onSessionExpired: vi.fn(),
  })
}

function requestUrl(fetchMock: ReturnType<typeof stubFetch>, index = 0): URL {
  return new URL(String(fetchMock.mock.calls[index][0]), 'http://localhost')
}

describe('adminApi', () => {
  afterEach(() => {
    setAuthHooks(null)
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('列表请求：关键字与状态参数正确编码，空参数不出现在 URL 中', async () => {
    setupAuthHooks()
    const fetchMock = stubFetch(async () =>
      mockResponse({
        body: successEnvelope({
          items: [],
          page: { page: 0, size: 20, totalElements: 0, totalPages: 0 },
        }),
      }),
    )

    await adminApi.listStudents({
      page: 0,
      size: 50,
      query: '张 三&x=1',
      status: 'SUSPENDED',
      sort: '-displayName',
    })

    const encodedUrl = requestUrl(fetchMock)
    expect(encodedUrl.pathname).toBe('/api/v1/admin/students')
    expect(encodedUrl.searchParams.get('query')).toBe('张 三&x=1')
    expect(encodedUrl.searchParams.get('status')).toBe('SUSPENDED')
    expect(encodedUrl.searchParams.get('page')).toBe('0')
    expect(encodedUrl.searchParams.get('size')).toBe('50')
    expect(encodedUrl.searchParams.get('sort')).toBe('-displayName')
    expect(String(fetchMock.mock.calls[0][0])).toContain('query=%E5%BC%A0+%E4%B8%89%26x%3D1')

    await adminApi.listStudents({
      page: 1,
      size: 20,
      query: '',
      status: undefined,
      sort: undefined,
    })
    const rawEmpty = String(fetchMock.mock.calls[1][0])
    expect(rawEmpty).toContain('page=1')
    expect(rawEmpty).not.toContain('query=')
    expect(rawEmpty).not.toContain('status=')
    expect(rawEmpty).not.toContain('sort=')
  })

  it('停用（SUSPENDED）缺少原因时在请求层拒绝，不发起网络请求', async () => {
    setupAuthHooks()
    const fetchMock = stubFetch(async () => mockResponse({ body: successEnvelope({}) }))

    await expect(
      adminApi.updateStudentStatus(STUDENT_ID, { status: 'SUSPENDED', reason: '   ' }),
    ).rejects.toMatchObject({ code: ERROR_CODES.VALIDATION_ERROR })
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('停用带原因时 PATCH 到 status 接口并返回学员详情；启用不带 reason', async () => {
    setupAuthHooks()
    const detail = {
      id: STUDENT_ID,
      emailMasked: 'l***r@example.com',
      displayName: '小明',
      status: 'SUSPENDED',
      role: 'STUDENT',
      timezone: 'Asia/Shanghai',
      locale: 'zh-CN',
      createdAt: '2026-12-24T08:00:00Z',
      activeSessionCount: 0,
    }
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ student: detail }) }),
    )

    const suspended = await adminApi.updateStudentStatus(STUDENT_ID, {
      status: 'SUSPENDED',
      reason: '  违规内容  ',
    })
    expect(suspended.status).toBe('SUSPENDED')
    const firstInit = fetchMock.mock.calls[0][1]
    expect(firstInit?.method).toBe('PATCH')
    expect(requestUrl(fetchMock).pathname).toBe(`/api/v1/admin/students/${STUDENT_ID}/status`)
    expect(JSON.parse(String(firstInit?.body))).toEqual({
      status: 'SUSPENDED',
      reason: '违规内容',
    })

    await adminApi.updateStudentStatus(STUDENT_ID, { status: 'ACTIVE' })
    expect(JSON.parse(String(fetchMock.mock.calls[1][1]?.body))).toEqual({ status: 'ACTIVE' })
  })

  it('导出 CSV：解析 Content-Disposition 文件名并触发 blob 下载后回收 URL', async () => {
    setupAuthHooks()
    const fetchMock = stubFetch(
      async () =>
        new Response('id,email\n1,l***r@example.com\n', {
          status: 200,
          headers: {
            'Content-Type': 'text/csv',
            'Content-Disposition': 'attachment; filename="students-20261224T093000Z.csv"',
          },
        }),
    )
    const urlWithBlob = URL as unknown as {
      createObjectURL?: (blob: Blob) => string
      revokeObjectURL?: (url: string) => void
    }
    const originalCreate = urlWithBlob.createObjectURL
    const originalRevoke = urlWithBlob.revokeObjectURL
    urlWithBlob.createObjectURL = vi.fn(() => 'blob:mock-url')
    urlWithBlob.revokeObjectURL = vi.fn()
    let clickedDownload = ''
    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      clickedDownload = this.download
    })

    try {
      const filename = await adminApi.exportStudents({ query: '小明', status: 'ACTIVE' })
      expect(filename).toBe('students-20261224T093000Z.csv')
      expect(clickedDownload).toBe('students-20261224T093000Z.csv')
      expect(urlWithBlob.revokeObjectURL).toHaveBeenCalledWith('blob:mock-url')
      const exportUrl = requestUrl(fetchMock)
      expect(exportUrl.pathname).toBe('/api/v1/admin/students/export')
      expect(exportUrl.searchParams.get('query')).toBe('小明')
      expect(exportUrl.searchParams.get('status')).toBe('ACTIVE')

      // 缺少 Content-Disposition 时回落到 students-<yyyyMMdd>.csv
      clickSpy.mockClear()
      const fetchMock2 = stubFetch(async () => new Response('id\n', { status: 200 }))
      const fallback = await adminApi.exportStudents({})
      expect(fallback).toMatch(/^students-\d{8}\.csv$/)
      expect(String(fetchMock2.mock.calls[0][0])).toBe('/api/v1/admin/students/export')
    } finally {
      urlWithBlob.createObjectURL = originalCreate
      urlWithBlob.revokeObjectURL = originalRevoke
    }
  })

  it('状态变更透传 expectedStatus：有值才出现在 PATCH body，未提供时不发送该字段', async () => {
    setupAuthHooks()
    const detail = {
      id: STUDENT_ID,
      emailMasked: 'l***r@example.com',
      displayName: '小明',
      status: 'SUSPENDED',
      role: 'STUDENT',
      timezone: 'Asia/Shanghai',
      locale: 'zh-CN',
      createdAt: '2026-12-24T08:00:00Z',
      activeSessionCount: 0,
    }
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ student: detail }) }),
    )

    await adminApi.updateStudentStatus(STUDENT_ID, {
      status: 'SUSPENDED',
      reason: '违规内容',
      expectedStatus: 'ACTIVE',
    })
    expect(JSON.parse(String(fetchMock.mock.calls[0][1]?.body))).toEqual({
      status: 'SUSPENDED',
      reason: '违规内容',
      expectedStatus: 'ACTIVE',
    })

    await adminApi.updateStudentStatus(STUDENT_ID, {
      status: 'ACTIVE',
      expectedStatus: 'SUSPENDED',
    })
    expect(JSON.parse(String(fetchMock.mock.calls[1][1]?.body))).toEqual({
      status: 'ACTIVE',
      expectedStatus: 'SUSPENDED',
    })

    await adminApi.updateStudentStatus(STUDENT_ID, { status: 'ACTIVE' })
    const rawWithoutExpected = String(fetchMock.mock.calls[2][1]?.body)
    expect(JSON.parse(rawWithoutExpected)).toEqual({ status: 'ACTIVE' })
    expect(rawWithoutExpected).not.toContain('expectedStatus')
  })

  it('409 STUDENT_STATUS_CONFLICT 归一化为映射的中文文案，不暴露后端英文 message', async () => {
    setupAuthHooks()
    stubFetch(async () =>
      mockResponse({ status: 409, body: errorEnvelope('STUDENT_STATUS_CONFLICT') }),
    )

    let caught: unknown
    try {
      await adminApi.updateStudentStatus(STUDENT_ID, {
        status: 'SUSPENDED',
        reason: '违规内容',
        expectedStatus: 'ACTIVE',
      })
    } catch (error) {
      caught = error
    }
    expect(caught).toBeInstanceOf(ApiClientError)
    const clientError = caught as ApiClientError
    expect(clientError.code).toBe(ERROR_CODES.STUDENT_STATUS_CONFLICT)
    expect(clientError.status).toBe(409)
    expect(clientError.message).toBe('该学员状态已被其他管理员修改，已为你刷新最新数据')
    expect(clientError.message).not.toContain('Sensitive English')
  })

  it('导出超出上限时抛出归一化错误（EXPORT_TOO_LARGE）', async () => {
    setupAuthHooks()
    stubFetch(async () =>
      mockResponse({ status: 400, body: errorEnvelope(ERROR_CODES.EXPORT_TOO_LARGE) }),
    )

    let caught: unknown
    try {
      await adminApi.exportStudents({})
    } catch (error) {
      caught = error
    }
    expect(caught).toBeInstanceOf(ApiClientError)
    const clientError = caught as ApiClientError
    expect(clientError.code).toBe(ERROR_CODES.EXPORT_TOO_LARGE)
    expect(clientError.message).toBe('数据量过大，请先缩小筛选范围')
    expect(clientError.message).not.toContain('Sensitive English')
  })
})
