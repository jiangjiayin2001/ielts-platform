import type { PaperSkill } from '../api/types'
import { PAPER_SKILLS, paperSkillLabel } from './papers'

/** 学习目标与仪表盘展示常量；分数枚举与换算表集中在这里，模板不散落魔法值。 */

export const GOAL_SCORE_VALUES: readonly number[] = Array.from(
  { length: 19 },
  (_, index) => index * 0.5,
)

/** 每日可学时长的常用档位；仍允许用户选择 15–720 之间的任意整数。 */
export const DAILY_MINUTE_PRESETS: readonly number[] = [15, 30, 45, 60, 90, 120, 180]

export const DAILY_MINUTES_MIN = 15
export const DAILY_MINUTES_MAX = 720

export const GOAL_FIELD_META: readonly {
  key: 'targetOverall' | 'targetListening' | 'targetReading' | 'targetWriting' | 'targetSpeaking'
  label: string
}[] = [
  { key: 'targetOverall', label: '目标总分' },
  { key: 'targetListening', label: '听力目标分' },
  { key: 'targetReading', label: '阅读目标分' },
  { key: 'targetWriting', label: '写作目标分' },
  { key: 'targetSpeaking', label: '口语目标分' },
]

export const SKILL_GOAL_FIELDS: Record<
  PaperSkill,
  'targetListening' | 'targetReading' | 'targetWriting' | 'targetSpeaking'
> = {
  LISTENING: 'targetListening',
  READING: 'targetReading',
  WRITING: 'targetWriting',
  SPEAKING: 'targetSpeaking',
}

export const DASHBOARD_TEXT = {
  countdownEmpty: '设置目标后这里会显示考试倒计时',
  countdownLink: '去设置',
  countdownDays: (days: number) =>
    days >= 0 ? `距离考试还有 ${days} 天` : `考试日期已过去 ${Math.abs(days)} 天`,
  countdownLabel: '考试倒计时',
  noPaperBand: '还没有整卷成绩',
  noSkillScore: '还没有成绩',
  subjectiveNoScore: '主观题，无自动判分',
  noAccuracy: '还没有可判分的作答',
  notSet: '未设置',
  noDiff: '—',
  metTarget: '已达标',
  gapToTarget: (diff: number) => `还差 ${diff.toFixed(1)}`,
  tasksTitle: '今日任务',
  vocabTask: '背单词',
  vocabDetail: (reviewed: number, target: number) => `已背 ${reviewed} / ${target}`,
  vocabAction: '去背单词',
  practiceTask: '做一套题',
  practiceDetail: (answered: number) => `今日已作答 ${answered} 题`,
  practicePending: '今天还没做题',
  practiceAction: '去真题模拟',
  writingTask: '写作提交',
  writingDone: '今天已提交写作',
  writingPending: '今天还没提交写作',
  speakingTask: '口语提交',
  speakingDone: '今天已提交口语',
  speakingPending: '今天还没提交口语',
  practiceLink: '去练习',
  goalProgressTitle: '目标进度',
  overallGoalLabel: '总分目标',
  latestBandLabel: '最近一次整卷预估 Band',
  bandDisclaimer: '练习参考，非官方',
  goalTableSkill: '技能',
  goalTableTarget: '目标',
  goalTableRecent: '最近',
  goalTableDiff: '差值',
  skillStatsTitle: '四科统计',
  statAnswered: (count: number) => `作答 ${count} 题`,
  statSubmitted: (count: number) => (count > 0 ? `已提交 ${count} 套` : '还没提交过'),
  statAccuracy: (accuracy: number) => `正确率 ${Math.round(accuracy * 100)}%`,
  recentTitle: '最近记录',
  recentEmpty: '还没有练习记录',
  recentDrillTag: '题型精练',
  recentPending: '待评分',
  recentScore: (correct: number, total: number) => `${correct} / ${total} 题`,
  overallTitle: '学习总览',
  papersCompleted: (count: number) => `已完成整卷 ${count} 套`,
  totalAnswered: (count: number) => `累计作答 ${count} 题`,
  correctRate: (rate: number | null) =>
    rate === null ? '还没有可判分的作答' : `可判分题目正确率 ${Math.round(rate * 100)}%`,
  unavailable: '暂时取不到数据，可稍后刷新',
  retry: '重试',
  loading: '加载中…',
  accountTitle: '我的账号',
} as const

export function formatGoalScore(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return DASHBOARD_TEXT.notSet
  return value.toFixed(1)
}

export function formatBand(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return DASHBOARD_TEXT.notSet
  return value.toFixed(1)
}

type BandCutoff = readonly [minRaw: number, band: number]

/** 与后端 EstimatedBandTable 保持同一口径：学术类阅读原始分（满分 40）换算。 */
const ACADEMIC_READING_CUTOFFS: readonly BandCutoff[] = [
  [39, 9.0],
  [37, 8.5],
  [35, 8.0],
  [33, 7.5],
  [30, 7.0],
  [27, 6.5],
  [23, 6.0],
  [20, 5.5],
  [15, 5.0],
  [13, 4.5],
  [10, 4.0],
  [8, 3.5],
  [6, 3.0],
  [4, 2.5],
  [3, 2.0],
  [2, 1.5],
  [1, 1.0],
  [0, 0.0],
]

const LISTENING_CUTOFFS: readonly BandCutoff[] = [
  [39, 9.0],
  [37, 8.5],
  [35, 8.0],
  [32, 7.5],
  [30, 7.0],
  [26, 6.5],
  [23, 6.0],
  [20, 5.5],
  [16, 5.0],
  [13, 4.5],
  [10, 4.0],
  [8, 3.5],
  [6, 3.0],
  [4, 2.5],
  [3, 2.0],
  [2, 1.5],
  [1, 1.0],
  [0, 0.0],
]

/** 练习用预估 Band，仅听力 / 阅读可自动估算，写作 / 口语返回 null。 */
export function estimateBand(
  skill: string,
  correctCount: number,
  totalCount: number,
): number | null {
  if (!Number.isFinite(correctCount) || !Number.isFinite(totalCount) || totalCount <= 0) {
    return null
  }
  const table =
    skill === 'READING'
      ? ACADEMIC_READING_CUTOFFS
      : skill === 'LISTENING'
        ? LISTENING_CUTOFFS
        : null
  if (!table) return null
  const scaled = Math.round((correctCount * 40) / totalCount)
  const clamped = Math.min(40, Math.max(0, scaled))
  for (const [minRaw, band] of table) {
    if (clamped >= minRaw) return band
  }
  return 0
}

export function fullSkillLabel(skill: string): string {
  return paperSkillLabel(skill)
}

/** 固定四科顺序（与仪表盘契约一致）。 */
export const DASHBOARD_SKILL_ORDER: readonly PaperSkill[] = PAPER_SKILLS
