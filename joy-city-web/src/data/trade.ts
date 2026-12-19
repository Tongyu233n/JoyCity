import { at, dayKey, inDateRange } from '../lib/date.ts'

export type Status = '待支付' | '拼团中' | '待核销' | '已完成' | '已取消' | '已退款'
export interface Order {
  id: string
  owner: string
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
  offered?: boolean
  paid?: number
  refund?: number
  used?: number
  slot?: string
  day?: string
  group?: '开团' | '参团'
  leader?: string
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
export function defaultCoupons(): Coupon[] {
  return [
    {
      id: 'hundred',
      title: '悦享星期五 · 城市券',
      threshold: 20000,
      discount: 10000,
      stock: 120,
      flash: true,
    },
    {
      id: 'dinner',
      title: '火候炭烤 · 双人晚餐',
      threshold: 10000,
      discount: 3000,
      shop: 'grill',
      stock: 64,
    },
    { id: 'coffee', title: '木与光 · 下午茶', threshold: 3000, discount: 800, shop: 'cafe', stock: 256 },
    { id: 'any', title: '全城通用立减券', threshold: 2000, discount: 500, stock: 150 },
    {
      id: 'reward',
      title: '积分专享 · 全城通用',
      threshold: 3000,
      discount: 1000,
      stock: 240,
      cost: 100,
    },
    {
      id: 'reward2',
      title: '积分专享 · 餐饮券',
      threshold: 10000,
      discount: 2000,
      stock: 80,
      cost: 260,
      shop: 'grill',
    },
  ]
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
export function totals(list: Order[], period: string) {
  const match = (time?: number) => time != null && dayKey(time).startsWith(period)
  const sum = (field: 'paid' | 'refund' | 'used') =>
    list.reduce(
      (n, o) => n + (match(o[field]) ? (field === 'used' ? o.price - o.amount : o.amount) : 0),
      0,
    )
  return {
    paid: sum('paid'),
    refunded: sum('refund'),
    saved: sum('used'),
    count: list.filter((o) => match(o.used)).length,
  }
}
export const hours = Array.from({ length: 13 }, (_, i) => i + 9)
export function validSlot(slot: string, now: number) {
  const [day, court, hour] = slot.split('/')
  return (
    slot.split('/').length === 3 &&
    inDateRange(day, now, 6) &&
    /^[1-4]$/.test(court) &&
    hours.some((h) => String(h) === hour) &&
    at(day, Number(hour)) > now
  )
}
export function slotLabel(slot: string) {
  const [, court, hour] = slot.split('/')
  return court + ' 号场 · ' + hour + ':00 – ' + (Number(hour) + 1) + ':00'
}
