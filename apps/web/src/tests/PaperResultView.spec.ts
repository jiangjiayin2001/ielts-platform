import { nextTick } from 'vue'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type {
  PaperResultData,
  PaperResultQuestion,
  PaperSessionData,
  PaperSessionQuestion,
  PaperSkill,
} from '../api/types'
import PaperResultView from '../views/PaperResultView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const PAPER_ID = 'paper-1'
const SESSION_ID = 'session-1'

function makeResultQuestions(): PaperResultQuestion[] {
  return [
    {
      number: 1,
      type: 'SINGLE_CHOICE',
      correct: true,
      gradable: true,
      yourAnswer: 'A',
      correctAnswer: 'A',
      explanation: '第一题解析',
    },
    {
      number: 2,
      type: 'SINGLE_CHOICE',
      correct: false,
      gradable: true,
      yourAnswer: 'B',
      correctAnswer: 'A',
      explanation: null,
    },
    {
      number: 3,
      type: 'SINGLE_CHOICE',
      correct: false,
      gradable: true,
      yourAnswer: null,
      correctAnswer: 'A',
      explanation: null,
    },
    {
      number: 4,
      type: 'ESSAY',
      correct: null,
      gradable: false,
      yourAnswer: 'my essay',
      correctAnswer: null,
      explanation: null,
    },
  ]
}

function makeResult(skill: PaperSkill = 'READING'): PaperResultData {
  return {
    sessionId: SESSION_ID,
    skill,
    submittedAt: new Date().toISOString(),
    elapsedSeconds: 600,
    totalQuestions: 4,
    gradableCount: 3,
    correctCount: 1,
    scorePercent: 33,
    estimatedBand: 5.5,
    parts: [{ partLabel: 'Part 1', questions: makeResultQuestions() }],
  }
}

function makeChoice(
  number: number,
  prompt: string,
  options: string[],
  groupInstructions: string,
): PaperSessionQuestion {
  return {
    id: `q${number}`,
    number,
    seq: number,
    type: 'SINGLE_CHOICE',
    content: {
      prompt,
      options,
      groupKey: number === 3 ? 'G2' : 'G1',
      groupInstructions,
    },
  }
}

function makeSession(skill: PaperSkill = 'READING'): PaperSessionData {
  return {
    sessionId: SESSION_ID,
    paperId: PAPER_ID,
    paperTitle: '剑桥雅思 19 Test 1',
    skill,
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
        audioUrl: skill === 'LISTENING' ? '/audio/listening.mp3' : null,
        questions: [
          makeChoice(1, '第一题题干', ['Alpha', 'Beta', 'Gamma'], '题组说明一'),
          makeChoice(2, '第二题题干', ['Alpha', 'Beta', 'Gamma'], '题组说明一'),
          makeChoice(3, '第三题题干', ['Alpha', 'Beta'], '题组说明二'),
          {
            id: 'q4',
            number: 4,
            seq: 4,
            type: 'ESSAY',
            content: { prompt: '写作题干', minWords: 250 },
          },
        ],
      },
    ],
    answers: [],
  }
}

function setupFetch(result: PaperResultData = makeResult(), session = makeSession()) {
  return stubFetch(async (input, init) => {
    const url = String(input)
    if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}/result`) && init?.method === 'GET') {
      return mockResponse({ body: successEnvelope(result) })
    }
    if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}`) && init?.method === 'GET') {
      return mockResponse({ body: successEnvelope(session) })
    }
    return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
  })
}

