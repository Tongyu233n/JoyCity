<script setup lang="ts">
import { dayKey, weekDay } from '../lib/date'
defineProps<{ now: number }>()
const day = defineModel<string>({ required: true })
</script>
<template>
  <div class="dates">
    <button
      v-for="(date, i) of Array.from({ length: 7 }, (_, i) => dayKey(now, i))"
      :key="date"
      :aria-pressed="day === date"
      @click="day = date"
    >
      {{ i === 0 ? '今天' : i === 1 ? '明天' : '周' + weekDay(date)
      }}<b>{{ date.slice(5).replace('-', '/') }}</b>
    </button>
  </div>
</template>
<style scoped>
.dates {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 7px;
}
button {
  border-radius: 12px;
  background: var(--base);
  color: var(--muted);
  font-size: 13px;
  padding: 9px 0;
}
b {
  display: block;
  color: var(--ink);
  font-size: 16px;
}
button[aria-pressed='true'] {
  background: var(--accent);
  color: white;
}
button[aria-pressed='true'] b {
  color: white;
}
@media (max-width: 600px) {
  .dates {
    gap: 3px;
  }
  button {
    font-size: 11px;
    border-radius: 7px;
  }
  b {
    font-size: 11px;
  }
}
</style>
