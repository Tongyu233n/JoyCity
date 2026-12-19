<script setup lang="ts">
import { defineAsyncComponent } from 'vue'
import { useRoute } from 'vue-router'
const route = useRoute()
const preview = route.query.preview === '1'
const grid = route.path === '/venues'
const view = defineAsyncComponent(
  preview
    ? grid
      ? () => import('./Venues.vue')
      : () => import('./Orders.vue')
    : grid
      ? () => import('./Courts.vue')
      : () => import('./Bookings.vue'),
)
</script>
<template>
  <div v-if="preview" class="between light" style="margin-bottom: 16px; white-space: normal">
    离线样例 · 仅保存在当前浏览器 <RouterLink :to="route.path">返回在线预约 →</RouterLink>
  </div>
  <component :is="view" />
</template>
