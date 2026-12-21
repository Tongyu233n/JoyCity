<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { CalendarPlus, Footprints, ArrowUpRight, MapPin, Trash2 } from '@lucide/vue'
import { dayKey, dayLabel, weekDay } from '../lib/date'
import { amap, clockMinutes } from '../lib/places'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import { useVenue } from '../stores/venue'
import { clock, orderLink } from '../api/venue'
import { shopImage } from '../data/city'
import { notify } from '../lib/local'
import Photo from '../components/Photo.vue'
const s = useCity(),
  p = useSettings(),
  a = useAuth(),
  v = useVenue(),
  r = useRoute()
const day = ref(String(r.query.day || p.today)),
  time = ref('14:00')
const chosen = ref(String(r.query.shop || ''))
const ready = ref(false)
const days = computed(() => Array.from({ length: 7 }, (_, i) => dayKey(p.now, i)))
const stops = computed(() => s.itinerary.filter((item) => item.day === day.value))
const current = computed(() => stops.value.find((st) => st.shop === chosen.value))
const place = computed(() => s.shops.find((x) => x.id === chosen.value))
const picks = computed(() =>
  s.shops
    .filter((x) => !stops.value.some((st) => st.shop === x.id))
    .sort((x, y) => Number(s.me.favorites.includes(y.id)) - Number(s.me.favorites.includes(x.id))),
)
const appointments = computed(
  () =>
    v.data?.orders.filter(
      (x) =>
        x.city === p.city &&
        dayKey(Date.parse(x.start)) === day.value &&
        ['READY', 'UNPAID'].includes(x.status),
    ) || [],
)
const tickets = computed(() =>
  s.orders.filter(
    (x) => x.city === p.city && x.day === day.value && ['待支付', '待核销'].includes(x.status),
  ),
)
watch(chosen, () => {
  if (current.value) time.value = clockMinutes(current.value.minutes)
})
const outside = computed(() => {
  if (!place.value) return false
  const [open, close] = place.value.hours.split(/\s*[–-]\s*/)
  return open < close
    ? time.value < open || time.value >= close
    : time.value < open && time.value >= close
})
function select(id: string) {
  chosen.value = id
  time.value = current.value
    ? clockMinutes(current.value.minutes)
    : place.value?.hours.slice(0, 5) || '14:00'
  document.querySelector('#plan-editor')?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}
