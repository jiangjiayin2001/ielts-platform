import type { PracticeQuestion } from '../api/practice'

/** 练习页文案与显示映射的唯一来源，禁止在组件里散落中文字面量与魔法值。 */
export const PRACTICE_SKILL_LABELS: Record<string, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const PRACTICE_QUESTION_TYPE_LABELS: Record<string, string> = {
  SINGLE_CHOICE: '单选题',
  TRUE_FALSE_NOT_GIVEN: '判断题',
  SHORT_ANSWER: '简答题',
}

/** 做题页判断题按钮的中文小字；主文案保留机考英文原文。 */
export const PRACTICE_JUDGEMENT_LABELS: Record<string, string> = {
  TRUE: '正确',
  FALSE: '错误',
  'NOT GIVEN': '未提及',
}

/** 结果页判断题答案用中文展示，并保留英文原文作为备考提示。 */
export const PRACTICE_TRUE_FALSE_LABELS: Record<string, string> = {
  TRUE: '正确（TRUE）',
  FALSE: '错误（FALSE）',
  'NOT GIVEN': '未提及（NOT GIVEN）',
}

export const PRACTICE_OPTION_LABELS = ['A', 'B', 'C', 'D', 'E', 'F'] as const

export const PRACTICE_VIEW_STATE = {
  LIST: 'list',
  ANSWERING: 'answering',
  RESULT: 'result',
} as const

export type PracticeViewState = (typeof PRACTICE_VIEW_STATE)[keyof typeof PRACTICE_VIEW_STATE]

export function skillLabel(skill: string): string {
  return PRACTICE_SKILL_LABELS[skill] ?? skill
}

export function questionTypeLabel(type: string): string {
  return PRACTICE_QUESTION_TYPE_LABELS[type] ?? type
}

/** 把答案里的 A–F 选项标签还原成选项原文；非标签返回原值。 */
function optionIndexFromLabel(value: string): number {
  if (!/^[A-F]$/.test(value)) return -1
  return value.charCodeAt(0) - 65
}

/**
 * 把后端答案（选项标签、判断题原文或简答文本）转换成学员看得懂的文案。
 * 契约的 PracticeResultItem 不带题型与选项，需由调用方传入同一会话的题目。
 */
export function formatPracticeAnswer(
  answer: string | null | undefined,
  question?: PracticeQuestion,
): string {
  if (answer === null || answer === undefined) return ''
  const value = answer.trim()
  if (!value) return ''
  const options = question && question.type !== 'SHORT_ANSWER' ? question.options : []
  const index = optionIndexFromLabel(value)
  const resolved = index >= 0 && index < options.length ? options[index].trim() : value
  const judgementLabel = PRACTICE_TRUE_FALSE_LABELS[resolved]
  if (typeof judgementLabel === 'string') return judgementLabel
  return resolved
}
