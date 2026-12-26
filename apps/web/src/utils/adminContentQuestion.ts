import type {
  AdminPracticeQuestionType,
  AdminQuestionBody,
  AdminQuestionContent,
  AdminQuestionCreated,
  AdminQuestionExplanation,
  AdminSpeakingPart,
  AdminTrueFalseValue,
  AdminYesNoValue,
  CreateAdminPaperQuestionRequest,
} from '../api/types'
import {
  CONTENT_BLANK_MAX,
  CONTENT_BULLET_MAX_COUNT,
  CONTENT_BULLET_TEXT_MAX_LENGTH,
  CONTENT_ESSAY_MIN_WORDS_MAX,
  CONTENT_ESSAY_MIN_WORDS_MIN,
  CONTENT_EXPLANATION_MAX_LENGTH,
  CONTENT_MATCHING_MAX_POOL,
  CONTENT_MATCHING_MIN_POOL,
  CONTENT_MULTIPLE_MAX_ANSWERS,
  CONTENT_MULTIPLE_MIN_ANSWERS,
  CONTENT_MULTIPLE_MIN_OPTIONS,
  CONTENT_OPTION_LABELS,
  CONTENT_OPTION_MAX_COUNT,
  CONTENT_OPTION_MIN_COUNT,
  CONTENT_OPTION_TEXT_MAX_LENGTH,
  CONTENT_PROMPT_MAX_LENGTH,
  CONTENT_SHORT_ANSWER_MAX_LENGTH,
  CONTENT_SHORT_ANSWER_MAX_WORDS,
  CONTENT_TEXT,
} from '../constants/contentAdmin'
import { analyzeCompletionPrompt, matchingPoolKey } from './practiceAdmin'

export interface EditorMatchingRow {
  key: string
  text: string
}

export interface EditorQuestionState {
  type: AdminPracticeQuestionType | ''
  number: string
  prompt: string
  explanation: string
  groupTitle: string
  groupInstructions: string
  sharedText: string
  imageUrl: string
  options: string[]
  correctOptionIndex: number
  multipleCorrectIndexes: number[]
  trueFalseAnswer: AdminTrueFalseValue | ''
  yesNoAnswer: AdminYesNoValue | ''
  matchingPool: EditorMatchingRow[]
  matchingAnswer: string
  blankCount: number
  completionAnswers: string[]
  shortAnswer: string
  minWords: string
  speakingPart: AdminSpeakingPart | ''
  bulletPoints: string[]
}

export type EditorFieldKey =
  | 'type'
  | 'number'
  | 'prompt'
  | 'explanation'
  | 'groupTitle'
  | 'groupInstructions'
  | 'sharedText'
  | 'imageUrl'
  | 'options'
  | 'correct'
  | 'multipleAnswers'
  | 'trueFalse'
  | 'yesNo'
  | 'pool'
  | 'matchingAnswer'
  | 'blankCount'
  | 'completionAnswers'
  | 'shortAnswer'
  | 'minWords'
  | 'bulletPoints'

export interface EditorValidationResult {
  errors: Partial<Record<EditorFieldKey, string>>
  body: AdminQuestionBody | null
}

export interface LegacyQuestionLike {
  type: AdminPracticeQuestionType
  content: string
  answer: string
  explanation: string | null
}

type JsonObject = Record<string, unknown>

function isPlainObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function parseJsonObject(raw: string | null | undefined): JsonObject | null {
  if (!raw) return null
  try {
    const parsed: unknown = JSON.parse(raw)
    return isPlainObject(parsed) ? parsed : null
  } catch {
    return null
  }
}

function readString(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function readStringArray(value: unknown): string[] {
  return Array.isArray(value)
    ? value.filter((entry): entry is string => typeof entry === 'string')
    : []
}

function readNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isInteger(value) ? value : null
}

function optionIndexOf(value: string, options: string[]): number {
  const trimmed = value.trim()
  if (!trimmed) return -1
  const labelIndex = CONTENT_OPTION_LABELS.indexOf(
    trimmed.toUpperCase() as (typeof CONTENT_OPTION_LABELS)[number],
  )
  if (labelIndex >= 0 && labelIndex < options.length) return labelIndex
  return options.findIndex((option) => option.trim() === trimmed)
}

function padOptions(options: string[], minCount: number): string[] {
  if (options.length >= minCount) return [...options]
  return [...options, ...Array.from({ length: minCount - options.length }, () => '')]
}

