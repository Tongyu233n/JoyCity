import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'

export const useDesk = defineStore('desk', () => {
  const route = useRoute(),
    s = useCity(),
    prefs = useSettings()
  const merchant = computed(() => route.path.startsWith('/merchant'))
  const shopId = ref('')
  const shop = computed(() => s.db.shops.find((it) => it.id === shopId.value) || s.db.shops[0])
  watch(
    () => prefs.city,
    () => (shopId.value = ''),
  )
  const orders = computed(() => s.db.orders.filter((o) => !merchant.value || o.shop === shop.value.id))
  const reviews = computed(() => s.db.reviews.filter((r) => !merchant.value || r.shop === shop.value.id))
  function log(text: string) {
    s.log((merchant.value ? '商家 · ' + shop.value.name : '平台') + ' ｜ ' + text)
  }
  return { shop, shopId, merchant, orders, reviews, log }
})
