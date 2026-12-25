import type {
  AdminPracticeQuestion,
  AdminPracticeQuestionSetDetail,
  AdminPracticeQuestionSetListData,
  AdminPracticeQuestionSetSummary,
  AdminQuestionDeleted,
  CreateAdminQuestionRequest,
  CreateAdminQuestionSetRequest,
  PatchAdminQuestionRequest,
} from './types'
import { request } from './http'

/** 管理员题库接口路径；所有请求路径由此常量拼接，禁止在页面写死路径。 */
const QUESTION_SETS_PATH = '/v1/admin/practice/question-sets'

export interface AdminPracticeListParams {
  limit?: number
  keyword?: string
}

function questionSetPath(questionSetId: string): string {
  return `${QUESTION_SETS_PATH}/${encodeURIComponent(questionSetId)}`
}

export async function listQuestionSets(
  params: AdminPracticeListParams = {},
): Promise<AdminPracticeQuestionSetSummary[]> {
  const search = new URLSearchParams()
  if (params.limit !== undefined) search.set('limit', String(params.limit))
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  const query = search.toString()
  const envelope = await request<AdminPracticeQuestionSetListData>(
    `${QUESTION_SETS_PATH}${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data.items
}

export async function createQuestionSet(
  body: CreateAdminQuestionSetRequest,
): Promise<AdminPracticeQuestionSetDetail> {
  const envelope = await request<{ questionSet: AdminPracticeQuestionSetDetail }>(
    QUESTION_SETS_PATH,
    { method: 'POST', body },
  )
  return envelope.data.questionSet
}

export async function getQuestionSet(
  questionSetId: string,
): Promise<AdminPracticeQuestionSetDetail> {
  const envelope = await request<{ questionSet: AdminPracticeQuestionSetDetail }>(
    questionSetPath(questionSetId),
    { method: 'GET' },
  )
  return envelope.data.questionSet
}

export async function appendQuestion(
  questionSetId: string,
  body: CreateAdminQuestionRequest,
): Promise<AdminPracticeQuestion> {
  const envelope = await request<AdminPracticeQuestion>(
    `${questionSetPath(questionSetId)}/questions`,
    { method: 'POST', body },
  )
  return envelope.data
}

export async function patchQuestion(
  questionSetId: string,
  questionId: string,
  body: PatchAdminQuestionRequest,
): Promise<AdminPracticeQuestion> {
  const envelope = await request<AdminPracticeQuestion>(
    `${questionSetPath(questionSetId)}/questions/${encodeURIComponent(questionId)}`,
    { method: 'PATCH', body },
  )
  return envelope.data
}

export async function deleteQuestion(
  questionSetId: string,
  questionId: string,
): Promise<AdminQuestionDeleted> {
  const envelope = await request<AdminQuestionDeleted>(
    `${questionSetPath(questionSetId)}/questions/${encodeURIComponent(questionId)}`,
    { method: 'DELETE' },
  )
  return envelope.data
}

export const adminPracticeApi = {
  listQuestionSets,
  createQuestionSet,
  getQuestionSet,
  appendQuestion,
  patchQuestion,
  deleteQuestion,
}
