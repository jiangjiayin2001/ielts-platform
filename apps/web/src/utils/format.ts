/** 统一的时间展示：仅用 Intl.DateTimeFormat，不引入日期库。空值显示占位符。 */
export const EMPTY_PLACEHOLDER = '—'

const DATE_TIME_FORMATTER = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

/** 统一 yyyy-MM-dd HH:mm（本地时区），空值或非法时间显示占位符。 */
export function formatDateTime(value?: string | null): string {
  if (!value) return EMPTY_PLACEHOLDER
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return EMPTY_PLACEHOLDER
  const parts = DATE_TIME_FORMATTER.formatToParts(date)
  const part = (type: string) => parts.find((item) => item.type === type)?.value ?? '00'
  return `${part('year')}-${part('month')}-${part('day')} ${part('hour')}:${part('minute')}`
}

/** 答题用时统一 mm:ss（分钟可超过 59），空值显示占位符。 */
export function formatElapsedSeconds(seconds?: number | null): string {
  if (seconds === null || seconds === undefined || !Number.isFinite(seconds)) {
    return EMPTY_PLACEHOLDER
  }
  const total = Math.max(0, Math.floor(seconds))
  const minutes = Math.floor(total / 60)
  const remainder = total % 60
  return `${String(minutes).padStart(2, '0')}:${String(remainder).padStart(2, '0')}`
}
