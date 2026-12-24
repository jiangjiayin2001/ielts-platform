import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PageMeta, StudentDetail, StudentSummary } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import StudentListView from '../views/admin/StudentListView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const STUDENT_ID = '7f2c9e18-3b5a-4d6f-9c21-0a8e5b1d4f33'

function makeStudent(overrides: Partial<StudentSummary> = {}): StudentSummary {
  return {
    id: STUDENT_ID,
    emailMasked: 'l***r@example.com',
    displayName: '小明',
    status: 'ACTIVE',
    role: 'STUDENT',
    createdAt: '2026-12-24T08:00:00Z',
    lastLoginAt: '2026-12-24T09:30:00Z',
    ...overrides,
  }
}

function makeDetail(overrides: Partial<StudentDetail> = {}): StudentDetail {
  return {
    id: STUDENT_ID,
    emailMasked: 'l***r@example.com',
    displayName: '小明',
    status: 'SUSPENDED',
    role: 'STUDENT',
    timezone: 'Asia/Shanghai',
    locale: 'zh-CN',
    createdAt: '2026-12-24T08:00:00Z',
    activeSessionCount: 0,
    ...overrides,
  }
}

function listEnvelope(items: StudentSummary[] = [makeStudent()], page: Partial<PageMeta> = {}) {
  return successEnvelope({
    items,
    page: {
      page: 0,
      size: 20,
      totalElements: items.length,
      totalPages: items.length > 0 ? 1 : 0,
      ...page,
    },
  })
}

function requestUrl(fetchMock: ReturnType<typeof stubFetch>, index = 0): URL {
  return new URL(String(fetchMock.mock.calls[index][0]), 'http://localhost')
}

