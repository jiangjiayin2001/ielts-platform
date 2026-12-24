import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PaperResultData, PaperSessionData } from '../api/types'
import PaperExamView from '../views/PaperExamView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const PAPER_ID = 'paper-1'
const SESSION_ID = 'session-1'

function makeSessionData(overrides: Partial<PaperSessionData> = {}): PaperSessionData {
  return {
    sessionId: SESSION_ID,
    paperId: PAPER_ID,
    paperTitle: '剑桥雅思 19 Test 1',
    skill: 'READING',
    timeLimitSeconds: 3600,
    startedAt: new Date().toISOString(),
    parts: [
      {
        id: 'part-1',
        partLabel: 'Part 1',
        partOrder: 1,
        title: 'Reading Passage 1',
        instructions: '请阅读原文后作答',
        passageText: '第一段原文\n第二段原文',
        questions: [
          {
            id: 'q1',
            number: 1,
            seq: 1,
            type: 'SINGLE_CHOICE',
            content: { prompt: '单选题干', options: ['Alpha', 'Beta', 'Gamma'] },
          },
          {
            id: 'q2',
            number: 2,
            seq: 2,
            type: 'MULTIPLE_ANSWER',
            content: {
              prompt: '多选题干',
              options: ['One', 'Two', 'Three', 'Four'],
              maxChoices: 2,
            },
          },
          {
            id: 'q3',
            number: 3,
            seq: 3,
            type: 'COMPLETION',
            content: { prompt: 'The {{1}} and {{2}} are here.', blankCount: 2 },
          },
          {
            id: 'q4',
            number: 4,
            seq: 4,
            type: 'SHORT_ANSWER',
            content: { prompt: '简答题干' },
          },
          {
            id: 'q5',
            number: 5,
            seq: 5,
            type: 'ESSAY',
            content: { prompt: '作文题干', minWords: 250 },
          },
        ],
      },
    ],
    answers: [],
    ...overrides,
  }
}

function makeResultData(): PaperResultData {
  return {
    sessionId: SESSION_ID,
    skill: 'READING',
    submittedAt: new Date().toISOString(),
    elapsedSeconds: 600,
    totalQuestions: 5,
    gradableCount: 4,
    correctCount: 1,
    scorePercent: 25,
    estimatedBand: 5,
    parts: [{ partLabel: 'Part 1', questions: [] }],
  }
}

