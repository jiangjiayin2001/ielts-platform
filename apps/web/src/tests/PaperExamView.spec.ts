import { nextTick } from 'vue'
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

function makeWritingSession(): PaperSessionData {
  return makeSessionData({
    skill: 'WRITING',
    parts: [
      {
        id: 'part-writing',
        partLabel: 'Task 1',
        partOrder: 1,
        title: 'Writing Task 1',
        instructions: '描述图表主要特征',
        passageText: '',
        questions: [
          {
            id: 'w1',
            number: 1,
            seq: 1,
            type: 'ESSAY',
            content: {
              prompt: 'Task 1 prompt: describe the chart',
              minWords: 150,
              imageUrl: 'https://example.com/chart.png',
            },
          },
          {
            id: 'w2',
            number: 2,
            seq: 2,
            type: 'ESSAY',
            content: { prompt: 'Task 2 prompt: discuss both views', minWords: 250 },
          },
        ],
      },
    ],
  })
}

function makeListeningSession(): PaperSessionData {
  const questions = Array.from({ length: 40 }, (_, index) => {
    const number = index + 1
    return {
      id: `l${number}`,
      number,
      seq: number,
      type: 'COMPLETION' as const,
      content: { prompt: `Question ${number} {{1}}`, blankCount: 1 },
    }
  })
  return makeSessionData({
    skill: 'LISTENING',
    parts: [
      {
        id: 'part-listening',
        partLabel: 'Part 1',
        partOrder: 1,
        title: 'Listening Part 1',
        instructions: '听音频完成填空',
        passageText: '',
        audioUrl: '/audio/listening.mp3',
        questions,
      },
    ],
  })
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
    if (url.endsWith('/api/v1/writing/reviews') && init?.method === 'POST') {
      return mockResponse({
        status: 202,
        body: successEnvelope({ reviewId: 'review-1', status: 'PENDING' }),
      })
    }
    return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
  })
}

async function mountExam(path = `/app/papers/${PAPER_ID}/READING`) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/app/papers/:paperId/:skill', component: PaperExamView },
      { path: '/app/papers/:paperId/:skill/result', component: { template: '<div>result</div>' } },
      { path: '/app/practice', component: { template: '<div>center</div>' } },
    ],
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(PaperExamView, { global: { plugins: [router] }, attachTo: document.body })
  await flushPromises()
  return { wrapper, router }
}

function selectTextIn(element: Element, text: string): void {
  const textNode = element.firstChild
  if (!textNode || textNode.nodeType !== Node.TEXT_NODE) throw new Error('找不到文本节点')
  const content = textNode.textContent ?? ''
  const start = content.indexOf(text)
  if (start < 0) throw new Error(`找不到选中文本：${text}`)
  const range = document.createRange()
  range.setStart(textNode, start)
  range.setEnd(textNode, start + text.length)
  const selection = window.getSelection()
  selection?.removeAllRanges()
  selection?.addRange(range)
}

function readMarks(): {
  highlights: { id: string; anchorText: string; occurrence: number; color: string }[]
  notes: { id: string; anchorText: string; text: string; createdAt: string }[]
} {
  const raw = window.localStorage.getItem(`ashore:exam:${SESSION_ID}:marks`)
  if (!raw) return { highlights: [], notes: [] }
  return JSON.parse(raw) as {
    highlights: { id: string; anchorText: string; occurrence: number; color: string }[]
    notes: { id: string; anchorText: string; text: string; createdAt: string }[]
  }
}

enableAutoUnmount(afterEach)