function parseMatchingPool(pool: string[]): EditorMatchingRow[] {
  const rows = pool
    .map((entry) => {
      const trimmed = entry.trim()
      if (!trimmed) return { key: '', text: '' }
      const dot = trimmed.indexOf('.')
      if (dot < 0) return { key: trimmed, text: '' }
      return { key: trimmed.slice(0, dot).trim(), text: trimmed.slice(dot + 1).trim() }
    })
    .filter((row) => row.key !== '' || row.text !== '')
  return rows.length > 0
    ? rows
    : [
        { key: '', text: '' },
        { key: '', text: '' },
      ]
}

export function createEditorState(
  type: AdminPracticeQuestionType | '' = '',
  nextNumber = 1,
): EditorQuestionState {
  return {
    type,
    number: String(nextNumber),
    prompt: '',
    explanation: '',
    groupTitle: '',
    groupInstructions: '',
    sharedText: '',
    imageUrl: '',
    options: ['', ''],
    correctOptionIndex: -1,
    multipleCorrectIndexes: [],
    trueFalseAnswer: '',
    yesNoAnswer: '',
    matchingPool: [
      { key: 'A', text: '' },
      { key: 'B', text: '' },
    ],
    matchingAnswer: '',
    blankCount: 1,
    completionAnswers: [''],
    shortAnswer: '',
    minWords: '',
    speakingPart: '',
    bulletPoints: [],
  }
}

function applyContent(state: EditorQuestionState, content: JsonObject): void {
  state.prompt = readString(content.prompt)
  state.groupTitle = readString(content.groupTitle)
  state.groupInstructions = readString(content.groupInstructions)
  state.sharedText = readString(content.sharedText)
  state.imageUrl = readString(content.imageUrl)
  const options = readStringArray(content.options)
  if (state.type === 'SINGLE_CHOICE') {
    state.options = padOptions(options, CONTENT_OPTION_MIN_COUNT)
  } else if (state.type === 'MULTIPLE_ANSWER') {
    state.options = padOptions(options, CONTENT_MULTIPLE_MIN_OPTIONS)
  } else {
    state.options = ['', '']
  }
  if (state.type === 'MATCHING') {
    state.matchingPool = parseMatchingPool(readStringArray(content.pool))
  }
  if (state.type === 'COMPLETION') {
    const blankCount = readNumber(content.blankCount)
    const derived = analyzeCompletionPrompt(readString(content.prompt)).blankCount
    const resolved = blankCount ?? derived
    state.blankCount = Math.min(CONTENT_BLANK_MAX, Math.max(1, resolved))
    state.completionAnswers = Array.from({ length: state.blankCount }, () => '')
  }
  if (state.type === 'ESSAY') {
    const minWords = readNumber(content.minWords)
    state.minWords = minWords === null ? '' : String(minWords)
  }
  if (state.type === 'SPEAKING_PROMPT') {
    const part = readString(content.part)
    state.speakingPart = part === 'PART1' || part === 'PART2' || part === 'PART3' ? part : ''
    state.bulletPoints = readStringArray(content.bulletPoints)
  }
}

function applyAnswer(state: EditorQuestionState, answer: JsonObject): void {
  if (state.type === 'SINGLE_CHOICE') {
    state.correctOptionIndex = optionIndexOf(readString(answer.value), state.options)
  } else if (state.type === 'MULTIPLE_ANSWER') {
    const indexes = readStringArray(answer.values)
      .map((value) => optionIndexOf(value, state.options))
      .filter((index) => index >= 0)
    state.multipleCorrectIndexes = [...new Set(indexes)]
  } else if (state.type === 'TRUE_FALSE_NOT_GIVEN') {
    const value = readString(answer.value)
    state.trueFalseAnswer =
      value === 'TRUE' || value === 'FALSE' || value === 'NOT GIVEN' ? value : ''
  } else if (state.type === 'YES_NO_NOT_GIVEN') {
    const value = readString(answer.value)
    state.yesNoAnswer = value === 'YES' || value === 'NO' || value === 'NOT GIVEN' ? value : ''
  } else if (state.type === 'MATCHING') {
    const value = readString(answer.value).trim().toLowerCase()
    const keys = new Set(
      state.matchingPool
        .filter((row) => row.key.trim() !== '')
        .map((row) => matchingPoolKey(row.key)),
    )
    state.matchingAnswer = keys.has(value) ? value : ''
  } else if (state.type === 'COMPLETION') {
    const values = readStringArray(answer.values)
    state.completionAnswers = Array.from(
      { length: state.blankCount },
      (_, index) => values[index] ?? '',
    )
  } else if (state.type === 'SHORT_ANSWER') {
    state.shortAnswer = readString(answer.value)
  }
}