function setupFetch(session: PaperSessionData = makeSessionData()) {
  return stubFetch(async (input, init) => {
    const url = String(input)
    if (url.endsWith(`/api/v1/papers/${PAPER_ID}/sessions`) && init?.method === 'POST') {
      return mockResponse({ status: 201, body: successEnvelope(session) })
    }
    if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}`) && init?.method === 'GET') {
      return mockResponse({ body: successEnvelope(session) })
    }
    if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}/answers`) && init?.method === 'PUT') {
      return mockResponse({ body: successEnvelope({ savedCount: 1 }) })
    }
    if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}/submit`) && init?.method === 'POST') {
      return mockResponse({ body: successEnvelope(makeResultData()) })
    }
    return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
  })
}

async function mountExam() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/app/papers/:paperId/:skill', component: PaperExamView },
      { path: '/app/papers/:paperId/:skill/result', component: { template: '<div>result</div>' } },
      { path: '/app/practice', component: { template: '<div>center</div>' } },
    ],
  })
  await router.push(`/app/papers/${PAPER_ID}/READING`)
  await router.isReady()
  const wrapper = mount(PaperExamView, { global: { plugins: [router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('机考答题页 PaperExamView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('加载会话后渲染顶栏、倒计时、材料与逐题控件', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    expect(wrapper.get('[data-testid="exam-paper-title"]').text()).toBe('剑桥雅思 19 Test 1')
    expect(wrapper.get('[data-testid="exam-paper-skill"]').text()).toBe('阅读')
    expect(wrapper.get('[data-testid="exam-countdown"]').text()).toMatch(/\d{2}:\d{2}/)
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toContain('0 / 5')
    expect(wrapper.findAll('[data-testid="exam-question"]')).toHaveLength(5)
    expect(wrapper.get('[data-testid="exam-material"]').text()).toContain('第一段原文')
    expect(wrapper.findAll('[data-testid="answer-strip-item"]')).toHaveLength(5)
  })

  it('点击单选题选项后经 debounce 调用保存草稿接口并显示已自动保存', async () => {
    const fetchMock = setupFetch()
    const { wrapper } = await mountExam()

    const options = wrapper.get('[data-question-number="1"]').findAll('[data-testid="exam-option"]')
    await options[0].trigger('click')
    await flushPromises()
    await new Promise((resolve) => setTimeout(resolve, 900))
    await flushPromises()

    const saveCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(saveCall).toBeTruthy()
    expect(String(saveCall?.[0])).toContain(`/api/v1/paper-sessions/${SESSION_ID}/answers`)
    expect(JSON.parse(String(saveCall?.[1]?.body))).toEqual({
      answers: [{ questionNumber: 1, value: 'A' }],
    })
    expect(wrapper.get('[data-testid="save-status"]').text()).toContain('已自动保存')
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toContain('1 / 5')
  })

  it('COMPLETION 按 blankCount 渲染出 2 个内联输入框', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    const completion = wrapper.get('[data-question-number="3"]')
    expect(completion.findAll('input.exam-blank-input')).toHaveLength(2)
    expect(completion.find('[data-testid="exam-blank-0"]').exists()).toBe(true)
    expect(completion.find('[data-testid="exam-blank-1"]').exists()).toBe(true)
  })

  it('MULTIPLE_ANSWER 选满 2 个后第三个选项置灰不可再选', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    const multi = wrapper.get('[data-question-number="2"]')
    expect(multi.findAll('[data-testid="exam-option"]')).toHaveLength(4)

    await multi.findAll('[data-testid="exam-option"]')[0].trigger('click')
    await multi.findAll('[data-testid="exam-option"]')[1].trigger('click')

    const updated = multi.findAll('[data-testid="exam-option"]')
    expect(updated[0].attributes('disabled')).toBeUndefined()
    expect(updated[1].attributes('disabled')).toBeUndefined()
    expect(updated[2].attributes('disabled')).toBeDefined()
    expect(updated[3].attributes('disabled')).toBeDefined()
  })

  it('点击交卷弹出确认框并提示未作答题数', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    await wrapper.get('[data-testid="submit-paper-button"]').trigger('click')
    await flushPromises()

    const dialog = wrapper.get('[data-testid="confirm-dialog"]')
    expect(dialog.text()).toContain('还有 5 题未作答，确定交卷？')
  })

  it('MATCHING 选项自带 i. 前缀时按钮只显示原始文本', async () => {
    const session = makeSessionData({
      parts: [
        {
          id: 'part-matching',
          partLabel: 'Part 1',
          partOrder: 1,
          title: 'Matching',
          instructions: '请匹配',
          passageText: '',
          questions: [
            {
              id: 'q-match',
              number: 1,
              seq: 1,
              type: 'MATCHING',
              content: {
                prompt: '匹配题干',
                pool: ['i. The importance of routes...', 'ii. Why attractions...'],
              },
            },
          ],
        },
      ],
    })
    setupFetch(session)
    const { wrapper } = await mountExam()

    const buttons = wrapper
      .get('[data-testid="exam-matching"]')
      .findAll('[data-testid="exam-option"]')
    expect(buttons).toHaveLength(2)
    expect(buttons.map((button) => button.text())).toEqual([
      'i. The importance of routes...',
      'ii. Why attractions...',
    ])
    expect(buttons[0].find('.exam-option__badge').exists()).toBe(false)
  })

  it('已有会话时刷新用 GET 恢复并回填后端答案', async () => {
    window.localStorage.setItem(`paper-session:${PAPER_ID}:READING`, SESSION_ID)
    const session = makeSessionData({
      answers: [{ questionId: 'q1', number: 1, value: 'B' }],
    })
    const fetchMock = setupFetch(session)
    const { wrapper } = await mountExam()

    expect(
      fetchMock.mock.calls.some(
        ([input, init]) =>
          init?.method === 'GET' && String(input).endsWith(`/api/v1/paper-sessions/${SESSION_ID}`),
      ),
    ).toBe(true)
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toContain('1 / 5')
    const selected = wrapper
      .get('[data-question-number="1"]')
      .findAll('[data-testid="exam-option"]')
      .filter((option) => option.classes().includes('exam-option--selected'))
    expect(selected).toHaveLength(1)
    expect(selected[0].text()).toContain('Beta')
  })
})