async function mountList(initialQuery: Record<string, string> = {}) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_STUDENTS, component: { template: '<div />' } },
      { path: `${ROUTES.ADMIN_STUDENTS}/:id`, component: { template: '<div />' } },
      { path: ROUTES.ADMIN_HOME, component: { template: '<div />' } },
    ],
  })
  await router.push({ path: ROUTES.ADMIN_STUDENTS, query: initialQuery })
  await router.isReady()
  const wrapper = mount(StudentListView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('管理员学员列表页', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('每页条数只提供 20 / 50 / 100，切换后按所选条数请求；URL 非法值收敛回默认', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ body: listEnvelope() }))
    const { wrapper } = await mountList()

    const sizeSelect = wrapper.get('[data-testid="page-size"]')
    const optionTexts = sizeSelect.findAll('option').map((option) => option.text())
    const optionValues = sizeSelect
      .findAll('option')
      .map((option) => (option.element as HTMLOptionElement).value)
    expect(optionTexts).toEqual(['20 条', '50 条', '100 条'])
    expect(optionValues).toEqual(['20', '50', '100'])

    await sizeSelect.setValue('100')
    await flushPromises()
    const switched = requestUrl(fetchMock, fetchMock.mock.calls.length - 1)
    expect(switched.searchParams.get('size')).toBe('100')
    expect(switched.searchParams.get('page')).toBe('0')

    const fetchMock2 = stubFetch(async () => mockResponse({ body: listEnvelope() }))
    await mountList({ size: '500', page: '-3', sort: 'password', status: 'DELETED' })
    const sanitized = requestUrl(fetchMock2)
    expect(sanitized.searchParams.get('size')).toBe('20')
    expect(sanitized.searchParams.get('page')).toBe('0')
    expect(sanitized.searchParams.get('sort')).toBe('-createdAt')
    expect(sanitized.searchParams.has('status')).toBe(false)
  })

  it('表头排序三次点击：-displayName → displayName → 回到默认 -createdAt', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ body: listEnvelope() }))
    const { wrapper } = await mountList()

    expect(wrapper.get('[data-testid="sort-createdAt"]').attributes('data-sort-direction')).toBe(
      'desc',
    )
    expect(wrapper.get('[data-testid="sort-displayName"]').attributes('data-sort-direction')).toBe(
      'none',
    )

    const header = () => wrapper.get('[data-testid="sort-displayName"]')

    await header().trigger('click')
    await flushPromises()
    expect(header().attributes('data-sort-direction')).toBe('desc')
    expect(requestUrl(fetchMock, fetchMock.mock.calls.length - 1).searchParams.get('sort')).toBe(
      '-displayName',
    )

    await header().trigger('click')
    await flushPromises()
    expect(header().attributes('data-sort-direction')).toBe('asc')
    expect(requestUrl(fetchMock, fetchMock.mock.calls.length - 1).searchParams.get('sort')).toBe(
      'displayName',
    )

    await header().trigger('click')
    await flushPromises()
    expect(header().attributes('data-sort-direction')).toBe('none')
    expect(wrapper.get('[data-testid="sort-createdAt"]').attributes('data-sort-direction')).toBe(
      'desc',
    )
    expect(requestUrl(fetchMock, fetchMock.mock.calls.length - 1).searchParams.get('sort')).toBe(
      '-createdAt',
    )
  })

  it('停用确认框：未填写原因时确认按钮禁用，填写原因后可提交并局部刷新列表', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        return mockResponse({ body: successEnvelope({ student: makeDetail() }) })
      }
      return mockResponse({ body: listEnvelope() })
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="toggle-status-button"]').trigger('click')
    expect(wrapper.find('[data-testid="status-dialog"]').exists()).toBe(true)

    const confirmButton = () => wrapper.get('[data-testid="status-dialog-confirm"]')
    expect(confirmButton().attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="suspend-reason"]').setValue('   ')
    expect(confirmButton().attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="suspend-reason"]').setValue('多次违反社区规范')
    expect(confirmButton().attributes('disabled')).toBeUndefined()

    await confirmButton().trigger('click')
    await flushPromises()

    const patchCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')
    expect(patchCall).toBeTruthy()
    expect(JSON.parse(String(patchCall?.[1]?.body))).toEqual({
      status: 'SUSPENDED',
      reason: '多次违反社区规范',
      expectedStatus: 'ACTIVE',
    })
    expect(wrapper.find('[data-testid="status-dialog"]').exists()).toBe(false)
    // 初次列表 + PATCH + 局部刷新列表
    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toContain('已停用')
  })

  it('导出遇到 EXPORT_TOO_LARGE 时显示对应中文文案', async () => {
    const fetchMock = stubFetch(async (input) => {
      if (String(input).includes('/v1/admin/students/export')) {
        return mockResponse({ status: 400, body: errorEnvelope(ERROR_CODES.EXPORT_TOO_LARGE) })
      }
      return mockResponse({ body: listEnvelope() })
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="export-button"]').trigger('click')
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true)

    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()

    const notice = wrapper.get('[data-testid="page-notice"]')
    expect(notice.text()).toBe('数据量过大，请先缩小筛选范围')
    expect(notice.attributes('role')).toBe('alert')
    expect(wrapper.text()).not.toContain('Sensitive English')
    expect(
      fetchMock.mock.calls.some(([input]) => String(input).includes('/v1/admin/students/export')),
    ).toBe(true)
  })

  it('搜索输入 300ms 防抖后请求，回车立即触发搜索', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ body: listEnvelope() }))
    const { wrapper } = await mountList()
    expect(fetchMock).toHaveBeenCalledTimes(1)

    const input = wrapper.get('[data-testid="search-input"]')
    await input.setValue('小明')
    expect(fetchMock).toHaveBeenCalledTimes(1)

    await new Promise((resolve) => setTimeout(resolve, 350))
    await flushPromises()
    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(requestUrl(fetchMock, 1).searchParams.get('query')).toBe('小明')

    await input.setValue('小红')
    await input.trigger('keyup.enter')
    await flushPromises()
    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(requestUrl(fetchMock, 2).searchParams.get('query')).toBe('小红')
  })

  it('空列表显示“没有符合条件的学员”，加载失败显示中文错误码与重试按钮', async () => {
    stubFetch(async () => mockResponse({ body: listEnvelope([]) }))
    const { wrapper } = await mountList()
    expect(wrapper.get('[data-testid="empty-state"]').text()).toBe('没有符合条件的学员')

    let shouldFail = true
    stubFetch(async () => {
      if (shouldFail) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({ body: listEnvelope() })
    })
    const { wrapper: errorWrapper } = await mountList()
    const errorBlock = errorWrapper.get('[data-testid="list-error"]')
    expect(errorBlock.text()).toContain('服务暂时不可用，请稍后重试')
    expect(errorBlock.text()).not.toContain('Sensitive English')

    shouldFail = false
    await errorWrapper.get('[data-testid="retry-button"]').trigger('click')
    await flushPromises()
    expect(errorWrapper.find('[data-testid="list-error"]').exists()).toBe(false)
    expect(errorWrapper.findAll('[data-testid="student-row"]')).toHaveLength(1)
  })

  it('渲染脱敏邮箱、状态徽章、空最近登录占位与详情链接', async () => {
    stubFetch(async () =>
      mockResponse({
        body: listEnvelope([
          makeStudent(),
          makeStudent({
            id: '11111111-2222-4333-8444-555555555555',
            displayName: '小红',
            emailMasked: 'x***g@example.com',
            status: 'SUSPENDED',
            lastLoginAt: undefined,
          }),
        ]),
      }),
    )
    const { wrapper } = await mountList()
    const rows = wrapper.findAll('[data-testid="student-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0].get('[data-testid="cell-emailMasked"]').text()).toBe('l***r@example.com')
    expect(rows[0].get('[data-testid="cell-status"]').classes()).toContain('status-badge--active')
    expect(rows[0].get('[data-testid="detail-link"]').attributes('href')).toBe(
      `${ROUTES.ADMIN_STUDENTS}/${STUDENT_ID}`,
    )
    expect(rows[1].get('[data-testid="cell-status"]').classes()).toContain(
      'status-badge--suspended',
    )
    expect(rows[1].get('[data-testid="cell-lastLoginAt"]').text()).toBe('—')
    expect(rows[1].get('[data-testid="toggle-status-button"]').text()).toBe('启用')
  })

  it('并发冲突 409：关闭弹窗、提示已被其他管理员修改并按当前筛选/分页/排序重新拉取列表', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        return mockResponse({ status: 409, body: errorEnvelope('STUDENT_STATUS_CONFLICT') })
      }
      return mockResponse({ body: listEnvelope() })
    })
    const { wrapper } = await mountList({
      page: '1',
      size: '50',
      status: 'ACTIVE',
      sort: 'displayName',
    })

    await wrapper.get('[data-testid="toggle-status-button"]').trigger('click')
    await wrapper.get('[data-testid="suspend-reason"]').setValue('多次违反社区规范')
    await wrapper.get('[data-testid="status-dialog-confirm"]').trigger('click')
    await flushPromises()

    // 弹窗关闭，页面提示为错误码中文映射文案，且不出现后端英文 message。
    expect(wrapper.find('[data-testid="status-dialog"]').exists()).toBe(false)
    const notice = wrapper.get('[data-testid="page-notice"]')
    expect(notice.text()).toBe('该学员状态已被其他管理员修改，已为你刷新最新数据')
    expect(notice.attributes('role')).toBe('alert')
    expect(wrapper.text()).not.toContain('Sensitive English')

    // 请求序列：首次列表 GET → 带 expectedStatus 的 PATCH → 409 后重新 GET 列表。
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(['GET', 'PATCH', 'GET'])
    const patchBody = JSON.parse(String(fetchMock.mock.calls[1][1]?.body))
    expect(patchBody).toEqual({
      status: 'SUSPENDED',
      reason: '多次违反社区规范',
      expectedStatus: 'ACTIVE',
    })
    const reloaded = requestUrl(fetchMock, 2)
    expect(reloaded.pathname).toBe('/api/v1/admin/students')
    expect(reloaded.searchParams.get('page')).toBe('1')
    expect(reloaded.searchParams.get('size')).toBe('50')
    expect(reloaded.searchParams.get('status')).toBe('ACTIVE')
    expect(reloaded.searchParams.get('sort')).toBe('displayName')
    // 冲突场景不展示成功提示，也不停留在旧的提交中状态。
    expect(wrapper.get('[data-testid="page-notice"]').classes()).toContain('page-notice--error')
  })

  it('停用确认连续点击两次只发出一次 PATCH 请求，提交中确认按钮禁用', async () => {
    let resolvePatch: ((response: Response) => void) | undefined
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        return await new Promise<Response>((resolve) => {
          resolvePatch = resolve
        })
      }
      return mockResponse({ body: listEnvelope() })
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="toggle-status-button"]').trigger('click')
    await wrapper.get('[data-testid="suspend-reason"]').setValue('多次违反社区规范')
    const confirmButton = wrapper.get('[data-testid="status-dialog-confirm"]')
    await confirmButton.trigger('click')
    await confirmButton.trigger('click')
    await flushPromises()

    const patchCalls = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'PATCH')
    expect(patchCalls()).toHaveLength(1)
    expect(confirmButton.attributes('disabled')).toBeDefined()

    resolvePatch?.(mockResponse({ body: successEnvelope({ student: makeDetail() }) }))
    await flushPromises()

    expect(patchCalls()).toHaveLength(1)
    expect(wrapper.find('[data-testid="status-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toContain('已停用')
  })
})
