<script setup lang="ts">
import { ref, onBeforeUnmount } from 'vue'
import { ImagePlus, RefreshCw, X, UploadCloud } from '@lucide/vue'
import Photo from './Photo.vue'
import { upload } from '../api/image'

const props = defineProps<{ src?: string | null; label?: string; hint?: string; auth?: string }>()
const emit = defineEmits<{
  change: [id: number | null, preview: string]
  pending: [busy: boolean]
}>()
const input = ref<HTMLInputElement>(),
  busy = ref(false),
  dragging = ref(false),
  error = ref('')
let local = '',
  alive = true
function release() {
  if (local) URL.revokeObjectURL(local)
  local = ''
}
function clear() {
  release()
  error.value = ''
  emit('change', null, '')
}
async function choose(files: FileList | null) {
  dragging.value = false
  const file = files?.[0]
  if (!file || busy.value) return
  if (input.value) input.value.value = ''
  busy.value = true
  emit('pending', true)
  error.value = ''
  try {
    const saved = await upload(file, props.auth)
    release()
    if (!alive) return URL.revokeObjectURL(saved.preview)
    local = saved.preview
    emit('change', saved.id, local)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
    emit('pending', false)
  }
}
onBeforeUnmount(() => {
  alive = false
  release()
})
</script>
<template>
  <div
    class="picker"
    @dragover.prevent="dragging = true"
    @dragleave="dragging = false"
    @drop.prevent="choose($event.dataTransfer?.files || null)"
    :class="{ dragging }"
  >
    <input
      ref="input"
      type="file"
      hidden
      accept="image/jpeg,image/png,image/webp"
      :aria-label="label || '上传图片'"
      @change="choose(($event.target as HTMLInputElement).files)"
    />
    <Photo v-if="src" :src="src" :priority="true" alt="已选图片" />
    <UploadCloud v-else :size="32" class="accent" />
    <div class="picker-text">
      <div class="line">
        <button class="ghost" type="button" :disabled="busy" @click="input?.click()">
          <component :is="src ? RefreshCw : ImagePlus" :size="16" />{{
            busy ? '正在上传…' : src ? '更换图片' : label || '上传图片'
          }}
        </button>
        <button v-if="src" class="danger" type="button" :disabled="busy" @click="clear">
          <X :size="15" />移除
        </button>
      </div>
      <p v-if="error" role="alert" class="danger">{{ error }}</p>
      <p v-else class="muted">{{ hint || '可拖入图片，支持 JPG、PNG 和 WebP' }}</p>
    </div>
  </div>
</template>
<style scoped>
.picker {
  display: flex;
  align-items: center;
  gap: 16px;
  border: 1px dashed color-mix(in srgb, var(--accent) 40%, var(--line));
  padding: 14px;
  border-radius: 14px;
  background: var(--soft);
}
.picker.dragging {
  outline: 2px solid var(--accent);
}
.picker > img {
  width: min(30%, 122px);
  height: 84px;
  background: white;
  border-radius: 8px;
  object-fit: contain;
}
.picker-text {
  min-width: 0;
}
.picker p {
  font-size: 12px;
  margin-top: 7px;
  line-height: 1.5;
}
.picker .ghost {
  background: white;
  font-size: 14px;
  padding: 8px 13px;
}
.picker .danger {
  display: inline-flex;
  align-items: center;
}
</style>
