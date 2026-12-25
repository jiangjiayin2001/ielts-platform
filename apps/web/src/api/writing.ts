import { request } from './http'
import type {
  ReviseWritingReviewRequest,
  SubmitWritingReviewRequest,
  SubmitWritingReviewResponse,
  WritingComparison,
  WritingReviewListData,
  WritingReviewStatusData,
} from './types'

const WRITING_PATH = '/v1/writing/reviews'

function reviewPath(reviewId: string): string {
  return `${WRITING_PATH}/${encodeURIComponent(reviewId)}`
}

/** 学员端：提交一篇作文进入批改队列（同一篇同版本重复提交返回已有记录）。 */
export async function submitReview(
  body: SubmitWritingReviewRequest,
): Promise<SubmitWritingReviewResponse> {
  const envelope = await request<SubmitWritingReviewResponse>(WRITING_PATH, {
    method: 'POST',
    body,
  })
  return envelope.data
}

/** 学员端：查询单条批改任务的状态与报告（仅完成时带报告）。 */
export async function getReview(reviewId: string): Promise<WritingReviewStatusData> {
  const envelope = await request<WritingReviewStatusData>(reviewPath(reviewId), {
    method: 'GET',
  })
  return envelope.data
}

/** 学员端：本人最近的批改记录，按时间倒序，默认 20 条（最多 50 条）。 */
export async function listReviews(limit?: number): Promise<WritingReviewListData> {
  const query = limit === undefined ? '' : `?limit=${encodeURIComponent(String(limit))}`
  const envelope = await request<WritingReviewListData>(`${WRITING_PATH}${query}`, {
    method: 'GET',
  })
  return envelope.data
}

/** 学员端：基于某一条批改提交修订稿，生成下一版批改任务。 */
export async function reviseReview(
  reviewId: string,
  body: ReviseWritingReviewRequest,
): Promise<SubmitWritingReviewResponse> {
  const envelope = await request<SubmitWritingReviewResponse>(`${reviewPath(reviewId)}/revise`, {
    method: 'POST',
    body,
  })
  return envelope.data
}

/** 学员端：当前版本与上一已完成版本的对比；上一版未完成时 previous/deltas 为空。 */
export async function getComparison(reviewId: string): Promise<WritingComparison> {
  const envelope = await request<WritingComparison>(`${reviewPath(reviewId)}/comparison`, {
    method: 'GET',
  })
  return envelope.data
}

export const writingApi = {
  submitReview,
  getReview,
  listReviews,
  reviseReview,
  getComparison,
}