export function editorStateFromLegacy(
  question: LegacyQuestionLike,
  existingNumber?: number,
): EditorQuestionState | null {
  const content = parseJsonObject(question.content)
  const answer = parseJsonObject(question.answer)
  if (!content || !answer) return null
  if (typeof content.prompt !== 'string' || content.prompt.trim() === '') return null
  const explanationObject = question.explanation ? parseJsonObject(question.explanation) : null
  const state = createEditorState(question.type, existingNumber ?? 1)
  state.explanation = explanationObject ? readString(explanationObject.text) : ''
  applyContent(state, content)
  applyAnswer(state, answer)
  return state
}

export function editorStateFromQuestionBody(
  body: AdminQuestionBody | AdminQuestionCreated,
  existingNumber?: number,
): EditorQuestionState {
  const state = createEditorState(body.type, existingNumber ?? body.number ?? 1)
  applyContent(state, body.content as unknown as JsonObject)
  applyAnswer(state, body.answer as unknown as JsonObject)
  state.explanation = body.explanation?.text ?? ''
  return state
}

/** 题目列表行显示的题干：解析失败时给友好占位，不展示原始 JSON。 */
export function questionPromptExcerpt(question: {
  content: string | AdminQuestionContent | null | undefined
}): string {
  return questionExcerptOf(question.content)
}

/**
 * T84：题库接口返回结构化 content（对象），试卷接口仍返回 JSON 字符串；两者都要能出题干。
 */
export function questionExcerptOf(
  content: string | AdminQuestionContent | null | undefined,
): string {
  if (!content) return CONTENT_TEXT.questionPromptFallback
  const prompt =
    typeof content === 'string' ? readString(parseJsonObject(content)?.prompt) : content.prompt
  const singleLine = prompt.trim().replace(/\s+/g, ' ')
  if (!singleLine) return CONTENT_TEXT.questionPromptFallback
  return singleLine.length > 90 ? `${singleLine.slice(0, 90)}…` : singleLine
}

export function editorPromptPreview(state: EditorQuestionState): string {
  const trimmed = state.prompt.trim().replace(/\s+/g, ' ')
  return trimmed.length > 90 ? `${trimmed.slice(0, 90)}…` : trimmed
}

function parseNumber(raw: string): number | null {
  const trimmed = raw.trim()
  if (!/^\d+$/.test(trimmed)) return null
  const value = Number(trimmed)
  if (!Number.isInteger(value) || value < 1 || value > 40) return null
  return value
}

function parseOptionalMinWords(raw: string): { ok: boolean; value: number | null } {
  const trimmed = raw.trim()
  if (!trimmed) return { ok: true, value: null }
  if (!/^\d+$/.test(trimmed)) return { ok: false, value: null }
  const value = Number(trimmed)
  if (
    !Number.isInteger(value) ||
    value < CONTENT_ESSAY_MIN_WORDS_MIN ||
    value > CONTENT_ESSAY_MIN_WORDS_MAX
  ) {
    return { ok: false, value: null }
  }
  return { ok: true, value }
}

function placeholdersMatch(prompt: string, count: number): boolean {
  const info = analyzeCompletionPrompt(prompt)
  return info.valid && info.blankCount === count
}

