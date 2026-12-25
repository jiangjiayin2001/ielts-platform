import type {
  AdminPracticeLevel,
  AdminPracticeLicenseStatus,
  AdminPracticeQuestionType,
  AdminPracticeSkill,
  AdminYesNoValue,
  AdminTrueFalseValue,
} from '../api/types'
import { PAGE_SIZE_OPTIONS } from './admin'

/** 管理员题库页的中文标签、选项常量与文案，组件模板中不得散落枚举字面量。 */

export const ADMIN_SKILLS: readonly AdminPracticeSkill[] = [
  'LISTENING',
  'READING',
  'WRITING',
  'SPEAKING',
]

export const ADMIN_LEVELS: readonly AdminPracticeLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2']

export const ADMIN_LICENSE_STATUSES: readonly AdminPracticeLicenseStatus[] = [
  'UNRATED',
  'LICENSED',
  'INTERNAL',
]

export const ADMIN_QUESTION_TYPES: readonly AdminPracticeQuestionType[] = [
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

export const ADMIN_SPEAKING_PARTS = ['PART1', 'PART2', 'PART3'] as const

export const ADMIN_SPEAKING_PART_LABELS: Record<string, string> = {
  PART1: 'Part 1（日常问答）',
  PART2: 'Part 2（话题陈述）',
  PART3: 'Part 3（深入讨论）',
}

export const ADMIN_SKILL_LABELS: Record<AdminPracticeSkill, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const ADMIN_LEVEL_LABELS: Record<AdminPracticeLevel, string> = {
  A1: 'A1',
  A2: 'A2',
  B1: 'B1',
  B2: 'B2',
  C1: 'C1',
  C2: 'C2',
}

export const ADMIN_LICENSE_STATUS_LABELS: Record<AdminPracticeLicenseStatus, string> = {
  UNRATED: '未标注',
  LICENSED: '已授权',
  INTERNAL: '内部使用',
}

export const ADMIN_QUESTION_TYPE_LABELS: Record<AdminPracticeQuestionType, string> = {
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

export const ADMIN_TRUE_FALSE_OPTIONS: readonly AdminTrueFalseValue[] = [
  'TRUE',
  'FALSE',
  'NOT GIVEN',
]

export const ADMIN_TRUE_FALSE_LABELS: Record<AdminTrueFalseValue, string> = {
  TRUE: '正确',
  FALSE: '错误',
  'NOT GIVEN': '未提及',
}

export const ADMIN_YES_NO_OPTIONS: readonly AdminYesNoValue[] = ['YES', 'NO', 'NOT GIVEN']

export const ADMIN_YES_NO_LABELS: Record<AdminYesNoValue, string> = {
  YES: '是',
  NO: '否',
  'NOT GIVEN': '未给出',
}

export const ADMIN_MULTIPLE_MIN_OPTIONS = 3
export const ADMIN_MULTIPLE_MIN_ANSWERS = 2
export const ADMIN_MULTIPLE_MAX_ANSWERS = 4
export const ADMIN_COMPLETION_MAX_BLANKS = 20
export const ADMIN_MATCHING_POOL_MIN_COUNT = 2
export const ADMIN_MATCHING_POOL_MAX_COUNT = 40

export const ADMIN_OPTION_LABELS = ['A', 'B', 'C', 'D', 'E', 'F'] as const
export const ADMIN_OPTION_MIN_COUNT = 2
export const ADMIN_OPTION_MAX_COUNT = ADMIN_OPTION_LABELS.length

export const ADMIN_PRACTICE_LIMIT_OPTIONS = PAGE_SIZE_OPTIONS
export const DEFAULT_ADMIN_PRACTICE_LIMIT = 20
export const ADMIN_PRACTICE_SEARCH_DEBOUNCE_MS = 400
export const ADMIN_PRACTICE_TITLE_MAX_LENGTH = 120
export const ADMIN_PRACTICE_KEYWORD_MAX_LENGTH = 100
export const ADMIN_QUESTION_PROMPT_MAX_LENGTH = 2000
export const ADMIN_SHORT_ANSWER_MAX_LENGTH = 500
export const ADMIN_EXPLANATION_MAX_LENGTH = 2000
export const ADMIN_AUDIO_URL_MAX_LENGTH = 512
export const ADMIN_ESSAY_MIN_WORDS_MIN = 50
export const ADMIN_ESSAY_MIN_WORDS_MAX = 1000
export const ADMIN_BULLET_POINT_MAX_COUNT = 5
export const ADMIN_BULLET_POINT_MAX_LENGTH = 200

export const ADMIN_PRACTICE_TEXT = {
  pageTitle: '单组练习',
  pageSubtitle: '这里的题目会出现在学员的练习列表里。',
  backToAdminHome: '返回管理员首页',
  backToList: '← 返回题库列表',
  searchLabel: '搜索题目集',
  searchPlaceholder: '输入题目集标题',
  sizeLabel: '每页条数',
  createButton: '新建题目集',
  loading: '正在加载题库…',
  empty: '还没有题目集，点右上角新建一套',
  retry: '重试',
  view: '查看',
  createdNotice: '已创建，去添加题目',
  goAddQuestions: '去添加题目',
  detailEyebrow: '题目集详情',
  detailNotFoundMessage: '这套题目集不存在，可能已被删除',
  detailInvalidIdMessage: '链接不完整，请从题库列表重新进入',
  questionListTitle: '题目列表',
  questionEmpty: '这套题还没有题目，请在下方添加第一题。',
  addQuestionTitle: '添加题目',
  editQuestionTitle: (seq: number) => `编辑第 ${seq} 题`,
  editButton: '编辑',
  deleteButton: '删除',
  saveEdit: '保存修改',
  cancelEdit: '取消编辑',
  updatedNotice: (seq: number) => `已保存第 ${seq} 题`,
  deletedNotice: '题目已删除',
  deleteDialogTitle: '删除题目',
  deleteConfirmMessage: (seq: number) => `删除第 ${seq} 题后，后面的题号会自动前移，确定删除？`,
  deleteCancel: '取消',
  deleteConfirmButton: '确认删除',
  corruptPrompt: '题目内容异常',
  corruptEditDisabled: '暂不可编辑',
  formPromptLabel: '题干',
  formOptionsLabel: '选项内容',
  formCorrectOptionHint: '点左侧圆点，选出这题的正确答案',
  formCorrectOptionsHint: '勾选所有正确答案（至少 2 个，最多 4 个）',
  formAddOption: '添加选项',
  formRemoveOption: '删除',
  formCorrectLabel: '正确答案',
  formMatchingPoolLabel: '匹配选项列表',
  formMatchingPoolHint: '每行一个选项，格式如 A. 内容；答案请选择对应的编号',
  formMatchingPoolPlaceholder: '例如 A. feature one',
  formMatchingPoolAdd: '添加匹配选项',
  formMatchingPoolRemove: '删除',
  formMatchingAnswerPlaceholder: '请选择正确匹配项',
  formMatchingAnswerLabel: '正确匹配项',
  formCompletionHint: '在题干中用 {{1}}、{{2}} 等连续占位符表示空格，下方按空填写答案',
  formCompletionAnswerLabel: '各空的正确答案',
  completionBlankTooMany: '填空题最多支持 20 个空',
  formExplanationLabel: '解析（可选）',
  formSubmit: '添加题目',
  titleRequired: '请填写题目集标题',
  titleTooLong: '标题不能超过 120 个字',
  skillRequired: '请选择技能',
  levelRequired: '请选择等级',
  promptRequired: '请填写题干',
  promptTooLong: '题干不能超过 2000 个字',
  optionsRequired: '请至少填写两个不为空的选项内容',
  multiOptionsRequired: '多选题请至少填写三个不为空的选项内容',
  matchingPoolRequired: '请至少填写两个不为空的匹配选项',
  matchingPoolTooMany: '匹配选项最多 40 个',
  matchingPoolDuplicate: '匹配选项的编号（如 A.、B.）不能重复',
  optionTooLong: '选项内容不能超过 200 个字',
  correctOptionRequired: '请选择正确答案',
  multiAnswersRequired: '请选择至少两个正确答案（最多四个）',
  trueFalseRequired: '请选择正确答案',
  yesNoRequired: '请选择正确答案',
  matchingAnswerRequired: '请选择正确答案',
  completionPlaceholderRequired: '题干中请使用 {{1}}、{{2}} 等连续占位符表示空格',
  completionAnswerRequired: '请填写每个空的正确答案',
  shortAnswerRequired: '请填写正确答案',
  shortAnswerTooLong: '正确答案不能超过 500 字',
  explanationTooLong: '解析不能超过 2000 个字',
  audioUrlLabel: '听力音频地址（可选）',
  audioUrlPlaceholder: '例如 /audio/listening-sample.wav',
  audioUrlTooLong: '音频地址不能超过 512 个字符',
  audioUrlHint: '只填仓库内自制音频的相对地址，不在这里上传音频文件',
  essayMinWordsLabel: '最少词数（可选）',
  essayMinWordsPlaceholder: '例如 250（留空表示不提示）',
  essayMinWordsInvalid: '最少词数需为 50 到 1000 之间的整数',
  essayAnswerHint: '写作题不自动判分，学员交卷后标记为待评分',
  speakingPartLabel: '口语部分',
  speakingPartNone: '不指定',
  bulletPointsLabel: '回答要点（可选，最多 5 条）',
  bulletPointsAdd: '添加一条要点',
  bulletPointsRemove: '删除',
  bulletPointsPlaceholder: '例如：where you went',
  bulletPointsTooMany: '回答要点最多 5 条',
  bulletPointsInvalid: '回答要点不能为空，且每条不超过 200 个字',
  speakingAnswerHint: '口语题不录音、不自动判分，学员交卷后标记为待评分',
  corruptFormHint: '这套题里有内容异常的题目，暂时不能添加新题，请联系管理员处理。',
  unknownLabel: '未知',
} as const

export function adminSkillLabel(value: string): string {
  return ADMIN_SKILL_LABELS[value as AdminPracticeSkill] ?? ADMIN_PRACTICE_TEXT.unknownLabel
}

export function adminLevelLabel(value: string): string {
  return ADMIN_LEVEL_LABELS[value as AdminPracticeLevel] ?? ADMIN_PRACTICE_TEXT.unknownLabel
}

export function adminLicenseStatusLabel(value: string): string {
  return (
    ADMIN_LICENSE_STATUS_LABELS[value as AdminPracticeLicenseStatus] ??
    ADMIN_PRACTICE_TEXT.unknownLabel
  )
}

export function adminQuestionTypeLabel(value: string): string {
  return (
    ADMIN_QUESTION_TYPE_LABELS[value as AdminPracticeQuestionType] ??
    ADMIN_PRACTICE_TEXT.unknownLabel
  )
}
