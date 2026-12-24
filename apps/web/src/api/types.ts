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
  | 'ADMIN_PRACTICE_PAPER_NOT_FOUND'
  | 'ADMIN_PRACTICE_PAPER_PART_CONFLICT'
  | 'ADMIN_PRACTICE_PAPER_HAS_SESSIONS'
  | 'VOCAB_WORD_NOT_FOUND'
  | 'ADMIN_VOCAB_WORD_NOT_FOUND'
  | 'ADMIN_VOCAB_WORD_EXISTS'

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

/** 管理员题库管理；字段与 contracts/openapi/platform.yaml 的 AdminPractice tag 逐项对齐。 */
export type AdminPracticeSkill = 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING'
export type AdminPracticeLevel = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2'
export type AdminPracticeLicenseStatus = 'LICENSED' | 'INTERNAL' | 'UNRATED'
export type AdminPracticeQuestionType =
  'SINGLE_CHOICE' | 'TRUE_FALSE_NOT_GIVEN' | 'SHORT_ANSWER' | 'ESSAY' | 'SPEAKING_PROMPT'
export type AdminTrueFalseValue = 'TRUE' | 'FALSE' | 'NOT GIVEN'
export type AdminSpeakingPart = 'PART1' | 'PART2' | 'PART3'

export interface AdminPracticeQuestionSetSummary {
  id: string
  title: string
  skill: AdminPracticeSkill
  level: AdminPracticeLevel
  audioUrl?: string | null
  questionCount: number
  licenseStatus: AdminPracticeLicenseStatus
  createdAt: string
}

export interface AdminPracticeQuestion {
  id: string
  seq: number
  type: AdminPracticeQuestionType
  content: string
  answer: string
  explanation: string | null
}

export interface AdminPracticeQuestionSetDetail extends AdminPracticeQuestionSetSummary {
  questions: AdminPracticeQuestion[]
}

export interface AdminPracticeQuestionSetListData {
  items: AdminPracticeQuestionSetSummary[]
}

export interface CreateAdminQuestionSetRequest {
  title: string
  skill: AdminPracticeSkill
  level: AdminPracticeLevel
  licenseStatus?: AdminPracticeLicenseStatus
  audioUrl?: string | null
}

export interface CreateAdminQuestionRequest {
  type: AdminPracticeQuestionType
  content: string
  answer: string
  explanation?: string | null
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

export interface PaperSkillSummary {
  skill: PaperSkill
  questionCount: number
  partCount: number
  durationSeconds: number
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

/** 背单词（T33）；字段与 contracts/openapi/platform.yaml 的 Vocabulary / AdminVocabulary tag 逐项对齐。 */
export type VocabularyLevel = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2'
export type ReviewResult = 'KNOWN' | 'UNSURE' | 'FORGOT'

export interface VocabularyItem {
  wordId: string
  word: string
  phonetic: string | null
  partOfSpeech: string | null
  meaningCn: string
  meaningEn: string | null
  exampleSentence: string | null
  exampleTranslation: string | null
  tags: string | null
  level: VocabularyLevel | null
  stage: number
  dueNow: boolean
}

export interface VocabularyTodayData {
  items: VocabularyItem[]
  dueCount: number
  newCount: number
  learnedCount: number
}

export interface VocabularyReviewData {
  wordId: string
  stage: number
  nextReviewAt: string
  correctCount: number
  wrongCount: number
}

export interface VocabularyProgressData {
  totalWords: number
  learningCount: number
  masteredCount: number
  dueCount: number
  todayReviewedCount: number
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
  level: VocabularyLevel | null
  createdAt: string
  updatedAt: string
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
