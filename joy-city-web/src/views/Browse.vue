<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Star, MapPin, Clock, Heart, Users, Store } from '@lucide/vue'
import { useCity, toggle } from '../stores/city'
import { useSettings } from '../stores/settings'
import { photo, distance } from '../data/city'
import { money } from '../lib/date'
import { useAuth } from '../stores/auth'
import Photo from '../components/Photo.vue'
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
      if (groups) return s.db.groupOpen && x.id === s.db.groupShop
      if (r.path === '/tickets') return x.category === '景点购票'
      if (r.path === '/packages' && ['运动场馆', '景点购票'].includes(x.category)) return false
      return (
        (filter.value === '全部' || x.category === filter.value) &&
        (x.name + x.product + x.address).includes(q.value)
      )
    })
    .sort((x, y) =>
      sort.value === '距离最近'
        ? x.distance - y.distance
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
        <button v-for="x in menu" @click="filter = x" class="pill" :class="{ active: x === filter }">
          {{ x }}
        </button>
      </div>
    </div>
    <div v-if="groups" class="panel line">
      <Users class="accent" />2 人成团 · 发起拼团后等待 30 分钟，未成团自动退款。
    </div>
    <div class="tiles" :class="{ two: groups || r.path === '/tickets' }">
      <section v-for="x in entries" :key="x.id" class="shop panel">
        <RouterLink :to="'/shop/' + x.id"
          ><Photo :src="photo(x.picture)" :alt="x.name" />
          <div class="stack inside">
            <div class="between">
              <h2>{{ x.name }}</h2>
              <b class="accent"><Star :size="16" fill="currentColor" /> {{ x.rating }}</b>
            </div>
            <p class="muted"><MapPin :size="15" /> {{ x.address }} · {{ distance(x.distance) }}</p>
            <div class="divider">
              <h3>{{ x.product }}</h3>
            </div>
          </div></RouterLink
        >
        <div class="between cost">
          <div>
            <span class="price">{{ money(groups ? s.db.groupPrice : x.price) }}</span><del
              v-if="x.original > x.price"
              >{{ money(x.original) }}</del
            >
          </div>
          <RouterLink
            v-if="groups && s.openTeam(x.id)"
            class="light"
            :to="{ path: '/checkout/' + x.id, query: { group: '参团', leader: s.openTeam(x.id)?.id } }"
            >参与拼团</RouterLink
          >
          <RouterLink
            class="primary"
            :to="
              groups
                ? '/checkout/' + x.id + '?group=开团'
                : x.id === 'sport'
                  ? '/venues'
                  : '/shop/' + x.id
            "
            >{{ groups ? '我要开团' : x.id === 'sport' ? '选场预约' : '查看详情' }}</RouterLink
          >
        </div>
      </section>
    </div>
    <div v-if="!entries.length" class="empty">
      暂时没有符合条件的商家<RouterLink to="/shops" class="light" v-if="groups">查看附近商家</RouterLink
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
          <Photo :src="photo(shop.picture)" :alt="shop.name" />
          <div class="inside stack">
            <div class="between">
              <h1>{{ shop.name }}</h1>
              <button class="light" @click="toggle(s.me.favorites, shop.id)">
                <Heart :size="17" :fill="s.me.favorites.includes(shop.id) ? 'currentColor' : 'none'" />{{
                  s.me.favorites.includes(shop.id) ? '已收藏' : '收藏门店'
                }}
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
            <p>{{ shop.description }}</p>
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
        <RouterLink class="primary" :to="shop.id === 'sport' ? '/venues' : '/checkout/' + shop.id">{{
          shop.id === 'sport' ? '选场预约' : shop.category === '景点购票' ? '选择日期并购票' : '购买套餐'
        }}</RouterLink>
        <RouterLink class="light" v-if="s.db.groupOpen && shop.id === s.db.groupShop" to="/groups"
          >双人拼团 · {{ money(s.db.groupPrice) }}</RouterLink
        >
        <RouterLink class="between divider" to="/coupons">查看可用优惠券 <span>→</span></RouterLink>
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
