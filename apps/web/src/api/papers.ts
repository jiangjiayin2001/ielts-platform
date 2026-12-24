import { request } from './http'
import type {
  PaperAnswerInput,
  PaperListData,
  PaperResultData,
  PaperSessionData,
  PaperSkill,
  PaperSummary,
  SavePaperAnswersData,
} from './types'

/** 学员整卷模拟接口路径；与 contracts/openapi/platform.yaml 的 ExamPaper tag 对齐。 */
const PAPERS_PATH = '/v1/papers'
const PAPER_SESSIONS_PATH = '/v1/paper-sessions'

function paperSessionPath(sessionId: string): string {
  return `${PAPER_SESSIONS_PATH}/${encodeURIComponent(sessionId)}`
}

export async function listPapers(): Promise<PaperSummary[]> {
  const envelope = await request<PaperListData>(PAPERS_PATH, { method: 'GET' })
  return envelope.data.items
}

export async function startPaperSession(
  paperId: string,
  skill: PaperSkill,
): Promise<PaperSessionData> {
  const envelope = await request<PaperSessionData>(
    `${PAPERS_PATH}/${encodeURIComponent(paperId)}/sessions`,
    { method: 'POST', body: { skill } },
  )
  return envelope.data
}

export async function getPaperSession(sessionId: string): Promise<PaperSessionData> {
  const envelope = await request<PaperSessionData>(paperSessionPath(sessionId), { method: 'GET' })
  return envelope.data
}

export async function savePaperAnswers(
  sessionId: string,
  answers: PaperAnswerInput[],
): Promise<number> {
  const envelope = await request<SavePaperAnswersData>(`${paperSessionPath(sessionId)}/answers`, {
    method: 'PUT',
    body: { answers },
  })
  return envelope.data.savedCount
}

export async function submitPaper(
  sessionId: string,
  answers?: PaperAnswerInput[],
): Promise<PaperResultData> {
  const body = answers && answers.length > 0 ? { answers } : {}
  const envelope = await request<PaperResultData>(`${paperSessionPath(sessionId)}/submit`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function getPaperResult(sessionId: string): Promise<PaperResultData> {
  const envelope = await request<PaperResultData>(`${paperSessionPath(sessionId)}/result`, {
    method: 'GET',
  })
  return envelope.data
}

export const papersApi = {
  listPapers,
  startPaperSession,
  getPaperSession,
  savePaperAnswers,
  submitPaper,
  getPaperResult,
}
