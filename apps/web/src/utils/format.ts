import { LOCALE_LABELS, type Locale } from '../constants/roles'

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

/** 文件大小统一展示：B / KB / MB，空值或非法值显示占位符。 */
export function formatFileSize(bytes?: number | null): string {
  if (bytes === null || bytes === undefined || !Number.isFinite(bytes) || bytes < 0) {
    return EMPTY_PLACEHOLDER
  }
  if (bytes < 1024) return `${Math.round(bytes)} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

/**
 * 账号时区的中文说法。界面不给普通用户看 IANA 名称（Asia/Shanghai 这类字符串），
 * 未收录的时区原样显示，避免把用户的数据改错。
 */
const TIMEZONE_LABELS: Record<string, string> = {
  'Asia/Shanghai': '北京时间',
  'Asia/Hong_Kong': '香港时间',
  'Asia/Taipei': '台北时间',
  'Asia/Tokyo': '东京时间',
  'Asia/Singapore': '新加坡时间',
  'Europe/London': '伦敦时间',
  'Europe/Paris': '巴黎时间',
  'America/New_York': '纽约时间',
  'Australia/Sydney': '悉尼时间',
  UTC: '世界标准时间',
}

export function formatTimezone(value?: string | null): string {
  if (!value) return EMPTY_PLACEHOLDER
  return TIMEZONE_LABELS[value] ?? value
}

export function formatLocale(value?: string | null): string {
  if (!value) return EMPTY_PLACEHOLDER
  return LOCALE_LABELS[value as Locale] ?? value
}