export function validateEditorState(state: EditorQuestionState): EditorValidationResult {
  const errors: Partial<Record<EditorFieldKey, string>> = {}
  if (!state.type) {
    errors.type = CONTENT_TEXT.editorTypeRequired
    return { errors, body: null }
  }
  const number = parseNumber(state.number)
  if (number === null) errors.number = CONTENT_TEXT.editorNumberInvalid

  const prompt = state.prompt.trim()
  if (!prompt) errors.prompt = CONTENT_TEXT.editorPromptRequired
  else if (prompt.length > CONTENT_PROMPT_MAX_LENGTH) {
    errors.prompt = CONTENT_TEXT.editorPromptTooLong
  }
  const explanation = state.explanation.trim()
  if (explanation.length > CONTENT_EXPLANATION_MAX_LENGTH) {
    errors.explanation = CONTENT_TEXT.editorExplanationTooLong
  }
  if (state.groupTitle.trim().length > 200) {
    errors.groupTitle = CONTENT_TEXT.editorGroupTitleTooLong
  }
  if (state.sharedText.trim().length > 4000) {
    errors.sharedText = CONTENT_TEXT.editorSharedTextTooLong
  }

  const shared: Partial<AdminQuestionContent> = {}
  if (state.groupTitle.trim()) shared.groupTitle = state.groupTitle.trim()
  if (state.groupInstructions.trim()) shared.groupInstructions = state.groupInstructions.trim()
  if (state.sharedText.trim()) shared.sharedText = state.sharedText.trim()
  if (state.imageUrl.trim()) shared.imageUrl = state.imageUrl.trim()

  let options: string[] = []
  let pool: string[] = []
  let bulletPoints: string[] = []
  let answer: AdminQuestionBody['answer'] = {}
  const type: AdminPracticeQuestionType = state.type

  if (type === 'SINGLE_CHOICE') {
    options = state.options.map((option) => option.trim())
    if (
      options.length < CONTENT_OPTION_MIN_COUNT ||
      options.length > CONTENT_OPTION_MAX_COUNT ||
      options.some((option) => option === '')
    ) {
      errors.options = CONTENT_TEXT.editorOptionsRequired(CONTENT_OPTION_MIN_COUNT)
    } else if (options.some((option) => option.length > CONTENT_OPTION_TEXT_MAX_LENGTH)) {
      errors.options = CONTENT_TEXT.editorOptionTooLong
    }
    if (state.correctOptionIndex < 0 || state.correctOptionIndex >= options.length) {
      errors.correct = CONTENT_TEXT.editorCorrectRequired
    } else {
      answer = { value: CONTENT_OPTION_LABELS[state.correctOptionIndex] }
    }
  } else if (type === 'MULTIPLE_ANSWER') {
    options = state.options.map((option) => option.trim())
    if (
      options.length < CONTENT_MULTIPLE_MIN_OPTIONS ||
      options.length > CONTENT_OPTION_MAX_COUNT ||
      options.some((option) => option === '')
    ) {
      errors.options = CONTENT_TEXT.editorOptionsRequired(CONTENT_MULTIPLE_MIN_OPTIONS)
    } else if (options.some((option) => option.length > CONTENT_OPTION_TEXT_MAX_LENGTH)) {
      errors.options = CONTENT_TEXT.editorOptionTooLong
    }
    const selected = [...new Set(state.multipleCorrectIndexes)]
      .filter((index) => index >= 0 && index < options.length)
      .sort((a, b) => a - b)
    if (
      selected.length < CONTENT_MULTIPLE_MIN_ANSWERS ||
      selected.length > CONTENT_MULTIPLE_MAX_ANSWERS
    ) {
      errors.multipleAnswers = CONTENT_TEXT.editorMultipleAnswersRequired
    } else {
      answer = { values: selected.map((index) => CONTENT_OPTION_LABELS[index]) }
    }
  } else if (type === 'TRUE_FALSE_NOT_GIVEN') {
    if (!state.trueFalseAnswer) errors.trueFalse = CONTENT_TEXT.editorJudgementRequired
    else answer = { value: state.trueFalseAnswer }
  } else if (type === 'YES_NO_NOT_GIVEN') {
    if (!state.yesNoAnswer) errors.yesNo = CONTENT_TEXT.editorJudgementRequired
    else answer = { value: state.yesNoAnswer }
  } else if (type === 'MATCHING') {
    if (
      state.matchingPool.length < CONTENT_MATCHING_MIN_POOL ||
      state.matchingPool.length > CONTENT_MATCHING_MAX_POOL ||
      state.matchingPool.some((row) => row.key.trim() === '' || row.text.trim() === '')
    ) {
      errors.pool = CONTENT_TEXT.editorMatchingPoolRequired
    } else if (
      state.matchingPool.some(
        (row) => row.key.length > 32 || row.text.length > CONTENT_OPTION_TEXT_MAX_LENGTH,
      )
    ) {
      errors.pool = CONTENT_TEXT.editorOptionTooLong
    } else {
      const keys = state.matchingPool.map((row) => matchingPoolKey(row.key))
      if (new Set(keys).size !== keys.length) errors.pool = CONTENT_TEXT.editorMatchingPoolDuplicate
      pool = state.matchingPool.map((row) => `${row.key.trim()}. ${row.text.trim()}`)
    }
    const answerKey = state.matchingAnswer.trim().toLowerCase()
    if (!answerKey || !pool.some((entry) => matchingPoolKey(entry) === answerKey)) {
      errors.matchingAnswer = CONTENT_TEXT.editorMatchingAnswerRequired
    } else {
      answer = { value: answerKey }
    }
  } else if (type === 'COMPLETION') {
    const count = state.blankCount
    if (!Number.isInteger(count) || count < 1 || count > CONTENT_BLANK_MAX) {
      errors.blankCount = CONTENT_TEXT.editorBlankCountInvalid
    } else if (!placeholdersMatch(prompt, count)) {
      errors.blankCount = CONTENT_TEXT.editorCompletionPlaceholdersInvalid
    }
    const values = state.completionAnswers.slice(0, count).map((value) => value.trim())
    if (values.length !== count || values.some((value) => value === '')) {
      errors.completionAnswers = CONTENT_TEXT.editorCompletionAnswersRequired
    } else {
      answer = { values }
    }
  } else if (type === 'SHORT_ANSWER') {
    const shortAnswer = state.shortAnswer.trim()
    if (!shortAnswer) errors.shortAnswer = CONTENT_TEXT.editorShortAnswerRequired
    else if (shortAnswer.length > CONTENT_SHORT_ANSWER_MAX_LENGTH) {
      errors.shortAnswer = CONTENT_TEXT.editorShortAnswerTooLong
    } else {
      const words = shortAnswer.split(/\s+/).filter((word) => word !== '')
      if (words.length > CONTENT_SHORT_ANSWER_MAX_WORDS) {
        errors.shortAnswer = CONTENT_TEXT.editorShortAnswerTooManyWords
      } else {
        answer = { value: shortAnswer }
      }
    }
  } else if (type === 'ESSAY') {
    const minWords = parseOptionalMinWords(state.minWords)
    if (!minWords.ok) errors.minWords = CONTENT_TEXT.editorMinWordsInvalid
  } else if (type === 'SPEAKING_PROMPT') {
    if (state.bulletPoints.length > CONTENT_BULLET_MAX_COUNT) {
      errors.bulletPoints = CONTENT_TEXT.editorBulletTooMany
    } else if (
      state.bulletPoints.some(
        (point) => point.trim() === '' || point.length > CONTENT_BULLET_TEXT_MAX_LENGTH,
      )
    ) {
      errors.bulletPoints = CONTENT_TEXT.editorBulletInvalid
    } else {
      bulletPoints = state.bulletPoints.map((point) => point.trim())
    }
  }

  if (Object.keys(errors).length > 0 || number === null) {
    return { errors, body: null }
  }

  const content: AdminQuestionContent = {
    prompt,
    options,
    bulletPoints,
    pool,
    ...shared,
    ...(type === 'COMPLETION' ? { blankCount: state.blankCount } : {}),
    ...(type === 'ESSAY'
      ? (() => {
          const parsed = parseOptionalMinWords(state.minWords)
          return parsed.value === null ? {} : { minWords: parsed.value }
        })()
      : {}),
    ...(type === 'SPEAKING_PROMPT' && state.speakingPart ? { part: state.speakingPart } : {}),
  }
  const explanationValue: AdminQuestionExplanation | null = explanation
    ? { text: explanation }
    : null
  return {
    errors,
    body: {
      number,
      type,
      content,
      answer,
      explanation: explanationValue,
    },
  }
}

