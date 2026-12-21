import type { City } from '../stores/settings'
export const categories = ['美食', '玩乐', '旅行'] as const
export type Topic = (typeof categories)[number]

const originals = {
  coffee: '1509042239860-f550ce710b93',
  lake: '1470770841072-f978cf4d019e',
  grill: '1544025162-d76694265947',
  sky: '1519681393784-d120267933ba',
  eat: '1517248135467-4c7edcad34c4',
  forest: '1441974231531-c6227db76b6e',
  bread: '1509440159596-0249088772ff',
  live: '1514525253161-7a46d19cd819',
}
export type PhotoKey = keyof typeof originals
export const photo = (name: PhotoKey) =>
  'https://images.unsplash.com/photo-' + originals[name] + '?w=600'

export interface Shop {
  image?: string
  productId?: number
  slug?: string
  stock?: number
  selling?: boolean
  telephone?: string
  intro?: string
  available?: number
  reviewCount?: number
  groupPrice?: number
  groupMinutes?: number
  dealId?: number
  revision?: number
  id: string
  name: string
  category: string
  picture: PhotoKey
  rating: number
  distance: number
  address: string
  hours: string
  product: string
  price: number
  original: number
  open: boolean
  description: string
}

export interface Article {
  cover?: string | null
  coverId?: number | null
  revision?: number
  publishedAt?: number
  city?: string
  id: string
  title: string
  subtitle: string
  body: string
  category: string
  featured: boolean
  published: boolean
}
export interface Note {
  city?: City
  gallery?: string
  authorId?: string
  images?: string[]
  created?: number
  comments?: number
  avatar?: string
  id: string
  title: string
  author: string
  content: string
  image: string
  topic: Topic
  height: number
  likes: number
  near: boolean
  shop?: string
  owner?: string
  hidden?: boolean
}
export const distance = (metres: number) =>
  metres == null ? '距离未知' : metres < 1000 ? metres + ' m' : (metres / 1000).toFixed(1) + ' km'

export const shopImage = (shop: Shop) => shop.image || photo(shop.picture)
export function openNow(shop: Shop, now: number) {
  if (!shop.open) return false
  const [open, close] = shop.hours.split(/\s*[–-]\s*/)
  const hm = new Date(now + 8 * 3600000).toISOString().slice(11, 16)
  return open < close ? open <= hm && hm < close : open <= hm || hm < close
}
export const shopPath = (shop: Shop) =>
  shop.category === '运动场馆' ? '/venues?shop=' + shop.id : '/shop/' + shop.id