async function add() {
  if (!chosen.value || !time.value || ready.value) return
  const [hour, min] = time.value.split(':').map(Number)
  if (outside.value && !confirm('所选时间在门店营业时段之外，还要加入行程吗？')) return
  ready.value = true
  try {
    if (
      await s.act(
        '/me/itinerary',
        { shop: Number(chosen.value), day: day.value, minutes: hour * 60 + min },
        'PUT',
        current.value ? '时间已调整' : '已加入行程',
      )
    )
      chosen.value = ''
  } finally {
    ready.value = false
  }
}
async function remove(id: string) {
  if (await s.act('/me/itinerary/' + id + '?day=' + day.value, undefined, 'DELETE', '已移出行程'))
    chosen.value = ''
}
async function share() {
  const lines = [
    p.city + ' · ' + day.value,
    ...stops.value.map((i) => clockMinutes(i.minutes) + ' ' + i.name + ' ' + i.address),
  ]
  try {
    await navigator.clipboard.writeText(lines.join('\n'))
    notify('行程已复制，可以发给朋友了')
  } catch {
    notify('请在浏览器中允许复制')
  }
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1 class="line"><Footprints class="accent" /> {{ p.city }} · 我的行程</h1>
      <div class="actions">
        <button class="ghost" v-if="stops.length" @click="share">复制行程</button
        ><RouterLink class="light" to="/map">生活地图 →</RouterLink>
      </div>
    </div>
    <div class="between">
      <div class="bar">
        <button class="pill" v-for="dt in days" :class="{ active: dt === day }" @click="day = dt">
          {{ dt === p.today ? '今天' : dt === days[1] ? '明天' : '周' + weekDay(dt) }} ·
          {{ dt.slice(-2) }}日
        </button>
      </div>
      <input
        aria-label="行程日期"
        class="pill"
        type="date"
        :min="p.today"
        :max="dayKey(p.now, 90)"
        v-model="day"
      />
    </div>
    <div class="split">
      <section class="panel stack">
        <h2>{{ dayLabel(day) }}的安排</h2>
        <RouterLink v-for="o in appointments" class="between reserved" :to="orderLink(o.id)"
          ><span>{{ clock(o.start) }}　{{ o.venue }} · {{ o.court }}</span
          ><small>查看预约 ›</small></RouterLink
        >
        <RouterLink v-for="o in tickets" class="between reserved" :to="'/orders/' + o.id"
          ><span>门票　{{ o.title }}</span
          ><small>查看凭证 ›</small></RouterLink
        >
        <div v-if="!stops.length && !tickets.length && !appointments.length" class="empty">
          <MapPin :size="29" />{{
            a.profile
              ? '当天还没有安排，选一家店加入行程。'
              : '登录后保存行程，预约和门票也会排在这里。'
          }}<RouterLink
            v-if="!a.profile"
            class="primary"
            :to="{ path: '/login', query: { next: r.fullPath } }"
            >登录</RouterLink
          >
        </div>
        <article v-for="i of stops" class="stop" :key="i.shop">
          <button class="when" @click="select(i.shop)">{{ clockMinutes(i.minutes) }}</button>
          <div class="list">
            <h3>{{ i.name }}</h3>
            <small>{{ i.address }} · {{ i.open ? i.hours : '门店暂停营业' }}</small>
            <div class="line">
              <button class="accent" @click="select(i.shop)">改时间</button>
              <a
                :href="amap(p.city, i.address + ' ' + i.name)"
                target="_blank"
                rel="noopener noreferrer"
                >查看路线 <ArrowUpRight :size="13"
              /></a>
              <RouterLink v-if="i.open" :to="'/shop/' + i.shop">门店详情</RouterLink>
            </div>
          </div>
          <button :aria-label="'移除' + i.name" @click="remove(i.shop)">
            <Trash2 :size="17" />
          </button>
        </article>
      </section>
      <form id="plan-editor" class="panel stack" @submit.prevent="add">
        <h2 class="line">
          <CalendarPlus class="accent" :size="20" />{{ current ? '调整时间' : '安排一站' }}
        </h2>
        <label class="field"
          >地点<select v-model="chosen" class="input" required>
            <option value="" disabled>选择门店、场馆或景点</option>
            <option v-for="x of s.shops" :value="x.id">{{ x.name }}</option>
          </select></label
        >
        <small v-if="place">{{ place.address }} · {{ place.hours }}</small>
        <label class="field"
          >到达时间<input type="time" v-model="time" class="input" required
        /></label>
        <p class="err" v-if="outside">这个时间不在营业时段内。</p>
        <button :disabled="!day || !chosen || !time || ready" class="primary">
          {{ current ? '保存时间' : '加入行程' }}
        </button>
      </form>
    </div>
    <h2 v-if="picks.length">下一站去哪儿</h2>
    <div class="tiles">
      <article v-for="x of picks" :key="x.id" class="panel list">
        <RouterLink :to="'/shop/' + x.id"
          ><Photo :src="shopImage(x)" :alt="x.name" class="scene"
        /></RouterLink>
        <div class="between">
          <h3>{{ x.name }}</h3>
          <small class="accent" v-if="s.me.favorites.includes(x.id)">已收藏</small>
        </div>
        <p class="muted">{{ x.address }} · {{ x.hours }}</p>
        <button class="light" @click="select(x.id)">选择到达时间</button>
      </article>
    </div>
  </div>
</template>
<style scoped>
.scene {
  width: 100%;
  border-radius: 12px;
  aspect-ratio: 2;
}
.stop {
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: start;
  gap: 14px;
  padding: 12px 0;
}
.when,
.reserved {
  padding: 9px 13px;
  border-radius: 12px;
  background: var(--soft);
  color: var(--deep);
  font-weight: 600;
}
.stop .line {
  font-size: 13px;
  gap: 14px;
}
.reserved {
  padding: 14px;
}
</style>
