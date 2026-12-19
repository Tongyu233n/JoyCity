<script setup lang="ts">
import { ref, computed, watch, type ObjectDirective } from 'vue'
import { useCity, toggle } from '../stores/city'
import { useSettings } from '../stores/settings'
import { useRouter, useRoute } from 'vue-router'
import Photo from '../components/Photo.vue'

const s = useCity()
const p = useSettings()
const r = useRoute()
const router = useRouter()
const path = r.path

import CourtArt from '../components/CourtArt.vue'
import { ArrowRight, CirclePlay } from '@lucide/vue'
import Hero from '../components/Hero.vue'
import {
  Heart,
  Soup,
  Coffee,
  ShoppingBag,
  Volleyball,
  TicketPercent,
  Users,
  Gift,
  Ticket,
  Newspaper,
  HandHeart,
  Landmark,
  Compass,
  Map,
  BellRing,
  WalletCards,
  CalendarCheck,
} from '@lucide/vue'
const quick = [
  ['附近美食', '/shops?category=美食', Soup],
  ['咖啡茶饮', '/shops?category=咖啡茶饮', Coffee],
  ['团购套餐', '/packages', ShoppingBag],
  ['运动场馆', '/venues', Volleyball],
  ['限时抢券', '/coupons', TicketPercent],
  ['好友拼团', '/groups', Users],
  ['积分商城', '/points', Gift],
  ['景点购票', '/tickets', Ticket],
  ['城市资讯', '/news', Newspaper],
  ['便民服务', '/services', HandHeart],
  ['公共设施', '/facilities', Landmark],
  ['城市探索', '/explore', Compass],
  ['生活地图', '/map', Map],
  ['生活订阅', '/subscriptions', BellRing],
  ['生活账单', '/bills', WalletCards],
  ['我的预约', '/bookings', CalendarCheck],
] as const
const tab = ref('推荐'),
  q = computed(() => String(r.query.q || '').trim()),
  search = ref(q.value)
watch(q, (value) => {
  search.value = value
  tab.value = '推荐'
})
const page = ref(0),
  shortcuts = ref<HTMLElement>()
