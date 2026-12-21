<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Download, ChevronRight, WalletCards } from '@lucide/vue'
import { venueApi, orderLink, type Entry } from '../api/venue'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { dayKey, money, timeLabel } from '../lib/date'
import { billItems, summarize, type BillItem } from '../data/trade'
const s = useCity(),
  p = useSettings()
const period = ref(p.today.slice(0, 7)),
  annual = ref(false)
const prefix = computed(() => (annual.value ? period.value.slice(0, 4) : period.value))
const year = computed(() => Number(period.value.slice(0, 4)))
const ledger = ref<Entry[]>([]),
  error = ref(''),
  busy = ref(false),
  retry = ref(0)
const category = ref('全部'),
  kind = ref('全部流水'),
  limit = ref(30)
watch(
  [year, retry],
  async ([y], _, cleanup) => {
    let stale = false
    cleanup(() => {
      stale = true
    })
    error.value = ''
    ledger.value = []
    if (!y) return
    busy.value = true
    try {
      const records = await venueApi.ledger(y)
      if (!stale) ledger.value = records
    } catch (e) {
      if (!stale) error.value = (e as Error).message
    } finally {
      if (!stale) busy.value = false
    }
  },
  { immediate: true },
)
watch([prefix, category, kind], () => (limit.value = 30))
const all = computed(() => billItems(s.orders, ledger.value))
const rows = computed(() =>
  all.value.filter(
    (x) =>
      dayKey(x.time).startsWith(prefix.value) &&
      (category.value === '全部' || x.category === category.value),
  ),
)
const filtered = computed(() =>
  rows.value.filter((x) => kind.value === '全部流水' || kind.value === x.kind),
)
const sums = computed(() => summarize(rows.value, prefix.value))
const months = computed(() =>
  Array.from({ length: 12 }, (_, i) => {
    const month = prefix.value.slice(0, 4) + '-' + String(i + 1).padStart(2, '0')
    return { month, ...summarize(rows.value, month) }
  }).filter((x) => x.month <= p.today.slice(0, 7)),
)
const label = (x: BillItem) =>
  x.kind === '核销'
    ? x.amount
      ? '已省 ' + money(x.amount)
      : '已核销'
    : (x.kind === '支付' ? '−' : '+') + money(x.amount)
