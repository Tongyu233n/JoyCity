<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Menu, X, ChevronDown, MapPin } from '@lucide/vue'
import { useRoute, useRouter } from 'vue-router'
import { useDesk } from './desk'
import { sections } from './sections'
import { useSettings, cities } from '../stores/settings'
import { toast } from '../lib/local'
import Brand from '../components/Brand.vue'
import { employee, merchantPortal, signOut } from './auth'

const p = useSettings(),
  r = useRoute(),
  router = useRouter()
const d = useDesk()
const drawer = ref(false)
const tabs = computed(() =>
  sections.filter((tab) => {
    if (tab.path.startsWith('/merchant') !== merchantPortal) return false
    if (!merchantPortal) return true
    const venue = d.shop?.category === '运动场馆'
    if (tab.path === '/merchant/slots') return venue
    if (tab.path === '/merchant/orders' || tab.path === '/merchant/offers') return !venue
    return true
  }),
)
watch([() => d.shopId, () => r.path], () => {
  if (
    merchantPortal &&
    d.shop &&
    r.path.startsWith('/merchant') &&
    !tabs.value.some((t) => t.path === r.path)
  )
    void router.replace('/merchant')
})
const choices = computed(() =>
  merchantPortal ? [...new Set(employee.value?.shops.map((x) => x.city) ?? [])] : cities,
)
const shops = computed(() => employee.value?.shops.filter((s) => s.city === p.city) || [])
watch(
  choices,
  (places) => {
    if (places.length && !places.includes(p.city)) p.city = places[0] as typeof p.city
  },
  { immediate: true },
)
watch(
  shops,
  (x) => {
    if (x.length && !x.some((v) => String(v.id) === d.shopId)) d.shopId = String(x[0].id)
  },
  { immediate: true },
)
watch(
  () => r.fullPath,
  () => (drawer.value = false),
)
async function logout() {
  await signOut()
  await router.replace('/login')
}
</script>
<template>
  <RouterView v-if="r.meta.guest" />
  <div class="workspace" v-else-if="employee">
    <header class="desk-header">
      <button
        class="toggle-menu"
        aria-label="切换侧栏"
        @click="drawer = !drawer"
        :aria-expanded="drawer"
      >
        <component :is="drawer ? X : Menu" :size="20" />
      </button>
      <Brand /><strong class="portal-label">{{ merchantPortal ? '商家经营' : '平台管理' }}</strong>
      <div class="head-tools">
        <label class="line"
          ><MapPin :size="16" />{{ p.city }}<ChevronDown :size="14" />
          <select aria-label="管理城市" v-model="p.city">
            <option v-for="c of choices" :key="c">{{ c }}</option>
          </select>
        </label>
        <span class="staff-name">{{ employee.nickname }}</span>
        <button class="ghost" @click="logout">退出登录</button>
      </div>
    </header>
    <button v-if="drawer" class="curtain" aria-label="收起侧栏" @click="drawer = false" />
    <aside :class="{ shown: drawer }">
      <div class="desk-tag">{{ merchantPortal ? '商家工作台' : '城市运营工作台' }}</div>
      <RouterLink v-for="t of tabs" :key="t.path" :to="t.path"
        ><component :is="t.icon" :size="18" />{{ t.label }}</RouterLink
      >
    </aside>
    <main class="desk-main">
      <div class="between desk-title">
        <div>
          <h1>{{ r.meta.label }}</h1>
          <p class="muted">{{ p.city }}</p>
        </div>
        <select
          v-if="merchantPortal && shops.length"
          class="input store-filter"
          v-model="d.shopId"
          aria-label="当前门店"
        >
          <option v-for="x of shops" :key="x.id" :value="String(x.id)">{{ x.name }}</option>
        </select>
        <span class="muted" v-else>{{ p.today }}</span>
      </div>
      <RouterView
        v-if="!merchantPortal || d.shop"
        :key="p.city + r.path + (merchantPortal ? d.shopId : '')"
      />
    </main>
  </div>
  <Transition
    ><div v-if="toast" class="toast" role="status">{{ toast }}</div></Transition
  >
</template>
