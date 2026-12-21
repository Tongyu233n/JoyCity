<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import {
  Sun,
  Snowflake,
  Search,
  Plus,
  ChevronDown,
  House,
  Compass,
  MessageCircle,
  CircleUserRound,
  Bell,
  ArrowLeft,
  Menu,
  X,
} from '@lucide/vue'
import { useSettings, cities, type City } from './stores/settings'
import { useAuth } from './stores/auth'
import { useVenue } from './stores/venue'
import { useCity } from './stores/city'
import { toast } from './lib/local'
import Brand from './components/Brand.vue'
const settings = useSettings(),
  auth = useAuth(),
  store = useCity()
const route = useRoute(),
  router = useRouter()
const query = ref(''),
  drawer = ref(false)
const links = [
  ['首页', '/'],
  ['附近商家', '/shops'],
  ['场馆预约', '/venues'],
  ['悦享圈', '/circle'],
  ['城市资讯', '/news'],
]
const venue = useVenue()
const unread = computed(() => venue.unread > 0 || store.me.inbox.some((n) => !n.read))
function search() {
  router.push({ path: '/search', query: query.value.trim() ? { q: query.value.trim() } : {} })
}
function choose(event: Event) {
  settings.city = (event.target as HTMLSelectElement).value as City
  if (!['/', '/venues'].includes(route.path)) router.push('/')
}
watch(
  () => route.fullPath,
  () => {
    query.value = String(route.query.q ?? '')
    drawer.value = false
  },
  { immediate: true },
)
watch(
  () => auth.owner,
  (x) => {
    if (x === 'guest' && route.path !== '/login') void router.replace('/me')
  },
)
function back() {
  const previous = router.options.history.state.back
  if (previous) router.back()
  else router.push('/')
}
</script>
<template>
  <header class="site">
    <div class="wrap nav">
      <RouterLink to="/" aria-label="悦享同城首页"><Brand /></RouterLink>
      <label class="city-switch"
        >{{ settings.city }}<ChevronDown :size="14" /><select
          aria-label="选择城市"
          :value="settings.city"
          @change="choose"
        >
          <option v-for="c of cities" :key="c">{{ c }}</option>
        </select></label
      >
      <nav class="wide-links">
        <RouterLink v-for="[label, path] of links" :key="path" :to="path">{{ label }}</RouterLink>
      </nav>
      <form class="top-search" @submit.prevent="search">
        <button aria-label="搜索"><Search :size="17" /></button
        ><input
          v-model="query"
          type="search"
          placeholder="搜商家、笔记、资讯"
          aria-label="全站搜索"
          maxlength="80"
        />
      </form>
      <div class="nav-tools">
        <RouterLink class="mobile-icon" to="/search" aria-label="搜索"
          ><Search :size="20"
        /></RouterLink>
        <RouterLink to="/messages" class="desktop-icon" aria-label="消息中心" title="消息中心"
          ><Bell :size="20" /><i v-if="unread" /><span>消息中心</span></RouterLink
        >
        <RouterLink to="/me" class="desktop-icon" aria-label="个人中心" title="个人中心"
          ><CircleUserRound :size="21" /><span>个人中心</span></RouterLink
        >
        <RouterLink to="/write" class="primary write"><Plus :size="17" />发笔记</RouterLink>
        <button
          class="theme"
          @click="settings.ice = !settings.ice"
          :aria-label="settings.ice ? '切换暖橙主题' : '切换冰雪主题'"
        >
          <component :is="settings.ice ? Sun : Snowflake" :size="17" /><span>{{
            settings.ice ? '暖橙' : '冰雪'
          }}</span>
        </button>
        <button
          class="mobile-icon"
          aria-label="更多导航"
          :aria-expanded="drawer"
          @click="drawer = !drawer"
        >
          <component :is="drawer ? X : Menu" :size="22" />
        </button>
      </div>
    </div>
    <nav v-if="drawer" class="drawer wrap" @click="drawer = false">
      <RouterLink v-for="[label, path] of links" :key="path" :to="path">{{
        label
      }}</RouterLink><RouterLink to="/orders">我的订单</RouterLink
      ><RouterLink to="/subscriptions">生活订阅</RouterLink
      ><RouterLink to="/points">积分商城</RouterLink>
    </nav>
  </header>
  <main class="wrap">
    <div class="crumb" v-if="!['/', '/circle', '/search'].includes(route.path)">
      <button @click="back"><ArrowLeft :size="16" />返回</button><span>/</span>{{ route.name }}
    </div>
    <div class="panel between" role="alert" v-if="store.error || store.personalError">
      {{ store.error || store.personalError }}
      <button class="light" @click="store.reload()">重新加载</button>
    </div>
    <div
      class="empty"
      v-if="
        (store.loading || store.personalPending || auth.pending) &&
        !['/', '/login', '/venues'].includes(route.path)
      "
    >
      正在加载…
    </div>
    <RouterView
      v-else
      :key="settings.city + (route.path === '/search' ? route.path : route.fullPath)"
    />
  </main>
  <footer class="wrap site-footer">
    <span>悦享同城 · {{ settings.city }}</span>
    <div>
      <RouterLink to="/map">生活地图</RouterLink
      ><RouterLink to="/subscriptions">生活订阅</RouterLink
      ><RouterLink to="/messages">消息中心</RouterLink>
    </div>
  </footer>
  <nav class="bottom">
    <RouterLink to="/"><House />首页</RouterLink
    ><RouterLink to="/circle"><Compass />悦享圈</RouterLink
    ><RouterLink class="publish" to="/write" aria-label="发笔记"><Plus /></RouterLink
    ><RouterLink to="/messages"><MessageCircle /><i v-if="unread" />消息</RouterLink
    ><RouterLink to="/me"><CircleUserRound />我的</RouterLink>
  </nav>
  <Transition
    ><div v-if="toast" role="status" class="toast">{{ toast }}</div></Transition
  >
