import { request } from './http'
import type {
  OpsAuditListData,
  OpsAuditResult,
  OpsEventDetail,
  OpsEventLevel,
  OpsEventListData,
  OpsEventType,
  OpsHealth,
  OpsMetrics,
  OpsPurged,
  OpsSystem,
} from './types'

const OPS_PATH = '/v1/ops'

export interface OpsEventListQuery {
  levels?: OpsEventLevel[]
  eventType?: OpsEventType
  keyword?: string
  from?: string
  to?: string
  page?: number
  pageSize?: number
}

interface QueryEntry {
  key: string
  value: string | number | undefined | null
}

/** 空参数不拼进 query；逗号保持原样，后端按逗号拆分多选级别。 */
function buildQuery(entries: QueryEntry[]): string {
  const parts: string[] = []
  for (const entry of entries) {
    if (entry.value === undefined || entry.value === null) continue
    const text = String(entry.value).trim()
    if (text === '') continue
    parts.push(`${entry.key}=${encodeURIComponent(text).replace(/%2C/gi, ',')}`)
  }
  return parts.length > 0 ? `?${parts.join('&')}` : ''
}

/** 运维端：按筛选条件分页读取消息流。 */
export async function listOpsEvents(query: OpsEventListQuery = {}): Promise<OpsEventListData> {
  const levels = query.levels && query.levels.length > 0 ? query.levels.join(',') : undefined
  const search = buildQuery([
    { key: 'level', value: levels },
    { key: 'eventType', value: query.eventType },
    { key: 'keyword', value: query.keyword },
    { key: 'from', value: query.from },
    { key: 'to', value: query.to },
    { key: 'page', value: query.page },
    { key: 'pageSize', value: query.pageSize },
  ])
  const envelope = await request<OpsEventListData>(`${OPS_PATH}/events${search}`, { method: 'GET' })
  return envelope.data
}

/** 运维端：读取单条消息的完整字段与细节 JSON。 */
export async function getOpsEvent(eventId: string): Promise<OpsEventDetail> {
  const envelope = await request<OpsEventDetail>(
    `${OPS_PATH}/events/${encodeURIComponent(eventId)}`,
    { method: 'GET' },
  )
  return envelope.data
}

/** 运维端：删除指定天数之前的消息，返回删除条数与截止时间。 */
export async function purgeOpsEvents(days: number): Promise<OpsPurged> {
  const envelope = await request<OpsPurged>(`${OPS_PATH}/events?beforeDays=${days}`, {
    method: 'DELETE',
  })
  return envelope.data
}

/** 运维端：读取时间窗内的请求指标汇总。 */
export async function getOpsMetrics(hours: number): Promise<OpsMetrics> {
  const envelope = await request<OpsMetrics>(`${OPS_PATH}/metrics?windowHours=${hours}`, {
    method: 'GET',
  })
  return envelope.data
}

/** 运维端：读取系统健康状态与消息表计数。 */
export async function getOpsHealth(): Promise<OpsHealth> {
  const envelope = await request<OpsHealth>(`${OPS_PATH}/health`, { method: 'GET' })
  return envelope.data
}

/** 运维端：读取系统与容量快照（运行时、存储、数据库、缓存、依赖、数据量）。 */
export async function getOpsSystem(): Promise<OpsSystem> {
  const envelope = await request<OpsSystem>(`${OPS_PATH}/system`, { method: 'GET' })
  return envelope.data
}

export interface OpsAuditListQuery {
  actorRole?: string
  action?: string
  result?: OpsAuditResult
  keyword?: string
  from?: string
  to?: string
  page?: number
  pageSize?: number
}

/** 运维端：按筛选条件分页读取审计日志。 */
export async function listOpsAudit(query: OpsAuditListQuery = {}): Promise<OpsAuditListData> {
  const search = buildQuery([
    { key: 'actorRole', value: query.actorRole },
    { key: 'action', value: query.action },
    { key: 'result', value: query.result },
    { key: 'keyword', value: query.keyword },
    { key: 'from', value: query.from },
    { key: 'to', value: query.to },
    { key: 'page', value: query.page },
    { key: 'pageSize', value: query.pageSize },
  ])
  const envelope = await request<OpsAuditListData>(`${OPS_PATH}/audit${search}`, { method: 'GET' })
  return envelope.data
}

export const opsApi = {
  listOpsEvents,
  getOpsEvent,
  purgeOpsEvents,
  getOpsMetrics,
  getOpsHealth,
  getOpsSystem,
  listOpsAudit,
}
