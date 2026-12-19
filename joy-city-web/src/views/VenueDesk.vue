<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { ChartNoAxesCombined, ScanLine, RefreshCw, CalendarDays, Store } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import {
  client,
  catalog,
  operator,
  clock,
  when,
  statusText,
  type Slot,
  type Report,
  type Venue,
} from '../api/venue'
import { dayKey, money } from '../lib/date'
import { notify } from '../lib/local'
import SlotGrid from '../components/SlotGrid.vue'
const p = useSettings(),
  auth = useAuth()
let api = client(),
  seq = 0
const local = ref(false),
  playground = ref(false),
  venues = ref<Venue[]>([]),
  shop = ref(0),
  day = ref(p.today)
const busy = ref(false),
  error = ref(''),
  loading = ref(false),
  report = ref<Report>(),
  code = ref(''),
  feedback = ref('')
const slot = ref<Slot>(),
  price = ref(0),
  opens = ref(''),
  open = ref(true)
const stats = computed(() => {
  const d = report.value
  return d
    ? [
        ['净收款', money(d.netCents), '已支付金额扣除退款'],
        ['候补成交额', money(d.recoveredCents), d.recovered + ' 场递补后支付且未退'],
        [
          '取消 / 退款',
          d.cancellations + ' 笔',
          d.orders.filter((o) => o.status === 'REFUNDED').length + ' 笔已退款',
        ],
        ['到店核销', d.used + ' 场', d.orders.filter((o) => o.status === 'READY').length + ' 场待核销'],
      ]
    : []
})
async function init(sample = false) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  venues.value = []
  shop.value = 0
  local.value = false
  try {
    const data = await catalog(p.city)
    playground.value = data.playground
    day.value = dayKey(Date.parse(data.now))
    if (!sample && !auth.profile) return
    api = client(sample ? await operator() : undefined)
    local.value = sample
    venues.value = await api.managed()
    shop.value = venues.value.find((v) => v.city === p.city)?.id || venues.value[0]?.id || 0
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
async function load() {
  if (!shop.value || !day.value) return
  const n = ++seq
  loading.value = true
  try {
    const data = await api.report(shop.value, day.value)
    if (n === seq) {
      report.value = data
      error.value = ''
    }
  } catch (e) {
    if (n === seq) error.value = (e as Error).message
  } finally {
    if (n === seq) loading.value = false
  }
}
watch([day, shop], () => {
  ++seq
  report.value = undefined
  slot.value = undefined
  feedback.value = ''
  code.value = ''
  void load()
})
watch(
  () => auth.profile?.id,
  () => {
    if (!local.value && !auth.pending) void init()
  },
)
watch(
  () => auth.pending,
  (pending) => {
    if (!pending && !local.value) void init()
  },
)
if (!auth.pending) void init()
const timer = setInterval(() => {
  if (!busy.value && !loading.value && !document.hidden) void load()
}, 6000)
onUnmounted(() => {
  ++seq
  clearInterval(timer)
})
function pick(s: Slot) {
  editError.value = ''
  slot.value = s
  price.value = s.price / 100
  open.value = s.state !== 'BLOCKED'
  opens.value = new Date(Date.parse(s.opens) + 28800000).toISOString().slice(0, 19)
  if (innerWidth <= 760)
    document.querySelector('#edit-slot')?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}
const current = computed(() => report.value?.slots.find((s) => s.id === slot.value?.id))
const stale = computed(
  () =>
    slot.value &&
    (current.value?.price !== slot.value.price ||
      current.value?.opens !== slot.value.opens ||
      current.value?.state !== slot.value.state),
)
const editError = ref('')
async function save() {
  if (busy.value || !slot.value || stale.value) return
  busy.value = true
  editError.value = ''
  try {
    await api.change(slot.value.id, {
      open: open.value,
      price: Math.round(price.value * 100),
      opens: new Date(opens.value + '+08:00').toISOString(),
    })
    slot.value = undefined
    notify('排期已更新')
  } catch (e) {
    editError.value = (e as Error).message
  } finally {
    await load()
    busy.value = false
  }
}
async function verify() {
  if (busy.value) return
  busy.value = true
  feedback.value = ''
  try {
    const receipt = await api.verify(shop.value, code.value.trim().toUpperCase())
    feedback.value = '核销成功 · 订单 #' + receipt.id
    code.value = ''
  } catch (e) {
    feedback.value = (e as Error).message
  } finally {
    await load()
    busy.value = false
  }
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <div>
        <h1>场馆工作台</h1>
        <p class="muted">按开场日期统计 · 北京时间 · 模拟交易</p>
      </div>
      <div class="actions">
        <RouterLink class="ghost" to="/venues">用户选场页</RouterLink>
        <button v-if="playground" :disabled="busy || auth.pending" class="light" @click="init(!local)">
          {{ local ? '退出示例身份' : '体验示例场馆' }}
        </button>
      </div>
    </div>
    <div class="panel between" v-if="error">
      <span role="alert" class="err">{{ error }}</span
      ><button class="ghost" @click="shop ? load() : init()">重试</button>
    </div>
    <div v-if="!shop && !busy && !auth.pending && !error" class="empty">
      <Store :size="40" />
      <h2>{{ auth.profile ? '当前账号没有可管理的场馆' : '登录场馆经营者账号' }}</h2>
      <p v-if="playground">点击「体验示例场馆」，可管理四座城市的示例球馆。操作会写入本机数据库。</p>
      <RouterLink class="primary" v-if="!auth.profile" to="/login?next=/venue-desk">前往登录</RouterLink>
    </div>
    <div class="between" v-if="shop">
      <div class="actions">
        <select class="pill" v-model="shop" aria-label="管理场馆" :disabled="busy">
          <option v-for="v in venues" :value="v.id">{{ v.city }} · {{ v.name }}</option>
        </select>
        <input class="pill" type="date" aria-label="营业日期" v-model="day" :disabled="busy" required />
        <button class="ghost" @click="day = p.today">今天</button>
      </div>
      <small
        >{{ local ? '示例经营者' : '经营者' }}　<button @click="load" :disabled="loading">
          <RefreshCw :size="14" /> {{ report ? clock(report.now) + ' 更新' : '刷新' }}
        </button></small
      >
    </div>
    <template v-if="report">
      <div class="stats">
        <div class="panel" v-for="[label, value, sub] of stats" :key="label">
          <span>{{ label }}</span
          ><strong>{{ value }}</strong
          ><small>{{ sub }}</small>
        </div>
      </div>
      <div class="split">
        <div class="stack">
          <section class="panel stack">
            <div class="between">
              <h2><ChartNoAxesCombined :size="20" /> 场次订单</h2>
              <small>共 {{ report.orders.length }} 笔</small>
            </div>
            <div v-if="report.orders.length" class="orders">
              <div v-for="o of report.orders" :key="o.id" class="between divider">
                <div>
                  <b>{{ clock(o.start) }} · {{ o.court }}</b>
                  <span class="badge" v-if="o.offered">候补</span><br /><small
                    >#{{ o.id }}　{{
                      o.usedAt
                        ? when(o.usedAt) + ' 核销'
                        : o.paidAt
                          ? when(o.paidAt) + ' 支付'
                          : '未付款'
                    }}</small
                  >
                </div>
                <div class="line">
                  <b>{{ money(o.amount) }}</b
                  ><span>{{ statusText[o.status] }}</span>
                </div>
              </div>
            </div>
            <p v-else class="muted">当日还没有订单，用户锁场后会自动显示。</p>
          </section>
          <section class="panel stack court">
            <div class="between">
              <h2><CalendarDays :size="20" /> 场地排期</h2>
              <small>点击未占用的场次编辑 · 已订后方数字为排队人数</small>
            </div>
            <SlotGrid :slots="report.slots" :selected="slot?.id" desk @pick="pick" />
          </section>
        </div>
        <aside class="stack">
          <form class="panel stack" @submit.prevent="verify">
            <h2><ScanLine :size="21" /> 到店核销</h2>
            <label class="field"
              >入场凭证<input
                aria-label="入场凭证"
                class="input"
                autocomplete="off"
                placeholder="输入 12 位核销码"
                required
                maxlength="12"
                pattern="[0-9A-Fa-f]{12}"
                v-model.trim="code"
            /></label>
            <small>仅可核销当前场馆的订单，时间为开场前 30 分钟至本场结束。</small>
            <button class="primary" :disabled="busy || code.length !== 12">确认核销</button>
            <b
              v-if="feedback"
              role="status"
              :class="feedback.startsWith('核销成功') ? 'accent' : 'err'"
              >{{ feedback }}</b
            >
          </form>
          <div id="edit-slot" style="scroll-margin-top: 90px">
            <form v-if="slot" class="panel stack" @submit.prevent="save">
              <h3>{{ slot.court }} · {{ clock(slot.start) }} – {{ clock(slot.end) }}</h3>
              <label class="field"
                >场地价格（元）<input
                  class="input"
                  type="number"
                  required
                  min="0.01"
                  max="10000"
                  step="0.01"
                  v-model.number="price"
              /></label>
              <label class="field"
                >放号时间<input class="input" type="datetime-local" step="1" required v-model="opens"
              /></label>
              <label><input type="checkbox" v-model="open" /> 开放该场次</label>
              <p class="err" v-if="stale">场次状态已变化，请重新选场。</p>
              <p class="err" v-else-if="editError">{{ editError }}</p>
              <button class="primary" :disabled="busy || stale">保存排期</button>
            </form>
            <div class="panel list" v-else>
              <h3>排期管理</h3>
              <p class="muted">选择场次可调整价格、放号时间或安排休场。已被占用的场次受保护。</p>
            </div>
          </div>
          <RouterLink class="light" to="/relay">查看三人抢场演示 →</RouterLink>
        </aside>
      </div>
    </template>
  </div>
</template>
<style scoped>
.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.stats strong {
  display: block;
  font: 700 clamp(23px, 2.3vw, 34px)/1.6 system-ui;
}
.stats .panel:first-child {
  color: white;
  background: linear-gradient(120deg, #103831, #266d61);
}
.stats .panel:first-child small {
  color: #cff8ed;
}
.stats .panel:nth-child(2) strong {
  color: var(--ok);
}
.orders {
  overflow-y: auto;
  max-height: 285px;
}
.orders > div {
  margin-bottom: 12px;
}
aside {
  position: sticky;
  top: 86px;
}
@media (max-width: 760px) {
  .stats {
    grid-template-columns: 1fr 1fr;
    gap: 8px;
  }
  .stats .panel {
    padding: 13px;
  }
  .court {
    padding: 12px 8px;
  }
  .pill {
    min-width: 0;
    max-width: 100%;
  }
  .split {
    display: flex;
    flex-direction: column;
  }
  .split > *,
  aside {
    position: static;
    width: 100%;
  }
  aside {
    order: -1;
  }
}
</style>
