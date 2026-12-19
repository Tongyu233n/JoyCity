<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ChevronRight,
  ClipboardList,
  CalendarDays,
  WalletCards,
  Ticket,
  Heart,
  History,
  Bell,
  MessageCircle,
  Gift,
  NotebookPen,
  Building2,
  LogOut,
  Settings2,
} from '@lucide/vue'
import { useCity, toggle } from '../stores/city'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import { useVenue } from '../stores/venue'
import { orderLink, when, venueApi, type Entry } from '../api/venue'
import { dayKey } from '../lib/date'
import { account, type Visit } from '../api/account'
import { key, money, timeLabel } from '../lib/date'
import { notify } from '../lib/local'
import { totals } from '../data/trade'
const s = useCity(),
  p = useSettings(),
  a = useAuth(),
  r = useRoute(),
  router = useRouter()
const v = useVenue()
const path = r.path
const menus = [
  ['我的订单', '/orders', ClipboardList],
  ['我的预约', '/bookings', CalendarDays],
  ['我的券包', '/wallet', Ticket],
  ['生活账单', '/bills', WalletCards],
  ['收藏与关注', '/saved', Heart],
  ['浏览历史', '/history', History],
  ['积分商城', '/points', Gift],
  ['生活订阅', '/subscriptions', Bell],
  ['消息中心', '/messages', MessageCircle],
  ['我的笔记', '/circle', NotebookPen],
  ['商家入驻', '/apply', Building2],
  ['编辑资料', '/profile', Settings2],
] as const
const avatarFailed = ref(false)
const safeAvatar = computed(() => {
  const image = a.profile?.avatar
  return image && /^(https:\/\/|\/(?!\/))/i.test(image) && !image.includes('\\') ? image : ''
})
watch(safeAvatar, () => (avatarFailed.value = false))
const nick = ref(''),
  avatar = ref(''),
  saving = ref(false),
  error = ref('')
const history = ref<Visit[]>([]),
  page = ref(1),
  total = ref(0)
const personal = computed(() => s.notes.filter((x) => x.owner === a.owner))
const recent = computed(() =>
  s.me.history.map((k) => s.shops.find((x) => x.id === k)).filter((x) => !!x),
)
const saved = computed(() => s.notes.filter((n) => s.me.bookmarks.includes(n.id)))
const period = ref(p.today.slice(0, 7)),
  annual = ref(false)
const month = computed(() => (annual.value ? period.value.slice(0, 4) : period.value))
const year = computed(() => Number(month.value.slice(0, 4)))
const ledger = ref<Entry[]>([]),
  ledgerError = ref('')
watch(
  [year, () => a.profile?.id],
  async ([y, user], _, cleanup) => {
    let skip = false
    cleanup(() => {
      skip = true
    })
    ledger.value = []
    ledgerError.value = ''
    if (!user || path !== '/bills' || !y) return
    try {
      const result = await venueApi.ledger(y)
      if (!skip) ledger.value = result
    } catch (e) {
      if (!skip) ledgerError.value = (e as Error).message
    }
  },
  { immediate: true },
)
const entries = computed(() =>
  ledger.value.filter((row) => dayKey(Date.parse(row.created)).startsWith(month.value)),
)
const venueTotal = computed(() =>
  entries.value.reduce((sum, row) => sum + (row.kind === 'REFUND' ? -row.amount : row.amount), 0),
)
const sums = computed(() => totals(s.orders, month.value))
const breakdown = computed(() =>
  Array.from({ length: 12 }, (_, i) => {
    const prefix = month.value.slice(0, 4) + '-' + String(i + 1).padStart(2, '0')
    return { prefix, totals: totals(s.orders, prefix) }
  }),
)
const billRows = computed(() =>
  s.orders.filter((o) =>
    [o.paid, o.refund, o.used].some(
      (t) => t && new Date(t + 8 * 3600000).toISOString().startsWith(month.value),
    ),
  ),
)
const applicant = ref(''),
  brand = ref('')
