<script setup lang="ts">
import { computed } from 'vue'
import { clock, when, type Slot } from '../api/venue'
import { money } from '../lib/date'
const props = defineProps<{
  slots: Slot[]
  selected?: number
  desk?: boolean
  own?: number[]
  queued?: number[]
}>()
defineEmits<{ pick: [slot: Slot] }>()
const courts = computed(() => new Map(props.slots.map((s) => [s.courtId, s.court])))
const rows = computed(() => {
  const table = new Map<string, Map<number, Slot>>()
  for (const s of props.slots) {
    if (!table.has(s.start)) table.set(s.start, new Map())
    table.get(s.start)!.set(s.courtId, s)
  }
  return Array.from(table, ([time, row]) => ({
    time,
    cells: Array.from(courts.value.keys(), (id) => row.get(id)),
  }))
})
function label(s: Slot) {
  if (props.own?.includes(s.id)) return '我的场次'
  if (props.queued?.includes(s.id)) return '候补中'
  if (s.state === 'FREE') return money(s.price)
  if (['HELD', 'CONFIRMED'].includes(s.state))
    return (props.desk ? '已订' : '候补') + (s.waiting ? ' · ' + s.waiting : '')
  if (s.state === 'UPCOMING') return '待放号'
  if (s.state === 'BLOCKED') return '休场'
  if (s.state === 'USED') return '已核销'
  return '已过'
}
</script>
<template>
  <div class="grid-scroll">
    <div
      class="slot-grid"
      :style="{ gridTemplateColumns: '52px repeat(' + courts.size + ',minmax(52px,1fr))' }"
      v-if="rows.length"
    >
      <small>时间</small><b v-for="[id, name] of courts" :key="id">{{ name }}</b>
      <template v-for="row of rows" :key="row.time">
        <time>{{ clock(row.time) }}</time>
        <template v-for="(slot, i) of row.cells" :key="i">
          <button
            v-if="slot"
            :data-state="slot.state"
            :aria-pressed="selected === slot.id"
            :title="
              slot.state === 'UPCOMING'
                ? when(slot.opens) + ' 放号'
                : clock(slot.start) + ' – ' + clock(slot.end)
            "
            :aria-label="clock(slot.start) + ' ' + slot.court + ' ' + label(slot)"
            :disabled="
              desk
                ? !['FREE', 'UPCOMING', 'BLOCKED'].includes(slot.state)
                : ['PAST', 'BLOCKED', 'USED'].includes(slot.state)
            "
            @click="$emit('pick', slot)"
          >
            {{ label(slot) }}
          </button>
          <span v-else>—</span>
        </template>
      </template>
    </div>
    <p v-else class="empty">这个时间段暂无排期</p>
  </div>
</template>
<style scoped>
.grid-scroll {
  overflow-x: auto;
}
.slot-grid {
  display: grid;
  gap: 7px;
  text-align: center;
  font-size: 14px;
  align-items: center;
}
time {
  font-size: 13px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}
b {
  padding-bottom: 5px;
}
button {
  border-radius: 9px;
  min-height: 39px;
  background: #f1f1f0;
  color: #74746f;
  font-weight: 600;
}
button:disabled {
  opacity: 0.76;
}
button[data-state='FREE'] {
  color: #12765e;
  background: #e3f7ee;
}
button[data-state='CONFIRMED'],
button[data-state='HELD'] {
  background: #fff1d4;
  color: #995e17;
}
button[data-state='UPCOMING'] {
  background: #edf2fc;
  color: #546e9e;
}
button:not(:disabled):hover {
  box-shadow: inset 0 0 0 2px var(--accent);
}
button[data-state][aria-pressed='true'] {
  color: white;
  background: var(--accent);
}
@media (max-width: 640px) {
  .slot-grid {
    gap: 4px;
    font-size: 12px;
  }
  time {
    font-size: 12px;
  }
  button {
    border-radius: 6px;
    min-height: 36px;
  }
}
</style>
