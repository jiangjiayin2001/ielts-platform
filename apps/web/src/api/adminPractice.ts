import type {
  AdminPracticeQuestion,
  AdminPracticeQuestionSetDetail,
  AdminQuestionDeleted,
  CreateAdminQuestionRequest,
  PatchAdminQuestionRequest,
} from './types'
import { request } from './http'

/**
 * 管理员「题库内题目」接口路径（旧前缀）。
 *
 * <p>仅保留被 {@code AdminPracticeDetailView} / {@code AdminContentView} 使用的读写题目能力；
 * 题库的新建/列表已统一走 {@code api/adminQuestionSets.ts}（{@code /v1/admin/question-sets}）。
 * 旧前缀仍在契约内并被后端保留，仅为兼容既有编辑页，不再扩展。
 */
const LEGACY_QUESTION_SETS_PATH = '/v1/admin/practice/question-sets'

function questionSetPath(questionSetId: string): string {
  return `${LEGACY_QUESTION_SETS_PATH}/${encodeURIComponent(questionSetId)}`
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
