import { computed, watch } from 'vue'
import { defineStore } from 'pinia'
import { useSettings, type City } from './settings'
import { useAuth } from './auth'
import { local, notify } from '../lib/local'
import { key, dayKey, at, inDateRange } from '../lib/date'
import { articlesFor, notesFor, shopsFor, type Note } from '../data/city'
import {
  defaultCoupons,
  type Wallet,
  type Order,
  type Status,
  eligible,
  canTransition,
  slotLabel,
  validSlot,
} from '../data/trade'

import { defaultRules, member } from '../data/membership'
type Claim = {
  id: string
  owner: string
  batch: string
  created: number
  status: '排队中' | '领取成功' | '领取失败'
  reason?: string
}
type Purchase = { coupon?: string; slot?: string; day?: string; group?: Order['group']; leader?: string }
type Notice = { id: string; title: string; body: string; path: string; time: number; read: boolean }
type Review = { id: string; order: string; shop: string; rating: number; content: string; reply: string }
type Comment = {
  id: string
  note: string
  author: string
  owner: string
  content: string
  hidden?: boolean
}
type Entry = { id: string; time: number; delta: number; reason: string; growth?: number }
type Applicant = {
  id: string
  owner: string
  name: string
  shop: string
  status: '待审核' | '已通过' | '已拒绝'
}
function customer(city: City) {
  return {
    liked: [] as string[],
    favorites: [] as string[],
    bookmarks: [] as string[],
    following: ['小满在' + city, '圆圆吃不饱'],
    subscriptions: ['区域快讯', '优惠活动', '场馆提醒'],
    reminders: [] as string[],
    history: [] as string[],
    checked: [] as string[],
    wallet: [] as Wallet[],
    signs: [] as string[],
    ledger: [{ id: 'welcome', time: Date.now(), delta: 120, reason: '新用户积分' }] as Entry[],
    inbox: [
      {
        id: 'new',
        title: '欢迎来到悦享同城',
        body: '选择感兴趣的内容，定制你的生活提醒。',
        path: '/subscriptions',
        time: Date.now(),
        read: false,
      },
    ] as Notice[],
  }
}
function createCity(city: City) {
  return {
    shops: shopsFor(city),
    articles: articlesFor(city),
    coupons: defaultCoupons(),
    orders: [] as Order[],
    publications: [] as Note[],
    comments: [] as Comment[],
    moderated: [] as string[],
    closedSlots: [] as string[],
    reviews: [] as Review[],
    customers: {} as Record<string, ReturnType<typeof customer>>,
    merchants: [] as Applicant[],
    reports: [] as { id: string; note: string; comment?: string; reason: string; closed: boolean }[],
    queue: [] as { owner: string; slot: string }[],
    rules: defaultRules(),
    claims: [] as Claim[],
    log: [] as { time: number; action: string }[],
    groupPrice: 9900,
    groupShop: 'grill',
    groupOpen: true,
  }
}
export function toggle(list: string[], value: string) {
  const i = list.indexOf(value)
  if (i >= 0) list.splice(i, 1)
  else list.unshift(value)
  return i < 0
}
export const useCity = defineStore('city', () => {
  const prefs = useSettings(),
    auth = useAuth()
  const cities = local<Record<string, ReturnType<typeof createCity>>>('demo', () => ({}))
  function refreshDefaults(city: City, current: ReturnType<typeof createCity>) {
    // Update bundled copy in existing browser storage without replacing edited articles or orders.
    const original = articlesFor(city)
    for (const article of current.articles) {
      const next = original.find((item) => item.id === article.id)
      if (!next) continue
      if (
        article.id === 'news' &&
        article.body.endsWith(
          '片区演示通知：预计 22:00 至次日 06:00 检修。\n\n这是模拟消息，用于演示区域订阅和日历提醒。实际信息请以当地供水部门公告为准。',
        )
      ) {
        article.body = next.body
        if (article.subtitle.endsWith('片区供水检修提醒')) article.subtitle = next.subtitle
        if (article.category === '民生公告') article.category = next.category
      }
      if (article.id === 'friday') article.body = article.body.replace('演示期间随时开放体验。', '')
      if (article.id === 'read') article.body = article.body.replace('活动内容和地址均为示例。', '')
    }
    const park = current.shops.find((x) => x.id === 'park')
    if (park?.description === '凭预约日期和核销码体验导览。门票类型及价格仅用于演示。')
      park.description = '按预约日期到场，凭核销码参加导览。'
    if (park?.product === '景区漫游单人体验票') park.product = '景区漫游单人票'
    const walk = current.shops.find((x) => x.id === 'walk')
    if (walk?.product === '城市摄影小团体验') walk.product = '城市摄影小团'
    for (const customer of Object.values(current.customers)) {
      const welcome = customer.ledger.find((e) => e.id === 'welcome')
      if (welcome?.reason === '新用户体验积分') welcome.reason = '新用户积分'
    }
  }
  function ensure() {
    cities.value[prefs.city] ??= createCity(prefs.city)
    const current = cities.value[prefs.city]
    current.customers[auth.owner] ??= customer(prefs.city)
    current.rules ??= defaultRules()
    current.claims ??= []
    current.queue ??= []
    refreshDefaults(prefs.city, current)
  }
  watch([() => prefs.city, () => auth.owner, () => cities.value], ensure, {
    immediate: true,
    flush: 'sync',
  })
  const db = computed(() => cities.value[prefs.city])
  const me = computed(() => db.value.customers[auth.owner])
  const points = computed(() => me.value.ledger.reduce((n, e) => n + e.delta, 0))
  const growth = computed(() => me.value.ledger.reduce((n, e) => n + (e.growth || 0), 0))
  const membership = computed(() => member(db.value.rules.levels, growth.value))
  const wait = computed(() => db.value.queue.filter((x) => x.owner === auth.owner).map((x) => x.slot))
  const claims = computed(() => db.value.claims.filter((c) => c.owner === auth.owner))
  const orders = computed(() => db.value.orders.filter((o) => o.owner === auth.owner))
  const allNotes = computed(() => [...db.value.publications, ...notesFor(prefs.city)])
  const notes = computed(() => allNotes.value.filter((n) => !db.value.moderated.includes(n.id)))
  const shops = computed(() => db.value.shops.filter((s) => s.open))
  const news = computed(() => db.value.articles.filter((n) => n.published))
  function log(action: string) {
    db.value.log.unshift({ time: Date.now(), action })
    db.value.log.splice(100)
  }
  function send(title: string, body: string, path: string, owner = auth.owner, category?: string) {
    const dest = db.value.customers[owner]
    if (!dest || (category && !dest.subscriptions.includes(category))) return
    dest.inbox.unshift({ id: key(), title, body, path, time: Date.now(), read: false })
  }
  function broadcast(title: string, body: string, path: string, category: string) {
    Object.keys(db.value.customers).forEach((owner) => send(title, body, path, owner, category))
  }
  function credit(delta: number, reason: string, owner = auth.owner, growth = 0) {
    db.value.customers[owner].ledger.unshift({ id: key(), time: Date.now(), delta, reason, growth })
  }
  function checkin(id: string) {
    const mark = prefs.today + id
    if (me.value.checked.includes(mark) || !shops.value.some((x) => x.id === id)) return
    me.value.checked.push(mark)
    const rule = db.value.rules.checkin
    credit(rule.points, '到店打卡', auth.owner, rule.growth)
    notify('打卡成功，获得 ' + rule.points + ' 积分')
  }
  function sign() {
    if (me.value.signs.includes(prefs.today)) return
    me.value.signs.push(prefs.today)
    const rule = db.value.rules.sign
    credit(rule.points, '每日签到', auth.owner, rule.growth)
    notify('签到成功，获得 ' + rule.points + ' 积分')
  }
  function visit(shop: string) {
    me.value.history = [shop, ...me.value.history.filter((x) => x !== shop)].slice(0, 30)
  }
  function publish(note: Note) {
    db.value.publications.unshift(note)
  }
  function claim(id: string) {
    const item = db.value.coupons.find((x) => x.id === id)
    if (!item || item.paused) return notify('该批次已暂停')
    if (item.starts && item.starts > Date.now()) return notify('尚未开抢')
    if (item.stock <= 0) return notify('已抢光')
    if (me.value.wallet.some((x) => x.id === id)) return notify('此批次已领取')
    if (item.cost && points.value < item.cost) return notify('积分不足')
    if (claims.value.some((c) => c.batch === id && c.status === '排队中')) return
    const ticket: Claim = {
      id: key(),
      owner: auth.owner,
      batch: id,
      created: Date.now(),
      status: '排队中',
    }
    db.value.claims.unshift(ticket)
    if (!item.flash) settle(db.value.claims[0])
    else notify('已提交抢券申请，可在券包查看进度')
  }
  // Only simulate a queued receipt in this browser. Inventory must be checked again when processing it.
  function settle(ticket: Claim) {
    if (ticket.status !== '排队中') return
    const item = db.value.coupons.find((x) => x.id === ticket.batch)
    const person = db.value.customers[ticket.owner]
    const balance = person.ledger.reduce((n, e) => n + e.delta, 0)
    if (
      !item ||
      item.paused ||
      item.stock <= 0 ||
      person.wallet.some((x) => x.id === ticket.batch) ||
      (item.cost || 0) > balance
    ) {
      ticket.status = '领取失败'
      ticket.reason =
        !item || item.paused
          ? '批次已暂停'
          : item.stock <= 0
            ? '已抢光'
            : (item.cost || 0) > balance
              ? '积分不足'
              : '重复领取'
      send(ticket.status, (item?.title || '优惠券') + ' · ' + ticket.reason, '/wallet', ticket.owner)
      return
    }
    if (item.cost) credit(-item.cost, '兑换' + item.title, ticket.owner)
    item.stock--
    person.wallet.unshift({ ...item, claimed: Date.now(), until: dayKey(Date.now(), 7) })
    person.reminders = person.reminders.filter((x) => x !== item.id)
    ticket.status = '领取成功'
    send('优惠券到账', item.title, '/wallet', ticket.owner)
    if (auth.owner === ticket.owner) notify('领取成功，已放入我的券包')
  }
  function busy(slot: string) {
    return (
      db.value.closedSlots.includes(slot) ||
      db.value.orders.some((o) => o.slot === slot && !['已取消', '已退款'].includes(o.status))
    )
  }
  function waiting(slot: string) {
    const index = db.value.queue.findIndex((x) => x.slot === slot && x.owner === auth.owner)
    if (index >= 0) {
      db.value.queue.splice(index, 1)
      return notify('已退出候补')
    }
    if (!validSlot(slot, Date.now()) || !busy(slot)) return notify('请刷新后重新选择场次')
    db.value.queue.push({ owner: auth.owner, slot })
    notify('已加入候补，递补后请在 5 分钟内支付')
  }
  function position(slot: string) {
    return db.value.queue.filter((x) => x.slot === slot).findIndex((x) => x.owner === auth.owner) + 1
  }
  function setSlot(slot: string, closed: boolean) {
    if (closed !== db.value.closedSlots.includes(slot)) toggle(db.value.closedSlots, slot)
    if (!closed && !busy(slot)) alertWait(slot)
  }
  function alertWait(slot: string) {
    if (busy(slot) || !validSlot(slot, Date.now()) || !shops.value.some((x) => x.id === 'sport')) return
    const i = db.value.queue.findIndex((x) => x.slot === slot)
    if (i < 0) return
    const { owner } = db.value.queue[i]
    const day = slot.split('/')[0]
    const id = placeOrder(owner, 'sport', { day, slot }, true)
    db.value.queue.splice(i, 1)
    send(
      '候补场次已开放',
      day + ' ' + slotLabel(slot) + ' 已为你锁定，请在 5 分钟内完成支付。',
      '/orders/' + id,
      owner,
      '场馆提醒',
    )
  }
  function openTeam(shop: string, id?: string) {
    return db.value.orders.find(
      (o) =>
        o.group === '开团' &&
        o.status === '拼团中' &&
        o.owner !== auth.owner &&
        o.shop === shop &&
        o.expires > prefs.now &&
        o.amount === db.value.groupPrice &&
        (!id || o.id === id),
    )
  }
  function create(shopId: string, opts: Purchase = {}) {
    return placeOrder(auth.owner, shopId, opts)
  }
  function placeOrder(owner: string, shopId: string, opts: Purchase, offered = false) {
    const shop = shops.value.find((s) => s.id === shopId)
    if (!shop) throw Error('该店铺暂不可用')
    const { slot, day, group } = opts
    const now = Date.now()
    if (group && (!db.value.groupOpen || shop.id !== db.value.groupShop)) throw Error('该拼团已结束')
    if (
      group &&
      db.value.orders.some(
        (o) =>
          o.owner === owner && o.group && o.shop === shopId && ['待支付', '拼团中'].includes(o.status),
      )
    )
      throw Error('已有进行中的拼团，请前往我的订单')
    if (shop.id === 'sport' && !slot) throw Error('请先选择场次')
    if (shop.category === '景点购票' && (!day || !inDateRange(day, now, 29)))
      throw Error('请选择有效的游玩日期')
    if (slot) {
      if (shopId !== 'sport' || slot.split('/')[0] !== day || !validSlot(slot, now))
        throw Error('场次无效或已过期')
      if (busy(slot)) throw Error('该时段已被占用，请重新选择')
    }
    const leader = group === '参团' ? openTeam(shopId, opts.leader) : undefined
    if (group === '参团' && !leader) throw Error('该拼团已结束，请选择其他拼团')
    const price = group ? db.value.groupPrice : shop.price
    if (!Number.isSafeInteger(price) || price <= 0 || price > shop.original)
      throw Error('当前价格有误，请重新选择')
    const coupon = db.value.customers[owner].wallet.find((c) => c.id === opts.coupon)
    if (opts.coupon && (!coupon || group || !eligible(coupon, shopId, price, now)))
      throw Error('这张券暂不可用')
    const id = key(),
      order: Order = {
        id,
        owner,
        offered,
        shop: shop.id,
        shopName: shop.name,
        title: shop.product,
        price: shop.original,
        amount: Math.max(0, price - (coupon?.discount || 0)),
        slot,
        day,
        group,
        leader: leader?.id,
        coupon: coupon?.id,
        status: '待支付',
        created: now,
        expires: slot
          ? Math.min(now + 300000, at(slot.split('/')[0], Number(slot.split('/')[2])))
          : Math.min(now + 900000, leader?.expires ?? Infinity),
        code: id.replaceAll('-', '').slice(0, 10).toUpperCase(),
      }
    if (coupon) coupon.order = id
    db.value.orders.unshift(order)
    return id
  }
  function update(o: Order, next: Status) {
    if (!canTransition(o.status, next)) return
    const now = Date.now()
    if ((o.status === '待支付' || o.status === '拼团中') && o.expires <= now)
      next = o.status === '待支付' ? '已取消' : '已退款'
    if (o.status === '待支付' && (next === '待核销' || next === '拼团中')) {
      if (o.group === '参团') {
        const leader = o.leader && db.value.orders.find((item) => item.id === o.leader)
        if (
          !leader ||
          leader.owner === o.owner ||
          leader.status !== '拼团中' ||
          leader.expires <= now ||
          leader.shop !== o.shop ||
          leader.amount !== o.amount
        ) {
          update(o, '已取消')
          return notify('该拼团已结束，订单已取消')
        }
        update(leader, '待核销')
      }
      o.paid = now
      if (next === '拼团中') o.expires = now + 1800000
    }
    o.status = next
    if (next === '已完成') {
      o.used = now
      const rule = db.value.rules.purchase
      const yuan = Math.floor(o.amount / 100)
      credit(yuan * rule.points, '核销 · ' + o.title, o.owner, yuan * rule.growth)
    }
    if (next === '已取消' || next === '已退款') {
      if (next === '已退款') o.refund = now
      const coupon = db.value.customers[o.owner]?.wallet.find((c) => c.order === o.id)
      if (coupon) delete coupon.order
      if (o.slot) alertWait(o.slot)
    }
    send('订单' + next, o.title, '/orders/' + o.id, o.owner)
    notify('订单' + next)
  }
  function expire() {
    for (const ticket of db.value.claims
      .filter((c) => c.status === '排队中' && prefs.now >= c.created + 500)
      .reverse())
      settle(ticket)
    for (const [owner, person] of Object.entries(db.value.customers)) {
      for (const reminder of person.reminders.slice()) {
        const batch = db.value.coupons.find((c) => c.id === reminder)
        if (!batch || batch.paused || !batch.stock) continue
        // A reminder for an always-open batch fires at the next Friday event.
        const now = prefs.now
        const friday = new Date(at(prefs.today, 12)).getUTCDay() === 5
        if (batch.starts ? batch.starts <= now : friday && now >= at(prefs.today, 20)) {
          toggle(person.reminders, reminder)
          send('开抢提醒', batch.title + ' 已开抢', '/coupons', owner)
        }
      }
    }
    if (db.value.queue.some((x) => !validSlot(x.slot, prefs.now)))
      db.value.queue = db.value.queue.filter((x) => validSlot(x.slot, prefs.now))
    for (const o of db.value.orders.slice()) {
      if (o.expires > Date.now()) continue
      if (o.status === '待支付') update(o, '已取消')
      if (o.status === '拼团中') update(o, '已退款')
    }
  }
  watch(
    () => shops.value.some((x) => x.id === 'sport'),
    (open) => {
      if (open) for (const slot of new Set(db.value.queue.map((x) => x.slot))) alertWait(slot)
    },
  )
  watch([() => prefs.now, () => prefs.city], expire, { immediate: true })
  return {
    db,
    me,
    points,
    orders,
    claims,
    wait,
    position,
    checkin,
    membership,
    growth,
    notes,
    allNotes,
    shops,
    news,
    send,
    broadcast,
    log,
    credit,
    sign,
    visit,
    publish,
    claim,
    busy,
    waiting,
    setSlot,
    openTeam,
    create,
    update,
  }
})
