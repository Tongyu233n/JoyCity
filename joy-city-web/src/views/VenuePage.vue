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
  <component :is="view" />
</template>
