import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useRouter } from 'vue-router'
import { useSettings } from './settings'
import { useAuth } from './auth'
import { useNews } from './news'
import { account, request, token } from '../api/account'
import { notify } from '../lib/local'
import type { Note, Shop } from '../data/city'
import type { Coupon, Wallet, Order } from '../data/trade'
import { key } from '../lib/date'
import { member, defaultRules } from '../data/membership'

type Kind = 'LIKE' | 'FOLLOW' | 'NOTE' | 'SHOP'
type Relation = { id: string; kind: Kind; name?: string }
type Review = {
  id: string
  order: string
  shop: string
  rating: number
  content: string
  reply: string
  author: string
}
type Activity = {
  day: string
  shop: string
  minutes: number
  name: string
  address: string
  hours: string
  open: boolean
}
type Claim = {
  id: string
  batch: string
  title: string
  created: number
  status: string
  reason?: string
}
type Team = {
  id: string
  shop: string
  leaderId: string
  leader: string
  expires: number
  price: number
}
type Life = {
  profile: { points: number; growth: number }
  subscriptions: string[]
  history: string[]
  checked: string[]
  signs: string[]
  ledger: { id: string; delta: number; growth: number; reason: string; time: number }[]
  inbox: { id: string; path: string; title: string; body: string; time: number; read: boolean }[]
}
type Trade = { wallet: Wallet[]; claims: Claim[]; orders: Order[]; reminders: string[] }
const blank = (): Life => ({
  profile: { points: 0, growth: 0 },
  subscriptions: [],
  history: [],
  checked: [],
  signs: [],
  ledger: [],
  inbox: [],
})
const initial = (): Trade => ({ wallet: [], claims: [], orders: [], reminders: [] })
export function listNotes(rows: Note[]) {
  return rows.map((n) => ({
    ...n,
    images: n.gallery ? (JSON.parse(n.gallery) as string[]) : [n.image],
  }))
}

