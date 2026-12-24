import type {
  AdminPracticeQuestionType,
  AdminTrueFalseValue,
  CreateAdminQuestionRequest,
} from '../api/types'

/** 从后台保存的题目内容中解析题干；解析失败返回 null，界面只展示友好提示。 */
export function parseQuestionPrompt(raw: string): string | null {
  try {
    const parsed: unknown = JSON.parse(raw)
    if (typeof parsed !== 'object' || parsed === null) return null
    const prompt = (parsed as Record<string, unknown>).prompt
    return typeof prompt === 'string' && prompt.trim() !== '' ? prompt : null
  } catch {
    return null
  }
}

export interface QuestionFormInput {
  type: AdminPracticeQuestionType
  prompt: string
  options: string[]
  correctOption: string
  trueFalseAnswer: AdminTrueFalseValue | ''
  shortAnswer: string
  explanation: string
}

/** 把普通表单输入组装成后台要求的内容串；组装细节不暴露给使用者。 */
export function buildQuestionRequest(input: QuestionFormInput): CreateAdminQuestionRequest {
  const prompt = input.prompt.trim()
  const content =
    input.type === 'SINGLE_CHOICE'
      ? { prompt, options: input.options.map((option) => option.trim()) }
      : { prompt }

  let answerValue = ''
  if (input.type === 'SINGLE_CHOICE') {
    answerValue = input.correctOption
  } else if (input.type === 'TRUE_FALSE_NOT_GIVEN') {
    answerValue = input.trueFalseAnswer
  } else {
    answerValue = input.shortAnswer.trim()
  }

  const explanation = input.explanation.trim()
  return {
    type: input.type,
    content: JSON.stringify(content),
    answer: JSON.stringify({ value: answerValue }),
    ...(explanation ? { explanation: JSON.stringify({ text: explanation }) } : {}),
  }
}
