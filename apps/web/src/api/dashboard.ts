import { request } from './http'
import type { DashboardData } from './types'

const DASHBOARD_PATH = '/v1/dashboard'

/** 学员端：一次取回学习目标、今日任务、总览、四科统计与最近记录。 */
export async function getDashboard(): Promise<DashboardData> {
  const envelope = await request<DashboardData>(DASHBOARD_PATH, { method: 'GET' })
  return envelope.data
}

export const dashboardApi = {
  getDashboard,
}
