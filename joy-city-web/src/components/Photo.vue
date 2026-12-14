<script setup lang="ts">
import {ref,watch} from 'vue'
import {Image as Picture} from '@lucide/vue'
const props=defineProps<{src:string;alt:string;priority?:boolean}>()
const broken=ref(false)
watch(()=>props.src,()=>broken.value=false)
</script>
<template>
 <img v-if="!broken" :src="src" :alt="alt" :loading="priority?'eager':'lazy'" referrerpolicy="no-referrer" @error="broken=true"/>
 <span v-else class="missing" role="img" :aria-label="alt"><Picture :size="26" />{{alt}}</span>
</template>
<style scoped>
img{display:block;object-fit:cover}.missing{display:flex;flex-direction:column;gap:8px;align-items:center;justify-content:center;text-align:center;color:var(--deep);background:linear-gradient(125deg,var(--soft),var(--sky));padding:8px;overflow:hidden;font-size:12px}
</style>
