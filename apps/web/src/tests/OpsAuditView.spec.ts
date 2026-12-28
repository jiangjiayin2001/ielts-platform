import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { OpsAuditListData } from '../api/types'
import OpsAuditView from '../views/ops/OpsAuditView.vue'
import { mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

enableAutoUnmount(afterEach)

function makeAuditData(overrides: Partial<OpsAuditListData> = {}): OpsAuditListData {
  return {
    items: [
      {
        id: '8f1c2a4e-0000-4000-8000-000000000001',
        occurredAt: '2026-12-28T07:00:00Z',
        actorUserId: '11111111-1111-4111-8111-111111111111',
        actorEmail: 'admin@ielts.local',
        actorRole: 'ADMIN',
        action: 'ACCOUNT_CREATED',
        targetUserId: null,
        targetEmail: null,
        result: 'SUCCESS',
        ipAddress: '10.0.0.1',
        traceId: 'trace-1',
        note: '创建学员账号',
      },
    ],
    page: { page: 1, pageSize: 20, total: 1, totalPages: 1 },
    counts: { success: 1, failure: 0, total: 1 },
    ...overrides,
  }
}

function setupAuditFetch(data: OpsAuditListData = makeAuditData()) {
  return stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/api/v1/ops/audit')) {
      return mockResponse({ body: successEnvelope(data) })
    }
    return mockResponse({ status: 404, body: {} })
  })
}

async function mountAuditView() {
  const wrapper = mount(OpsAuditView)
  await flushPromises()
  await flushPromises()
  return wrapper
}

describe('运维审计日志页 OpsAuditView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('默认查询带时间范围参数并渲染统计与表格行', async () => {
    const fetchMock = setupAuditFetch()
    const wrapper = await mountAuditView()

    const firstUrl = String(fetchMock.mock.calls[0][0])
    expect(firstUrl).toContain('/api/v1/ops/audit')
    expect(firstUrl).toContain('from=')
    expect(firstUrl).toContain('page=1')

    expect(wrapper.get('[data-testid="ops-audit-count-success"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="ops-audit-count-failure"]').text()).toBe('0')
    expect(wrapper.get('[data-testid="ops-audit-count-total"]').text()).toBe('1')
    expect(wrapper.text()).toContain('admin@ielts.local')
    expect(wrapper.text()).toContain('ACCOUNT_CREATED')
    expect(wrapper.text()).toContain('成功')
  })

  it('无数据时显示空态文案', async () => {
    setupAuditFetch(
      makeAuditData({
        items: [],
        page: { page: 1, pageSize: 20, total: 0, totalPages: 0 },
        counts: { success: 0, failure: 0, total: 0 },
      }),
    )
    const wrapper = await mountAuditView()

    expect(wrapper.get('[data-testid="ops-audit-empty"]').text()).toBe('筛选条件下没有审计记录')
  })

  it('填写动作并提交后按新的动作前缀重新查询', async () => {
    const fetchMock = setupAuditFetch()
    const wrapper = await mountAuditView()

    await wrapper.get('[data-testid="ops-audit-action"]').setValue('ACCOUNT_')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await flushPromises()

    const lastUrl = String(fetchMock.mock.calls[fetchMock.mock.calls.length - 1][0])
    expect(lastUrl).toContain('action=ACCOUNT_')
    expect(lastUrl).toContain('page=1')
  })

  it('重置后清空筛选并回到默认时间范围', async () => {
    const fetchMock = setupAuditFetch()
    const wrapper = await mountAuditView()

    await wrapper.get('[data-testid="ops-audit-keyword"]').setValue('trace-1')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.get('[data-testid="ops-audit-reset"]').trigger('click')
    await flushPromises()
    await flushPromises()

    const lastUrl = String(fetchMock.mock.calls[fetchMock.mock.calls.length - 1][0])
    expect(lastUrl).not.toContain('keyword=')
    expect(
      (wrapper.get('[data-testid="ops-audit-keyword"]').element as HTMLInputElement).value,
    ).toBe('')
  })
})
