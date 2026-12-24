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
  minWords?: string
  speakingPart?: string
  bulletPoints?: string[]
}

/** 把普通表单输入组装成后台要求的内容串；组装细节不暴露给使用者。 */
export function buildQuestionRequest(input: QuestionFormInput): CreateAdminQuestionRequest {
  const prompt = input.prompt.trim()
  let content: Record<string, unknown>
  let answerValue = ''

  if (input.type === 'SINGLE_CHOICE') {
    content = { prompt, options: input.options.map((option) => option.trim()) }
    answerValue = input.correctOption
  } else if (input.type === 'TRUE_FALSE_NOT_GIVEN') {
    content = { prompt }
    answerValue = input.trueFalseAnswer
  } else if (input.type === 'ESSAY') {
    const minWords = Number(input.minWords)
    content = {
      prompt,
      ...(Number.isInteger(minWords) && minWords > 0 ? { minWords } : {}),
    }
  } else if (input.type === 'SPEAKING_PROMPT') {
    const bulletPoints = (input.bulletPoints ?? [])
      .map((point) => point.trim())
      .filter((point) => point !== '')
    content = {
      prompt,
      ...(input.speakingPart ? { part: input.speakingPart } : {}),
      ...(bulletPoints.length > 0 ? { bulletPoints } : {}),
    }
  } else {
    content = { prompt }
    answerValue = input.shortAnswer.trim()
  }

  const explanation = input.explanation.trim()
  // 写作与口语不自动判分，answer 以空对象占位，后端校验要求如此。
  const answer =
    input.type === 'ESSAY' || input.type === 'SPEAKING_PROMPT' ? {} : { value: answerValue }
  return {
    type: input.type,
    content: JSON.stringify(content),
    answer: JSON.stringify(answer),
    ...(explanation ? { explanation: JSON.stringify({ text: explanation }) } : {}),
  }
}
