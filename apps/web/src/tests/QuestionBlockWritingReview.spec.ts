import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PaperSessionQuestion } from '../api/types'
import QuestionBlock from '../components/exam/QuestionBlock.vue'
import { writingReviewDetailPath } from '../constants/routes'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const ESSAY =
  'Students should practise writing every day because regular practice improves vocabulary ' +
  'grammar and confidence in exams and it also helps them express ideas clearly in daily ' +
  'life so teachers often give extra writing homework after class to help learners develop ' +
  'good habits over time'

function makeQuestion(minWords: number): PaperSessionQuestion {
  return {
    id: 'q-essay-1',
    number: 1,
    seq: 1,
    type: 'ESSAY',
    content: {
      prompt: 'Some people think students should study alone. Discuss both views.',
      minWords,
    },
  }
}

async function mountEssay(minWords = 250) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: { template: '<div />' } }],
  })
  await router.push('/exam/1')
  await router.isReady()
  const wrapper = mount(QuestionBlock, {
    props: { question: makeQuestion(minWords), answer: '' },
    global: { plugins: [router] },
  })
  return { wrapper, router }
}

describe('机考写作题提交批改', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('作文不足 30 词时按钮禁用，写满后可提交并显示跳转提示', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({
        status: 202,
        body: successEnvelope({ reviewId: 'review-9', status: 'PENDING' }),
      }),
    )
    const { wrapper } = await mountEssay(250)
    const submitButton = () =>
      wrapper.get('[data-testid="exam-essay-submit-review"]').element as HTMLButtonElement

    const textarea = wrapper.get('[data-testid="exam-essay-input"]')
    expect(submitButton().disabled).toBe(true)
    expect(wrapper.get('[data-testid="exam-essay-review-hint"]').text()).toBe(
      '写满 30 词后可提交批改',
    )

    await textarea.setValue('Only a short draft with ten words right here')
    await wrapper.setProps({ answer: 'Only a short draft with ten words right here' })
    expect(submitButton().disabled).toBe(true)

    await textarea.setValue(ESSAY)
    await wrapper.setProps({ answer: ESSAY })
    expect(submitButton().disabled).toBe(false)
    expect(wrapper.find('[data-testid="exam-essay-review-hint"]').exists()).toBe(false)

    await wrapper.get('[data-testid="exam-essay-submit-review"]').trigger('click')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0]
    expect(String(url)).toContain('/api/v1/writing/reviews')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(String(init?.body))).toEqual({
      taskType: 'TASK2',
      promptText: 'Some people think students should study alone. Discuss both views.',
      essayText: ESSAY,
    })
    expect(wrapper.get('[data-testid="exam-essay-review-notice"]').text()).toContain(
      '已提交批改，可在写作批改里查看',
    )
    expect(wrapper.get('[data-testid="exam-essay-review-link"]').attributes('href')).toBe(
      writingReviewDetailPath('review-9'),
    )
  })

  it('写作任务一按 TASK1 提交，失败时显示中文错误', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ status: 500, body: errorEnvelope('INTERNAL_ERROR') }),
    )
    const { wrapper } = await mountEssay(150)

    const textarea = wrapper.get('[data-testid="exam-essay-input"]')
    await textarea.setValue(ESSAY)
    await wrapper.setProps({ answer: ESSAY })
    await wrapper.get('[data-testid="exam-essay-submit-review"]').trigger('click')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [, init] = fetchMock.mock.calls[0]
    const payload = JSON.parse(String(init?.body)) as { taskType: string }
    expect(payload.taskType).toBe('TASK1')
    expect(wrapper.get('[data-testid="exam-essay-review-error"]').text()).toBe(
      '服务暂时不可用，请稍后重试',
    )
    expect(wrapper.find('[data-testid="exam-essay-review-notice"]').exists()).toBe(false)
  })
})
