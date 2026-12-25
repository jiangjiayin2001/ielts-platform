import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'

import type { AdminAccountCounts, AdminAccountItem, AdminAccountListData } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROLE_ADMIN } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import AccountListView from '../views/admin/AccountListView.vue'
import {
  errorEnvelope,
  makeSession,
  makeUser,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

const SELF_ID = makeUser(ROLE_ADMIN).id
const OTHER_ID = 'a4b1c2d3-e4f5-4a6b-8c7d-9e0f1a2b3c4d'

const DEFAULT_COUNTS: AdminAccountCounts = { pending: 1, active: 2, disabled: 0, locked: 1 }

function makeAccount(overrides: Partial<AdminAccountItem> = {}): AdminAccountItem {
  return {
    userId: OTHER_ID,
    email: 'learner@example.com',
    displayName: '李学员',
    role: 'STUDENT',
    status: 'ACTIVE',
    mustChangePassword: false,
    failedLoginCount: 0,
    lockedUntil: null,
    createdAt: '2026-12-20T08:00:00Z',
    lastActiveAt: null,
    ...overrides,
  }
}

function makeListData(items: AdminAccountItem[]): AdminAccountListData {
  const total = items.length
  return {
    items,
    page: { page: 1, pageSize: 20, total, totalPages: total > 0 ? 1 : 0 },
    counts: { ...DEFAULT_COUNTS },
  }
}

async function mountList() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession(ROLE_ADMIN))
  const wrapper = mount(AccountListView, { global: { plugins: [pinia] } })
  await flushPromises()
  return { wrapper, auth }
}

