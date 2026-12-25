import { request } from './http'
import type {
  AdminPracticeQuestionSetDetail,
  AdminPracticeSkill,
  AdminQuestionBody,
  AdminQuestionCreated,
  AdminQuestionDeleted,
  AdminQuestionSetDeleted,
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
  AdminQuestionSetPageData,
  CreateAdminQuestionSetRequest,
  CreateQuestionSetWithQuestionsRequest,
  PatchAdminQuestionSetRequest,
} from './types'

const ADMIN_QUESTION_SETS_PATH = '/v1/admin/question-sets'

export interface AdminQuestionSetListParams {
  skill?: AdminPracticeSkill
  published?: boolean
  keyword?: string
  paperId?: string
  limit?: number
  page?: number
}

function adminQuestionSetPath(questionSetId: string): string {
  return `${ADMIN_QUESTION_SETS_PATH}/${encodeURIComponent(questionSetId)}`
}

function adminLibraryQuestionPath(questionSetId: string, questionId: string): string {
  return `${adminQuestionSetPath(questionSetId)}/questions/${encodeURIComponent(questionId)}`
}

export async function listAdminQuestionSets(
  params: AdminQuestionSetListParams = {},
): Promise<AdminQuestionSetPageData> {
  const search = new URLSearchParams()
  if (params.skill) search.set('skill', params.skill)
  if (params.published !== undefined) search.set('published', String(params.published))
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  const paperId = params.paperId?.trim()
  if (paperId) search.set('paperId', paperId)
  if (params.limit !== undefined) search.set('limit', String(params.limit))
  if (params.page !== undefined) search.set('page', String(params.page))
  const query = search.toString()
  const envelope = await request<AdminQuestionSetPageData>(
    `${ADMIN_QUESTION_SETS_PATH}${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return {
    items: envelope.data.items ?? [],
    page: envelope.data.page ?? 1,
    pageSize: envelope.data.pageSize ?? params.limit ?? 20,
    total: envelope.data.total ?? 0,
  }
}

export async function patchAdminQuestionSet(
  questionSetId: string,
  body: PatchAdminQuestionSetRequest,
): Promise<AdminQuestionSetItem> {
  const envelope = await request<AdminQuestionSetItem>(adminQuestionSetPath(questionSetId), {
    method: 'PATCH',
    body,
  })
  return envelope.data
}

export async function createAdminQuestionSet(
  body: CreateAdminQuestionSetRequest,
): Promise<AdminPracticeQuestionSetDetail> {
  const envelope = await request<{ questionSet: AdminPracticeQuestionSetDetail }>(
    '/v1/admin/practice/question-sets',
    { method: 'POST', body },
  )
  return envelope.data.questionSet
}

export async function getAdminQuestionSet(
  questionSetId: string,
): Promise<AdminQuestionSetLibraryDetail> {
  const envelope = await request<AdminQuestionSetLibraryDetail>(
    adminQuestionSetPath(questionSetId),
    {
      method: 'GET',
    },
  )
  return envelope.data
}

export async function deleteAdminQuestionSet(
  questionSetId: string,
): Promise<AdminQuestionSetDeleted> {
  const envelope = await request<AdminQuestionSetDeleted>(adminQuestionSetPath(questionSetId), {
    method: 'DELETE',
  })
  return envelope.data
}

export async function createLibraryQuestionSet(
  body: CreateQuestionSetWithQuestionsRequest,
): Promise<AdminQuestionSetLibraryDetail> {
  const envelope = await request<AdminQuestionSetLibraryDetail>(ADMIN_QUESTION_SETS_PATH, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function addLibraryQuestion(
  questionSetId: string,
  body: AdminQuestionBody,
): Promise<AdminQuestionCreated> {
  const envelope = await request<AdminQuestionCreated>(
    `${adminQuestionSetPath(questionSetId)}/questions`,
    { method: 'POST', body },
  )
  return envelope.data
}

export async function updateLibraryQuestion(
  questionSetId: string,
  questionId: string,
  body: AdminQuestionBody,
): Promise<AdminQuestionCreated> {
  const envelope = await request<AdminQuestionCreated>(
    adminLibraryQuestionPath(questionSetId, questionId),
    { method: 'PATCH', body },
  )
  return envelope.data
}

export async function deleteLibraryQuestion(
  questionSetId: string,
  questionId: string,
): Promise<AdminQuestionDeleted> {
  const envelope = await request<AdminQuestionDeleted>(
    adminLibraryQuestionPath(questionSetId, questionId),
    { method: 'DELETE' },
  )
  return envelope.data
}

export const adminQuestionSetsApi = {
  listAdminQuestionSets,
  createAdminQuestionSet,
  getAdminQuestionSet,
  patchAdminQuestionSet,
  deleteAdminQuestionSet,
  createLibraryQuestionSet,
  addLibraryQuestion,
  updateLibraryQuestion,
  deleteLibraryQuestion,
}
