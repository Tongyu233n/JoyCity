<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { previewArt } from './previewArt'

const props = defineProps<{ src: string; alt: string; priority?: boolean }>()
const broken = ref(false),
  ready = ref(false)
const local = computed(() => previewArt(props.src))
watch(
  () => props.src,
  () => {
    broken.value = false
    ready.value = false
  },
)
</script>
<template>
  <img
    :src="broken ? local : src"
    :alt="alt"
    :loading="priority ? 'eager' : 'lazy'"
    referrerpolicy="no-referrer"
    @load="ready = true"
    @error="broken = true"
    :style="{ backgroundImage: !ready ? 'url(' + local + ')' : undefined }"
  />
</template>
<style scoped>
img {
  display: block;
  object-fit: cover;
  background-size: cover;
  background-position: center;
}
</style>
