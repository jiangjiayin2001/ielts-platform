import type { Locale, UserRole } from '../constants/roles'

/** 与 contracts/openapi/platform.yaml 的 ErrorCode 枚举逐项对齐。 */
export type ApiErrorCode =
  | 'VALIDATION_ERROR'
  | 'EMAIL_ALREADY_EXISTS'
  | 'INVALID_CREDENTIALS'
  | 'UNAUTHORIZED'
  | 'TOKEN_EXPIRED'
  | 'TOKEN_REVOKED'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR'
  | 'SERVICE_UNAVAILABLE'
  | 'NOT_FOUND'
  | 'METHOD_NOT_ALLOWED'
  | 'FORBIDDEN'
  | 'STUDENT_NOT_FOUND'
  | 'STUDENT_STATUS_CONFLICT'
  | 'EXPORT_TOO_LARGE'
  | 'PRACTICE_QUESTION_SET_NOT_FOUND'
  | 'PRACTICE_SESSION_NOT_FOUND'
  | 'PRACTICE_SESSION_ALREADY_SUBMITTED'
  | 'PRACTICE_SESSION_NOT_SUBMITTED'
  | 'PRACTICE_DATA_CORRUPT'
  | 'PRACTICE_PAPER_NOT_FOUND'
  | 'ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND'
  | 'ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT'
  | 'ADMIN_PRACTICE_QUESTION_NOT_FOUND'
  | 'ADMIN_PRACTICE_QUESTION_LAST_ONE'
  | 'ADMIN_PRACTICE_QUESTION_IN_USE'
  | 'ADMIN_PRACTICE_PAPER_NOT_FOUND'
  | 'ADMIN_PRACTICE_PAPER_PART_CONFLICT'
  | 'ADMIN_PRACTICE_PAPER_HAS_SESSIONS'
  | 'ADMIN_PRACTICE_QUESTION_SET_IN_PAPER'
  | 'VOCAB_WORD_NOT_FOUND'
  | 'VOCABULARY_BOOK_NOT_FOUND'
  | 'VOCABULARY_BOOK_NOT_ADDED'
  | 'VOCABULARY_BOOK_REQUIRED'
  | 'VOCABULARY_BOOK_EMPTY'
  | 'VOCABULARY_PLAN_INVALID'
  | 'VOCABULARY_CUSTOM_BOOK_NOT_FOUND'
  | 'VOCABULARY_CUSTOM_BOOK_NAME_TAKEN'
  | 'VOCABULARY_CUSTOM_BOOK_INVALID'
  | 'VOCABULARY_CUSTOM_BOOK_LIMIT'
  | 'ADMIN_VOCAB_WORD_NOT_FOUND'
  | 'ADMIN_VOCAB_WORD_EXISTS'
  | 'ACCOUNT_NOT_FOUND'
  | 'ACCOUNT_NOT_MANAGEABLE'
  | 'ACCOUNT_SELF_OPERATION'
  | 'ACCOUNT_ROLE_NOT_ALLOWED'
  | 'ACCOUNT_STATUS_NOT_ALLOWED'
  | 'LAST_ADMIN_PROTECTED'
  | 'WEAK_PASSWORD'
  | 'PASSWORD_UNCHANGED'
  | 'ASSET_TYPE_NOT_ALLOWED'
  | 'ASSET_TOO_LARGE'
  | 'ASSET_NOT_FOUND'
  | 'PAPER_QUESTION_NUMBER_DUPLICATED'
  | 'PAPER_IMPORT_INVALID'
  | 'PAPER_PART_NOT_FOUND'

export interface ApiMeta {
  traceId: string
}

export interface ApiEnvelope<T> {
  data: T
  meta: ApiMeta
}

export interface ApiErrorDetail {
  field?: string
  reason?: string
  [key: string]: unknown
}

export interface ApiErrorPayload {
  code: ApiErrorCode
  message: string
  details: ApiErrorDetail[]
  traceId: string
}

export interface ErrorEnvelope {
  error: ApiErrorPayload
}

export interface UserSummary {
  id: string
  email: string
  displayName: string
  status: string
  role: UserRole
  createdAt: string
}

export interface MeUser extends UserSummary {
  timezone: string
  locale: Locale
}

export interface MeResponse {
  user: MeUser
}

export interface AuthTokens {
  accessToken: string
  accessTokenExpiresIn: number
  refreshToken: string
  refreshTokenExpiresAt: string
}

export interface AuthSession extends AuthTokens {
  user: UserSummary
  mustChangePassword: boolean
}

