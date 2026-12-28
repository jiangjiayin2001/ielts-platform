import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import ExamShell from '../components/exam/ExamShell.vue'

function mountShell(overrides: Record<string, unknown> = {}) {
  return mount(ExamShell, {
    props: {
      title: '剑桥雅思 19 Test 1',
      remainingSeconds: 3600,
      paused: false,
      showPause: true,
      showSubmit: true,
      showQuit: true,
      ...overrides,
    },
  })
}

describe('机考外壳 ExamShell', () => {
  it('帮助按钮打开说明弹窗，关闭按钮可收起', async () => {
    const wrapper = mountShell()
    expect(wrapper.find('[data-testid="exam-help-dialog"]').exists()).toBe(false)

    await wrapper.get('[data-testid="help-button"]').trigger('click')
    expect(wrapper.find('[data-testid="exam-help-dialog"]').exists()).toBe(true)

    await wrapper.get('[data-testid="exam-help-close"]').trigger('click')
    expect(wrapper.find('[data-testid="exam-help-dialog"]').exists()).toBe(false)
  })

  it('A+ 放大字号会调整考试内容缩放变量', async () => {
    const wrapper = mountShell()
    await wrapper.get('[data-testid="font-increase"]').trigger('click')
    expect(wrapper.attributes('style')).toContain('--exam-text-scale: 1.15')
  })

  it('剩余不足 1 分钟时显示红色倒计时与醒目提示', () => {
    const wrapper = mountShell({ remainingSeconds: 45 })
    expect(wrapper.get('[data-testid="exam-countdown"]').classes()).toContain(
      'exam-shell__timer--critical',
    )
    expect(wrapper.get('[data-testid="exam-countdown-hint"]').text()).toContain('不足 1 分钟')
  })

  it('剩余不足 5 分钟时倒计时进入提醒态但无文字提示', () => {
    const wrapper = mountShell({ remainingSeconds: 180 })
    expect(wrapper.get('[data-testid="exam-countdown"]').classes()).toContain(
      'exam-shell__timer--low',
    )
    expect(wrapper.find('[data-testid="exam-countdown-hint"]').exists()).toBe(false)
  })
})