export const useCity = defineStore('city', () => {
  const p = useSettings(),
    auth = useAuth(),
    router = useRouter()
  const news = useNews()
  const life = ref(blank()),
    trade = ref(initial()),
    relations = ref<Relation[]>([]),
    itinerary = ref<Activity[]>([])
  const shops = ref<Shop[]>([]),
    notes = ref<Note[]>([]),
    teams = ref<Team[]>([])
  const db = ref({ coupons: [] as Coupon[], reviews: [] as Review[], rules: defaultRules() })
  const loading = ref(true),
    error = ref(''),
    personalError = ref(''),
    personalPending = ref(false)
  const byKind = (k: Kind) => relations.value.filter((r) => r.kind === k).map((r) => r.id)
  const me = computed(() => ({
    ...life.value,
    ...trade.value,
    liked: byKind('LIKE'),
    following: byKind('FOLLOW'),
    favorites: byKind('SHOP'),
    bookmarks: byKind('NOTE'),
    authors: relations.value.filter((x) => x.kind === 'FOLLOW'),
  }))
  const points = computed(() => life.value.profile.points),
    growth = computed(() => life.value.profile.growth)
  const membership = computed(() => member(db.value.rules.levels, growth.value))
  const orders = computed(() => trade.value.orders)
  const claims = computed(() => trade.value.claims)
  const query = () => '?city=' + encodeURIComponent(p.city)
  const read = <T>(path: string, priv = false) => request<T>('GET', path + query(), undefined, priv)
  let publicId = 0,
    privateId = 0,
    teamId = 0
  async function refreshTeams() {
    const seq = ++teamId
    try {
      const rows = await read<Team[]>('/teams')
      if (seq === teamId) teams.value = rows
    } catch (e) {
      if (seq === teamId) error.value = (e as Error).message
    }
  }
  async function loadCatalog() {
    const id = ++publicId,
      groupId = ++teamId
    try {
      const [stores, posts, reviews, rules, coupons, groups] = await Promise.all([
        read<Shop[]>('/shops'),
        read<Note[]>('/notes'),
        read<Review[]>('/reviews'),
        read<ReturnType<typeof defaultRules>>('/membership/rules'),
        read<Coupon[]>('/coupons'),
        read<Team[]>('/teams'),
      ])
      if (id !== publicId) return
      shops.value = stores
      notes.value = listNotes(posts)
      db.value = { reviews, rules, coupons }
      if (groupId === teamId) teams.value = groups
      error.value = ''
    } catch (e) {
      if (id === publicId) error.value = (e as Error).message
    } finally {
      if (id === publicId) loading.value = false
    }
  }
  async function loadMine() {
    const id = ++privateId
    if (!auth.profile || !token()) return
    try {
      const [profile, social, stops, purchases] = await Promise.all([
        read<Life>('/me/life', true),
        read<Relation[]>('/me/relations', true),
        read<Activity[]>('/me/itinerary', true),
        read<Trade>('/me/trade', true),
      ])
      if (id !== privateId) return
      life.value = profile
      relations.value = social
      itinerary.value = stops
      trade.value = purchases
      personalError.value = ''
    } catch (e) {
      if (id === privateId) personalError.value = (e as Error).message
    } finally {
      if (id === privateId) personalPending.value = false
    }
  }
  async function reload() {
    await Promise.all([loadMine(), loadCatalog()])
  }
  watch(
    () => p.city,
    () => {
      loading.value = true
      shops.value = []
      notes.value = []
      teams.value = []
      db.value = { reviews: [], coupons: [], rules: defaultRules() }
      void loadCatalog()
    },
    { immediate: true, flush: 'sync' },
  )
  watch(
    [() => p.city, () => auth.owner],
    () => {
      life.value = blank()
      trade.value = initial()
      relations.value = []
      itinerary.value = []
      personalError.value = ''
      personalPending.value = !!auth.profile
      void loadMine()
    },
    { immediate: true, flush: 'sync' },
  )
  function refresh() {
    if (!document.hidden) void reload()
  }
  window.addEventListener('focus', refresh)
  setInterval(refresh, 45000)
  setInterval(() => {
    if (
      !document.hidden &&
      ['/groups', '/checkout'].some((x) => router.currentRoute.value.path.startsWith(x))
    )
      void refreshTeams()
    if (
      !document.hidden &&
      auth.profile &&
      ['/orders', '/groups', '/messages', '/wallet', '/coupons'].some((x) =>
        router.currentRoute.value.path.startsWith(x),
      )
    ) {
      void loadMine()
    }
  }, 7000)

  function requireLogin() {
    if (auth.profile) return true
    void router.push({ path: '/login', query: { next: router.currentRoute.value.fullPath } })
    return false
  }
  const active = new Set<string>()
  async function act(
    path: string,
    data?: object,
    method = 'POST',
    message = '',
    refreshAll = false,
  ) {
    if (!requireLogin() || active.has(path)) return false
    active.add(path)
    try {
      await request(method, path, data, true, { 'Idempotency-Key': key() })
      await (refreshAll ? reload() : loadMine())
      if (message) notify(message)
      return true
    } catch (e) {
      notify((e as Error).message)
      if (refreshAll) await reload()
      return false
    } finally {
      active.delete(path)
    }
  }
  async function relate(kind: Kind, id: string) {
    const enabled = !byKind(kind).includes(id)
    await act(
      '/me/relations',
      { kind, targetId: Number(id), enabled },
      'PUT',
      kind === 'LIKE'
        ? ''
        : kind === 'FOLLOW'
          ? enabled
            ? '已关注'
            : '已取消关注'
          : enabled
            ? '已收藏'
            : '已取消收藏',
      kind === 'LIKE',
    )
  }
  async function visit(id: string) {
    if (!auth.profile) return
    try {
      await account.visit(Number(id), 'VIEW')
      await loadMine()
    } catch (e) {
      notify((e as Error).message)
    }
  }
  function openTeam(shop: string, id?: string) {
    return teams.value.find(
      (t) =>
        t.shop === shop &&
        t.expires > p.now &&
        (!id || t.id === id) &&
        Number(t.leaderId) !== auth.profile?.id,
    )
  }
  function update(o: Order, next: string) {
    const op = next === '已取消' ? 'cancel' : next === '已退款' ? 'refund' : 'pay'
    return act(
      '/shop-orders/' + o.id + '/' + op,
      undefined,
      'POST',
      op === 'cancel' ? '订单已取消' : op === 'refund' ? '退款已完成' : '已支付',
      true,
    )
  }
  return {
    db,
    me,
    shops,
    notes,
    teams,
    orders,
    claims,
    points,
    growth,
    membership,
    itinerary,
    loading,
    error,
    personalError,
    personalPending,
    ...news,
    refreshTeams,
    requireLogin,
    loadCatalog,
    loadMine,
    reload,
    act,
    relate,
    openTeam,
    visit,
    update,
    sign: () => act('/me/sign', undefined, 'POST', '签到成功'),
    checkin: (id: string) => act('/shops/' + id + '/checkin', undefined, 'POST', '打卡成功'),
    subscribe: (label: string) =>
      act(
        '/me/subscriptions',
        { city: p.city, label, enabled: !me.value.subscriptions.includes(label) },
        'PUT',
        '订阅偏好已更新',
      ),
    readMessage: (id?: string) => act('/me/messages/read' + (id ? '?id=' + id : '')),
    claim: (id: string) => act('/coupons/' + id + '/claim', undefined, 'POST', '已放入券包', true),
    remind: (id: string) =>
      act(
        '/coupons/' + id + '/reminder?enabled=' + !me.value.reminders.includes(id),
        undefined,
        'PUT',
        '提醒已更新',
      ),
    clearHistory: () => act('/me/history', undefined, 'DELETE', '已清空浏览历史'),
  }
})
