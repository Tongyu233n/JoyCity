import type { Entry } from '../api/venue.ts'
import { dayKey } from '../lib/date.ts'

export type Status = '待支付' | '拼团中' | '待核销' | '已完成' | '已取消' | '已退款'
export interface Order {
  id: string
  title: string
  shop: string
  shopName: string
  price: number
  amount: number
  code: string
  coupon?: string
  status: Status
  created: number
  expires: number
  paid?: number
  refund?: number
  used?: number
  day?: string
  group?: '开团' | '参团'
  leader?: string
  reviewRating?: number
  reviewContent?: string
  reviewReply?: string
  teamId?: string
  city?: string
}
export interface Coupon {
  id: string
  title: string
  threshold: number
  discount: number
  shop?: string
  cost?: number
  stock: number
  flash?: boolean
  paused?: boolean
  starts?: number
}
export interface Wallet {
  id: string
  discount: number
  threshold: number
  shop?: string
  title: string
  claimed: number
  until: string
  order?: string
}
export function eligible(c: Wallet, shop: string, price: number, now: number) {
  return !c.order && c.until >= dayKey(now) && (!c.shop || c.shop === shop) && price >= c.threshold
}
export function canTransition(status: Status, next: Status) {
  const allowed: Record<Status, Status[]> = {
    待支付: ['已取消', '待核销', '拼团中'],
    拼团中: ['已退款', '待核销'],
    待核销: ['已退款', '已完成'],
    已完成: [],
    已取消: [],
    已退款: [],
  }
  return allowed[status].includes(next)
}

export type BillItem = {
  id: string
  city: string
  name: string
  category: '场馆' | '门票' | '套餐' | '拼团'
  time: number
  kind: '支付' | '退款' | '核销'
  amount: number
}
// Use the time of each event, including refunds in a different month and later redemptions.
export function billItems(orders: Order[], venues: Entry[] = []) {
  const rows: BillItem[] = venues.map((v) => ({
    id: String(v.orderId),
    city: v.city,
    name: v.venue,
    category: '场馆',
    time: Date.parse(v.created),
    kind: v.kind === 'PAY' ? '支付' : v.kind === 'REFUND' ? '退款' : '核销',
    amount: v.kind === 'USE' ? 0 : v.amount,
  }))
  for (const o of orders) {
    const item = {
      id: o.id,
      city: o.city || '',
      name: o.shopName + ' · ' + o.title,
      category: (o.day ? '门票' : o.group ? '拼团' : '套餐') as BillItem['category'],
    }
    if (o.paid) rows.push({ ...item, time: o.paid, kind: '支付', amount: o.amount })
    if (o.refund) rows.push({ ...item, time: o.refund, kind: '退款', amount: o.amount })
    if (o.used)
      rows.push({ ...item, time: o.used, kind: '核销', amount: Math.max(0, o.price - o.amount) })
  }
  return rows.sort((a, b) => b.time - a.time)
}
export function summarize(rows: BillItem[], prefix: string) {
  const result = { paid: 0, refunded: 0, saved: 0, count: 0 }
  for (const e of rows) {
    if (!dayKey(e.time).startsWith(prefix)) continue
    if (e.kind === '支付') result.paid += e.amount
    else if (e.kind === '退款') result.refunded += e.amount
    else {
      result.saved += e.amount
      result.count++
    }
  }
  return result
}
