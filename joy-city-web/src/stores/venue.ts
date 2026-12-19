import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useAuth } from './auth'
import { venueApi, type Mine } from '../api/venue'
import { notify } from '../lib/local'
export const useVenue = defineStore('venue', () => {
  const auth = useAuth()
  const data = ref<Mine>(),
    error = ref(''),
    offset = ref(0)
  const unread = computed(() => data.value?.notices.filter((n) => !n.read).length || 0)
  let seq = 0
  async function refresh() {
    if (!auth.profile) return
    const id = ++seq
    try {
      const result = await venueApi.mine()
      if (id !== seq) return
      offset.value = Date.parse(result.now) - Date.now()
      const old = data.value
      if (
        old &&
        result.orders.some(
          (o) => o.offered && o.status === 'UNPAID' && !old.orders.some((x) => x.id === o.id),
        )
      )
        notify('候补成功，请到「我的预约」尽快支付')
      data.value = result
      error.value = ''
    } catch (e) {
      if (id === seq) error.value = (e as Error).message
    }
  }
  async function read(id?: number) {
    try {
      await venueApi.read(id)
      await refresh()
    } catch (e) {
      notify((e as Error).message)
    }
  }
  watch(
    () => auth.profile?.id,
    (user, _, cleanup) => {
      ++seq
      data.value = undefined
      error.value = ''
      if (!user) return
      void refresh()
      const sync = () => {
        if (!document.hidden) void refresh()
      }
      const timer = setInterval(sync, 5000)
      document.addEventListener('visibilitychange', sync)
      cleanup(() => {
        clearInterval(timer)
        document.removeEventListener('visibilitychange', sync)
      })
    },
    { immediate: true, flush: 'sync' },
  )
  return { data, offset, unread, error, refresh, read }
})