/** 把 T58 的对象结构转成既有 Part 创建接口要求的 JSON 字符串题目。 */
export function toLegacyPaperQuestionRequest(
  number: number,
  body: AdminQuestionBody,
): CreateAdminPaperQuestionRequest {
  const content = body.content
  const legacyContent: Record<string, unknown> = { prompt: content.prompt }
  if (content.options.length > 0) legacyContent.options = content.options
  if (content.pool.length > 0) legacyContent.pool = content.pool
  if (content.bulletPoints.length > 0) legacyContent.bulletPoints = content.bulletPoints
  if (content.blankCount !== undefined && content.blankCount !== null) {
    legacyContent.blankCount = content.blankCount
  }
  if (content.minWords !== undefined && content.minWords !== null) {
    legacyContent.minWords = content.minWords
  }
  if (content.part) legacyContent.part = content.part
  if (content.groupKey) legacyContent.groupKey = content.groupKey
  if (content.groupTitle) legacyContent.groupTitle = content.groupTitle
  if (content.groupInstructions) legacyContent.groupInstructions = content.groupInstructions
  if (content.sharedText) legacyContent.sharedText = content.sharedText
  if (content.imageUrl) legacyContent.imageUrl = content.imageUrl

  const explanation = body.explanation?.text?.trim()
  return {
    number,
    type: body.type,
    content: JSON.stringify(legacyContent),
    answer: JSON.stringify(body.answer),
    ...(explanation ? { explanation: JSON.stringify({ text: explanation }) } : {}),
  }
}
