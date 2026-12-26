import { request } from './http'
import type {
  AdminVocabularyBook,
  AdminVocabularyBookListData,
  AdminVocabularyBookRequest,
  AdminVocabularyDeleted,
  AdminVocabularyListData,
  AdminVocabularyTag,
  AdminVocabularyTagListData,
  AdminVocabularyWord,
  CreateAdminVocabularyWordRequest,
  FsrsRating,
  ImportVocabularyResult,
  UpdateAdminVocabularyWordRequest,
  VocabularyAnswerData,
  VocabularyBookCatalogData,
  VocabularyBookSelectionRequest,
  VocabularyCustomBookRequest,
  VocabularyCustomBookWordItem,
  VocabularyDiagnosisData,
  VocabularyEntryData,
  VocabularyFavorite,
  VocabularyFolder,
  VocabularyFolderListData,
  VocabularyLevel,
  VocabularyLibraryData,
  VocabularyMistakeListData,
  VocabularyMistakeQueueData,
  VocabularyNotebookData,
  VocabularyQueueData,
  VocabularyReportData,
  VocabularyReportPeriod,
  VocabularyReviewQueueData,
  VocabularySettings,
  VocabularySettingsData,
  VocabularyStatsData,
  VocabularyStudyMode,
  VocabularyTagListData,
  VocabularyTaskSource,
} from './types'

const VOCABULARY_PATH = '/v1/vocabulary'
const ADMIN_VOCABULARY_PATH = '/v1/admin/vocabulary'

