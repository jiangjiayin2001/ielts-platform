/** 统一的时间展示：仅用 Intl.DateTimeFormat，不引入日期库。空值显示占位符。 */
export const EMPTY_PLACEHOLDER = '—'

const DATE_TIME_FORMATTER = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
})

export function formatDateTime(value?: string | null): string {
  if (!value) return EMPTY_PLACEHOLDER
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return EMPTY_PLACEHOLDER
  return DATE_TIME_FORMATTER.format(date)
}
