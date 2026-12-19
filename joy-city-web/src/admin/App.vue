<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowUpRight, Menu, X, ChevronDown, MapPin } from '@lucide/vue'
import { useDesk } from './desk'
import { sections } from './sections'
import { useSettings, cities } from '../stores/settings'
import { useCity } from '../stores/city'
import { toast } from '../lib/local'
import Brand from '../components/Brand.vue'

const p = useSettings(),
  s = useCity(),
  d = useDesk(),
  r = useRoute()
const drawer = ref(false)
const tabs = computed(() => sections.filter((tab) => tab.path.startsWith('/merchant') === d.merchant))
watch(
  () => r.fullPath,
  () => (drawer.value = false),
)
</script>
<template>
  <div class="workspace">
    <header class="desk-header">
      <button
        class="toggle-menu"
        aria-label="切换侧栏"
        @click="drawer = !drawer"
        :aria-expanded="drawer"
      >
        <component :is="drawer ? X : Menu" :size="20" />
      </button>
      <a href="./" title="返回悦享同城"><Brand /></a>
      <nav>
        <RouterLink to="/" :class="{ chosen: !d.merchant }">平台管理</RouterLink
        ><RouterLink to="/merchant" :class="{ chosen: d.merchant }">商家经营</RouterLink>
      </nav>
      <div class="head-tools">
        <label class="line"
          ><MapPin :size="16" />{{ p.city }}<ChevronDown :size="14" /><select
            aria-label="管理城市"
            v-model="p.city"
          >
            <option v-for="c of cities" :key="c">{{ c }}</option>
          </select></label
        >
        <a href="./" class="line" target="_blank" rel="noopener">用户端 <ArrowUpRight :size="16" /></a>
      </div>
    </header>
    <button v-if="drawer" class="curtain" aria-label="收起侧栏" @click="drawer = false" />
    <aside :class="{ shown: drawer }">
      <div class="desk-tag">{{ d.merchant ? '商家工作台' : '城市运营工作台' }}</div>
      <RouterLink v-for="t of tabs" :key="t.path" :to="t.path" @click="drawer = false"
        ><component :is="t.icon" :size="18" />{{ t.label
        }}<b v-if="t.path === '/applications' && s.db.merchants.some((x) => x.status === '待审核')"
      /></RouterLink>
      <a v-if="d.merchant" href="./#/venue-desk"><ArrowUpRight :size="18" /> 在线场馆工作台</a>
      <div class="aside-end">JoyCity · 本地演示<br />角色切换仅用于预览</div>
    </aside>
    <main class="desk-main">
      <div class="between desk-title">
        <div>
          <h1>{{ r.meta.label }}</h1>
          <p class="muted">{{ p.city }} · 演示数据仅在本浏览器内同步</p>
        </div>
        <select
          v-if="d.merchant && r.path !== '/merchant/slots'"
          class="input store-filter"
          :value="d.shop.id"
          @change="d.shopId = ($event.target as HTMLSelectElement).value"
          aria-label="当前门店"
        >
          <option v-for="x of s.db.shops" :key="x.id" :value="x.id">
            {{ x.name }}{{ x.open ? '' : '（休息中）' }}
          </option>
        </select>
        <span class="muted" v-else>{{ p.today }}</span>
      </div>
      <RouterView :key="p.city + r.path + (d.merchant ? d.shop.id : '')" />
    </main>
  </div>
  <Transition
    ><div v-if="toast" class="toast" role="status">{{ toast }}</div></Transition
  >
</template>
