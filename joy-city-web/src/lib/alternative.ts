import type { Slot } from '../api/venue'

// Keep the same start time if possible, then prefer nearby starts and lower prices.
export function alternatives(slots: Slot[], target: Slot) {
  const time = Date.parse(target.start)
  const distance = (s: Slot) => Math.abs(Date.parse(s.start) - time)
  return slots
    .filter((s) => s.state === 'FREE' && s.id !== target.id && distance(s) <= 3600000)
    .sort((a, b) => distance(a) - distance(b) || a.price - b.price || a.courtId - b.courtId)
    .slice(0, 3)
}
