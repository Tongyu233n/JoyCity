<script setup lang="ts">
import { computed, ref } from 'vue'
import { useCity } from '../stores/city'
import { useDesk } from './desk'
import { notify } from '../lib/local'
const s = useCity(),
  d = useDesk()
const pending = ref(false),
  edit = ref(''),
  text = ref('')
const rows = computed(() => d.reviews.filter((x) => !pending.value || !x.reply))
function reply() {
  const review = d.reviews.find((r) => r.id === edit.value)
  if (!review || !text.value) return
  review.reply = text.value
  const order = d.orders.find((o) => o.id === review.order)
  if (order)
    s.send('商家回复了你的评价', d.shop.name + ' · ' + text.value, '/orders/' + order.id, order.owner)
  d.log('回复评价 · ' + review.order)
  notify('已回复')
  edit.value = ''
  text.value = ''
}
</script>
<template>
  <section class="panel stack">
    <div class="bar">
      <button class="pill" @click="pending = false" :class="{ active: !pending }">全部评价</button
      ><button class="pill" @click="pending = true" :class="{ active: pending }">待回复</button>
    </div>
    <div>
      <div class="row list" v-for="review of rows" :key="review.id">
        <div class="between">
          <b class="accent">{{ '★'.repeat(review.rating) }} {{ review.rating }} 分</b
          ><button
            class="light"
            @click="
              edit = review.id
              text = review.reply
            "
          >
            {{ review.reply ? '编辑回复' : '回复评价' }}
          </button>
        </div>
        <p>{{ review.content }}</p>
        <p class="muted" v-if="review.reply">商家回复 · {{ review.reply }}</p>
        <form class="list" v-if="edit === review.id" @submit.prevent="reply">
          <textarea
            v-model.trim="text"
            class="input"
            required
            placeholder="回复这条评价"
            maxlength="300"
          ></textarea>
          <div class="line">
            <button class="primary" :disabled="!text">发布回复</button
            ><button type="button" class="ghost" @click="edit = ''">取消</button>
          </div>
        </form>
      </div>
      <p class="empty" v-if="!rows.length">当前门店暂无{{ pending ? '待回复的' : '' }}评价</p>
    </div>
  </section>
</template>
