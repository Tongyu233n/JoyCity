<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { TicketCheck, Clock, Copy, ClipboardList } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
import { eligible } from '../data/trade'
import { money, dayKey, inDateRange, timeLabel, key, countdown } from '../lib/date'
import { request } from '../api/account'
import { shopImage } from '../data/city'
import { notify } from '../lib/local'
import Photo from '../components/Photo.vue'
import Missing from './Missing.vue'
const s = useCity(),
  p = useSettings(),
  r = useRoute(),
  router = useRouter()
const checkout = r.path.startsWith('/checkout/')
const q = r.query
const shop = computed(() => s.shops.find((x) => x.id === r.params.id))
const group = q.group === '参团' || q.group === '开团' ? q.group : undefined
const leader = typeof q.leader === 'string' ? q.leader : undefined
const visitDay = ref(typeof q.day === 'string' && inDateRange(q.day, p.now, 29) ? q.day : p.today)
const tickets = ref<{ day: string; remaining: number }[]>([])
const quota = computed(() => tickets.value.find((x) => x.day === visitDay.value)?.remaining)
const quotaError = ref('')
async function refreshTickets() {
  if (!checkout || shop.value?.category !== '景点购票') return
  try {
    tickets.value = await request('GET', '/shops/' + shop.value.id + '/tickets', undefined, false)
    quotaError.value = ''
  } catch (e) {
    quotaError.value = (e as Error).message
  }
}
void refreshTickets()
const checkoutAllowed = computed(() => {
  const x = shop.value
  if (!x || !x.selling || x.category === '运动场馆' || (x.category !== '景点购票' && !x.stock))
    return false
  if (group && !x.groupPrice) return false
  return group !== '参团' || (!!leader && !!s.openTeam(x.id, leader))
})
const price = computed(() => Number((group ? shop.value?.groupPrice : shop.value?.price) || 0))
const valid = computed(() =>
  group ? [] : s.me.wallet.filter((c) => eligible(c, String(r.params.id), price.value, p.now)),
)
const coupon = ref(valid.value.slice().sort((a, b) => b.discount - a.discount)[0]?.id || '')
const due = computed(() =>
  Math.max(0, price.value - (valid.value.find((x) => x.id === coupon.value)?.discount || 0)),
)
const pending = ref(false)
let requestKey = key(),
  lastChoice = ''
async function buy() {
  const x = shop.value
  if (!x || pending.value) return
  pending.value = true
  try {
    const data = {
      productId: x.productId,
      couponId:
        !group && valid.value.some((c) => c.id === coupon.value) ? Number(coupon.value) : null,
      dealId: group ? x.dealId : null,
      teamId: group === '参团' ? Number(leader) : null,
      day: x.category === '景点购票' ? visitDay.value : null,
      price: price.value,
      due: due.value,
    }
    if (lastChoice !== JSON.stringify(data)) {
      lastChoice = JSON.stringify(data)
      requestKey = key()
    }
    const { id } = await request<{ id: string }>('POST', '/shop-orders', data, true, {
      'Idempotency-Key': requestKey,
    })
    await s.reload()
    await router.replace('/orders/' + id)
  } catch (e) {
    notify((e as Error).message)
    await Promise.all([s.reload(), refreshTickets()])
  } finally {
    pending.value = false
  }
}
const order = computed(() => s.orders.find((o) => o.id === r.params.id))
const filter = ref('全部'),
  teamsOnly = ref(q.group === '1')
const orders = computed(() =>
  s.orders.filter(
    (o) =>
      (!teamsOnly.value || !!o.group) && (filter.value === '全部' || o.status === filter.value),
  ),
)
const content = ref(''),
  rating = ref(5)
