import type { PracticeQuestion } from '../api/practice'
import { formatPromptBlanks } from '../utils/promptBlanks'

/** 练习页文案与显示映射的唯一来源，禁止在组件里散落中文字面量与魔法值。 */
export const PRACTICE_SKILL_LABELS: Record<string, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

/** 练习列表的技能图标（纯文本符号，避免引入图标依赖）。 */
export const PRACTICE_SKILL_ICONS: Record<string, string> = {
  LISTENING: '🎧',
  READING: '📖',
  WRITING: '✍️',
  SPEAKING: '🗣️',
}

export const PRACTICE_QUESTION_TYPE_LABELS: Record<string, string> = {
  SINGLE_CHOICE: '单选题',
  MULTIPLE_ANSWER: '多选题',
  TRUE_FALSE_NOT_GIVEN: '判断题',
  YES_NO_NOT_GIVEN: '是/否/未给出',
  MATCHING: '匹配题',
  COMPLETION: '填空题',
  SHORT_ANSWER: '简答题',
  ESSAY: '写作题',
  SPEAKING_PROMPT: '口语题',
}

/** 口语 Part 标签（零基础用户也能看懂的中英对照）。 */
export const PRACTICE_SPEAKING_PART_LABELS: Record<string, string> = {
  PART1: 'Part 1（日常问答）',
  PART2: 'Part 2（话题陈述）',
  PART3: 'Part 3（深入讨论）',
}

/** 口语 Part 2 的纯前端练习计时按钮（不录音、不影响交卷）。 */
export const PRACTICE_SPEAKING_TIMERS = [
  { label: '准备 1 分钟', seconds: 60 },
  { label: '说 2 分钟', seconds: 120 },
] as const

export const PRACTICE_TEXT = {
  speakingNoRecordingHint: '不录音：请对着手机录音或自言自语练习',
  speakingAnswerLabel: '记下你的回答要点（不会录音）',
  speakingAnswerPlaceholder: '写下你打算说的要点，方便自己复习',
  essayAnswerLabel: '你的作文',
  essayAnswerPlaceholder: '在这里写你的作文，建议用英文分段书写',
  essayWords: (count: number) => `已写 ${count} 词`,
  essayMinWords: (min: number) => `至少 ${min} 词`,
  essayBelowMin: (min: number, count: number) =>
    `还没到 ${min} 词（当前 ${count} 词），可以继续写，也可以直接交卷`,
  essayShortHint: '作文不会自动判分，交卷后显示为待评分',
  pendingReview: '待评分',
  gradableSummary: (gradable: number, total: number) =>
    gradable === total ? `可判分 ${gradable} 题` : `可判分 ${gradable} / 共 ${total} 题`,
  noAutoScore: '不自动评分',
  elapsedTimer: (text: string) => `已用 ${text}`,
  answerSheetAction: '答题卡',
  submitAction: '交卷',
  exitAction: '退出',
  exitConfirm: '退出后本次作答不会保存，确定退出？',
  submitConfirm: (unanswered: number) =>
    unanswered > 0 ? `还有 ${unanswered} 题未作答，确定交卷？` : '确定交卷？',
  resultScore: (correct: number, gradable: number, percentText: string) =>
    `得分 ${correct}/${gradable} · 正确率 ${percentText}`,
  resultPending: (count: number) => `待评分 ${count} 题`,
  retryAction: '再练一次',
  backToListAction: '返回精练列表',
} as const

/** 统计英文词数：按空白分词，空文本为 0。 */
export function countEnglishWords(text: string): number {
  const trimmed = text.trim()
  return trimmed ? trimmed.split(/\s+/).length : 0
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
  return formatPromptBlanks(resolved)
}
