<script setup lang="ts">
import { computed, ref } from 'vue'
import { RefreshCw } from '@lucide/vue'
import { timeLabel } from '../lib/date'
import { useResource } from './desk'
const { data, refresh, error } = useResource<
  { id: number; time: number; operator: string; target: string; action: string; detail: string }[]
>('/admin/audit', [])
const q = ref('')
const rows = computed(() =>
  data.value.filter((x) => (x.operator + x.detail + x.target).includes(q.value)),
)
</script>
<template>
  <section class="panel stack">
    <div class="between">
      <h2>全平台操作记录</h2>
      <button class="ghost" @click="refresh"><RefreshCw :size="16" /> 刷新</button>
    </div>
    <input
      class="input"
      aria-label="筛选操作"
      placeholder="查找操作人、对象编号或内容"
      v-model.trim="q"
    />
    <div v-for="item of rows" :key="item.id" class="between row">
      <div class="list">
        <h3>{{ item.detail }}</h3>
        <small>{{ item.operator }} · {{ timeLabel(item.time) }}</small>
      </div>
      <small>#{{ item.target }}</small>
    </div>
    <p v-if="!rows.length" class="empty">{{ error || '没有符合条件的操作' }}</p>
  </section>
</template>
