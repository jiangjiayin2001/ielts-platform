import type { VocabularyExamType, VocabularyLevel } from '../api/types'

export interface VocabularyFormValue {
  word: string
  phonetic: string
  partOfSpeech: string
  meaningCn: string
  meaningEn: string
  exampleSentence: string
  exampleTranslation: string
  /** 标签名列表；后端遇到不存在的标签会自动创建。 */
  tagNames: string[]
  /** 所属词书 id 列表；空数组表示不放进任何词书。 */
  bookIds: string[]
  level: VocabularyLevel | ''
}

/** 词书新建 / 编辑表单提交值。 */
export interface VocabularyBookFormValue {
  name: string
  description: string
  examType: VocabularyExamType
  level: string
  source: string
}

/** 建书时可选的适用考试；与后端 vocab_books.exam_type 的取值完全一致。 */
export const ADMIN_BOOK_EXAM_TYPES: readonly VocabularyExamType[] = [
  'IELTS',
  'TOEFL',
  'GRE',
  'CET4',
  'CET6',
]

/** 管理端词库管理的中文文案、限额与默认值，组件中不散落魔法数。 */
export const ADMIN_VOCAB_LIMIT_OPTIONS = [20, 50, 100] as const
export const DEFAULT_ADMIN_VOCAB_LIMIT = 20
export const ADMIN_VOCAB_SEARCH_DEBOUNCE_MS = 400
export const ADMIN_VOCAB_IMPORT_MAX_WORDS = 500
export const ADMIN_VOCAB_WORD_MAX_LENGTH = 80
export const ADMIN_VOCAB_PHONETIC_MAX_LENGTH = 120
export const ADMIN_VOCAB_POS_MAX_LENGTH = 32
export const ADMIN_VOCAB_MEANING_CN_MAX_LENGTH = 255
export const ADMIN_VOCAB_MEANING_EN_MAX_LENGTH = 255
export const ADMIN_VOCAB_EXAMPLE_MAX_LENGTH = 500
export const ADMIN_VOCAB_TAGS_MAX_LENGTH = 255
/** 与后端一致：单个标签最多 40 个字。 */
export const ADMIN_VOCAB_TAG_NAME_MAX_LENGTH = 40
/** 与后端一致：词书各字段的长度上限。 */
export const ADMIN_BOOK_NAME_MAX_LENGTH = 80
export const ADMIN_BOOK_DESCRIPTION_MAX_LENGTH = 300
export const ADMIN_BOOK_LEVEL_MAX_LENGTH = 24
export const ADMIN_BOOK_SOURCE_MAX_LENGTH = 200
/** 词书难度的常用写法，管理员也可以自己输入。 */
export const ADMIN_BOOK_LEVEL_SUGGESTIONS = ['A1-A2', 'B1-B2', 'C1-C2', 'IELTS'] as const

export const VOCAB_LEVELS: readonly VocabularyLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2']