function slide(i: number) {
  const el = shortcuts.value
  if (el) el.scrollTo({ left: i * el.clientWidth, behavior: 'smooth' })
}
function scrolled() {
  const el = shortcuts.value
  if (el) page.value = el.scrollLeft > el.clientWidth / 2 ? 1 : 0
}
// Keep DOM and keyboard order identical to the feed's sort order while packing uneven covers.
const cells = new ResizeObserver((entries) => {
  for (const { target } of entries) {
    const item = target as HTMLElement
    const size = Math.ceil(
      (item.getBoundingClientRect().height + parseFloat(getComputedStyle(item).marginBottom)) / 4,
    )
    item.style.gridRowEnd = 'span ' + Math.max(1, size)
  }
})
const vMeasure: ObjectDirective<HTMLElement> = {
  mounted: (el) => cells.observe(el),
  unmounted: (el) => cells.unobserve(el),
}
const notes = computed(() =>
  s.notes.filter(
    (n) =>
      [n.title, n.author, n.content].join('').includes(q.value) &&
      (tab.value === '推荐' ||
        n.topic === tab.value ||
        (tab.value === '关注' && s.me.following.includes(n.author)) ||
        (tab.value === '附近' && n.near)),
  ),
)
const matches = computed(() =>
  [
    ...s.shops.map((x) => ({ title: x.name + ' · ' + x.product, url: '/shop/' + x.id })),
    ...s.news.map((x) => ({ title: x.title + ' · ' + x.subtitle, url: '/article/' + x.id })),
  ].filter((x) => x.title.includes(q.value)),
)
</script>
<template>
  <template v-if="path === '/'"
    ><Hero />
    <section class="quick panel" aria-label="快捷服务">
      <div ref="shortcuts" class="pages" @scroll.passive="scrolled">
        <div v-for="j in [0, 1]" :key="j" class="quick-grid">
          <RouterLink
            v-for="([label, url, icon], i) in quick.slice(j * 8, j * 8 + 8)"
            :key="label"
            :to="url"
            :style="{
              '--tone': [
                '#ea5928',
                '#a36a34',
                '#df4167',
                '#238c74',
                '#ff602c',
                '#5a75d8',
                '#ea9138',
                '#477fd4',
              ][(i + j * 2) % 8],
            }"
            ><span><component :is="icon" :size="24" /></span>{{ label }}</RouterLink
          >
        </div>
      </div>
      <div class="pages-control">
        <button
          v-for="i in [0, 1]"
          :aria-pressed="page === i"
          :key="i"
          :aria-label="'快捷服务第' + (i + 1) + '页'"
          @click="slide(i)"
        >
          <span />
        </button>
      </div>
    </section>
    <section class="sport-strip">
      <CourtArt />
      <div>
        <h3>场地满了？试试候补</h3>
        <span>退订自动顺延，轮到你再支付</span>
      </div>
      <div class="actions">
        <RouterLink class="demo-link" to="/relay"><CirclePlay :size="18" /> 三人抢场演示</RouterLink>
        <RouterLink class="primary" to="/venues">去订场 <ArrowRight :size="16" /></RouterLink>
      </div>
    </section>
  </template>
  <div class="heading" v-else-if="path === '/circle'">
    <h1>悦享圈</h1>
    <RouterLink class="light" to="/write">＋ 分享{{ p.city }}生活</RouterLink>
  </div>
  <div v-else class="panel stack">
    <form class="line" @submit.prevent="router.replace({ path: '/search', query: { q: search } })">
      <input
        class="input"
        v-model="search"
        placeholder="搜商家、笔记、资讯"
        style="flex: 1"
        aria-label="搜索内容"
        maxlength="80"
      /><button class="primary">搜索</button>
    </form>
    <div class="actions">
      <RouterLink class="pill result" v-for="m in matches" :key="m.url" :to="m.url">{{
        m.title
      }}</RouterLink>
    </div>
  </div>
  <div class="bar feed-tabs">
    <button
      v-for="x in ['关注', '推荐', '附近', '美食', '玩乐', '旅行']"
      :class="{ active: tab === x }"
      @click="tab = x"
    >
      {{ x }}
    </button>
  </div>
  <div class="masonry">
    <section v-measure v-for="n in notes" :key="n.id">
      <RouterLink :to="'/note/' + n.id"
        ><Photo
          :priority="notes.indexOf(n) < 4"
          :src="n.image"
          :alt="n.title"
          :style="{ aspectRatio: '306/' + n.height }"
        />
        <h3>{{ n.title }}</h3></RouterLink
      >
      <div class="between">
        <RouterLink :to="'/author/' + encodeURIComponent(n.author)" class="line"
          ><b>{{ n.author[0] }}</b
          >{{ n.author }}</RouterLink
        ><button
          :aria-label="'点赞 ' + n.title"
          @click="toggle(s.me.liked, n.id)"
          :class="{ accent: s.me.liked.includes(n.id) }"
        >
          <Heart :size="17" :fill="s.me.liked.includes(n.id) ? 'currentColor' : 'none'" />
          {{ n.likes + Number(s.me.liked.includes(n.id)) }}
        </button>
      </div>
    </section>
  </div>
  <div class="empty" v-if="!notes.length">
    暂无匹配的笔记<RouterLink to="/circle" @click="tab = '推荐'">看看推荐</RouterLink>
  </div>
