import { request } from './http'

/** 练习相关类型，字段与 contracts/openapi/platform.yaml 的 Practice tag 一一对应。 */
export type PracticeSkill = 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING'

export type PracticeQuestionType =
  | 'SINGLE_CHOICE'
  | 'MULTIPLE_ANSWER'
  | 'TRUE_FALSE_NOT_GIVEN'
  | 'YES_NO_NOT_GIVEN'
  | 'MATCHING'
  | 'COMPLETION'
  | 'SHORT_ANSWER'
  | 'ESSAY'
  | 'SPEAKING_PROMPT'

export type SpeakingPart = 'PART1' | 'PART2' | 'PART3'

export type PracticeDrillStatus = 'ALL' | 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED'

export type PracticeDifficulty = 'EASY' | 'MEDIUM' | 'HARD'

/** 题组最近一次已交卷练习的摘要；无自动判分题时 percent 为 null。 */
export interface PracticeDrillLastResult {
  sessionId?: string
  correct: number
  total: number
  percent: number | null
  submittedAt: string | null
}

export interface QuestionSetSummary {
  id: string
  title: string
  skill: PracticeSkill
  level: string
  audioUrl?: string | null
  scene?: string | null
  difficulty?: PracticeDifficulty | null
  questionCount: number
  questionTypes?: string[]
  passageText?: string | null
  instructions?: string | null
  paperId?: string | null
  paperTitle?: string | null
  sourceLabel?: string | null
  paperTestLabel?: string | null
  partLabel?: string | null
  published?: boolean
  attempts?: number
  lastResult?: PracticeDrillLastResult | null
  inProgressSessionId?: string | null
  bestPercent?: number | null
}

export interface QuestionSetListParams {
  skill?: PracticeSkill
  paperId?: string
  sourceLabel?: string
  questionType?: string
  scene?: string
  status?: PracticeDrillStatus
  limit?: number
}

export interface PracticeDrillFacet {
  value: string
  label: string
  count: number
}

export interface PracticeQuestionSetFacetsData {
  sources: PracticeDrillFacet[]
  scenes: PracticeDrillFacet[]
  types: PracticeDrillFacet[]
  total: number
}

export interface PracticeQuestion {
  id: string
  seq: number
  type: PracticeQuestionType
  prompt: string
  options: string[]
  minWords?: number | null
  part?: SpeakingPart | null
  bulletPoints?: string[]
}

export interface PracticeSession {
  id: string
  questionSetId: string
  status: 'IN_PROGRESS' | 'SUBMITTED'
  startedAt: string
  submittedAt: string | null
  totalQuestions: number
  correctCount: number | null
  elapsedSeconds: number | null
  scorePercent: number | null
}

export interface PracticeSessionData {
  session: PracticeSession
  questions: PracticeQuestion[]
}

export interface PracticeResultItem {
  questionId: string
  seq: number
  prompt: string
  givenAnswer: string | null
  correctAnswer: string | null
  correct: boolean | null
  gradable: boolean
  explanation: string | null
}

export interface PracticeResultData {
  result: {
    sessionId: string
    status: 'SUBMITTED'
    submittedAt: string
    totalQuestions: number
    correctCount: number
    scorePercent: number | null
    elapsedSeconds: number | null
  }
  items: PracticeResultItem[]
}

export interface SubmitAnswer {
  questionId: string
  answer: string
}

export interface PracticeHistoryItem {
  sessionId: string
  questionSetTitle: string
  /** 整卷记录可能返回的可选展示字段；旧接口不返回时按套题名展示。 */
  paperId?: string | null
  paperTitle?: string | null
  recordKind?: 'PAPER' | 'QUESTION_SET'
  skill: PracticeSkill | null
  submittedAt: string
  totalQuestions: number
  correctCount: number
  scorePercent: number | null
  elapsedSeconds: number
}

export interface PracticeHistoryData {
  items: PracticeHistoryItem[]
}

function buildQuestionSetQuery(params: QuestionSetListParams): string {
  const search = new URLSearchParams()
  if (params.skill) search.set('skill', params.skill)
  const paperId = params.paperId?.trim()
  if (paperId) search.set('paperId', paperId)
  const sourceLabel = params.sourceLabel?.trim()
  if (sourceLabel) search.set('sourceLabel', sourceLabel)
  const questionType = params.questionType?.trim()
  if (questionType) search.set('questionType', questionType)
  const scene = params.scene?.trim()
  if (scene) search.set('scene', scene)
  if (params.status && params.status !== 'ALL') search.set('status', params.status)
  if (params.limit !== undefined) search.set('limit', String(params.limit))
  return search.toString()
}

/** 学员练习接口：路径与字段严格对齐 OpenAPI 契约，userId 永远由后端从令牌取。 */
export const practiceApi = {
  async listQuestionSets(params: QuestionSetListParams = {}): Promise<QuestionSetSummary[]> {
    const query = buildQuestionSetQuery(params)
    const envelope = await request<{ items: QuestionSetSummary[] }>(
      `/v1/practice/question-sets${query ? `?${query}` : ''}`,
      { method: 'GET' },
    )
    return envelope.data.items
  },

  async getFacets(skill?: PracticeSkill): Promise<PracticeQuestionSetFacetsData> {
    const query = skill ? `?skill=${encodeURIComponent(skill)}` : ''
    const envelope = await request<PracticeQuestionSetFacetsData>(
      `/v1/practice/question-sets/facets${query}`,
      { method: 'GET' },
    )
    return envelope.data
  },

  async startSession(questionSetId: string): Promise<PracticeSessionData> {
    const envelope = await request<PracticeSessionData>('/v1/practice/sessions', {
      method: 'POST',
      body: { questionSetId },
    })
    return envelope.data
  },

  async getSession(sessionId: string): Promise<PracticeSessionData> {
    const envelope = await request<PracticeSessionData>(
      `/v1/practice/sessions/${encodeURIComponent(sessionId)}`,
      { method: 'GET' },
    )
    return envelope.data
  },

  async getSessionResult(sessionId: string): Promise<PracticeResultData> {
    const envelope = await request<PracticeResultData>(
      `/v1/practice/sessions/${encodeURIComponent(sessionId)}/result`,
      { method: 'GET' },
    )
    return envelope.data
  },

  async submitSession(
    sessionId: string,
    answers: SubmitAnswer[],
    elapsedSeconds: number,
  ): Promise<PracticeResultData> {
    const envelope = await request<PracticeResultData>(
      `/v1/practice/sessions/${encodeURIComponent(sessionId)}/submit`,
      { method: 'POST', body: { answers, elapsedSeconds } },
    )
    return envelope.data
  },
}

/** 学员本人已交卷的练习历史，limit 与契约一致（默认 20，最大 50）。 */
export async function fetchPracticeHistory(limit = 20): Promise<PracticeHistoryData> {
  const envelope = await request<PracticeHistoryData>(
    `/v1/practice/history?limit=${encodeURIComponent(String(limit))}`,
    { method: 'GET' },
  )
  return envelope.data
}
