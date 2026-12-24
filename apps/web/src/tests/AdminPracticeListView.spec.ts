import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { AdminPracticeQuestionSetSummary } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES, adminPracticeDetailPath } from '../constants/routes'
import AdminPracticeListView from '../views/admin/AdminPracticeListView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const SET_ID = 'a0000000-0000-4000-8000-000000000001'

function makeSet(
  overrides: Partial<AdminPracticeQuestionSetSummary> = {},
): AdminPracticeQuestionSetSummary {
  return {
    id: SET_ID,
    title: '阅读真题精练 A',
    skill: 'READING',
    level: 'B1',
    questionCount: 3,
    licenseStatus: 'LICENSED',
    createdAt: '2026-12-24T08:00:00Z',
    ...overrides,
  }
}

function listResponse(items: AdminPracticeQuestionSetSummary[] = [makeSet()]): Response {
  return mockResponse({ body: successEnvelope({ items }) })
}

async function mountList() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_HOME, component: { template: '<div />' } },
      { path: ROUTES.ADMIN_PRACTICE, component: AdminPracticeListView },
      { path: `${ROUTES.ADMIN_PRACTICE}/:id`, component: { template: '<div />' } },
    ],
  })
  await router.push(ROUTES.ADMIN_PRACTICE)
  await router.isReady()
  const wrapper = mount(AdminPracticeListView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('管理员题库列表页', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('渲染题目集标题、题目数与中文技能/状态标签，查看链接指向详情', async () => {
    stubFetch(async () => listResponse())
    const { wrapper } = await mountList()

    expect(wrapper.get('h1').text()).toBe('题库管理')
    expect(wrapper.text()).toContain('这里的题目会出现在学员的练习列表里。')
    const row = wrapper.get('[data-testid="question-set-row"]')
    expect(row.get('[data-testid="cell-title"]').text()).toBe('阅读真题精练 A')
    expect(row.get('[data-testid="cell-questionCount"]').text()).toBe('3 题')
    expect(row.get('[data-testid="cell-skill"]').text()).toBe('阅读')
    expect(row.get('[data-testid="cell-level"]').text()).toBe('B1')
    expect(row.get('[data-testid="cell-licenseStatus"]').text()).toBe('已授权')
    expect(row.get('[data-testid="detail-link"]').attributes('href')).toBe(
      adminPracticeDetailPath(SET_ID),
    )
  })

  it('题目集为空时展示空态文案与新建按钮', async () => {
    stubFetch(async () => listResponse([]))
    const { wrapper } = await mountList()

    expect(wrapper.get('[data-testid="empty-state"]').text()).toContain(
      '还没有题目集，点右上角新建一套',
    )
    expect(wrapper.get('[data-testid="empty-create-button"]').text()).toBe('新建题目集')
    await wrapper.get('[data-testid="empty-create-button"]').trigger('click')
    expect(wrapper.find('[data-testid="create-set-dialog"]').exists()).toBe(true)
  })

  it('新建弹窗提交时请求体包含所选等级且无多余字段，成功后就地刷新并给出添加题目入口', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({ status: 201, body: successEnvelope({ questionSet: makeSet() }) })
      }
      return listResponse([makeSet({ title: '新增题目集' })])
    })
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="create-set-button"]').trigger('click')
    await wrapper.get('[data-testid="create-set-title-input"]').setValue('新增题目集')
    await wrapper.get('[data-testid="create-set-skill"]').setValue('LISTENING')
    await wrapper.get('[data-testid="create-set-level"]').setValue('B2')
    await wrapper.get('[data-testid="create-set-submit"]').trigger('click')
    await flushPromises()

    const createCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(createCall).toBeTruthy()
    expect(JSON.parse(String(createCall?.[1]?.body))).toEqual({
      title: '新增题目集',
      skill: 'LISTENING',
      level: 'B2',
    })
    expect(wrapper.find('[data-testid="create-set-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toContain('已创建，去添加题目')
    expect(wrapper.get('[data-testid="go-add-questions"]').attributes('href')).toBe(
      adminPracticeDetailPath(SET_ID),
    )
    expect(wrapper.get('[data-testid="cell-title"]').text()).toBe('新增题目集')
  })

  it('新建弹窗在本地拦截空标题与未选等级，不产生请求', async () => {
    const fetchMock = stubFetch(async () => listResponse())
    const { wrapper } = await mountList()

    await wrapper.get('[data-testid="create-set-button"]').trigger('click')
    await wrapper.get('[data-testid="create-set-submit"]').trigger('click')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-testid="create-title-error"]').text()).toBe('请填写题目集标题')
    expect(wrapper.get('[data-testid="create-level-error"]').text()).toBe('请选择等级')
  })

  it('搜索按 400ms 防抖发起，切换每页条数后按所选条数刷新', async () => {
    const fetchMock = stubFetch(async () => listResponse())
    const { wrapper } = await mountList()
    expect(fetchMock).toHaveBeenCalledTimes(1)

    await wrapper.get('[data-testid="search-input"]').setValue('听力')
    expect(fetchMock).toHaveBeenCalledTimes(1)

    await new Promise((resolve) => setTimeout(resolve, 440))
    await flushPromises()
    expect(fetchMock).toHaveBeenCalledTimes(2)
    const searchUrl = new URL(String(fetchMock.mock.calls[1][0]), 'http://localhost')
    expect(searchUrl.searchParams.get('keyword')).toBe('听力')
    expect(searchUrl.searchParams.get('limit')).toBe('20')

    await wrapper.get('[data-testid="page-size"]').setValue('50')
    await flushPromises()
    const sizeUrl = new URL(
      String(fetchMock.mock.calls[fetchMock.mock.calls.length - 1][0]),
      'http://localhost',
    )
    expect(sizeUrl.searchParams.get('limit')).toBe('50')
  })

  it('加载失败显示中文提示与重试按钮，重试后恢复列表', async () => {
    let shouldFail = true
    stubFetch(async () =>
      shouldFail
        ? mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
        : listResponse(),
    )
    const { wrapper } = await mountList()

    expect(wrapper.get('[data-testid="list-error"]').text()).toContain('服务暂时不可用，请稍后重试')
    expect(wrapper.text()).not.toContain('Sensitive English')

    shouldFail = false
    await wrapper.get('[data-testid="retry-button"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="list-error"]').exists()).toBe(false)
    expect(wrapper.findAll('[data-testid="question-set-row"]')).toHaveLength(1)
  })
})
