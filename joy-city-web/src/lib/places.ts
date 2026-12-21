import type { City } from '../stores/settings'

export const centers: Record<City, [number, number]> = {
  长春: [125.3235, 43.8171],
  杭州: [120.1551, 30.2741],
  深圳: [114.0579, 22.5431],
  哈尔滨: [126.6424, 45.756],
}
export function amap(city: string, keyword: string, view: 'map' | 'list' = 'map') {
  return (
    'https://uri.amap.com/search?' +
    new URLSearchParams({ keyword, city, view, src: 'JoyCity', callnative: '0' })
  )
}
export const clockMinutes = (minutes: number) =>
  [Math.floor(minutes / 60), minutes % 60].map((n) => String(n).padStart(2, '0')).join(':')
