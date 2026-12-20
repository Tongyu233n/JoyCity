<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  ArrowRight,
  MapPin,
  Compass,
  Footprints,
  Bus,
  ParkingCircle,
  BookOpen,
  Building2,
  Ticket,
} from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity, toggle } from '../stores/city'
import { photo, distance } from '../data/city'
import Missing from './Missing.vue'
import Photo from '../components/Photo.vue'
const s = useCity(),
  p = useSettings(),
  r = useRoute(),
  path = r.path
const cat = ref('全部')
const article = computed(() => s.news.find((x) => x.id === r.params.id))
const articles = computed(() =>
  s.news.filter((x) => cat.value === '全部' || x.category === cat.value),
)
const sights = [
  {
    id: 'library',
    name: '社区图书室',
    kind: '图书馆',
    address: p.place.street + ' 文化中心一层',
    distance: 380,
    hours: '09:00 – 17:00',
    icon: BookOpen,
  },
  {
    id: 'parking',
    name: '公共停车场',
    kind: '停车场',
    address: p.place.mall + ' 南门',
    distance: 520,
    hours: '全天开放',
    icon: ParkingCircle,
  },
  {
    id: 'bus',
    name: '公园公交站',
    kind: '交通站点',
    address: p.place.park + ' 北门',
    distance: 930,
    hours: '06:00 – 21:00',
    icon: Bus,
  },
  {
    id: 'service',
    name: '便民服务站',
    kind: '服务网点',
    address: p.place.street + ' 17 号',
    distance: 1140,
    hours: '工作日 09:00 – 16:00',
    icon: Building2,
  },
]
const guides = [
  ['借书证怎么办', '到社区图书室咨询办证规则，准备有效证件，阅读借阅期限和还书说明。', 'library'],
  [
    '周边停车怎么找',
    '先在生活地图选择停车场，查看位置和开放时段。到达后以现场标识为准。',
    'parking',
  ],
  ['出门前查交通', '查看周边站点与服务时间，到站后确认方向和站牌。', 'bus'],
  [
    '寻找线下服务网点',
    '在生活地图查看便民服务站，办理前与实际服务网点确认材料和营业时间。',
    'service',
  ],
]
const stops = computed(() =>
  ['walk', 'cafe', 'grill']
    .map((id, i) => ({
      shop: s.shops.find((x) => x.id === id),
      time: ['09:30', '14:00', '18:00'][i],
    }))
    .filter((stop): stop is { shop: NonNullable<typeof stop.shop>; time: string } => !!stop.shop),
)
const selected = ref(String(r.query.spot || 'cafe'))
const locations = computed(() => [...s.shops.map((x) => ({ ...x, kind: x.category })), ...sights])
const point = computed(
  () => locations.value.find((x) => x.id === selected.value) || locations.value[0],
)
watch(
  point,
  (x) => {
    if (x) selected.value = x.id
  },
  { immediate: true },
)
const coords = [
  [29, 27],
  [58, 60],
  [77, 28],
  [46, 76],
  [64, 33],
  [15, 52],
  [84, 72],
  [41, 18],
  [32, 60],
  [66, 82],
  [17, 17],
  [81, 48],
]
function position(i: number) {
  const [x, y] = coords[i] || [10 + ((i * 37) % 80), 10 + ((i * 59) % 80)]
  return { left: x + '%', top: y + '%' }
}
</script>
<template>
  <div class="stack" v-if="path === '/news'">
    <div class="between">
      <h1>{{ p.city }}快讯</h1>
      <RouterLink class="light" to="/subscriptions">管理订阅</RouterLink>
    </div>
    <div class="bar">
      <button
        class="pill"
        v-for="c of ['全部', ...new Set(s.news.map((n) => n.category))]"
        :class="{ active: cat === c }"
        @click="cat = c"
      >
        {{ c }}
      </button>
    </div>
    <RouterLink v-for="item of articles" :to="'/article/' + item.id" class="panel between"
      ><img
        v-if="item.cover"
        :src="item.cover"
        :alt="item.title"
        style="
          width: min(28%, 171px);
          aspect-ratio: 1.65;
          object-fit: cover;
          border-radius: 12px;
        " />
      <div class="list" style="flex: 1">
        <div>
          <span class="badge">{{ item.category }}</span>
        </div>
        <h2>{{ item.title }}</h2>
        <p class="muted">{{ item.subtitle }}</p>
      </div>
      <ArrowRight
    /></RouterLink>
    <p v-if="!articles.length" class="empty">该分类暂无资讯</p>
  </div>
  <template v-else-if="path.startsWith('/article/')">
    <article class="panel stack narrow" v-if="article">
      <div class="between">
        <span class="badge">{{ p.city }} · {{ article.category }}</span
        ><RouterLink to="/news">更多资讯 →</RouterLink>
      </div>
      <h1>{{ article.title }}</h1>
      <h3>{{ article.subtitle }}</h3>
      <img
        v-if="article.cover"
        :src="article.cover"
        :alt="article.title"
        style="width: 100%; max-height: 64vh; object-fit: contain; border-radius: 16px"
      />
      <p class="note-text divider">{{ article.body }}</p>
      <RouterLink class="primary" v-if="article.category === '限时活动'" to="/coupons"
        ><Ticket :size="18" />进入抢券中心</RouterLink
      >
      <RouterLink class="primary" v-else-if="article.category === '周末指南'" to="/explore"
        >查看城市路线</RouterLink
      >
      <RouterLink v-else class="light" to="/subscriptions">订阅城市快讯</RouterLink>
    </article>
    <Missing v-else />
  </template>
  <div class="stack" v-else-if="path === '/services'">
    <h1>便民服务</h1>
    <div class="tiles two">
      <section class="panel stack" v-for="g of guides">
        <h2>{{ g[0] }}</h2>
        <p>{{ g[1] }}</p>
        <RouterLink class="accent" :to="'/map?spot=' + g[2]">查看位置 →</RouterLink>
      </section>
    </div>
    <div class="actions">
      <RouterLink class="light" to="/facilities">附近公共设施</RouterLink
      ><RouterLink class="light" to="/news">本地资讯</RouterLink>
    </div>
  </div>
  <div class="stack" v-else-if="path === '/facilities'">
    <h1>附近公共设施</h1>
    <div class="bar">
      <button
        class="pill"
        v-for="c of ['全部', ...sights.map((x) => x.kind)]"
        :class="{ active: c === cat }"
        @click="cat = c"
      >
        {{ c }}
      </button>
    </div>
    <RouterLink
      v-for="x of sights.filter((x) => cat === '全部' || x.kind === cat)"
      class="panel between"
      :to="'/map?spot=' + x.id"
      ><div class="list">
        <h2><component :is="x.icon" class="accent" /> {{ x.name }}</h2>
        <p>{{ x.address }}</p>
        <small>{{ x.hours }}</small>
      </div>
      <span>{{ distance(x.distance) }} ›</span></RouterLink
    >
  </div>
  <div class="stack" v-else-if="path === '/explore'">
    <div class="between">
      <h1><Footprints /> 漫步{{ p.city }}</h1>
      <RouterLink class="light" to="/map">我的生活地图</RouterLink>
    </div>
    <p class="muted">从公园出发，选一家喜欢的小店歇脚，再一起吃晚饭。</p>
    <div class="tiles">
      <section class="panel stack" v-for="{ shop, time } of stops" :key="shop.id">
        <Photo class="scene" :src="photo(shop.picture)" :alt="shop.name" />
        <div>
          <span class="badge">{{ time }}</span>
        </div>
        <h3>{{ shop.name }}</h3>
        <p>{{ shop.description }}</p>
        <div class="between">
          <button @click="toggle(s.me.favorites, shop.id)" class="ghost">
            {{ s.me.favorites.includes(shop.id) ? '已收藏' : '收藏地点' }}</button><RouterLink
            class="accent"
            :to="'/shop/' + shop.id"
            >查看详情 →</RouterLink
          >
        </div>
      </section>
    </div>
    <p class="empty" v-if="!stops.length">当前路线暂无营业门店</p>
  </div>
  <div class="stack" v-else>
    <div class="between">
      <h1><Compass /> {{ p.city }}生活地图</h1>
    </div>
    <div class="split">
      <div class="map">
        <svg viewBox="0 0 600 400" preserveAspectRatio="none">
          <rect width="600" height="400" fill="#efefdf" />
          <path d="M-10 60Q120 165 240 82T640 100" fill="none" stroke="#9ad3e5" stroke-width="48" />
          <path d="M0 240L175 195L225 302L25 400H0Z M419 131L600 83V270L487 300Z" fill="#a5ce98" />
          <path
            stroke="#fff"
            stroke-width="12"
            fill="none"
            d="M-10 105L220 248L390 190L601 263 M100 0L105 120L273 418M340 -10L270 400M460 0L517 400M0 341L603 307 M0 52L605 5"
          />
        </svg>
        <button
          v-for="(x, i) of locations"
          :aria-label="x.name"
          :class="{ selected: point.id === x.id }"
          @click="selected = x.id"
          :style="position(i)"
        >
          <MapPin :size="18" />{{ i + 1 }}
        </button>
      </div>
      <div class="panel stack">
        <select class="input" aria-label="选择地点" v-model="selected">
          <option v-for="(x, i) in locations" :value="x.id">{{ i + 1 }} · {{ x.name }}</option>
        </select>
        <h2>{{ point.name }}</h2>
        <p>{{ point.address }}</p>
        <small>{{ point.hours }} · {{ distance(point.distance) }}</small>
        <RouterLink v-if="'product' in point" class="primary" :to="'/shop/' + point.id"
          >门店详情</RouterLink
        ><RouterLink v-else class="light" to="/facilities">查看公共设施</RouterLink>
        <h3>收藏的地点</h3>
        <button
          class="line"
          v-for="item in s.shops.filter((x) => s.me.favorites.includes(x.id))"
          @click="selected = item.id"
        >
          <MapPin :size="16" />{{ item.name }}
        </button>
        <p class="muted" v-if="!s.me.favorites.length">收藏门店后可在这里定位</p>
      </div>
    </div>
  </div>
</template>
<style scoped>
.scene {
  height: 190px;
  border-radius: 14px;
  width: 100%;
}
.map {
  border-radius: 20px;
  overflow: hidden;
  position: relative;
  min-height: 410px;
}
.map > svg {
  position: absolute;
  width: 100%;
  height: 100%;
}
.map button {
  display: flex;
  align-items: center;
  justify-content: center;
  position: absolute;
  transform: translate(-50%, -50%);
  gap: 3px;
  background: white;
  box-shadow: 0 2px 10px #0002;
  font-weight: 600;
  padding: 7px;
  border-radius: 18px;
  font-size: 12px;
}
.map button.selected {
  background: var(--accent);
  color: white;
  z-index: 2;
}
.map button:hover {
  z-index: 3;
}
@media (max-width: 600px) {
  .map {
    min-height: 320px;
  }
  .map button {
    padding: 5px;
  }
}
</style>
