import { nextTick } from 'vue'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PracticeResultData, PracticeSessionData, QuestionSetSummary } from '../api/practice'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import PracticeView from '../views/PracticeView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const SET_ID = 'set-reading-1'
const SESSION_ID = 'session-1'

function makeQuestionSet(overrides: Partial<QuestionSetSummary> = {}): QuestionSetSummary {
  return {
    id: SET_ID,
    title: '阅读真题精练 A',
    skill: 'READING',
    level: 'B1',
    questionCount: 2,
    ...overrides,
  }
}

function makeSessionData(overrides: Partial<PracticeSessionData> = {}): PracticeSessionData {
  return {
    session: {
      id: SESSION_ID,
      questionSetId: SET_ID,
      status: 'IN_PROGRESS',
      startedAt: '2026-12-24T08:00:00Z',
      submittedAt: null,
      totalQuestions: 2,
      correctCount: null,
      elapsedSeconds: null,
      scorePercent: null,
    },
    questions: [
      {
        id: 'q1',
        seq: 1,
        type: 'SINGLE_CHOICE',
        prompt: '选择最符合文意的选项',
        options: ['Alpha', 'Beta', 'Gamma'],
      },
      {
        id: 'q2',
        seq: 2,
        type: 'SHORT_ANSWER',
        prompt: '填写文章中的关键词',
        options: [],
      },
    ],
    ...overrides,
  }
}

function makeResultData(overrides: Partial<PracticeResultData> = {}): PracticeResultData {
  return {
    result: {
      sessionId: SESSION_ID,
      status: 'SUBMITTED',
      submittedAt: '2026-12-24T08:10:00Z',
      totalQuestions: 2,
      correctCount: 1,
      scorePercent: 50,
      elapsedSeconds: 600,
    },
    items: [
      {
        questionId: 'q1',
        seq: 1,
        prompt: '选择最符合文意的选项',
        givenAnswer: 'B',
        correctAnswer: 'B',
        correct: true,
        gradable: true,
        explanation: '第二段明确提到该观点',
      },
      {
        questionId: 'q2',
        seq: 2,
        prompt: '填写文章中的关键词',
        givenAnswer: 'anxiety',
        correctAnswer: 'stress',
        correct: false,
        gradable: true,
        explanation: '原文使用 stress 而非 anxiety',
      },
    ],
    ...overrides,
  }
}

function listResponse(items: QuestionSetSummary[] = [makeQuestionSet()]): Response {
  return mockResponse({ body: successEnvelope({ items }) })
}

async function mountPractice() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_HOME, component: { template: '<div>home</div>' } },
      { path: ROUTES.STUDENT_DRILLS, component: { template: '<div>drills</div>' } },
      { path: ROUTES.STUDENT_PRACTICE, component: PracticeView },
    ],
  })
  await router.push(ROUTES.STUDENT_PRACTICE)
  await router.isReady()
  const confirmMock = vi.fn(() => true)
  vi.stubGlobal('confirm', confirmMock)
  const wrapper = mount(PracticeView, {
    global: { plugins: [pinia, router] },
    attachTo: document.body,
  })
  await flushPromises()
  return { wrapper, router, confirmMock }
}

function selectTextIn(element: Element, text: string): void {
  const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT)
  let node = walker.nextNode()
  while (node) {
    const content = node.textContent ?? ''
    const start = content.indexOf(text)
    if (start >= 0) {
      const range = document.createRange()
      range.setStart(node, start)
      range.setEnd(node, start + text.length)
      const selection = window.getSelection()
      selection?.removeAllRanges()
      selection?.addRange(range)
      return
    }
    node = walker.nextNode()
  }
  throw new Error(`找不到选中文本：${text}`)
}

type PracticeWrapper = Awaited<ReturnType<typeof mountPractice>>['wrapper']

async function enterAnswering(wrapper: PracticeWrapper) {
  await wrapper.get('[data-testid="practice-start"]').trigger('click')
  await flushPromises()
}

