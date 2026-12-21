<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { Star, MapPin, Clock, Heart, Users, Store } from '@lucide/vue'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { shopImage, distance, openNow } from '../data/city'
import { money, countdown, dayKey } from '../lib/date'
import { useAuth } from '../stores/auth'
import Photo from '../components/Photo.vue'
import { notify } from '../lib/local'
import { request } from '../api/account'
import Missing from './Missing.vue'
const s = useCity(),
  p = useSettings(),
  r = useRoute()
const shop = computed(() => s.shops.find((x) => x.id === r.params.id))
const reviews = computed(() => s.db.reviews.filter((x) => x.shop === shop.value?.id))
const filter = ref(String(r.query.category || '全部')),
  sort = ref('综合推荐'),
  q = ref('')
const groups = r.path === '/groups'
const entries = computed(() =>
  s.shops
    .filter((x) => {
      if (groups)
        return (
          !!x.groupPrice &&
          !!x.selling &&
          !!x.stock &&
          (!r.query.shop || String(r.query.shop) === x.id)
        )
      if (r.path === '/tickets') return x.category === '景点购票' && x.selling
      if (
        r.path === '/packages' &&
        (!x.selling || !x.stock || ['运动场馆', '景点购票'].includes(x.category))
      )
        return false
      return (
        (filter.value === '全部' || x.category === filter.value) &&
        (x.name + x.product + x.address).includes(q.value)
      )
    })
    .sort((x, y) =>
      sort.value === '距离最近'
        ? (x.distance ?? Infinity) - (y.distance ?? Infinity)
        : sort.value === '好评优先'
          ? y.rating - x.rating
          : sort.value === '价格最低'
            ? x.price - y.price
            : 0,
    ),
)
const menu = computed(() => [
  '全部',
  ...new Set(
    s.shops
      .filter((x) => r.path !== '/packages' || !['运动场馆', '景点购票'].includes(x.category))
      .map((x) => x.category),
  ),
])

const auth = useAuth()
watch(
  [() => shop.value?.id, () => auth.owner],
  ([id]) => {
    if (id && s.me.history[0] !== id) s.visit(id)
  },
  { immediate: true },
)
const day = ref(p.today),
  availability = ref<Record<string, { day: string; remaining: number }[]>>({})
const ticketError = ref('')
let seq = 0
async function fetchTickets() {
  const current = ++seq
  const parks = s.shops.filter((x) => x.category === '景点购票' && x.selling)
  const results = await Promise.allSettled(
    parks.map((x) =>
      request<{ day: string; remaining: number }[]>(
        'GET',
        '/shops/' + x.id + '/tickets',
        undefined,
        false,
      ),
    ),
  )
  if (current !== seq) return
  ticketError.value = results.some((x) => x.status === 'rejected') ? '部分景点余票查询失败' : ''
  results.forEach(
    (res, index) =>
      (availability.value[parks[index].id] = res.status === 'fulfilled' ? res.value : []),
  )
}
if (r.path === '/tickets') {
  void fetchTickets()
  const timer = setInterval(() => {
    if (!document.hidden) void fetchTickets()
  }, 30000)
  onUnmounted(() => {
    ++seq
    clearInterval(timer)
  })
}
const remaining = (id: string) =>
  availability.value[id]?.find((a) => a.day === day.value)?.remaining
