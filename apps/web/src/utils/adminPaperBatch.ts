import type { CreateAdminPaperQuestionRequest, PaperQuestionType } from '../api/types'
import {
  PAPER_OPTION_LABELS,
  PAPER_QUESTION_TYPES,
  isPaperQuestionType,
  matchingPoolKey,
  paperQuestionTypeLabel,
} from '../constants/papers'

export interface AdminPaperQuestionBatchRow {
  index: number
  number: number | null
  errors: string[]
  request: CreateAdminPaperQuestionRequest | null
}

export interface AdminPaperQuestionBatchResult {
  ok: boolean
  generalErrors: string[]
  rows: AdminPaperQuestionBatchRow[]
  requests: CreateAdminPaperQuestionRequest[]
}

type JsonObject = Record<string, unknown>

function isPlainObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function parseDocument(
  value: unknown,
): { ok: true; value: JsonObject; raw: string } | { ok: false; message: string } {
  if (typeof value === 'string') {
    const trimmed = value.trim()
    if (!trimmed) return { ok: false, message: '内容不能为空' }
    try {
      const parsed: unknown = JSON.parse(trimmed)
      if (!isPlainObject(parsed)) return { ok: false, message: '必须是 JSON 对象' }
      return { ok: true, value: parsed, raw: trimmed }
    } catch {
      return { ok: false, message: '不是有效的 JSON' }
    }
  }
  if (isPlainObject(value)) {
    return { ok: true, value, raw: JSON.stringify(value) }
  }
  return { ok: false, message: '必须是 JSON 字符串或对象' }
}

function stringArray(value: unknown): string[] | null {
  if (!Array.isArray(value)) return null
  if (!value.every((entry) => typeof entry === 'string')) return null
  return value as string[]
}

function placeholdersOf(prompt: string): number[] {
  const result: number[] = []
  const pattern = /\{\{(\d+)\}\}/g
  let match = pattern.exec(prompt)
  while (match !== null) {
    result.push(Number(match[1]))
    match = pattern.exec(prompt)
  }
  return result
}

function validateContent(content: JsonObject, type: PaperQuestionType, errors: string[]): void {
  const prompt = content.prompt
  if (typeof prompt !== 'string' || prompt.trim() === '') {
    errors.push('缺少题干 prompt')
    return
  }

  const options = content.options
  const optionList = options === undefined ? [] : stringArray(options)
  if (optionList === null) {
    errors.push('options 必须是字符串数组')
  }

  const pool = content.pool
  const poolList = pool === undefined ? [] : stringArray(pool)
  if (poolList === null) {
    errors.push('pool 必须是字符串数组')
  }

  const bulletPoints = content.bulletPoints
  const bulletList = bulletPoints === undefined ? [] : stringArray(bulletPoints)
  if (bulletList === null) {
    errors.push('bulletPoints 必须是字符串数组')
  }

  if (type === 'SINGLE_CHOICE') {
    if (
      optionList === null ||
      optionList.length < 2 ||
      optionList.some((item) => item.trim() === '')
    ) {
      errors.push('SINGLE_CHOICE 至少需要 2 个非空选项')
    }
  } else if (type === 'MULTIPLE_ANSWER') {
    if (
      optionList === null ||
      optionList.length < 3 ||
      optionList.some((item) => item.trim() === '')
    ) {
      errors.push('MULTIPLE_ANSWER 至少需要 3 个非空选项')
    }
  } else if (type === 'MATCHING') {
    if (poolList === null || poolList.length === 0 || poolList.some((item) => item.trim() === '')) {
      errors.push('MATCHING 需要非空的 pool 数组')
    }
  } else if (type === 'COMPLETION') {
    const rawCount = content.blankCount
    const count = rawCount === undefined || rawCount === null ? 1 : rawCount
    if (typeof count !== 'number' || !Number.isInteger(count) || count < 1 || count > 20) {
      errors.push('blankCount 需为 1–20 的整数')
      return
    }
    const placeholders = placeholdersOf(prompt).sort((a, b) => a - b)
    const expected = Array.from({ length: count }, (_, index) => index + 1)
    const consistent =
      placeholders.length === expected.length &&
      placeholders.every((value, index) => value === expected[index])
    if (!consistent) {
      errors.push(
        `COMPLETION 占位符必须与 blankCount=${count} 一致（{{1}}..{{${count}}} 各出现一次）`,
      )
    }
  } else if (type === 'ESSAY') {
    if (optionList !== null && optionList.length > 0) {
      errors.push('ESSAY 不应包含 options')
    }
    const minWords = content.minWords
    if (
      minWords !== undefined &&
      minWords !== null &&
      (typeof minWords !== 'number' ||
        !Number.isInteger(minWords) ||
        minWords < 50 ||
        minWords > 1000)
    ) {
      errors.push('ESSAY 的 minWords 需为 50–1000 的整数')
    }
  } else if (type === 'SPEAKING_PROMPT') {
    if (optionList !== null && optionList.length > 0) {
      errors.push('SPEAKING_PROMPT 不应包含 options')
    }
    if (bulletList !== null) {
      if (bulletList.length > 5) errors.push('SPEAKING_PROMPT 的 bulletPoints 最多 5 条')
      else if (bulletList.some((item) => item.trim() === '')) {
        errors.push('SPEAKING_PROMPT 的 bulletPoints 不能包含空项')
      }
    }
    const part = content.part
    if (
      part !== undefined &&
      part !== null &&
      !['PART1', 'PART2', 'PART3'].includes(String(part))
    ) {
      errors.push('SPEAKING_PROMPT 的 part 需为 PART1/PART2/PART3')
    }
  }
}

