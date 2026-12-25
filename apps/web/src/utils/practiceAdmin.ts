import type {
  AdminPracticeQuestion,
  AdminPracticeQuestionType,
  AdminTrueFalseValue,
  AdminYesNoValue,
  CreateAdminQuestionRequest,
} from '../api/types'
import {
  ADMIN_MATCHING_POOL_MIN_COUNT,
  ADMIN_MULTIPLE_MIN_OPTIONS,
  ADMIN_OPTION_LABELS,
  ADMIN_OPTION_MIN_COUNT,
} from '../constants/practiceAdmin'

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

/** 与后端 MatchingPool.keyOf 保持一致：首个 '.' 前 token 小写，无 '.' 则整条小写。 */
export function matchingPoolKey(entry: string): string {
  const trimmed = entry.trim()
  const dot = trimmed.indexOf('.')
  const head = dot >= 0 ? trimmed.slice(0, dot) : trimmed
  return head.trim().toLowerCase()
}

export interface CompletionPromptInfo {
  /** 题干占位符推导出的空数（至少 1）。 */
  blankCount: number
  /** 占位符是否严格为 {{1}}..{{n}}，每个出现一次（上限由调用方校验）。 */
  valid: boolean
}

/** 解析填空题题干里的 {{n}} 占位符；规则与后端 QuestionPayloadValidator 对齐。 */
export function analyzeCompletionPrompt(prompt: string): CompletionPromptInfo {
  const matcher = /\{\{(\d+)\}\}/g
  const seen = new Set<number>()
  let matchCount = 0
  let max = 0
  let match = matcher.exec(prompt)
  while (match !== null) {
    const index = Number.parseInt(match[1], 10)
    matchCount += 1
    seen.add(index)
    if (index > max) max = index
    match = matcher.exec(prompt)
  }
  const blankCount = Math.max(1, max)
  const contiguous = matchCount > 0 && matchCount === seen.size && seen.size === blankCount
  const allPresent =
    contiguous &&
    Array.from({ length: blankCount }, (_, offset) => offset + 1).every((value) => seen.has(value))
  return { blankCount, valid: allPresent }
}

export interface QuestionFormInput {
  type: AdminPracticeQuestionType
  prompt: string
  options: string[]
  correctOption: string
  trueFalseAnswer: AdminTrueFalseValue | ''
  yesNoAnswer?: AdminYesNoValue | ''
  multipleAnswers?: string[]
  matchingPool?: string[]
  matchingAnswer?: string
  completionAnswers?: string[]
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
  let answer: Record<string, unknown>

  if (input.type === 'SINGLE_CHOICE') {
    content = { prompt, options: input.options.map((option) => option.trim()) }
    answer = { value: input.correctOption }
  } else if (input.type === 'MULTIPLE_ANSWER') {
    content = { prompt, options: input.options.map((option) => option.trim()) }
    answer = { values: (input.multipleAnswers ?? []).map((value) => value.trim()) }
  } else if (input.type === 'TRUE_FALSE_NOT_GIVEN') {
    content = { prompt }
    answer = { value: input.trueFalseAnswer }
  } else if (input.type === 'YES_NO_NOT_GIVEN') {
    content = { prompt }
    answer = { value: input.yesNoAnswer ?? '' }
  } else if (input.type === 'MATCHING') {
    const pool = (input.matchingPool ?? [])
      .map((entry) => entry.trim())
      .filter((entry) => entry !== '')
    content = { prompt, pool }
    answer = { value: (input.matchingAnswer ?? '').trim() }
  } else if (input.type === 'COMPLETION') {
    const { blankCount } = analyzeCompletionPrompt(prompt)
    content = { prompt, blankCount }
    // 逐空作答按位置对应，不能过滤空值，宁可交给后端校验报错。
    answer = { values: (input.completionAnswers ?? []).map((value) => value.trim()) }
  } else if (input.type === 'ESSAY') {
    const minWords = Number(input.minWords)
    content = {
      prompt,
      ...(Number.isInteger(minWords) && minWords > 0 ? { minWords } : {}),
    }
    // 写作与口语不自动判分，answer 以空对象占位，后端校验要求如此。
    answer = {}
  } else if (input.type === 'SPEAKING_PROMPT') {
    const bulletPoints = (input.bulletPoints ?? [])
      .map((point) => point.trim())
      .filter((point) => point !== '')
    content = {
      prompt,
      ...(input.speakingPart ? { part: input.speakingPart } : {}),
      ...(bulletPoints.length > 0 ? { bulletPoints } : {}),
    }
    answer = {}
  } else {
    content = { prompt }
    answer = { value: input.shortAnswer.trim() }
  }

  const explanation = input.explanation.trim()
  return {
    type: input.type,
    content: JSON.stringify(content),
    answer: JSON.stringify(answer),
    ...(explanation ? { explanation: JSON.stringify({ text: explanation }) } : {}),
  }
}

function parseJsonObject(raw: string): Record<string, unknown> | null {
  try {
    const parsed: unknown = JSON.parse(raw)
    if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) return null
    return parsed as Record<string, unknown>
  } catch {
    return null
  }
}

