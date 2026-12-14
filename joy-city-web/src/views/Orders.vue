<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { TicketCheck, Clock, Copy, ClipboardList } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
import { eligible, slotLabel, validSlot } from '../data/trade'
import { money, dayKey, timeLabel, key, countdown } from '../lib/date'
import { photo } from '../data/city'
import { notify } from '../lib/local'
import Photo from '../components/Photo.vue'
import Missing from './Missing.vue'
const s = useCity(),
  p = useSettings(),
  r = useRoute(),
  router = useRouter()
const checkout = r.path.startsWith('/checkout/'),
  bookings = r.path === '/bookings'
const q = r.query
const shop = computed(() => s.shops.find((x) => x.id === r.params.id))
const group = q.group === '参团' || q.group === '开团' ? q.group : undefined
const slot = q.slot ? String(q.slot) : undefined
const visitDay = ref(String(q.day || p.today))
const checkoutAllowed = computed(() => {
  const x = shop.value
  if (!x) return false
  if (group && (!s.db.groupOpen || s.db.groupShop !== x.id)) return false
  if (x.id === 'sport')
    return !!slot && slot.split('/')[0] === visitDay.value && validSlot(slot, p.now) && !s.busy(slot)
  return !slot
})
const price = computed(() => (group ? s.db.groupPrice : shop.value?.price || 0))
const valid = computed(() =>
  group ? [] : s.me.wallet.filter((c) => eligible(c, String(r.params.id), price.value, p.now)),
)
const coupon = ref(valid.value.slice().sort((a, b) => b.discount - a.discount)[0]?.id || '')
const due = computed(() =>
  Math.max(0, price.value - (valid.value.find((x) => x.id === coupon.value)?.discount || 0)),
)
const pending = ref(false)
function buy() {
  if (!shop.value || pending.value) return
  pending.value = true
  try {
    const id = s.create(shop.value.id, {
      coupon: coupon.value || undefined,
      group,
      slot,
      day: slot || shop.value.category === '景点购票' ? visitDay.value : undefined,
    })
    router.replace('/orders/' + id)
  } catch (e) {
    notify((e as Error).message)
    pending.value = false
  }
}
const order = computed(() => s.orders.find((o) => o.id === r.params.id))
const filter = ref('全部')
const orders = computed(() =>
  s.orders.filter(
    (o) => (!bookings || o.slot) && (filter.value === '全部' || o.status === filter.value),
  ),
)
const content = ref(''),
  rating = ref(5)
const reviewed = computed(() => s.db.reviews.find((x) => x.order === order.value?.id))
function review() {
  const o = order.value
  if (!o || !content.value || reviewed.value) return
  s.db.reviews.unshift({
    id: key(),
    order: o.id,
    shop: o.shop,
    rating: rating.value,
    content: content.value,
    reply: '',
  })
  notify('已发布评价')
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
      :to="shop.id === 'sport' ? '/venues' : '/shop/' + shop.id"
      >重新选择</RouterLink
    >
  </div>
  <div v-else-if="checkout && shop" class="split">
    <section class="panel stack">
      <h1>确认订单</h1>
      <div class="line product">
        <Photo :src="photo(shop.picture)" :alt="shop.name" />
        <div class="list">
          <b>{{ shop.name }}</b
          >{{ shop.product }}<small>{{ p.city }} · {{ shop.address }}</small>
        </div>
      </div>
      <div v-if="slot" class="badge">{{ visitDay }}　{{ slotLabel(slot) }}</div>
      <label v-if="shop.category === '景点购票'" class="field"
        >游玩日期<input
          type="date"
          class="input"
          :min="p.today"
          :max="dayKey(p.now, 29)"
          v-model="visitDay"
      /></label>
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
      <button class="primary" :disabled="pending" @click="buy">提交订单</button>
      <small>仅保存在本机，演示订单不会扣款。</small>
    </aside>
  </div>
  <div v-else-if="!checkout && order" class="narrow stack">
    <section class="panel stack">
      <div class="between">
        <h1>{{ order.status }}</h1>
        <RouterLink class="accent" to="/orders">全部订单 →</RouterLink>
      </div>
      <p class="accent" v-if="order.offered">
        候补递补订单 · {{ order.day }} {{ order.slot ? slotLabel(order.slot) : '' }}
      </p>
      <div class="line" v-if="['待支付', '拼团中'].includes(order.status)">
        <Clock :size="16" /> 剩余 {{ countdown(order.expires - p.now) }} ·
        {{ order.status === '待支付' ? '逾期自动取消' : '等待好友，逾期自动退款' }}
      </div>
      <div v-if="order.status === '待核销'" class="pass">
        <TicketCheck /><span>到店出示核销码</span
        ><button @click="copy(order.code)">{{ order.code }} <Copy :size="18" /></button
        ><small>可在商家工作台核销，或在下方模拟到店。</small>
      </div>
      <div class="between divider">
        <div>
          <h3>{{ order.title }}</h3>
          <p>{{ order.shopName }} {{ order.group }}</p>
        </div>
        <b class="price">{{ money(order.amount) }}</b>
      </div>
      <p v-if="order.day">{{ order.day }}　{{ order.slot ? slotLabel(order.slot) : '' }}</p>
      <small>订单号 {{ order.id }}<br />下单时间 {{ timeLabel(order.created) }}</small>
      <div class="actions">
        <template v-if="order.status === '待支付'"
          ><button
            class="primary"
            @click="s.update(order, order.group === '开团' ? '拼团中' : '待核销')"
          >
            模拟支付 {{ money(order.amount) }}</button
          ><button class="ghost" @click="s.update(order, '已取消')">取消订单</button></template
        >
        <button class="primary" v-if="order.status === '拼团中'" @click="s.update(order, '待核销')">
          模拟好友加入
        </button>
        <button class="primary" v-if="order.status === '待核销'" @click="s.update(order, '已完成')">
          模拟到店核销
        </button>
        <button
          class="ghost"
          v-if="['拼团中', '待核销'].includes(order.status)"
          @click="s.update(order, '已退款')"
        >
          模拟退款
        </button>
        <RouterLink v-if="order.status === '已完成'" class="light" to="/bills">查看账单</RouterLink>
      </div>
    </section>
    <form class="panel stack" v-if="order.status === '已完成' && !reviewed" @submit.prevent="review">
      <h2>分享消费体验</h2>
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
      <h1>{{ r.name }}</h1>
      <RouterLink class="light" :to="bookings ? '/venues' : '/bookings'">{{
        bookings ? '场馆预约' : '我的预约'
      }}</RouterLink>
    </div>
    <section v-if="bookings && s.wait.length" class="panel list">
      <h2>候补中</h2>
      <div class="between" v-for="c of s.wait" :key="c">
        {{ c.split('/')[0] }} {{ slotLabel(c) }} · 第 {{ s.position(c) }} 位<button
          class="ghost"
          @click="s.waiting(c)"
        >
          退出候补
        </button>
      </div>
    </section>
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
        <h3>{{ o.title }}</h3>
        <span>{{ o.shopName }} {{ o.day }} {{ o.slot ? slotLabel(o.slot) : '' }}</span
        ><small>{{ timeLabel(o.created) }}</small>
      </div>
      <div class="list">
        <b class="price">{{ money(o.amount) }}</b
        ><span class="accent">{{ o.status }} ›</span>
      </div></RouterLink
    >
    <div class="empty" v-if="!orders.length">
      <ClipboardList />暂时没有相关记录<RouterLink
        class="primary"
        :to="bookings ? '/venues' : '/shops'"
        >{{ bookings ? '去预约' : '去逛逛' }}</RouterLink
      >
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
