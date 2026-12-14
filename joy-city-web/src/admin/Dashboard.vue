<script setup lang="ts">
import { computed, defineAsyncComponent } from 'vue'
import {
  ReceiptText,
  Store,
  BookOpen,
  Wallet,
  TicketCheck,
  ArrowUpRight,
  ArrowRight,
  Star,
} from '@lucide/vue'
import { useDesk } from './desk'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { totals } from '../data/trade'
import { money, timeLabel, dayKey } from '../lib/date'
const Graph = defineAsyncComponent(() => import('./Graph.vue'))
const d = useDesk(),
  s = useCity(),
  p = useSettings()
const sums = computed(() => totals(d.orders, p.today))
const metrics = computed(() => [
  {
    label: '今日实收',
    value: money(sums.value.paid - sums.value.refunded),
    icon: Wallet,
    tone: 'var(--accent)',
  },
  {
    label: '今日下单',
    value: d.orders.filter((o) => dayKey(o.created) === p.today).length,
    icon: ReceiptText,
    tone: '#3264cb',
  },
  {
    label: d.merchant ? '待核销' : '营业门店',
    value: d.merchant ? d.orders.filter((x) => x.status === '待核销').length : s.shops.length,
    icon: d.merchant ? TicketCheck : Store,
    tone: '#149773',
  },
  {
    label: d.merchant ? '消费评价' : '公开笔记',
    value: d.merchant ? d.reviews.length : s.notes.length,
    icon: d.merchant ? Star : BookOpen,
    tone: '#9361c2',
  },
])
const tasks = computed(() =>
  d.merchant
    ? [
        ['待核销订单', d.orders.filter((x) => x.status === '待核销').length, '/merchant/orders'],
        ['待回复评价', d.reviews.filter((x) => !x.reply).length, '/merchant/reviews'],
        ['门店与套餐', d.shop.open ? '营业中' : '休息中', '/merchant/shop'],
        ['门店优惠券', s.db.coupons.filter((x) => x.shop === d.shop.id).length, '/merchant/offers'],
      ]
    : [
        ['待审入驻申请', s.db.merchants.filter((x) => x.status === '待审核').length, '/applications'],
        ['待处理举报', s.db.reports.filter((x) => !x.closed).length, '/content'],
        ['首页轮播', s.news.filter((x) => x.featured).length, '/articles'],
        [
          '已发优惠券',
          Object.values(s.db.customers).reduce((n, c) => n + c.wallet.length, 0),
          '/offers',
        ],
      ],
)
const data = computed(() => {
  if (d.merchant)
    return Array.from({ length: 7 }, (_, i) => {
      const day = dayKey(p.now, i - 6),
        t = totals(d.orders, day)
      return { name: day.slice(5), value: (t.paid - t.refunded) / 100 }
    })
  return [...new Set(s.db.shops.map((x) => x.category))].map((name) => ({
    name,
    value: s.shops.filter((x) => x.category === name).length,
  }))
})
const orderPath = computed(() => (d.merchant ? '/merchant/orders' : '/orders'))
</script>
<template>
  <div class="stack">
    <div class="stats">
      <section v-for="m of metrics" :key="m.label" class="panel between">
        <div class="list">
          <p class="muted">{{ m.label }}</p>
          <b>{{ m.value }}</b>
        </div>
        <span :style="{ '--tone': m.tone }"><component :is="m.icon" :size="22" /></span>
      </section>
    </div>
    <div class="overview">
      <section class="panel stack chart">
        <div class="between">
          <h2>{{ d.merchant ? '近七天实收' : '营业门店分布' }}</h2>
          <small>{{ d.merchant ? '按支付及退款日 · 元' : '按行业统计 · 家' }}</small>
        </div>
        <Graph :data="data" :ice="p.ice" :merchant="d.merchant" />
      </section>
      <section class="panel stack">
        <div class="between">
          <h2>工作清单</h2>
          <span class="status">{{ d.merchant ? '门店' : '全城' }}</span>
        </div>
        <div>
          <RouterLink
            v-for="[label, count, path] of tasks"
            :key="label"
            class="between row"
            :to="String(path)"
            >{{ label
            }}<span class="line"
              ><b>{{ count }}</b
              ><ArrowUpRight :size="16" color="var(--muted)" /></span
          ></RouterLink>
        </div>
      </section>
    </div>
    <section class="panel stack">
      <div class="between">
        <h2>最近订单</h2>
        <RouterLink :to="orderPath" class="accent line">查看全部 <ArrowRight :size="15" /></RouterLink>
      </div>
      <div v-if="d.orders.length">
        <RouterLink
          v-for="o of d.orders.slice(0, 5)"
          :key="o.id"
          :to="orderPath + '?q=' + o.id"
          class="between row"
        >
          <div>
            <b>{{ o.title }}</b
            ><small>{{ o.shopName }} · {{ timeLabel(o.created) }}</small>
          </div>
          <div class="line">
            <span>{{ money(o.amount) }}</span
            ><span class="badge">{{ o.status }}</span>
          </div>
        </RouterLink>
      </div>
      <div class="empty" v-else>
        <ReceiptText :size="28" />尚无订单，在用户端提交订单后会显示在这里。<a
          class="light"
          target="_blank"
          rel="noopener"
          :href="d.merchant ? './#/shop/' + d.shop.id : './#/shops'"
          >前往用户端</a
        >
      </div>
    </section>
  </div>
</template>
<style scoped>
.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}
.stats b {
  font-size: clamp(22px, 2vw, 30px);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
  line-height: 1.28;
}
.stats span {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  color: var(--tone);
  background: color-mix(in srgb, var(--tone) 10%, white);
  border-radius: 15px;
}
.overview {
  display: grid;
  grid-template-columns: minmax(0, 1.85fr) minmax(270px, 1fr);
  gap: 18px;
}
.chart {
  min-height: 306px;
}
@media (max-width: 1100px) {
  .stats span {
    width: 33px;
    height: 33px;
    border-radius: 10px;
  }
  .stats svg {
    width: 18px;
  }
  .stats {
    gap: 10px;
  }
  .stats .panel {
    padding: 15px;
  }
}
@media (max-width: 970px) {
  .overview {
    grid-template-columns: minmax(0, 1fr);
  }
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 410px) {
  .stats .panel {
    padding: 13px;
  }
  .stats span {
    width: 28px;
    height: 28px;
  }
}
</style>
