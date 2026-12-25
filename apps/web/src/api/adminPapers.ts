import { request } from './http'
import type {
  AdminPaperData,
  AdminPaperDeleted,
  AdminPaperDetail,
  AdminPaperListData,
  AdminPaperPackage,
  AdminPaperPartCreated,
  AdminPaperPartDeleted,
  AdminPaperPartQuestionsAdded,
  AdminQuestionBody,
  AdminQuestionCreated,
  AdminQuestionDeleted,
  BankQuestionSelection,
  CreateAdminPaperPartRequest,
  CreateAdminPaperRequest,
  ExamModule,
  ExtractQuestionResult,
  PaperSkill,
  PatchAdminPaperRequest,
} from './types'

const ADMIN_PAPERS_PATH = '/v1/admin/papers'

function adminPaperPath(paperId: string): string {
  return `${ADMIN_PAPERS_PATH}/${encodeURIComponent(paperId)}`
}

export interface AdminPaperListParams {
  module?: ExamModule
  skill?: PaperSkill
  q?: string
  source?: string
  page?: number
  size?: number
}

export async function listAdminPapers(
  params: AdminPaperListParams = {},
): Promise<AdminPaperListData> {
  const search = new URLSearchParams()
  if (params.module) search.set('module', params.module)
  if (params.skill) search.set('skill', params.skill)
  const q = params.q?.trim()
  if (q) search.set('q', q)
  const source = params.source?.trim()
  if (source) search.set('source', source)
  if (params.page !== undefined) search.set('page', String(params.page))
  if (params.size !== undefined) search.set('size', String(params.size))
  const query = search.toString()
  const envelope = await request<AdminPaperListData>(
    `${ADMIN_PAPERS_PATH}${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

export async function createAdminPaper(body: CreateAdminPaperRequest): Promise<AdminPaperDetail> {
  const envelope = await request<AdminPaperData>(ADMIN_PAPERS_PATH, {
    method: 'POST',
    body,
  })
  return envelope.data.paper
}

export async function getAdminPaper(paperId: string): Promise<AdminPaperDetail> {
  const envelope = await request<AdminPaperData>(adminPaperPath(paperId), { method: 'GET' })
  return envelope.data.paper
}

export async function updateAdminPaper(
  paperId: string,
  body: PatchAdminPaperRequest,
): Promise<AdminPaperDetail> {
  const envelope = await request<AdminPaperData>(adminPaperPath(paperId), {
    method: 'PATCH',
    body,
  })
  return envelope.data.paper
}

export async function addAdminPaperPart(
  paperId: string,
  body: CreateAdminPaperPartRequest,
): Promise<AdminPaperPartCreated> {
  const envelope = await request<AdminPaperPartCreated>(`${adminPaperPath(paperId)}/parts`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function deleteAdminPaper(paperId: string): Promise<AdminPaperDeleted> {
  const envelope = await request<AdminPaperDeleted>(adminPaperPath(paperId), {
    method: 'DELETE',
  })
  return envelope.data
}

function adminPaperPartPath(paperId: string, partId: string): string {
  return `${adminPaperPath(paperId)}/parts/${encodeURIComponent(partId)}`
}

export async function deleteAdminPaperPart(
  paperId: string,
  partId: string,
): Promise<AdminPaperPartDeleted> {
  const envelope = await request<AdminPaperPartDeleted>(adminPaperPartPath(paperId, partId), {
    method: 'DELETE',
  })
  return envelope.data
}

export async function addAdminPaperQuestion(
  paperId: string,
  partId: string,
  body: AdminQuestionBody,
): Promise<AdminQuestionCreated> {
  const envelope = await request<AdminQuestionCreated>(
    `${adminPaperPartPath(paperId, partId)}/questions`,
    { method: 'POST', body },
  )
  return envelope.data
}

export async function updateAdminPaperQuestion(
  paperId: string,
  partId: string,
  questionId: string,
  body: AdminQuestionBody,
): Promise<AdminQuestionCreated> {
  const envelope = await request<AdminQuestionCreated>(
    `${adminPaperPartPath(paperId, partId)}/questions/${encodeURIComponent(questionId)}`,
    { method: 'PATCH', body },
  )
  return envelope.data
}

export async function deleteAdminPaperQuestion(
  paperId: string,
  partId: string,
  questionId: string,
): Promise<AdminQuestionDeleted> {
  const envelope = await request<AdminQuestionDeleted>(
    `${adminPaperPartPath(paperId, partId)}/questions/${encodeURIComponent(questionId)}`,
    { method: 'DELETE' },
  )
  return envelope.data
}

export async function addAdminPaperQuestionsFromBank(
  paperId: string,
  partId: string,
  body: BankQuestionSelection,
): Promise<AdminPaperPartQuestionsAdded> {
  const envelope = await request<AdminPaperPartQuestionsAdded>(
    `${adminPaperPartPath(paperId, partId)}/questions/from-bank`,
    { method: 'POST', body },
  )
  return envelope.data
}

export async function extractAdminPaperQuestion(
  paperId: string,
  partId: string,
  questionId: string,
): Promise<ExtractQuestionResult> {
  const envelope = await request<ExtractQuestionResult>(
    `${adminPaperPartPath(paperId, partId)}/questions/${encodeURIComponent(questionId)}/extract`,
    { method: 'POST' },
  )
  return envelope.data
}

export async function exportAdminPaper(paperId: string): Promise<AdminPaperPackage> {
  const envelope = await request<AdminPaperPackage>(`${adminPaperPath(paperId)}/export`, {
    method: 'GET',
  })
  return envelope.data
}

export const adminPapersApi = {
  listAdminPapers,
  createAdminPaper,
  getAdminPaper,
  updateAdminPaper,
  addAdminPaperPart,
  deleteAdminPaper,
  deleteAdminPaperPart,
  addAdminPaperQuestion,
  updateAdminPaperQuestion,
  deleteAdminPaperQuestion,
  addAdminPaperQuestionsFromBank,
  extractAdminPaperQuestion,
  exportAdminPaper,
}
