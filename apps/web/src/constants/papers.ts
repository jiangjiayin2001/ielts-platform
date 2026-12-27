import type {
  ExamModule,
  PaperLicenseStatus,
  PaperQuestionType,
  PaperSkill,
  PaperSkillSummary,
} from '../api/types'
import { EMPTY_PLACEHOLDER } from '../utils/format'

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

/** 结果页回看用：中文在前、英文原文放在括号里，方便备考对照。 */
export const PAPER_RESULT_JUDGEMENT_LABELS: Record<string, string> = {
  TRUE: '正确（TRUE）',
  FALSE: '错误（FALSE）',
  'NOT GIVEN': '未提及（NOT GIVEN）',
  YES: '是（YES）',
  NO: '否（NO）',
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
  prevPart: '上一部分',
  nextPart: '下一部分',
  partIndicator: (index: number, total: number) => `第 ${index} / ${total} 部分`,
  lastPartHint: '已是最后一部分，检查后可交卷',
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
  resultNoAttempt: '这套试卷还没有作答记录',
  resultNoAttemptHint: '先做一遍，交卷后这里会保留你的成绩和逐题解析。',
  startThisPaper: '开始这套练习',
  resultNotFound: '这次作答记录已不存在，可能已被清空，重新做一套即可',
  loadingResult: '正在加载结果…',
  loadingDetail: '正在加载试卷…',
  detailNotFound: '这套试卷不存在或已被移除',
  hintBar: '整套按真实考试时长计时，中途可暂停；交卷后进入详解',
  reload: '重新加载',
  emptyNoPapers: '题库还没有上架的试卷，请联系管理员',
  columnExam: '试卷',
  columnQuestionCount: '题量',
  columnLastResult: '上次成绩',
  columnStatus: '状态',
  columnAction: '操作',
  statusNotStarted: '未开始',
  statusInProgress: '进行中',
  statusCompleted: '已完成',
  continueAction: '继续答题',
  retryAction: '再练一次',
  startAction: '开始练习',
  reviewAction: '查看解析',
  countSummary: (attempts: number) => `已练 ${attempts} 次`,
  recentBandSummary: (band: string) => `最近 ${band}`,
  recentPercentSummary: (percent: number) => `最近 ${percent}%`,
  groupQuestionPrefix: '共 ',
  groupQuestionSuffix: ' 题',
  viewResultPrefix: '查看成绩',
  pause: '暂停',
  resume: '继续作答',
  quit: '退出',
  help: '帮助',
  helpTitle: '机考界面说明',
  fontDecrease: '缩小字体',
  fontIncrease: '放大字体',
  timeLowWarning: '剩余时间不足 5 分钟',
  timeCriticalWarning: '剩余时间不足 1 分钟，请尽快作答',
  pausedOverlay: '已暂停，点击继续作答',
  audioTogglePlay: '播放',
  audioTogglePause: '暂停',
  audioLoadFailed: '音频加载失败，请检查网络',
  audioProgressLabel: '音频播放进度',
  audioSpeedLabel: '播放倍速',
  notesButton: (count: number) => `笔记 (${count})`,
  notesTitle: '我的笔记',
  notesEmpty: '还没有笔记，在文章里选中文字后点「笔记」就能记下来',
  notesClearAll: '清空全部',
  notesClearConfirm: '确认清空',
  notesDelete: '删除',
  highlightButton: '高亮',
  noteButton: '笔记',
  cancelAction: '取消',
  notePlaceholder: '写点笔记（最多 200 字）',
  noteSave: '保存笔记',
  highlightToolbarLabel: '划词工具',
  materialTab: '材料',
  questionsTab: '题目',
  showAnswers: '显示答案',
  hideAnswers: '隐藏答案',
  retryPractice: '再练一遍',
  taskLabel: (index: number) => `Task ${index + 1}`,
  questionRangeLabel: (from: number, to: number) =>
    from === to ? `Questions ${from}` : `Questions ${from}–${to}`,
  wordCountLabel: (count: number) => `Word count: ${count}`,
  wordsToGo: (remaining: number) => `还差 ${remaining} 词`,
  submitTask: '提交本题',
  writingAnswerLabel: '你的作文',
  writingImageAlt: '写作题目配图',
  closeImage: '关闭图片',
  reviewToggle: 'Review',
  reviewToggleLabel: '标记当前题待回看',
  legendCorrect: '正确',
  legendWrong: '错误',
  legendUnanswered: '未答',
  legendPending: '待评分',
  questionTypePrefix: '题型：',
  resultCardPromptMissing: '本题题干请参考原卷材料',
  listeningReplay: '重听本段',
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

/** 把判断题/是非题英文答案转成中文并保留英文原文；其他答案原样返回。 */
export function formatPaperAnswerDisplay(value: string | string[] | null | undefined): string {
  if (value === null || value === undefined) return ''
  if (Array.isArray(value)) {
    return value
      .map((entry) => formatPaperAnswerDisplay(entry))
      .filter((entry) => entry !== '')
      .join(' / ')
  }
  const text = value.trim()
  if (!text) return ''
  return PAPER_RESULT_JUDGEMENT_LABELS[text] ?? text
}

export type PaperSkillProgressStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED'

/** 分科技能状态：进行中优先于已完成；有历史成绩但无进行中算已完成。 */
export function paperSkillProgressStatus(summary: PaperSkillSummary): PaperSkillProgressStatus {
  if (summary.inProgressSessionId) return 'IN_PROGRESS'
  if (summary.lastResult || (summary.attempts ?? 0) > 0) return 'COMPLETED'
  return 'NOT_STARTED'
}

export function paperSkillProgressLabel(status: PaperSkillProgressStatus): string {
  if (status === 'IN_PROGRESS') return PAPER_EXAM_TEXT.statusInProgress
  if (status === 'COMPLETED') return PAPER_EXAM_TEXT.statusCompleted
  return PAPER_EXAM_TEXT.statusNotStarted
}

/** 上次成绩展示：答对 6/40 · 正确率 15% · 预估 Band 3；没做过给占位符。 */
export function formatPaperSkillLastResult(summary: PaperSkillSummary): string {
  const lastResult = summary.lastResult
  if (!lastResult) return EMPTY_PLACEHOLDER
  // 写作/口语没有客观判分，percent 恒为 null，此时不该显示「答对 0/2」这种假成绩。
  if (lastResult.percent === null || lastResult.percent === undefined) {
    return `待评分 ${lastResult.total} 题`
  }
  const parts = [`答对 ${lastResult.correct}/${lastResult.total}`, `正确率 ${lastResult.percent}%`]
  if (lastResult.band !== null && lastResult.band !== undefined) {
    parts.push(`预估 Band ${lastResult.band}`)
  }
  return parts.join(' · ')
}

/** 从试卷标题里取「Test 1」这类测试标签，取不到时退回模块名。 */
export function paperTestLabel(paper: { title: string; module: ExamModule }): string {
  const matched = /Test\s*\d+/i.exec(paper.title)
  if (matched) return matched[0].replace(/\s+/g, ' ')
  return examModuleLabel(paper.module)
}
