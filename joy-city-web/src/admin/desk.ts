import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import { merchantPortal, employee } from './auth'
import { useSettings } from '../stores/settings'
import { request } from '../api/account'
import { notify } from '../lib/local'

export const useDesk = defineStore('desk', () => {
  const settings = useSettings(),
    shopId = ref('')
  const shop = computed(() => employee.value?.shops.find((x) => String(x.id) === shopId.value))
  const query = computed(
    () =>
      '?city=' +
      encodeURIComponent(settings.city) +
      (merchantPortal ? '&shop=' + shopId.value : ''),
  )
  watch(
    () => employee.value?.userId,
    () => {
      shopId.value = ''
    },
  )
  return { merchant: merchantPortal, shopId, shop, query }
})

export function useResource<T>(path: string, initial: T) {
  const data = ref<T>(initial),
    error = ref(''),
    loading = ref(false)
  let seq = 0
  async function refresh() {
    const id = ++seq
    loading.value = true
    try {
      const value = await request<T>('GET', path)
      if (seq === id) {
        data.value = value
        error.value = ''
      }
    } catch (e) {
      if (seq === id) {
        error.value = (e as Error).message
        notify(error.value)
      }
    } finally {
      if (seq === id) loading.value = false
    }
  }
  void refresh()
  return { data, refresh, error, loading }
}
export interface Application {
  id: number
  name: string
  city: string
  contact: string
  category: string
  shop: string
  address: string
  claimId?: number
  licenseId: number
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  reason?: string
  created: number
}
export const stages = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '需补充' }