function download() {
  const cell = (v: string) =>
    '"' + (/^[\s]*[=+@-]/.test(v) ? "'" : '') + v.replaceAll('"', '""') + '"'
  const grid = [
    [
      '日期',
      '时间',
      '类型',
      '城市',
      '订单号',
      '消费项目',
      '流水',
      '支付（元）',
      '退款（元）',
      '节省（元）',
    ],
    ...filtered.value.map((x) => [
      dayKey(x.time),
      timeLabel(x.time).slice(-5),
      x.category,
      x.city,
      x.id,
      x.name,
      x.kind,
      ...['支付', '退款', '核销'].map((k) => (k === x.kind ? (x.amount / 100).toFixed(2) : '')),
    ]),
  ]
  const file = new Blob(['\uFEFF', grid.map((row) => row.map(cell).join(',')).join('\r\n')], {
    type: 'text/csv;charset=utf-8',
  })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(file)
  a.download = '悦享同城-' + prefix.value + '-' + category.value + '-' + kind.value + '.csv'
  a.click()
  setTimeout(() => URL.revokeObjectURL(a.href), 1000)
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1>生活账单</h1>
      <div class="actions">
        <input
          type="month"
          class="pill"
          aria-label="账单月份"
          min="2000-01"
          :max="p.today.slice(0, 7)"
          v-model="period"
          @change="period ||= p.today.slice(0, 7)"
        />
        <button class="light" @click="annual = !annual">
          {{ annual ? '按月查看' : '看全年' }}
        </button>
      </div>
    </div>
    <div class="bar">
      <button
        v-for="c in ['全部', '套餐', '拼团', '门票', '场馆']"
        :key="c"
        class="pill"
        :class="{ active: category === c }"
        @click="category = c"
      >
        {{ c }}
      </button>
    </div>
    <div class="panel between" v-if="error || s.personalError">
      <span class="danger">账单未能完整加载 · {{ error || s.personalError }}</span
      ><button
        class="light"
        @click="
          () => {
            retry++
            s.loadMine()
          }
        "
      >
        重新加载
      </button>
    </div>
    <section class="panel balance" v-else>
      <div class="list">
        <span class="line"
          ><WalletCards :size="20" /> {{ prefix }} ·
          {{ category === '全部' ? '合计' : category }}净支出</span
        >
        <strong>{{ busy ? '…' : money(sums.paid - sums.refunded) }}</strong>
      </div>
      <div class="metrics">
        <div class="list">
          实付<b>{{ money(sums.paid) }}</b>
        </div>
        <div class="list">
          退款<b>{{ money(sums.refunded) }}</b>
        </div>
        <div class="list">
          已核销<b>{{ sums.count }} 次</b>
        </div>
        <div class="list">
          已节省<b>{{ money(sums.saved) }}</b>
        </div>
      </div>
    </section>
    <div class="bill-view">
      <section class="panel stack">
        <div class="between">
          <h2>交易明细</h2>
          <div class="line">
            <select class="pill" v-model="kind" aria-label="选取流水">
              <option v-for="k of ['全部流水', '支付', '退款', '核销']">{{ k }}</option>
            </select>
            <button
              class="ghost"
              @click="download"
              :disabled="busy || !filtered.length || !!error || !!s.personalError"
            >
              <Download :size="15" />导出 CSV
            </button>
          </div>
        </div>
        <RouterLink
          class="line item divider"
          v-for="x of filtered.slice(0, limit)"
          :key="x.id + x.kind"
          :to="x.category === '场馆' ? orderLink(Number(x.id)) : '/orders/' + x.id"
        >
          <span class="badge">{{ x.category }}</span>
          <div class="list">
            <h3>{{ x.name }}</h3>
            <small>{{ x.city }} · {{ timeLabel(x.time) }} · {{ x.kind }}</small>
          </div>
          <b :class="{ credit: x.kind === '退款' }">{{ label(x) }}</b><ChevronRight :size="16" />
        </RouterLink>
        <button class="light" v-if="limit < filtered.length" @click="limit += 30">
          查看更多明细
        </button>
        <div class="empty" v-if="!filtered.length">
          {{ busy ? '正在读取账单…' : '这个时间段没有相应流水' }}
        </div>
      </section>
      <section v-if="annual" class="stack panel">
        <h2>月度净支出</h2>
        <button
          class="between divider"
          v-for="(row, i) of months"
          :key="row.month"
          @click="
            () => {
              period = row.month
              annual = false
            }
          "
        >
          {{ i + 1 }} 月 <b>{{ money(row.paid - row.refunded) }} ›</b>
        </button>
      </section>
      <section v-else class="stack panel">
        <h2>本月消费分布</h2>
        <button
          v-for="c in ['套餐', '拼团', '门票', '场馆']"
          :key="c"
          class="between divider"
          @click="
            () => {
              category = c
              kind = '支付'
            }
          "
        >
          {{ c }}
          <b
            >{{
              money(
                summarize(
                  all.filter((x) => x.category === c),
                  prefix,
                ).paid,
              )
            }}
            ›</b
          >
        </button>
        <small>按支付日期统计实付，退款在到账月份扣减。优惠金额在核销时计入节省。</small>
      </section>
    </div>
  </div>
</template>
<style scoped>
.balance,
.metrics {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 22px;
  flex-wrap: wrap;
}
.balance {
  padding: 28px;
  background: linear-gradient(110deg, var(--soft), var(--sky));
}
.balance strong {
  font-size: clamp(32px, 4vw, 44px);
  color: var(--deep);
}
.metrics {
  width: min(65%, 640px);
  font-size: 14px;
}
.metrics b {
  font-size: 18px;
}
.bill-view {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(260px, 1fr);
  align-items: start;
  gap: 18px;
}
.item {
  flex-wrap: nowrap;
}
.item .list {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}
.item small {
  font-size: 12px;
}
.credit {
  color: #16825a;
}
@media (max-width: 820px) {
  .bill-view {
    grid-template-columns: 1fr;
  }
  .metrics {
    width: 100%;
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 14px;
  }
  .balance {
    gap: 12px;
    padding: 20px;
  }
  .item {
    gap: 6px;
  }
  .item :is(h3, b) {
    font-size: 14px;
  }
  .item svg {
    display: none;
  }
}
</style>
