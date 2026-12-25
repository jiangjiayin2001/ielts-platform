import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type {
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
  AdminQuestionSetPageData,
} from '../api/types'
import { ROUTES } from '../constants/routes'
import { ROLE_ADMIN } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import AdminQuestionSetListView from '../views/admin/AdminQuestionSetListView.vue'
import {
  errorEnvelope,
  makeSession,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

function makeItem(overrides: Partial<AdminQuestionSetItem> = {}): AdminQuestionSetItem {
  return {
    id: 'qs-1',
    title: 'Test 1 Part 1',
    skill: 'LISTENING',
    partLabel: 'Part 1',
    paperTitle: '自编模拟卷 1 · 完整一套',
    sourceLabel: '自编模拟卷 1',
    scene: '日常生活',
    difficulty: 'MEDIUM',
    published: true,
    sortOrder: 1,
    questionCount: 10,
    updatedAt: '2026-12-25T02:11:00Z',
    instructions: '请按说明完成',
    hasAudio: true,
    ...overrides,
  }
}

function makeDetail(
  overrides: Partial<AdminQuestionSetLibraryDetail> = {},
): AdminQuestionSetLibraryDetail {
  return {
    id: 'qs-1',
    title: 'Test 1 Part 1',
    skill: 'LISTENING',
    level: 'B1',
    partLabel: 'Part 1',
    instructions: null,
    passageText: null,
    audioUrl: null,
    scene: '日常生活',
    difficulty: null,
    published: true,
    sortOrder: 1,
    sourceLabel: null,
    paperTitle: '自编模拟卷 1 · 完整一套',
    questionCount: 10,
    updatedAt: '2026-12-25T02:11:00Z',
    questions: [],
    ...overrides,
  }
}

function makePageData(
  items: AdminQuestionSetItem[] = [makeItem()],
  overrides: Partial<AdminQuestionSetPageData> = {},
): AdminQuestionSetPageData {
  return {
    items,
    page: 1,
    pageSize: 20,
    total: items.length,
    ...overrides,
  }
}

function urlOf(input: RequestInfo | URL): URL {
  return new URL(String(input), 'http://localhost')
}

async function mountView() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_QUESTION_SETS, component: AdminQuestionSetListView },
      { path: ROUTES.ADMIN_PRACTICE_DETAIL, component: { template: '<div>detail</div>' } },
    ],
  })
  await router.push(ROUTES.ADMIN_QUESTION_SETS)
  await router.isReady()
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession(ROLE_ADMIN))
  const wrapper = mount(AdminQuestionSetListView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('管理员题库管理 AdminQuestionSetListView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('按试卷分组展示：同一份试卷的 Part 1→4 排在一起，独立题组排最后', async () => {
    stubFetch(async () =>
      mockResponse({
        body: successEnvelope(
          makePageData([
            makeItem({
              id: 'qs-p2',
              title: 'A talk about a city farm',
              partLabel: 'Part 2',
              questionCount: 4,
            }),
            makeItem(),
            makeItem({
              id: 'qs-solo',
              title: '阅读独立题组',
              skill: 'READING',
              partLabel: null,
              paperTitle: null,
              sourceLabel: null,
            }),
          ]),
        ),
      }),
    )
    const { wrapper } = await mountView()

    expect(wrapper.get('h1').text()).toBe('题库管理')
    expect(wrapper.text()).toContain('题库按试卷的 Part 存放')
    expect(wrapper.get('[data-testid="qs-table"]').text()).toContain('Part')

    const groups = wrapper.findAll('[data-testid="qs-paper-group"]')
    expect(groups).toHaveLength(2)
    expect(groups[0]!.get('[data-testid="qs-paper-title"]').text()).toBe('自编模拟卷 1 · 完整一套')
    expect(groups[0]!.get('[data-testid="qs-paper-meta"]').text()).toBe('2 个部分 · 14 题')
    expect(groups[1]!.get('[data-testid="qs-paper-title"]').text()).toBe('独立题组')

    const rows = groups[0]!.findAll('[data-testid="qs-row"]')
    expect(rows).toHaveLength(2)
    // 同一份试卷内按 Part 编号排序，即使接口先返回 Part 2
    expect(rows[0]!.get('[data-testid="qs-cell-part"]').text()).toContain('Part 1')
    expect(rows[1]!.get('[data-testid="qs-cell-part"]').text()).toContain('Part 2')

    const firstRow = rows[0]!
    expect(firstRow.get('[data-testid="qs-cell-part"]').text()).toContain('听力')
    expect(firstRow.get('[data-testid="qs-cell-title"]').text()).toContain('Test 1 Part 1')
    expect(firstRow.get('[data-testid="qs-cell-title"]').attributes('title')).toBe('请按说明完成')
    expect(firstRow.get('[data-testid="qs-cell-questionCount"]').text()).toBe('10 题')
    expect(firstRow.get('[data-testid="qs-published-toggle"]').attributes('role')).toBe('switch')
    expect(firstRow.get('[data-testid="qs-questions-link"]').attributes('href')).toBe(
      '/admin/practice/qs-1',
    )
    expect(firstRow.find('[data-testid="qs-edit-button"]').exists()).toBe(true)
    expect(firstRow.find('[data-testid="qs-delete-button"]').exists()).toBe(true)

    const soloRow = groups[1]!.get('[data-testid="qs-row"]')
    expect(soloRow.get('[data-testid="qs-cell-part"]').text()).toContain('—')
    expect(soloRow.get('[data-testid="qs-cell-part"]').text()).toContain('阅读')
  })

  it('每页条数切换为 100 时以 limit=100 且 page=1 重新请求', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope(makePageData([makeItem()], { total: 160 })) }),
    )
    const { wrapper } = await mountView()

    await wrapper.get('[data-testid="qs-limit-select"]').setValue(100)
    await flushPromises()

    const lastCall = fetchMock.mock.calls.at(-1)
    const lastUrl = urlOf(lastCall?.[0] ?? '')
    expect(lastUrl.searchParams.get('limit')).toBe('100')
    expect(lastUrl.searchParams.get('page')).toBe('1')
  })

  it('新建题组缺少必填项时本地提示且不发请求', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope(makePageData([])) }),
    )
    const { wrapper } = await mountView()
    await wrapper.get('[data-testid="qs-create-button"]').trigger('click')

    expect(wrapper.get('[data-testid="question-set-form-dialog"]').text()).toContain('新建题组')
    await wrapper.get('[data-testid="qs-form-submit"]').trigger('click')

    expect(wrapper.get('[data-testid="qs-title-error"]').text()).toBe('请填写题组标题')
    expect(wrapper.get('[data-testid="qs-skill-error"]').text()).toBe('请选择技能')
    expect(wrapper.get('[data-testid="qs-level-error"]').text()).toBe('请选择级别')
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)
  })

  it('新建题组提交 POST 且 body 含 title/skill/level，成功后提示「题组已创建」并刷新列表', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({
          status: 201,
          body: successEnvelope({
            questionSet: {
              id: 'qs-new',
              title: '新建立测试题组',
              skill: 'READING',
              level: 'B2',
              questionCount: 0,
              licenseStatus: 'UNRATED',
              createdAt: '2026-12-25T03:00:00Z',
            },
          }),
        })
      }
      return mockResponse({ body: successEnvelope(makePageData([makeItem()])) })
    })
    const { wrapper } = await mountView()
    const initialGetCount = fetchMock.mock.calls.filter(
      ([, init]) => (init?.method ?? 'GET') === 'GET',
    ).length

    await wrapper.get('[data-testid="qs-create-button"]').trigger('click')
    await wrapper.get('[data-testid="qs-title-input"]').setValue('新建立测试题组')
    await wrapper.get('[data-testid="qs-skill-select"]').setValue('READING')
    await wrapper.get('[data-testid="qs-level-select"]').setValue('B2')
    await wrapper.get('[data-testid="qs-part-label-input"]').setValue('Passage 1')
    await wrapper.get('[data-testid="qs-source-label-input"]').setValue('自编阅读卷')
    await wrapper.get('[data-testid="qs-form-submit"]').trigger('click')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(postCall).toBeTruthy()
    expect(String(postCall?.[0])).toContain('/api/v1/admin/practice/question-sets')
    const postBody = JSON.parse(String(postCall?.[1]?.body)) as Record<string, unknown>
    expect(postBody).toMatchObject({
      title: '新建立测试题组',
      skill: 'READING',
      level: 'B2',
      partLabel: 'Passage 1',
      sourceLabel: '自编阅读卷',
    })
    const finalGetCount = fetchMock.mock.calls.filter(
      ([, init]) => (init?.method ?? 'GET') === 'GET',
    ).length
    expect(finalGetCount).toBeGreaterThan(initialGetCount)
    expect(wrapper.find('[data-testid="question-set-form-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toBe('题组已创建')
  })

  it('编辑属性先 GET 详情回填，修改场景与题源后 PATCH body 正确并提示「已保存」', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      const url = urlOf(input)
      const method = init?.method ?? 'GET'
      if (method === 'GET' && url.pathname.endsWith('/question-sets/qs-1')) {
        return mockResponse({ body: successEnvelope(makeDetail()) })
      }
      if (method === 'PATCH') {
        return mockResponse({ body: successEnvelope(makeItem()) })
      }
      return mockResponse({ body: successEnvelope(makePageData([makeItem()])) })
    })
    const { wrapper } = await mountView()
    const initialGetCount = fetchMock.mock.calls.filter(
      ([, init]) => (init?.method ?? 'GET') === 'GET',
    ).length

    await wrapper.get('[data-testid="qs-edit-button"]').trigger('click')
    await flushPromises()

    const dialog = wrapper.get('[data-testid="question-set-form-dialog"]')
    expect((dialog.get('[data-testid="qs-title-input"]').element as HTMLInputElement).value).toBe(
      'Test 1 Part 1',
    )
    expect(dialog.get('[data-testid="qs-skill-select"]').attributes('disabled')).toBeDefined()
    expect(dialog.get('[data-testid="qs-skill-locked-hint"]').text()).toBe('技能建好后不可修改')

    await dialog.get('[data-testid="qs-scene-select"]').setValue('旅游')
    await dialog.get('[data-testid="qs-source-label-input"]').setValue('自编模拟卷 2')
    await dialog.get('[data-testid="qs-form-submit"]').trigger('click')
    await flushPromises()

    const patchCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')
    expect(patchCall).toBeTruthy()
    expect(String(patchCall?.[0])).toContain('/api/v1/admin/question-sets/qs-1')
    const patchBody = JSON.parse(String(patchCall?.[1]?.body)) as Record<string, unknown>
    expect(patchBody).toEqual({
      title: 'Test 1 Part 1',
      scene: '旅游',
      difficulty: null,
      published: true,
      sortOrder: 1,
      partLabel: 'Part 1',
      instructions: null,
      passageText: null,
      sourceLabel: '自编模拟卷 2',
      audioUrl: null,
      level: 'B1',
    })
    const finalGetCount = fetchMock.mock.calls.filter(
      ([, init]) => (init?.method ?? 'GET') === 'GET',
    ).length
    expect(finalGetCount).toBeGreaterThan(initialGetCount)
    expect(wrapper.find('[data-testid="question-set-form-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toBe('已保存')
  })

  it('删除二次确认：取消不发请求，确认才发送 DELETE 并从列表移除', async () => {
    let deleted = false
    const fetchMock = stubFetch(async (_input, init) => {
      const method = init?.method ?? 'GET'
      if (method === 'DELETE') {
        deleted = true
        return mockResponse({ body: successEnvelope({ deleted: true }) })
      }
      return mockResponse({
        body: successEnvelope(makePageData(deleted ? [] : [makeItem()])),
      })
    })
    const { wrapper } = await mountView()

    await wrapper.get('[data-testid="qs-delete-button"]').trigger('click')
    const dialog = wrapper.get('[data-testid="qs-delete-dialog"]')
    expect(dialog.text()).toContain('删除后这个题组和它的 10 道题都会消失，不能恢复。确定删除吗？')
    expect(dialog.get('[data-testid="qs-delete-confirm"]').text()).toBe('确认删除')

    await dialog.get('[data-testid="qs-delete-cancel"]').trigger('click')
    expect(wrapper.find('[data-testid="qs-delete-dialog"]').exists()).toBe(false)
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false)

    await wrapper.get('[data-testid="qs-delete-button"]').trigger('click')
    await wrapper.get('[data-testid="qs-delete-confirm"]').trigger('click')
    await flushPromises()

    const deleteCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'DELETE')
    expect(deleteCall).toBeTruthy()
    expect(String(deleteCall?.[0])).toContain('/api/v1/admin/question-sets/qs-1')
    expect(wrapper.find('[data-testid="qs-delete-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="page-notice"]').text()).toBe('已删除')
    expect(wrapper.find('[data-testid="qs-row"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="qs-empty"]')).toBeTruthy()
  })

  it('删除试卷内的题组返回 409 时，页面提示到试卷里删除且不暴露后端英文消息', async () => {
    stubFetch(async (_input, init) => {
      if (init?.method === 'DELETE') {
        return mockResponse({
          status: 409,
          body: errorEnvelope('ADMIN_PRACTICE_QUESTION_SET_IN_PAPER'),
        })
      }
      return mockResponse({ body: successEnvelope(makePageData([makeItem()])) })
    })
    const { wrapper } = await mountView()

    await wrapper.get('[data-testid="qs-delete-button"]').trigger('click')
    await wrapper.get('[data-testid="qs-delete-confirm"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="qs-delete-error"]').text()).toBe(
      '这是试卷里的一个部分，请到试卷里删除',
    )
    expect(wrapper.get('[data-testid="page-notice"]').text()).toBe(
      '这是试卷里的一个部分，请到试卷里删除',
    )
    expect(wrapper.text()).not.toContain('Sensitive English backend message')
    expect(wrapper.findAll('[data-testid="qs-row"]')).toHaveLength(1)
  })

  it('上架开关切换发送 PATCH，失败时回滚开关状态并提示错误', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        return mockResponse({
          status: 500,
          body: errorEnvelope('INTERNAL_ERROR'),
        })
      }
      return mockResponse({ body: successEnvelope(makePageData([makeItem()])) })
    })
    const { wrapper } = await mountView()
    const toggle = wrapper.get('[data-testid="qs-published-toggle"]')
    expect((toggle.element as HTMLInputElement).checked).toBe(true)

    await toggle.setValue(false)
    await flushPromises()

    const patchCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')
    expect(patchCall).toBeTruthy()
    expect(String(patchCall?.[0])).toContain('/api/v1/admin/question-sets/qs-1')
    expect(JSON.parse(String(patchCall?.[1]?.body))).toEqual({ published: false })
    expect(
      (wrapper.get('[data-testid="qs-published-toggle"]').element as HTMLInputElement).checked,
    ).toBe(true)
    expect(wrapper.get('[data-testid="qs-cell-published"]').text()).toContain('已上架')
    expect(wrapper.get('[data-testid="page-notice"]').text()).toBe('服务暂时不可用，请稍后重试')
  })
})
