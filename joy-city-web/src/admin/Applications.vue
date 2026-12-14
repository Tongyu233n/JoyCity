<script setup lang="ts">
import { ref, computed } from 'vue'
import { useCity } from '../stores/city'
import { useDesk } from './desk'
import { notify } from '../lib/local'
import { key } from '../lib/date'
const s = useCity(),
  d = useDesk(),
  filter = ref('待审核')
const rows = computed(() =>
  s.db.merchants.filter((x) => filter.value === '全部' || x.status === filter.value),
)
function decide(id: string, ok: boolean) {
  const entry = s.db.merchants.find((x) => x.id === id && x.status === '待审核')
  if (!entry) return
  if (ok && s.db.shops.some((x) => x.name === entry.shop)) return notify('该城市已有同名门店')
  if (!window.confirm((ok ? '通过' : '拒绝') + '「' + entry.name + '」的入驻申请？')) return
  entry.status = ok ? '已通过' : '已拒绝'
  if (ok) {
    s.db.shops.push({
      id: key(),
      name: entry.shop,
      open: false,
      category: '美食',
      picture: 'eat',
      rating: 0,
      distance: 1200,
      address: '待补充',
      hours: '09:00 – 20:00',
      product: '门店体验套餐',
      price: 5000,
      original: 5000,
      description: '请在工作台补充门店信息。',
    })
  }
  d.log('入驻' + entry.status + ' · ' + entry.shop)
  s.send(
    '入驻申请' + entry.status,
    entry.shop + (ok ? ' 已创建为休息中门店，请在商家工作台补充资料并开业。' : ' 暂未通过审核。'),
    '/apply',
    entry.owner,
  )
  notify(ok ? '审核通过，已创建待完善门店' : '已拒绝申请')
}
</script>
<template>
  <section class="panel stack">
    <div class="bar">
      <button
        v-for="x of ['待审核', '已通过', '已拒绝', '全部']"
        :key="x"
        :class="['pill', { active: x === filter }]"
        @click="filter = x"
      >
        {{ x }}
      </button>
    </div>
    <div>
      <div class="row between" v-for="item of rows" :key="item.id">
        <div>
          <h3>{{ item.name }}</h3>
          <p class="muted">首家门店 · {{ item.shop }}</p>
        </div>
        <div class="actions" v-if="item.status === '待审核'">
          <button class="accent" @click="decide(item.id, true)">审核通过</button
          ><button class="danger" @click="decide(item.id, false)">拒绝</button>
        </div>
        <span v-else class="status" :class="{ inactive: item.status === '已拒绝' }">{{
          item.status
        }}</span>
      </div>
      <p v-if="!rows.length" class="empty">
        暂无相关申请<a class="light" href="./#/apply" target="_blank" rel="noopener">体验商家入驻</a>
      </p>
    </div>
  </section>
</template>