async function answerAll(wrapper: PracticeWrapper) {
  const questions = wrapper.findAll('[data-testid="practice-question"]')
  await questions[0].findAll('.practice__option')[1].trigger('click')
  await questions[1].get('input').setValue('  anxiety  ')
  await flushPromises()
}

describe('学员练习页', () => {
  enableAutoUnmount(afterEach)

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('挂载后加载题库并渲染技能/等级/题数，题数为 0 的练习禁止开始', async () => {
    const fetchMock = stubFetch(async () =>
      listResponse([
        makeQuestionSet(),
        makeQuestionSet({ id: 'set-empty', title: '空题组', questionCount: 0 }),
      ]),
    )
    const { wrapper } = await mountPractice()

    expect(String(fetchMock.mock.calls[0][0])).toContain('/api/v1/practice/question-sets')
    expect(fetchMock.mock.calls[0][1]?.method).toBe('GET')
    expect(wrapper.find('.practice__back').exists()).toBe(false)
    expect(wrapper.get('h1').text()).toBe('选择一套练习')

    const sets = wrapper.findAll('[data-testid="practice-set"]')
    expect(sets).toHaveLength(2)
    expect(sets[0].text()).toContain('阅读真题精练 A')
    expect(sets[0].text()).toContain('阅读 · 难度 B1 · 2 题')
    expect(sets[0].get('[data-testid="practice-start"]').attributes('disabled')).toBeUndefined()
    expect(sets[1].get('[data-testid="practice-start"]').attributes('disabled')).toBeDefined()
  })

  it('题库为空时显示空状态，加载失败时只显示错误码中文文案', async () => {
    stubFetch(async () => listResponse([]))
    const { wrapper } = await mountPractice()
    expect(wrapper.get('[data-testid="practice-empty"]').text()).toBe('暂无可用练习，请稍后再来')

    stubFetch(async () =>
      mockResponse({ status: 500, body: errorEnvelope(ERROR_CODES.INTERNAL_ERROR) }),
    )
    const { wrapper: errorWrapper } = await mountPractice()
    const error = errorWrapper.get('[data-testid="practice-error"]')
    expect(error.text()).toBe('服务暂时不可用，请稍后重试')
    expect(error.attributes('role')).toBe('alert')
    expect(errorWrapper.text()).not.toContain('Sensitive English backend message')
  })

  it('开始练习后按 A/B/C 规范化选项、校验全部作答并按规范格式交卷', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(makeResultData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()

    await enterAnswering(wrapper)
    const startCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(startCall?.[0]).toContain('/api/v1/practice/sessions')
    expect(JSON.parse(String(startCall?.[1]?.body))).toEqual({ questionSetId: SET_ID })

    expect(wrapper.find('[data-testid="practice-answering"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="practice-set-list"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="exam-title"]').text()).toBe('阅读真题精练 A')
    expect(wrapper.get('[data-testid="exam-timer"]').text()).toContain('已用')
    expect(wrapper.get('[data-testid="exam-timer"]').text()).not.toContain('剩余')
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toBe('已答 0 / 2')
    expect(wrapper.get('[data-testid="practice-submit"]').attributes('disabled')).toBeUndefined()
    expect(wrapper.get('[data-testid="exam-unanswered"]').text()).toBe('还有 2 题未作答')
    expect(wrapper.text()).toContain('单选题')
    expect(wrapper.text()).toContain('简答题')

    const questions = wrapper.findAll('[data-testid="practice-question"]')
    expect(questions).toHaveLength(2)
    const beta = questions[0].findAll('.practice__option')[1]
    expect(beta.attributes('aria-pressed')).toBe('false')
    await beta.trigger('click')
    expect(beta.classes()).toContain('practice__option--selected')
    expect(beta.attributes('aria-pressed')).toBe('true')
    expect(beta.text()).toContain('✓ 已选')
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toBe('已答 1 / 2')
    expect(wrapper.get('[data-testid="practice-submit"]').attributes('disabled')).toBeUndefined()

    await questions[1].get('input').setValue('   ')
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toBe('已答 1 / 2')
    expect(wrapper.get('[data-testid="exam-unanswered"]').text()).toBe('还有 1 题未作答')
    expect(wrapper.get('[data-testid="practice-submit"]').attributes('disabled')).toBeUndefined()

    await questions[1].get('input').setValue('  anxiety  ')
    expect(wrapper.get('[data-testid="exam-progress"]').text()).toBe('已答 2 / 2')
    expect(wrapper.get('[data-testid="practice-submit"]').attributes('disabled')).toBeUndefined()

    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()

    const submitCall = fetchMock.mock.calls.find(([, init]) =>
      String(init?.body ?? '').includes('elapsedSeconds'),
    )
    const submitBody = JSON.parse(String(submitCall?.[1]?.body))
    expect(submitBody.answers).toEqual([
      { questionId: 'q1', answer: 'B' },
      { questionId: 'q2', answer: 'anxiety' },
    ])
    expect(submitBody.elapsedSeconds).toBeGreaterThanOrEqual(1)
    expect(wrapper.find('[data-testid="practice-result"]').exists()).toBe(true)
  })

  it('结果页展示得分、逐题判定与错题解析，再练一次会重新开练', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(makeResultData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)
    await answerAll(wrapper)
    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="drill-result-score"]').text()).toBe('得分 1/2 · 正确率 50%')
    expect(wrapper.get('[data-testid="drill-result-back"]').text()).toBe('返回精练列表')
    const items = wrapper.findAll('[data-testid="drill-result-item"]')
    expect(items).toHaveLength(2)
    expect(items[0].text()).toContain('正确')
    expect(items[0].text()).toContain('你的答案：Beta')
    expect(items[0].text()).toContain('正确答案：Beta')
    expect(items[0].text()).toContain('第二段明确提到该观点')
    expect(items[1].text()).toContain('错误')
    expect(items[1].text()).toContain('正确答案：stress')
    expect(items[1].text()).toContain('原文使用 stress 而非 anxiety')

    const startCallsBeforeRetry = fetchMock.mock.calls.filter(
      ([input, init]) => init?.method === 'POST' && String(input).endsWith('/v1/practice/sessions'),
    ).length
    await wrapper.get('[data-testid="drill-result-retry"]').trigger('click')
    await flushPromises()

    const startCallsAfterRetry = fetchMock.mock.calls.filter(
      ([input, init]) => init?.method === 'POST' && String(input).endsWith('/v1/practice/sessions'),
    ).length
    expect(startCallsAfterRetry).toBe(startCallsBeforeRetry + 1)
    expect(wrapper.find('[data-testid="practice-answering"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="practice-result"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="practice-error"]').exists()).toBe(false)
  })

  it('开练与交卷失败时显示对应练习错误码中文提示，且不跳出当前状态', async () => {
    let failStart = true
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return failStart
          ? mockResponse({
              status: 404,
              body: errorEnvelope(ERROR_CODES.PRACTICE_QUESTION_SET_NOT_FOUND),
            })
          : mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({
          status: 409,
          body: errorEnvelope(ERROR_CODES.PRACTICE_SESSION_ALREADY_SUBMITTED),
        })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()

    await enterAnswering(wrapper)
    expect(wrapper.get('[data-testid="practice-error"]').text()).toBe('该练习组不存在或已下架')
    expect(wrapper.find('[data-testid="practice-set-list"]').exists()).toBe(true)

    failStart = false
    await enterAnswering(wrapper)
    expect(wrapper.find('[data-testid="practice-error"]').exists()).toBe(false)
    const startCalls = fetchMock.mock.calls.filter(
      ([, init]) => init?.method === 'POST' && !String(init.body).includes('elapsedSeconds'),
    )
    expect(startCalls).toHaveLength(2)

    await answerAll(wrapper)
    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="practice-error"]').text()).toBe(
      '这套题已经提交过，不能重复提交',
    )
    expect(wrapper.find('[data-testid="practice-answering"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Sensitive English backend message')
  })

  it('判断题结果把英文答案映射成中文并保留英文提示，你的答案与正确答案口径一致', async () => {
    const judgementSession = makeSessionData({
      questions: [
        {
          id: 'q-j',
          seq: 1,
          type: 'TRUE_FALSE_NOT_GIVEN',
          prompt: '文中提到该城市位于海边',
          options: ['TRUE', 'FALSE', 'NOT GIVEN'],
        },
      ],
    })
    const judgementResult = makeResultData({
      items: [
        {
          questionId: 'q-j',
          seq: 1,
          prompt: '文中提到该城市位于海边',
          givenAnswer: 'A',
          correctAnswer: 'NOT GIVEN',
          correct: false,
          gradable: true,
          explanation: '原文并未提及',
        },
      ],
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(judgementSession) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(judgementResult) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    const judgementOptions = wrapper
      .get('[data-testid="practice-question"]')
      .findAll('.practice__option')
    expect(judgementOptions).toHaveLength(3)
    expect(judgementOptions[0].text()).toContain('TRUE')
    expect(judgementOptions[0].text()).toContain('正确')
    expect(judgementOptions[0].text()).not.toContain('正确（TRUE）')
    expect(judgementOptions[1].text()).toContain('FALSE')
    expect(judgementOptions[1].text()).toContain('错误')
    expect(judgementOptions[2].text()).toContain('NOT GIVEN')
    expect(judgementOptions[2].text()).toContain('未提及')
    await wrapper.get('[data-testid="practice-question"] .practice__option').trigger('click')
    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()

    const item = wrapper.get('[data-testid="drill-result-item"]')
    expect(item.text()).toContain('你的答案：正确（TRUE）')
    expect(item.text()).toContain('正确答案：未提及（NOT GIVEN）')
    expect(item.text()).not.toContain('你的答案：A')
    expect(item.text()).not.toContain('正确答案：C')
  })

  it('判断题没有 options 时也渲染三个判断键，并回传 TRUE/FALSE/NOT GIVEN 原值', async () => {
    const judgementSession = makeSessionData({
      questions: [
        {
          id: 'q-j2',
          seq: 1,
          type: 'TRUE_FALSE_NOT_GIVEN',
          prompt: '文中提到该城市位于海边',
          options: [],
        },
      ],
    })
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(judgementSession) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(makeResultData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    const options = wrapper.get('[data-testid="practice-question"]').findAll('.practice__option')
    expect(options).toHaveLength(3)
    expect(options[0].text()).toContain('TRUE')
    expect(options[2].text()).toContain('NOT GIVEN')
    expect(options[0].find('.practice__option-badge').exists()).toBe(false)

    await options[2].trigger('click')
    expect(options[2].attributes('aria-pressed')).toBe('true')
    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()

    const submitCall = fetchMock.mock.calls.find(([input, init]) => {
      const url = String(input)
      return init?.method === 'POST' && url.endsWith(`/sessions/${SESSION_ID}/submit`)
    })
    const body = JSON.parse(String(submitCall?.[1]?.body ?? '{}'))
    expect(body.answers[0].answer).toBe('NOT GIVEN')
  })

  it('多选题可多选，回传逗号拼接的选项标签', async () => {
    const multiSession = makeSessionData({
      questions: [
        {
          id: 'q-multi',
          seq: 1,
          type: 'MULTIPLE_ANSWER',
          prompt: 'Which TWO of the following are mentioned?',
          options: ['Alpha', 'Beta', 'Gamma', 'Delta'],
        },
      ],
    })
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(multiSession) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(makeResultData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    const options = wrapper.get('[data-testid="practice-question"]').findAll('.practice__option')
    expect(wrapper.get('[data-testid="practice-multi-hint"]').text()).toContain('已选 0 项')
    await options[2].trigger('click')
    await options[0].trigger('click')
    expect(options[0].attributes('aria-pressed')).toBe('true')
    expect(options[2].attributes('aria-pressed')).toBe('true')
    expect(wrapper.get('[data-testid="practice-multi-hint"]').text()).toContain('已选 2 项')

    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()

    const submitCall = fetchMock.mock.calls.find(([input, init]) => {
      const url = String(input)
      return init?.method === 'POST' && url.endsWith(`/sessions/${SESSION_ID}/submit`)
    })
    const body = JSON.parse(String(submitCall?.[1]?.body ?? '{}'))
    expect(body.answers[0].answer).toBe('A,C')
  })

  it('答题卡展示已答状态并支持跳题，上一题与下一题可用', async () => {
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    expect(wrapper.get('[data-testid="exam-prev"]').attributes('disabled')).toBeDefined()
    await wrapper.get('[data-testid="exam-next"]').trigger('click')
    expect(wrapper.get('[data-testid="exam-prev"]').attributes('disabled')).toBeUndefined()
    expect(wrapper.get('[data-testid="exam-next"]').attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="exam-sheet-toggle"]').trigger('click')
    expect(wrapper.findAll('[data-testid^="exam-sheet-cell-"]')).toHaveLength(2)
    const firstCell = wrapper.get('[data-testid="exam-sheet-cell-0"]')
    expect(firstCell.classes()).not.toContain('exam__sheet-cell--answered')
    await wrapper.get('[data-testid="exam-sheet-cell-0"]').trigger('click')
    expect(wrapper.find('[data-testid="exam-sheet"]').exists()).toBe(false)
    expect(wrapper.findAll('[data-testid="practice-question"]')[0].isVisible()).toBe(true)
    await wrapper.get('[data-testid="practice-question"] .practice__option').trigger('click')
    await wrapper.get('[data-testid="exam-sheet-toggle"]').trigger('click')
    expect(wrapper.get('[data-testid="exam-sheet-cell-0"]').classes()).toContain(
      'exam__sheet-cell--answered',
    )
    await wrapper.get('[data-testid="exam-sheet-toggle"]').trigger('click')
    expect(wrapper.find('[data-testid="exam-sheet"]').exists()).toBe(false)
  })

  it('听力题集在做题页渲染音频播放器，没有音频地址时不渲染', async () => {
    const listeningSet = makeQuestionSet({
      id: 'set-listening-1',
      title: '自制样题 · 听力 Section 1',
      skill: 'LISTENING',
      audioUrl: '/audio/listening-library-enquiry.wav',
    })
    const listeningSession = makeSessionData({
      session: { ...makeSessionData().session, questionSetId: listeningSet.id },
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(listeningSession) })
      }
      return listResponse([listeningSet])
    })
    const { wrapper } = await mountPractice()

    expect(wrapper.find('[data-testid="practice-skill"]').text()).toContain('听力')
    await enterAnswering(wrapper)

    const audio = wrapper.get('[data-testid="exam-audio"]')
    expect(audio.attributes('src')).toBe('/audio/listening-library-enquiry.wav')
    expect(audio.attributes('controls')).toBeDefined()
  })

  it('没有音频地址的普通题集不渲染音频播放器', async () => {
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    expect(wrapper.find('[data-testid="exam-audio"]').exists()).toBe(false)
  })

  it('写作题显示大文本框、实时字数与最少词数提示，未达下限只提示不拦截', async () => {
    const essaySession = makeSessionData({
      questions: [
        {
          id: 'q-essay',
          seq: 1,
          type: 'ESSAY',
          prompt: 'Some people think libraries are unnecessary. To what extent do you agree?',
          options: [],
          minWords: 50,
        },
      ],
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(essaySession) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    const answer = wrapper.get('[data-testid="essay-input"]')
    expect(answer.attributes('placeholder')).toContain('作文')
    expect(wrapper.get('[data-testid="essay-wordcount"]').text()).toContain('已写 0 词')
    expect(wrapper.get('[data-testid="essay-wordcount"]').text()).toContain('至少 50 词')

    await answer.setValue('Libraries still matter for many people')
    expect(wrapper.get('[data-testid="essay-wordcount"]').text()).toContain('已写 6 词')
    expect(wrapper.get('[data-testid="essay-below-min"]').text()).toContain('还没到 50 词')
    // 未达下限时交卷按钮仍然可用，只做提示。
    expect(wrapper.get('[data-testid="practice-submit"]').attributes('disabled')).toBeUndefined()
  })

  it('口语题显示 Part 标签、要点列表、不录音提示与 Part 2 准备计时', async () => {
    const speakingSession = makeSessionData({
      questions: [
        {
          id: 'q-speak',
          seq: 1,
          type: 'SPEAKING_PROMPT',
          prompt: 'Describe a short trip you enjoyed.',
          options: [],
          part: 'PART2',
          bulletPoints: ['where you went', 'who you went with'],
        },
      ],
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(speakingSession) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    expect(wrapper.get('[data-testid="speaking-part"]').text()).toContain('Part 2')
    expect(wrapper.findAll('[data-testid="speaking-bullets"] li')).toHaveLength(2)
    expect(wrapper.get('[data-testid="speaking-no-recording"]').text()).toContain('不录音')
    expect(wrapper.get('[data-testid="speaking-timers"]').text()).toContain('准备 1 分钟')

    await wrapper.get('[data-testid="speaking-timer-60"]').trigger('click')
    expect(wrapper.get('[data-testid="speaking-countdown"]').text()).toContain('准备 1 分钟')
    expect(wrapper.get('[data-testid="speaking-countdown"]').text()).toContain('01:00')
  })

  it('结果页对不可判分题显示待评分徽标，顶部统计标明可判分题数', async () => {
    const mixedResult = makeResultData({
      result: {
        sessionId: SESSION_ID,
        status: 'SUBMITTED',
        submittedAt: '2026-12-24T08:10:00Z',
        totalQuestions: 3,
        correctCount: 1,
        scorePercent: 50,
        elapsedSeconds: 600,
      },
      items: [
        {
          questionId: 'q1',
          seq: 1,
          prompt: '选择最符合文意的选项',
          givenAnswer: 'B',
          correctAnswer: 'B',
          correct: true,
          gradable: true,
          explanation: '第二段明确提到该观点',
        },
        {
          questionId: 'q2',
          seq: 2,
          prompt: '填写文章中的关键词',
          givenAnswer: 'anxiety',
          correctAnswer: 'stress',
          correct: false,
          gradable: true,
          explanation: '原文使用 stress 而非 anxiety',
        },
        {
          questionId: 'q3',
          seq: 3,
          prompt: 'Write about libraries.',
          givenAnswer: 'My essay about libraries',
          correctAnswer: null,
          correct: null,
          gradable: false,
          explanation: '写作题不自动评分',
        },
      ],
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(mixedResult) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)
    await answerAll(wrapper)
    await wrapper.get('[data-testid="practice-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="result-gradable"]').text()).toBe('可判分 2 / 共 3 题')
    expect(wrapper.get('[data-testid="drill-result-score"]').text()).toBe('得分 1/2 · 正确率 50%')
    const items = wrapper.findAll('[data-testid="drill-result-item"]')
    expect(items).toHaveLength(3)
    expect(items[2].classes()).toContain('exam-result__item--pending')
    expect(items[2].get('[data-testid="pending-badge"]').text()).toBe('待评分')
    expect(items[2].text()).toContain('你的答案：My essay about libraries')
  })

  it('未答完也能点交卷，弹出确认，确认后调用提交接口', async () => {
    const fetchMock = stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      if (init?.method === 'POST' && url.endsWith(`/v1/practice/sessions/${SESSION_ID}/submit`)) {
        return mockResponse({ body: successEnvelope(makeResultData()) })
      }
      return listResponse()
    })
    const { wrapper, confirmMock } = await mountPractice()
    await enterAnswering(wrapper)

    const submitButton = wrapper.get('[data-testid="practice-submit"]')
    expect(submitButton.attributes('disabled')).toBeUndefined()
    expect(wrapper.get('[data-testid="exam-unanswered"]').text()).toBe('还有 2 题未作答')

    await submitButton.trigger('click')
    expect(confirmMock).toHaveBeenCalledWith('还有 2 题未作答，确定交卷？')
    await flushPromises()

    const submitCall = fetchMock.mock.calls.find(([, init]) =>
      String(init?.body ?? '').includes('elapsedSeconds'),
    )
    expect(submitCall).toBeDefined()
    expect(wrapper.find('[data-testid="practice-result"]').exists()).toBe(true)
  })

  it('题干与选项里的 {{1}} 会渲染成 ______（1）', async () => {
    const completionSession = makeSessionData({
      questions: [
        {
          id: 'q-blank',
          seq: 1,
          type: 'COMPLETION',
          prompt: 'The capital of France is {{1}}.',
          options: [],
        },
        {
          id: 'q-blank-option',
          seq: 2,
          type: 'SINGLE_CHOICE',
          prompt: '请选择正确的一项',
          options: ['A {{2}}', 'B {{1}}'],
        },
      ],
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(completionSession) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    expect(wrapper.get('[data-testid="practice-prompt"]').text()).toBe(
      'The capital of France is ______（1）.',
    )
    await wrapper.get('[data-testid="exam-next"]').trigger('click')
    const secondQuestion = wrapper.findAll('[data-testid="practice-question"]')[1]
    const options = secondQuestion.findAll('.practice__option')
    expect(options[0].text()).toContain('A ______（2）')
    expect(options[1].text()).toContain('B ______（1）')
  })

  it('答题区题型显示中文标签，不出现 COMPLETION 大写原串', async () => {
    const completionSession = makeSessionData({
      questions: [
        {
          id: 'q-completion',
          seq: 1,
          type: 'COMPLETION',
          prompt: 'Complete the sentence with {{1}}.',
          options: [],
        },
      ],
    })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(completionSession) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    expect(wrapper.get('[data-testid="practice-question-type"]').text()).toBe('填空题')
    expect(wrapper.get('[data-testid="practice-answering"]').text()).not.toContain('COMPLETION')
  })

  it('阅读题组选中材料文字出现划词工具条，高亮后写入精练会话存储', async () => {
    const readingSet = makeQuestionSet({ passageText: '第一段原文\n第二段原文' })
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      return listResponse([readingSet])
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    const material = wrapper.get('[data-testid="drill-material-text"]')
    selectTextIn(material.element, '第一段原文')
    await wrapper.get('[data-testid="practice-answering"]').trigger('mouseup')
    await nextTick()
    expect(wrapper.find('[data-testid="drill-mark-toolbar"]').exists()).toBe(true)

    await wrapper.get('[data-testid="highlight-button"]').trigger('click')
    await nextTick()
    const marks = wrapper.findAll('mark.exam-highlight')
    expect(marks).toHaveLength(1)
    expect(marks[0].text()).toBe('第一段原文')

    const raw = window.localStorage.getItem(`ashore:drill:${SESSION_ID}:marks`)
    expect(raw).not.toBeNull()
    const stored = JSON.parse(raw ?? '{}') as {
      highlights?: { anchorText?: string; occurrence?: number }[]
    }
    expect(stored.highlights?.[0]).toMatchObject({ anchorText: '第一段原文', occurrence: 0 })
  })

  it('阅读题组 header 的笔记按钮打开笔记面板，无笔记时显示空状态文案', async () => {
    stubFetch(async (input, init) => {
      const url = String(input)
      if (init?.method === 'POST' && url.endsWith('/v1/practice/sessions')) {
        return mockResponse({ status: 201, body: successEnvelope(makeSessionData()) })
      }
      return listResponse()
    })
    const { wrapper } = await mountPractice()
    await enterAnswering(wrapper)

    const toggle = wrapper.get('[data-testid="drill-notes-toggle"]')
    expect(toggle.text()).toBe('笔记 (0)')
    await toggle.trigger('click')
    const panel = wrapper.get('[data-testid="drill-notes-panel"]')
    expect(panel.text()).toContain('还没有笔记')
    expect(panel.get('[data-testid="notes-empty"]').text()).toContain('还没有笔记')
  })
})
