import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PracticeHistoryItem } from '../api/practice'
import type { StudentDetail } from '../api/types'
import AppShell from '../components/AppShell.vue'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROLE_ADMIN } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import StudentDetailView from '../views/admin/StudentDetailView.vue'
import {
  errorEnvelope,
  makeSession,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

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

function makeHistoryItem(overrides: Partial<PracticeHistoryItem> = {}): PracticeHistoryItem {
  return {
    sessionId: '11111111-1111-4111-8111-111111111111',
    questionSetTitle: '阅读练习一',
    skill: 'READING',
    submittedAt: '2026-12-24T08:05:00Z',
    totalQuestions: 2,
    correctCount: 1,
    scorePercent: 50,
    elapsedSeconds: 125,
    ...overrides,
  }
}

function isHistoryRequest(input: RequestInfo | URL): boolean {
  return String(input).includes('/practice-history')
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
  useAuthStore(pinia).setSession(makeSession(ROLE_ADMIN))
  const wrapper = mount(AppShell, {
    global: { plugins: [pinia, router] },
    slots: { default: '<RouterView />' },
  })
  await flushPromises()
  return { wrapper, router }
}

describe('管理员学员详情页', () => {
  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('STUDENT_NOT_FOUND 时展示“该学员不存在或已被移除”，菜单栏提供学员管理入口', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ status: 404, body: errorEnvelope(ERROR_CODES.STUDENT_NOT_FOUND) }),
    )
    const { wrapper } = await mountDetail()

    expect(String(fetchMock.mock.calls[0][0])).toContain(`/api/v1/admin/students/${STUDENT_ID}`)
    expect(wrapper.find('[data-testid="student-not-found"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="not-found-message"]').text()).toBe('该学员不存在或已被移除')
    expect(wrapper.text()).not.toContain('Sensitive English')
    const studentsMenu = wrapper.get('[data-testid="shell-menu-/admin/students"]')
    expect(studentsMenu.text()).toBe('学员管理')
    expect(studentsMenu.attributes('aria-current')).toBe('page')
    expect(wrapper.find('[data-testid="detail-displayName"]').exists()).toBe(false)
  })

  it('展示部分隐藏的邮箱与当前有效登录数，练习记录为空时显示空态文案', async () => {
    const fetchMock = stubFetch(async (input) => {
      if (isHistoryRequest(input)) {
        return mockResponse({ body: successEnvelope({ items: [] }) })
      }
      return mockResponse({ body: successEnvelope({ student: makeDetail() }) })
    })
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-displayName"]').text()).toBe('小明')
    expect(wrapper.get('[data-testid="detail-emailMasked"]').text()).toBe('l***r@example.com')
    expect(wrapper.get('[data-testid="detail-status"]').text()).toBe('正常')
    expect(wrapper.get('[data-testid="detail-role"]').text()).toBe('学员')
    expect(wrapper.get('[data-testid="detail-timezone"]').text()).toBe('北京时间')
    expect(wrapper.get('[data-testid="detail-locale"]').text()).toBe('中文')
    expect(wrapper.get('[data-testid="detail-activeSessionCount"]').text()).toBe('2')
    expect(wrapper.get('[data-testid="detail-createdAt"]').text()).not.toBe('—')
    expect(wrapper.find('[data-testid="learning-placeholder"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('功能正在准备中')
    expect(wrapper.get('[data-testid="student-history-empty"]').text()).toBe(
      '这个学员还没有提交过练习',
    )
    expect(fetchMock.mock.calls.some(([input]) => isHistoryRequest(input))).toBe(true)
    expect(wrapper.findAll('[data-testid="metric-value"]')).toHaveLength(0)
  })

  it('练习记录渲染套题标题、技能、待评分与得分用时', async () => {
    const historyItems = [
      makeHistoryItem({
        sessionId: '22222222-2222-4222-8222-222222222222',
        questionSetTitle: '写作练习一',
        skill: 'WRITING',
        submittedAt: '2026-12-24T08:10:00Z',
        totalQuestions: 1,
        correctCount: 0,
        scorePercent: null,
        elapsedSeconds: 90,
      }),
      makeHistoryItem({
        sessionId: '33333333-3333-4333-8333-333333333333',
        questionSetTitle: '阅读练习一',
        skill: 'READING',
        submittedAt: '2026-12-24T08:05:00Z',
        totalQuestions: 2,
        correctCount: 1,
        scorePercent: 50,
        elapsedSeconds: 125,
      }),
    ]
    const fetchMock = stubFetch(async (input) => {
      if (isHistoryRequest(input)) {
        return mockResponse({ body: successEnvelope({ items: historyItems }) })
      }
      return mockResponse({ body: successEnvelope({ student: makeDetail() }) })
    })
    const { wrapper } = await mountDetail()

    expect(
      fetchMock.mock.calls.some(([input]) =>
        String(input).endsWith(`/api/v1/admin/students/${STUDENT_ID}/practice-history`),
      ),
    ).toBe(true)
    const items = wrapper.findAll('[data-testid="student-history-item"]')
    expect(items).toHaveLength(2)
    expect(items[0].text()).toContain('写作练习一')
    expect(items[0].text()).toContain('写作')
    expect(items[0].get('[data-testid="student-history-pending"]').text()).toBe('待评分')
    expect(items[1].text()).toContain('阅读练习一')
    expect(items[1].text()).toContain('阅读')
    expect(items[1].get('[data-testid="student-history-score"]').text()).toBe('得分 1 / 2')
    expect(items[1].text()).toContain('用时 02:05')
    expect(items[1].text()).toContain('正确率 50%')
  })

  it('练习记录加载失败时展示中文错误提示且不白屏', async () => {
    stubFetch(async (input) => {
      if (isHistoryRequest(input)) {
        return mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) })
      }
      return mockResponse({ body: successEnvelope({ student: makeDetail() }) })
    })
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-displayName"]').text()).toBe('小明')
    const error = wrapper.get('[data-testid="student-history-error"]')
    expect(error.text()).toContain('服务暂时不可用，请稍后重试')
    expect(error.text()).not.toContain('Sensitive English')
    expect(wrapper.find('[data-testid="student-history-retry"]').exists()).toBe(true)
  })

  it('最近登录为空时显示占位符', async () => {
    stubFetch(async (input) => {
      if (isHistoryRequest(input)) {
        return mockResponse({ body: successEnvelope({ items: [] }) })
      }
      return mockResponse({
        body: successEnvelope({ student: makeDetail({ lastLoginAt: undefined }) }),
      })
    })
    const { wrapper } = await mountDetail()
    expect(wrapper.get('[data-testid="detail-lastLoginAt"]').text()).toBe('—')
  })

  it('详情页停用需填写原因，成功后状态原地更新；启用仅需确认', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      if (isHistoryRequest(input)) {
        return mockResponse({ body: successEnvelope({ items: [] }) })
      }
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
    const fetchMock = stubFetch(async (input, init) => {
      if (isHistoryRequest(input)) {
        return mockResponse({ body: successEnvelope({ items: [] }) })
      }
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

    // 请求序列：首次详情 + 练习记录 → 带 expectedStatus 的 PATCH → 409 后重新拉取详情 + 记录。
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual([
      'GET',
      'GET',
      'PATCH',
      'GET',
      'GET',
    ])
    const patchCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')
    expect(JSON.parse(String(patchCall?.[1]?.body))).toEqual({
      status: 'SUSPENDED',
      reason: '违规刷分',
      expectedStatus: 'ACTIVE',
    })
    const detailCalls = fetchMock.mock.calls.filter(([input]) => !isHistoryRequest(input))
    expect(String(detailCalls[1][0])).toContain(`/api/v1/admin/students/${STUDENT_ID}`)
    expect(wrapper.get('[data-testid="detail-status"]').text()).toBe('正常')
  })
})
