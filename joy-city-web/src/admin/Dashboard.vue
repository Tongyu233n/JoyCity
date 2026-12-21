<script setup lang="ts">
import { computed, defineAsyncComponent } from 'vue'
import {
  Store,
  ReceiptText,
  TicketCheck,
  Wallet,
  ArrowUpRight,
  RefreshCw,
  TicketPercent,
  MessagesSquare,
} from '@lucide/vue'
import { useDesk, useResource } from './desk'
import { useSettings } from '../stores/settings'
import { money, dayKey, timeLabel } from '../lib/date'
const Graph = defineAsyncComponent(() => import('./Graph.vue'))
const d = useDesk(),
  p = useSettings()
type Summary = {
  sales: { day: string; value: number }[]
  orders: number
  ready: number
  issued: number
  shops: number
  reviews: number
  visible: number
  free: number
  slides: number
  applications: number
  reports: number
  recent: {
    id: number
    shop: string
    title: string
    amount: number
    status: string
    created: number
    slot?: number
  }[]
}
const {
  data: x,
  error,
  refresh,
  loading,
} = useResource<Summary | null>('/staff/dashboard' + d.query, null)
const venue = computed(() => d.shop?.category === '运动场馆')
const ordersPage = computed(() =>
  !d.merchant ? '/orders' : venue.value ? '/merchant/slots' : '/merchant/orders',
)
const sales = computed(() =>
  Array.from({ length: 7 }, (_, i) => {
    const day = dayKey(p.now, i - 6)
    return {
      name: day.slice(5),
      value: (x.value?.sales.find((s) => s.day === day)?.value || 0) / 100,
    }
  }),
)
const metrics = computed(() =>
  !x.value
    ? []
    : [
        {
          label: '今日实收',
          value: money(Math.round(sales.value[6].value * 100)),
          icon: Wallet,
          tone: 'var(--deep)',
        },
        { label: '今日下单', value: x.value.orders, icon: ReceiptText, tone: '#3264cb' },
        { label: '待核销', value: x.value.ready, icon: TicketCheck, tone: '#138976' },
        d.merchant
          ? { label: '待回复评价', value: x.value.reviews, icon: MessagesSquare, tone: '#8560be' }
          : { label: '营业门店', value: x.value.shops, icon: Store, tone: '#8560be' },
      ],
)
const tasks = computed(() =>
  !x.value
    ? []
    : d.merchant
      ? [
          ['待核销订单', x.value.ready, ordersPage.value],
          ['待回复评价', x.value.reviews, '/merchant/reviews'],
          ['门店资料', x.value.visible ? '营业中' : '休息中', '/merchant/shop'],
          venue.value
            ? ['今日剩余空场', x.value.free, '/merchant/slots']
            : ['已领门店券', x.value.issued, '/merchant/offers'],
        ]
      : [
          ['待审入驻申请', x.value.applications, '/applications'],
          ['待处理举报', x.value.reports, '/content'],
          ['首页轮播', x.value.slides + ' / 5', '/articles'],
          ['已领取优惠券', x.value.issued, '/offers'],
        ],
)
const states: Record<string, string> = {
  UNPAID: '待支付',
  PAID: '拼团中',
  READY: '待核销',
  USED: '已核销',
  REFUNDED: '已退款',
  CANCELLED: '已取消',
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <p class="muted">
        {{ d.merchant ? d.shop?.name : p.city + '全城' }} · {{ p.today }} · 北京时间
      </p>
      <button class="ghost" :disabled="loading" @click="refresh">
        <RefreshCw :size="14" /> 刷新
      </button>
    </div>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="x">
      <div class="kpis">
        <section v-for="m of metrics" class="panel list">
          <div class="between">
            <span class="muted">{{ m.label }}</span><component
              :is="m.icon"
              :size="20"
              :style="{ color: m.tone }"
            />
          </div>
          <strong>{{ m.value }}</strong>
        </section>
      </div>
      <div class="split">
        <div class="panel stack">
          <h2>近七日实收 <small>元</small></h2>
          <Graph :data="sales" :ice="p.ice" :merchant="true" />
        </div>
        <div class="panel stack">
          <h2>{{ d.merchant ? '门店事务' : '运营事务' }}</h2>
          <RouterLink class="between task" v-for="[title, value, path] of tasks" :to="String(path)">
            <span>{{ title }}</span><b>{{ value }} <ArrowUpRight :size="16" /></b>
          </RouterLink>
        </div>
      </div>
      <section class="panel stack">
        <div class="between">
          <h2><TicketPercent :size="19" /> 最近订单</h2>
          <RouterLink class="accent" :to="ordersPage">查看全部 →</RouterLink>
        </div>
        <div v-for="o of x.recent" :key="o.id" class="between row">
          <div class="list">
            <h3>{{ o.title }}</h3>
            <small>{{ o.shop }} · {{ timeLabel(o.created) }} · #{{ o.id }}</small>
          </div>
          <div class="line">
            <b>{{ money(o.amount) }}</b><span class="badge">{{ states[o.status] }}</span>
          </div>
        </div>
        <div v-if="!x.recent.length" class="empty">今天还没有订单</div>
      </section>
    </template>
  </div>
</template>
<style scoped>
.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}
.kpis strong {
  font-size: clamp(22px, 2.1vw, 34px);
  font-variant-numeric: tabular-nums;
}
.task {
  padding: 17px 14px;
  background: var(--base);
  border-radius: 12px;
}
.task b {
  color: var(--deep);
}
@media (max-width: 830px) {
  .kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }
  .kpis section {
    padding: 14px;
  }
}
</style>