async function mountResult(
  path = `/app/papers/${PAPER_ID}/READING/result?sessionId=${SESSION_ID}`,
) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/app/papers/:paperId/:skill', component: { template: '<div>exam</div>' } },
      { path: '/app/papers/:paperId/:skill/result', component: PaperResultView },
      { path: '/app/practice', component: { template: '<div>center</div>' } },
    ],
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(PaperResultView, { global: { plugins: [router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('整卷结果详解页 PaperResultView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('顶部显示得分/正确率/预估 Band，题号网格按状态分类计数正确', async () => {
    setupFetch()
    const { wrapper } = await mountResult()

    const title = wrapper.get('[data-testid="result-title"]')
    expect(title.text()).toContain('整卷结果')
    expect(title.text()).toContain('阅读')
    expect(wrapper.get('[data-testid="result-score"]').text()).toBe('1 / 3')
    expect(wrapper.get('[data-testid="result-accuracy"]').text()).toBe('33%')
    expect(wrapper.get('[data-testid="result-skill"]').text()).toBe('阅读')
    expect(wrapper.get('[data-testid="result-band"]').text()).toBe('5.5')
    expect(wrapper.get('[data-testid="result-band-disclaimer"]').text()).toContain('非官方')

    const gridItems = wrapper.findAll('[data-testid="result-grid-item"]')
    expect(gridItems).toHaveLength(4)
    expect(gridItems.map((item) => item.attributes('data-status'))).toEqual([
      'correct',
      'wrong',
      'unanswered',
      'pending',
    ])
    expect(wrapper.get('[data-testid="result-count-correct"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="result-count-wrong"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="result-count-unanswered"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="result-count-pending"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="result-retry-practice"]').text()).toBe('再练一遍')
    expect(wrapper.get('[data-testid="result-back-to-center"]').text()).toBe('返回真题模拟')
  })

  it('点击题号切换题目，上一题/下一题边界可用，显示答案开关控制答案明细', async () => {
    setupFetch()
    const { wrapper } = await mountResult()

    const card = () => wrapper.get('[data-testid="result-card"]')
    const optionStates = () =>
      wrapper.findAll('[data-testid="result-option"]').map((item) => item.attributes('data-state'))

    expect(card().attributes('data-question-number')).toBe('1')
    expect(wrapper.get('[data-testid="result-prompt"]').text()).toContain('第一题题干')
    expect(wrapper.get('[data-testid="result-explanation"]').text()).toContain('第一题解析')
    expect(optionStates()).toEqual(['correct', 'neutral', 'neutral'])
    expect(wrapper.get('[data-testid="result-prev"]').attributes('disabled')).toBeDefined()

    const secondItem = wrapper.get('[data-testid="result-grid-item"][data-number="2"]')
    await secondItem.trigger('click')
    await nextTick()
    expect(card().attributes('data-question-number')).toBe('2')
    expect(optionStates()).toEqual(['correct', 'wrong', 'neutral'])
    expect(wrapper.get('[data-testid="result-your-answer"]').text()).toBe('B. Beta')
    expect(wrapper.get('[data-testid="result-correct-answer"]').text()).toBe('A. Alpha')
    expect(wrapper.get('[data-testid="result-group-instructions"]').text()).toBe('题组说明一')
    expect(wrapper.find('[data-testid="result-explanation"]').exists()).toBe(false)

    await wrapper.get('[data-testid="result-next"]').trigger('click')
    await nextTick()
    expect(card().attributes('data-question-number')).toBe('3')
    await wrapper.get('[data-testid="result-next"]').trigger('click')
    await nextTick()
    expect(card().attributes('data-question-number')).toBe('4')
    expect(wrapper.get('[data-testid="result-next"]').attributes('disabled')).toBeDefined()
    expect(wrapper.find('[data-testid="result-pending"]').exists()).toBe(true)
    await wrapper.get('[data-testid="result-prev"]').trigger('click')
    await nextTick()
    expect(card().attributes('data-question-number')).toBe('3')

    const toggle = wrapper.get('[data-testid="result-toggle-answers"]')
    expect(toggle.attributes('aria-checked')).toBe('true')
    await toggle.trigger('click')
    await nextTick()
    expect(toggle.attributes('aria-checked')).toBe('false')
    expect(wrapper.find('[data-testid="result-answer-details"]').exists()).toBe(false)
    expect(optionStates()).toEqual(['neutral', 'neutral'])
    await toggle.trigger('click')
    await nextTick()
    expect(toggle.attributes('aria-checked')).toBe('true')
    expect(wrapper.find('[data-testid="result-answer-details"]').exists()).toBe(true)
  })

  it('听力结果页展示分科与重听本段按钮，点击后加载该 Part 音频播放器', async () => {
    setupFetch(makeResult('LISTENING'), makeSession('LISTENING'))
    const { wrapper } = await mountResult(
      `/app/papers/${PAPER_ID}/LISTENING/result?sessionId=${SESSION_ID}`,
    )

    expect(wrapper.get('[data-testid="result-skill"]').text()).toBe('听力')
    const replayButton = wrapper.get('[data-testid="result-replay-audio"]')
    expect(replayButton.text()).toBe('重听本段')
    expect(replayButton.attributes('disabled')).toBeUndefined()

    await replayButton.trigger('click')
    await nextTick()
    await flushPromises()
    const player = wrapper.get('[data-testid="result-replay-audio-player"]')
    expect(player.attributes('src')).toBe('/audio/listening.mp3')
  })

  it('地址没有记录编号时自动取这套卷最近一次作答记录，不再报错', async () => {
    stubFetch(async (input, init) => {
      const url = String(input)
      if (url.endsWith('/api/v1/papers') && (init?.method ?? 'GET') === 'GET') {
        return mockResponse({
          body: successEnvelope({
            items: [
              {
                id: PAPER_ID,
                title: '剑桥雅思 19 Test 1',
                sourceLabel: '自编模拟卷 1',
                licenseStatus: 'LICENSED',
                skills: [
                  {
                    skill: 'READING',
                    questionCount: 4,
                    partCount: 1,
                    durationSeconds: 3600,
                    attempts: 1,
                    lastResult: {
                      correct: 1,
                      total: 3,
                      percent: 33,
                      band: 5,
                      submittedAt: '2026-12-25T02:00:00Z',
                      sessionId: SESSION_ID,
                    },
                    inProgressSessionId: null,
                  },
                ],
              },
            ],
          }),
        })
      }
      if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}/result`)) {
        return mockResponse({ body: successEnvelope(makeResult()) })
      }
      if (url.endsWith(`/api/v1/paper-sessions/${SESSION_ID}`)) {
        return mockResponse({ body: successEnvelope(makeSession()) })
      }
      return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
    })

    const { wrapper, router } = await mountResult(`/app/papers/${PAPER_ID}/READING/result`)

    expect(wrapper.find('[data-testid="result-no-attempt"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="result-score"]').text()).toBe('1 / 3')
    expect(router.currentRoute.value.query.sessionId).toBe(SESSION_ID)
  })

  it('这套卷还没有作答记录时展示友好空态并给出开始练习入口', async () => {
    stubFetch(async (input) => {
      const url = String(input)
      if (url.endsWith('/api/v1/papers')) {
        return mockResponse({
          body: successEnvelope({
            items: [
              {
                id: PAPER_ID,
                title: '剑桥雅思 19 Test 1',
                sourceLabel: '自编模拟卷 1',
                licenseStatus: 'LICENSED',
                skills: [
                  {
                    skill: 'READING',
                    questionCount: 4,
                    partCount: 1,
                    durationSeconds: 3600,
                    attempts: 0,
                    lastResult: null,
                    inProgressSessionId: null,
                  },
                ],
              },
            ],
          }),
        })
      }
      return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
    })

    const { wrapper } = await mountResult(`/app/papers/${PAPER_ID}/READING/result`)

    const state = wrapper.get('[data-testid="result-no-attempt"]')
    expect(state.text()).toContain('这套试卷还没有作答记录')
    expect(state.find('[data-testid="result-start-practice"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="result-error"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('缺少练习记录编号')
  })
})
