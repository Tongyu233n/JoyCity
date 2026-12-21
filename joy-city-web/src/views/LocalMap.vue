<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import { MapPin, ArrowUpRight, Heart, CalendarPlus, Search } from '@lucide/vue'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { shopImage, openNow } from '../data/city'
import { amap } from '../lib/places'
import Photo from '../components/Photo.vue'
const p = useSettings(),
  s = useCity(),
  r = useRoute()
const filter = ref('全部地点'),
  query = ref(''),
  selected = ref(String(r.query.spot || ''))
const spots = computed(() =>
  s.shops.filter((x) => {
    if (filter.value === '我的收藏' && !s.me.favorites.includes(x.id)) return false
    if (filter.value === '行程地点' && !s.itinerary.some((i) => i.shop === x.id)) return false
    if (filter.value === '营业中' && !openNow(x, p.now)) return false
    return (x.name + x.address + x.category).includes(query.value)
  }),
)
const point = computed(() => spots.value.find((x) => x.id === selected.value) || spots.value[0])
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1>{{ p.city }}生活地图</h1>
      <RouterLink class="light" to="/explore">我的行程 →</RouterLink>
    </div>
    <div class="bar">
      <button
        class="pill"
        v-for="label of ['全部地点', '我的收藏', '行程地点', '营业中']"
        :class="{ active: filter === label }"
        @click="filter = label"
      >
        {{ label }}
      </button>
    </div>
    <div class="locations">
      <section class="panel stack">
        <label class="line"
          ><Search :size="17" /><input
            class="input"
            aria-label="查找地点"
            placeholder="店名、街道或类别"
            v-model.trim="query"
        /></label>
        <div class="place-list">
          <button
            v-for="x of spots"
            :key="x.id"
            :class="{ chosen: point.id === x.id }"
            @click="selected = x.id"
          >
            <MapPin :size="17" /><span
              ><b>{{ x.name }}</b
              ><small>{{ x.address }}</small></span
            >
          </button>
          <div v-if="!spots.length" class="empty">
            没有匹配的地点
            <button
              @click="
                () => {
                  filter = '全部地点'
                  query = ''
                }
              "
              class="light"
            >
              查看全部
            </button>
          </div>
        </div>
      </section>
      <section v-if="point" class="panel stack">
        <div class="cover">
          <Photo :src="shopImage(point)" :alt="point.name" priority />
          <div>
            <span>{{ p.city }} · {{ point.category }}</span>
            <h2>{{ point.name }}</h2>
          </div>
        </div>
        <div class="between">
          <div class="list">
            <h3>{{ point.address }}</h3>
            <p class="muted">
              {{ openNow(point, p.now) ? '营业中' : '休息中' }} · {{ point.hours }}
            </p>
          </div>
          <button class="ghost" @click="s.relate('SHOP', point.id)">
            <Heart :size="16" :fill="s.me.favorites.includes(point.id) ? 'currentColor' : 'none'" />
            {{ s.me.favorites.includes(point.id) ? '已收藏' : '收藏' }}
          </button>
        </div>
        <div class="actions">
          <a
            class="primary"
            target="_blank"
            rel="noopener noreferrer"
            :href="amap(p.city, point.address + ' ' + point.name)"
            >在高德地图查看 <ArrowUpRight :size="16"
          /></a>
          <RouterLink class="light" :to="'/explore?shop=' + point.id"
            ><CalendarPlus :size="16" />加入行程</RouterLink
          >
          <RouterLink class="ghost" :to="'/shop/' + point.id">门店详情</RouterLink>
        </div>
        <h3 class="divider">到达后找什么？</h3>
        <div class="actions">
          <RouterLink
            v-for="t of ['停车场入口', '公交站', '公共卫生间', '汽车充电站']"
            :to="{ path: '/facilities', query: { around: point.address, kind: t } }"
            class="pill"
            >{{ t }}</RouterLink
          >
        </div>
      </section>
    </div>
  </div>
</template>
<style scoped>
.locations {
  display: grid;
  grid-template-columns: minmax(280px, 33%) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}
.place-list {
  max-height: 520px;
  overflow: auto;
}
.place-list button {
  display: flex;
  text-align: left;
  gap: 10px;
  align-items: center;
  width: 100%;
  border-radius: 12px;
  padding: 13px;
}
.place-list .chosen {
  background: var(--soft);
  color: var(--deep);
}
.place-list small {
  display: block;
  margin-top: 4px;
}
.line .input {
  flex: 1;
}
.cover {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  border-radius: 14px;
}
.cover img {
  width: 100%;
  height: clamp(210px, 22vw, 330px);
}
.cover div {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  color: white;
  background: linear-gradient(transparent, #16100bea);
  padding: 45px 20px 20px;
}
.cover h2 {
  color: white;
  margin-top: 5px;
}
@media (max-width: 780px) {
  .locations {
    grid-template-columns: 1fr;
    gap: 12px;
  }
  .place-list {
    max-height: 160px;
  }
}
</style>
