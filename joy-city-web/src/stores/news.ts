import { ref, watch } from 'vue'
import { request } from '../api/account'
import type { Article } from '../data/city'
import { useSettings } from './settings'

export function useNews() {
  const p = useSettings(),
    news = ref<Article[]>([]),
    newsError = ref('')
  let sequence = 0
  async function loadNews() {
    const handle = ++sequence
    try {
      const data = await request<Article[]>(
        'GET',
        '/news?city=' + encodeURIComponent(p.city),
        undefined,
        false,
      )
      if (handle !== sequence) return
      news.value = data
      newsError.value = ''
    } catch (e) {
      if (handle === sequence) newsError.value = (e as Error).message
    }
  }
  watch(
    () => p.city,
    () => {
      news.value = []
      void loadNews()
    },
    { immediate: true },
  )
  function refresh() {
    if (!document.hidden) void loadNews()
  }
  setInterval(refresh, 15000)
  window.addEventListener('focus', refresh)
  document.addEventListener('visibilitychange', refresh)
  return { news, newsError, loadNews }
}
