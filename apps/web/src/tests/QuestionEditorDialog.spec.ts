import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'

import type { AdminQuestionBody } from '../api/types'
import QuestionEditorDialog from '../components/admin/QuestionEditorDialog.vue'

enableAutoUnmount(afterEach)

function mountEditor() {
  return mount(QuestionEditorDialog, { props: { open: true } })
}

describe('题目编辑器 QuestionEditorDialog', () => {
  it('题型选为单选后出现选项表，且不出现任何 JSON 输入框', async () => {
    const wrapper = mountEditor()

    await wrapper.get('[data-testid="question-type-select"]').setValue('SINGLE_CHOICE')
    await flushPromises()

    expect(wrapper.find('[data-testid="question-options-table"]').exists()).toBe(true)
    expect(wrapper.findAll('[data-testid="question-option-row"]')).toHaveLength(2)
    expect(wrapper.findAll('[data-testid="question-correct-radio"]')).toHaveLength(2)

    const fieldNodes = wrapper.findAll('input, textarea')
    expect(fieldNodes.length).toBeGreaterThan(0)
    const hasJsonInput = fieldNodes.some((node) => {
      const hint = `${node.attributes('name') ?? ''} ${node.attributes('placeholder') ?? ''}`
      return hint.toUpperCase().includes('JSON')
    })
    expect(hasJsonInput).toBe(false)
    expect(wrapper.text()).not.toContain('JSON')
  })

  it('填空选择 3 个空后出现 3 个答案输入框，并展示大小写不敏感提示', async () => {
    const wrapper = mountEditor()

    await wrapper.get('[data-testid="question-type-select"]').setValue('COMPLETION')
    await flushPromises()
    expect(wrapper.findAll('[data-testid^="question-blank-answer-input-"]')).toHaveLength(1)
    expect(wrapper.text()).toContain('答案按空格顺序填，大小写不敏感')

    await wrapper.get('[data-testid="question-blank-count-input"]').setValue('3')
    await flushPromises()

    expect(wrapper.findAll('[data-testid^="question-blank-answer-input-"]')).toHaveLength(3)
  })

  it('单选未标记正确项时显示中文错误且不提交', async () => {
    const wrapper = mountEditor()

    await wrapper.get('[data-testid="question-type-select"]').setValue('SINGLE_CHOICE')
    await flushPromises()
    await wrapper.get('[data-testid="question-prompt-input"]').setValue('What is the course name?')
    const optionInputs = wrapper.findAll('[data-testid="question-option-input"]')
    await optionInputs[0].setValue('Accounting')
    await optionInputs[1].setValue('Biology')

    await wrapper.get('[data-testid="question-editor-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="question-error-correct"]').text()).toContain('请选择正确答案')
    expect(wrapper.emitted('submit')).toBeUndefined()
  })

  it('多选勾选两个正确项后提交对象结构的答案', async () => {
    const wrapper = mountEditor()

    await wrapper.get('[data-testid="question-type-select"]').setValue('MULTIPLE_ANSWER')
    await flushPromises()
    await wrapper
      .get('[data-testid="question-prompt-input"]')
      .setValue('Choose two correct answers')
    const optionInputs = wrapper.findAll('[data-testid="question-option-input"]')
    expect(optionInputs).toHaveLength(3)
    await optionInputs[0].setValue('Option A')
    await optionInputs[1].setValue('Option B')
    await optionInputs[2].setValue('Option C')

    const checkboxes = wrapper.findAll('[data-testid="question-multiple-checkbox"]')
    await checkboxes[0].setValue(true)
    await checkboxes[2].setValue(true)
    await wrapper.get('[data-testid="question-editor-submit"]').trigger('click')
    await flushPromises()

    const emitted = wrapper.emitted('submit')
    expect(emitted).toBeTruthy()
    const body = emitted?.[0]?.[0] as AdminQuestionBody | undefined
    expect(body?.number).toBe(1)
    expect(body?.type).toBe('MULTIPLE_ANSWER')
    expect(body?.content.prompt).toBe('Choose two correct answers')
    expect(body?.content.options).toEqual(['Option A', 'Option B', 'Option C'])
    expect(body?.content.bulletPoints).toEqual([])
    expect(body?.content.pool).toEqual([])
    expect(body?.answer).toEqual({ values: ['A', 'C'] })
  })
})
