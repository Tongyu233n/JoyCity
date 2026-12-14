import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { account, token, storeToken, type Profile, type Session } from '../api/account'
import { notify } from '../lib/local'

export const useAuth = defineStore('auth', () => {
  const profile = ref<Profile | null>(null)
  const pending = ref(false)
  const owner = computed(() => (profile.value ? 'account-' + profile.value.id : 'guest'))
  const error = ref('')
  function clear() {
    storeToken()
    profile.value = null
    error.value = ''
  }
  window.addEventListener('joycity:expired', () => {
    clear()
    notify('登录已过期，请重新登录')
  })
  async function restore() {
    if (!token()) return
    pending.value = true
    const original = token()
    try {
      const user = await account.me()
      if (token() === original) profile.value = user
      error.value = ''
    } catch (e) {
      if (token() === original) error.value = (e as Error).message
    } finally {
      pending.value = false
    }
  }
  async function start(session: Session) {
    profile.value = null
    storeToken(session.token)
    await restore()
    if (!profile.value) throw new Error(error.value || '无法读取个人资料，请重新登录')
  }
  async function logout() {
    try {
      await account.logout()
      notify('已退出登录')
    } catch {
      notify('本地登录已清除，服务端会话可能仍有效')
    } finally {
      clear()
    }
  }
  return { profile, pending, owner, error, start, logout, restore }
})
