import { ref, watch, type Ref } from 'vue'

export const toast = ref('')
let timeout: ReturnType<typeof setTimeout>
export function notify(message: string) {
  toast.value = message
  clearTimeout(timeout)
  timeout = setTimeout(() => (toast.value = ''), 3200)
}

export function read<T>(key: string, factory: () => T): T {
  try {
    const text = localStorage.getItem(key)
    if (text !== null) return JSON.parse(text) as T
  } catch {
    notify('加载失败，请刷新重试')
  }
  return factory()
}

// Shared city state is per browser. Keep account profiles and session tokens separate.
export function local<T>(key: string, factory: () => T) {
  const cacheKey = 'joycity:v1:' + key
  const state = ref(read(cacheKey, factory)) as Ref<T>
  let syncing = false
  watch(
    state,
    (v) => {
      if (syncing) return
      try {
        localStorage.setItem(cacheKey, JSON.stringify(v))
      } catch {
        notify('浏览器存储空间不足，当前修改只在本页有效')
      }
    },
    { deep: true, flush: 'sync' },
  )
  window.addEventListener('storage', (e) => {
    if (e.key !== cacheKey) return
    syncing = true
    try {
      state.value = read(cacheKey, factory)
    } finally {
      syncing = false
    }
  })
  return state
}