describe('账号管理页', () => {
  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('渲染管理员、学员与已锁定账号，角色、状态、待改密均显示中文', async () => {
    const items = [
      makeAccount({
        userId: 'admin-user-id',
        email: 'admin@example.com',
        displayName: '张管理',
        role: 'ADMIN',
        status: 'ACTIVE',
        mustChangePassword: true,
      }),
      makeAccount({
        userId: OTHER_ID,
        email: 'learner@example.com',
        displayName: '李学员',
        role: 'STUDENT',
        status: 'PENDING',
      }),
      makeAccount({
        userId: 'locked-user-id',
        email: 'locked@example.com',
        displayName: '赵锁定',
        role: 'STUDENT',
        status: 'LOCKED',
        lockedUntil: '2026-12-24T10:30:00Z',
        lastActiveAt: '2026-12-24T09:00:00Z',
      }),
    ]
    stubFetch(async () => mockResponse({ body: successEnvelope(makeListData(items)) }))
    const { wrapper } = await mountList()

    const rows = wrapper.findAll('[data-testid="account-row"]')
    expect(rows.length).toBe(3)

    expect(rows[0].get('[data-testid="cell-email"]').text()).toBe('admin@example.com')
    expect(rows[0].get('[data-testid="cell-role"]').text()).toBe('管理员')
    expect(rows[0].get('[data-testid="cell-status"]').text()).toBe('正常')
    expect(rows[0].get('[data-testid="cell-must-change"]').text()).toBe('待改密')

    expect(rows[1].get('[data-testid="cell-role"]').text()).toBe('学员')
    expect(rows[1].get('[data-testid="cell-status"]').text()).toBe('待激活')
    expect(rows[1].find('[data-testid="cell-must-change"]').exists()).toBe(false)

    expect(rows[2].get('[data-testid="cell-status"]').text()).toBe('已锁定')
    expect(rows[2].get('[data-testid="cell-status"]').attributes('title')).toContain('锁定至')
    expect(rows[2].get('[data-testid="cell-lastActiveAt"]').text()).not.toBe('—')

    expect(wrapper.get('[data-testid="account-count-pending"]').text()).toContain('1')
    expect(wrapper.get('[data-testid="account-count-active"]').text()).toContain('2')
  })

  it('角色筛选切到管理员后，请求 URL 带 role=ADMIN', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope(makeListData([makeAccount()])) }),
    )
    const { wrapper } = await mountList()
    fetchMock.mockClear()

    await wrapper.get('[data-testid="role-filter-admin"]').trigger('click')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalled()
    const url = new URL(String(fetchMock.mock.calls[0][0]), 'http://localhost')
    expect(url.pathname).toBe('/api/v1/admin/accounts')
    expect(url.searchParams.get('role')).toBe('ADMIN')
  })

  it('新建账号成功后弹窗留在初始密码视图并显示 initialPassword', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      if (String(input).includes('/v1/admin/accounts') && init?.method === 'POST') {
        return mockResponse({
          status: 201,
          body: successEnvelope({
            account: makeAccount({
              userId: 'new-user-id',
              email: 'new@example.com',
              displayName: '新学员',
              mustChangePassword: true,
            }),
            initialPassword: 'InitPass12345678',
          }),
        })
      }
      return mockResponse({ body: successEnvelope(makeListData([])) })
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="create-account-button"]').trigger('click')
    const dialog = wrapper.get('[data-testid="create-account-dialog"]')
    await dialog.get('input[name="email"]').setValue('new@example.com')
    await dialog.get('input[name="displayName"]').setValue('新学员')
    await dialog.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[data-testid="create-account-dialog"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="initial-password"]').text()).toContain('InitPass12345678')
    expect(wrapper.get('[data-testid="create-account-dialog"]').text()).toContain(
      '这个密码只显示这一次',
    )

    const postCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(postCall).toBeTruthy()
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({
      email: 'new@example.com',
      displayName: '新学员',
      role: 'STUDENT',
    })
  })

  it('新建账号遇到邮箱重复时显示中文提示且弹窗不关闭', async () => {
    stubFetch(async (input, init) => {
      if (String(input).includes('/v1/admin/accounts') && init?.method === 'POST') {
        return mockResponse({
          status: 409,
          body: errorEnvelope(ERROR_CODES.EMAIL_ALREADY_EXISTS),
        })
      }
      return mockResponse({ body: successEnvelope(makeListData([])) })
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="create-account-button"]').trigger('click')
    const dialog = wrapper.get('[data-testid="create-account-dialog"]')
    await dialog.get('input[name="email"]').setValue('learner@example.com')
    await dialog.get('input[name="displayName"]').setValue('李学员')
    await dialog.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[data-testid="create-account-dialog"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="create-account-error"]').text()).toBe('该邮箱已被注册')
    expect(wrapper.text()).not.toContain('Sensitive English')
  })

  it('自己的账号行四个操作按钮全部 disabled 且带不能操作自己的提示', async () => {
    const items = [
      makeAccount({
        userId: SELF_ID,
        email: 'admin@example.com',
        displayName: '张管理',
        role: 'ADMIN',
        status: 'ACTIVE',
      }),
      makeAccount({ userId: OTHER_ID }),
    ]
    stubFetch(async () => mockResponse({ body: successEnvelope(makeListData(items)) }))
    const { wrapper } = await mountList()

    const selfRow = wrapper.get('[data-testid="account-row"][data-self="true"]')
    const selfButtons = selfRow.findAll('button')
    expect(selfButtons.length).toBe(4)
    for (const button of selfButtons) {
      expect((button.element as HTMLButtonElement).disabled).toBe(true)
      expect(button.attributes('title')).toBe('不能操作自己的账号')
    }

    const otherRow = wrapper.get('[data-testid="account-row"][data-self="false"]')
    expect(
      (otherRow.get('[data-testid="action-status"]').element as HTMLButtonElement).disabled,
    ).toBe(false)
  })

  it('停用最后一个管理员返回 LAST_ADMIN_PROTECTED 时显示中文提示', async () => {
    stubFetch(async (input, init) => {
      if (String(input).includes('/status') && init?.method === 'PATCH') {
        return mockResponse({
          status: 409,
          body: errorEnvelope(ERROR_CODES.LAST_ADMIN_PROTECTED),
        })
      }
      return mockResponse({
        body: successEnvelope(
          makeListData([makeAccount({ userId: OTHER_ID, role: 'ADMIN', status: 'ACTIVE' })]),
        ),
      })
    })
    const { wrapper } = await mountList()

    const row = wrapper.get('[data-testid="account-row"]')
    await row.get('[data-testid="action-status"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true)

    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="confirm-dialog-error"]').text()).toBe(
      '这是最后一个可用的管理员，不能停用或降级',
    )
    expect(wrapper.text()).not.toContain('Sensitive English')
  })
})
