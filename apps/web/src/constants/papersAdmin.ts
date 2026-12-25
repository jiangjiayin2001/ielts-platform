import type { ExamModule, PaperLicenseStatus, PaperSkill } from '../api/types'

export interface AdminPaperFormValue {
  title: string
  module: ExamModule
  licenseStatus: PaperLicenseStatus
  sourceLabel: string
  description: string
}

/** 管理员试卷管理的中文文案、限额与默认值，组件中不散落魔法数。 */
export const ADMIN_PAPER_LIMIT_OPTIONS = [20, 50, 100] as const
export const DEFAULT_ADMIN_PAPER_LIMIT = 20
export const ADMIN_PAPER_SEARCH_DEBOUNCE_MS = 400
export const ADMIN_PAPER_TITLE_MAX_LENGTH = 200
export const ADMIN_PAPER_SOURCE_MAX_LENGTH = 120
export const ADMIN_PAPER_DESCRIPTION_MAX_LENGTH = 500
export const ADMIN_PAPER_KEYWORD_MAX_LENGTH = 100
export const ADMIN_PART_TITLE_MAX_LENGTH = 200
export const ADMIN_PART_LABEL_MAX_LENGTH = 32
export const ADMIN_PART_INSTRUCTIONS_MAX_LENGTH = 1000
export const ADMIN_PART_AUDIO_URL_MAX_LENGTH = 512
export const ADMIN_PART_DURATION_MAX_SECONDS = 86400
export const ADMIN_PART_NUMBER_MAX = 40
export const ADMIN_PART_QUESTIONS_MAX = 200
export const ADMIN_QUESTION_EXPLANATION_MAX_LENGTH = 2000
export const ADMIN_QUESTION_PROMPT_MAX_LENGTH = 2000

export const ADMIN_PAPER_SKILLS: readonly PaperSkill[] = [
  'LISTENING',
  'READING',
  'WRITING',
  'SPEAKING',
]

export const ADMIN_PAPER_SKILL_LABELS: Record<PaperSkill, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const ADMIN_PAPER_MODULES: readonly ExamModule[] = ['ACADEMIC', 'GENERAL_TRAINING']

export const ADMIN_PAPER_MODULE_LABELS: Record<ExamModule, string> = {
  ACADEMIC: 'A 类',
  GENERAL_TRAINING: 'G 类',
}

export const ADMIN_PAPER_LICENSE_STATUSES: readonly PaperLicenseStatus[] = [
  'UNRATED',
  'LICENSED',
  'INTERNAL',
]

export const ADMIN_PAPER_LICENSE_STATUS_LABELS: Record<PaperLicenseStatus, string> = {
  UNRATED: '未标注',
  LICENSED: '已授权',
  INTERNAL: '内部使用',
}

