<script setup lang="ts">
import { ref, computed } from 'vue'
import { useCity } from '../stores/city'
import { dayKey, timeLabel } from '../lib/date'
const s = useCity(),
  q = ref('')
const entries = computed(() => s.db.log.filter((x) => x.action.includes(q.value)))
</script>
<template>
  <section class="panel stack">
    <div class="toolbar">
      <input
        aria-label="搜索日志"
        v-model.trim="q"
        class="input"
        placeholder="按门店或操作内容搜索"
      /><small>仅保留本城市最近 100 条管理操作</small>
    </div>
    <div>
      <div v-for="(row, i) in entries" :key="i" class="row between">
        <span>{{ row.action }}</span
        ><small>{{ dayKey(row.time).slice(0, 4) }} 年 {{ timeLabel(row.time) }}</small>
      </div>
      <p v-if="!entries.length" class="empty">{{ q ? '没有匹配的操作' : '暂无操作记录' }}</p>
    </div>
  </section>
</template>