const live = computed(() =>
  s.teams.filter((x) => x.expires > p.now && (!r.query.shop || r.query.shop === x.shop)),
)
const activeTeam = computed(() => live.value.find((x) => x.id === r.query.team))
if (groups) void s.refreshTeams()
const link = ref('')
const offers = computed(() =>
  s.db.coupons.filter(
    (c) =>
      !c.cost &&
      (!c.shop || c.shop === shop.value?.id) &&
      c.threshold <= (shop.value?.price || 0) &&
      c.stock > 0,
  ),
)
async function shareTeam(id: string) {
  link.value =
    location.origin +
    location.pathname +
    '#/groups?team=' +
    id +
    '&city=' +
    encodeURIComponent(p.city)
  try {
    await navigator.clipboard.writeText(link.value)
    link.value = ''
    notify('邀请链接已复制，可发给好友')
  } catch {
    notify('请复制下方的邀请链接')
  }
}
</script>
<template>
  <div v-if="!r.params.id" class="stack">
    <div class="between">
      <h1>{{ p.city }} · {{ r.name }}</h1>
      <RouterLink class="light" to="/wallet">我的券包 →</RouterLink>
    </div>
    <div v-if="!groups && r.path !== '/tickets'" class="stack">
      <div class="between">
        <input
          v-model.trim="q"
          class="input"
          style="max-width: 320px; flex: 1"
          placeholder="搜索门店、商圈、套餐"
          aria-label="查找商家"
        /><select v-model="sort" class="pill" aria-label="排序">
          <option v-for="m in ['综合推荐', '距离最近', '好评优先', '价格最低']">{{ m }}</option>
        </select>
      </div>
      <div class="bar">
        <button
          v-for="x in menu"
          @click="filter = x"
          class="pill"
          :class="{ active: x === filter }"
        >
          {{ x }}
        </button>
      </div>
    </div>
    <section class="panel stack" v-if="groups">
      <div class="between">
        <h2><Users class="accent" :size="20" /> 两人一起买</h2>
        <RouterLink to="/orders?group=1" class="accent">我的拼团订单 →</RouterLink>
      </div>
      <p class="muted">
        选一个套餐开团，付款后可邀请好友。两人都付款即可到店，超时未成团自动退款。
      </p>
      <label v-if="link" class="field"
        >邀请链接<input
          class="input"
          readonly
          :value="link"
          @focus="($event.target as HTMLInputElement).select()"
      /></label>
      <p v-if="r.query.team && !activeTeam" class="muted">该团已满或已结束，看看其他拼团吧。</p>
      <div
        class="between divider"
        v-for="team of live.filter((t) => !activeTeam || t.id === activeTeam.id)"
        :key="team.id"
      >
        <div>
          <h3>{{ s.shops.find((x) => x.id === team.shop)?.product }} · {{ money(team.price) }}</h3>
          <small
            >{{ team.leader }} 发起 · 差 1 人成团 · 还剩
            {{ countdown(team.expires - p.now) }}</small
          >
        </div>
        <button
          class="primary"
          v-if="Number(team.leaderId) === auth.profile?.id"
          @click="shareTeam(team.id)"
        >
          邀请好友
        </button>
        <RouterLink
          v-else
          class="primary"
          :to="{ path: '/checkout/' + team.shop, query: { group: '参团', leader: team.id } }"
          >参与拼团</RouterLink
        >
      </div>
    </section>
    <section v-if="r.path === '/tickets'" class="panel between">
      <label class="line"
        >选择游玩日期<input
          class="input"
          type="date"
          :min="p.today"
          :max="dayKey(p.now, 29)"
          v-model="day" /></label
      ><span class="muted">按游玩日查余票，入园出示核销码</span>
    </section>
    <div class="line danger" v-if="ticketError">
      {{ ticketError }} <button class="ghost" @click="fetchTickets">重新查询</button>
    </div>
    <div class="tiles" :class="{ two: groups || r.path === '/tickets' }">
      <section v-for="x in entries" :key="x.id" class="shop panel">
        <RouterLink :to="'/shop/' + x.id"
          ><Photo :src="shopImage(x)" :alt="x.name" />
          <div class="stack inside">
            <div class="between">
              <h2>{{ x.name }}</h2>
              <b v-if="x.rating" class="accent"
                ><Star :size="16" fill="currentColor" /> {{ x.rating }}</b
              >
            </div>
            <p class="muted"><MapPin :size="15" /> {{ x.address }} · {{ distance(x.distance) }}</p>
            <div class="divider">
              <h3>{{ x.product }}</h3>
              <p v-if="r.path === '/tickets'" class="accent">
                {{
                  remaining(x.id) === undefined
                    ? ticketError
                      ? '余票未知'
                      : '请选择日期'
                    : remaining(x.id)
                      ? '当日余票 ' + remaining(x.id) + ' 张'
                      : '已售罄'
                }}
              </p>
              <p v-else-if="groups" class="muted">
                {{ x.groupMinutes }} 分钟内成团 · 每人省 {{ money(x.price - (x.groupPrice || 0)) }}
              </p>
              <p v-else-if="r.path === '/packages'" class="muted">
                剩余 {{ x.stock }} 份 · 立省 {{ money(x.original - x.price) }}
              </p>
              <p v-else class="muted">
                {{ openNow(x, p.now) ? '营业中' : '休息中' }} · {{ x.hours }}
              </p>
            </div>
          </div></RouterLink
        >
        <div class="between cost">
          <div>
            <span class="price">{{ money(groups ? x.groupPrice! : x.price) }}</span><del
              v-if="x.original > x.price"
              >{{ money(x.original) }}</del
            >
          </div>
          <RouterLink v-if="groups" class="primary" :to="'/checkout/' + x.id + '?group=开团'"
            >我要开团</RouterLink
          >
          <RouterLink
            v-else-if="x.category === '运动场馆'"
            class="primary"
            :to="'/venues?shop=' + x.id"
            >选场预约</RouterLink
          >
          <RouterLink
            v-else-if="r.path === '/tickets' && remaining(x.id)"
            class="primary"
            :to="'/checkout/' + x.id + '?day=' + day"
            >预订门票</RouterLink
          >
          <RouterLink v-else-if="r.path === '/packages'" class="primary" :to="'/checkout/' + x.id"
            >购买套餐</RouterLink
          >
          <RouterLink v-else class="primary" :to="'/shop/' + x.id">查看详情</RouterLink>
        </div>
      </section>
    </div>
    <div v-if="!entries.length" class="empty">
      暂时没有符合条件的商家<RouterLink to="/shops" class="light" v-if="groups"
        >查看附近商家</RouterLink
      ><button
        v-else
        class="light"
        @click="
          () => {
            filter = '全部'
            q = ''
          }
        "
      >
        清空筛选
      </button>
    </div>
  </div>
  <template v-else-if="shop">
    <div class="split">
      <div class="stack">
        <div class="panel shop">
          <Photo :src="shopImage(shop)" :alt="shop.name" />
          <div class="inside stack">
            <div class="between">
              <h1>{{ shop.name }}</h1>
              <button class="light" @click="s.relate('SHOP', shop.id)">
                <Heart
                  :size="17"
                  :fill="s.me.favorites.includes(shop.id) ? 'currentColor' : 'none'"
                />{{ s.me.favorites.includes(shop.id) ? '已收藏' : '收藏门店' }}
              </button>
            </div>
            <div class="line">
              <b class="accent">★ {{ shop.rating }}</b
              >{{ shop.category }}<span class="muted">{{ distance(shop.distance) }}</span>
            </div>
            <div class="line">
              <MapPin :size="18" />{{ p.city }} · {{ shop.address
              }}<RouterLink :to="'/map?spot=' + shop.id" class="accent">查看地图</RouterLink>
            </div>
            <div class="line"><Clock :size="18" />{{ shop.hours }}</div>
            <p v-if="shop.intro">{{ shop.intro }}</p>
            <a v-if="shop.telephone" class="accent" :href="'tel:' + shop.telephone"
              >致电商家 · {{ shop.telephone }}</a
            >
            <p>{{ shop.description }}</p>
            <RouterLink class="ghost" :to="'/explore?shop=' + shop.id">加入我的行程</RouterLink>
            <div class="actions">
              <button
                class="ghost"
                @click="s.checkin(shop.id)"
                :disabled="s.me.checked.includes(p.today + shop.id)"
              >
                {{
                  s.me.checked.includes(p.today + shop.id)
                    ? '今日已打卡'
                    : '到店打卡 +' + s.db.rules.checkin.points
                }}</button><RouterLink :to="'/write?shop=' + shop.id" class="light"
                >写探店笔记</RouterLink
              >
            </div>
          </div>
        </div>
        <section class="panel stack">
          <h2>消费评价 · {{ reviews.length }}</h2>
          <p class="muted" v-if="!reviews.length">核销后可在订单详情发表评价。</p>
          <div v-for="review of reviews">
            <b class="accent">{{ '★'.repeat(review.rating) }}</b>
            <p>{{ review.content }}</p>
            <p class="muted" v-if="review.reply">商家回复 · {{ review.reply }}</p>
          </div>
        </section>
      </div>
      <div class="panel stack">
        <span class="line accent"><Store :size="18" /> {{ shop.category }}</span>
        <h2>{{ shop.product }}</h2>
        <div class="price">
          {{ money(shop.price)
          }}<del v-if="shop.price !== shop.original">{{ money(shop.original) }}</del>
        </div>
        <RouterLink
          v-if="
            shop.category === '运动场馆' ||
            (shop.selling && (shop.stock || shop.category === '景点购票'))
          "
          class="primary"
          :to="shop.category === '运动场馆' ? '/venues?shop=' + shop.id : '/checkout/' + shop.id"
          >{{
            shop.category === '运动场馆'
              ? '选场预约'
              : shop.category === '景点购票'
                ? '选择日期并购票'
                : '购买套餐'
          }}</RouterLink
        >
        <RouterLink
          class="light"
          v-if="shop.groupPrice && shop.stock && shop.selling"
          :to="'/groups?shop=' + shop.id"
          >双人拼团 · {{ money(shop.groupPrice) }}</RouterLink
        >
        <p
          v-if="
            shop.category !== '运动场馆' &&
            (!shop.selling || (!shop.stock && shop.category !== '景点购票'))
          "
          class="muted"
        >
          套餐暂不可购买
        </p>
        <template v-if="offers.length && shop.category !== '运动场馆'">
          <h3 class="divider">可用优惠券</h3>
          <div class="between" v-for="c in offers" :key="c.id">
            <span>{{ c.title }} · 减 {{ money(c.discount) }}</span>
            <button
              class="light"
              :disabled="!!(c.starts && c.starts > p.now) || s.me.wallet.some((x) => x.id === c.id)"
              @click="s.claim(c.id)"
            >
              {{
                s.me.wallet.some((x) => x.id === c.id)
                  ? '已领取'
                  : c.starts && c.starts > p.now
                    ? '未开始'
                    : '领取'
              }}
            </button>
          </div>
        </template>
        <template v-if="s.notes.some((n) => n.shop === shop?.id)"
          ><h3 class="divider">去过这里的人怎么说</h3>
          <RouterLink
            v-for="n of s.notes.filter((n) => n.shop === shop?.id)"
            class="accent"
            :to="'/note/' + n.id"
            >{{ n.title }} →</RouterLink
          ></template
        >
      </div>
    </div>
  </template>
  <Missing v-else />
</template>
<style scoped>
.shop {
  padding: 0;
  overflow: hidden;
}
.shop :deep(img),
.shop :deep(.missing) {
  width: 100%;
  height: clamp(175px, 16vw, 255px);
}
.split .shop :deep(img) {
  height: clamp(220px, 25vw, 350px);
}
.inside {
  padding: 20px;
  gap: 13px;
}
.cost {
  padding: 0 20px 20px;
}
.tiles h2 {
  font-size: 19px;
}
.tiles h3 {
  font-size: 15px;
}
</style>