const reviewed = computed(() => {
  const o = order.value
  return o?.reviewRating
    ? { rating: o.reviewRating, content: o.reviewContent, reply: o.reviewReply }
    : undefined
})
async function review() {
  if (order.value && content.value && !reviewed.value)
    await s.act(
      '/orders/' + order.value.id + '/review',
      { rating: rating.value, content: content.value },
      'POST',
      '已发布评价',
      true,
    )
}
async function refund() {
  const o = order.value
  if (
    o &&
    confirm(
      '确认退款 ' +
        money(o.amount) +
        '？' +
        (o.status === '拼团中' ? '本次拼团将解散。' : '退款后核销码将失效。'),
    )
  )
    await s.update(o, '已退款')
}
async function copy(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    notify('核销码已复制')
  } catch {
    notify('请手动复制核销码')
  }
}
</script>
<template>
  <div v-if="checkout && shop && !checkoutAllowed" class="empty">
    场次或活动暂不可用，请重新选择。<RouterLink
      class="light"
      :to="shop.category === '运动场馆' ? '/venues' : '/shop/' + shop.id"
      >重新选择</RouterLink
    >
  </div>
  <div v-else-if="checkout && shop" class="split">
    <section class="panel stack">
      <h1>确认订单</h1>
      <div class="line product">
        <Photo :src="shopImage(shop)" :alt="shop.name" />
        <div class="list">
          <b>{{ shop.name }}</b>{{ shop.product }}<small>{{ p.city }} · {{ shop.address }}</small>
        </div>
      </div>
      <label v-if="shop.category === '景点购票'" class="field"
        >游玩日期<input
          type="date"
          class="input"
          :min="p.today"
          :max="dayKey(p.now, 29)"
          v-model="visitDay"
        /><button v-if="quotaError" type="button" class="ghost" @click.prevent="refreshTickets">
          {{ quotaError }} · 重新查询
        </button>
        <small v-else>{{
          !inDateRange(visitDay, p.now, 29)
            ? '请选择未来 30 天内的日期'
            : quota === undefined
              ? '正在查询余票'
              : quota
                ? '当天剩余 ' + quota + ' 张'
                : '当天已售罄，请换个日期'
        }}</small></label
      >
      <p class="muted" v-if="group">双人{{ group }} · 拼团价不可叠加优惠券</p>
      <template v-else>
        <h3>使用优惠券</h3>
        <label class="line" v-for="c of valid" :key="c.id"
          ><input type="radio" v-model="coupon" :value="c.id" />{{ c.title }}
          <b class="accent">−{{ money(c.discount) }}</b></label
        >
        <label v-if="valid.length" class="line"
          ><input type="radio" v-model="coupon" value="" />不使用优惠券</label
        >
        <p v-else class="muted">
          暂无符合门槛的优惠券，<RouterLink class="accent" to="/coupons">去领券</RouterLink>
        </p>
      </template>
    </section>
    <aside class="panel stack">
      <h2>金额明细</h2>
      <div class="between">
        原价 <b>{{ money(shop.original) }}</b>
      </div>
      <div class="between">
        活动优惠 <b>−{{ money(shop.original - price) }}</b>
      </div>
      <div class="between">
        优惠券抵扣 <b>−{{ money(price - due) }}</b>
      </div>
      <div class="between divider">
        应付 <b class="price">{{ money(due) }}</b>
      </div>
      <button
        class="primary"
        :disabled="pending || (shop.category === '景点购票' && (!quota || !!quotaError))"
        @click="buy"
      >
        提交订单
      </button>
    </aside>
  </div>
  <div v-else-if="!checkout && order" class="narrow stack">
    <section class="panel stack">
      <div class="between">
        <h1>{{ order.status }}</h1>
        <RouterLink class="accent" to="/orders">全部订单 →</RouterLink>
      </div>

      <div class="line" v-if="['待支付', '拼团中'].includes(order.status)">
        <Clock :size="16" /> 剩余 {{ countdown(order.expires - p.now) }} ·
        {{ order.status === '待支付' ? '逾期自动取消' : '等待好友，逾期自动退款' }}
      </div>
      <div v-if="order.status === '待核销'" class="pass">
        <TicketCheck /><span>到店出示核销码</span
        ><button @click="copy(order.code)">{{ order.code }} <Copy :size="18" /></button>
      </div>
      <div class="between divider">
        <div>
          <h3>{{ order.title }}</h3>
          <p>{{ order.shopName }} {{ order.group }}</p>
        </div>
        <b class="price">{{ money(order.amount) }}</b>
      </div>
      <p v-if="order.day">{{ order.day }}</p>
      <small>订单号 {{ order.id }}<br />下单时间 {{ timeLabel(order.created) }}</small>
      <div class="actions">
        <template v-if="order.status === '待支付'"
          ><button
            class="primary"
            @click="s.update(order, order.group === '开团' ? '拼团中' : '待核销')"
          >
            立即支付 {{ money(order.amount) }}</button
          ><button class="ghost" @click="s.update(order, '已取消')">取消订单</button></template
        >
        <RouterLink
          class="light"
          v-if="order.status === '拼团中'"
          :to="{ path: '/groups', query: { team: order.teamId, city: order.city } }"
          >查看拼团活动</RouterLink
        >
        <button class="ghost" v-if="['拼团中', '待核销'].includes(order.status)" @click="refund">
          申请退款
        </button>
        <RouterLink v-if="order.status === '已完成'" class="light" to="/bills">查看账单</RouterLink>
      </div>
    </section>
    <form
      class="panel stack"
      v-if="order.status === '已完成' && !reviewed"
      @submit.prevent="review"
    >
      <h2>发表评价</h2>
      <select class="input" aria-label="评分" v-model.number="rating">
        <option v-for="n of 5" :value="6 - n">{{ 6 - n }} 星</option>
      </select>
      <textarea
        class="input"
        v-model.trim="content"
        required
        maxlength="500"
        placeholder="写下你的真实感受"
      ></textarea
      ><button class="primary" :disabled="!content">发布评价</button>
    </form>
    <section class="panel list" v-else-if="reviewed">
      <b>我的评价 · {{ reviewed.rating }} 星</b>
      <p>{{ reviewed.content }}</p>
      <p v-if="reviewed.reply">商家回复 · {{ reviewed.reply }}</p>
    </section>
  </div>
  <Missing v-else-if="r.params.id" />
  <div class="stack" v-else>
    <div class="between">
      <h1>{{ teamsOnly ? '我的拼团订单' : r.name }}</h1>
      <label class="line"><input type="checkbox" v-model="teamsOnly" />仅看拼团</label>
      <RouterLink class="light" to="/bookings">我的预约</RouterLink>
    </div>
    <div class="bar">
      <button
        v-for="x in ['全部', '待支付', '拼团中', '待核销', '已完成', '已取消', '已退款']"
        class="pill"
        :class="{ active: x === filter }"
        @click="filter = x"
      >
        {{ x }}
      </button>
    </div>
    <RouterLink class="panel between" v-for="o of orders" :to="'/orders/' + o.id"
      ><div class="list">
        <h3>
          {{ o.title }} <small v-if="o.group" class="badge">{{ o.group }}</small>
        </h3>
        <span>{{ o.shopName }} {{ o.day }}</span
        ><small>{{ timeLabel(o.created) }}</small>
      </div>
      <div class="list">
        <b class="price">{{ money(o.amount) }}</b><span class="accent">{{ o.status }} ›</span>
      </div></RouterLink
    >
    <div class="empty" v-if="!orders.length">
      <ClipboardList />暂时没有相关记录<RouterLink class="primary" to="/shops">去逛逛</RouterLink>
    </div>
  </div>
</template>
<style scoped>
.product :deep(img),
.product :deep(.missing) {
  width: 112px;
  height: 96px;
  border-radius: 14px;
}
.pass {
  display: grid;
  text-align: center;
  justify-items: center;
  background: var(--soft);
  color: var(--deep);
  padding: 22px;
  border-radius: 15px;
  gap: 8px;
}
.pass button {
  font-size: clamp(19px, 5vw, 30px);
  font-weight: 800;
  letter-spacing: 3px;
}
small {
  overflow-wrap: anywhere;
}
</style>