function validateAnswer(
  answer: JsonObject,
  content: JsonObject,
  type: PaperQuestionType,
  errors: string[],
): void {
  if (type === 'SINGLE_CHOICE') {
    const value = answer.value
    const options = stringArray(content.options) ?? []
    if (typeof value !== 'string' || value.trim() === '') {
      errors.push('SINGLE_CHOICE 需要 answer.value 为正确选项')
      return
    }
    const labelIndex = PAPER_OPTION_LABELS.indexOf(
      value.trim().toUpperCase() as (typeof PAPER_OPTION_LABELS)[number],
    )
    const labelValid = labelIndex >= 0 && labelIndex < options.length
    const textValid = options.some((option) => option.trim() === value.trim())
    if (!labelValid && !textValid) {
      errors.push('SINGLE_CHOICE 的 answer.value 必须匹配选项标签或选项原文')
    }
  } else if (type === 'MULTIPLE_ANSWER') {
    const values = stringArray(answer.values)
    if (!values || values.length < 2 || values.length > 4) {
      errors.push('MULTIPLE_ANSWER 需要 2–4 个 answer.values')
      return
    }
    if (values.some((value) => value.trim() === '')) {
      errors.push('MULTIPLE_ANSWER 的 answer.values 不能包含空值')
    }
  } else if (type === 'TRUE_FALSE_NOT_GIVEN') {
    if (!['TRUE', 'FALSE', 'NOT GIVEN'].includes(String(answer.value ?? ''))) {
      errors.push('TRUE_FALSE_NOT_GIVEN 的 answer.value 需为 TRUE/FALSE/NOT GIVEN')
    }
  } else if (type === 'YES_NO_NOT_GIVEN') {
    if (!['YES', 'NO', 'NOT GIVEN'].includes(String(answer.value ?? ''))) {
      errors.push('YES_NO_NOT_GIVEN 的 answer.value 需为 YES/NO/NOT GIVEN')
    }
  } else if (type === 'MATCHING') {
    const pool = stringArray(content.pool) ?? []
    const value = typeof answer.value === 'string' ? answer.value.trim().toLowerCase() : ''
    const keys = pool.map((entry) => matchingPoolKey(entry)).filter((key) => key !== '')
    if (!value || !keys.includes(value)) {
      errors.push('MATCHING 的 answer.value 必须是 pool 条目对应的 key')
    }
  } else if (type === 'COMPLETION') {
    const values = stringArray(answer.values)
    const count =
      typeof content.blankCount === 'number' && Number.isInteger(content.blankCount)
        ? content.blankCount
        : 1
    if (!values || values.length !== count || values.some((value) => value.trim() === '')) {
      errors.push(`COMPLETION 需要长度等于 blankCount（${count}）的非空 answer.values`)
    }
  } else if (type === 'SHORT_ANSWER') {
    if (typeof answer.value !== 'string' || answer.value.trim() === '') {
      errors.push('SHORT_ANSWER 需要非空的 answer.value')
    }
  } else if (type === 'ESSAY' || type === 'SPEAKING_PROMPT') {
    if (Object.keys(answer).length > 0) {
      errors.push(`${type} 不自动判分，answer 必须为 {}`)
    }
  }
}

