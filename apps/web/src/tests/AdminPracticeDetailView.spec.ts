import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { AdminPracticeQuestion, AdminPracticeQuestionSetDetail } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES, adminPracticeDetailPath } from '../constants/routes'
import AdminPracticeDetailView from '../views/admin/AdminPracticeDetailView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const SET_ID = 'a0000000-0000-4000-8000-000000000001'

function makeQuestion(overrides: Partial<AdminPracticeQuestion> = {}): AdminPracticeQuestion {
  return {
    id: 'q-1',
    seq: 1,
    type: 'SINGLE_CHOICE',
    content: JSON.stringify({ prompt: '第一题题干', options: ['选项一', '选项二'] }),
    answer: JSON.stringify({ value: 'A' }),
    explanation: null,
    ...overrides,
  }
}

function makeDetail(questions: AdminPracticeQuestion[] = []): AdminPracticeQuestionSetDetail {
  return {
    id: SET_ID,
    title: '阅读真题精练 A',
    skill: 'READING',
    level: 'B1',
    questionCount: questions.length,
    licenseStatus: 'LICENSED',
    createdAt: '2026-12-24T08:00:00Z',
    questions,
  }
}

function detailResponse(detail: AdminPracticeQuestionSetDetail = makeDetail()): Response {
  return mockResponse({ body: successEnvelope({ questionSet: detail }) })
}

