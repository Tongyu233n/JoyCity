<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { MapPin, Volleyball } from '@lucide/vue'
import { at, dayKey, dayLabel, weekDay, money } from '../lib/date'
import { slotLabel, hours, validSlot } from '../data/trade'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
import Missing from './Missing.vue'
const s = useCity(),
  p = useSettings(),
  r = useRoute(),
  router = useRouter()
const venue = computed(() => s.shops.find((x) => x.id === 'sport'))
const days = computed(() => Array.from({ length: 7 }, (_, i) => dayKey(p.now, i)))
const day = ref(
  days.value.find((d) => d === r.query.day) || (at(p.today, 21) > p.now ? p.today : days.value[1]),
)
const slot = ref('')
watch(day, () => (slot.value = ''))
watch(
  () => p.today,
  () => {
    if (!days.value.includes(day.value)) day.value = p.today
  },
)
function code(c: number, h: number) {
  return [day.value, c, h].join('/')
}
function choose(c: number, h: number) {
  const value = code(c, h)
  if (s.busy(value)) {
    const owned = s.orders.find((o) => o.slot === value && !['已取消', '已退款'].includes(o.status))
    if (owned) router.push('/orders/' + owned.id)
    else s.waiting(value)
  } else slot.value = slot.value === value ? '' : value
}
</script>
<template>
  <div class="stack" v-if="venue">
    <div class="between">
      <div class="list">
        <h1><Volleyball class="accent" /> {{ venue.name }}</h1>
        <p class="muted"><MapPin :size="16" /> {{ p.city }} · {{ venue.address }}　{{ venue.hours }}</p>
      </div>
      <RouterLink to="/bookings?preview=1" class="light">我的预约 →</RouterLink>
    </div>
    <div class="bar">
      <button
        v-for="(d, i) in days"
        :key="d"
        class="pill"
        :class="{ active: day === d }"
        @click="day = d"
      >
        {{ i === 0 ? '今天' : i === 1 ? '明天' : '周' + weekDay(d) }} {{ dayLabel(d) }}
      </button>
    </div>
    <div class="split">
      <section class="panel">
        <div class="between">
          <h2>选择场次</h2>
          <small>每场 60 分钟 · 点击已占用时段可候补</small>
        </div>
        <div class="timetable">
          <b>时间</b><b v-for="c in 4">{{ c }} 号场</b>
          <template v-for="h in hours" :key="h"
            ><span>{{ h }}:00</span>
            <button
              v-for="c in 4"
              :aria-label="h + '点' + c + '号场'"
              :disabled="at(day, h) <= p.now"
              :class="{ busy: s.busy(code(c, h)), picked: slot === code(c, h) }"
              @click="choose(c, h)"
            >
              {{
                at(day, h) <= p.now
                  ? '已过'
                  : s.busy(code(c, h))
                    ? s.wait.includes(code(c, h))
                      ? '候补中'
                      : '已占用'
                    : slot === code(c, h)
                      ? '已选'
                      : money(venue.price)
              }}
            </button>
          </template>
        </div>
      </section>
      <aside class="panel stack">
        <h2>预约确认</h2>
        <p>{{ day }}　周{{ weekDay(day) }}</p>
        <p class="muted">{{ slot ? slotLabel(slot) : '请选择空闲场地和开始时间' }}</p>
        <div class="between divider">
          场地费用 <b class="price">{{ money(slot ? venue.price : 0) }}</b>
        </div>
        <button
          class="primary"
          :disabled="!validSlot(slot, p.now) || s.busy(slot)"
          @click="router.push({ path: '/checkout/sport', query: { day, slot } })"
        >
          确认场次
        </button>
        <small
          >提交订单后为你保留 5
          分钟。演示支付后可查看核销码，取消或超时会释放时段。按加入顺序递补，递补后会生成待支付订单，请在
          5 分钟内支付。</small
        >
      </aside>
    </div>
  </div>
  <Missing v-else />
</template>
<style scoped>
.timetable {
  display: grid;
  grid-template-columns: 54px repeat(4, 1fr);
  align-items: center;
  gap: 8px;
  text-align: center;
  margin-top: 22px;
}
.timetable button {
  background: #e3f5ef;
  color: #147459;
  padding: 11px 3px;
  border-radius: 9px;
  font-size: 14px;
}
.timetable .busy,
.timetable button:disabled {
  background: var(--base);
  color: var(--muted);
}
.timetable .picked {
  background: var(--accent);
  color: white;
}
.timetable span {
  color: var(--muted);
  font-size: 13px;
}
.timetable b {
  font-size: 14px;
}
aside {
  position: sticky;
  top: 95px;
}
@media (max-width: 760px) {
  .timetable {
    gap: 5px;
    grid-template-columns: 40px repeat(4, 1fr);
  }
  .timetable b,
  .timetable button {
    font-size: 12px;
  }
  aside {
    position: static;
  }
  .panel {
    padding: 12px;
  }
}
</style>
