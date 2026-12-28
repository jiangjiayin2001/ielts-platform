import type {
  AdminQuestionAnswer,
  AdminQuestionBody,
  AdminQuestionContent,
  AdminQuestionCreated,
  AdminTrueFalseValue,
  AdminYesNoValue,
} from '../api/types'
import {
  ADMIN_MATCHING_POOL_MIN_COUNT,
  ADMIN_MULTIPLE_MIN_OPTIONS,
  ADMIN_OPTION_LABELS,
  ADMIN_OPTION_MIN_COUNT,
} from '../constants/practiceAdmin'

/**
 * 题目题干（T84 起 content 为结构化对象，不再解析 JSON 字符串）。
 * 字符串空白或字段缺失时返回 null，界面只展示友好提示。
 */
export function questionPromptOf(content: AdminQuestionContent | null | undefined): string | null {
  const prompt = content?.prompt
  return typeof prompt === 'string' && prompt.trim() !== '' ? prompt : null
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
  type: AdminQuestionBody['type']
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

/** 把普通表单输入组装成题库接口要求的结构化请求体（T84：不再 JSON.stringify）。 */
export function buildQuestionRequest(input: QuestionFormInput): AdminQuestionBody {
  const prompt = input.prompt.trim()
  let content: AdminQuestionContent
  let answer: AdminQuestionAnswer

  if (input.type === 'SINGLE_CHOICE') {
    content = contentOf(prompt, { options: input.options.map((option) => option.trim()) })
    answer = { value: input.correctOption }
  } else if (input.type === 'MULTIPLE_ANSWER') {
    content = contentOf(prompt, { options: input.options.map((option) => option.trim()) })
    answer = { values: (input.multipleAnswers ?? []).map((value) => value.trim()) }
  } else if (input.type === 'TRUE_FALSE_NOT_GIVEN') {
    content = contentOf(prompt)
    answer = { value: input.trueFalseAnswer }
  } else if (input.type === 'YES_NO_NOT_GIVEN') {
    content = contentOf(prompt)
    answer = { value: input.yesNoAnswer ?? '' }
  } else if (input.type === 'MATCHING') {
    const pool = (input.matchingPool ?? [])
      .map((entry) => entry.trim())
      .filter((entry) => entry !== '')
    content = contentOf(prompt, { pool })
    answer = { value: (input.matchingAnswer ?? '').trim() }
  } else if (input.type === 'COMPLETION') {
    const { blankCount } = analyzeCompletionPrompt(prompt)
    content = contentOf(prompt, { blankCount })
    // 逐空作答按位置对应，不能过滤空值，宁可交给后端校验报错。
    answer = { values: (input.completionAnswers ?? []).map((value) => value.trim()) }
  } else if (input.type === 'ESSAY') {
    const minWords = Number(input.minWords)
    content = contentOf(prompt, Number.isInteger(minWords) && minWords > 0 ? { minWords } : {})
    // 写作与口语不自动判分，answer 以空对象占位，后端校验要求如此。
    answer = {}
  } else if (input.type === 'SPEAKING_PROMPT') {
    const bulletPoints = (input.bulletPoints ?? [])
      .map((point) => point.trim())
      .filter((point) => point !== '')
    content = contentOf(prompt, {
      ...(input.speakingPart ? { part: input.speakingPart as AdminQuestionContent['part'] } : {}),
      ...(bulletPoints.length > 0 ? { bulletPoints } : {}),
    })
    answer = {}
  } else {
    content = contentOf(prompt)
    answer = { value: input.shortAnswer.trim() }
  }

  const explanation = input.explanation.trim()
  return {
    type: input.type,
    content,
    answer,
    ...(explanation ? { explanation: { text: explanation } } : {}),
  }
}

/** 统一补齐 content 的必填数组字段，避免每种题型重复写空数组。 */
function contentOf(
  prompt: string,
  extra: Partial<AdminQuestionContent> = {},
): AdminQuestionContent {
  return { prompt, options: [], bulletPoints: [], pool: [], ...extra }
}

function padOptions(options: string[], minCount: number): string[] {
  if (options.length >= minCount) return [...options]
  return [...options, ...Array.from({ length: minCount - options.length }, () => '')]
}

/**
 * 把存档答案还原成选项标签：既接受 'A' 这类标签，也接受选项原文（旧数据）。
 * 识别不了返回空串，界面按「请选择正确答案」处理。
 */
function optionLabelOf(value: string, options: string[]): string {
  const trimmed = value.trim()
  if (!trimmed) return ''
  const labelIndex = ADMIN_OPTION_LABELS.indexOf(trimmed as (typeof ADMIN_OPTION_LABELS)[number])
  if (labelIndex >= 0 && labelIndex < options.length) return ADMIN_OPTION_LABELS[labelIndex]
  const matched = options.findIndex((option) => option.trim() === trimmed)
  return matched >= 0 ? (ADMIN_OPTION_LABELS[matched] ?? '') : ''
}

/**
 * 把后台保存的一道题还原成「添加/编辑题目」表单输入（T48 编辑回填）。
 * content/answer JSON 非法时返回 null，界面按「题目内容异常」处理，不猜测字段。
 */
export function questionToFormInput(question: AdminQuestionCreated): QuestionFormInput | null {
  const content = question.content
  const answer = question.answer ?? {}
  const prompt = questionPromptOf(content)
  if (prompt === null) return null
  const explanation =
    typeof question.explanation?.text === 'string' ? question.explanation.text : ''
  const options = content.options ?? []
  const answerValue = typeof answer.value === 'string' ? answer.value : ''
  const answerValues = Array.isArray(answer.values) ? answer.values : []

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
    const minOptions =
      question.type === 'MULTIPLE_ANSWER' ? ADMIN_MULTIPLE_MIN_OPTIONS : ADMIN_OPTION_MIN_COUNT
    const paddedOptions = padOptions(options, minOptions)
    if (question.type === 'SINGLE_CHOICE') {
      return {
        ...base,
        options: paddedOptions,
        correctOption: optionLabelOf(answerValue, paddedOptions),
      }
    }
    const labels = answerValues
      .map((value) => optionLabelOf(value, paddedOptions))
      .filter((label) => label !== '')
    return { ...base, options: paddedOptions, multipleAnswers: [...new Set(labels)] }
  }

  if (question.type === 'TRUE_FALSE_NOT_GIVEN') {
    const value = answerValue
    return {
      ...base,
      trueFalseAnswer: value === 'TRUE' || value === 'FALSE' || value === 'NOT GIVEN' ? value : '',
    }
  }

  if (question.type === 'YES_NO_NOT_GIVEN') {
    const value = answerValue
    return {
      ...base,
      yesNoAnswer: value === 'YES' || value === 'NO' || value === 'NOT GIVEN' ? value : '',
    }
  }

  if (question.type === 'MATCHING') {
    const matchingPool = padOptions(content.pool ?? [], ADMIN_MATCHING_POOL_MIN_COUNT)
    const poolKeys = new Set(
      matchingPool.filter((entry) => entry.trim() !== '').map((entry) => matchingPoolKey(entry)),
    )
    const normalizedValue = answerValue.trim().toLowerCase()
    return {
      ...base,
      matchingPool,
      matchingAnswer: poolKeys.has(normalizedValue) ? normalizedValue : '',
    }
  }

  if (question.type === 'COMPLETION') {
    const { blankCount } = analyzeCompletionPrompt(prompt)
    const completionAnswers = Array.from(
      { length: Math.max(1, blankCount) },
      (_, index) => answerValues[index] ?? '',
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
    const rawPart = content.part
    const speakingPart =
      rawPart === 'PART1' || rawPart === 'PART2' || rawPart === 'PART3' ? rawPart : ''
    return { ...base, speakingPart, bulletPoints: [...(content.bulletPoints ?? [])] }
  }

  return { ...base, shortAnswer: answerValue }
}