export interface RegisterRequest {
  email: string
  password: string
  displayName: string
  timezone?: string
  locale?: Locale
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RefreshRequest {
  refreshToken: string
}

export interface LogoutRequest {
  refreshToken: string
}

/** 管理员学员管理；字段与 contracts/openapi/platform.yaml 的 Admin tag 逐项对齐。 */
export type StudentStatus = 'ACTIVE' | 'SUSPENDED'

export interface StudentSummary {
  id: string
  emailMasked: string
  displayName: string
  status: StudentStatus
  role: UserRole
  createdAt: string
  lastLoginAt?: string
}

export interface StudentDetail {
  id: string
  emailMasked: string
  displayName: string
  status: StudentStatus
  role: UserRole
  timezone: string
  locale: Locale
  createdAt: string
  lastLoginAt?: string
  activeSessionCount: number
}

export interface PageMeta {
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface StudentListData {
  items: StudentSummary[]
  page: PageMeta
}

export interface StudentStatusUpdateRequest {
  status: StudentStatus
  reason?: string
  /** 打开弹窗时页面渲染的旧状态；与库中旧状态不一致时服务端返回 409 STUDENT_STATUS_CONFLICT。 */
  expectedStatus?: StudentStatus
}

/** 管理员账号管理（T53b/T54）；字段与 contracts/openapi/platform.yaml 的 AdminAccount tag 逐项对齐。 */
export type AccountRole = 'STUDENT' | 'ADMIN'
export type AccountStatus = 'PENDING' | 'ACTIVE' | 'DISABLED' | 'LOCKED'

export interface AdminAccountItem {
  userId: string
  email: string
  displayName: string
  role: AccountRole
  status: AccountStatus
  mustChangePassword: boolean
  failedLoginCount: number
  lockedUntil: string | null
  createdAt: string
  lastActiveAt: string | null
}

export interface AdminAccountCounts {
  pending: number
  active: number
  disabled: number
  locked: number
}

export interface AdminAccountPage {
  page: number
  pageSize: number
  total: number
  totalPages: number
}

export interface AdminAccountListData {
  items: AdminAccountItem[]
  page: AdminAccountPage
  counts: AdminAccountCounts
}

export interface AdminAccountCreatedData {
  account: AdminAccountItem
  initialPassword: string
}

export interface AccountSessionsRevokedData {
  revoked: boolean
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

export interface PasswordChangedData {
  changed: boolean
}

/** 管理员题库管理；字段与 contracts/openapi/platform.yaml 的 AdminPractice tag 逐项对齐。 */
export type AdminPracticeSkill = 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING'
export type AdminPracticeLevel = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2'
export type AdminPracticeLicenseStatus = 'LICENSED' | 'INTERNAL' | 'UNRATED'
/** 题库与试卷共用同一套题型枚举（T84：不再各自定义一份，统一引用 PaperQuestionType）。 */
export type AdminPracticeQuestionType = PaperQuestionType
export type AdminTrueFalseValue = 'TRUE' | 'FALSE' | 'NOT GIVEN'
export type AdminYesNoValue = 'YES' | 'NO' | 'NOT GIVEN'
export type AdminSpeakingPart = 'PART1' | 'PART2' | 'PART3'

/** 管理端题组管理（T42）；字段与 /api/v1/admin/question-sets 响应一致。 */
export type AdminQuestionSetDifficulty = 'EASY' | 'MEDIUM' | 'HARD'

export interface AdminQuestionSetItem {
  id: string
  title: string
  skill: AdminPracticeSkill
  partLabel: string | null
  paperTitle: string | null
  sourceLabel: string | null
  scene: string | null
  difficulty: AdminQuestionSetDifficulty | null
  published: boolean
  sortOrder: number
  questionCount: number
  updatedAt: string
  instructions: string | null
  hasAudio: boolean
}

export interface AdminQuestionSetPageData {
  items: AdminQuestionSetItem[]
  page: number
  pageSize: number
  total: number
}

export interface PatchAdminQuestionSetRequest {
  title?: string
  scene?: string | null
  difficulty?: AdminQuestionSetDifficulty | '' | null
  published?: boolean
  sortOrder?: number
  partLabel?: string | null
  instructions?: string | null
  passageText?: string | null
  sourceLabel?: string | null
  audioUrl?: string | null
  level?: AdminPracticeLevel
}

export interface CreateAdminQuestionSetRequest {
  title: string
  skill: AdminPracticeSkill
  level: AdminPracticeLevel
  licenseStatus?: AdminPracticeLicenseStatus
  audioUrl?: string | null
  partLabel?: string | null
  instructions?: string | null
  passageText?: string | null
  scene?: string | null
  difficulty?: AdminQuestionSetDifficulty | '' | null
  sortOrder?: number
  published?: boolean
  sourceLabel?: string | null
}

export interface AdminQuestionSetQuestionBrief {
  number: number
  type: string
  typeLabel: string
  promptExcerpt: string
}

export interface AdminQuestionSetLibraryDetail {
  id: string
  title: string
  skill: AdminPracticeSkill
  level: AdminPracticeLevel
  partLabel: string | null
  instructions: string | null
  passageText: string | null
  audioUrl: string | null
  scene: string | null
  difficulty: AdminQuestionSetDifficulty | null
  published: boolean
  sortOrder: number
  sourceLabel: string | null
  paperTitle: string | null
  questionCount: number
  updatedAt: string
  questions: AdminQuestionSetQuestionBrief[]
}

export interface AdminQuestionSetDeleted {
  deleted: boolean
}

export interface AdminQuestionDeleted {
  deleted: boolean
}

/** 试卷 / 真题模拟相关枚举与 DTO，字段与 OpenAPI 的 ExamPaper tag 逐项对齐。 */
export type PaperSkill = 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING'
export type ExamModule = 'ACADEMIC' | 'GENERAL_TRAINING'
export type PaperLicenseStatus = 'LICENSED' | 'INTERNAL' | 'UNRATED'
export type PaperQuestionType =
  | 'SINGLE_CHOICE'
  | 'MULTIPLE_ANSWER'
  | 'TRUE_FALSE_NOT_GIVEN'
  | 'YES_NO_NOT_GIVEN'
  | 'MATCHING'
  | 'COMPLETION'
  | 'SHORT_ANSWER'
  | 'ESSAY'
  | 'SPEAKING_PROMPT'
export type PaperSpeakingPart = 'PART1' | 'PART2' | 'PART3'

/** 整卷题目的 content_json 反序列化结构；T30 的分组字段均可缺省。 */
export interface PaperQuestionContent {
  prompt: string
  options?: string[]
  bulletPoints?: string[]
  pool?: string[]
  minWords?: number | null
  part?: PaperSpeakingPart | null
  number?: number | null
  groupKey?: string | null
  groupTitle?: string | null
  groupInstructions?: string | null
  sharedText?: string | null
  imageUrl?: string | null
  blankCount?: number | null
  /** 契约之外的客户端扩展字段：多选上限与简答题词数提示（后端忽略未知字段）。 */
  maxChoices?: number | null
  maxWords?: number | null
}

export interface PaperSkillLastResult {
  correct: number
  total: number
  percent: number | null
  band: number | null
  submittedAt: string | null
  /** 这次成绩对应的作答记录编号，用于直接打开解析页。 */
  sessionId?: string | null
}

export interface PaperSkillSummary {
  skill: PaperSkill
  questionCount: number
  partCount: number
  durationSeconds: number
  attempts?: number
  lastResult?: PaperSkillLastResult | null
  inProgressSessionId?: string | null
}

export interface PaperSummary {
  id: string
  title: string
  module: ExamModule
  licenseStatus: PaperLicenseStatus
  description?: string | null
  sourceLabel?: string | null
  skills: PaperSkillSummary[]
}

export interface PaperListData {
  items: PaperSummary[]
}

export interface PaperSessionQuestion {
  id: string
  number: number
  seq: number
  type: PaperQuestionType
  content: PaperQuestionContent
}

export interface PaperPart {
  id: string
  partLabel?: string | null
  partOrder: number
  title: string
  instructions?: string | null
  passageText?: string | null
  audioUrl?: string | null
  questions: PaperSessionQuestion[]
}

export interface PaperDraftAnswer {
  questionId: string
  number: number
  value?: string | null
  values?: string[] | null
}

export interface PaperSessionData {
  sessionId: string
  paperId: string
  paperTitle: string
  skill: PaperSkill
  status?: 'IN_PROGRESS' | 'SUBMITTED' | string
  timeLimitSeconds: number
  startedAt: string
  parts: PaperPart[]
  answers: PaperDraftAnswer[]
}

export interface StartPaperSessionRequest {
  skill: PaperSkill
}

export interface PaperAnswerInput {
  questionNumber: number
  value?: string
  values?: string[]
}

export interface SavePaperAnswersRequest {
  answers: PaperAnswerInput[]
}

export interface SavePaperAnswersData {
  savedCount: number
}

export interface SubmitPaperRequest {
  answers?: PaperAnswerInput[]
}

export interface PaperResultQuestion {
  number: number
  type: PaperQuestionType
  correct: boolean | null
  gradable: boolean
  yourAnswer: string | string[] | null
  correctAnswer: string | string[] | null
  explanation: string | null
}

export interface PaperResultPart {
  partLabel: string | null
  questions: PaperResultQuestion[]
}

export interface PaperResultData {
  sessionId: string
  skill: PaperSkill
  submittedAt: string
  elapsedSeconds: number | null
  totalQuestions: number
  gradableCount: number
  correctCount: number
  scorePercent: number | null
  estimatedBand: number | null
  parts: PaperResultPart[]
}

export interface AdminPaperSummary {
  id: string
  title: string
  module: ExamModule
  licenseStatus: PaperLicenseStatus
  description?: string | null
  sourceLabel?: string | null
  createdAt: string
  skills: PaperSkillSummary[]
  questionCount: number
}

export interface AdminPaperListData {
  items: AdminPaperSummary[]
  page: PageMeta
}

export interface AdminPaperQuestion {
  id: string
  number: number
  seq: number
  type: PaperQuestionType
  content: string
  answer: string
  explanation: string | null
}

export interface AdminPaperTypeCount {
  type: PaperQuestionType
  count: number
}

export interface AdminPaperPart {
  id: string
  skill: PaperSkill
  partOrder: number
  partLabel: string | null
  title: string
  level: AdminPracticeLevel
  instructions: string | null
  passageText: string | null
  audioUrl: string | null
  durationSeconds: number | null
  questionCount: number
  typeDistribution: AdminPaperTypeCount[]
  questions: AdminPaperQuestion[]
}

export interface AdminPaperDetail {
  id: string
  title: string
  module: ExamModule
  licenseStatus: PaperLicenseStatus
  description?: string | null
  sourceLabel?: string | null
  createdAt: string
  questionCount: number
  skills: PaperSkillSummary[]
  parts: AdminPaperPart[]
}

export interface AdminPaperData {
  paper: AdminPaperDetail
}

export interface CreateAdminPaperRequest {
  title: string
  module: ExamModule
  licenseStatus?: PaperLicenseStatus
  description?: string | null
  sourceLabel?: string | null
}

export interface PatchAdminPaperRequest {
  title?: string
  module?: ExamModule
  licenseStatus?: PaperLicenseStatus
  description?: string | null
  sourceLabel?: string | null
}

export interface CreateAdminPaperQuestionRequest {
  number: number
  type: PaperQuestionType
  content: string
  answer: string
  explanation?: string | null
}

export interface CreateAdminPaperPartRequest {
  skill: PaperSkill
  partOrder: number
  partLabel?: string | null
  title: string
  level: AdminPracticeLevel
  instructions?: string | null
  passageText?: string | null
  audioUrl?: string | null
  durationSeconds?: number | null
  questions: CreateAdminPaperQuestionRequest[]
}

export interface AdminPaperPartCreated {
  partId: string
  questionCount: number
}

export interface AdminPaperDeleted {
  id: string
}

/** T58 题目对象（所有新增题目接口共用）；content / answer / explanation 为对象而非 JSON 字符串。 */
export interface AdminQuestionExplanation {
  text: string
}

export interface AdminQuestionContent {
  prompt: string
  options: string[]
  bulletPoints: string[]
  pool: string[]
  minWords?: number | null
  part?: AdminSpeakingPart | null
  number?: number | null
  groupKey?: string | null
  groupTitle?: string | null
  groupInstructions?: string | null
  sharedText?: string | null
  imageUrl?: string | null
  blankCount?: number | null
}

export interface AdminQuestionAnswer {
  value?: string | null
  values?: string[]
}

export interface AdminQuestionBody {
  number?: number | null
  type: PaperQuestionType
  content: AdminQuestionContent
  answer: AdminQuestionAnswer
  explanation?: AdminQuestionExplanation | null
}

export interface AdminQuestionCreated {
  id: string
  number: number
  seq: number
  type: PaperQuestionType
  content: AdminQuestionContent
  answer: AdminQuestionAnswer
  explanation?: AdminQuestionExplanation | null
}

export interface CreateQuestionSetWithQuestionsRequest {
  skill: AdminPracticeSkill
  title: string
  level?: AdminPracticeLevel
  instructions?: string | null
  passageText?: string | null
  audioUrl?: string | null
  durationSeconds?: number | null
  topic?: string | null
  questions?: AdminQuestionBody[]
}

export interface BankQuestionSelection {
  questionSetId?: string | null
  questionIds: string[]
}

export interface ExtractQuestionResult {
  questionSetId: string
  title: string
}

export interface AdminPaperPartQuestionsAdded {
  added: number
  part: AdminPaperPart
}

export interface AdminPaperPartDeleted {
  partId: string
  deleted: boolean
}

export interface AdminPaperPackagePaper {
  title: string
  module: ExamModule
  source?: string | null
  sourceRef?: string | null
  difficulty?: AdminQuestionSetDifficulty | null
  description?: string | null
}

export interface AdminPaperPackagePart {
  skill: PaperSkill
  partOrder: number
  partLabel?: string | null
  title: string
  level: AdminPracticeLevel
  instructions?: string | null
  passageText?: string | null
  audioUrl?: string | null
  durationSeconds?: number | null
  questions: AdminQuestionBody[]
}

export interface AdminPaperPackage {
  formatVersion: 1
  paper: AdminPaperPackagePaper
  parts: AdminPaperPackagePart[]
}

/** 背单词（T33）；字段与 contracts/openapi/platform.yaml 的 Vocabulary / AdminVocabulary tag 逐项对齐。 */
export type VocabularyLevel = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2'
export type ReviewResult = 'KNOWN' | 'UNSURE' | 'FORGOT'

export interface VocabularyFavorite {
  id: string
  wordId: string
  note: string | null
  createdAt: string
}

export interface VocabularyFavoriteItem {
  wordId: string
  word: string
  phonetic: string | null
  meaningZh: string
  meaningEn: string | null
  note: string | null
  createdAt: string
}

export interface VocabularyFavoriteListData {
  items: VocabularyFavoriteItem[]
  total: number
}

export type VocabularyNotebookSource = 'FAVORITE' | 'FORGOT'

export interface VocabularyNotebookItem {
  wordId: string
  word: string
  phonetic: string | null
  meaningZh: string
  /** 英文释义，让生词本能直接看到「英文怎么解释这个词」。 */
  meaningEn?: string | null
  /** 常用搭配，例如 make a decision。 */
  collocation?: string | null
  /** 例句原文。 */
  exampleSentence?: string | null
  /** 例句中文翻译。 */
  exampleTranslation?: string | null
  /** 词性，例如 n. / adj.；词条没有时为空。 */
  partOfSpeech?: string | null
  /** 英式音标。 */
  phoneticUk?: string | null
  /** 美式音标。 */
  phoneticUs?: string | null
  /** 英式发音音频地址（相对路径），没有音频时为空。 */
  audioUkUrl?: string | null
  /** 美式发音音频地址（相对路径），没有音频时为空。 */
  audioUsUrl?: string | null
  /** 词条配图（相对路径）；目前只有具体名词有，抽象词为空。 */
  illustrationUrl?: string | null
  /** CEFR 难度等级。 */
  cefr?: VocabularyLevel | null
  /** 词条主题（管理员维护的原始值，例如 EDUCATION）。 */
  topic?: string | null
  /** 主题中文名，未分类的词返回「未分类」。 */
  topicLabel?: string | null
  /** 词条标签，管理端维护，可能为空数组。 */
  tags?: string[]
  source: VocabularyNotebookSource
  /** 最近一次复习时间；只收藏还没学过时为 null。 */
  lastReviewedAt?: string | null
  /** 收藏（加入生词本）时间；服务端没返回时为 null。 */
  favoritedAt?: string | null
  mastery?: VocabularyMastery
  /** 所属生词分类；未分类时为 null。 */
  folderId?: string | null
  folderName?: string | null
}

/** 生词本分类：由学员自己创建，未分类不占分类行。 */
export interface VocabularyFolder {
  id: string
  name: string
  wordCount: number
}

export interface VocabularyFolderListData {
  items: VocabularyFolder[]
  total: number
}

/** 标签字典：由管理员维护，前端不再硬编码话题列表。 */
export interface VocabularyTag {
  tagId: string
  name: string
  wordCount: number
}

export interface VocabularyTagListData {
  items: VocabularyTag[]
}

/** 词书适用的考试类型，对应 vocab_books.exam_type（V36），建书时缺省 IELTS。 */
export type VocabularyExamType = 'IELTS' | 'TOEFL' | 'GRE' | 'CET4' | 'CET6'

/** 词书：同一批单词可分属多本词书，学员可以同时选多本，每本有自己的学习计划与进度。 */
export interface VocabularyCatalogItem {
  bookId: string
  name: string
  description: string | null
  level: string | null
  examType: VocabularyExamType
  /** 预设词书（后端内置）为 true，学员自建为 false。 */
  preset: boolean
  totalWords: number
  learned: number
  mastered: number
  due: number
  /** 后端算好的整数百分比，前端直接显示，避免各自四舍五入不一致。 */
  progress: number
  selected: boolean
  /** 仅表示统计口径的默认书，不影响能不能学。 */
  active: boolean
  newPerDay: number | null
  reviewPerDay: number | null
  targetRetention: number | null
  listenEnabled: boolean | null
  spellingEnabled: boolean | null
  studyScope: VocabularyStudyScope | null
  /** 当前学员自建的书（owner = 自己且非内置）才为 true，据此显示改名/加词/删书入口。 */
  editable: boolean
}

/** POST /v1/vocabulary/custom-books 与 PATCH /v1/vocabulary/custom-books/{bookId}。 */
export interface VocabularyCustomBookRequest {
  name?: string
  description?: string | null
  level?: string | null
  examType?: VocabularyExamType
}

/** 自建词书里的一条词（GET /v1/vocabulary/custom-books/{bookId}/words）。 */
export interface VocabularyCustomBookWordItem {
  wordId: string
  word: string
  partOfSpeech: string | null
  meaningCn: string
}

/** 词汇模块入口状态：决定「能不能直接开始背单词」。 */
export type VocabularyEntryState = 'NO_BOOK' | 'BOOK_EMPTY' | 'READY' | 'ALL_DONE'

export interface VocabularyPlanSummary {
  newPerDay: number
  newDone: number
  reviewPerDay: number
  reviewDone: number
  targetRetention: number
  listenEnabled: boolean
  spellingEnabled: boolean
  studyScope: VocabularyStudyScope
}

export interface VocabularyAvailability {
  newWords: number
  dueReviews: number
  mistakes: number
  masteredDue: number
}

export interface VocabularyTotals {
  totalWords: number
  learned: number
  mastered: number
  dueToday: number
}

export interface VocabularyEntryData {
  state: VocabularyEntryState
  selectedBookIds: string[]
  activeBookId: string | null
  activeBookName: string | null
  plan: VocabularyPlanSummary | null
  available: VocabularyAvailability | null
  totals: VocabularyTotals
}

export interface VocabularyBookCatalogData {
  items: VocabularyCatalogItem[]
  activeBookId: string | null
  selectedBookIds: string[]
  state: VocabularyEntryState
}

/** PUT /v1/vocabulary/books：提交的集合就是最终选择，未提交的书会被取消选择。 */
export interface VocabularyBookSelectionRequest {
  bookIds: string[]
  activeBookId?: string | null
}

export interface AdminVocabularyTag {
  tagId: string
  name: string
  wordCount: number
  builtIn: boolean
}

export interface AdminVocabularyTagListData {
  items: AdminVocabularyTag[]
}

export interface AdminVocabularyBook {
  bookId: string
  slug: string
  name: string
  description: string | null
  examType: VocabularyExamType
  level: string | null
  wordCount: number
  source: string | null
  sortOrder: number
  builtIn: boolean
  createdAt: string
  updatedAt: string
}

export interface AdminVocabularyBookListData {
  items: AdminVocabularyBook[]
}

/** POST / PATCH /api/v1/admin/vocabulary/books：PATCH 省略的字段保持原值，空串清空可空文本。 */
export interface AdminVocabularyBookRequest {
  name?: string
  description?: string | null
  examType?: VocabularyExamType | null
  level?: string | null
  source?: string | null
  sortOrder?: number | null
}

export type VocabularyTopic =
  | 'EDUCATION'
  | 'ENVIRONMENT'
  | 'HEALTH'
  | 'TECHNOLOGY'
  | 'SOCIETY'
  | 'WORK'
  | 'TRAVEL'
  | 'MEDIA'
  | 'CULTURE'
  | 'GOVERNMENT'
  | 'ECONOMY'
  | 'DAILY_LIFE'

export type FsrsRating = 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'

export type VocabularyStudyMode =
  | 'MEANING_CHOICE'
  | 'LISTEN_CHOICE'
  | 'SPELLING'
  | 'FLASHCARD'
  /** 语境填词：给例句挖空，根据语境和中文释义把单词拼出来。 */
  | 'CLOZE'

export type VocabularyStudyState = 'NEW' | 'LEARNING' | 'REVIEW' | 'RELEARNING'

export type VocabularyMastery = 'NEW' | 'LEARNING' | 'MASTERED'

export interface VocabularyDistractor {
  wordId: string
  word: string
  meaningCn: string
}

export interface VocabularyStudyItem {
  wordId: string
  word: string
  phoneticUk: string | null
  phoneticUs: string | null
  partOfSpeech: string | null
  meaningCn: string
  meaningEn: string | null
  exampleSentence: string | null
  exampleTranslation: string | null
  topic: VocabularyTopic | null
  topicLabel: string
  cefr: VocabularyLevel | null
  collocation: string | null
  illustrationUrl: string | null
  audioUkUrl: string | null
  audioUsUrl: string | null
  isNew: boolean
  dueAt: string | null
  distractors: VocabularyDistractor[]
  /** 该词是否已在当前学员的生词本里（收藏）。 */
  favorited?: boolean
  /** 该词挂的标签名，管理员维护，可能为空。 */
  tags?: string[]
}

/** 一次学习任务的来源：新词 / 到期复习 / 混排。错词强化与已掌握复习走各自的接口。 */
export type VocabularyTaskSource = 'MIXED' | 'NEW' | 'REVIEW'

export interface VocabularyQueueData {
  source: VocabularyTaskSource
  dueCount: number
  newCount: number
  dailyNewLimit: number
  dailyReviewLimit: number
  newDoneToday: number
  reviewDoneToday: number
  items: VocabularyStudyItem[]
}

/** 每日复习队列：只从学过的词里抽，今天到期的排前面。 */
export interface VocabularyReviewQueueData {
  /** 学过的词总量（有复习记录）。 */
  learnedCount: number
  /** 今天到期需要复习的词数。 */
  dueCount: number
  items: VocabularyStudyItem[]
}

export interface VocabularyAnswerData {
  state: VocabularyStudyState
  stability: number
  difficulty: number
  intervalDays: number
  dueAt: string
}

export interface VocabularyStateCounts {
  NEW: number
  LEARNING: number
  REVIEW: number
  RELEARNING: number
}

export interface VocabularyTopicStat {
  /** 标签名（话题改成管理员可维护的标签后，这里是标签原文）。 */
  topic: string
  label: string
  total: number
  mastered: number
}

export interface VocabularyHeatmapEntry {
  date: string
  count: number
}

export interface VocabularyStatsData {
  totalWords: number
  learned: number
  mastered: number
  dueToday: number
  newToday: number
  streakDays: number
  targetRetention: number
  newPerDay: number
  byState: VocabularyStateCounts
  byTopic: VocabularyTopicStat[]
  heatmap: VocabularyHeatmapEntry[]
}

/** 学习范围：整本书 / 只学没学过的词 / 只学自己收藏的词。 */
export type VocabularyStudyScope = 'ALL' | 'UNLEARNED' | 'FAVORITES'

/** 一本词书的学习计划；字段都可选，未传的沿用原值。 */
export interface VocabularySettings {
  newPerDay?: number
  reviewPerDay?: number
  targetRetention?: number
  listenEnabled?: boolean
  spellingEnabled?: boolean
  studyScope?: VocabularyStudyScope
}

/** 保存后的计划（后端返回完整字段）。 */
export interface VocabularySettingsData {
  bookId: string
  newPerDay: number
  reviewPerDay: number
  targetRetention: number
  listenEnabled: boolean
  spellingEnabled: boolean
  studyScope: VocabularyStudyScope
}

export interface VocabularyLibraryItem {
  wordId: string
  word: string
  phoneticUk: string | null
  phoneticUs: string | null
  partOfSpeech: string | null
  meaningCn: string
  meaningEn: string | null
  exampleSentence: string | null
  exampleTranslation: string | null
  topic: VocabularyTopic | null
  topicLabel: string
  cefr: VocabularyLevel | null
  collocation: string | null
  illustrationUrl: string | null
  audioUkUrl: string | null
  audioUsUrl: string | null
  state: VocabularyStudyState
  stability: number
  mastered: boolean
  /** 该词挂的标签名，管理员维护，可能为空。 */
  tags?: string[]
}

export interface VocabularyLibraryData {
  items: VocabularyLibraryItem[]
  page: PageMeta
}

export interface VocabularyNotebookData {
  items: VocabularyNotebookItem[]
  total: number
}

/** 错词本里的一个词：答错过且还没连续答对 2 次。 */
export interface VocabularyMistakeItem {
  wordId: string
  word: string
  phonetic: string | null
  meaningZh: string
  meaningEn: string | null
  collocation: string | null
  exampleSentence: string | null
  exampleTranslation: string | null
  cefr: VocabularyLevel | null
  audioUkUrl: string | null
  audioUsUrl: string | null
  /** 词条配图（相对路径）；只有具体名词有，抽象词为 null。 */
  illustrationUrl?: string | null
  wrongCount: number
  correctStreak: number
  lastWrongAt: string | null
  lastReviewedAt: string | null
  mastered: boolean
  favorited: boolean
  tags: string[]
}

export interface VocabularyMistakeListData {
  items: VocabularyMistakeItem[]
  /** 当前错词本里还保留的词数。 */
  total: number
  /** 曾经答错、后来连续答对 2 次已移出错词本的词数。 */
  clearedCount: number
}

export interface VocabularyMistakeQueueData {
  total: number
  clearedCount: number
  items: VocabularyStudyItem[]
}

/** 薄弱话题：答错情况按标签（话题）聚合。 */
export interface VocabularyWeakTag {
  tag: string
  totalWords: number
  learned: number
  mastered: number
  wrongWords: number
  attempts: number
  wrongAnswers: number
  /** 近 30 天该话题正确率；没有作答记录时为 null。 */
  accuracyPercent: number | null
}

export interface VocabularyMistakeBrief {
  wordId: string
  word: string
  meaningZh: string
  wrongCount: number
}

export interface VocabularyDiagnosisData {
  totalLearned: number
  activeMistakes: number
  clearedMistakes: number
  /** 近 30 天作答次数与答对次数。 */
  attempts: number
  correctAnswers: number
  accuracyPercent: number | null
  weakTags: VocabularyWeakTag[]
  weakWords: VocabularyMistakeBrief[]
}

export type VocabularyReportPeriod = 'week' | 'month'

export interface VocabularyReportDaily {
  /** 学员本地日期 yyyy-MM-dd。 */
  date: string
  newWords: number
  answers: number
  correctAnswers: number
}

export interface VocabularyReportTotals {
  newWords: number
  answers: number
  correctAnswers: number
  accuracyPercent: number | null
  studyDays: number
  learnedNow: number
  masteredNow: number
  streakDays: number
}

export interface VocabularyReportPrevious {
  newWords: number
  answers: number
  correctAnswers: number
  accuracyPercent: number | null
}

export interface VocabularyReportWeakTag {
  tag: string
  attempts: number
  wrongAnswers: number
  accuracyPercent: number | null
}

export interface VocabularyReportTopWord {
  wordId: string
  word: string
  meaningZh: string
  wrongCount: number
}

export interface VocabularyReportData {
  period: VocabularyReportPeriod
  offset: number
  startDate: string
  endDate: string
  totals: VocabularyReportTotals
  previous: VocabularyReportPrevious
  daily: VocabularyReportDaily[]
  weakTags: VocabularyReportWeakTag[]
  topWords: VocabularyReportTopWord[]
}

export interface AdminVocabularyWord {
  wordId: string
  word: string
  phonetic: string | null
  partOfSpeech: string | null
  meaningCn: string
  meaningEn: string | null
  exampleSentence: string | null
  exampleTranslation: string | null
  tags: string | null
  /** 该词挂的标签（可在管理端自由新增、改名）。 */
  tagNames: string[]
  /** 该词归属的词书（可在管理端编辑）。 */
  books: AdminVocabularyBookRef[]
  level: VocabularyLevel | null
  createdAt: string
  updatedAt: string
}

export interface AdminVocabularyBookRef {
  bookId: string
  name: string
}

export interface AdminVocabularyListData {
  items: AdminVocabularyWord[]
  page: PageMeta
}

export interface CreateAdminVocabularyWordRequest {
  word: string
  phonetic?: string | null
  partOfSpeech?: string | null
  meaningCn: string
  meaningEn?: string | null
  exampleSentence?: string | null
  exampleTranslation?: string | null
  tags?: string | null
  /** 标签名列表；未知标签会自动新建。 */
  tagNames?: string[] | null
  /** 所属词书 id 列表；省略表示暂不放进任何词书。 */
  bookIds?: string[] | null
  level?: VocabularyLevel | null
}

export interface UpdateAdminVocabularyWordRequest {
  word?: string
  phonetic?: string | null
  partOfSpeech?: string | null
  meaningCn?: string
  meaningEn?: string | null
  exampleSentence?: string | null
  exampleTranslation?: string | null
  tags?: string | null
  /** 标签名列表；省略表示不改，传空数组表示清空标签。 */
  tagNames?: string[] | null
  /** 所属词书 id 列表；省略表示不改归属，传空数组表示移出全部词书。 */
  bookIds?: string[] | null
  /** 省略或 null 保留原等级，空串清空等级，其余必须为有效 CEFR 等级。 */
  level?: VocabularyLevel | '' | null
}

export interface AdminVocabularyDeleted {
  wordId: string
}

export interface ImportVocabularyResult {
  imported: number
  skipped: number
}

/** 学习目标（T38）；字段与 contracts/openapi/platform.yaml 的 Goals tag 逐项对齐。 */
export interface LearningGoals {
  targetOverall: number | null
  targetListening: number | null
  targetReading: number | null
  targetWriting: number | null
  targetSpeaking: number | null
  examDate: string | null
  dailyMinutes: number | null
  daysUntilExam: number | null
  updatedAt: string | null
}

/** PUT /api/v1/goals 整份覆盖请求体；未设置或清空的字段一律传 null。 */
export interface UpdateGoalsRequest {
  targetOverall: number | null
  targetListening: number | null
  targetReading: number | null
  targetWriting: number | null
  targetSpeaking: number | null
  examDate: string | null
  dailyMinutes: number | null
}

/** 学员仪表盘（T38）；字段与 contracts/openapi/platform.yaml 的 Dashboard tag 逐项对齐。 */
export interface DashboardToday {
  vocabReviewed: number
  vocabTarget: number
  questionsAnswered: number
  papersStarted: number
}

export interface DashboardOverall {
  papersCompleted: number
  questionsAnswered: number
  correctRate: number | null
}

export interface DashboardSkillStat {
  skill: PaperSkill
  answered: number
  /** 该技能已提交（SUBMITTED）的练习 / 整卷会话数。 */
  submittedSessions: number
  correct: number
  accuracy: number | null
}

export interface DashboardRecentSession {
  sessionId: string
  title: string
  skill: PaperSkill
  submittedAt: string
  scorePercent: number | null
  correctCount: number
  totalCount: number
  gradable: boolean
  /** 整卷（真题模拟）会话的试卷 id；题型精练会话为 null。 */
  paperId: string | null
  /** 题型精练会话的题组 id；整卷会话为 null。 */
  questionSetId: string | null
}

export interface DashboardData {
  goals: LearningGoals
  today: DashboardToday
  overall: DashboardOverall
  bySkill: DashboardSkillStat[]
  recentSessions: DashboardRecentSession[]
}

/** 写作批改（T39）；字段与 contracts/openapi/platform.yaml 的 Writing tag 逐项对齐。 */
export type WritingTaskType = 'TASK1' | 'TASK2'
export type WritingReviewStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED'
export type WritingCriterionKey =
  'TASK_ACHIEVEMENT' | 'COHERENCE_COHESION' | 'LEXICAL_RESOURCE' | 'GRAMMATICAL_RANGE_ACCURACY'

export interface WritingCriterion {
  criterion: WritingCriterionKey | string
  label: string
  estimate: number
  comment: string
}

export interface WritingIssue {
  criterion: WritingCriterionKey | string
  message: string
  evidence: string
}

export interface WritingLanguageExample {
  original: string
  suggestion: string
  reason: string
}

export interface WritingReport {
  overallEstimate: number
  confidenceOrLimitations: string
  wordCount: number
  paragraphCount: number
  criteria: WritingCriterion[]
  strengths: string[]
  issues: WritingIssue[]
  actionableSuggestions: string[]
  languageExamples: WritingLanguageExample[]
}

export interface SubmitWritingReviewRequest {
  taskType: WritingTaskType
  promptText: string
  essayText: string
  sessionId?: string | null
  questionId?: string | null
  rootId?: string | null
}

export interface SubmitWritingReviewResponse {
  reviewId: string
  status: WritingReviewStatus
}

export interface ReviseWritingReviewRequest {
  essayText: string
}

export interface WritingReviewStatusData {
  id: string
  status: WritingReviewStatus
  taskType: WritingTaskType
  wordCount: number
  version: number
  rootId: string | null
  createdAt: string
  completedAt: string | null
  report: WritingReport | null
}

export interface WritingReviewListItem {
  id: string
  status: WritingReviewStatus
  taskType: WritingTaskType
  wordCount: number
  version: number
  createdAt: string
  overallEstimate: number | null
}

export interface WritingReviewListData {
  items: WritingReviewListItem[]
}

export interface WritingComparisonCriterion {
  criterion: WritingCriterionKey | string
  label: string
  estimate: number
}

export interface WritingComparisonSide {
  version: number
  overallEstimate: number
  wordCount: number
  criteria: WritingComparisonCriterion[]
}

export interface WritingComparisonCriterionDelta {
  criterion: WritingCriterionKey | string
  from: number | null
  to: number | null
}

export interface WritingComparisonDelta {
  overall: number
  wordCount: number
  criteria: WritingComparisonCriterionDelta[]
}

export interface WritingComparison {
  current: WritingComparisonSide | null
  previous: WritingComparisonSide | null
  deltas: WritingComparisonDelta | null
}

/** 运维端（T52）；字段与 /api/v1/ops/** 响应逐项对齐。 */
export type OpsEventLevel = 'INFO' | 'WARN' | 'ERROR'
export type OpsEventType = 'HTTP_REQUEST' | 'HTTP_SLOW' | 'HTTP_CLIENT_ERROR' | 'HTTP_SERVER_ERROR'

export interface OpsEventItem {
  eventId: string
  occurredAt: string
  level: OpsEventLevel
  eventType: OpsEventType
  source: string
  actorUserId: string | null
  actorRole: string | null
  httpMethod: string | null
  httpPath: string | null
  httpStatus: number | null
  durationMs: number | null
  traceId: string | null
  clientIp: string | null
  message: string
}

export interface OpsEventDetail extends OpsEventItem {
  detail: Record<string, unknown> | null
}

export interface OpsPageMeta {
  page: number
  pageSize: number
  total: number
  totalPages: number
}

export interface OpsEventCounts {
  info: number
  warn: number
  error: number
  total: number
}

export interface OpsEventListData {
  items: OpsEventItem[]
  page: OpsPageMeta
  counts: OpsEventCounts
}

export interface OpsMetricsTotals {
  requests: number
  errors: number
  errorRate: number
  slowRequests: number
  avgDurationMs: number
  p95DurationMs: number
}

export interface OpsLevelCount {
  level: OpsEventLevel
  count: number
}

export interface OpsSeriesPoint {
  bucketStart: string
  requests: number
  errors: number
  avgDurationMs: number
}

export interface OpsSlowPath {
  method: string
  path: string
  count: number
  avgDurationMs: number
  maxDurationMs: number
  errorCount: number
}

export interface OpsErrorPath {
  method: string
  path: string
  count: number
  lastStatus: number | null
  lastMessage: string
}

export interface OpsTypeCount {
  eventType: OpsEventType
  count: number
}

export interface OpsMetrics {
  windowHours: number
  generatedAt: string
  totals: OpsMetricsTotals
  levels: OpsLevelCount[]
  series: OpsSeriesPoint[]
  slowestPaths: OpsSlowPath[]
  errorPaths: OpsErrorPath[]
  eventTypeCounts: OpsTypeCount[]
}

export type OpsHealthStatus = 'UP' | 'DEGRADED' | 'DOWN'

export interface OpsHealthComponent {
  name: string
  status: OpsHealthStatus
  detail: string
}

export interface OpsHealthCounters {
  eventsTotal: number
  eventsToday: number
  oldestEventAt: string | null
  retentionDays: number
}

export interface OpsHealth {
  status: OpsHealthStatus
  generatedAt: string
  components: OpsHealthComponent[]
  counters: OpsHealthCounters
}

export interface OpsPurged {
  deleted: number
  cutoffAt: string
}

export interface OpsRuntime {
  appVersion: string | null
  javaVersion: string | null
  javaVendor: string | null
  springBootVersion: string | null
  startedAt: string
  uptimeSeconds: number
  osName: string | null
  osArch: string | null
  processors: number
  heapUsedBytes: number
  heapMaxBytes: number
  nonHeapUsedBytes: number
  liveThreads: number
  peakThreads: number
  systemLoadAverage: number | null
}

export interface OpsStorageKind {
  kind: string
  files: number
  bytes: number
}

export interface OpsStorage {
  root: string
  files: number
  bytes: number
  truncated: boolean
  diskTotalBytes: number | null
  diskFreeBytes: number | null
  kinds: OpsStorageKind[]
}

export interface OpsDatabasePool {
  active: number
  idle: number
  total: number
  max: number
  waiting: number
}

export interface OpsTableSize {
  table: string
  rows: number
  dataBytes: number
  indexBytes: number
}

export interface OpsDatabase {
  version: string | null
  schemaVersion: string | null
  totalBytes: number
  pool: OpsDatabasePool | null
  tables: OpsTableSize[]
}

export interface OpsRedis {
  status: OpsHealthStatus
  detail: string | null
  version: string | null
  usedMemoryBytes: number | null
  maxMemoryBytes: number | null
  keys: number | null
  hitRate: number | null
  connectedClients: number | null
}

export interface OpsDependency {
  name: string
  status: OpsHealthStatus
  latencyMs: number
  detail: string
}

export interface OpsDataCounts {
  students: number
  admins: number
  ops: number
  users: number
  questionSets: number
  questions: number
  papers: number
  vocabWords: number
  assets: number
  auditLogs: number
  opsEvents: number
}

export interface OpsSystem {
  generatedAt: string
  runtime: OpsRuntime
  storage: OpsStorage
  database: OpsDatabase
  redis: OpsRedis
  dependencies: OpsDependency[]
  counts: OpsDataCounts
}

export type OpsAuditResult = 'SUCCESS' | 'FAILURE'

export interface OpsAuditItem {
  id: string
  occurredAt: string
  actorUserId: string | null
  actorEmail: string | null
  actorRole: string | null
  action: string
  targetUserId: string | null
  targetEmail: string | null
  result: OpsAuditResult
  ipAddress: string | null
  traceId: string | null
  note: string | null
}

export interface OpsAuditCounts {
  success: number
  failure: number
  total: number
}

export interface OpsAuditListData {
  items: OpsAuditItem[]
  page: OpsPageMeta
  counts: OpsAuditCounts
}

export type AssetKind = 'AUDIO' | 'IMAGE' | 'PDF'

export interface AssetItem {
  assetId: string
  kind: AssetKind
  url: string
  originalName: string
  sizeBytes: number
  mimeType: string
  checksumSha256: string
  createdAt: string
}

export interface AssetListData {
  items: AssetItem[]
  page: PageMeta
}

export interface AssetDeleted {
  assetId: string
}
