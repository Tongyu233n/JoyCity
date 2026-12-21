<script setup lang="ts">
import { ref, computed } from 'vue'
import { request } from '../api/account'
import { timeLabel } from '../lib/date'
import { notify } from '../lib/local'
import { useDesk, useResource } from './desk'
const d = useDesk()
type Review = {
  id: number
  author: string
  reply?: string
  rating: number
  content: string
  created: number
}
const { data, refresh, error } = useResource<Review[]>(
  '/merchant/shops/' + d.shopId + '/reviews',
  [],
)
const mode = ref('全部'),
  active = ref(0),
  content = ref(''),
  pending = ref(false)
const rows = computed(() =>
  data.value.filter((x) => mode.value === '全部' || (mode.value === '已回复') === !!x.reply),
)
async function send() {
  if (!content.value || pending.value) return
  pending.value = true
  try {
    await request('PUT', '/merchant/reviews/' + active.value + '/reply', { reply: content.value })
    active.value = 0
    await refresh()
    notify('回复已发布')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    pending.value = false
  }
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <div class="bar">
        <button
          class="pill"
          v-for="n in ['全部', '待回复', '已回复']"
          :class="{ active: mode === n }"
          @click="mode = n"
        >
          {{ n }}
        </button>
      </div>
      <button @click="refresh" class="ghost">刷新</button>
    </div>
    <section class="panel stack" v-for="review of rows" :key="review.id">
      <div class="between">
        <div class="line">
          <b>{{ review.author }}</b><span class="accent">{{ '★'.repeat(review.rating) }}</span
          ><small>{{ timeLabel(review.created) }}</small>
        </div>
        <button
          class="light"
          @click="
            () => {
              active = review.id
              content = review.reply || ''
            }
          "
        >
          {{ review.reply ? '编辑回复' : '回复评价' }}
        </button>
      </div>
      <p>{{ review.content }}</p>
      <p class="muted divider" v-if="review.reply">门店回复 · {{ review.reply }}</p>
      <form class="stack" @submit.prevent="send" v-if="active === review.id">
        <textarea
          class="input"
          maxlength="1000"
          v-model.trim="content"
          rows="3"
          required
          placeholder="回复顾客的意见与建议"
        />
        <div class="actions">
          <button class="primary" :disabled="pending">发布回复</button
          ><button type="button" class="ghost" @click="active = 0">取消</button>
        </div>
      </form>
    </section>
    <p class="empty" v-if="!rows.length">{{ error || '暂无相关评价' }}</p>
  </div>
</template>
