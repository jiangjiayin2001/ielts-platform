import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { StudentDetail } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import StudentDetailView from '../views/admin/StudentDetailView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const STUDENT_ID = '7f2c9e18-3b5a-4d6f-9c21-0a8e5b1d4f33'

function makeDetail(overrides: Partial<StudentDetail> = {}): StudentDetail {
  return {
    id: STUDENT_ID,
    emailMasked: 'l***r@example.com',
    displayName: '小明',
    status: 'ACTIVE',
    role: 'STUDENT',
    timezone: 'Asia/Shanghai',
    locale: 'zh-CN',
    createdAt: '2026-12-24T08:00:00Z',
    lastLoginAt: '2026-12-24T09:30:00Z',
    activeSessionCount: 2,
    ...overrides,
  }
}

async function mountDetail(id = STUDENT_ID) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_STUDENTS, component: { template: '<div>list</div>' } },
      { path: `${ROUTES.ADMIN_STUDENTS}/:id`, component: StudentDetailView },
    ],
  })
  await router.push(`${ROUTES.ADMIN_STUDENTS}/${id}`)
  await router.isReady()
  const wrapper = mount(StudentDetailView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('管理员学员详情页', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('STUDENT_NOT_FOUND 时展示“该学员不存在或已被移除”与返回列表入口', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ status: 404, body: errorEnvelope(ERROR_CODES.STUDENT_NOT_FOUND) }),
    )
    const { wrapper } = await mountDetail()

    expect(String(fetchMock.mock.calls[0][0])).toContain(`/api/v1/admin/students/${STUDENT_ID}`)
    expect(wrapper.find('[data-testid="student-not-found"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="not-found-message"]').text()).toBe('该学员不存在或已被移除')
    expect(wrapper.text()).not.toContain('Sensitive English')
    expect(wrapper.get('[data-testid="back-to-list"]').attributes('href')).toBe(
      ROUTES.ADMIN_STUDENTS,
    )
    expect(wrapper.find('[data-testid="detail-displayName"]').exists()).toBe(false)
  })

  it('展示脱敏资料与活跃会话数，学习数据只显示 M2 占位文案', async () => {
    stubFetch(async () => mockResponse({ body: successEnvelope({ student: makeDetail() }) }))
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-displayName"]').text()).toBe('小明')
    expect(wrapper.get('[data-testid="detail-emailMasked"]').text()).toBe('l***r@example.com')
    expect(wrapper.get('[data-testid="detail-status"]').text()).toBe('正常')
    expect(wrapper.get('[data-testid="detail-role"]').text()).toBe('学员')
    expect(wrapper.get('[data-testid="detail-timezone"]').text()).toBe('Asia/Shanghai')
    expect(wrapper.get('[data-testid="detail-locale"]').text()).toBe('zh-CN')
    expect(wrapper.get('[data-testid="detail-activeSessionCount"]').text()).toBe('2')
    expect(wrapper.get('[data-testid="detail-createdAt"]').text()).not.toBe('—')
    expect(wrapper.get('[data-testid="learning-placeholder"]').text()).toBe(
      '学习记录模块尚未上线（M2 计划）',
    )
    expect(wrapper.findAll('[data-testid="metric-value"]')).toHaveLength(0)
  })

  it('最近登录为空时显示占位符', async () => {
    stubFetch(async () =>
      mockResponse({ body: successEnvelope({ student: makeDetail({ lastLoginAt: undefined }) }) }),
    )
    const { wrapper } = await mountDetail()
    expect(wrapper.get('[data-testid="detail-lastLoginAt"]').text()).toBe('—')
  })

  it('详情页停用需填写原因，成功后状态原地更新；启用仅需确认', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body)) as { status: string }
        return mockResponse({
          body: successEnvelope({
            student: makeDetail({ status: body.status === 'SUSPENDED' ? 'SUSPENDED' : 'ACTIVE' }),
          }),
        })
      }
      return mockResponse({ body: successEnvelope({ student: makeDetail() }) })
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="detail-toggle-status"]').trigger('click')
    expect(
      wrapper.get('[data-testid="status-dialog-confirm"]').attributes('disabled'),
    ).toBeDefined()
    await wrapper.get('[data-testid="suspend-reason"]').setValue('违规刷分')
    expect(
      wrapper.get('[data-testid="status-dialog-confirm"]').attributes('disabled'),
    ).toBeUndefined()
    await wrapper.get('[data-testid="status-dialog-confirm"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="detail-status"]').text()).toBe('已停用')
    expect(wrapper.get('[data-testid="detail-toggle-status"]').text()).toBe('启用')
    const suspendCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')
    expect(JSON.parse(String(suspendCall?.[1]?.body))).toEqual({
      status: 'SUSPENDED',
      reason: '违规刷分',
      expectedStatus: 'ACTIVE',
    })

    await wrapper.get('[data-testid="detail-toggle-status"]').trigger('click')
    expect(wrapper.find('[data-testid="suspend-reason"]').exists()).toBe(false)
    expect(
      wrapper.get('[data-testid="status-dialog-confirm"]').attributes('disabled'),
    ).toBeUndefined()
    await wrapper.get('[data-testid="status-dialog-confirm"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="detail-status"]').text()).toBe('正常')
    expect(wrapper.get('[data-testid="detail-notice"]').text()).toBe('已启用该学员账号')
    const activateCall = fetchMock.mock.calls.filter(([, init]) => init?.method === 'PATCH')[1]
    expect(JSON.parse(String(activateCall?.[1]?.body))).toEqual({
      status: 'ACTIVE',
      expectedStatus: 'SUSPENDED',
    })
  })

  it('并发冲突 409：关闭弹窗、提示已被其他管理员修改并重新拉取详情', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        return mockResponse({ status: 409, body: errorEnvelope('STUDENT_STATUS_CONFLICT') })
      }
      return mockResponse({ body: successEnvelope({ student: makeDetail() }) })
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="detail-toggle-status"]').trigger('click')
    await wrapper.get('[data-testid="suspend-reason"]').setValue('违规刷分')
    await wrapper.get('[data-testid="status-dialog-confirm"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="status-dialog"]').exists()).toBe(false)
    const notice = wrapper.get('[data-testid="detail-notice"]')
    expect(notice.text()).toBe('该学员状态已被其他管理员修改，已为你刷新最新数据')
    expect(notice.attributes('role')).toBe('alert')
    expect(notice.classes()).toContain('page-notice--error')
    expect(wrapper.text()).not.toContain('Sensitive English')

    // 请求序列：首次详情 GET → 带 expectedStatus 的 PATCH → 409 后重新 GET 详情。
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(['GET', 'PATCH', 'GET'])
    expect(JSON.parse(String(fetchMock.mock.calls[1][1]?.body))).toEqual({
      status: 'SUSPENDED',
      reason: '违规刷分',
      expectedStatus: 'ACTIVE',
    })
    expect(String(fetchMock.mock.calls[2][0])).toContain(`/api/v1/admin/students/${STUDENT_ID}`)
    expect(wrapper.get('[data-testid="detail-status"]').text()).toBe('正常')
  })
})
