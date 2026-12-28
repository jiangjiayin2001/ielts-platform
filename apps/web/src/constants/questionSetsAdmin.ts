import type {
  AdminPracticeLevel,
  AdminPracticeSkill,
  AdminQuestionSetDifficulty,
} from '../api/types'

/** 管理端题组管理（T43）文案、可选项与校验限制的唯一来源。 */
export const ADMIN_QUESTION_SET_SKILLS: readonly AdminPracticeSkill[] = [
  'LISTENING',
  'READING',
  'WRITING',
  'SPEAKING',
]

export const ADMIN_QUESTION_SET_SKILL_LABELS: Record<AdminPracticeSkill, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const ADMIN_QUESTION_SET_LEVELS: readonly AdminPracticeLevel[] = [
  'A1',
  'A2',
  'B1',
  'B2',
  'C1',
  'C2',
]

export const ADMIN_QUESTION_SET_LEVEL_LABELS: Record<AdminPracticeLevel, string> = {
  A1: 'A1',
  A2: 'A2',
  B1: 'B1',
  B2: 'B2',
  C1: 'C1',
  C2: 'C2',
}

export const ADMIN_QUESTION_SET_SCENES = [
  '日常生活',
  '旅游',
  '作业讨论',
  '人文社科',
  '自然科学',
  '社会研究',
  '求职',
  '住宿',
  '健康医疗',
  '建筑环境',
  '其他',
] as const

export const ADMIN_QUESTION_SET_DIFFICULTIES: readonly AdminQuestionSetDifficulty[] = [
  'EASY',
  'MEDIUM',
  'HARD',
]

export const ADMIN_QUESTION_SET_DIFFICULTY_LABELS: Record<AdminQuestionSetDifficulty, string> = {
  EASY: '简单',
  MEDIUM: '中等',
  HARD: '困难',
}

export const ADMIN_QUESTION_SET_DEFAULT_LIMIT = 50
export const ADMIN_QUESTION_SET_LIMIT_OPTIONS = [20, 50, 100] as const
export const ADMIN_QUESTION_SET_TITLE_MAX_LENGTH = 100
export const ADMIN_QUESTION_SET_PART_LABEL_MAX_LENGTH = 32
export const ADMIN_QUESTION_SET_SOURCE_LABEL_MAX_LENGTH = 64
export const ADMIN_QUESTION_SET_INSTRUCTIONS_MAX_LENGTH = 1000
export const ADMIN_QUESTION_SET_PASSAGE_TEXT_MAX_LENGTH = 20000
export const ADMIN_QUESTION_SET_AUDIO_URL_MAX_LENGTH = 512
export const ADMIN_QUESTION_SET_SCENE_MAX_LENGTH = 32
export const ADMIN_QUESTION_SET_SORT_MIN = 0
export const ADMIN_QUESTION_SET_SORT_MAX = 9999
export const ADMIN_QUESTION_SET_SEARCH_DEBOUNCE_MS = 400

export interface AdminQuestionSetFormValue {
  title: string
  skill: AdminPracticeSkill | ''
  level: AdminPracticeLevel | ''
  sourceLabel: string
  partLabel: string
  scene: string
  difficulty: AdminQuestionSetDifficulty | ''
  published: boolean
  sortOrder: number
  instructions: string
  passageText: string
  audioUrl: string
}

