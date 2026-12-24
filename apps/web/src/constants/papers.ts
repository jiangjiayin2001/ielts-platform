import type { ExamModule, PaperLicenseStatus, PaperQuestionType, PaperSkill } from '../api/types'

/** 试卷与机考共用中文标签、顺序与文案；模板不直接散落枚举与魔法值。 */
export const PAPER_SKILLS: readonly PaperSkill[] = ['LISTENING', 'READING', 'WRITING', 'SPEAKING']

export const PAPER_SKILL_LABELS: Record<PaperSkill, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const EXAM_MODULES: readonly ExamModule[] = ['ACADEMIC', 'GENERAL_TRAINING']

export const EXAM_MODULE_LABELS: Record<ExamModule, string> = {
  ACADEMIC: 'A 类',
  GENERAL_TRAINING: 'G 类',
}

export const PAPER_LICENSE_STATUSES: readonly PaperLicenseStatus[] = [
  'LICENSED',
  'INTERNAL',
  'UNRATED',
]

export const PAPER_LICENSE_STATUS_LABELS: Record<PaperLicenseStatus, string> = {
  LICENSED: '已授权',
  INTERNAL: '内部使用',
  UNRATED: '未标注',
}

export const PAPER_QUESTION_TYPES: readonly PaperQuestionType[] = [
  'SINGLE_CHOICE',
  'MULTIPLE_ANSWER',
  'TRUE_FALSE_NOT_GIVEN',
  'YES_NO_NOT_GIVEN',
  'MATCHING',
  'COMPLETION',
  'SHORT_ANSWER',
  'ESSAY',
  'SPEAKING_PROMPT',
]

export const PAPER_QUESTION_TYPE_LABELS: Record<PaperQuestionType, string> = {
  SINGLE_CHOICE: '单选题',
  MULTIPLE_ANSWER: '多选题',
  TRUE_FALSE_NOT_GIVEN: '判断题',
  YES_NO_NOT_GIVEN: '是非题',
  MATCHING: '匹配题',
  COMPLETION: '填空题',
  SHORT_ANSWER: '简答题',
  ESSAY: '写作题',
  SPEAKING_PROMPT: '口语题',
}

export const PAPER_JUDGEMENT_LABELS: Record<string, string> = {
  TRUE: '正确',
  FALSE: '错误',
  'NOT GIVEN': '未提及',
  YES: '是',
  NO: '否',
}

export const PAPER_OPTION_LABELS = ['A', 'B', 'C', 'D', 'E', 'F'] as const

export const PAPER_EXAM_TEXT = {
  brand: '岸上雅思',
  brandEnglish: 'Ashore',
  centerTitle: '真题模拟',
  centerSubtitle: '按整套卷做，和机考一致的节奏',
  allSkills: '全部',
  unlabeledSource: '未标注题源',
  singleSetsTitle: '单组练习',
  singleSetsHint: '想单独练一组？这里保留旧的零散套题列表',
  adminEmptyHint: '去管理端新建一套',
  studentEmptyHint: '更多整卷正在准备中，请稍后再来',
  emptyPrefix: '这一科还没有整卷，先去管理端建一套',
  listLoading: '正在加载整卷…',
  retry: '重试',
  start: '开始',
  continue: '继续',
  review: '再看一遍',
  submittedNotice: '已交卷',
  autoSubmittedNotice: '时间到，已自动交卷',
  saving: '正在保存…',
  saveFailed: '保存失败，正在重试',
  autoSavedPrefix: '已自动保存',
  timeSuffixHint: '建议一次听完',
  submitButton: '交卷',
  confirmSubmitTitle: (unanswered: number) =>
    unanswered > 0 ? `还有 ${unanswered} 题未作答，确定交卷？` : '确定交卷？',
  confirmSubmitDescription: '交卷后不能修改答案。',
  confirmSubmitOk: '确认交卷',
  confirmSubmitCancel: '继续答题',
  questionPrefix: '第',
  questionNumberSuffix: '题',
  markReview: '标记复查',
  markedReview: '已标记',
  prevQuestion: '上一题',
  nextQuestion: '下一题',
  passageTitle: '阅读材料',
  audioHint: '音频可重播，但建议一次听完再作答。',
  writingPromptTitle: '写作任务',
  speakingPromptTitle: '口语任务',
  essayWordCount: (count: number) => `已写 ${count} 词`,
  essayMinWords: (min: number) => `至少 ${min} 词`,
  maxWordsHint: (max: number) => `不超过 ${max} 个词`,
  pendingReview: '待评分',
  resultTitle: '整卷结果',
  scoreLabel: '得分',
  accuracyLabel: '正确率',
  bandLabel: '预估 Band',
  bandDisclaimer: '练习参考，非官方',
  yourAnswer: '你的答案',
  correctAnswer: '正确答案',
  explanation: '解析',
  unanswered: '未作答',
  backToCenter: '返回真题模拟',
  resultMissingSession: '缺少练习记录编号，请从真题模拟重新开始一套',
  resultNotFound: '没有找到这份整卷结果',
  loadingResult: '正在加载结果…',
  loadingDetail: '正在加载试卷…',
  detailNotFound: '这套试卷不存在或已被移除',
} as const