function adminVocabularyWordPath(wordId: string): string {
  return `${ADMIN_VOCABULARY_PATH}/${encodeURIComponent(wordId)}`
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

export async function getVocabularyNotebook(
  limit?: number,
  folderId?: string | null,
): Promise<VocabularyNotebookData> {
  const search = new URLSearchParams()
  if (limit !== undefined) search.set('limit', String(limit))
  if (folderId) search.set('folderId', folderId)
  const query = search.toString()
  const envelope = await request<VocabularyNotebookData>(
    `${VOCABULARY_PATH}/notebook${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** 生词本分类：学员自建，未分类为 null。 */
export async function listVocabularyFolders(): Promise<VocabularyFolderListData> {
  const envelope = await request<VocabularyFolderListData>(`${VOCABULARY_PATH}/folders`, {
    method: 'GET',
  })
  return envelope.data
}

export async function createVocabularyFolder(name: string): Promise<VocabularyFolder> {
  const envelope = await request<{ folder: VocabularyFolder }>(`${VOCABULARY_PATH}/folders`, {
    method: 'POST',
    body: { name },
  })
  return envelope.data.folder
}

export async function renameVocabularyFolder(
  folderId: string,
  name: string,
): Promise<VocabularyFolder> {
  const envelope = await request<{ folder: VocabularyFolder }>(
    `${VOCABULARY_PATH}/folders/${encodeURIComponent(folderId)}`,
    { method: 'PATCH', body: { name } },
  )
  return envelope.data.folder
}

export async function deleteVocabularyFolder(folderId: string): Promise<void> {
  await request<void>(`${VOCABULARY_PATH}/folders/${encodeURIComponent(folderId)}`, {
    method: 'DELETE',
  })
}

/** 把收藏的词放进某个分类；folderId 传 null 表示移回未分类。 */
export async function setVocabularyFavoriteFolder(
  wordId: string,
  folderId: string | null,
): Promise<void> {
  await request<unknown>(`${VOCABULARY_PATH}/favorites/${encodeURIComponent(wordId)}/folder`, {
    method: 'PUT',
    body: { folderId },
  })
}

/** T57：FSRS 学习队列、作答、统计、设置与词库浏览。 */
/** 学习队列：mode 决定这批卡来自新词、到期复习还是两者混排（各自配额独立）。 */
export async function getVocabularyStudyQueue(
  params: { limit?: number; mode?: VocabularyTaskSource } = {},
): Promise<VocabularyQueueData> {
  const search = new URLSearchParams()
  if (params.limit !== undefined) search.set('limit', String(params.limit))
  if (params.mode) search.set('mode', params.mode)
  const query = search.toString()
  const envelope = await request<VocabularyQueueData>(
    `${VOCABULARY_PATH}/study/queue${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** 每日复习队列：从学过的词里抽一批，今天到期的排前面。 */
export async function getVocabularyReviewQueue(limit?: number): Promise<VocabularyReviewQueueData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<VocabularyReviewQueueData>(
    `${VOCABULARY_PATH}/study/review/queue${query}`,
    {
      method: 'GET',
    },
  )
  return envelope.data
}

export interface VocabularyAnswerBody {
  wordId: string
  rating: FsrsRating
  mode: VocabularyStudyMode
  elapsedMs: number
}

export async function answerVocabularyStudy(
  body: VocabularyAnswerBody,
): Promise<VocabularyAnswerData> {
  const envelope = await request<VocabularyAnswerData>(`${VOCABULARY_PATH}/study/answer`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

/** V33：错词本列表（答错过且还没连续答对 2 次的词）。 */
export async function getVocabularyMistakes(limit?: number): Promise<VocabularyMistakeListData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<VocabularyMistakeListData>(
    `${VOCABULARY_PATH}/notebook/mistakes${query}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** V33：错词重练队列，只从错词本里取词。 */
export async function getVocabularyMistakeQueue(
  limit?: number,
): Promise<VocabularyMistakeQueueData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<VocabularyMistakeQueueData>(
    `${VOCABULARY_PATH}/notebook/mistakes/queue${query}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** V33：薄弱词诊断（近 30 天正确率 + 按话题聚合的薄弱项）。 */
export async function getVocabularyDiagnosis(): Promise<VocabularyDiagnosisData> {
  const envelope = await request<VocabularyDiagnosisData>(`${VOCABULARY_PATH}/notebook/diagnosis`, {
    method: 'GET',
  })
  return envelope.data
}

/** V33：学习周报 / 月报；offset 为往前翻的期数（0 = 本期）。 */
export async function getVocabularyReport(
  period: VocabularyReportPeriod,
  offset = 0,
): Promise<VocabularyReportData> {
  const search = new URLSearchParams({ period, offset: String(offset) })
  const envelope = await request<VocabularyReportData>(
    `${VOCABULARY_PATH}/report?${search.toString()}`,
    { method: 'GET' },
  )
  return envelope.data
}

export async function getVocabularyStats(): Promise<VocabularyStatsData> {
  const envelope = await request<VocabularyStatsData>(`${VOCABULARY_PATH}/stats`, {
    method: 'GET',
  })
  return envelope.data
}

export async function getVocabularySettings(): Promise<VocabularySettingsData> {
  const envelope = await request<VocabularySettingsData>(`${VOCABULARY_PATH}/settings`, {
    method: 'GET',
  })
  return envelope.data
}

export async function updateVocabularySettings(
  body: VocabularySettings,
): Promise<VocabularySettingsData> {
  const envelope = await request<VocabularySettingsData>(`${VOCABULARY_PATH}/settings`, {
    method: 'PUT',
    body,
  })
  return envelope.data
}

/** 标签字典：话题/分类不再写死在前端，全部从这里取。 */
export async function getVocabularyTags(): Promise<VocabularyTagListData> {
  const envelope = await request<VocabularyTagListData>(`${VOCABULARY_PATH}/tags`, {
    method: 'GET',
  })
  return envelope.data
}

/** 词书模块入口：state=NO_BOOK 时不允许开始学习，必须先选词书。 */
export async function getVocabularyEntry(): Promise<VocabularyEntryData> {
  const envelope = await request<VocabularyEntryData>(`${VOCABULARY_PATH}/entry`, {
    method: 'GET',
  })
  return envelope.data
}

export interface VocabularyBookListParams {
  examType?: string
  keyword?: string
}

/** 词书目录：每本书带真实词数、已学/已掌握/待复习、进度与自己的学习计划。 */
export async function getVocabularyBooks(
  params: VocabularyBookListParams = {},
): Promise<VocabularyBookCatalogData> {
  const search = new URLSearchParams()
  if (params.examType) search.set('examType', params.examType)
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  const query = search.toString()
  const envelope = await request<VocabularyBookCatalogData>(
    `${VOCABULARY_PATH}/books${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** 幂等覆盖选择：提交的集合就是最终要学的词书；未在集合里的书会被取消选择。 */
export async function selectVocabularyBooks(
  body: VocabularyBookSelectionRequest,
): Promise<VocabularyBookCatalogData> {
  const envelope = await request<VocabularyBookCatalogData>(`${VOCABULARY_PATH}/books`, {
    method: 'PUT',
    body,
  })
  return envelope.data
}

/** 改一本已选词书的计划（部分更新，未传字段保持原值）。 */
export async function updateVocabularyBookPlan(
  bookId: string,
  plan: VocabularySettings,
): Promise<VocabularySettingsData> {
  const envelope = await request<VocabularySettingsData>(
    `${VOCABULARY_PATH}/books/${encodeURIComponent(bookId)}/settings`,
    { method: 'PUT', body: plan },
  )
  return envelope.data
}

/** 学员自建词书（T71）：从平台词库挑词，组装成自己的词书。 */
function customBookPath(bookId: string): string {
  return `${VOCABULARY_PATH}/custom-books/${encodeURIComponent(bookId)}`
}

/** 建一本空的自建词书；返回整份最新目录，调用方直接替换页面数据。 */
export async function createVocabularyCustomBook(
  body: VocabularyCustomBookRequest,
): Promise<VocabularyBookCatalogData> {
  const envelope = await request<VocabularyBookCatalogData>(`${VOCABULARY_PATH}/custom-books`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

/** 改自建词书的书名/简介/难度/考试类型（未传字段保持原值）。 */
export async function updateVocabularyCustomBook(
  bookId: string,
  body: VocabularyCustomBookRequest,
): Promise<VocabularyBookCatalogData> {
  const envelope = await request<VocabularyBookCatalogData>(customBookPath(bookId), {
    method: 'PATCH',
    body,
  })
  return envelope.data
}

/** 删自建词书；计划行一并清理，学习流水保留。 */
export async function deleteVocabularyCustomBook(
  bookId: string,
): Promise<VocabularyBookCatalogData> {
  const envelope = await request<VocabularyBookCatalogData>(customBookPath(bookId), {
    method: 'DELETE',
  })
  return envelope.data
}

/** 往自建词书里批量加词（最多 200 个/次，重复与无效 id 忽略）。 */
export async function addVocabularyCustomBookWords(
  bookId: string,
  wordIds: string[],
): Promise<VocabularyBookCatalogData> {
  const envelope = await request<VocabularyBookCatalogData>(`${customBookPath(bookId)}/words`, {
    method: 'POST',
    body: { wordIds },
  })
  return envelope.data
}

/** 从自建词书里移出一个词（幂等）。 */
export async function removeVocabularyCustomBookWord(
  bookId: string,
  wordId: string,
): Promise<VocabularyBookCatalogData> {
  const envelope = await request<VocabularyBookCatalogData>(
    `${customBookPath(bookId)}/words/${encodeURIComponent(wordId)}`,
    { method: 'DELETE' },
  )
  return envelope.data
}

export interface VocabularyCustomBookWordsData {
  items: VocabularyCustomBookWordItem[]
  total: number
}
/** 书内单词列表：按加入顺序，可按拼写过滤，最多 200 条。 */
export async function getVocabularyCustomBookWords(
  bookId: string,
  params: { keyword?: string; limit?: number } = {},
): Promise<VocabularyCustomBookWordsData> {
  const search = new URLSearchParams()
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  if (params.limit !== undefined) search.set('limit', String(params.limit))
  const query = search.toString()
  const envelope = await request<VocabularyCustomBookWordsData>(
    `${customBookPath(bookId)}/words${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

export interface VocabularyLibraryParams {
  tag?: string
  cefr?: VocabularyLevel | ''
  keyword?: string
  page?: number
  size?: number
}

export async function getVocabularyLibrary(
  params: VocabularyLibraryParams = {},
): Promise<VocabularyLibraryData> {
  const search = new URLSearchParams()
  if (params.tag) search.set('tag', params.tag)
  if (params.cefr) search.set('cefr', params.cefr)
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  if (params.page !== undefined) search.set('page', String(params.page))
  if (params.size !== undefined) search.set('size', String(params.size))
  const query = search.toString()
  const envelope = await request<VocabularyLibraryData>(
    `${VOCABULARY_PATH}/library${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** 管理端：词库列表、新增、编辑、删除与批量导入。 */
export interface AdminVocabularyListParams {
  keyword?: string
  level?: VocabularyLevel | ''
  bookId?: string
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
  if (params.bookId) search.set('bookId', params.bookId)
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

/** 管理端：标签字典（话题/分类）与词书清单。 */
export async function listAdminVocabularyTags(): Promise<AdminVocabularyTagListData> {
  const envelope = await request<AdminVocabularyTagListData>(`${ADMIN_VOCABULARY_PATH}/tags`, {
    method: 'GET',
  })
  return envelope.data
}

export async function createAdminVocabularyTag(name: string): Promise<AdminVocabularyTag> {
  const envelope = await request<AdminVocabularyTag>(`${ADMIN_VOCABULARY_PATH}/tags`, {
    method: 'POST',
    body: { name },
  })
  return envelope.data
}

export async function renameAdminVocabularyTag(
  tagId: string,
  name: string,
): Promise<AdminVocabularyTag> {
  const envelope = await request<AdminVocabularyTag>(
    `${ADMIN_VOCABULARY_PATH}/tags/${encodeURIComponent(tagId)}`,
    { method: 'PATCH', body: { name } },
  )
  return envelope.data
}

export async function deleteAdminVocabularyTag(tagId: string): Promise<AdminVocabularyDeleted> {
  const envelope = await request<AdminVocabularyDeleted>(
    `${ADMIN_VOCABULARY_PATH}/tags/${encodeURIComponent(tagId)}`,
    { method: 'DELETE' },
  )
  return envelope.data
}

export async function listAdminVocabularyBooks(): Promise<AdminVocabularyBookListData> {
  const envelope = await request<AdminVocabularyBookListData>(`${ADMIN_VOCABULARY_PATH}/books`, {
    method: 'GET',
  })
  return envelope.data
}

function adminVocabularyBookPath(bookId: string): string {
  return `${ADMIN_VOCABULARY_PATH}/books/${encodeURIComponent(bookId)}`
}

export async function createAdminVocabularyBook(
  body: AdminVocabularyBookRequest,
): Promise<AdminVocabularyBook> {
  const envelope = await request<AdminVocabularyBook>(`${ADMIN_VOCABULARY_PATH}/books`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function updateAdminVocabularyBook(
  bookId: string,
  body: AdminVocabularyBookRequest,
): Promise<AdminVocabularyBook> {
  const envelope = await request<AdminVocabularyBook>(adminVocabularyBookPath(bookId), {
    method: 'PATCH',
    body,
  })
  return envelope.data
}

export async function deleteAdminVocabularyBook(bookId: string): Promise<AdminVocabularyDeleted> {
  const envelope = await request<AdminVocabularyDeleted>(adminVocabularyBookPath(bookId), {
    method: 'DELETE',
  })
  return envelope.data
}
