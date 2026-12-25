import type { PracticeDrillLastResult, PracticeSkill, QuestionSetSummary } from '../api/practice'
import { EMPTY_PLACEHOLDER, formatDateTime } from '../utils/format'

/** 题型精练（T43）文案、模式与筛选映射的唯一来源。 */
export type DrillMode = 'sequential' | 'type' | 'scene'

export interface DrillModeOption {
  value: DrillMode
  label: string
}

export const DRILL_MODES: readonly DrillModeOption[] = [
  { value: 'sequential', label: '顺序练习' },
  { value: 'type', label: '题型练习' },
  { value: 'scene', label: '场景练习' },
]

/** 只暴露契约支持的三个筛选值；进行中的题组归到「练过」展示。 */
export type DrillStatusFilter = 'ALL' | 'NOT_STARTED' | 'COMPLETED'

export interface DrillStatusOption {
  value: DrillStatusFilter
  label: string
  summaryLabel: string
}

export const DRILL_STATUS_OPTIONS: readonly DrillStatusOption[] = [
  { value: 'ALL', label: '全部', summaryLabel: '全部练习' },
  { value: 'NOT_STARTED', label: '未练习', summaryLabel: '未练习' },
  { value: 'COMPLETED', label: '练过', summaryLabel: '练过' },
]

export const DRILL_SKILLS: readonly PracticeSkill[] = [
  'LISTENING',
  'READING',
  'WRITING',
  'SPEAKING',
]

export const DRILL_SKILL_LABELS: Record<PracticeSkill, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const DRILL_SKILL_ICONS: Record<PracticeSkill, string> = {
  LISTENING: '🎧',
  READING: '📖',
  WRITING: '✍️',
  SPEAKING: '🗣️',
}

export const DRILL_TEXT = {
  eyebrow: '岸上雅思 · 题型精练',
  pageTitle: '题型精练',
  pageSubtitle: '按题型或场景挑一组来练，做完能看到每次成绩',
  allSources: '全部',
  sourceFilterLabel: '题源',
  sceneFilterLabel: '场景',
  typeFilterLabel: '题型',
  statusFilterLabel: '练习状态',
  independentGroup: '独立题组',
  summaryPrefix: '为您筛选：',
  totalSuffix: '条',
  loading: '正在加载题组…',
  retry: '重新加载',
  empty: '这个筛选下还没有题组，换个条件试试',
  columnSet: '题组',
  columnScene: '场景',
  columnAttempts: '练习记录',
  columnLastResult: '上次成绩',
  columnActions: '操作',
  startAction: '答题',
  continueAction: '继续作答',
  detailAction: '详解',
  inProgressResult: '进行中',
  inProgressAttempts: '有进行中的练习',
  attemptsUnit: '次',
  attemptsPrefix: '练过 ',
  recentPrefix: ' · 最近 ',
  answerPrefix: '答对 ',
  pendingResult: '待评分',
  fallbackTitle: '未命名题组',
} as const

export function drillSkillLabel(value: string): string {
  return DRILL_SKILL_LABELS[value as PracticeSkill] ?? value
}

export function drillModeLabel(value: DrillMode): string {
  return DRILL_MODES.find((item) => item.value === value)?.label ?? ''
}

export function drillStatusSummaryLabel(value: DrillStatusFilter): string {
  return DRILL_STATUS_OPTIONS.find((item) => item.value === value)?.summaryLabel ?? ''
}

/** 分组标题：有题源与测试标签时拼成「题源 · Test 1」，否则用「独立题组」。 */
export function drillGroupTitle(set: QuestionSetSummary): string {
  const source = set.sourceLabel?.trim() ?? ''
  const testLabel = set.paperTestLabel?.trim() ?? ''
  if (source && testLabel) return `${source} · ${testLabel}`
  if (source) return source
  if (testLabel) return testLabel
  return DRILL_TEXT.independentGroup
}

export function drillGroupKey(set: QuestionSetSummary): string {
  return `${set.sourceLabel?.trim() ?? ''}|${set.paperTestLabel?.trim() ?? ''}`
}

export function drillRowTitle(set: QuestionSetSummary): string {
  const title = set.title.trim() || DRILL_TEXT.fallbackTitle
  const partLabel = set.partLabel?.trim() ?? ''
  return partLabel ? `${partLabel} · ${title}` : title
}

/**
 * 组内排序键：把「Part 10」里的数字抽出来，整卷内的题组按 Part 1→4 顺序列出；
 * 没有 Part 编号的独立题组统一排到最后（999），再按标题排。
 */
export function drillPartOrder(set: QuestionSetSummary): number {
  const match = /(\d+)/.exec(set.partLabel ?? '')
  if (!match) return set.partLabel?.trim() ? 500 : 999
  return Number(match[1])
}

/** 题组列表排序：先按 Part 编号，同号再按标题，保证每次看到的是稳定顺序。 */
export function compareDrillSets(a: QuestionSetSummary, b: QuestionSetSummary): number {
  const diff = drillPartOrder(a) - drillPartOrder(b)
  return diff !== 0 ? diff : a.title.localeCompare(b.title, 'zh-Hans-CN')
}

export function drillAttemptsText(
  source: QuestionSetSummary | number | undefined,
  lastSubmittedAt?: string | null,
): string {
  const attempts = typeof source === 'number' ? source : source?.attempts
  const submittedAt = typeof source === 'number' ? lastSubmittedAt : source?.lastResult?.submittedAt
  const count = typeof attempts === 'number' && attempts > 0 ? attempts : 0
  if (count === 0) {
    if (typeof source !== 'number' && source?.inProgressSessionId) {
      return DRILL_TEXT.inProgressAttempts
    }
    return EMPTY_PLACEHOLDER
  }
  const recent = submittedAt ? `${DRILL_TEXT.recentPrefix}${formatDateTime(submittedAt)}` : ''
  return `${DRILL_TEXT.attemptsPrefix}${count} ${DRILL_TEXT.attemptsUnit}${recent}`
}

export function drillLastResultText(set: QuestionSetSummary): string {
  const lastResult: PracticeDrillLastResult | null | undefined = set.lastResult
  if (lastResult) {
    const percentText =
      lastResult.percent === null ? DRILL_TEXT.pendingResult : `${lastResult.percent}%`
    return `${lastResult.correct} / ${lastResult.total} · ${percentText}`
  }
  if (set.inProgressSessionId) return DRILL_TEXT.inProgressResult
  return EMPTY_PLACEHOLDER
}