function readString(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function readStringArray(value: unknown): string[] {
  return Array.isArray(value)
    ? value.filter((item): item is string => typeof item === 'string')
    : []
}

function optionLabelOf(value: string, options: string[]): string {
  const trimmed = value.trim()
  if (!trimmed) return ''
  const labelIndex = ADMIN_OPTION_LABELS.indexOf(trimmed as (typeof ADMIN_OPTION_LABELS)[number])
  if (labelIndex >= 0 && labelIndex < options.length) return ADMIN_OPTION_LABELS[labelIndex]
  const matched = options.findIndex((option) => option.trim() === trimmed)
  return matched >= 0 ? (ADMIN_OPTION_LABELS[matched] ?? '') : ''
}

function padOptions(options: string[], minCount: number): string[] {
  if (options.length >= minCount) return [...options]
  return [...options, ...Array.from({ length: minCount - options.length }, () => '')]
}

/**
 * 把后台保存的一道题还原成「添加/编辑题目」表单输入（T48 编辑回填）。
 * content/answer JSON 非法时返回 null，界面按「题目内容异常」处理，不猜测字段。
 */
export function questionToFormInput(question: AdminPracticeQuestion): QuestionFormInput | null {
  const content = parseJsonObject(question.content)
  const answer = parseJsonObject(question.answer)
  if (!content || !answer) return null
  const rawPrompt = content.prompt
  if (typeof rawPrompt !== 'string' || rawPrompt.trim() === '') return null
  const prompt = rawPrompt
  const explanationObject = question.explanation ? parseJsonObject(question.explanation) : null
  const explanation = explanationObject ? readString(explanationObject.text) : ''

  const base: QuestionFormInput = {
    type: question.type,
    prompt,
    options: ['', ''],
    correctOption: '',
    trueFalseAnswer: '',
    yesNoAnswer: '',
    multipleAnswers: [],
    matchingPool: ['', ''],
    matchingAnswer: '',
    completionAnswers: [''],
    shortAnswer: '',
    explanation,
    minWords: '',
    speakingPart: '',
    bulletPoints: [],
  }

  if (question.type === 'SINGLE_CHOICE' || question.type === 'MULTIPLE_ANSWER') {
    const rawOptions = readStringArray(content.options)
    const minOptions =
      question.type === 'MULTIPLE_ANSWER' ? ADMIN_MULTIPLE_MIN_OPTIONS : ADMIN_OPTION_MIN_COUNT
    const options = padOptions(rawOptions, minOptions)
    if (question.type === 'SINGLE_CHOICE') {
      return { ...base, options, correctOption: optionLabelOf(readString(answer.value), options) }
    }
    const labels = readStringArray(answer.values)
      .map((value) => optionLabelOf(value, options))
      .filter((label) => label !== '')
    return { ...base, options, multipleAnswers: [...new Set(labels)] }
  }

  if (question.type === 'TRUE_FALSE_NOT_GIVEN') {
    const value = readString(answer.value)
    return {
      ...base,
      trueFalseAnswer: value === 'TRUE' || value === 'FALSE' || value === 'NOT GIVEN' ? value : '',
    }
  }

  if (question.type === 'YES_NO_NOT_GIVEN') {
    const value = readString(answer.value)
    return {
      ...base,
      yesNoAnswer: value === 'YES' || value === 'NO' || value === 'NOT GIVEN' ? value : '',
    }
  }

  if (question.type === 'MATCHING') {
    const matchingPool = padOptions(readStringArray(content.pool), ADMIN_MATCHING_POOL_MIN_COUNT)
    const poolKeys = new Set(
      matchingPool.filter((entry) => entry.trim() !== '').map((entry) => matchingPoolKey(entry)),
    )
    const normalizedValue = readString(answer.value).trim().toLowerCase()
    return {
      ...base,
      matchingPool,
      matchingAnswer: poolKeys.has(normalizedValue) ? normalizedValue : '',
    }
  }

  if (question.type === 'COMPLETION') {
    const { blankCount } = analyzeCompletionPrompt(prompt)
    const values = readStringArray(answer.values)
    const completionAnswers = Array.from(
      { length: Math.max(1, blankCount) },
      (_, index) => values[index] ?? '',
    )
    return { ...base, completionAnswers }
  }

  if (question.type === 'ESSAY') {
    const rawMinWords = content.minWords
    const minWords =
      typeof rawMinWords === 'number' && Number.isFinite(rawMinWords) ? String(rawMinWords) : ''
    return { ...base, minWords }
  }

  if (question.type === 'SPEAKING_PROMPT') {
    const rawPart = readString(content.part)
    const speakingPart =
      rawPart === 'PART1' || rawPart === 'PART2' || rawPart === 'PART3' ? rawPart : ''
    return { ...base, speakingPart, bulletPoints: [...readStringArray(content.bulletPoints)] }
  }

  return { ...base, shortAnswer: readString(answer.value) }
}
