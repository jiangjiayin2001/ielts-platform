import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { LearningGoals, UpdateGoalsRequest } from '../api/types'
import GoalsView from '../views/GoalsView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

enableAutoUnmount(afterEach)

function formatLocalDate(offsetDays: number): string {
  const date = new Date()
  date.setDate(date.getDate() + offsetDays)
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function makeGoals(overrides: Partial<LearningGoals> = {}): LearningGoals {
  return {
    targetOverall: null,
    targetListening: null,
    targetReading: null,
    targetWriting: null,
    targetSpeaking: null,
    examDate: null,
    dailyMinutes: null,
    daysUntilExam: null,
    updatedAt: null,
    ...overrides,
  }
}

function setupGoalsFetch(options: {
  goals?: LearningGoals
  putResponse?: (body: UpdateGoalsRequest) => Response
}) {
  const putBodies: UpdateGoalsRequest[] = []
  const fetchMock = stubFetch(async (input, init) => {
    const url = String(input)
    const method = (init?.method ?? 'GET').toUpperCase()
    if (url.includes('/api/v1/goals') && method === 'GET') {
      return mockResponse({ body: successEnvelope(options.goals ?? makeGoals()) })
    }
    if (url.includes('/api/v1/goals') && method === 'PUT') {
      const body = JSON.parse(String(init?.body ?? '{}')) as UpdateGoalsRequest
      putBodies.push(body)
      if (options.putResponse) return options.putResponse(body)
      return mockResponse({
        body: successEnvelope(makeGoals({ ...body, updatedAt: '2026-12-24T08:00:00Z' })),
      })
    }
    return mockResponse({ status: 404, body: {} })
  })
  return { fetchMock, putBodies }
}

async function mountGoals() {
  const wrapper = mount(GoalsView)
  await flushPromises()
  await flushPromises()
  return wrapper
}

describe('学习目标页 GoalsView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('读取已有目标并回填表单，顶部显示考试倒计时', async () => {
    const examDate = formatLocalDate(10)
    setupGoalsFetch({
      goals: makeGoals({
        targetOverall: 6.5,
        targetListening: 7,
        targetReading: 6.5,
        targetWriting: 6,
        targetSpeaking: 5.5,
        examDate,
        dailyMinutes: 45,
        daysUntilExam: 10,
        updatedAt: '2026-12-24T08:00:00Z',
      }),
    })
    const wrapper = await mountGoals()

    expect(wrapper.get('[data-testid="goals-countdown-text"]').text()).toBe('距离考试还有 10 天')
    expect(
      (wrapper.get('[data-testid="goal-targetOverall"]').element as HTMLSelectElement).value,
    ).toBe('6.5')
    expect(
      (wrapper.get('[data-testid="goal-targetListening"]').element as HTMLSelectElement).value,
    ).toBe('7.0')
    expect((wrapper.get('[data-testid="goal-exam-date"]').element as HTMLInputElement).value).toBe(
      examDate,
    )
    expect(
      (wrapper.get('[data-testid="goal-daily-preset"]').element as HTMLSelectElement).value,
    ).toBe('45')

    const scoreOptions = wrapper
      .get('[data-testid="goal-targetOverall"]')
      .findAll('option')
      .map((option) => option.text())
    expect(scoreOptions).toHaveLength(20)
    expect(scoreOptions[0]).toBe('未设置')
    expect(scoreOptions[1]).toBe('0.0')
    expect(scoreOptions[19]).toBe('9.0')
  })

  it('没有考试日期时顶部显示还没填考试日期，表单保持空值', async () => {
    setupGoalsFetch({ goals: makeGoals() })
    const wrapper = await mountGoals()

    expect(wrapper.get('[data-testid="goals-countdown-text"]').text()).toBe('还没填考试日期')
    expect(
      (wrapper.get('[data-testid="goal-targetOverall"]').element as HTMLSelectElement).value,
    ).toBe('')
    expect(
      (wrapper.get('[data-testid="goal-daily-preset"]').element as HTMLSelectElement).value,
    ).toBe('')
  })

  it('自定义每日时长未填或超出范围时给出中文原因且不提交', async () => {
    const { putBodies } = setupGoalsFetch({ goals: makeGoals() })
    const wrapper = await mountGoals()

    await wrapper.get('[data-testid="goal-daily-preset"]').setValue('custom')
    await wrapper.get('[data-testid="goals-form"]').trigger('submit')
    expect(wrapper.get('[data-testid="goals-form-error"]').text()).toBe('有些内容需要再检查一下')
    expect(wrapper.text()).toContain('请填写每日可学时长（15–720 分钟）')

    await wrapper.get('[data-testid="goal-daily-custom"]').setValue('10')
    await wrapper.get('[data-testid="goals-form"]').trigger('submit')
    expect(wrapper.text()).toContain('每日可学时长需为 15 到 720 分钟之间的整数')
    expect(putBodies).toHaveLength(0)
  })

  it('保存成功后显示已保存，并按整份覆盖提交所选目标', async () => {
    const { putBodies } = setupGoalsFetch({ goals: makeGoals() })
    const wrapper = await mountGoals()

    await wrapper.get('[data-testid="goal-targetOverall"]').setValue('6.5')
    await wrapper.get('[data-testid="goal-targetReading"]').setValue('7.0')
    await wrapper.get('[data-testid="goal-daily-preset"]').setValue('60')
    await wrapper.get('[data-testid="goals-form"]').trigger('submit')
    await flushPromises()

    expect(putBodies).toHaveLength(1)
    expect(putBodies[0]).toEqual({
      targetOverall: 6.5,
      targetListening: null,
      targetReading: 7,
      targetWriting: null,
      targetSpeaking: null,
      examDate: null,
      dailyMinutes: 60,
    })
    expect(wrapper.get('[data-testid="goals-saved"]').text()).toBe('已保存')
  })

  it('清空全部字段后保存会提交全空值并提示已保存', async () => {
    const { putBodies } = setupGoalsFetch({
      goals: makeGoals({
        targetOverall: 7,
        targetListening: 7,
        targetReading: 7,
        targetWriting: 6.5,
        targetSpeaking: 6.5,
        examDate: formatLocalDate(30),
        dailyMinutes: 90,
        daysUntilExam: 30,
      }),
    })
    const wrapper = await mountGoals()

    await wrapper.get('[data-testid="goals-clear"]').trigger('click')
    expect(
      (wrapper.get('[data-testid="goal-targetOverall"]').element as HTMLSelectElement).value,
    ).toBe('')
    await wrapper.get('[data-testid="goals-form"]').trigger('submit')
    await flushPromises()

    expect(putBodies).toHaveLength(1)
    expect(putBodies[0]).toEqual({
      targetOverall: null,
      targetListening: null,
      targetReading: null,
      targetWriting: null,
      targetSpeaking: null,
      examDate: null,
      dailyMinutes: null,
    })
    expect(wrapper.get('[data-testid="goals-saved"]').text()).toBe('已保存')
  })

  it('考试日期选到今天之前会被拦下，不会提交给服务端', async () => {
    const { putBodies } = setupGoalsFetch({ goals: makeGoals() })
    const wrapper = await mountGoals()

    await wrapper.get('[data-testid="goal-exam-date"]').setValue(formatLocalDate(-1))
    await wrapper.get('[data-testid="goals-form"]').trigger('submit')
    await flushPromises()

    expect(putBodies).toHaveLength(0)
    expect(wrapper.text()).toContain('考试日期不能早于今天，请选择今天或之后的日期')
  })

  it('考试日期输入框的最早可选日期是今天', async () => {
    setupGoalsFetch({ goals: makeGoals() })
    const wrapper = await mountGoals()

    const input = wrapper.get('[data-testid="goal-exam-date"]').element as HTMLInputElement
    expect(input.min).toBe(formatLocalDate(0))
  })

  it('服务端字段校验失败时展示中文原因且不暴露英文提示', async () => {
    setupGoalsFetch({
      goals: makeGoals(),
      putResponse: () =>
        mockResponse({
          status: 400,
          body: errorEnvelope('VALIDATION_ERROR', [
            { field: 'dailyMinutes', reason: 'Must be between 15 and 720.' },
            { field: 'examDate', reason: 'Must be a date in YYYY-MM-DD format.' },
          ]),
        }),
    })
    const wrapper = await mountGoals()

    await wrapper.get('[data-testid="goal-daily-preset"]').setValue('30')
    await wrapper.get('[data-testid="goals-form"]').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="goals-form-error"]').text()).toBe('有些内容需要再检查一下')
    expect(wrapper.text()).toContain('请选择有效的考试日期')
    expect(wrapper.text()).toContain('每日可学时长需为 15 到 720 分钟之间的整数')
    expect(wrapper.text()).not.toContain('Must be between')
  })
})
