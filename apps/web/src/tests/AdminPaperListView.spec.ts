import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type {
  AdminPaperDetail,
  AdminPaperListData,
  AdminPaperSummary,
  PageMeta,
} from '../api/types'
import { ROUTES, adminPaperDetailPath } from '../constants/routes'
import AdminPaperListView from '../views/admin/AdminPaperListView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const PAPER_ID = 'a0000000-0000-4000-8000-000000000001'
const NEW_PAPER_ID = 'a0000000-0000-4000-8000-000000000002'

function makePage(overrides: Partial<PageMeta> = {}): PageMeta {
  return { page: 0, size: 20, totalElements: 1, totalPages: 1, ...overrides }
}

function makePaper(overrides: Partial<AdminPaperSummary> = {}): AdminPaperSummary {
  return {
    id: PAPER_ID,
    title: '剑桥雅思 19 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    sourceLabel: '自编模拟卷 1',
    createdAt: '2026-12-24T08:00:00Z',
    questionCount: 40,
    skills: [{ skill: 'READING', questionCount: 20, partCount: 1, durationSeconds: 1800 }],
    ...overrides,
  }
}

function makeDetail(overrides: Partial<AdminPaperDetail> = {}): AdminPaperDetail {
  return {
    id: NEW_PAPER_ID,
    title: '剑桥雅思 20 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    sourceLabel: '自编模拟卷 3',
    description: '模考用',
    createdAt: '2026-12-25T08:00:00Z',
    questionCount: 0,
    skills: [],
    parts: [],
    ...overrides,
  }
}

function listResponse(items: AdminPaperSummary[], page: PageMeta = makePage()): Response {
  const data: AdminPaperListData = { items, page }
  return mockResponse({ body: successEnvelope(data) })
}

async function mountList() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_HOME, component: { template: '<div />' } },
      { path: ROUTES.ADMIN_PAPERS, component: AdminPaperListView },
      { path: `${ROUTES.ADMIN_PAPERS}/:id`, component: { template: '<div />' } },
    ],
  })
  await router.push(ROUTES.ADMIN_PAPERS)
  await router.isReady()
  const wrapper = mount(AdminPaperListView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('管理员试卷列表页 AdminPaperListView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('渲染试卷表格列：标题、题源、模块、技能、题数、创建时间与操作链接', async () => {
    stubFetch(async () => listResponse([makePaper()]))
    const { wrapper } = await mountList()

    expect(wrapper.get('h1').text()).toBe('试卷管理')
    const row = wrapper.get('[data-testid="paper-row"]')
    expect(row.get('[data-testid="cell-title"]').text()).toBe('剑桥雅思 19 Test 1')
    expect(row.get('[data-testid="cell-source"]').text()).toBe('自编模拟卷 1')
    expect(row.get('[data-testid="cell-module"]').text()).toBe('A 类')
    expect(row.get('[data-testid="cell-skills"]').text()).toBe('阅读 20 题')
    expect(row.get('[data-testid="cell-questionCount"]').text()).toBe('40 题')
    expect(row.get('[data-testid="cell-createdAt"]').text()).toContain('2026-12-24')
    expect(row.get('[data-testid="detail-link"]').attributes('href')).toBe(
      adminPaperDetailPath(PAPER_ID),
    )
    expect(row.find('[data-testid="edit-paper-button"]').exists()).toBe(true)
    expect(row.find('[data-testid="delete-paper-button"]').exists()).toBe(true)
  })

  it('切换模块筛选时带上 module 参数重新请求并刷新列表', async () => {
    const fetchMock = stubFetch(async (input) => {
      const url = String(input)
      if (url.includes('module=ACADEMIC')) {
        return listResponse([makePaper({ title: 'A 类专属卷' })])
      }
      return listResponse([
        makePaper(),
        makePaper({ id: 'p2', title: 'G 类卷', module: 'GENERAL_TRAINING' }),
      ])
    })
    const { wrapper } = await mountList()
    expect(wrapper.findAll('[data-testid="paper-row"]')).toHaveLength(2)

    await wrapper.get('[data-testid="module-filter"]').setValue('ACADEMIC')
    await flushPromises()

    const lastGet = [...fetchMock.mock.calls].reverse().find(([, init]) => init?.method === 'GET')
    expect(String(lastGet?.[0])).toContain('module=ACADEMIC')
    const rows = wrapper.findAll('[data-testid="paper-row"]')
    expect(rows).toHaveLength(1)
    expect(rows[0].get('[data-testid="cell-title"]').text()).toBe('A 类专属卷')
  })

  it('新建试卷成功后关闭弹窗、提示去添加 Part 并重新拉取列表', async () => {
    let items = [makePaper()]
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/api/v1/admin/papers')) {
        const body = JSON.parse(String(init.body)) as { title: string }
        items = [
          ...items,
          makePaper({ id: NEW_PAPER_ID, title: body.title, sourceLabel: '自编模拟卷 3' }),
        ]
        return mockResponse({ status: 201, body: successEnvelope({ paper: makeDetail() }) })
      }
      return listResponse(items)
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="create-paper-button"]').trigger('click')
    expect(wrapper.find('[data-testid="paper-form-dialog"]').exists()).toBe(true)

    await wrapper.get('[data-testid="paper-title-input"]').setValue('剑桥雅思 20 Test 1')
    await wrapper.get('[data-testid="paper-source-input"]').setValue('自编模拟卷 3')
    await wrapper.get('[data-testid="paper-module-select"]').setValue('ACADEMIC')
    await wrapper.get('[data-testid="paper-license-select"]').setValue('LICENSED')
    await wrapper.get('[data-testid="paper-description-input"]').setValue('模考用')
    await wrapper.get('[data-testid="paper-form-submit"]').trigger('click')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(postCall).toBeTruthy()
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({
      title: '剑桥雅思 20 Test 1',
      module: 'ACADEMIC',
      licenseStatus: 'LICENSED',
      sourceLabel: '自编模拟卷 3',
      description: '模考用',
    })
    expect(wrapper.find('[data-testid="paper-form-dialog"]').exists()).toBe(false)

    const getCalls = fetchMock.mock.calls.filter(([, init]) => init?.method === 'GET')
    expect(getCalls.length).toBeGreaterThanOrEqual(2)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toContain('已创建试卷，去添加 Part')
    expect(wrapper.get('[data-testid="go-paper-detail"]').attributes('href')).toBe(
      adminPaperDetailPath(NEW_PAPER_ID),
    )
    expect(wrapper.findAll('[data-testid="paper-row"]')).toHaveLength(2)
    expect(wrapper.findAll('[data-testid="cell-title"]').map((cell) => cell.text())).toContain(
      '剑桥雅思 20 Test 1',
    )
  })

  it('删除遇到 409 时提示已有学员作答记录不能删除', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'DELETE') {
        return mockResponse({
          status: 409,
          body: errorEnvelope('ADMIN_PRACTICE_PAPER_HAS_SESSIONS'),
        })
      }
      return listResponse([makePaper()])
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="delete-paper-button"]').trigger('click')
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true)
    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()

    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(true)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toContain(
      '这套卷已有学员作答记录，不能删除',
    )
    expect(wrapper.findAll('[data-testid="paper-row"]')).toHaveLength(1)
  })
})
