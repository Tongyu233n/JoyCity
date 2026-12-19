<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
import { dayKey, dayLabel, at, weekDay } from '../lib/date'
import { hours, slotLabel, validSlot } from '../data/trade'
const p = useSettings(),
  s = useCity()
const days = computed(() => Array.from({ length: 7 }, (_, i) => dayKey(p.now, i)))
const day = ref(at(p.today, 21) > p.now ? p.today : days.value[1])
watch(
  () => p.today,
  () => {
    if (!days.value.includes(day.value)) day.value = p.today
  },
)
const venue = computed(() => s.db.shops.find((x) => x.id === 'sport')!)
function code(c: number, h: number) {
  return [day.value, c, h].join('/')
}
const occupied = computed(
  () =>
    new Set(
      s.db.orders
        .filter((o) => o.slot && o.status !== '已取消' && o.status !== '已退款')
        .map((x) => x.slot),
    ),
)
const cells = computed(() =>
  hours.map((h) => ({
    hour: h,
    slots: Array.from({ length: 4 }, (_, i) => {
      const id = code(i + 1, h)
      const waiting = s.db.queue.filter((x) => x.slot === id).length
      const label =
        at(day.value, h) <= p.now
          ? '已过'
          : occupied.value.has(id)
            ? '已预约'
            : s.db.closedSlots.includes(id)
              ? '已关闭'
              : '开放'
      return { id, label, waiting, disabled: label === '已预约' || label === '已过' }
    }),
  })),
)
function flip(slot: string) {
  if (!validSlot(slot, p.now) || occupied.value.has(slot)) return
  const close = !s.db.closedSlots.includes(slot)
  s.setSlot(slot, close)
  s.log(
    '商家 · ' +
      venue.value.name +
      ' ｜ ' +
      (close ? '关闭' : '开放') +
      ' ' +
      day.value +
      ' ' +
      slotLabel(slot),
  )
}
</script>
<template>
  <section class="stack panel">
    <div class="between">
      <h2>{{ venue.name }} · 羽毛球</h2>
      <a class="accent" href="./#/venues?preview=1" target="_blank" rel="noopener">查看离线预约页 →</a>
    </div>
    <p class="muted">
      本城市仅有这一家示例场馆。点击时段开放或关闭该场次，已预约时段受保护。重新开放后，系统会按顺序替首位候补用户锁场
      5 分钟。
    </p>
    <div class="bar">
      <button
        v-for="(date, i) of days"
        :key="date"
        :class="['pill', { active: day === date }]"
        @click="day = date"
      >
        {{ i === 0 ? '今天' : i === 1 ? '明天' : '周' + weekDay(date) }} {{ dayLabel(date) }}
      </button>
    </div>
    <div class="grid">
      <b>时间</b><b v-for="c of 4" :key="c">{{ c }} 号场</b>
      <template v-for="row of cells" :key="row.hour"
        ><span>{{ row.hour }}:00</span>
        <button
          v-for="(x, i) of row.slots"
          :key="x.id"
          :disabled="x.disabled"
          :class="{ closed: x.label === '已关闭' }"
          @click="flip(x.id)"
          :aria-label="row.hour + '点' + (i + 1) + '号场'"
        >
          {{ x.label }}<small v-if="x.waiting">{{ x.waiting }} 人候补</small>
        </button>
      </template>
    </div>
  </section>
</template>
<style scoped>
.grid {
  display: grid;
  grid-template-columns: 55px repeat(4, 1fr);
  gap: 8px;
  align-items: center;
  text-align: center;
}
.grid button {
  background: #e1f4ea;
  color: #137354;
  border-radius: 8px;
  padding: 10px 0;
}
.grid button.closed {
  color: var(--deep);
  background: var(--soft);
}
.grid button:disabled {
  background: #eceff1;
  color: #59616c;
}
.grid small {
  display: block;
}
@media (max-width: 600px) {
  .grid {
    font-size: 12px;
    gap: 5px;
    grid-template-columns: 38px repeat(4, 1fr);
  }
}
</style>