function validateRow(item: unknown, index: number): AdminPaperQuestionBatchRow {
  const errors: string[] = []
  let number: number | null = null
  if (!isPlainObject(item)) {
    return { index, number: null, errors: ['题目必须是 JSON 对象'], request: null }
  }

  const rawNumber = item.number
  if (
    typeof rawNumber !== 'number' ||
    !Number.isInteger(rawNumber) ||
    rawNumber < 1 ||
    rawNumber > 40
  ) {
    errors.push('number 需为 1–40 的整数')
  } else {
    number = rawNumber
  }

  const rawType = item.type
  let type: PaperQuestionType | null = null
  if (typeof rawType !== 'string' || !isPaperQuestionType(rawType)) {
    errors.push(`type 不在白名单内：${typeof rawType === 'string' ? rawType : String(rawType)}`)
  } else {
    type = rawType
  }

  const contentResult = parseDocument(item.content)
  if (!contentResult.ok) {
    errors.push(`content ${contentResult.message}`)
  }
  const answerResult = parseDocument(item.answer)
  if (!answerResult.ok) {
    errors.push(`answer ${answerResult.message}`)
  }

  let explanationText: string | null = null
  const rawExplanation = item.explanation
  if (rawExplanation !== undefined && rawExplanation !== null && rawExplanation !== '') {
    const explanationResult = parseDocument(rawExplanation)
    if (!explanationResult.ok) {
      errors.push(`explanation ${explanationResult.message}`)
    } else {
      const text = explanationResult.value.text
      if (text !== undefined && typeof text !== 'string') {
        errors.push('explanation.text 需为字符串')
      } else if (typeof text === 'string' && text.trim() !== '') {
        explanationText = JSON.stringify({ text: text.trim() })
      }
    }
  }

  if (type && contentResult.ok) {
    validateContent(contentResult.value, type, errors)
  }
  if (type && answerResult.ok) {
    if (!contentResult.ok) {
      // 内容解析失败时仍检查 answer 自身结构，避免遗漏明显错误。
      if (!isPlainObject(answerResult.value)) errors.push('answer 必须是 JSON 对象')
    } else {
      validateAnswer(answerResult.value, contentResult.value, type, errors)
    }
  }

  if (
    errors.length > 0 ||
    type === null ||
    number === null ||
    !contentResult.ok ||
    !answerResult.ok
  ) {
    return { index, number, errors, request: null }
  }

  return {
    index,
    number,
    errors,
    request: {
      number,
      type,
      content: contentResult.raw,
      answer: answerResult.raw,
      ...(explanationText ? { explanation: explanationText } : {}),
    },
  }
}

/** 对「批量粘贴 JSON」做前端结构性校验：题号连续、题型白名单、COMPLETION 占位与 blankCount 一致。 */
export function validateAdminPaperQuestionBatch(raw: string): AdminPaperQuestionBatchResult {
  const empty: AdminPaperQuestionBatchResult = {
    ok: false,
    generalErrors: [],
    rows: [],
    requests: [],
  }
  if (raw.trim() === '') {
    return { ...empty, generalErrors: ['请粘贴题目 JSON 数组'] }
  }
  let parsed: unknown
  try {
    parsed = JSON.parse(raw)
  } catch {
    return { ...empty, generalErrors: ['JSON 解析失败，请检查括号、引号和逗号'] }
  }
  if (!Array.isArray(parsed)) {
    return { ...empty, generalErrors: ['顶层必须是 questions 数组（[...]）'] }
  }
  if (parsed.length === 0) {
    return { ...empty, generalErrors: ['questions 数组至少需要 1 道题目'] }
  }
  if (parsed.length > 200) {
    return { ...empty, generalErrors: ['一次最多粘贴 200 道题目'] }
  }

  const rows = parsed.map((item, index) => validateRow(item, index))
  const generalErrors: string[] = []

  const validNumbers = rows
    .map((row) => row.number)
    .filter((value): value is number => value !== null)
  const duplicates = validNumbers.filter((value, index) => validNumbers.indexOf(value) !== index)
  if (duplicates.length > 0) {
    generalErrors.push(`题号重复：${[...new Set(duplicates)].join('、')}`)
  }
  if (validNumbers.length > 0) {
    const sorted = [...new Set(validNumbers)].sort((a, b) => a - b)
    const consecutive = sorted.every(
      (value, index) => index === 0 || value === sorted[index - 1] + 1,
    )
    if (!consecutive) {
      generalErrors.push('题号必须连续（例如 1、2、3…）')
    }
  }

  const ok = generalErrors.length === 0 && rows.every((row) => row.errors.length === 0)
  const requests = ok
    ? rows
        .map((row) => row.request)
        .filter((request): request is CreateAdminPaperQuestionRequest => request !== null)
    : []

  return { ok: ok && requests.length === rows.length, generalErrors, rows, requests }
}

export function describeQuestionRequest(request: CreateAdminPaperQuestionRequest): string {
  try {
    const parsed: unknown = JSON.parse(request.content)
    if (isPlainObject(parsed) && typeof parsed.prompt === 'string' && parsed.prompt.trim()) {
      return parsed.prompt.trim()
    }
  } catch {
    // 非法内容仅在列表里给出占位说明，不展示原始 JSON。
  }
  return `${paperQuestionTypeLabel(request.type)}（题目内容异常）`
}

export const PAPER_QUESTION_TYPES_FOR_ADMIN: readonly PaperQuestionType[] = PAPER_QUESTION_TYPES
