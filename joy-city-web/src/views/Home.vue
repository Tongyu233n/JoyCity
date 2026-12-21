<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { ArrowRight, ChevronRight, MapPin, Star, CalendarClock } from '@lucide/vue'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { distance, shopImage, shopPath, openNow, type Shop } from '../data/city'
import { quick } from '../data/shortcuts'
import { money, dayKey, dayLabel } from '../lib/date'
import { catalog, schedule, clock, type Slot } from '../api/venue'
import Hero from '../components/Hero.vue'
import Photo from '../components/Photo.vue'

const s = useCity(),
  p = useSettings(),
  tab = ref('推荐')
const picks = computed(() =>
  s.shops
    .filter((shop) => {
      if (tab.value === '正在营业') return openNow(shop, p.now)
      if (tab.value === '50 元以内')
        return shop.price > 0 && shop.price <= 5000 && shop.category !== '运动场馆'
      if (tab.value === '能拼团') return !!shop.groupPrice && shop.selling
      if (tab.value === '周末出游') return ['景点购票', '休闲娱乐'].includes(shop.category)
      return true
    })
    .sort((a, b) => score(b) - score(a))
    .slice(0, 8),
)
function score(shop: Shop) {
  const saved = Number(s.me.favorites.includes(shop.id)) * 2
  const interest = s.shops.filter(
    (x) => x.category === shop.category && s.me.history.includes(x.id),
  ).length
  return (
    saved +
    Number(openNow(shop, p.now)) +
    interest * 0.5 +
    shop.rating -
    (shop.distance || 0) / 8000
  )
}
const next = ref<{ name: string; day: string; shop: number; free: Slot[] }>()
let alive = true
async function freeCourts() {
  if (document.hidden) return
  try {
    const data = await catalog(p.city)
    const venue = data.venues[0]
    if (!venue) return
    for (const offset of [0, 1]) {
      const day = dayKey(Date.parse(data.now), offset)
      const result = await schedule(venue.id, day)
      const free = result.slots
        .filter((x) => x.state === 'FREE')
        .sort((a, b) => a.start.localeCompare(b.start))
      if (free.length && alive) {
        next.value = {
          day,
          name: venue.name,
          shop: venue.id,
          free: free
            .filter((x, i, all) => all.findIndex((v) => v.start === x.start) === i)
            .slice(0, 4),
        }
        return
      }
    }
    next.value = undefined
  } catch {
    next.value = undefined
  }
}
const timer = setInterval(freeCourts, 30000)
watch(
  () => p.city,
  () => {
    next.value = undefined
    void freeCourts()
  },
  { immediate: true },
)
onUnmounted(() => {
  alive = false
  clearInterval(timer)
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
</script>
<template>
  <Hero />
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

  <section v-if="next" class="court-strip panel" aria-label="近期空场">
    <div class="line">
      <CalendarClock class="accent" :size="21" /><strong
        >{{ next.day === p.today ? '今天' : dayLabel(next.day) }}有空场</strong
      ><span class="muted">{{ next.name }}</span>
    </div>
    <div class="slots">
      <RouterLink
        v-for="x in next.free"
        :key="x.id"
        :to="{ path: '/venues', query: { shop: next.shop, day: next.day, slot: x.id } }"
        >{{ clock(x.start) }} <b>{{ money(x.price) }}</b></RouterLink
      >
    </div>
    <RouterLink class="line more" to="/venues">更多场次 <ChevronRight :size="15" /></RouterLink>
  </section>
  <section class="recommend">
    <div class="between">
      <div class="line">
        <h2>同城推荐</h2>
        <span class="muted">{{ p.city }}</span>
      </div>
      <RouterLink class="line more" to="/shops">全部商家 <ArrowRight :size="16" /></RouterLink>
    </div>
    <div class="bar">
      <button
        v-for="t of ['推荐', '正在营业', '50 元以内', '能拼团', '周末出游']"
        :class="{ active: t === tab }"
        class="pill"
        @click="tab = t"
      >
        {{ t }}
      </button>
    </div>
    <div class="nearby">
      <article v-for="(x, i) of picks" :key="x.id">
        <RouterLink :to="'/shop/' + x.id" class="photo-link">
          <Photo :src="shopImage(x)" :alt="x.name" :priority="i < 4" />
          <span>{{ x.category }}</span>
        </RouterLink>
        <div class="info">
          <RouterLink class="between" :to="'/shop/' + x.id"
            ><h3>{{ x.name }}</h3>
            <strong v-if="x.rating" class="accent"
              ><Star :size="14" fill="currentColor" /> {{ x.rating }}</strong
            ></RouterLink
          >
          <p class="muted">
            <MapPin :size="14" />{{ x.address }}
            {{ x.distance ? ' · ' + distance(x.distance) : '' }}
          </p>
          <p>{{ x.product }}</p>
          <div class="between">
            <b class="price" v-if="x.price"
              >{{ money(tab === '能拼团' && x.groupPrice ? x.groupPrice : x.price)
              }}<small v-if="x.category === '运动场馆'"> 起</small></b
            >
            <RouterLink class="light" :to="tab === '能拼团' ? '/groups?shop=' + x.id : shopPath(x)"
              >{{
                x.category === '运动场馆'
                  ? '选场'
                  : tab === '能拼团'
                    ? '去拼团'
                    : x.category === '景点购票'
                      ? '看余票'
                      : '看套餐'
              }}
              <ChevronRight :size="14"
            /></RouterLink>
          </div>
        </div>
      </article>
    </div>
    <p v-if="!picks.length" class="empty">
      当前筛选下暂无商家 <button class="accent" @click="tab = '推荐'">查看推荐</button>
    </p>
  </section>
</template>
<style scoped>
.court-strip {
  margin: 16px 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px 16px;
  flex-wrap: wrap;
  padding: 15px 22px;
}
.court-strip strong,
.recommend h2 {
  font-weight: 800;
}
.slots {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
.slots a {
  padding: 8px 13px;
  color: var(--ink);
  background: var(--soft);
  border-radius: 10px;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}
.slots b {
  color: var(--deep);
  margin-left: 4px;
}
.more {
  color: var(--muted);
  font-size: 14px;
}
.recommend {
  margin: 25px 0;
}
.recommend .bar {
  margin: 14px 0 18px;
}
.nearby {
  display: grid;
  gap: 18px;
  grid-template-columns: repeat(4, minmax(0, 1fr));
}
.nearby article {
  background: white;
  border-radius: 18px;
  overflow: hidden;
  box-shadow: var(--shadow);
}
.photo-link {
  display: block;
  position: relative;
}
.photo-link img {
  aspect-ratio: 1.56;
  width: 100%;
}
.photo-link span {
  position: absolute;
  top: 12px;
  left: 12px;
  background: #20180e99;
  color: white;
  border-radius: 8px;
  font-size: 12px;
  backdrop-filter: blur(8px);
  padding: 5px 9px;
}
.info {
  padding: 16px;
  display: grid;
  gap: 10px;
  min-width: 0;
}
.info strong {
  white-space: nowrap;
  font-size: 14px;
}
.info p,
.info h3 {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  min-width: 0;
}
.info p {
  font-size: 14px;
}
.info .price {
  font-size: 20px;
}
.info .light {
  padding: 7px 12px;
  font-size: 13px;
}
.info .between {
  flex-wrap: nowrap;
}
@media (max-width: 1030px) {
  .nearby {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .slots {
    order: 3;
    width: 100%;
  }
}
@media (max-width: 720px) {
  .nearby {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }
  .info {
    padding: 10px;
    gap: 7px;
  }
  .info h3 {
    font-size: 15px;
  }
  .info p,
  .info strong,
  .info .light {
    font-size: 12px;
  }
  .info .price {
    font-size: 16px;
  }
  .info .light {
    padding: 6px 8px;
  }
  .info .between {
    gap: 4px;
  }
  .court-strip {
    padding: 12px;
    font-size: 14px;
  }
  .court-strip .muted {
    font-size: 12px;
  }
  .slots {
    flex-wrap: nowrap;
    overflow: auto;
    gap: 7px;
  }
  .slots a {
    padding: 8px;
    white-space: nowrap;
    font-size: 12px;
  }
  .more {
    font-size: 12px;
  }
  .photo-link img {
    aspect-ratio: 1.24;
  }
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
@media (max-width: 720px) {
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
}
</style>