export function paperSkillLabel(value: string): string {
  return PAPER_SKILL_LABELS[value as PaperSkill] ?? value
}

export function examModuleLabel(value: string): string {
  return EXAM_MODULE_LABELS[value as ExamModule] ?? value
}

export function paperLicenseStatusLabel(value: string): string {
  return PAPER_LICENSE_STATUS_LABELS[value as PaperLicenseStatus] ?? value
}

export function paperQuestionTypeLabel(value: string): string {
  return PAPER_QUESTION_TYPE_LABELS[value as PaperQuestionType] ?? value
}

export function isPaperQuestionType(value: unknown): value is PaperQuestionType {
  return typeof value === 'string' && (PAPER_QUESTION_TYPES as readonly string[]).includes(value)
}

/** 秒 → 分钟，至少 1 分钟，用于「N 题 · M 分钟」。 */
export function formatDurationMinutes(seconds: number): number {
  if (!Number.isFinite(seconds) || seconds <= 0) return 1
  return Math.max(1, Math.round(seconds / 60))
}

/** 机考倒计时统一 mm:ss；超过 1 小时用 h:mm:ss。 */
export function formatExamCountdown(seconds: number): string {
  const total = Math.max(0, Math.floor(Number.isFinite(seconds) ? seconds : 0))
  const hours = Math.floor(total / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const remainder = total % 60
  const mm = String(minutes).padStart(2, '0')
  const ss = String(remainder).padStart(2, '0')
  return hours > 0 ? `${hours}:${mm}:${ss}` : `${mm}:${ss}`
}

/** 匹配题选项池的 key：首个 '.' 前的小写片段；无 '.' 时取整条。 */
export function matchingPoolKey(entry: string): string {
  const trimmed = entry.trim()
  if (!trimmed) return ''
  const dot = trimmed.indexOf('.')
  const head = dot >= 0 ? trimmed.slice(0, dot) : trimmed
  return head.trim().toLowerCase()
}

/** 整卷练习记录是否可识别为整卷（后端 DTO 暂无显式类型字段，兼容可选标记）。 */
export function isPaperHistoryRecord(item: {
  recordKind?: 'PAPER' | 'QUESTION_SET' | string | null
  paperId?: string | null
}): boolean {
  if (item.recordKind === 'PAPER') return true
  if (item.recordKind === 'QUESTION_SET') return false
  return typeof item.paperId === 'string' && item.paperId !== ''
}

export function formatPaperAnswer(value: string | string[] | null | undefined): string {
  if (value === null || value === undefined) return ''
  if (Array.isArray(value)) {
    return value
      .map((entry) => entry.trim())
      .filter((entry) => entry !== '')
      .join(' / ')
  }
  return value.trim()
}
