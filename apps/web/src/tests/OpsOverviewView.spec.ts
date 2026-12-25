import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { OpsMetrics } from '../api/types'
import OpsOverviewView from '../views/ops/OpsOverviewView.vue'
import { mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

enableAutoUnmount(afterEach)

function makeMetrics(overrides: Partial<OpsMetrics> = {}): OpsMetrics {
  return {
    windowHours: 24,
    generatedAt: '2026-12-24T08:00:00Z',
    totals: {
      requests: 1234,
      errors: 12,
      errorRate: 0.0097,
      slowRequests: 5,
      avgDurationMs: 120,
      p95DurationMs: 420,
    },
    levels: [
      { level: 'INFO', count: 1200 },
      { level: 'WARN', count: 22 },
      { level: 'ERROR', count: 12 },
    ],
    series: [
      { bucketStart: '2026-12-24T06:00:00Z', requests: 10, errors: 1, avgDurationMs: 100 },
      { bucketStart: '2026-12-24T07:00:00Z', requests: 41, errors: 2, avgDurationMs: 140 },
    ],
    slowestPaths: [],
    errorPaths: [],
    eventTypeCounts: [
      { eventType: 'HTTP_REQUEST', count: 1200 },
      { eventType: 'HTTP_SLOW', count: 5 },
      { eventType: 'HTTP_CLIENT_ERROR', count: 17 },
      { eventType: 'HTTP_SERVER_ERROR', count: 12 },
    ],
    ...overrides,
  }
}

function setupMetricsFetch(metrics: OpsMetrics = makeMetrics()) {
  const fetchMock = stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/api/v1/ops/metrics')) {
      return mockResponse({ body: successEnvelope(metrics) })
    }
    return mockResponse({ status: 404, body: {} })
  })
  return { fetchMock }
}

async function mountOverview() {
  const wrapper = mount(OpsOverviewView)
  await flushPromises()
  await flushPromises()
  return wrapper
}

describe('运维监控总览页 OpsOverviewView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('渲染请求总数、错误率与 P95 耗时指标卡', async () => {
    setupMetricsFetch()
    const wrapper = await mountOverview()

    expect(wrapper.get('[data-testid="ops-metric-requests"]').text()).toBe('1234')
    expect(wrapper.get('[data-testid="ops-metric-error-rate"]').text()).toBe('0.97%')
    expect(wrapper.get('[data-testid="ops-metric-p95"]').text()).toBe('420 ms')
    expect(wrapper.get('[data-testid="ops-metric-slow"]').text()).toBe('5')
  })

  it('最慢的接口为空时显示空态文案', async () => {
    setupMetricsFetch(makeMetrics({ slowestPaths: [] }))
    const wrapper = await mountOverview()

    expect(wrapper.get('[data-testid="ops-slowest-empty"]').text()).toBe('这段时间没有慢请求')
  })

  it('切换时间窗后按新的 windowHours 重新请求', async () => {
    const { fetchMock } = setupMetricsFetch()
    const wrapper = await mountOverview()

    expect(String(fetchMock.mock.calls[0][0])).toContain('windowHours=24')

    await wrapper.get('[data-testid="ops-window-6"]').trigger('click')
    await flushPromises()
    await flushPromises()

    const lastCall = fetchMock.mock.calls[fetchMock.mock.calls.length - 1]
    expect(String(lastCall[0])).toContain('windowHours=6')
    expect(wrapper.get('[data-testid="ops-window-6"]').attributes('aria-pressed')).toBe('true')
  })

  it('走势只有一个点时也能画出圆点并给出峰值摘要', async () => {
    const metrics = makeMetrics()
    metrics.series = [
      { bucketStart: '2026-12-24T07:00:00Z', requests: 41, errors: 2, avgDurationMs: 140 },
    ]
    setupMetricsFetch(metrics)
    const wrapper = await mountOverview()

    expect(wrapper.find('svg').html()).toContain('<circle')
    expect(wrapper.get('[data-testid="ops-series-peak"]').text()).toContain('峰值 41 次/小时')
  })
})
