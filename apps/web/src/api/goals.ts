import { request } from './http'
import type { LearningGoals, UpdateGoalsRequest } from './types'

const GOALS_PATH = '/v1/goals'

/** 学员端：读取本人学习目标（从未设置时各字段为 null）。 */
export async function getGoals(): Promise<LearningGoals> {
  const envelope = await request<LearningGoals>(GOALS_PATH, { method: 'GET' })
  return envelope.data
}

/** 学员端：整份覆盖保存学习目标；未传或 null 的字段会被清空。 */
export async function updateGoals(body: UpdateGoalsRequest): Promise<LearningGoals> {
  const envelope = await request<LearningGoals>(GOALS_PATH, { method: 'PUT', body })
  return envelope.data
}

export const goalsApi = {
  getGoals,
  updateGoals,
}
