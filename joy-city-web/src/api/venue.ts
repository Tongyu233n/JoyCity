import { request, type Session } from './account'
import { key, timeLabel } from '../lib/date'

export interface Venue {
  id: number
  name: string
  city: string
  address: string
  hours: string
  sample: boolean
}
export interface Catalog {
  now: string
  playground: boolean
  venues: Venue[]
}
export interface Slot {
  id: number
  courtId: number
  court: string
  start: string
  end: string
  opens: string
  price: number
  state: 'PAST' | 'UPCOMING' | 'BLOCKED' | 'FREE' | 'HELD' | 'CONFIRMED' | 'USED'
  waiting: number
}
export interface Schedule {
  now: string
  venue: Venue
  slots: Slot[]
}
export const statusText = {
  UNPAID: '待支付',
  READY: '待核销',
  USED: '已核销',
  CANCELLED: '已取消',
  REFUNDED: '已退款',
  NO_SHOW: '未到场',
}
export interface Sale {
  id: number
  slotId: number
  court: string
  start: string
  amount: number
  status: keyof typeof statusText
  offered: boolean
  paidAt: string | null
  usedAt: string | null
}
export interface Booking extends Omit<Sale, 'usedAt'> {
  city: string
  venue: string
  end: string
  expires: string
  code: string | null
}
export interface Waiting {
  id: number
  slotId: number
  venue: string
  court: string
  start: string
  rank: number
}
export interface Notice {
  id: number
  title: string
  body: string
  created: string
  read: boolean
  orderId: number | null
}
export interface Mine {
  now: string
  orders: Booking[]
  waiting: Waiting[]
  notices: Notice[]
}
export interface Entry {
  orderId: number
  city: string
  venue: string
  kind: 'PAY' | 'REFUND' | 'USE'
  amount: number
  created: string
}
export interface Report extends Schedule {
  orders: Sale[]
  cancellations: number
  recovered: number
  recoveredCents: number
  netCents: number
  used: number
}
export interface Trial {
  shopId: number
  slotId: number
  day: string
  players: Session[]
  operator: Session
}
export const when = (date: string) => timeLabel(Date.parse(date))
export const clock = (date: string) => when(date).slice(-5)
export const orderLink = (id?: number | null) => (id ? '/bookings?order=' + id : '/bookings')
export const catalog = (city: string) =>
  request<Catalog>('GET', '/venue/catalog?city=' + encodeURIComponent(city), undefined, false)
export const schedule = (shop: number, day: string) =>
  request<Schedule>('GET', '/venue/schedule/' + shop + '?day=' + day, undefined, false)
const demo = <T>(path: string) =>
  request<T>('POST', '/venue-demo/' + path, undefined, false, { 'X-JoyCity-Demo': 'local' })
export const trial = () => demo<Trial>('relay')
export const operator = () => demo<Session>('operator')

// Passing a trial session never replaces the signed-in user's token.
export function client(session?: Session) {
  const auth = session?.token ?? true
  const get = <T>(url: string) => request<T>('GET', url, undefined, auth)
  const action = (url: string, body?: object, method = 'POST', headers: Record<string, string> = {}) =>
    request<{ id: number; replayed: boolean }>(method, url, body, auth, {
      'Idempotency-Key': key(),
      ...headers,
    })
  return {
    mine: () => get<Mine>('/venue/mine'),
    ledger: (year: number) => get<Entry[]>('/venue/ledger?year=' + year),
    read: (id?: number) =>
      request<boolean>(
        'POST',
        id ? '/messages/' + id + '/read' : '/venue/notices/read',
        undefined,
        auth,
      ),
    book: (id: number, price: number) =>
      action('/slots/' + id + '/book', undefined, 'POST', { 'X-Expected-Price': String(price) }),
    wait: (id: number) => action('/slots/' + id + '/wait'),
    leave: (id: number) => action('/waiting/' + id, undefined, 'DELETE'),
    order: (id: number, op: 'pay' | 'cancel' | 'refund') => action('/orders/' + id + '/' + op),
    managed: () => get<Venue[]>('/merchant/venues'),
    report: (shop: number, day: string) =>
      get<Report>('/merchant/venues/' + shop + '/report?day=' + day),
    change: (id: number, data: { open: boolean; price: number; opens?: string }) =>
      request<boolean>('PATCH', '/merchant/slots/' + id, data, auth),
    verify: (shopId: number, code: string) => action('/merchant/verify', { shopId, code }),
  }
}
export const venueApi = client()
