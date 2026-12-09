/**
 * 统一时间展示格式：yyyy-MM-dd HH:mm:ss
 * 兼容后端可能返回的 ISO 字符串、数组、时间戳、Date 与空值。
 */
const pad = (n) => String(n).padStart(2, '0')

const fromDate = (date) => {
  if (!(date instanceof Date) || Number.isNaN(date.getTime())) return ''
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(
    date.getHours()
  )}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

export function formatDateTime(value, fallback = '') {
  if (value === null || value === undefined || value === '') return fallback

  if (value instanceof Date) {
    return fromDate(value) || fallback
  }

  if (Array.isArray(value)) {
    const [year, month = 1, day = 1, hour = 0, minute = 0, second = 0] = value
    if (!year) return fallback
    return `${year}-${pad(month)}-${pad(day)} ${pad(hour)}:${pad(minute)}:${pad(second)}`
  }

  if (typeof value === 'number') {
    // 10 位时间戳按秒处理，13 位按毫秒处理
    const ms = value < 1e12 ? value * 1000 : value
    return fromDate(new Date(ms)) || fallback
  }

  const str = String(value).trim()
  if (!str) return fallback

  // 纯数字时间戳（秒或毫秒）
  if (/^\d{10}$/.test(str) || /^\d{13}$/.test(str)) {
    const ms = str.length === 10 ? Number(str) * 1000 : Number(str)
    return fromDate(new Date(ms)) || fallback
  }

  // 统一分隔符，去掉毫秒与时区后缀
  const normalized = str
    .replace('T', ' ')
    .replace(/\.\d+/, '')
    .replace(/(Z|[+-]\d{2}:?\d{2})$/i, '')
  const matched = normalized.match(/^(\d{4})-(\d{2})-(\d{2})[ ]?(\d{2})?:?(\d{2})?:?(\d{2})?/)
  if (!matched) return normalized.slice(0, 19) || fallback
  const [, year, month, day, hour = '00', minute = '00', second = '00'] = matched
  return `${year}-${month}-${day} ${hour}:${minute}:${second}`
}
