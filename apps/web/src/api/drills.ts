import { request } from './http'
import type {
  PracticeQuestionSetFacetsData,
  PracticeSkill,
  QuestionSetListParams,
  QuestionSetSummary,
} from './practice'

const DRILLS_PATH = '/v1/practice/question-sets'

/** 题型精练列表与筛选项（T42/T43）；复用学员题库接口，不新增契约。 */
export async function listDrills(
  params: QuestionSetListParams = {},
): Promise<QuestionSetSummary[]> {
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
  const query = search.toString()
  const envelope = await request<{ items: QuestionSetSummary[] }>(
    `${DRILLS_PATH}${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data.items
}

export async function getDrillFacets(
  skill?: PracticeSkill,
): Promise<PracticeQuestionSetFacetsData> {
  const query = skill ? `?skill=${encodeURIComponent(skill)}` : ''
  const envelope = await request<PracticeQuestionSetFacetsData>(`${DRILLS_PATH}/facets${query}`, {
    method: 'GET',
  })
  return {
    ...envelope.data,
    sources: envelope.data.sources ?? [],
    scenes: envelope.data.scenes ?? [],
    types: envelope.data.types ?? [],
    total: envelope.data.total ?? 0,
  }
}
