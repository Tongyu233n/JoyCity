<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, MapPin, RefreshCw, Ticket, Info } from '@lucide/vue'
import {
  catalog,
  schedule,
  venueApi,
  orderLink,
  clock,
  when,
  type Slot,
  type Catalog,
  type Schedule,
} from '../api/venue'
import { useVenue } from '../stores/venue'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import { dayKey, inDateRange, money, dayLabel, weekDay } from '../lib/date'
import { alternatives } from '../lib/alternative'
import { notify } from '../lib/local'
import SlotGrid from '../components/SlotGrid.vue'
import VenueDates from '../components/VenueDates.vue'
import CourtArt from '../components/CourtArt.vue'

const p = useSettings(),
  a = useAuth(),
  mine = useVenue(),
  route = useRoute(),
  router = useRouter()
const list = ref<Catalog>(),
  shop = ref(0),
  table = ref<Schedule>(),
  selected = ref<Slot>(),
  day = ref(''),
  period = ref('全部')
const error = ref(''),
  busy = ref(false),
  syncing = ref(false),
  offset = ref(0)
const now = computed(() => p.now + offset.value)
const slots = computed(() =>
  (table.value?.slots || []).filter((s) => {
    const hour = Number(clock(s.start).slice(0, 2))
    return (
      period.value === '全部' ||
      (period.value === '上午'
        ? hour < 12
        : period.value === '下午'
          ? hour >= 12 && hour < 18
          : hour >= 18)
    )
  }),
)
const available = computed(() => slots.value.filter((s) => s.state === 'FREE'))
const owned = computed(
  () => mine.data?.orders.filter((o) => ['UNPAID', 'READY', 'USED'].includes(o.status)) || [],
)
const waiting = computed(() => mine.data?.waiting || [])
const queue = computed(() => ['HELD', 'CONFIRMED'].includes(selected.value?.state || ''))
const upcoming = computed(() => selected.value?.state === 'UPCOMING')
const choices = computed(() =>
  selected.value && queue.value ? alternatives(table.value?.slots || [], selected.value) : [],
)
function chooseAlternative(s: Slot) {
  if (!slots.value.includes(s)) period.value = '全部'
  pick(s)
}
const panel = ref<HTMLElement>()
let seq = 0
async function init() {
  error.value = ''
  try {
    const data = await catalog(p.city)
    list.value = data
    offset.value = Date.parse(data.now) - Date.now()
    const requested = String(route.query.day || '')
    day.value = inDateRange(requested, now.value, 6)
      ? requested
      : dayKey(now.value, clock(data.now) >= '21:00' ? 1 : 0)
    shop.value =
      data.venues.find((v) => v.id === Number(route.query.shop))?.id || data.venues[0]?.id || 0
    if (!shop.value) error.value = '该城市暂无开放场馆，请切换城市或启用本机示例数据。'
  } catch (e) {
    error.value = (e as Error).message
  }
}
async function load() {
  if (!shop.value) return
  const id = ++seq
  syncing.value = true
  try {
    const data = await schedule(shop.value, day.value)
    if (id !== seq) return
    table.value = data
    error.value = ''
    offset.value = Date.parse(data.now) - Date.now()
    const old = selected.value
    if (old && !busy.value) {
      const next = data.slots.find((s) => s.id === old.id)
      if (!next || next.price !== old.price || next.state !== old.state) {
        selected.value = undefined
        notify('场次有变化，请重新选场')
      } else selected.value = next
    } else if (!old && Number(route.query.slot) && !restored) {
      restored = true
      const slot = data.slots.find((s) => s.id === Number(route.query.slot))
      if (slot && !['BLOCKED', 'USED', 'PAST'].includes(slot.state)) selected.value = slot
    }
  } catch (e) {
    if (id === seq) error.value = (e as Error).message
  } finally {
    if (id === seq) syncing.value = false
  }
}
let restored = false
watch([day, shop], () => {
  selected.value = undefined
  table.value = undefined
  void load()
})
watch(period, () => {
  if (selected.value && !slots.value.some((s) => s.id === selected.value?.id)) selected.value = undefined
})
watch(
  () => dayKey(now.value),
  (d) => {
    if (day.value && day.value < d) day.value = d
  },
)
void init()
const timer = setInterval(() => {
  if (!document.hidden && !busy.value && !syncing.value) void load()
}, 5000)
onUnmounted(() => {
  seq++
  clearInterval(timer)
})
function pick(s: Slot) {
  if (busy.value) return
  const own = owned.value.find((o) => o.slotId === s.id)
  if (own || waiting.value.some((w) => w.slotId === s.id)) return router.push(orderLink(own?.id))
  selected.value = selected.value?.id === s.id ? undefined : s
  if (selected.value && window.innerWidth <= 760)
    panel.value?.scrollIntoView({ block: 'center', behavior: 'smooth' })
}
async function submit() {
  const s = selected.value
  if (!s || busy.value || upcoming.value) return
  if (!a.profile)
    return router.push({
      path: '/login',
      query: { next: '/venues', day: day.value, shop: shop.value, slot: s.id },
    })
  busy.value = true
  try {
    const wait = queue.value
    const result = await (wait ? venueApi.wait(s.id) : venueApi.book(s.id, s.price))
    await mine.refresh()
    notify(wait ? '已加入候补，递补成功后会收到通知' : '锁场成功，请及时支付')
    await router.push(orderLink(wait ? null : result.id))
  } catch (e) {
    notify((e as Error).message)
    selected.value = undefined
    await load()
    void mine.refresh()
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <div class="list">
        <h1>{{ table?.venue.name || p.city + ' · 场馆预约' }}</h1>
        <p v-if="table" class="muted">
          <MapPin :size="15" /> {{ p.city }} · {{ table.venue.address }}　{{ table.venue.hours }}
        </p>
      </div>
      <div class="actions">
        <select class="pill" v-if="list && list.venues.length > 1" v-model="shop" aria-label="切换场馆">
          <option v-for="v of list.venues" :value="v.id">{{ v.name }}</option>
        </select>
        <RouterLink class="ghost" to="/venue-desk">场馆工作台</RouterLink>
        <RouterLink class="primary" to="/bookings"><Ticket :size="16" />我的预约</RouterLink>
      </div>
    </div>
    <div v-if="error" class="panel list">
      <p role="alert">{{ error }}</p>
      <div class="actions">
        <button class="light" @click="shop ? load() : init()">重试</button
        ><RouterLink class="ghost" to="/venues?preview=1">打开离线样例</RouterLink>
      </div>
    </div>
    <div class="split" v-if="shop">
      <section class="panel list grid-panel">
        <VenueDates v-model="day" :now="now" />
        <div class="between">
          <div class="bar">
            <button
              v-for="t of ['全部', '上午', '下午', '晚上']"
              class="pill"
              :class="{ active: t === period }"
              @click="period = t"
            >
              {{ t }}
            </button>
          </div>
          <small
            ><b>{{ available.length }}</b> 场可订　<button
              aria-label="刷新场次"
              :disabled="syncing"
              @click="load"
            >
              <RefreshCw :size="14" /> 刷新
            </button></small
          >
        </div>
        <SlotGrid
          v-if="table"
          :slots="slots"
          :selected="selected?.id"
          :own="owned.map((o) => o.slotId)"
          :queued="waiting.map((w) => w.slotId)"
          @pick="pick"
        />
        <p class="empty" v-else-if="!error">正在获取最新场次…</p>
      </section>
      <div class="stack side" ref="panel">
        <section class="panel stack">
          <div class="between">
            <h2>{{ queue ? '加入候补' : '预约确认' }}</h2>
            <span class="badge">羽毛球</span>
          </div>
          <div class="line">
            <b>{{ dayLabel(day) }} · 周{{ weekDay(day) }}</b
            >{{ selected?.court }}
          </div>
          <p v-if="selected" class="time">{{ clock(selected.start) }} – {{ clock(selected.end) }}</p>
          <p v-else class="muted">选择绿色场次直接预约，已订场次可免费候补。</p>
          <div class="between divider">
            场地费用<b class="price">{{ selected ? money(selected.price) : '—' }}</b>
          </div>
          <p class="muted" v-if="upcoming && selected">{{ when(selected.opens) }} 开放预约</p>
          <p class="muted" v-else-if="queue">
            当前 {{ selected?.waiting }} 人排队。递补按加入顺序进行，获得资格后再支付。
          </p>
          <button
            class="primary"
            :disabled="!selected || busy || upcoming || !!error || a.pending"
            @click="submit"
          >
            {{
              busy
                ? '提交中…'
                : upcoming
                  ? '待放号'
                  : !selected
                    ? '请选择场次'
                    : !a.profile
                      ? '登录后继续'
                      : queue
                        ? '免费加入候补'
                        : '确认锁场'
            }}
          </button>
          <small
            ><Info :size="14" /> 锁场最多 5
            分钟，须在开场前支付。开场前未核销可退，支付和退款均为模拟。</small
          >
        </section>
        <section class="panel list" v-if="choices.length">
          <h3>不用等，附近时段还有场</h3>
          <button v-for="s of choices" :key="s.id" class="between divider" @click="chooseAlternative(s)">
            <span
              >{{ clock(s.start) }} · {{ s.court }}
              <small v-if="s.start === selected?.start">同一时间</small></span
            >
            <b class="accent">{{ money(s.price) }} →</b>
          </button>
        </section>
        <RouterLink class="trial" v-if="list?.playground" to="/relay"
          ><CourtArt />
          <h3>没抢到，怎么递补？</h3>
          <span>三人抢场演示 <ArrowRight :size="16" /></span
        ></RouterLink>
        <RouterLink to="/venues?preview=1" class="muted">查看浏览器离线样例 →</RouterLink>
      </div>
    </div>
    <p v-else-if="!error" class="empty">正在加载场馆…</p>
  </div>
</template>
<style scoped>
.side {
  position: sticky;
  top: 90px;
  scroll-margin-top: 90px;
}
.time {
  font-size: 24px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
small b {
  color: var(--ok);
  font-size: 16px;
}
.trial {
  border-radius: 18px;
  background: linear-gradient(115deg, #133f39, #1d6657);
  padding: 24px 18px;
  color: white;
  position: relative;
  overflow: hidden;
}
.trial span {
  font-size: 13px;
  color: #c7f4df;
  display: block;
  margin-top: 9px;
}
.trial > svg {
  position: absolute;
  right: -3%;
  width: 45%;
  bottom: 5%;
}
.trial:hover {
  color: #ffdb9f;
}
@media (max-width: 760px) {
  .grid-panel {
    padding: 12px 8px;
  }
  .bar {
    gap: 4px;
  }
  .pill {
    padding: 6px 9px;
    font-size: 12px;
  }
  .side {
    position: static;
  }
}
</style>
