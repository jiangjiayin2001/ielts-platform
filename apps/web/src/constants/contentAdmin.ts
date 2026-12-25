import type {
  AdminPracticeLevel,
  AdminPracticeSkill,
  AdminQuestionSetDifficulty,
  AdminSpeakingPart,
  AdminTrueFalseValue,
  AdminYesNoValue,
  ExamModule,
  PaperQuestionType,
} from '../api/types'

/** 「题库与试卷」合并页（T59）文案、选项与限额的唯一来源。 */
export const CONTENT_PAPER_PAGE_SIZE = 50
export const CONTENT_BANK_PAGE_SIZE = 50
export const CONTENT_SEARCH_DEBOUNCE_MS = 300

export const CONTENT_SKILLS: readonly AdminPracticeSkill[] = [
  'LISTENING',
  'READING',
  'WRITING',
  'SPEAKING',
]

export const CONTENT_SKILL_LABELS: Record<AdminPracticeSkill, string> = {
  LISTENING: '听力',
  READING: '阅读',
  WRITING: '写作',
  SPEAKING: '口语',
}

export const CONTENT_LEVELS: readonly AdminPracticeLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2']

export const CONTENT_PAPER_MODULES: readonly ExamModule[] = ['ACADEMIC', 'GENERAL_TRAINING']

export const CONTENT_PAPER_MODULE_LABELS: Record<ExamModule, string> = {
  ACADEMIC: '学术',
  GENERAL_TRAINING: '培训',
}

export const CONTENT_DIFFICULTIES: readonly AdminQuestionSetDifficulty[] = [
  'EASY',
  'MEDIUM',
  'HARD',
]

export const CONTENT_DIFFICULTY_LABELS: Record<AdminQuestionSetDifficulty, string> = {
  EASY: '简单',
  MEDIUM: '中等',
  HARD: '困难',
}

