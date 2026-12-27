import type { WritingReviewStatus, WritingTaskType } from '../api/types'
import { EMPTY_PLACEHOLDER } from '../utils/format'

/** 写作批改共用的中文标签、轮询参数与文案；模板不直接暴露状态码与字段名。 */
export const WRITING_TASK_TYPE_LABELS: Record<WritingTaskType, string> = {
  TASK1: 'Task 1 图表作文',
  TASK2: 'Task 2 议论文',
}

export const WRITING_STATUS_LABELS: Record<WritingReviewStatus, string> = {
  PENDING: '批改中',
  PROCESSING: '批改中',
  COMPLETED: '已完成',
  FAILED: '失败',
}

/** 四维名称兜底：报告本身已带中文 label，历史或对比数据缺 label 时使用这里。 */
export const WRITING_CRITERION_LABELS: Record<string, string> = {
  TASK_ACHIEVEMENT: '任务完成度',
  COHERENCE_COHESION: '连贯与衔接',
  LEXICAL_RESOURCE: '词汇丰富度',
  GRAMMATICAL_RANGE_ACCURACY: '语法多样性与准确性',
}

export const WRITING_REVIEW_TEXT = {
  disclaimer: '规则引擎预估，不等同雅思官方评分',
  disclaimerHint: '结果由确定性的规则引擎按词数、结构、连接词与常见错误推算，仅作练习参考。',
  minimumEssayWords: 30,
  revising: '正在批改…',
  pollingHint: '系统正在分析词数、段落、连接词与常见错误，页面会自动刷新结果。',
  pollStopped: '批改时间较长，可稍后刷新',
  refreshAction: '刷新查看',
  failedTitle: '这次批改没有成功完成',
  failedHint: '可以把作文重新贴到下方再提交一次，系统会生成新的一版批改。',
  resubmitAction: '重新提交',
  reviseTitle: '提交修订稿',
  reviseHint: '在原文基础上修改后提交，系统会生成新的一版批改，并和上一版做对比。',
  revisePlaceholder: '粘贴你的修订稿，至少 30 个英文单词',
  reviseAction: '提交修订稿',
  comparisonTitle: '与上一版对比',
  comparisonPending: '上一版还没有完成批改，暂时无法对比',
  overallLabel: '预估总分',
  wordCountLabel: (count: number) => `${count} 词`,
  versionLabel: (version: number) => `第 ${version} 版`,
  wordCountProgress: (count: number) => `已写 ${count} 词（至少 ${30} 词）`,
} as const

export function writingTaskTypeLabel(taskType: string): string {
  return WRITING_TASK_TYPE_LABELS[taskType as WritingTaskType] ?? taskType
}

export function writingStatusLabel(status: string): string {
  return WRITING_STATUS_LABELS[status as WritingReviewStatus] ?? status
}

export function writingCriterionLabel(criterion: string, fallback?: string): string {
  if (fallback && fallback.trim() !== '') return fallback
  return WRITING_CRITERION_LABELS[criterion] ?? criterion
}

/** 预估分统一保留一位小数；缺失时显示占位符。 */
export function formatEstimate(value?: number | null): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return EMPTY_PLACEHOLDER
  return value.toFixed(1)
}

/** 带正负号的分差展示：+0.5 / -0.5 / 0.0。 */
export function formatSignedEstimate(value: number): string {
  if (!Number.isFinite(value)) return EMPTY_PLACEHOLDER
  const normalized = Math.round(value * 10) / 10
  if (normalized > 0) return `+${normalized.toFixed(1)}`
  if (normalized < 0) return normalized.toFixed(1)
  return '0.0'
}