</template>
<style scoped>
.sport-strip {
  display: flex;
  align-items: center;
  background: linear-gradient(110deg, #14403b, #216657);
  color: white;
  gap: 20px;
  border-radius: 18px;
  margin-top: 16px;
  padding: 0 26px 0 14px;
}
.sport-strip > svg {
  width: 164px;
  height: 80px;
}
.sport-strip span {
  font-size: 13px;
  color: #cee9df;
}
.sport-strip .actions {
  margin-left: auto;
  gap: 22px;
}
.demo-link {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
}
.demo-link:hover {
  color: #ffe4a0;
}
@media (max-width: 800px) {
  .sport-strip > svg {
    display: none;
  }
  .sport-strip {
    padding: 15px 18px;
  }
  .sport-strip .actions {
    gap: 12px;
  }
}
@media (max-width: 580px) {
  .sport-strip {
    gap: 5px;
    padding: 13px;
  }
  .sport-strip h3 {
    font-size: 14px;
  }
  .sport-strip span {
    font-size: 11px;
  }
  .sport-strip .primary {
    display: none;
  }
  .demo-link {
    font-size: 12px;
    gap: 4px;
    white-space: nowrap;
  }
}
.result {
  max-width: 100%;
  white-space: normal;
  overflow-wrap: anywhere;
}
.quick {
  padding: 18px 6px;
}
.pages {
  display: grid;
  gap: 18px;
}
.quick-grid {
  display: grid;
  grid-template-columns: repeat(8, minmax(0, 1fr));
}
.pages-control {
  display: none;
}
.quick a {
  display: grid;
  justify-items: center;
  gap: 5px;
  font-size: 14px;
}
.quick span {
  color: var(--tone);
  background: color-mix(in srgb, var(--tone) 11%, white);
  border-radius: 15px;
  display: grid;
  place-items: center;
  width: 44px;
  height: 42px;
  transition: transform 0.2s;
}
.quick a:hover span {
  transform: translateY(-3px);
}
.feed-tabs {
  gap: 35px;
  margin: 19px 0 15px;
  font-size: 17px;
  height: 52px;
}
.feed-tabs button {
  position: relative;
  padding-bottom: 7px;
}
.feed-tabs .active {
  font-size: 21px;
  font-weight: 800;
}
.feed-tabs .active:after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 7%;
  width: 86%;
  border-radius: 6px;
  height: 5px;
  background: var(--accent);
}
.masonry {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  grid-auto-rows: 4px;
  align-items: start;
  column-gap: 18px;
}
.masonry section {
  break-inside: avoid;
  background: white;
  border-radius: 16px;
  overflow: hidden;
  margin-bottom: 18px;
  box-shadow: var(--shadow);
  border: 1px solid var(--line);
}
.masonry :deep(img),
.masonry :deep(.missing) {
  width: 100%;
  transition: 0.3s;
}
.masonry section:hover img {
  filter: brightness(0.95);
}
.masonry h3 {
  padding: 13px 14px 9px;
  font-size: 16px;
  line-height: 1.55;
}
.masonry .between {
  padding: 3px 14px 15px;
  color: var(--muted);
  font-size: 13px;
}
.masonry b {
  border-radius: 50%;
  background: var(--soft);
  color: var(--deep);
  width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
}
.masonry .line {
  gap: 7px;
}
.heading,
.panel.stack {
  margin-top: 24px;
}
@media (max-width: 1020px) {
  .masonry {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 720px) {
  .masonry {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    column-gap: 9px;
  }
  .masonry section {
    margin-bottom: 10px;
  }
  .quick {
    padding: 14px 0 3px;
  }
  .pages {
    display: flex;
    gap: 0;
    overflow-x: auto;
    scroll-snap-type: x mandatory;
    scrollbar-width: none;
  }
  .quick-grid {
    flex: 0 0 100%;
    scroll-snap-align: start;
    grid-template-columns: repeat(4, 1fr);
    row-gap: 14px;
  }
  .pages-control {
    display: flex;
    justify-content: center;
  }
  .pages-control button {
    padding: 11px 3px;
  }
  .pages-control button span {
    display: block;
    height: 4px;
    width: 16px;
    background: var(--line);
    border-radius: 6px;
  }
  .pages-control [aria-pressed='true'] span {
    background: var(--accent);
  }
  .quick a {
    font-size: 12px;
  }
  .quick span {
    width: 37px;
    height: 37px;
  }
  .quick svg {
    width: 21px;
  }
  .feed-tabs {
    gap: 0;
    justify-content: space-between;
    font-size: 15px;
    margin: 9px 0;
  }
  .masonry h3 {
    font-size: 14px;
    padding: 9px;
  }
  .masonry .between {
    padding: 0 8px 10px;
    gap: 4px;
    font-size: 11px;
  }
  .masonry b {
    width: 20px;
    height: 20px;
  }
}
</style>