describe('机考答题页 PaperExamView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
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

  it('阅读页左右分栏是两个独立滚动容器，并显示题组范围与迷你导航', async () => {
    const session = makeSessionData()
    for (const question of session.parts[0].questions) question.content.groupKey = 'G1'
    setupFetch(session)
    const { wrapper } = await mountExam()

    const materialPane = wrapper.get('[data-pane="material"]')
    const questionsPane = wrapper.get('[data-pane="questions"]')
    expect(materialPane.classes()).toContain('exam-shell__pane--material')
    expect(questionsPane.classes()).toContain('exam-shell__pane--questions')
    const materialEl = wrapper.get('[data-testid="exam-material"]')
    const questionsEl = wrapper.get('[data-testid="exam-questions"]')
    expect(materialPane.element.contains(materialEl.element)).toBe(true)
    expect(questionsPane.element.contains(questionsEl.element)).toBe(true)
    expect(wrapper.get('[data-testid="exam-tab-material"]').text()).toBe('材料')
    expect(wrapper.get('[data-testid="exam-tab-questions"]').text()).toBe('题目')
    expect(wrapper.get('[data-testid="question-range-label"]').text()).toBe('Questions 1–5')
    expect(wrapper.find('[data-testid="mini-nav-1"]').exists()).toBe(true)
    expect(wrapper.get('.exam-reading__passage').text()).toContain('第二段原文')
  })

  it('答题条按 Part 分段：只列当前 Part 题号，可用按钮翻到下一个 Part', async () => {
    const base = makeSessionData()
    const allQuestions = base.parts[0].questions
    const session = makeSessionData({
      parts: [
        {
          id: 'part-1',
          partLabel: 'Passage 1',
          partOrder: 1,
          title: 'The quiet return of the tram',
          instructions: '',
          passageText: '第一篇文章原文',
          questions: allQuestions.slice(0, 3),
        },
        {
          id: 'part-2',
          partLabel: 'Passage 2',
          partOrder: 2,
          title: 'What makes a street worth walking down',
          instructions: '',
          passageText: '第二篇文章原文',
          questions: allQuestions.slice(3, 5),
        },
      ],
    })
    setupFetch(session)
    const { wrapper } = await mountExam()

    expect(wrapper.findAll('[data-testid="answer-strip-item"]')).toHaveLength(3)
    expect(wrapper.get('[data-testid="exam-part-progress"]').text()).toBe('第 1 / 2 部分')
    expect(wrapper.get('[data-testid="exam-part-prev"]').attributes('disabled')).toBeDefined()
    expect(wrapper.findAll('[data-testid="exam-question"]')).toHaveLength(3)

    await wrapper.get('[data-testid="exam-part-next"]').trigger('click')
    await nextTick()

    expect(wrapper.get('[data-testid="exam-part-progress"]').text()).toBe('第 2 / 2 部分')
    expect(wrapper.get('[data-testid="exam-part-next"]').attributes('disabled')).toBeDefined()
    const numbers = wrapper
      .findAll('[data-testid="answer-strip-item"]')
      .map((item) => item.attributes('data-number'))
    expect(numbers).toEqual(['4', '5'])
    expect(wrapper.get('[data-testid="exam-questions"]').text()).toContain(
      'What makes a street worth walking down',
    )
    expect(wrapper.get('.exam-reading__passage').text()).toContain('第二篇文章原文')

    await wrapper.get('[data-testid="exam-part-prev"]').trigger('click')
    await nextTick()

    expect(wrapper.get('[data-testid="exam-part-progress"]').text()).toBe('第 1 / 2 部分')
    expect(wrapper.get('.exam-reading__passage').text()).toContain('第一篇文章原文')
  })

  it('本地存的是已交卷会话时重新开一次作答，落在新会话上而不是死会话', async () => {
    window.localStorage.setItem(`paper-session:${PAPER_ID}:READING`, 'session-old')
    const submittedSession = makeSessionData({ sessionId: 'session-old', status: 'SUBMITTED' })
    const freshSession = makeSessionData({ status: 'IN_PROGRESS' })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (url.endsWith('/api/v1/paper-sessions/session-old') && init?.method === 'GET') {
        return mockResponse({ body: successEnvelope(submittedSession) })
      }
      if (url.endsWith(`/api/v1/papers/${PAPER_ID}/sessions`) && init?.method === 'POST') {
        return mockResponse({ status: 201, body: successEnvelope(freshSession) })
      }
      return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
    })

    const { wrapper } = await mountExam()

    expect(wrapper.get('[data-testid="exam-paper-title"]').text()).toBe('剑桥雅思 19 Test 1')
    expect(wrapper.find('[data-testid="exam-submit-error"]').exists()).toBe(false)
    expect(window.localStorage.getItem(`paper-session:${PAPER_ID}:READING`)).toBe(SESSION_ID)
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

  it('写作页左右分栏展示题目与作答框，字数统计与 Task 切换不丢草稿', async () => {
    setupFetch(makeWritingSession())
    const { wrapper } = await mountExam(`/app/papers/${PAPER_ID}/WRITING`)

    const writingMaterial = wrapper.get('[data-pane="material"]')
    const writingQuestionsPane = wrapper.get('[data-pane="questions"]')
    expect(writingMaterial.find('[data-testid="exam-writing-material"]').exists()).toBe(true)
    expect(writingQuestionsPane.find('[data-testid="exam-writing"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="exam-writing-word-count"]').text()).toBe('Word count: 0')
    expect(wrapper.get('[data-testid="exam-writing-words-to-go"]').text()).toContain('还差 150 词')

    const writingField = wrapper.get('[data-testid="exam-writing-input"]')
    await writingField.setValue('one two three')
    expect(wrapper.get('[data-testid="exam-writing-word-count"]').text()).toBe('Word count: 3')
    expect(wrapper.get('[data-testid="exam-writing-words-to-go"]').text()).toContain('还差 147 词')

    await wrapper.get('[data-testid="writing-task-tab-1"]').trigger('click')
    await nextTick()
    expect((writingField.element as HTMLTextAreaElement).value).toBe('')
    const materialText = wrapper.get('[data-testid="exam-writing-material"]').text()
    expect(materialText).toContain('Task 2 prompt: discuss both views')

    await wrapper.get('[data-testid="writing-task-tab-0"]').trigger('click')
    await nextTick()
    expect((writingField.element as HTMLTextAreaElement).value).toBe('one two three')

    await wrapper.get('[data-testid="writing-image-button"]').trigger('click')
    expect(wrapper.find('[data-testid="writing-image-preview"]').exists()).toBe(true)
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await nextTick()
    expect(wrapper.find('[data-testid="writing-image-preview"]').exists()).toBe(false)
  })

  it('写作页点「提交本题」只提交这一篇作文进批改队列，不弹交卷确认', async () => {
    const fetchMock = setupFetch(makeWritingSession())
    const { wrapper } = await mountExam(`/app/papers/${PAPER_ID}/WRITING`)

    await wrapper
      .get('[data-testid="exam-writing-input"]')
      .setValue('Global warming is a real problem.')
    await wrapper.get('[data-testid="exam-writing-submit-task"]').trigger('click')
    await flushPromises()

    const reviewCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith('/api/v1/writing/reviews') && init?.method === 'POST',
    )
    expect(reviewCall).toBeTruthy()
    const body = JSON.parse(String(reviewCall?.[1]?.body ?? '{}'))
    expect(body.taskType).toBe('TASK1')
    expect(body.essayText).toContain('Global warming')
    expect(body.sessionId).toBe(SESSION_ID)

    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(false)
    const hint = wrapper.get('[data-testid="exam-writing-review-submitted"]')
    expect(hint.text()).toContain('已提交批改')
  })

  it('听力页显示音频条与 1–40 答题条，可跳题、切上一题并标记 Review', async () => {
    setupFetch(makeListeningSession())
    const { wrapper } = await mountExam(`/app/papers/${PAPER_ID}/LISTENING`)

    expect(wrapper.get('[data-testid="exam-shell"]').text()).toContain('听力')
    expect(wrapper.get('[data-testid="exam-audio-bar"]').text()).toContain('播放')
    const audioEl = wrapper.get('[data-testid="exam-audio"]')
    expect(audioEl.attributes('src')).toBe('/audio/listening.mp3')
    expect(wrapper.find('[data-testid="audio-rate-0.75"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="audio-rate-1.5"]').exists()).toBe(true)
    expect(wrapper.get('.exam-shell__body').classes()).toContain('exam-shell__body--single')
    expect(wrapper.findAll('[data-testid="answer-strip-item"]')).toHaveLength(40)

    const lastItem = wrapper.get('[data-testid="answer-strip-item"][data-number="40"]')
    await lastItem.trigger('click')
    await nextTick()
    const activeQuestion = wrapper.get('.exam-question--current')
    expect(activeQuestion.attributes('data-question-number')).toBe('40')

    await wrapper.get('[data-testid="review-toggle"]').trigger('change')
    await nextTick()
    const currentItem = wrapper.get('[data-testid="answer-strip-item"][data-number="40"]')
    expect(currentItem.classes()).toContain('answer-strip__item--marked')
    expect(currentItem.find('.answer-strip__mark').exists()).toBe(true)
    const reviewToggle = wrapper.get('[data-testid="review-toggle"]')
    expect((reviewToggle.element as HTMLInputElement).checked).toBe(true)

    await wrapper.get('[data-testid="answer-strip-prev"]').trigger('click')
    await nextTick()
    const prevActive = wrapper.get('.exam-question--current')
    expect(prevActive.attributes('data-question-number')).toBe('39')
    expect(wrapper.find('[data-testid="mini-nav-1"]').exists()).toBe(false)
  })

  it('暂停后出现遮罩与文案，主体标记 inert 阻止输入，点击遮罩恢复', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    await wrapper.get('[data-testid="pause-toggle"]').trigger('click')
    await nextTick()

    const overlay = wrapper.get('[data-testid="exam-pause-overlay"]')
    expect(overlay.text()).toContain('已暂停，点击继续作答')
    expect(wrapper.get('.exam-shell__body').attributes('inert')).toBeDefined()
    expect(wrapper.get('.exam-shell__footer').attributes('inert')).toBeDefined()
    expect(wrapper.get('[data-testid="pause-toggle"]').text()).toBe('继续作答')

    await overlay.trigger('click')
    await nextTick()
    expect(wrapper.find('[data-testid="exam-pause-overlay"]').exists()).toBe(false)
    expect(wrapper.get('.exam-shell__body').attributes('inert')).toBeUndefined()
  })

  it('选中文章文字可高亮为 mark，刷新重新挂载后从 localStorage 还原', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    selectTextIn(wrapper.get('.exam-reading__passage').element, '第一段原文')
    await wrapper.trigger('mouseup')
    await nextTick()
    expect(wrapper.find('[data-testid="highlight-toolbar"]').exists()).toBe(true)

    await wrapper.get('[data-testid="highlight-button"]').trigger('click')
    await nextTick()
    const marks = wrapper.findAll('mark.exam-highlight')
    expect(marks).toHaveLength(1)
    expect(marks[0].text()).toBe('第一段原文')
    expect(readMarks().highlights).toEqual([
      expect.objectContaining({ anchorText: '第一段原文', occurrence: 0 }),
    ])

    wrapper.unmount()
    setupFetch()
    const second = await mountExam()
    await flushPromises()
    await nextTick()
    await nextTick()
    const restored = second.wrapper.findAll('mark.exam-highlight')
    expect(restored).toHaveLength(1)
    expect(restored[0].text()).toBe('第一段原文')

    await restored[0].trigger('click')
    await nextTick()
    expect(second.wrapper.findAll('mark.exam-highlight')).toHaveLength(0)
    expect(readMarks().highlights).toEqual([])
  })

  it('题干和选项文字也能划词高亮与记笔记', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    const question = wrapper.get('[data-question-number="1"]')
    expect(
      question
        .get('[data-testid="exam-question"] .exam-question__prompt')
        .attributes('data-highlight-scope'),
    ).toBeDefined()

    const firstOption = question.findAll('[data-testid="exam-option"]')[0]
    selectTextIn(firstOption.get('.exam-option__text').element, 'Alpha')
    await wrapper.trigger('mouseup')
    await nextTick()
    expect(wrapper.find('[data-testid="highlight-toolbar"]').exists()).toBe(true)

    await wrapper.get('[data-testid="highlight-button"]').trigger('click')
    await nextTick()

    const marks = wrapper.findAll('mark.exam-highlight')
    expect(marks).toHaveLength(1)
    expect(marks[0].text()).toBe('Alpha')
    expect(marks[0].element.closest('[data-testid="exam-option"]')).not.toBeNull()
    expect(readMarks().highlights).toEqual([
      expect.objectContaining({ anchorText: 'Alpha', occurrence: 0 }),
    ])
  })

  it('笔记保存后抽屉出现条目，可单条删除并同步更新 localStorage', async () => {
    setupFetch()
    const { wrapper } = await mountExam()

    selectTextIn(wrapper.get('.exam-reading__passage').element, '第二段原文')
    await wrapper.trigger('mouseup')
    await nextTick()
    await wrapper.get('[data-testid="note-button"]').trigger('click')
    await nextTick()

    expect(wrapper.find('[data-testid="note-editor"]').exists()).toBe(true)
    await wrapper.get('[data-testid="note-input"]').setValue('重点句')
    await wrapper.get('[data-testid="note-save"]').trigger('click')
    await nextTick()

    expect(wrapper.get('[data-testid="notes-button"]').text()).toBe('笔记 (1)')
    expect(wrapper.findAll('[data-testid="note-item"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="note-item"]').text()).toContain('重点句')
    expect(readMarks().notes).toEqual([
      expect.objectContaining({ anchorText: '第二段原文', text: '重点句' }),
    ])

    await wrapper.get('[data-testid="note-delete"]').trigger('click')
    await nextTick()
    expect(wrapper.findAll('[data-testid="note-item"]')).toHaveLength(0)
    expect(wrapper.find('[data-testid="notes-empty"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="notes-button"]').text()).toBe('笔记 (0)')
    expect(readMarks().notes).toEqual([])
  })

  it('高亮与笔记不进入交卷答案数据', async () => {
    const fetchMock = setupFetch()
    const { wrapper } = await mountExam()

    await wrapper
      .get('[data-question-number="1"]')
      .findAll('[data-testid="exam-option"]')[0]
      .trigger('click')
    selectTextIn(wrapper.get('.exam-reading__passage').element, '第一段原文')
    await wrapper.trigger('mouseup')
    await nextTick()
    await wrapper.get('[data-testid="highlight-button"]').trigger('click')
    await nextTick()

    await wrapper.get('[data-testid="submit-paper-button"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()

    const submitCall = fetchMock.mock.calls.find(
      ([input, init]) => init?.method === 'POST' && String(input).endsWith('/submit'),
    )
    expect(submitCall).toBeTruthy()
    const body = String(submitCall?.[1]?.body ?? '')
    expect(JSON.parse(body)).toEqual({ answers: [{ questionNumber: 1, value: 'A' }] })
    expect(body).not.toContain('第一段原文')
    expect(body).not.toContain('highlight')
  })
})
