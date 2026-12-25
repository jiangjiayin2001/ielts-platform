import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'

import type { VocabularyReportData } from '../api/types'
import VocabularyReportView from '../views/VocabularyReportView.vue'
import { mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeDaily(days: number[], answers: number[]) {
  return days.map((day, index) => ({
    date: `2026-12-${String(day).padStart(2, '0')}`,
    newWords: index === 0 ? 4 : 0,
    answers: answers[index] ?? 0,
    correctAnswers: Math.round((answers[index] ?? 0) * 0.75),
  }))
}

function makeReport(overrides: Partial<VocabularyReportData> = {}): VocabularyReportData {
  return {
    period: 'week',
    offset: 0,
    startDate: '2026-12-21',
    endDate: '2026-12-27',
    totals: {
      newWords: 14,
      answers: 20,
      correctAnswers: 15,
      accuracyPercent: 75,
      studyDays: 3,
      learnedNow: 40,
      masteredNow: 9,
      streakDays: 3,
    },
    previous: { newWords: 10, answers: 16, correctAnswers: 12, accuracyPercent: 75 },
    daily: makeDaily([21, 22, 23, 24, 25, 26, 27], [8, 0, 6, 6, 0, 0, 0]),
    weakTags: [{ tag: '科技', attempts: 8, wrongAnswers: 3, accuracyPercent: 63 }],
    topWords: [{ wordId: 'word-1', word: 'benefit', meaningZh: '益处；好处', wrongCount: 2 }],
    ...overrides,
  }
}

const mountView = () =>
  mount(VocabularyReportView, {
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  })

enableAutoUnmount(afterEach)

describe('学习报告 VocabularyReportView', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('展示周报统计、每日柱状条、薄弱话题与最易错单词', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ body: successEnvelope(makeReport()) }))
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="report-range"]').text()).toContain('2026-12-21 至 2026-12-27')
    expect(wrapper.get('[data-testid="report-new-words"]').text()).toBe('14')
    expect(wrapper.get('[data-testid="report-new-words-delta"]').text()).toBe('较上期 +4')
    expect(wrapper.get('[data-testid="report-answers"]').text()).toBe('20')
    expect(wrapper.get('[data-testid="report-accuracy"]').text()).toContain('75%')
    expect(wrapper.get('[data-testid="report-study-days"]').text()).toBe('3')
    expect(wrapper.get('[data-testid="report-learned-now"]').text()).toBe('40')
    expect(wrapper.findAll('[data-testid^="report-daily-bar-"]')).toHaveLength(7)
    expect(wrapper.get('[data-testid="report-weak-tags"]').text()).toContain('科技')
    expect(wrapper.get('[data-testid="report-top-words"]').text()).toContain('benefit')
    expect(wrapper.get('[data-testid="report-top-words"]').text()).toContain('答错 2 次')
    expect(wrapper.findAll('[data-testid="report-empty"]')).toHaveLength(0)

    const url = String(fetchMock.mock.calls[0]?.[0])
    expect(url).toContain('/api/v1/vocabulary/report?period=week&offset=0')
  })

  it('切换月报、翻到上一期会按新周期与偏移量重新请求，当前周不能再往后翻', async () => {
    const fetchMock = stubFetch(async (input) => {
      const url = String(input)
      if (url.includes('period=month')) {
        return mockResponse({
          body: successEnvelope(
            makeReport({
              period: 'month',
              offset: 1,
              startDate: '2026-11-01',
              endDate: '2026-11-30',
            }),
          ),
        })
      }
      if (url.includes('offset=1')) {
        return mockResponse({ body: successEnvelope(makeReport({ offset: 1 })) })
      }
      return mockResponse({ body: successEnvelope(makeReport()) })
    })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="report-next"]').attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="report-previous"]').trigger('click')
    await flushPromises()
    expect(String(fetchMock.mock.calls.at(-1)?.[0])).toContain('period=week&offset=1')
    expect(wrapper.get('[data-testid="report-next"]').attributes('disabled')).toBeUndefined()
    expect(wrapper.get('[data-testid="report-range"]').text()).toContain('1 周前')

    await wrapper.get('[data-testid="report-period-month"]').trigger('click')
    await flushPromises()
    expect(String(fetchMock.mock.calls.at(-1)?.[0])).toContain('period=month&offset=0')
    expect(wrapper.get('[data-testid="report-period-month"]').classes()).toContain(
      'report-period__tab--active',
    )
  })

  it('这一期没有学习记录时给出空提示和去背单词入口', async () => {
    stubFetch(async () =>
      mockResponse({
        body: successEnvelope(
          makeReport({
            totals: {
              newWords: 0,
              answers: 0,
              correctAnswers: 0,
              accuracyPercent: null,
              studyDays: 0,
              learnedNow: 0,
              masteredNow: 0,
              streakDays: 0,
            },
            previous: { newWords: 0, answers: 0, correctAnswers: 0, accuracyPercent: null },
            daily: makeDaily([21, 22, 23, 24, 25, 26, 27], [0, 0, 0, 0, 0, 0, 0]),
            weakTags: [],
            topWords: [],
          }),
        ),
      }),
    )
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[data-testid="report-accuracy"]').text()).toContain('暂无作答数据')
    expect(wrapper.findAll('[data-testid="report-empty"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="report-go-study"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="report-weak-empty"]').text()).toContain('没有明显薄弱的话题')
    expect(wrapper.get('[data-testid="report-words-empty"]').text()).toContain('没有答错的单词')
  })
})
