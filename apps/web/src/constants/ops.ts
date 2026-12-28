import type { OpsEventLevel, OpsEventType, OpsHealthStatus } from '../api/types'

export const OPS_LEVELS: readonly OpsEventLevel[] = ['INFO', 'WARN', 'ERROR']

export const OPS_LEVEL_LABELS: Record<OpsEventLevel, string> = {
  INFO: '正常',
  WARN: '警告',
  ERROR: '错误',
}

export const OPS_TYPES: readonly OpsEventType[] = [
  'HTTP_REQUEST',
  'HTTP_SLOW',
  'HTTP_CLIENT_ERROR',
  'HTTP_SERVER_ERROR',
]

export const OPS_TYPE_LABELS: Record<OpsEventType, string> = {
  HTTP_REQUEST: '正常请求',
  HTTP_SLOW: '慢请求',
  HTTP_CLIENT_ERROR: '客户端错误',
  HTTP_SERVER_ERROR: '服务端错误',
}

export const OPS_COMPONENT_LABELS: Record<string, string> = {
  database: '数据库',
  migrations: '数据库结构',
  'event-writer': '消息采集',
}

export const OPS_STATUS_LABELS: Record<OpsHealthStatus, string> = {
  UP: '正常',
  DEGRADED: '注意',
  DOWN: '故障',
}

export const OPS_WINDOW_OPTIONS = [
  { hours: 1, label: '近 1 小时' },
  { hours: 6, label: '近 6 小时' },
  { hours: 24, label: '近 24 小时' },
  { hours: 72, label: '近 3 天' },
] as const

export const OPS_DEFAULT_WINDOW_HOURS = 24

export const OPS_AUTO_REFRESH_MS = 15000

export const OPS_EMPTY_WINDOW_TEXT = '这段时间没有后台消息'
export const OPS_EMPTY_FILTER_TEXT = '筛选条件下没有消息'

export type OpsEventTimeRangeValue = '1h' | '24h' | '3d' | '7d' | 'all'

export interface OpsEventTimeRangeOption {
  value: OpsEventTimeRangeValue
  label: string
  hours: number | null
}

export const OPS_EVENT_TIME_OPTIONS: readonly OpsEventTimeRangeOption[] = [
  { value: '1h', label: '近 1 小时', hours: 1 },
  { value: '24h', label: '近 24 小时', hours: 24 },
  { value: '3d', label: '近 3 天', hours: 72 },
  { value: '7d', label: '近 7 天', hours: 168 },
  { value: 'all', label: '全部', hours: null },
]

export const OPS_EVENT_DEFAULT_TIME_RANGE: OpsEventTimeRangeValue = '24h'
export const OPS_EVENT_PAGE_SIZE = 20

export const OPS_PURGE_DAY_OPTIONS = [7, 30, 90] as const
export const OPS_PURGE_DEFAULT_DAYS = 30

export const OPS_OVERVIEW_TEXT = {
  eyebrow: '运维中心',
  title: '监控总览',
  subtitle: '看看最近一段时间请求多不多、出错多不多、最慢的是哪些接口。',
  refresh: '刷新',
  loading: '正在读取监控数据…',
  retry: '重试',
  updatedPrefix: '最后更新：',
  metricRequests: '请求总数',
  metricErrorRate: '错误率',
  metricP95: 'P95 耗时',
  metricSlow: '慢请求数',
  levelTitle: '消息级别分布',
  levelEmpty: '这段时间没有收到消息',
  seriesTitle: '每小时请求与错误走势',
  seriesRequests: '请求量',
  seriesErrors: '错误量',
  seriesEmpty: '这段时间还没有走势数据',
  seriesPeakPrefix: '峰值 ',
  seriesPeakUnit: ' 次/小时 · 出现在 ',
  slowestTitle: '最慢的接口',
  slowestEmpty: '这段时间没有慢请求',
  errorPathsTitle: '报错最多的接口',
  errorPathsEmpty: '这段时间没有报错的接口',
  colMethod: '方法',
  colPath: '接口路径',
  colCount: '次数',
  colAvgDuration: '平均耗时',
  colMaxDuration: '最大耗时',
  colErrorCount: '错误数',
  colLastStatus: '最后状态码',
  colLastMessage: '最后一条消息',
  unknownError: '监控数据没读到，请稍后再试',
} as const

export const OPS_EVENTS_TEXT = {
  eyebrow: '运维中心',
  title: '消息流',
  subtitle: '按时间查看后台记录的请求与异常，点某一行能看到完整细节。',
  countInfo: '正常',
  countWarn: '警告',
  countError: '错误',
  filterLevel: '级别',
  filterType: '类型',
  filterKeyword: '关键词',
  filterTime: '时间',
  keywordPlaceholder: '搜接口路径或消息',
  typeAll: '全部类型',
  query: '查询',
  reset: '重置',
  autoRefresh: '自动刷新',
  autoRefreshHint: '每 15 秒刷新当前页',
  purge: '清理旧消息',
  loading: '正在读取消息…',
  retry: '重试',
  errorPrefix: '消息没读到，请稍后再试',
  colTime: '时间',
  colLevel: '级别',
  colType: '类型',
  colEndpoint: '接口',
  colStatus: '状态码',
  colDuration: '耗时',
  colActor: '操作者',
  colEmpty: '暂无内容',
  prevPage: '上一页',
  nextPage: '下一页',
  pageSummaryPrefix: '第 ',
  pageSummaryMiddle: ' / ',
  pageSummarySuffix: ' 页 · 共 ',
  pageSummaryTail: ' 条',
  drawerTitle: '消息详情',
  drawerClose: '关闭',
  drawerLoading: '正在读取这条消息…',
  drawerErrorPrefix: '这条消息没读到，请稍后再试',
  fieldEventId: '消息编号',
  fieldTime: '时间',
  fieldLevel: '级别',
  fieldType: '类型',
  fieldEndpoint: '接口路径',
  fieldStatus: '状态码',
  fieldDuration: '耗时',
  fieldTraceId: '链路 ID',
  fieldClientIp: '客户端 IP',
  fieldActor: '操作者',
  fieldActorId: '操作者 ID',
  fieldSource: '来源',
  fieldMessage: '消息',
  fieldDetail: '更多细节',
  detailEmpty: '没有更多细节',
  purgePanelTitle: '清理旧消息',
  purgeDaysLabel: '保留最近',
  purgeDaysUnit: '天',
  purgeBeforePrefix: '将删除 ',
  purgeBeforeSuffix: ' 天前的消息，删除后无法恢复',
  purgeCancel: '取消',
  purgeConfirm: '确认清理',
  purgeSuccessPrefix: '已清理 ',
  purgeSuccessSuffix: ' 条消息',
  roleUnknown: '未知角色',
} as const

export const OPS_HEALTH_TEXT = {
  eyebrow: '运维中心',
  title: '系统健康',
  subtitle: '一眼确认数据库、数据库结构和消息采集是否正常。',
  refresh: '刷新',
  loading: '正在检查系统健康…',
  retry: '重试',
  errorPrefix: '健康状态没读到，请稍后再试',
  updatedPrefix: '生成时间：',
  summaryLabel: '整体状态',
  componentsTitle: '各组件状态',
  componentDetailMissing: '暂无说明',
  countersTitle: '消息统计',
  counterEventsTotal: '消息总量',
  counterEventsToday: '今日消息',
  counterOldestEvent: '最旧一条时间',
  counterRetentionDays: '保留天数',
  noEventsYet: '还没有消息',
  retentionUnit: ' 天',
} as const
