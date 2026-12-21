<script setup lang="ts">
import { computed, ref } from 'vue'
import { RefreshCw, ScanLine } from '@lucide/vue'
import { useResource, useDesk } from './desk'
import { request } from '../api/account'
import type { Order } from '../data/trade'
import { timeLabel, money, dayKey } from '../lib/date'
import { notify } from '../lib/local'
const d = useDesk()
const { data, refresh, error } = useResource<(Order & { venueSlot?: number })[]>(
  '/staff/orders' + d.query,
  [],
)
const search = ref(''),
  filter = ref('全部'),
  day = ref(''),
  entry = ref(''),
  pending = ref(false),
  feedback = ref('')
const rows = computed(() =>
  data.value.filter(
    (o) =>
      (!day.value || day.value === dayKey(o.created)) &&
      (filter.value === '全部' || filter.value === o.status) &&
      (o.id + ' ' + o.shopName + ' ' + o.title).includes(search.value),
  ),
)
async function verify() {
  if (pending.value) return
  const code = entry.value.trim().toUpperCase()
  if (!/^[A-F0-9]{12}$/.test(code)) return notify('请输入完整的 12 位核销码')
  if (!confirm('确认顾客已到店，本次消费可以核销？')) return
  pending.value = true
  feedback.value = ''
  try {
    const result = await request<{ id: number }>('POST', '/merchant/shop-orders/verify', {
      shopId: Number(d.shopId),
      code,
    })
    feedback.value = '核销成功 · 订单 #' + result.id
    entry.value = ''
    await refresh()
  } catch (e) {
    feedback.value = (e as Error).message
  } finally {
    pending.value = false
  }
}
</script>
<template>
  <div class="stack">
    <form v-if="d.merchant" class="panel stack" @submit.prevent="verify">
      <h2 class="line"><ScanLine :size="19" /> 到店核销</h2>
      <div class="line">
        <input
          class="input"
          v-model.trim="entry"
          maxlength="12"
          placeholder="输入顾客出示的 12 位核销码"
          aria-label="核销码"
          required
          autocomplete="off"
        /><button class="primary" :disabled="pending || !entry">确认核销</button>
      </div>
      <b role="status" v-if="feedback">{{ feedback }}</b>
    </form>
    <section class="panel stack">
      <div class="between">
        <h2>订单记录 · {{ rows.length }}</h2>
        <button class="ghost" @click="refresh"><RefreshCw :size="16" /> 刷新</button>
      </div>
      <div class="actions">
        <input
          class="input"
          v-model.trim="search"
          placeholder="搜索订单号、商品或门店"
          aria-label="查找订单"
        /><input class="input" type="date" v-model="day" aria-label="下单日期" /><button
          class="ghost"
          type="button"
          @click="
            () => {
              day = ''
              search = ''
              filter = '全部'
            }
          "
        >
          重置
        </button>
      </div>
      <div class="bar">
        <button
          class="pill"
          v-for="t of ['全部', '待支付', '拼团中', '待核销', '已完成', '已退款', '已取消']"
          :class="{ active: filter === t }"
          @click="filter = t"
        >
          {{ t }}
        </button>
      </div>
      <div class="between row" v-for="x in rows" :key="x.id">
        <div class="list">
          <h3>
            {{ x.title }} <span class="badge" v-if="x.group">{{ x.group }}</span>
          </h3>
          <p>{{ x.shopName }} · #{{ x.id }}</p>
          <small
            >下单 {{ timeLabel(x.created) }} <span v-if="x.day">· 游玩日 {{ x.day }}</span
            ><span v-if="x.paid"> · 支付 {{ timeLabel(x.paid) }}</span
            ><span v-if="x.used"> · 核销 {{ timeLabel(x.used) }}</span
            ><span v-if="x.refund"> · 退款 {{ timeLabel(x.refund) }}</span></small
          >
        </div>
        <div class="line">
          <b>{{ money(x.amount) }}</b><span class="badge">{{ x.status }}</span>
        </div>
      </div>
      <p v-if="!rows.length" class="empty">{{ error || '没有匹配的订单' }}</p>
    </section>
  </div>
</template>
<style scoped>
.input {
  max-width: 300px;
}
.line .input {
  flex: 1;
  min-width: 135px;
}
</style>
