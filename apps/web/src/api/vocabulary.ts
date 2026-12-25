import { request } from './http'
import type {
  AdminVocabularyDeleted,
  AdminVocabularyListData,
  AdminVocabularyWord,
  CreateAdminVocabularyWordRequest,
  ImportVocabularyResult,
  ReviewResult,
  UpdateAdminVocabularyWordRequest,
  VocabularyFavorite,
  VocabularyFavoriteListData,
  VocabularyLevel,
  VocabularyNotebookData,
  VocabularyProgressData,
  VocabularyReviewData,
  VocabularyTodayData,
} from './types'

const VOCABULARY_PATH = '/v1/vocabulary'
const ADMIN_VOCABULARY_PATH = '/v1/admin/vocabulary'

function vocabularyWordPath(wordId: string): string {
  return `${VOCABULARY_PATH}/${encodeURIComponent(wordId)}`
}

function adminVocabularyWordPath(wordId: string): string {
  return `${ADMIN_VOCABULARY_PATH}/${encodeURIComponent(wordId)}`
}

/** 学员端：今日单词批次与 SRS 复习接口。 */
export async function getTodayVocabulary(limit?: number): Promise<VocabularyTodayData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<VocabularyTodayData>(`${VOCABULARY_PATH}/today${query}`, {
    method: 'GET',
  })
  return envelope.data
}

export async function reviewVocabularyWord(
  wordId: string,
  result: ReviewResult,
): Promise<VocabularyReviewData> {
  const envelope = await request<VocabularyReviewData>(`${vocabularyWordPath(wordId)}/review`, {
    method: 'POST',
    body: { result },
  })
  return envelope.data
}

export async function getVocabularyProgress(): Promise<VocabularyProgressData> {
  const envelope = await request<VocabularyProgressData>(`${VOCABULARY_PATH}/progress`, {
    method: 'GET',
  })
  return envelope.data
}

export async function addVocabularyFavorite(
  wordId: string,
  note?: string | null,
): Promise<VocabularyFavorite> {
  const body = note === undefined ? { wordId } : { wordId, note }
  const envelope = await request<VocabularyFavorite>(`${VOCABULARY_PATH}/favorites`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function removeVocabularyFavorite(wordId: string): Promise<void> {
  await request<void>(`${VOCABULARY_PATH}/favorites/${encodeURIComponent(wordId)}`, {
    method: 'DELETE',
  })
}

export async function listVocabularyFavorites(limit?: number): Promise<VocabularyFavoriteListData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<VocabularyFavoriteListData>(
    `${VOCABULARY_PATH}/favorites${query}`,
    { method: 'GET' },
  )
  return envelope.data
}

export async function getVocabularyNotebook(limit?: number): Promise<VocabularyNotebookData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<VocabularyNotebookData>(`${VOCABULARY_PATH}/notebook${query}`, {
    method: 'GET',
  })
  return envelope.data
}

/** 管理端：词库列表、新增、编辑、删除与批量导入。 */
export interface AdminVocabularyListParams {
  keyword?: string
  level?: VocabularyLevel | ''
  page?: number
  pageSize?: number
}

export async function listAdminVocabulary(
  params: AdminVocabularyListParams = {},
): Promise<AdminVocabularyListData> {
  const search = new URLSearchParams()
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  if (params.level) search.set('level', params.level)
  if (params.page !== undefined) search.set('page', String(params.page))
  if (params.pageSize !== undefined) search.set('pageSize', String(params.pageSize))
  const query = search.toString()
  const envelope = await request<AdminVocabularyListData>(
    `${ADMIN_VOCABULARY_PATH}${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

export async function createAdminVocabularyWord(
  body: CreateAdminVocabularyWordRequest,
): Promise<AdminVocabularyWord> {
  const envelope = await request<AdminVocabularyWord>(ADMIN_VOCABULARY_PATH, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function updateAdminVocabularyWord(
  wordId: string,
  body: UpdateAdminVocabularyWordRequest,
): Promise<AdminVocabularyWord> {
  const envelope = await request<AdminVocabularyWord>(adminVocabularyWordPath(wordId), {
    method: 'PATCH',
    body,
  })
  return envelope.data
}

export async function deleteAdminVocabularyWord(wordId: string): Promise<AdminVocabularyDeleted> {
  const envelope = await request<AdminVocabularyDeleted>(adminVocabularyWordPath(wordId), {
    method: 'DELETE',
  })
  return envelope.data
}

export async function importAdminVocabularyWords(
  words: CreateAdminVocabularyWordRequest[],
): Promise<ImportVocabularyResult> {
  const envelope = await request<ImportVocabularyResult>(`${ADMIN_VOCABULARY_PATH}/import`, {
    method: 'POST',
    body: { words },
  })
  return envelope.data
}

export const vocabularyApi = {
  getTodayVocabulary,
  reviewVocabularyWord,
  getVocabularyProgress,
  addVocabularyFavorite,
  removeVocabularyFavorite,
  listVocabularyFavorites,
  getVocabularyNotebook,
  listAdminVocabulary,
  createAdminVocabularyWord,
  updateAdminVocabularyWord,
  deleteAdminVocabularyWord,
  importAdminVocabularyWords,
}
