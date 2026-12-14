// All booking days, activity dates and bills use the same China Standard Time calendar.
const offset = 8 * 3600000
export const dayKey = (time = Date.now(), delta = 0) =>
  new Date(time + offset + delta * 86400000).toISOString().slice(0, 10)
export const at = (day: string, hour: number) =>
  Date.parse(day + 'T' + String(hour).padStart(2, '0') + ':00:00+08:00')
export function inDateRange(day: string, now: number, lastOffset: number) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return false
  const date = at(day, 12)
  return (
    Number.isFinite(date) && dayKey(date) === day && day >= dayKey(now) && day <= dayKey(now, lastOffset)
  )
}
export const dayLabel = (day: string) => Number(day.slice(5, 7)) + '月' + Number(day.slice(8, 10)) + '日'
export const weekDay = (day: string) => '日一二三四五六'[new Date(at(day, 12)).getUTCDay()]
export const timeLabel = (time: number) =>
  dayLabel(dayKey(time)) + ' ' + new Date(time + offset).toISOString().slice(11, 16)
export const countdown = (ms: number) => {
  const n = Math.max(0, Math.ceil(ms / 1000))
  return [Math.floor(n / 60), n % 60].map((x) => String(x).padStart(2, '0')).join(':')
}
export const money = (cents: number) => '¥' + (cents / 100).toFixed(cents % 100 ? 2 : 0)
export function key() {
  return crypto.randomUUID()
}
