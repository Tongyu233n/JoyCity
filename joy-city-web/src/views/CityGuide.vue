<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowRight, Ticket } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
import { request } from '../api/account'
import type { Article } from '../data/city'
import Missing from './Missing.vue'
const s = useCity(),
  p = useSettings(),
  r = useRoute(),
  path = r.path
const cat = ref('全部'),
  direct = ref<Article>(),
  busy = ref(!!r.params.id)
const article = computed(() => s.news.find((n) => n.id === r.params.id) || direct.value)
onMounted(async () => {
  if (!r.params.id) return
  try {
    if (!article.value)
      direct.value = await request<Article>('GET', '/news/' + r.params.id, undefined, false)
  } catch {
    direct.value = undefined
  } finally {
    busy.value = false
  }
})
const articles = computed(() =>
  s.news.filter((n) => cat.value === '全部' || n.category === cat.value),
)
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
        <span class="badge">{{ article.city || p.city }} · {{ article.category }}</span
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
      <RouterLink v-else-if="article.category === '街区指南'" class="light" to="/map"
        >打开生活地图</RouterLink
      ><RouterLink v-else class="light" to="/subscriptions">订阅城市快讯</RouterLink>
    </article>
    <p class="empty" v-else-if="busy">正在加载资讯…</p>
    <div class="empty" v-else>
      这条资讯已下线 <RouterLink class="light" to="/news">查看最新资讯</RouterLink>
    </div>
  </template>
  <Missing v-else />
</template>