export const ADMIN_QUESTION_SET_TEXT = {
  pageTitle: '题库管理',
  pageSubtitle: '题库按试卷的 Part 存放：一份试卷下分 Part 1 听力、Part 2 听力……，另有独立题组',
  groupHint: '按试卷分组',
  groupMeta: (partCount: number, questionCount: number) =>
    `${partCount} 个部分 · ${questionCount} 题`,
  filterAll: '全部',
  skillLabel: '技能',
  publishedLabel: '上架状态',
  publishedOnly: '已上架',
  unpublishedOnly: '未上架',
  keywordLabel: '关键词',
  keywordPlaceholder: '搜索题组标题或所属试卷',
  loading: '正在加载题组…',
  loadErrorFallback: '题组加载失败，请稍后再试',
  retry: '重试',
  empty: '没有符合条件的题组，换个筛选试试',
  columnTitle: '题组标题',
  columnPaper: '所属试卷',
  columnSkill: '技能',
  columnPart: 'Part',
  columnSourceLabel: '题源',
  columnQuestionCount: '题目数',
  columnScene: '场景',
  columnDifficulty: '难度',
  columnPublished: '状态',
  columnSortOrder: '排序',
  columnUpdatedAt: '更新时间',
  columnActions: '操作',
  editButton: '编辑属性',
  questionsLink: '题目',
  deleteButton: '删除',
  sizeLabel: '每页条数',
  createButton: '新建题组',
  followPaperLabel: '跟随试卷',
  publishedYes: '已上架',
  publishedNo: '未上架',
  unassignedPaper: '独立题组',
  unlabeled: '—',
  questionCountSuffix: '题',
  pagePrev: '上一页',
  pageNext: '下一页',
  pageLabel: (page: number, totalPages: number) => `第 ${page} / ${totalPages} 页`,
  savedNotice: '已保存',
  createdNotice: '题组已创建',
  deletedNotice: '已删除',
  deleteDialogEyebrow: '删除题组',
  deleteConfirmTitle: '确认删除这个题组？',
  deleteConfirmMessage: (questionCount: number) =>
    `删除后这个题组和它的 ${questionCount} 道题都会消失，不能恢复。确定删除吗？`,
  deleteConfirmButton: '确认删除',
  deleteCancelButton: '取消',
  dialogEyebrow: '题目属性',
  dialogTitle: '编辑题组属性',
  dialogDescription: '修改学员端看到的标题、场景、难度与上架状态。',
  dialogCreateEyebrow: '新建题组',
  dialogCreateTitle: '新建题组',
  dialogCreateDescription: '填好标题、技能和级别就能建组，其余内容可以稍后再补。',
  sectionBasic: '基本信息',
  sectionContent: '内容',
  formTitle: '标题',
  formTitlePlaceholder: '例如：Test 1 Part 1',
  formSkill: '技能',
  formSkillPlaceholder: '请选择技能',
  formSkillLockedHint: '技能建好后不可修改',
  formPaperHint: (paperTitle: string) => `所属试卷：${paperTitle}`,
  formLevel: '级别（CEFR）',
  formLevelPlaceholder: '请选择级别',
  formSourceLabel: '题源标签',
  formSourceLabelPlaceholder: '例如：自编模拟卷 1 · Test 1',
  formSourceLabelHint: '留空则显示所属试卷的题源',
  formPartLabel: 'Part 名称',
  formPartLabelPlaceholder: '例如：Part 1 / Passage 2 / Task 2',
  formInstructions: '说明',
  formInstructionsPlaceholder: '例如：听录音完成 Part 1 的四道题',
  formPassageText: '篇章原文',
  formPassageTextPlaceholder: '粘贴文章原文',
  formPassageTextHint: '阅读题组在这里粘贴文章原文',
  formAudioUrl: '听力音频（上传文件）',
  formAudioUrlPlaceholder: '/audio/xxx.wav',
  formAudioUrlHint: '只填仓库内自制音频的相对地址，不在这里上传音频文件',
  formCreateSubmit: '创建题组',
  formScene: '场景',
  formScenePlaceholder: '请选择场景',
  formDifficulty: '难度',
  formDifficultyPlaceholder: '不指定',
  formPublished: '上架',
  formPublishedHint: '下架后学员端看不到这个题组，已有的练习记录保留',
  formSortOrder: '排序',
  formSortOrderPlaceholder: '0–9999，数字越小越靠前',
  formCancel: '取消',
  formSubmit: '保存',
  titleRequired: '请填写题组标题',
  titleTooLong: '标题不能超过 100 个字',
  skillRequired: '请选择技能',
  levelRequired: '请选择级别',
  sourceLabelTooLong: '题源标签不能超过 64 个字',
  partLabelTooLong: 'Part 名称不能超过 32 个字',
  sceneTooLong: '场景不能超过 32 个字',
  instructionsTooLong: '说明不能超过 1000 个字',
  passageTextTooLong: '篇章原文不能超过 20000 个字',
  audioUrlTooLong: '音频地址不能超过 512 个字符',
  sortOrderInvalid: '排序需为 0–9999 的整数',
  togglePublishedLabel: (title: string) => `切换「${title}」的上架状态`,
  detailEditButton: '编辑属性',
} as const

export function adminQuestionSetSkillLabel(value: string): string {
  return (
    ADMIN_QUESTION_SET_SKILL_LABELS[value as AdminPracticeSkill] ??
    ADMIN_QUESTION_SET_TEXT.unlabeled
  )
}

/** Part 名称里的序号，用于同一份试卷内按 Part 1→4 排序；没有编号的排到最后。 */
export function adminQuestionSetPartNumber(partLabel: string | null | undefined): number {
  const match = /(\d+)/.exec(partLabel ?? '')
  return match ? Number(match[1]) : 999
}

/** 同一份试卷内按技能归堆（听力→阅读→写作→口语），同技能再按 Part 编号。 */
export function adminQuestionSetSkillOrder(skill: string): number {
  const index = ADMIN_QUESTION_SET_SKILLS.indexOf(skill as AdminPracticeSkill)
  return index === -1 ? ADMIN_QUESTION_SET_SKILLS.length : index
}

export function adminQuestionSetDifficultyLabel(value: string | null | undefined): string {
  if (!value) return ADMIN_QUESTION_SET_TEXT.unlabeled
  return (
    ADMIN_QUESTION_SET_DIFFICULTY_LABELS[value as AdminQuestionSetDifficulty] ??
    ADMIN_QUESTION_SET_TEXT.unlabeled
  )
}
