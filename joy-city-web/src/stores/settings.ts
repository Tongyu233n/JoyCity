import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'
import { local } from '../lib/local'
import { portal } from '../api/account'
import { dayKey } from '../lib/date'

export const cityBook = {
  长春: {
    park: '南湖公园',
    street: '桂林路',
    mall: '红旗街',
    spot: '净月潭',
    landmark: '长春站',
    temperature: -9,
    sky: '晴',
    air: 32,
  },
  杭州: {
    park: '西湖',
    street: '湖滨路',
    mall: '武林广场',
    spot: '雷峰塔',
    landmark: '雷峰塔',
    temperature: 12,
    sky: '多云',
    air: 61,
  },
  深圳: {
    park: '人才公园',
    street: '东门老街',
    mall: '海岸城',
    spot: '世界之窗',
    landmark: '市中心天际线',
    temperature: 22,
    sky: '晴',
    air: 29,
  },
  哈尔滨: {
    park: '太阳岛',
    street: '中央大街',
    mall: '江畔路',
    spot: '冰雪大世界',
    landmark: '圣索菲亚教堂',
    temperature: -15,
    sky: '小雪',
    air: 41,
  },
}
export type City = keyof typeof cityBook
export const cities = Object.keys(cityBook) as City[]
export const useSettings = defineStore('settings', () => {
  const city = local<City>(portal === 'USER' ? 'city' : portal + ':city', () => '长春')
  if (!cities.includes(city.value)) city.value = '长春'
  const place = computed(() => cityBook[city.value])
  const ice = local(portal === 'USER' ? 'ice' : portal + ':ice', () => false)
  watch(ice, (v) => document.documentElement.classList.toggle('ice', v), { immediate: true })
  const now = ref(Date.now())
  const today = computed(() => dayKey(now.value))
  setInterval(() => (now.value = Date.now()), 1000)
  return { city, ice, place, now, today }
})