async function mountDetail() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_PRACTICE, component: { template: '<div />' } },
      { path: ROUTES.ADMIN_QUESTION_SETS, component: { template: '<div />' } },
      { path: `${ROUTES.ADMIN_PRACTICE}/:id`, component: AdminPracticeDetailView },
    ],
  })
  await router.push(adminPracticeDetailPath(SET_ID))
  await router.isReady()
  const wrapper = mount(AdminPracticeDetailView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

function findAppendCall(
  fetchMock: ReturnType<typeof stubFetch>,
): { body: Record<string, unknown> } | undefined {
  const call = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
  return call ? { body: JSON.parse(String(call[1]?.body)) } : undefined
}

describe('管理员题库详情页', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('按题号升序渲染题目，解析题干并按中文展示题型；内容异常时显示友好提示并禁用编辑', async () => {
    stubFetch(async () =>
      detailResponse(
        makeDetail([
          makeQuestion({
            id: 'q-2',
            seq: 2,
            type: 'TRUE_FALSE_NOT_GIVEN',
            content: JSON.stringify({ prompt: '第二题题干' }),
          }),
          makeQuestion({ id: 'q-1', seq: 1 }),
          makeQuestion({ id: 'q-3', seq: 3, content: '{bad' }),
        ]),
      ),
    )
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-title"]').text()).toBe('阅读真题精练 A')
    expect(wrapper.get('[data-testid="detail-skill"]').text()).toBe('阅读')
    expect(wrapper.get('[data-testid="detail-questionCount"]').text()).toBe('3 题')
    expect(wrapper.find('[data-testid="back-to-list"]').exists()).toBe(false)
    const backLink = wrapper.get('[data-testid="back-to-question-sets"]')
    expect(backLink.text()).toBe('返回题库管理')
    expect(backLink.attributes('href')).toBe(ROUTES.ADMIN_QUESTION_SETS)

    const rows = wrapper.findAll('[data-testid="question-row"]')
    expect(rows).toHaveLength(3)
    expect(rows.map((row) => row.attributes('data-seq'))).toEqual(['1', '2', '3'])
    expect(rows[0].get('[data-testid="question-prompt"]').text()).toBe('第一题题干')
    expect(rows[0].text()).toContain('单选题')
    expect(rows[1].get('[data-testid="question-prompt"]').text()).toBe('第二题题干')
    expect(rows[1].text()).toContain('判断题')
    expect(rows[2].get('[data-testid="question-prompt"]').text()).toBe('题目内容异常')
    const disabledButton = rows[2].get('[data-testid="question-edit-disabled"]')
    expect(disabledButton.attributes('disabled')).toBeDefined()
  })

  it('单选题表单组装内容串与答案串，成功后清空表单、追加题目并提示题号', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({
          status: 201,
          body: successEnvelope(makeQuestion({ id: 'q-3', seq: 3 })),
        })
      }
      return detailResponse(makeDetail([makeQuestion({ id: 'q-1', seq: 1 })]))
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="question-prompt-input"]').setValue('请选出正确的词义')
    await wrapper.get('[data-testid="option-input-0"]').setValue('有限的')
    await wrapper.get('[data-testid="option-input-1"]').setValue('巨大的')
    await wrapper.get('[data-testid="correct-option-A"]').setValue()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const sent = findAppendCall(fetchMock)
    expect(sent?.body.type).toBe('SINGLE_CHOICE')
    expect(JSON.parse(String(sent?.body.content))).toEqual({
      prompt: '请选出正确的词义',
      options: ['有限的', '巨大的'],
    })
    expect(JSON.parse(String(sent?.body.answer))).toEqual({ value: 'A' })
    expect(sent?.body.explanation).toBeUndefined()

    expect(wrapper.get('[data-testid="detail-notice"]').text()).toBe('已添加第 3 题')
    expect(wrapper.findAll('[data-testid="question-row"]')).toHaveLength(2)
    expect(wrapper.get('[data-testid="question-prompt-input"]').element).toHaveProperty('value', '')
    expect(wrapper.get('[data-testid="option-input-0"]').element).toHaveProperty('value', '')
  })

  it('判断题选择「未提及」时答案映射为 NOT GIVEN', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({
          status: 201,
          body: successEnvelope(makeQuestion({ id: 'q-1', seq: 1, type: 'TRUE_FALSE_NOT_GIVEN' })),
        })
      }
      return detailResponse()
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="question-type"]').setValue('TRUE_FALSE_NOT_GIVEN')
    await wrapper.get('[data-testid="question-prompt-input"]').setValue('文中提到该城市位于海边')
    await wrapper.get('[data-testid="true-false-option-2"]').setValue()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const sent = findAppendCall(fetchMock)
    expect(sent?.body.type).toBe('TRUE_FALSE_NOT_GIVEN')
    expect(JSON.parse(String(sent?.body.content))).toEqual({ prompt: '文中提到该城市位于海边' })
    expect(JSON.parse(String(sent?.body.answer))).toEqual({ value: 'NOT GIVEN' })
  })

  it('只填写一个选项时提交被前端拦截，不产生添加请求', async () => {
    const fetchMock = stubFetch(async () => detailResponse())
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="question-prompt-input"]').setValue('单选题题干')
    await wrapper.get('[data-testid="option-input-0"]').setValue('唯一选项')
    await wrapper.get('[data-testid="correct-option-A"]').setValue()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')).toHaveLength(0)
    expect(wrapper.get('[data-testid="options-error"]').text()).toBe(
      '请至少填写两个不为空的选项内容',
    )
  })

  it('追加题目遇到冲突时展示中文提示并重新拉取题目集详情', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({
          status: 409,
          body: errorEnvelope(ERROR_CODES.ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT),
        })
      }
      return detailResponse(makeDetail([makeQuestion()]))
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="question-prompt-input"]').setValue('新题题干')
    await wrapper.get('[data-testid="option-input-0"]').setValue('甲')
    await wrapper.get('[data-testid="option-input-1"]').setValue('乙')
    await wrapper.get('[data-testid="correct-option-A"]').setValue()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="detail-notice"]').text()).toBe(
      '题目集刚被其他人改过，正在刷新',
    )
    expect(wrapper.text()).not.toContain('Sensitive English')
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(['GET', 'POST', 'GET'])
    expect(String(fetchMock.mock.calls[2][0])).toContain(
      `/v1/admin/practice/question-sets/${SET_ID}`,
    )
  })

  it('简答题与解析正常组装并提交', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({
          status: 201,
          body: successEnvelope(makeQuestion({ id: 'q-1', seq: 1, type: 'SHORT_ANSWER' })),
        })
      }
      return detailResponse()
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="question-type"]').setValue('SHORT_ANSWER')
    await wrapper.get('[data-testid="question-prompt-input"]').setValue('写出文中的关键词')
    await wrapper.get('[data-testid="short-answer-input"]').setValue('stress')
    await wrapper.get('[data-testid="question-explanation"]').setValue('第二段提到该词')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const sent = findAppendCall(fetchMock)
    expect(JSON.parse(String(sent?.body.content))).toEqual({ prompt: '写出文中的关键词' })
    expect(JSON.parse(String(sent?.body.answer))).toEqual({ value: 'stress' })
    expect(JSON.parse(String(sent?.body.explanation))).toEqual({ text: '第二段提到该词' })
  })

  it('动态选项最多 6 个、至少保留 2 个，删除已选答案时清空正确答案', async () => {
    stubFetch(async () => detailResponse())
    const { wrapper } = await mountDetail()

    expect(wrapper.findAll('[data-testid="option-row"]')).toHaveLength(2)
    expect(wrapper.get('[data-testid="remove-option-0"]').attributes('disabled')).toBeDefined()

    for (let index = 0; index < 4; index += 1) {
      await wrapper.get('[data-testid="add-option"]').trigger('click')
    }
    expect(wrapper.findAll('[data-testid="option-row"]')).toHaveLength(6)
    expect(wrapper.get('[data-testid="add-option"]').attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="correct-option-A"]').setValue()
    await wrapper.get('[data-testid="remove-option-0"]').trigger('click')
    expect(wrapper.findAll('[data-testid="option-row"]')).toHaveLength(5)
    await wrapper.get('[data-testid="question-prompt-input"]').setValue('题干')
    for (let index = 0; index < 5; index += 1) {
      await wrapper.get(`[data-testid="option-input-${index}"]`).setValue(`选项 ${index}`)
    }
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[data-testid="answer-error"]').text()).toBe('请选择正确答案')
  })

  it('单选题选项区有正确答案提示文案，且每个圆点带可访问名称', async () => {
    stubFetch(async () => detailResponse())
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="correct-option-hint"]').text()).toBe(
      '点左侧圆点，选出这题的正确答案',
    )
    expect(wrapper.get('[data-testid="correct-option-A"]').attributes('aria-label')).toBe(
      '把选项 A 设为正确答案',
    )
    expect(wrapper.get('[data-testid="correct-option-B"]').attributes('aria-label')).toBe(
      '把选项 B 设为正确答案',
    )
  })

  it('题目集不存在时显示对口提示和返回题库列表按钮', async () => {
    stubFetch(async () =>
      mockResponse({
        status: 404,
        body: errorEnvelope(ERROR_CODES.ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND),
      }),
    )
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-not-found"]').text()).toContain(
      '这套题目集不存在，可能已被删除',
    )
    expect(wrapper.get('[data-testid="detail-not-found"] a').attributes('href')).toBe(
      ROUTES.ADMIN_QUESTION_SETS,
    )
    expect(wrapper.text()).not.toContain('提交的信息有误，请检查后重试')
  })

  it('链接中的题目集 ID 不合法时提示链接不完整，不套用提交错误文案', async () => {
    stubFetch(async () =>
      mockResponse({ status: 400, body: errorEnvelope(ERROR_CODES.VALIDATION_ERROR) }),
    )
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-invalid-link"]').text()).toContain(
      '链接不完整，请从题库列表重新进入',
    )
    expect(wrapper.text()).not.toContain('提交的信息有误，请检查后重试')
  })

  it('题型下拉包含填空题与匹配题', async () => {
    stubFetch(async () => detailResponse())
    const { wrapper } = await mountDetail()

    const options = wrapper
      .get('[data-testid="question-type"]')
      .findAll('option')
      .map((option) => option.text().trim())
    expect(options).toHaveLength(9)
    expect(options).toContain('填空题')
    expect(options).toContain('匹配题')
  })

  it('选择填空题后按题干占位符出现多空答案输入并能提交', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'POST') {
        return mockResponse({
          status: 201,
          body: successEnvelope(makeQuestion({ id: 'q-2', seq: 2, type: 'COMPLETION' })),
        })
      }
      return detailResponse()
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="question-type"]').setValue('COMPLETION')
    const prompt = 'The capital of France is {{1}} and its river is {{2}}.'
    await wrapper.get('[data-testid="question-prompt-input"]').setValue(prompt)
    await flushPromises()

    expect(wrapper.find('[data-testid="completion-fields"]').exists()).toBe(true)
    await wrapper.get('[data-testid="completion-answer-0"]').setValue('Paris')
    await wrapper.get('[data-testid="completion-answer-1"]').setValue('Seine')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const sent = findAppendCall(fetchMock)
    expect(sent?.body.type).toBe('COMPLETION')
    expect(JSON.parse(String(sent?.body.content))).toEqual({ prompt, blankCount: 2 })
    expect(JSON.parse(String(sent?.body.answer))).toEqual({ values: ['Paris', 'Seine'] })
  })

  it('点编辑把题目回填到表单，提交 PATCH 成功后刷新列表并清空表单', async () => {
    const original = makeQuestion({
      id: 'q-1',
      seq: 2,
      content: JSON.stringify({ prompt: '旧题干', options: ['旧选项一', '旧选项二'] }),
      answer: JSON.stringify({ value: 'A' }),
      explanation: JSON.stringify({ text: '旧解析' }),
    })
    const updated = makeQuestion({
      id: 'q-1',
      seq: 2,
      content: JSON.stringify({ prompt: '新题干', options: ['旧选项一', '旧选项二'] }),
      answer: JSON.stringify({ value: 'B' }),
      explanation: JSON.stringify({ text: '旧解析' }),
    })
    let current = [original]
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'PATCH') {
        current = [updated]
        return mockResponse({ body: successEnvelope(updated) })
      }
      return detailResponse(makeDetail(current))
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="admin-question-edit"]').trigger('click')
    expect(wrapper.get('[data-testid="question-form-title"]').text()).toBe('编辑第 2 题')
    expect(wrapper.get('[data-testid="question-prompt-input"]').element).toHaveProperty(
      'value',
      '旧题干',
    )
    expect(wrapper.get('[data-testid="option-input-0"]').element).toHaveProperty(
      'value',
      '旧选项一',
    )
    expect(wrapper.get('[data-testid="option-input-1"]').element).toHaveProperty(
      'value',
      '旧选项二',
    )
    expect(
      (wrapper.get('[data-testid="correct-option-A"]').element as HTMLInputElement).checked,
    ).toBe(true)
    expect(wrapper.get('[data-testid="question-explanation"]').element).toHaveProperty(
      'value',
      '旧解析',
    )
    expect(wrapper.get('[data-testid="question-submit"]').text()).toBe('保存修改')
    expect(wrapper.get('[data-testid="question-edit-cancel"]').text()).toBe('取消编辑')

    await wrapper.get('[data-testid="question-prompt-input"]').setValue('新题干')
    await wrapper.get('[data-testid="correct-option-B"]').setValue()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const patchCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH')
    expect(patchCall).toBeDefined()
    expect(String(patchCall?.[0])).toContain(
      `/v1/admin/practice/question-sets/${SET_ID}/questions/q-1`,
    )
    const body = JSON.parse(String(patchCall?.[1]?.body))
    expect(body.type).toBe('SINGLE_CHOICE')
    expect(JSON.parse(body.content)).toEqual({
      prompt: '新题干',
      options: ['旧选项一', '旧选项二'],
    })
    expect(JSON.parse(body.answer)).toEqual({ value: 'B' })
    expect(JSON.parse(body.explanation)).toEqual({ text: '旧解析' })
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(['GET', 'PATCH', 'GET'])
    expect(wrapper.get('[data-testid="detail-notice"]').text()).toBe('已保存第 2 题')
    expect(wrapper.get('[data-testid="question-form-title"]').text()).toBe('添加题目')
    expect(wrapper.get('[data-testid="question-submit"]').text()).toBe('添加题目')
    expect(wrapper.find('[data-testid="question-edit-cancel"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="question-prompt-input"]').element).toHaveProperty('value', '')
  })

  it('删除题目先弹二次确认，确认后调用 DELETE 并刷新列表', async () => {
    const first = makeQuestion({
      id: 'q-1',
      seq: 1,
      content: JSON.stringify({ prompt: '第一题', options: ['甲', '乙'] }),
    })
    const second = makeQuestion({
      id: 'q-2',
      seq: 2,
      content: JSON.stringify({ prompt: '第二题', options: ['甲', '乙'] }),
    })
    let current = [first, second]
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'DELETE') {
        current = [second]
        return mockResponse({ body: successEnvelope({ deleted: true }) })
      }
      return detailResponse(makeDetail(current))
    })
    const { wrapper } = await mountDetail()

    const rows = wrapper.findAll('[data-testid="question-row"]')
    await rows[0].get('[data-testid="admin-question-delete"]').trigger('click')
    const dialog = wrapper.get('[data-testid="admin-question-delete-dialog"]')
    expect(dialog.get('[data-testid="admin-question-delete-message"]').text()).toBe(
      '删除第 1 题后，后面的题号会自动前移，确定删除？',
    )
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false)

    await dialog.get('[data-testid="admin-question-delete-cancel"]').trigger('click')
    expect(wrapper.find('[data-testid="admin-question-delete-dialog"]').exists()).toBe(false)
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false)

    await wrapper.get('[data-testid="admin-question-delete"]').trigger('click')
    await wrapper.get('[data-testid="admin-question-delete-confirm"]').trigger('click')
    await flushPromises()

    const deleteCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'DELETE')
    expect(deleteCall).toBeDefined()
    expect(String(deleteCall?.[0])).toContain(
      `/v1/admin/practice/question-sets/${SET_ID}/questions/q-1`,
    )
    expect(wrapper.find('[data-testid="admin-question-delete-dialog"]').exists()).toBe(false)
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(['GET', 'DELETE', 'GET'])
    expect(wrapper.get('[data-testid="detail-notice"]').text()).toBe('题目已删除')
  })

  it('删除最后一题遇到 409 时把「题组至少要保留一道题」原样展示给管理员', async () => {
    const fetchMock = stubFetch(async (_input, init) => {
      if (init?.method === 'DELETE') {
        return mockResponse({
          status: 409,
          body: errorEnvelope(ERROR_CODES.ADMIN_PRACTICE_QUESTION_LAST_ONE),
        })
      }
      return detailResponse(makeDetail([makeQuestion()]))
    })
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="admin-question-delete"]').trigger('click')
    await wrapper.get('[data-testid="admin-question-delete-confirm"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="admin-question-delete-error"]').text()).toContain(
      '题组至少要保留一道题',
    )
    expect(wrapper.get('[data-testid="admin-question-delete-dialog"]').text()).toContain('删除')
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual(['GET', 'DELETE'])
  })
})
