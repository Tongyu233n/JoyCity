<script setup lang="ts">
import { ref, computed, type ObjectDirective } from 'vue'
import { Heart, PenLine, Bookmark, NotebookText } from '@lucide/vue'
import { useRoute } from 'vue-router'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import Photo from '../components/Photo.vue'
const s = useCity(),
  p = useSettings(),
  a = useAuth(),
  route = useRoute()
const tab = ref(route.query.mine ? '我的笔记' : route.query.saved ? '我的收藏' : '推荐')
const order = ref('最新发布')
const notes = computed(() => {
  const list = s.notes.filter((n) => {
    if (tab.value === '我的笔记') return n.owner === a.owner
    if (tab.value === '我的收藏') return s.me.bookmarks.includes(n.id)
    if (tab.value === '关注') return s.me.following.includes(String(n.authorId))
    return tab.value === '推荐' || n.topic === tab.value || (tab.value === '附近' && n.near)
  })
  return order.value === '本周热门'
    ? list
        .filter((n) => p.now - (n.created || 0) < 7 * 86400000)
        .sort((a, b) => (b.comments || 0) + b.likes - (a.comments || 0) - a.likes)
    : list
})
function choose(name: string) {
  if (['关注', '我的笔记', '我的收藏'].includes(name) && !s.requireLogin()) return
  tab.value = tab.value === name ? '推荐' : name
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
</script>
<template>
  <div class="between circle-title">
    <div class="line">
      <h1>悦享圈</h1>
      <span class="muted">{{ p.city }} · 同城笔记</span>
    </div>
    <div class="actions">
      <button class="pill" :class="{ active: tab === '我的笔记' }" @click="choose('我的笔记')">
        <NotebookText :size="16" /> 我的笔记
      </button>
      <button class="pill" :class="{ active: tab === '我的收藏' }" @click="choose('我的收藏')">
        <Bookmark :size="16" /> 我的收藏
      </button>
      <RouterLink class="primary" to="/write"><PenLine :size="16" /> 发笔记</RouterLink>
    </div>
  </div>
  <div class="between filters">
    <div class="bar feed-tabs">
      <button
        v-for="x in ['关注', '推荐', '附近', '美食', '玩乐', '旅行']"
        :class="{ active: tab === x }"
        @click="choose(x)"
      >
        {{ x }}
      </button>
    </div>
    <select class="pill" v-model="order" aria-label="笔记排序">
      <option>最新发布</option>
      <option>本周热门</option>
    </select>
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
        <h3>{{ n.title }}</h3>
        <span class="topic"># {{ n.topic }}</span></RouterLink
      >
      <div class="between">
        <RouterLink :to="'/author/' + n.authorId" class="line"
          ><img v-if="n.avatar" :src="n.avatar" class="avatar" alt="" /><b v-else>{{
            n.author[0]
          }}</b
          >{{ n.author }}</RouterLink
        ><button
          :aria-label="'点赞 ' + n.title"
          @click="s.relate('LIKE', n.id)"
          :class="{ accent: s.me.liked.includes(n.id) }"
        >
          <Heart :size="17" :fill="s.me.liked.includes(n.id) ? 'currentColor' : 'none'" />
          {{ n.likes }}
        </button>
      </div>
    </section>
  </div>

  <div v-if="!notes.length" class="empty">
    {{
      tab === '我的笔记'
        ? '还没发布过笔记'
        : tab === '我的收藏'
          ? '还没有收藏笔记'
          : tab === '关注'
            ? '关注喜欢的作者，就能在这里看到新笔记'
            : '暂时没有匹配的笔记'
    }}
    <RouterLink v-if="tab === '我的笔记'" class="primary" to="/write">写第一篇笔记</RouterLink>
    <button
      v-else
      class="light"
      @click="
        () => {
          tab = '推荐'
          order = '最新发布'
        }
      "
    >
      看看推荐
    </button>
  </div>
</template>
<style scoped>
.circle-title {
  margin-top: 26px;
}
.filters {
  margin-bottom: 8px;
}
.masonry .topic {
  font-size: 12px;
  padding: 0 14px 8px;
  display: inline-block;
  color: var(--deep);
}
.masonry .avatar {
  width: 25px;
  height: 25px;
  border-radius: 50%;
  object-fit: cover;
}
.masonry .line {
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  flex-wrap: nowrap;
  max-width: 76%;
}
.masonry .line b {
  flex-shrink: 0;
}
@media (max-width: 720px) {
  .circle-title .actions {
    font-size: 12px;
    gap: 6px;
  }
  .circle-title .actions > a,
  .circle-title .actions > button {
    padding: 8px 10px;
    font-size: 13px;
  }
  .feed-tabs {
    width: 100%;
  }
  .filters {
    gap: 0;
  }
  .filters select {
    margin-left: auto;
    font-size: 12px;
  }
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