</template>
<style scoped>
.site {
  background: white;
  border-bottom: 1px solid var(--line);
  position: sticky;
  top: 0;
  z-index: 25;
}
.nav,
.wide-links,
.nav-tools,
.desktop-icon,
.theme,
.top-search,
.city-switch,
.mobile-icon,
.crumb,
.crumb button,
.site-footer,
.site-footer div {
  display: flex;
  align-items: center;
}
.nav {
  height: 72px;
  gap: clamp(14px, 1.6vw, 26px);
  white-space: nowrap;
}
.city-switch {
  gap: 3px;
  position: relative;
  cursor: pointer;
}
.city-switch select {
  position: absolute;
  inset: 0;
  opacity: 0;
  width: 100%;
  cursor: pointer;
}
.city-switch:focus-within {
  outline: 2px solid var(--accent);
}
.wide-links {
  height: 100%;
  gap: clamp(15px, 1.9vw, 34px);
}
.wide-links a {
  line-height: 72px;
  position: relative;
  font-size: 15px;
}
.wide-links .router-link-exact-active {
  font-weight: 700;
}
.wide-links .router-link-exact-active:after {
  content: '';
  position: absolute;
  left: 8%;
  right: 8%;
  height: 3px;
  background: var(--accent);
  bottom: 10px;
  border-radius: 8px;
}
.nav .router-link-exact-active,
.bottom .router-link-exact-active {
  color: var(--accent);
}
.top-search {
  min-width: 150px;
  max-width: 285px;
  flex: 1;
  background: var(--base);
  border: 1px solid var(--line);
  border-radius: 40px;
  padding: 0 13px;
  gap: 8px;
  margin-left: auto;
}
.top-search input {
  height: 38px;
  background: none;
  border: none;
  outline: none;
  min-width: 0;
  width: 100%;
  font-size: 13px;
}
.top-search:focus-within {
  border-color: var(--accent);
}
.top-search button {
  color: var(--muted);
  display: grid;
}
.nav-tools {
  gap: 18px;
  margin-left: auto;
}
.desktop-icon {
  gap: 5px;
  position: relative;
}
i {
  position: absolute;
  left: 13px;
  top: -1px;
  background: #ff4b42;
  width: 8px;
  height: 8px;
  border: 1px solid white;
  border-radius: 50%;
}
.nav .write {
  color: white;
  font-size: 14px;
  padding: 9px 15px;
}
.theme {
  gap: 5px;
  background: var(--soft);
  color: var(--deep);
  border-radius: 30px;
  padding: 9px 13px;
}
.mobile-icon,
.bottom,
.drawer {
  display: none;
}
.crumb {
  height: 62px;
  gap: 12px;
  color: var(--muted);
  font-size: 14px;
}
.crumb button {
  gap: 5px;
  color: var(--ink);
}
.site-footer {
  border-top: 1px solid var(--line);
  margin-top: 42px;
  justify-content: space-between;
  padding: 22px 0 45px;
  gap: 16px;
  font-size: 13px;
  color: var(--muted);
  flex-wrap: wrap;
}
.site-footer div {
  gap: 18px;
}
@media (max-width: 1340px) {
  .desktop-icon span {
    display: none;
  }
  .nav-tools {
    gap: 15px;
  }
}
@media (max-width: 1090px) {
  .wide-links a:nth-child(2),
  .wide-links a:nth-child(5) {
    display: none;
  }
  .nav-tools {
    gap: 12px;
  }
  .nav {
    gap: 14px;
  }
  .theme span {
    display: none;
  }
}
@media (max-width: 875px) {
  .wide-links {
    display: none;
  }
  .mobile-icon {
    display: flex;
  }
  .drawer {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    text-align: center;
    gap: 16px 4px;
    padding: 14px 0 22px;
    font-size: 14px;
  }
  .nav-tools .mobile-icon:first-child {
    display: none;
  }
}
@media (max-width: 720px) {
  .nav {
    height: 60px;
  }
  .nav-tools .mobile-icon:first-child {
    display: flex;
  }
  .nav-tools {
    gap: 16px;
  }
  .top-search,
  .desktop-icon,
  .nav .write {
    display: none;
  }
  .bottom {
    display: flex;
    position: fixed;
    bottom: 0;
    left: 0;
    right: 0;
    background: white;
    align-items: center;
    z-index: 22;
    padding: 7px 0 calc(7px + env(safe-area-inset-bottom));
    box-shadow: 0 -2px 17px #1e3a5010;
  }
  .bottom a {
    display: grid;
    justify-items: center;
    gap: 3px;
    flex: 1;
    position: relative;
    font-size: 11px;
  }
  .bottom svg {
    width: 21px;
    height: 21px;
  }
  .bottom i {
    left: 58%;
  }
  .bottom .publish svg {
    background: var(--accent);
    color: white;
    width: 45px;
    height: 36px;
    border-radius: 14px;
    padding: 6px;
  }
  .site-footer {
    padding-bottom: 100px;
  }
  .theme {
    padding: 8px;
  }
  .crumb {
    height: 49px;
  }
  .city-switch {
    font-size: 13px;
  }
  .nav {
    gap: 10px;
  }
}
@media (max-width: 360px) {
  .nav-tools {
    gap: 10px;
  }
}
</style>