export const ADMIN_PAPER_TEXT = {
  pageTitle: '试卷管理',
  pageSubtitle: '按整套卷组织听说读写题目，供学员进行真题模拟。',
  backToList: '← 返回试卷列表',
  createButton: '新建试卷',
  editButton: '编辑',
  deleteButton: '删除',
  detailButton: '详情',
  loading: '正在加载试卷…',
  empty: '还没有试卷，点右上角新建一套',
  retry: '重试',
  createdNotice: '已创建试卷，去添加 Part',
  goAddParts: '去添加 Part',
  updatedNotice: '已保存试卷信息',
  deletedNotice: '已删除该试卷',
  hasSessionsMessage: '这套卷已有学员作答记录，不能删除',
  detailEyebrow: '试卷详情',
  detailNotFound: '这套试卷不存在，可能已被删除',
  detailInvalidId: '链接不完整，请从试卷列表重新进入',
  partsTitle: 'Part 列表',
  partsEmpty: '这套卷还没有 Part，点击「添加 Part」开始组卷。',
  addPartButton: '添加 Part',
  addPartSuccess: '已添加 Part',
  addPartConflict: 'Part 顺序或题号与已有题目冲突，已为你刷新最新数据',
  sourceUnlabeled: '未标注题源',
  questionCountSuffix: '题',
  filterAll: '全部',
  moduleLabel: '模块',
  skillLabel: '技能',
  sourceLabel: '题源',
  keywordLabel: '关键词',
  keywordPlaceholder: '搜索试卷标题',
  sourcePlaceholder: '搜索题源，例如自编模拟卷',
  createDialogTitle: '新建试卷',
  createDialogDescription: '创建后可在详情页逐个添加 Part 与题目。',
  editDialogTitle: '编辑试卷',
  editDialogDescription: '修改试卷的基础信息与题源标注。',
  formTitle: '标题',
  formTitlePlaceholder: '例如：剑桥雅思 19 Test 1',
  formSource: '题源（可选）',
  formSourcePlaceholder: '例如：自编模拟卷 1',
  formModule: '模块',
  formModulePlaceholder: '请选择模块',
  formLicense: '许可状态',
  formDescription: '说明（可选）',
  formDescriptionPlaceholder: '补充这套卷的适用范围或使用说明',
  formSubmitCreate: '确认创建',
  formSubmitEdit: '保存修改',
  formCancel: '取消',
  titleRequired: '请填写试卷标题',
  titleTooLong: '标题不能超过 200 个字',
  sourceTooLong: '题源不能超过 120 个字',
  descriptionTooLong: '说明不能超过 500 个字',
  moduleRequired: '请选择试卷模块',
  confirmDeleteTitle: '确定删除这套试卷？',
  confirmDeleteDescription: '删除后不可恢复。',
  confirmDeleteOk: '确认删除',
  confirmDeleteCancel: '取消',
  batchButton: '新建 Part',
  batchPartDialogTitle: '添加 Part',
  batchPartDialogDescription: '填写 Part 基本信息并录入题目；支持单个录入或批量粘贴 JSON。',
  partSkill: '技能',
  partSkillPlaceholder: '请选择技能',
  partOrder: 'Part 顺序',
  partLabel: 'Part 标注（可选）',
  partLabelPlaceholder: '例如：Part 1',
  partTitle: 'Part 标题',
  partTitlePlaceholder: '例如：Reading Passage 1',
  partLevel: '等级',
  partInstructions: '说明（可选）',
  partInstructionsPlaceholder: '给学员看的答题说明',
  partPassageText: '阅读原文（可选）',
  partPassageTextPlaceholder: '阅读类 Part 的原文内容',
  partAudioUrl: '听力音频（上传文件）',
  partAudioUrlPlaceholder: '例如 /audio/listening-part1.wav',
  partDuration: '时长（秒，可选）',
  partDurationPlaceholder: '例如 1200',
  partLabelTooLong: 'Part 标注不能超过 32 个字',
  partInstructionsTooLong: '说明不能超过 1000 个字',
  partAudioTooLong: '音频地址不能超过 512 个字符',
  partDurationInvalid: '时长需为 0–86400 秒之间的整数',
  partOrderInvalid: 'Part 顺序需为不小于 1 的整数',
  partTitleRequired: '请填写 Part 标题',
  partTitleTooLong: 'Part 标题不能超过 200 个字',
  questionEntryMode: '题目录入方式',
  modeSingle: '单个题目表单',
  modeBatch: '批量粘贴 JSON',
  questionNumber: '题号',
  questionType: '题型',
  questionPrompt: '题干',
  questionPromptPlaceholder: '请输入题干',
  questionOptions: '选项',
  questionAddOption: '添加选项',
  questionRemoveOption: '删除',
  questionCorrectOption: '正确选项',
  questionCorrectOptions: '正确选项（多选）',
  questionTrueFalse: '正确答案',
  questionMatchingPool: '匹配选项池（每行一项，例如 A. 选项内容）',
  questionMatchingAnswer: '正确匹配项',
  questionBlankCount: '空数',
  questionCompletionAnswers: '各空正确答案',
  questionShortAnswer: '正确答案',
  questionEssayMinWords: '最少词数（可选）',
  questionSpeakingPart: '口语部分（可选）',
  questionSpeakingPartNone: '不指定',
  questionBulletPoints: '回答要点（可选，最多 5 条）',
  questionBulletAdd: '添加一条要点',
  questionGroupKey: '题组 key（可选）',
  questionGroupTitle: '题组标题（可选）',
  questionGroupInstructions: '题组说明（可选）',
  questionSharedText: '题组共用文本（可选）',
  questionImageUrl: '配图地址（可选）',
  questionExplanation: '解析（可选）',
  questionAddToList: '添加到题目列表',
  questionAdded: '已添加到题目列表',
  questionListTitle: '已添加的题目',
  questionListEmpty: '还没有添加题目',
  questionRemove: '移除',
  questionNumberDuplicate: '题号不能与已添加题目重复',
  batchPlaceholder:
    '粘贴整个 questions 数组，例如：[{"number":1,"type":"SINGLE_CHOICE","content":"{...}","answer":"{...}"}]',
  batchValidateOk: '校验通过',
  batchValidateFailed: '校验未通过，请修正以下问题后再提交',
  batchGeneralPrefix: '整体问题：',
  batchRowPrefix: (row: number) => `第 ${row} 行`,
  batchNumberLabel: (value: number | null) => (value === null ? '题号未知' : `题号 ${value}`),
  submitPart: '提交 Part',
  atLeastOneQuestion: '请至少添加 1 道题目',
  questionPromptRequired: '请填写题干',
  questionOptionsMissing: '选项数量不足或存在空选项',
  questionAnswerRequired: '请选择或填写正确答案',
  questionImageUrlTooLong: '配图地址不能超过 512 个字符',
  questionExplanationTooLong: '解析不能超过 2000 个字',
  questionNumberInvalid: '题号需为 1–40 的整数',
  unknownLabel: '未知',
} as const

export function adminPaperSkillLabel(value: string): string {
  return ADMIN_PAPER_SKILL_LABELS[value as PaperSkill] ?? ADMIN_PAPER_TEXT.unknownLabel
}

export function adminPaperModuleLabel(value: string): string {
  return ADMIN_PAPER_MODULE_LABELS[value as ExamModule] ?? ADMIN_PAPER_TEXT.unknownLabel
}

export function adminPaperLicenseStatusLabel(value: string): string {
  return (
    ADMIN_PAPER_LICENSE_STATUS_LABELS[value as PaperLicenseStatus] ?? ADMIN_PAPER_TEXT.unknownLabel
  )
}
