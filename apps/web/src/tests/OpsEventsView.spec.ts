import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { OpsEventDetail, OpsEventItem } from '../api/types'
import OpsEventsView from '../views/ops/OpsEventsView.vue'
import { mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

enableAutoUnmount(afterEach)

function makeEvent(overrides: Partial<OpsEventItem> = {}): OpsEventItem {
  return {
    eventId: 'evt-1',
    occurredAt: '2026-12-24T08:00:00Z',
    level: 'INFO',
    eventType: 'HTTP_REQUEST',
    source: 'http',
    actorUserId: null,
    actorRole: null,
    httpMethod: 'GET',
    httpPath: '/api/v1/papers',
    httpStatus: 200,
    durationMs: 35,
    traceId: 'trace-1',
    clientIp: '127.0.0.1',
    message: 'ok',
    ...overrides,
  }
}

function makeDetail(): OpsEventDetail {
  const item = makeEvent({
    eventId: 'evt-2',
    level: 'ERROR',
    eventType: 'HTTP_SERVER_ERROR',
    httpStatus: 500,
    message: '服务端异常',
    traceId: 'trace-abc-123',
  })
  return { ...item, detail: { reason: 'timeout' } }
}

function setupEventsFetch(options: { items?: OpsEventItem[] } = {}) {
  const items = options.items ?? [
    makeEvent({
      eventId: 'evt-2',
      level: 'ERROR',
      eventType: 'HTTP_SERVER_ERROR',
      httpStatus: 500,
      message: '服务端异常',
      traceId: 'trace-abc-123',
    }),
    makeEvent({ eventId: 'evt-1' }),
  ]
  const fetchMock = stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/api/v1/ops/events/')) {
      return mockResponse({ body: successEnvelope(makeDetail()) })
    }
    if (url.includes('/api/v1/ops/events')) {
      return mockResponse({
        body: successEnvelope({
          items,
          page: {
            page: 1,
            pageSize: 20,
            total: items.length,
            totalPages: items.length > 0 ? 1 : 0,
          },
          counts: { info: 1, warn: 0, error: 1, total: items.length },
        }),
      })
    }
    return mockResponse({ status: 404, body: {} })
  })
  return { fetchMock }
}

async function mountEvents() {
  const wrapper = mount(OpsEventsView)
  await flushPromises()
  await flushPromises()
  return wrapper
}

describe('运维消息流页 OpsEventsView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('列表渲染两行，级别显示中文而不是枚举名', async () => {
    setupEventsFetch()
    const wrapper = await mountEvents()

    const rows = wrapper.findAll('[data-testid="ops-event-row"]')
    expect(rows.length).toBe(2)
    expect(rows[0].text()).toContain('错误')
    expect(rows[0].text()).not.toContain('ERROR')
  })

  it('点行打开详情抽屉并显示链路 ID', async () => {
    setupEventsFetch()
    const wrapper = await mountEvents()

    expect(wrapper.findAll('[data-testid="ops-detail-drawer"]').length).toBe(0)
    await wrapper.findAll('[data-testid="ops-event-row"]')[0].trigger('click')
    await flushPromises()
    await flushPromises()

    const drawer = wrapper.get('[data-testid="ops-detail-drawer"]')
    expect(drawer.text()).toContain('trace-abc-123')
    expect(wrapper.get('[data-testid="ops-detail-trace-id"]').text()).toBe('trace-abc-123')
  })

  it('级别胶囊多选后按 level=WARN,ERROR 请求', async () => {
    const { fetchMock } = setupEventsFetch()
    const wrapper = await mountEvents()

    await wrapper.get('[data-testid="ops-level-WARN"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="ops-level-ERROR"]').trigger('click')
    await flushPromises()

    const lastCall = fetchMock.mock.calls[fetchMock.mock.calls.length - 1]
    expect(String(lastCall[0])).toContain('level=WARN,ERROR')
    expect(wrapper.get('[data-testid="ops-level-WARN"]').attributes('aria-pressed')).toBe('true')
    expect(wrapper.get('[data-testid="ops-level-ERROR"]').attributes('aria-pressed')).toBe('true')
  })

  it('空列表在筛选条件下显示筛选空态文案', async () => {
    setupEventsFetch({ items: [] })
    const wrapper = await mountEvents()

    expect(wrapper.get('[data-testid="ops-events-empty"]').text()).toBe('筛选条件下没有消息')
  })
})
