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