const applications = computed(() => s.db.merchants.filter((x) => x.owner === a.owner))
const onlyUnread = ref(false)
const notices = computed(() => v.data?.notices.filter((n) => !onlyUnread.value || !n.read) || [])
const messages = computed(() => s.me.inbox.filter((n) => !onlyUnread.value || !n.read))
watch(
  [() => a.profile, page],
  async ([user, current]) => {
    if (!user) {
      history.value = []
      total.value = 0
      nick.value = ''
      avatar.value = ''
      return
    }
    nick.value = user.nickname
    avatar.value = user.avatar || ''
    if (path !== '/history') return
    const owner = a.owner
    error.value = ''
    try {
      const response = await account.history(current)
      if (owner === a.owner && current === page.value) {
        history.value = response.items
        total.value = response.total
      }
    } catch (e) {
      if (owner === a.owner && current === page.value) error.value = (e as Error).message
    }
  },
  { immediate: true },
)
async function save() {
  if (!nick.value || saving.value) return
  if (avatar.value && (!/^(https:\/\/|\/(?!\/))/i.test(avatar.value) || avatar.value.includes('\\')))
    return notify('请填写 HTTPS 地址或本站路径')
  saving.value = true
  error.value = ''
  try {
    const owner = a.owner
    const user = await account.edit(nick.value, avatar.value)
    if (owner !== a.owner) return
    a.profile = user
    notify('资料已保存')
    router.replace('/me')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    saving.value = false
  }
}
function apply() {
  if (!brand.value || !applicant.value) return
  if (
    s.db.shops.some((x) => x.name === brand.value) ||
    s.db.merchants.some((x) => x.shop === brand.value && x.status === '待审核')
  )
    return notify('同名门店已存在或正在审核')
  s.db.merchants.unshift({
    id: key(),
    owner: a.owner,
    name: applicant.value,
    shop: brand.value,
    status: '待审核',
  })
  brand.value = ''
  applicant.value = ''
  notify('已提交本地审核')
}
function markAll() {
  if (v.unread) void v.read()
  for (const msg of s.me.inbox) msg.read = true
}
</script>
<template>
  <div class="stack" v-if="path === '/me'">
    <section class="panel user between">
      <div class="line">
        <img
          class="avatar"
          v-if="safeAvatar && !avatarFailed"
          :src="safeAvatar"
          referrerpolicy="no-referrer"
          alt="头像"
          @error="avatarFailed = true"
        /><b v-else class="avatar">{{ a.profile?.nickname.charAt(0) || '悦' }}</b>
        <div>
          <h1>{{ a.pending ? '读取中…' : a.profile?.nickname || '城市访客' }}</h1>
          <p class="muted">
            {{ p.city }} ·
            {{
              a.profile
                ? a.profile.phone.replace(/^(\d{3}).*(\d{3})$/, '$1****$2')
                : '无需登录即可浏览演示'
            }}
          </p>
        </div>
      </div>
      <RouterLink class="primary" to="/login" v-if="!a.profile && !a.pending">登录 / 注册</RouterLink
      ><button v-if="a.profile" @click="a.logout" class="ghost"><LogOut :size="16" />退出登录</button>
    </section>
    <div v-if="a.error" class="err">{{ a.error }} <button @click="a.restore">重新连接</button></div>
    <div class="account-totals panel">
      <RouterLink to="/wallet"
        ><b>{{ s.me.wallet.filter((c) => !c.order && c.until >= p.today).length }}</b
        >可用券</RouterLink
      >
      <RouterLink to="/points"
        ><b>{{ s.points }}</b
        >积分</RouterLink
      >
      <RouterLink to="/saved"
        ><b>{{ s.me.following.length }}</b
        >关注</RouterLink
      >
      <RouterLink to="/messages"
        ><b>{{ v.unread + s.me.inbox.filter((x) => !x.read).length }}</b
        >未读消息</RouterLink
      >
    </div>
    <div class="menus">
      <RouterLink
        v-for="[name, url, icon] in menus"
        class="panel between"
        :to="
          name === '我的笔记'
            ? personal.length
              ? '/author/' + encodeURIComponent(personal[0].author)
              : '/write'
            : url
        "
      >
        <span class="line"><component :is="icon" :size="20" class="accent" />{{ name }}</span
        ><ChevronRight :size="16"
      /></RouterLink>
    </div>
    <div class="between">
      <small>除登录、资料及接口历史外，本页为当前城市的本地演示数据。</small
      ><a href="./admin.html" target="_blank" rel="noopener" class="accent">商家与平台工作台 →</a>
    </div>
  </div>
  <div class="narrow stack" v-else-if="path === '/profile'">
    <form v-if="a.profile" class="panel stack" @submit.prevent="save">
      <h1>编辑个人资料</h1>
      <label class="field"
        >昵称<input v-model.trim="nick" required maxlength="180" class="input"
      /></label>
      <label class="field"
        >头像地址<input
          v-model.trim="avatar"
          maxlength="180"
          class="input"
          placeholder="HTTPS 地址或以 / 开头的本站路径"
      /></label>
      <p class="err" v-if="error">{{ error }}</p>
      <button class="primary" :disabled="saving || !nick">保存修改</button>
    </form>
    <div class="empty" v-else>
      登录后可修改资料<RouterLink class="primary" to="/login">前往登录</RouterLink>
    </div>
  </div>
  <div class="narrow stack" v-else-if="path === '/messages'">
    <div class="between">
      <h1>消息中心</h1>
      <div class="actions">
        <button @click="onlyUnread = !onlyUnread" class="light">
          {{ onlyUnread ? '全部消息' : '仅看未读' }}</button><button class="ghost" @click="markAll">
          全部已读
        </button>
      </div>
    </div>
    <p v-if="v.error" class="err">预约消息同步失败 · {{ v.error }}</p>
    <RouterLink
      v-for="n of notices"
      :key="'venue-' + n.id"
      :to="orderLink(n.orderId)"
      @click="!n.read && v.read(n.id)"
      class="panel list"
    >
      <div class="between">
        <h3><span v-if="!n.read" class="accent">● </span>{{ n.title }}</h3>
        <small>场馆预约 · {{ when(n.created) }}</small>
      </div>
      <p class="muted">{{ n.body }}</p>
    </RouterLink>
    <RouterLink
      v-for="msg of messages"
      :key="msg.id"
      :to="msg.path"
      @click="msg.read = true"
      class="panel list"
      ><div class="between">
        <h3><span v-if="!msg.read" class="accent">● </span>{{ msg.title }}</h3>
        <small>{{ timeLabel(msg.time) }}</small>
      </div>
      <p class="muted">{{ msg.body }}</p></RouterLink
    >
    <p class="empty" v-if="!messages.length && !notices.length">没有未读消息</p>
    <RouterLink class="accent" to="/subscriptions">设置提醒 →</RouterLink>
  </div>
  <div class="narrow stack" v-else-if="path === '/subscriptions'">
    <h1>{{ p.city }} · 生活订阅</h1>
    <div class="panel stack">
      <div v-for="item of ['区域快讯', '优惠活动', '场馆提醒']" class="between">
        <div class="list">
          <h3>{{ item }}</h3>
          <small>{{
            item === '区域快讯'
              ? '本地新增城市公告'
              : item === '优惠活动'
                ? '新券与活动上线'
                : '候补时段释放'
          }}</small>
        </div>
        <button
          type="button"
          role="switch"
          :aria-label="item"
          :aria-checked="s.me.subscriptions.includes(item)"
          @click="toggle(s.me.subscriptions, item)"
        >
          <i />
        </button>
      </div>
    </div>
    <section class="panel list">
      <h3>开抢提醒</h3>
      <div v-for="item of s.db.coupons.filter((x) => s.me.reminders.includes(x.id))" class="between">
        {{ item.title }}<button class="accent" @click="toggle(s.me.reminders, item.id)">取消提醒</button>
      </div>
      <RouterLink to="/coupons" class="accent">前往抢券中心 →</RouterLink>
    </section>
    <small>订阅仅影响当前浏览器的演示站内信。订单状态通知始终保留。</small>
  </div>
  <div class="stack" v-else-if="path === '/saved'">
    <h1>我的收藏与关注</h1>
    <div class="tiles">
      <section class="panel stack">
        <h2>商家 · {{ s.me.favorites.length }}</h2>
        <RouterLink
          v-for="shop in s.shops.filter((x) => s.me.favorites.includes(x.id))"
          :to="'/shop/' + shop.id"
          >{{ shop.name }} ›</RouterLink
        ><RouterLink to="/shops" class="accent">发现附近商家</RouterLink>
      </section>
      <section class="panel stack">
        <h2>笔记 · {{ saved.length }}</h2>
        <RouterLink v-for="n of saved" :to="'/note/' + n.id">{{ n.title }}</RouterLink><RouterLink
          to="/circle"
          class="accent"
          >逛悦享圈</RouterLink
        >
      </section>
      <section class="panel stack">
        <h2>关注 · {{ s.me.following.length }}</h2>
        <div class="between" v-for="name in s.me.following">
          <RouterLink :to="'/author/' + encodeURIComponent(name)">{{ name }}</RouterLink><button
            @click="toggle(s.me.following, name)"
            class="muted"
          >
            取消关注
          </button>
        </div>
      </section>
    </div>
  </div>
  <div v-else-if="path === '/history'" class="stack narrow">
    <div class="between">
      <h1>浏览历史</h1>
      <button class="ghost" @click="s.me.history = []">清空本地记录</button>
    </div>
    <RouterLink v-for="x in recent" class="panel between" :to="'/shop/' + x.id"
      >{{ x.name }}<ChevronRight
    /></RouterLink>
    <div v-if="!recent.length" class="empty">
      暂未浏览本地门店<RouterLink class="light" to="/shops">逛逛商家</RouterLink>
    </div>
    <div v-if="a.profile" class="panel stack">
      <h2>账号访问记录</h2>
      <small>来自服务端的真实门店记录，和上方演示记录分开保存。</small>
      <p v-if="error" class="err">{{ error }}</p>
      <p v-for="v of history">
        门店 {{ v.targetId }} · {{ v.kind === 'VIEW' ? '浏览' : '点击' }} ·
        {{ timeLabel(Date.parse(v.createdAt)) }}
      </p>
      <p v-if="!total && !error">暂无记录</p>
      <div class="line" v-if="total > 20">
        <button :disabled="page === 1" @click="page--">上一页</button>{{ page
        }}<button :disabled="page * 20 >= total" @click="page++">下一页</button>
      </div>
    </div>
  </div>
  <div v-else-if="path === '/bills'" class="stack narrow">
    <div class="between">
      <h1>生活账单</h1>
      <div class="actions">
        <input
          type="month"
          class="pill"
          aria-label="账单月份"
          v-model="period"
          :max="p.today.slice(0, 7)"
          @change="period ||= p.today.slice(0, 7)"
        /><button class="light" @click="annual = !annual">切到{{ annual ? '月' : '年' }}账单</button>
      </div>
    </div>
    <section class="panel stack" v-if="a.profile">
      <div class="between">
        <h2>在线预约 · 本期净支出</h2>
        <b v-if="!ledgerError" class="price">{{ money(venueTotal) }}</b>
      </div>
      <p v-if="ledgerError" class="err">{{ ledgerError }}</p>
      <p v-else-if="!entries.length" class="muted">本期暂无场馆流水</p>
      <RouterLink
        v-for="e of entries"
        :key="e.orderId + e.kind"
        :to="orderLink(e.orderId)"
        class="between divider"
      >
        <span
          >{{ e.city }} · {{ e.venue }} <small>#{{ e.orderId }}　{{ when(e.created) }}</small></span
        ><b>{{
          e.kind === 'USE' ? '到店核销' : (e.kind === 'PAY' ? '支付 ' : '退款 ') + money(e.amount)
        }}</b>
      </RouterLink>
      <small>所有城市的场馆模拟支付和退款单独统计，按流水发生日入账。</small>
    </section>
    <section class="panel user stack">
      <p>{{ month }} · 离线样例净支出</p>
      <h1>{{ money(sums.paid - sums.refunded) }}</h1>
      <div class="between">
        <span>实付 {{ money(sums.paid) }}</span
        ><span>退款 {{ money(sums.refunded) }}</span
        ><span>已核销 {{ sums.count }} 次</span><span>节省 {{ money(sums.saved) }}</span>
      </div>
    </section>
    <section v-if="annual" class="panel stack">
      <h2>月度明细</h2>
      <button
        class="between divider"
        v-for="(row, i) of breakdown"
        :key="row.prefix"
        @click="
          () => {
            period = row.prefix
            annual = false
          }
        "
      >
        <span>{{ i + 1 }} 月</span
        ><small>实付 {{ money(row.totals.paid) }} · 退款 {{ money(row.totals.refunded) }}</small
        ><b>净支出 {{ money(row.totals.paid - row.totals.refunded) }} ›</b>
      </button>
    </section>
    <RouterLink v-for="o of billRows" class="between panel" :to="'/orders/' + o.id"
      ><span>{{ o.title }} · {{ o.status }}</span
      ><b>{{ money(o.amount) }}</b></RouterLink
    >
    <div class="empty" v-if="!billRows.length">本期暂无交易</div>
    <small>按支付和退款实际发生时间统计，节省金额在核销后计入。</small>
  </div>
  <div class="narrow stack" v-else>
    <form class="panel stack" @submit.prevent="apply">
      <h1>商家入驻</h1>
      <p class="muted">本机演示流程，请用虚构资料填写。提交后可在平台工作台审核。</p>
      <label class="field"
        >商户名称<input class="input" required v-model.trim="applicant" maxlength="50" /></label
      ><label class="field"
        >首家门店<input class="input" required v-model.trim="brand" maxlength="50"
      /></label>
      <button class="primary" :disabled="!applicant || !brand">提交入驻申请</button>
    </form>
    <div class="panel between" v-for="m of applications">
      {{ m.name }} · {{ m.shop }}<span class="badge">{{ m.status }}</span>
    </div>
  </div>
</template>
<style scoped>
.user {
  padding: 32px;
  background: linear-gradient(125deg, var(--soft), var(--sky));
}
.avatar {
  object-fit: cover;
  width: 66px;
  height: 66px;
  background: var(--accent);
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 27px;
  color: white;
}
.account-totals {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  text-align: center;
  font-size: 13px;
}
.account-totals b {
  display: block;
  font-size: 24px;
  color: var(--accent);
}
.menus {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}
[role='switch'] {
  background: #ddd;
  border-radius: 32px;
  padding: 4px;
  width: 48px;
}
[role='switch'] i {
  display: block;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: white;
  transition: 0.2s;
}
[aria-checked='true'] {
  background: var(--accent);
}
[aria-checked='true'] i {
  transform: translateX(20px);
}
@media (max-width: 760px) {
  .menus {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }
  .menus a {
    padding: 14px 10px;
    font-size: 13px;
  }
  .menus .line {
    gap: 6px;
  }
  .user {
    padding: 20px;
  }
  .avatar {
    width: 44px;
    height: 44px;
    font-size: 20px;
  }
}
</style>