export const CONTENT_QUESTION_TYPE_OPTIONS: readonly PaperQuestionType[] = [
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

export const CONTENT_QUESTION_TYPE_LABELS: Record<PaperQuestionType, string> = {
  SINGLE_CHOICE: '单选',
  MULTIPLE_ANSWER: '多选',
  TRUE_FALSE_NOT_GIVEN: '判断 T-F-NG',
  YES_NO_NOT_GIVEN: '判断 Y-N-NG',
  MATCHING: '匹配',
  COMPLETION: '填空',
  SHORT_ANSWER: '简答',
  ESSAY: '作文',
  SPEAKING_PROMPT: '口语',
}

/** QuestionEditorDialog 生命周期内与题型相关的选项常量。 */
export const CONTENT_OPTION_LABELS = ['A', 'B', 'C', 'D', 'E', 'F'] as const
export const CONTENT_OPTION_MIN_COUNT = 2
export const CONTENT_OPTION_MAX_COUNT = CONTENT_OPTION_LABELS.length
export const CONTENT_MULTIPLE_MIN_OPTIONS = 3
export const CONTENT_MULTIPLE_MIN_ANSWERS = 2
export const CONTENT_MULTIPLE_MAX_ANSWERS = 4
export const CONTENT_MATCHING_MIN_POOL = 2
export const CONTENT_MATCHING_MAX_POOL = 40
export const CONTENT_BLANK_MIN = 1
export const CONTENT_BLANK_MAX = 10
export const CONTENT_ESSAY_MIN_WORDS_MIN = 50
export const CONTENT_ESSAY_MIN_WORDS_MAX = 1000
export const CONTENT_BULLET_MAX_COUNT = 5
export const CONTENT_SHORT_ANSWER_MAX_WORDS = 5
export const CONTENT_QUESTION_NUMBER_MAX = 40
export const CONTENT_PROMPT_MAX_LENGTH = 2000
export const CONTENT_EXPLANATION_MAX_LENGTH = 2000
export const CONTENT_POOL_TEXT_MAX_LENGTH = 200
export const CONTENT_OPTION_TEXT_MAX_LENGTH = 200
export const CONTENT_SHORT_ANSWER_MAX_LENGTH = 500
export const CONTENT_BULLET_TEXT_MAX_LENGTH = 200
export const CONTENT_PART_TITLE_MAX_LENGTH = 200
export const CONTENT_PART_INSTRUCTIONS_MAX_LENGTH = 1000
export const CONTENT_PART_PASSAGE_MAX_LENGTH = 20000
export const CONTENT_PART_AUDIO_URL_MAX_LENGTH = 512
export const CONTENT_PART_DURATION_MAX = 86400
export const CONTENT_PART_DEFAULT_LEVEL: AdminPracticeLevel = 'B1'

export const CONTENT_TRUE_FALSE_OPTIONS: readonly AdminTrueFalseValue[] = [
  'TRUE',
  'FALSE',
  'NOT GIVEN',
]

export const CONTENT_TRUE_FALSE_CAPTIONS: Record<AdminTrueFalseValue, string> = {
  TRUE: '正确',
  FALSE: '错误',
  'NOT GIVEN': '未提及',
}

export const CONTENT_YES_NO_OPTIONS: readonly AdminYesNoValue[] = ['YES', 'NO', 'NOT GIVEN']

export const CONTENT_YES_NO_CAPTIONS: Record<AdminYesNoValue, string> = {
  YES: '是',
  NO: '否',
  'NOT GIVEN': '未给出',
}

export const CONTENT_SPEAKING_PARTS: readonly AdminSpeakingPart[] = ['PART1', 'PART2', 'PART3']

export const CONTENT_SPEAKING_PART_LABELS: Record<AdminSpeakingPart, string> = {
  PART1: 'Part 1（日常问答）',
  PART2: 'Part 2（话题卡）',
  PART3: 'Part 3（深入讨论）',
}

export const CONTENT_TEXT = {
  pageTitle: '题库与试卷',
  pageSubtitle: '试卷由 Part 组成，Part 里放题目；题库里的题可以复用到任何试卷',
  tabPapers: '试卷',
  tabBank: '题库',
  newPaper: '新建试卷',
  newQuestionSet: '新建题组',
  searchPapers: '搜索试卷',
  searchPapersPlaceholder: '输入试卷标题',
  searchBank: '搜索题库',
  searchBankPlaceholder: '输入题组标题',
  loadingPapers: '正在加载试卷…',
  loadingBank: '正在加载题组…',
  loadingDetail: '正在加载详情…',
  listLoadFailed: '列表加载失败，请稍后再试',
  paperSkillFallback: '未设置技能',
  paperListSummary: (skillText: string, partCount: number, questionCount: number) =>
    `${skillText} · ${partCount} 个 Part · ${questionCount} 题`,
  retry: '重试',
  prevPage: '上一页',
  nextPage: '下一页',
  pageLabel: (page: number, totalPages: number) => `第 ${page} / ${totalPages} 页`,
  emptyPapers: '还没有试卷，点右上角新建',
  emptyBank: '还没有题组，点右上角新建',
  emptyDetailPaper: '从左侧选一个试卷开始',
  emptyDetailBank: '从左侧选一个题组开始',
  emptyPapersCreate: '新建试卷',
  emptyBankCreate: '新建题组',
  // 试卷右栏
  paperMetaModule: '模块',
  paperMetaSource: '来源',
  paperMetaStatus: '状态',
  sourceUnlabeled: '未标注来源',
  createdLabel: '创建时间',
  exportButton: '导出',
  importButton: '导入整套试卷',
  importHint: '导入整套试卷功能将在后续版本开放，当前可先导出试卷包或在 Part 里手工加题',
  deletePaper: '删除试卷',
  editTitle: '修改标题',
  titlePlaceholder: '输入试卷标题',
  titleSave: '保存',
  titleCancel: '取消',
  titleRequired: '请填写试卷标题',
  titleTooLong: '标题不能超过 200 个字',
  titleSaved: '标题已更新',
  deletedPaper: '试卷已删除',
  exportSuccess: '试卷包已导出',
  partHeader: (order: number, skill: string, count: number) =>
    `Part ${order} · ${skill} · ${count} 题`,
  partEdit: '编辑 Part',
  partEditUnsupported: '当前接口暂不支持修改 Part 信息，可删除后重新添加',
  partDelete: '删除 Part',
  partTitleLabel: '标题',
  partInstructionsLabel: '说明',
  partPassageLabel: '文章正文',
  partAudioLabel: '音频',
  partQuestionsLabel: (count: number) => `题目（${count}）`,
  partEmptyQuestions: '这个 Part 还没有题目',
  questionPromptFallback: '题目内容异常',
  questionEdit: '编辑',
  questionExtract: '存入题库',
  questionDelete: '删除',
  addQuestionManual: '手工加一题',
  addQuestionFromBank: '从题库选题',
  addPart: '添加 Part',
  partsTitle: 'Part 列表',
  addPartLoading: '正在保存 Part…',
  partsEmpty: '这套试卷还没有 Part，点「添加 Part」开始组卷',
  // 题库右栏
  bankTitle: '题组',
  bankEditMeta: '编辑属性',
  bankDeleteSet: '删除题组',
  bankSummary: (skill: string, count: number) => `${skill} · ${count} 题`,
  bankIndependentGroup: '独立题组',
  bankGroupMeta: (partCount: number, questionCount: number) =>
    `${partCount} 个部分 · ${questionCount} 题`,
  bankLevelLabel: '等级',
  bankInstructionsLabel: '说明',
  bankPassageLabel: '文章正文',
  bankQuestionsEmpty: '这个题组还没有题目',
  bankDeletedSet: '题组已删除',
  bankExtractedGo: '去看看',
  bankMetaSaved: '题组属性已更新',
  bankQuestionsAdded: (count: number) => `已从题库复制 ${count} 道题到当前 Part`,
  // 提示与错误
  extractSuccess: (title: string) => `已存入题库："${title}"`,
  extractFailed: '存入题库失败，请稍后再试',
  extractButtonLoading: '正在存入…',
  confirmDeletePaperTitle: '确定删除这套试卷？',
  confirmDeletePaperDescription: '删除后这套试卷和它的 Part、题目都会消失，不能恢复。',
  confirmDeletePartTitle: '确定删除这个 Part？',
  confirmDeletePartDescription: (order: number, count: number) =>
    `Part ${order} 里的 ${count} 道题目会从试卷里移除，题库里的原件不受影响。`,
  confirmDeleteQuestionTitle: '确定删除这道题？',
  confirmDeletePaperQuestionDescription: '这条题目会从试卷里移除，题库里的原件不受影响。',
  confirmDeleteBankSetTitle: '确定删除这个题组？',
  confirmDeleteBankSetDescription: (count: number) =>
    `删除后这个题组和它的 ${count} 道题都会消失，不能恢复；已经复制到试卷里的题目不受影响。`,
  confirmDeleteBankQuestionDescription: '这条题目会从题库里移除，已经复制到试卷里的题目不受影响。',
  confirmDeleteOk: '确认删除',
  confirmCancel: '取消',
  // 新建试卷弹窗
  newPaperDialogTitle: '新建试卷',
  newPaperDialogDescription: '先填基础信息，创建后会自动打开这套试卷，可继续添加 Part。',
  newPaperTitleLabel: '标题',
  newPaperTitlePlaceholder: '例如：剑桥雅思 19 Test 1',
  newPaperModuleLabel: '模块',
  newPaperModulePlaceholder: '请选择模块',
  newPaperSourceLabel: '来源',
  newPaperSourcePlaceholder: '例如：自编模拟卷 1',
  newPaperDifficultyLabel: '难度',
  newPaperDifficultyPlaceholder: '请选择难度',
  newPaperCreate: '创建试卷',
  newPaperCreating: '正在创建…',
  newPaperModuleRequired: '请选择模块',
  newPaperDifficultyNote: '当前试卷接口暂不保存难度，难度选择不会随创建请求提交',
  // 新建题组弹窗
  newSetDialogTitle: '新建题组',
  newSetDialogDescription: '题组可以单独练习，也可以被试卷 Part 复用。',
  newSetSkillLabel: '技能',
  newSetSkillPlaceholder: '请选择技能',
  newSetTitleLabel: '标题',
  newSetTitlePlaceholder: '例如：Test 1 Part 1',
  newSetLevelLabel: '等级',
  newSetLevelPlaceholder: '请选择等级',
  newSetInstructionsLabel: '说明',
  newSetInstructionsPlaceholder: '例如：听录音完成题目',
  newSetAddQuestionLabel: '创建后立刻加一道题',
  newSetCreate: '创建题组',
  newSetCreating: '正在创建…',
  newSetTitleRequired: '请填写题组标题',
  newSetSkillRequired: '请选择技能',
  newSetLevelRequired: '请选择等级',
  // 添加 Part 弹窗
  addPartDialogTitle: '添加 Part',
  addPartDialogDescription: '先填 Part 信息，再为它添加至少 1 道题；保存后会出现在试卷里。',
  addPartSkillLabel: '技能',
  addPartSkillPlaceholder: '请选择技能',
  addPartOrderLabel: 'Part 标号',
  addPartOrderPlaceholder: '先选择技能，自动计算标号',
  addPartOrderDisplay: (order: number) => `Part ${order}`,
  addPartOrderHint: (order: number) => `自动取同技能下一个标号：Part ${order}`,
  addPartTitleLabel: 'Part 标题',
  addPartTitlePlaceholder: '例如：Booking a course',
  addPartInstructionsLabel: '说明',
  addPartInstructionsPlaceholder: '例如：Questions 1–10. Complete the notes below.',
  addPartPassageLabel: '文章正文（阅读用）',
  addPartPassagePlaceholder: '阅读 Part 在这里粘贴文章正文，可留空',
  addPartAudioLabel: '音频（听力用，只能上传）',
  addPartDurationLabel: '时长（秒）',
  addPartDurationPlaceholder: '例如：1200',
  addPartQuestionsLabel: '这个 Part 的题目（至少 1 题）',
  addPartQuestionsEmpty: '还没有题目，点「添加题目」录入第一道题',
  addPartAddQuestion: '添加题目',
  addPartRemoveQuestion: '移除',
  addPartAtLeastOne: '请至少为这个 Part 添加 1 道题目',
  addPartTitleRequired: '请填写 Part 标题',
  addPartTitleTooLong: 'Part 标题不能超过 200 个字',
  addPartInstructionsTooLong: '说明不能超过 1000 个字',
  addPartPassageTooLong: '文章正文不能超过 20000 个字',
  addPartAudioTooLong: '音频地址不能超过 512 个字符',
  addPartSkillRequired: '请选择技能',
  addPartDurationInvalid: '时长需为 0–86400 秒之间的整数',
  addPartSave: '保存 Part',
  addPartSaving: '正在保存…',
  addPartQuestionNumber: (number: number) => `第 ${number} 题`,
  // 从题库选题弹窗
  pickerTitle: '从题库选题',
  pickerDescription: '选择题库里的题目复制到当前 Part，题库原件不会被改动。',
  pickerSetLabel: '选择题组',
  pickerSetPlaceholder: '请选择题组',
  pickerQuestionsLabel: '勾选题目',
  pickerQuestionsEmpty: '这个题组还没有题目',
  pickerSetsEmpty: '题库里还没有题组，先到题库页签新建',
  pickerLoading: '正在加载题库…',
  pickerLoadFailed: '题组或题目加载失败，请稍后再试',
  pickerConfirm: (count: number) => `复制所选 ${count} 题`,
  pickerAtLeastOne: '请至少勾选 1 道题',
  // 编辑器公共
  editorTitleCreate: '添加题目',
  editorTitleEdit: '编辑题目',
  editorTypeLabel: '题型',
  editorTypePlaceholder: '请选择题型',
  editorTypeHint: '先选择题型，下方会显示对应表单，不需要写任何代码',
  editorNumberLabel: '题号',
  editorPromptLabel: '题干',
  editorPromptPlaceholder: '请输入题干（可换行）',
  editorExplanationLabel: '解析（可选）',
  editorExplanationPlaceholder: '给学员看的解析，可留空',
  editorSharedSummary: '共享材料（可选，多题共用一段材料时填写）',
  editorGroupTitleLabel: '分组标题',
  editorGroupTitlePlaceholder: '例如：Questions 1–4',
  editorGroupInstructionsLabel: '分组说明',
  editorGroupInstructionsPlaceholder: '例如：Choose the correct letter, A, B or C.',
  editorSharedTextLabel: '共享正文',
  editorSharedTextPlaceholder: '这一组题共用的正文内容',
  editorImageLabel: '配图',
  editorOptionsLabel: '选项',
  editorOptionAdd: '添加选项',
  editorOptionRemove: '删除',
  editorOptionPlaceholder: (label: string) => `选项 ${label} 内容`,
  editorCorrectOptionLabel: '设为正确答案',
  editorMultipleHint: '一组选两个的题，把两个正确项都勾上',
  editorTrueFalseLabel: '正确答案',
  editorMatchingPoolLabel: '匹配池',
  editorMatchingPoolAdd: '添加匹配项',
  editorMatchingPoolKeyPlaceholder: '编号',
  editorMatchingPoolTextPlaceholder: '选项文本',
  editorMatchingAnswerLabel: '本题正确项',
  editorMatchingAnswerPlaceholder: '请选择正确匹配项',
  editorBlankCountLabel: '空格数',
  editorBlankCountHint: '1–10 个空，答案按空格顺序填，大小写不敏感',
  editorBlankAnswerLabel: (index: number) => `第 ${index} 空答案`,
  editorBlankAnswerPlaceholder: '按空格顺序填写答案，大小写不敏感',
  editorCompletionPromptHint: '题干里请用 {{1}}、{{2}} 标出每个空',
  editorShortAnswerLabel: '正确答案',
  editorShortAnswerPlaceholder: '不超过 5 个词',
  editorShortAnswerHint: '不超过 5 个词',
  editorEssayPromptLabel: '作文题目与要求',
  editorEssayPromptPlaceholder: '填写作文题干和写作要求',
  editorEssayMinWordsLabel: '作文字数下限',
  editorEssayMinWordsPlaceholder: '50–1000，可留空',
  editorEssayHint: '作文不自动判分，学员交卷后显示待评分',
  editorSpeakingPromptLabel: '口语题目与要求',
  editorSpeakingPromptPlaceholder: '填写口语题干和回答要求',
  editorSpeakingPartLabel: '口语 Part',
  editorSpeakingPartNone: '不指定',
  editorBulletPointsLabel: '提示点（可选，最多 5 条）',
  editorBulletPointsAdd: '添加提示点',
  editorBulletPointsRemove: '删除',
  editorBulletPointsPlaceholder: '例如：where you went',
  editorSave: '保存题目',
  editorSubmitting: '正在保存…',
  editorCancel: '取消',
  editorTypeRequired: '请选择题型',
  editorNumberInvalid: '题号需为 1–40 的整数',
  editorPromptRequired: '请填写题干',
  editorPromptTooLong: '题干不能超过 2000 个字',
  editorExplanationTooLong: '解析不能超过 2000 个字',
  editorOptionsRequired: (min: number) => `请至少填写 ${min} 个选项，且选项不能为空`,
  editorOptionTooLong: '选项内容不能超过 200 个字',
  editorCorrectRequired: '请选择正确答案',
  editorMultipleAnswersRequired: '请勾选 2–4 个正确选项',
  editorJudgementRequired: '请选择正确答案',
  editorMatchingPoolRequired: '匹配池至少填写 2 项，且编号与文本不能为空',
  editorMatchingPoolDuplicate: '匹配池编号不能重复',
  editorMatchingPoolTooMany: '匹配池最多 40 项',
  editorMatchingAnswerRequired: '请选择本题的正确匹配项',
  editorBlankCountInvalid: '空格数需为 1–10 的整数',
  editorCompletionPlaceholdersInvalid:
    '题干里的 {{1}}…{{n}} 占位符需与空格数一致，每个占位符出现一次',
  editorCompletionAnswersRequired: '请填写每个空的答案，且不能为空',
  editorShortAnswerRequired: '请填写简答题答案',
  editorShortAnswerTooManyWords: '简答题答案不超过 5 个词',
  editorShortAnswerTooLong: '简答题答案不能超过 500 个字',
  editorMinWordsInvalid: '作文字数下限需为 50–1000 的整数，或留空',
  editorBulletTooMany: '提示点最多 5 条',
  editorBulletInvalid: '提示点不能为空，且每条不超过 200 个字',
  editorGroupTitleTooLong: '分组标题不能超过 200 个字',
  editorSharedTextTooLong: '共享正文不能超过 4000 个字',
  editorSharedMaterialLabel: '共享材料',
  editorCorruptData: '这道题的内容暂时无法回填，请删除后重新添加',
  editorSubmitFailed: '保存题目失败，请稍后再试',
  unknownLabel: '未知',
} as const

export interface NewPaperFormValue {
  title: string
  module: ExamModule
  sourceLabel: string
  /** 仅界面收集；CreateAdminPaperRequest 没有难度字段，不随创建请求提交。 */
  difficulty: AdminQuestionSetDifficulty | ''
}

export interface NewQuestionSetFormValue {
  skill: AdminPracticeSkill
  title: string
  level: AdminPracticeLevel
  instructions: string
  addQuestion: boolean
}

export function contentSkillLabel(value: string): string {
  return CONTENT_SKILL_LABELS[value as AdminPracticeSkill] ?? CONTENT_TEXT.unknownLabel
}

export function contentQuestionTypeLabel(value: string): string {
  return CONTENT_QUESTION_TYPE_LABELS[value as PaperQuestionType] ?? CONTENT_TEXT.unknownLabel
}

export function contentModuleLabel(value: string): string {
  return CONTENT_PAPER_MODULE_LABELS[value as ExamModule] ?? CONTENT_TEXT.unknownLabel
}