export const ADMIN_VOCAB_TEXT = {
  pageTitle: '词库管理',
  pageSubtitle: '维护学员背单词使用的词库，可单个新增、批量导入与按等级筛选。',
  createButton: '新建单词',
  importButton: '批量导入',
  editButton: '编辑',
  deleteButton: '删除',
  loading: '正在加载单词…',
  empty: '还没有单词，点右上角新建或批量导入',
  retry: '重试',
  createdNotice: '已新增单词',
  updatedNotice: '已保存单词',
  deletedNotice: '已删除该单词',
  keywordLabel: '关键词',
  keywordPlaceholder: '搜索单词或中文释义',
  levelLabel: '等级',
  filterAll: '全部',
  levelUnset: '未设置',
  emptyCell: '—',
  pageSizeLabel: '每页条数',
  pageSizeOption: (size: number) => `${size} 条`,
  totalPrefix: '共',
  totalSuffix: '个单词',
  prevPage: '上一页',
  nextPage: '下一页',
  pageLabel: (current: number, total: number) => `第 ${current} / ${total} 页`,
  tableWord: '单词',
  tablePhonetic: '音标',
  tablePos: '词性',
  tableMeaningCn: '中文释义',
  tableLevel: '等级',
  tableTags: '标签',
  tableActions: '操作',
  createDialogTitle: '新建单词',
  createDialogDescription: '填写单词信息，带星号的内容为必填。',
  editDialogTitle: '编辑单词',
  editDialogDescription: '修改后立即对学员生效。',
  formWord: '单词',
  formWordPlaceholder: '例如 benefit',
  formPhonetic: '音标（可选）',
  formPhoneticPlaceholder: '例如 /ˈbenɪfɪt/',
  formPos: '词性（可选）',
  formPosPlaceholder: '例如 n. / v. / adj.',
  formMeaningCn: '中文释义',
  formMeaningCnPlaceholder: '例如 益处；好处',
  formMeaningEn: '英文释义（可选）',
  formMeaningEnPlaceholder: '例如 an advantage or profit',
  formExample: '例句（可选）',
  formExamplePlaceholder: '例如 Regular exercise has many benefits.',
  formExampleTranslation: '例句译文（可选）',
  formExampleTranslationPlaceholder: '例如 规律运动有很多益处。',
  formTags: '标签',
  formTagsPlaceholder: '输入新标签名后按「添加」',
  formTagsEmpty: '还没有标签，先在上面添加一个',
  formTagsAdd: '添加',
  formTagsSelected: '已选标签',
  formTagsAvailable: '已有标签（点一下即可加上）',
  formTagsRemove: '移除',
  formLevel: '等级（可选）',
  formLevelUnset: '不设置',
  formSubmitCreate: '确认新建',
  formSubmitEdit: '保存修改',
  formCancel: '取消',
  wordRequired: '请填写单词拼写',
  wordTooLong: '单词不能超过 80 个字符',
  meaningCnRequired: '请填写中文释义',
  meaningCnTooLong: '中文释义不能超过 255 个字',
  phoneticTooLong: '音标不能超过 120 个字符',
  posTooLong: '词性不能超过 32 个字符',
  meaningEnTooLong: '英文释义不能超过 255 个字符',
  exampleTooLong: '例句不能超过 500 个字符',
  exampleTranslationTooLong: '例句译文不能超过 500 个字符',
  tagsTooLong: '标签不能超过 255 个字符',
  tagNameTooLong: '单个标签不能超过 40 个字',
  tagNameDuplicate: '这个标签已经加上了',
  tagsManageButton: '标签管理',
  tagsDialogTitle: '标签管理',
  tagsDialogDescription: '标签会用在学员端的词库筛选与卡片上，词书里的单词都靠标签归类。',
  tagsDialogEmpty: '还没有标签，先新建一个',
  tagsDialogCreatePlaceholder: '新标签名，例如 学术写作',
  tagsDialogCreate: '新建',
  tagsDialogRename: '改名',
  tagsDialogDelete: '删除',
  tagsDialogSave: '保存',
  tagsDialogCancel: '取消',
  tagsDialogClose: '关闭',
  tagsDialogWordCount: (count: number) => `${count} 个单词`,
  tagsDialogCreated: '已新建标签',
  tagsDialogRenamed: '已改名',
  tagsDialogDeleted: '已删除标签',
  tagsDialogBuiltInHint: '内置标签',
  booksTitle: '词书',
  booksSubtitle:
    '学员从这里挑一本词书来背；词书可以新建、编辑和删除，单词归属哪几本词书也能随时调整。',
  booksEmpty: '还没有词书，新建一本后就能往里加单词',
  booksWordCount: (count: number) => `${count} 词`,
  booksBuiltIn: '预置',
  booksCreateButton: '新建词书',
  booksEditButton: '编辑',
  booksDeleteButton: '删除',
  booksLevelUnset: '未设置难度',
  booksSourceLabel: (source: string) => `来源：${source}`,
  booksCreatedNotice: '已新建词书',
  booksUpdatedNotice: '已保存词书',
  booksDeletedNotice: '已删除词书',
  bookDialogCreateTitle: '新建词书',
  bookDialogEditTitle: '编辑词书',
  bookDialogDescription: '词书保存后学员端立即可见；带星号的内容为必填。',
  formBookName: '词书名',
  formBookNamePlaceholder: '例如 雅思听力场景词',
  formBookLevel: '难度标签（可选）',
  formBookLevelPlaceholder: '例如 A2-B2',
  formBookExamType: '适用考试',
  formBookSource: '来源（可选）',
  formBookSourcePlaceholder: '例如 Ashore 自建',
  formBookDescription: '简介（可选）',
  formBookDescriptionPlaceholder: '一句话告诉学员这本书适合谁、学完能掌握什么',
  formBookSubmitCreate: '确认新建',
  formBookSubmitEdit: '保存修改',
  bookNameRequired: '请填写词书名',
  bookNameTooLong: '词书名不能超过 80 个字',
  bookDescriptionTooLong: '简介不能超过 300 个字',
  bookLevelTooLong: '难度标签不能超过 24 个字',
  bookSourceTooLong: '来源不能超过 200 个字',
  confirmDeleteBookTitle: (name: string) => `确定删除词书「${name}」？`,
  confirmDeleteBookDescription:
    '删除后这本书里的单词会从这本书中移除（单词本身和其他词书不受影响），正在学这本书的学员会回到默认词书。',
  formBooks: '所属词书',
  formBooksSelected: '已加入的词书',
  formBooksAvailable: '可加入的词书（点一下即可加入）',
  formBooksEmpty: '还没有词书，可以先在上方「词书」里新建一本',
  formBooksRemove: '移出',
  tableBooks: '所属词书',
  bookFilterLabel: '词书',
  bookFilterAll: '全部词书',
  confirmDeleteTitle: '确定删除这个单词？',
  confirmDeleteDescription: '删除后学员端将不再出现该单词，已学记录也会一并清除。',
  confirmDeleteOk: '确认删除',
  confirmDeleteCancel: '取消',
  importDialogTitle: '批量导入单词',
  importDialogDescription: '粘贴一个单词列表（JSON 数组），已存在的单词会自动跳过。',
  importTextareaLabel: '单词列表',
  importPlaceholder: '例如：[{"word":"benefit","meaningCn":"益处"}]',
  importSubmit: '开始导入',
  importCancel: '取消',
  importInvalidJson: '粘贴的内容无法解析，请检查是否为完整的单词列表（JSON 数组）。',
  importNotArray: '请粘贴一个由 [ ] 包起来的单词列表。',
  importEmpty: '列表里还没有单词，请至少粘贴 1 个。',
  importTooMany: '一次最多导入 500 个单词，请分批粘贴。',
  importRowPrefix: (row: number) => `第 ${row} 个单词：`,
  importEntryNotObject: '每一项都需要是用 { } 包起来的单词信息。',
  importWordMissing: '缺少单词拼写（word）。',
  importMeaningMissing: '缺少中文释义（meaningCn）。',
  importWordTooLong: '单词拼写不能超过 80 个字符。',
  importMeaningTooLong: '中文释义不能超过 255 个字。',
  importLevelInvalid: '等级只能是 A1、A2、B1、B2、C1、C2 之一。',
  importResult: (imported: number, skipped: number) =>
    `已导入 ${imported} 个单词，跳过 ${skipped} 个已存在的单词`,
  unknownLabel: '未知',
} as const

export function vocabularyLevelLabel(value: string | null): string {
  if (!value) return ADMIN_VOCAB_TEXT.levelUnset
  return (VOCAB_LEVELS as readonly string[]).includes(value) ? value : ADMIN_VOCAB_TEXT.unknownLabel
}
