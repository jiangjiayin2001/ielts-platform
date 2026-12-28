import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { OpsSystem } from '../api/types'
import OpsSystemView from '../views/ops/OpsSystemView.vue'
import { mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

enableAutoUnmount(afterEach)

function makeSystem(overrides: Partial<OpsSystem> = {}): OpsSystem {
  return {
    generatedAt: '2026-12-28T07:00:00Z',
    runtime: {
      appVersion: '0.2.0',
      javaVersion: '21.0.5',
      javaVendor: 'Eclipse Adoptium',
      springBootVersion: '4.2.1',
      startedAt: '2026-12-28T05:00:00Z',
      uptimeSeconds: 86_400 * 2 + 3_600 * 3,
      osName: 'Linux',
      osArch: 'amd64',
      processors: 8,
      heapUsedBytes: 268_435_456,
      heapMaxBytes: 1_073_741_824,
      nonHeapUsedBytes: 104_857_600,
      liveThreads: 64,
      peakThreads: 88,
      systemLoadAverage: 0.42,
    },
    storage: {
      root: '/data/uploads',
      files: 261,
      bytes: 12_582_912,
      truncated: false,
      diskTotalBytes: 53_687_091_200,
      diskFreeBytes: 42_949_672_960,
      kinds: [{ kind: 'IMAGE', files: 261, bytes: 12_582_912 }],
    },
    database: {
      version: '8.4.3',
      schemaVersion: '41',
      totalBytes: 26_214_400,
      pool: { active: 1, idle: 2, total: 3, max: 5, waiting: 0 },
      tables: [
        { table: 'vocab_book_words', rows: 10_305, dataBytes: 13_330_000, indexBytes: 2_000 },
      ],
    },
    redis: {
      status: 'UP',
      detail: '缓存连接正常',
      version: '8.2.12',
      usedMemoryBytes: 1_048_576,
      maxMemoryBytes: null,
      keys: 128,
      hitRate: 0.9,
      connectedClients: 5,
    },
    dependencies: [
      { name: 'ai-service', status: 'UP', latencyMs: 12, detail: '健康检查通过，耗时 12ms' },
    ],
    counts: {
      students: 51,
      admins: 2,
      ops: 1,
      users: 54,
      questionSets: 28,
      questions: 100,
      papers: 3,
      vocabWords: 4_612,
      assets: 261,
      auditLogs: 1_626,
      opsEvents: 7_091,
    },
    ...overrides,
  }
}

function setupSystemFetch(system: OpsSystem = makeSystem()) {
  return stubFetch(async (input) => {
    const url = String(input)
    if (url.includes('/api/v1/ops/system')) {
      return mockResponse({ body: successEnvelope(system) })
    }
    return mockResponse({ status: 404, body: {} })
  })
}

async function mountSystemView() {
  const wrapper = mount(OpsSystemView)
  await flushPromises()
  await flushPromises()
  return wrapper
}

describe('运维系统与容量页 OpsSystemView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('渲染应用版本、运行时长、存储根目录与磁盘剩余', async () => {
    setupSystemFetch()
    const wrapper = await mountSystemView()

    expect(wrapper.get('[data-testid="ops-system-app-version"]').text()).toBe('0.2.0')
    expect(wrapper.get('[data-testid="ops-system-uptime"]').text()).toBe('2 天 3 小时')
    expect(wrapper.get('[data-testid="ops-system-storage-root"]').text()).toBe('/data/uploads')
    expect(wrapper.get('[data-testid="ops-system-disk"]').text()).toContain('40.0 GB 可用')
  })

  it('展示数据库版本、连接池与最大表', async () => {
    setupSystemFetch()
    const wrapper = await mountSystemView()

    expect(wrapper.get('[data-testid="ops-system-db-version"]').text()).toBe('8.4.3')
    expect(wrapper.get('[data-testid="ops-system-pool"]').text()).toBe(
      '1 活跃 / 2 空闲 / 3 总 / 5 上限，等待 0',
    )
    expect(wrapper.text()).toContain('vocab_book_words')
  })

  it('缓存正常时显示正常状态与命中率', async () => {
    setupSystemFetch()
    const wrapper = await mountSystemView()

    expect(wrapper.get('[data-testid="ops-system-redis-status"]').text()).toBe('正常')
    expect(wrapper.text()).toContain('90.0%')
    expect(wrapper.text()).toContain('未设置上限')
  })

  it('缓存故障时只降级缓存卡片，其余区块照常展示', async () => {
    setupSystemFetch(
      makeSystem({
        redis: {
          status: 'DOWN',
          detail: 'RedisConnectionFailureException',
          version: null,
          usedMemoryBytes: null,
          maxMemoryBytes: null,
          keys: null,
          hitRate: null,
          connectedClients: null,
        },
      }),
    )
    const wrapper = await mountSystemView()

    expect(wrapper.get('[data-testid="ops-system-redis-status"]').text()).toBe('故障')
    expect(wrapper.text()).toContain('RedisConnectionFailureException')
    expect(wrapper.get('[data-testid="ops-system-db-version"]').text()).toBe('8.4.3')
    expect(wrapper.get('[data-testid="ops-count-vocab"]').text()).toBe('4612')
  })
})
