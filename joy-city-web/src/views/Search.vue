<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search, ArrowUpRight } from '@lucide/vue'
import { quick } from '../data/shortcuts'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { shopImage } from '../data/city'
import Photo from '../components/Photo.vue'
import { money } from '../lib/date'
import { local } from '../lib/local'
const route = useRoute(),
  router = useRouter(),
  s = useCity(),
  p = useSettings()
const q = ref(''),
  tab = ref('全部'),
  recent = local<string[]>('search-' + p.city, () => [])
watch(
  () => route.query.q,
  (x) => {
    q.value = String(x || '').trim()
    tab.value = '全部'
    if (q.value) recent.value = [q.value, ...recent.value.filter((x) => x !== q.value)].slice(0, 8)
  },
  { immediate: true },
)
function run(value: string) {
  router.replace({ path: '/search', query: { q: value.trim() } })
}
const groups = computed(() => {
  const words = q.value.toLowerCase().trim().split(/\s+/)
  const match = (...text: string[]) => words.every((w) => text.join(' ').toLowerCase().includes(w))
  return [
    {
      kind: '服务',
      list: quick
        .filter(([n]) => match(n))
        .map(([title, url]) => ({ title, url, sub: '', pic: '' })),
    },
    {
      kind: '商家',
      list: s.shops
        .filter((x) => match(x.name, x.category, x.product, x.address))
        .map((x) => ({
          title: x.name,
          url: '/shop/' + x.id,
          sub: x.product + ' · ' + money(x.price),
          pic: shopImage(x),
        })),
    },
    {
      kind: '笔记',
      list: s.notes
        .filter((n) => match(n.author, n.title, n.topic, n.content))
        .map((n) => ({
          title: n.title,
          url: '/note/' + n.id,
          sub: n.author + ' · ' + n.topic,
          pic: n.image,
        })),
    },
    {
      kind: '资讯',
      list: s.news
        .filter((a) => match(a.title, a.category, a.subtitle, a.body))
        .map((a) => ({ title: a.title, url: '/article/' + a.id, sub: a.subtitle, pic: a.cover })),
    },
  ]
})
const shown = computed(() =>
  groups.value.filter((g) => g.list.length && (tab.value === '全部' || g.kind === tab.value)),
)
</script>
<template>
  <div class="results stack">
    <form class="line" @submit.prevent="run(q)">
      <input
        class="input"
        v-model="q"
        type="search"
        aria-label="搜索内容"
        placeholder="搜商家、笔记、资讯和服务"
        maxlength="80"
        autofocus
      /><button class="primary"><Search :size="17" /> 搜索</button>
    </form>
    <div v-if="!q.trim()" class="stack">
      <div v-if="recent.length" class="between">
        <h3>最近搜索</h3>
        <button class="muted" @click="recent = []">清空</button>
      </div>
      <div v-if="recent.length" class="actions">
        <button class="pill" v-for="t of recent" @click="run(t)">{{ t }}</button>
      </div>
      <h3>在{{ p.city }}找什么？</h3>
      <div class="actions">
        <button
          class="pill"
          v-for="t in [p.place.park, p.place.street, '咖啡', '运动场馆', '周末', '抢券']"
          @click="run(t)"
        >
          {{ t }}
        </button>
      </div>
    </div>
    <template v-else>
      <div class="bar">
        <button class="pill" :class="{ active: tab === '全部' }" @click="tab = '全部'">全部</button
        ><button
          class="pill"
          v-for="g of groups"
          :class="{ active: tab === g.kind }"
          @click="tab = g.kind"
        >
          {{ g.kind }} {{ g.list.length }}
        </button>
      </div>
      <section class="panel stack" v-for="g of shown">
        <h2>{{ g.kind }}</h2>
        <RouterLink v-for="x of g.list" class="hit" :key="x.url" :to="x.url"
          ><Photo v-if="x.pic" :src="x.pic" :alt="x.title" />
          <div>
            <h3>{{ x.title }}</h3>
            <p class="muted">{{ x.sub }}</p>
          </div>
          <ArrowUpRight class="accent" :size="18"
        /></RouterLink>
      </section>
      <p v-if="!shown.length" class="empty">
        {{ p.city }}没有找到相关结果 <button class="light" @click="run('')">换个关键词</button>
      </p>
    </template>
  </div>
</template>
<style scoped>
.results {
  max-width: 870px;
  margin: 30px auto;
}
.results form {
  flex-wrap: nowrap;
}
.results form input {
  flex: 1;
  min-width: 0;
}
.hit {
  display: flex;
  align-items: center;
  gap: 15px;
}
.hit img {
  width: 80px;
  height: 68px;
  border-radius: 9px;
}
.hit > div {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}
.hit p {
  font-size: 14px;
  margin-top: 5px;
}
</style>
