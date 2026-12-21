<script setup lang="ts">
import { ref, computed } from 'vue'
import {
  TrainFront,
  WalletCards,
  MessagesSquare,
  MapPin,
  ParkingCircle,
  Library,
  ArrowUpRight,
  Search,
  Building2,
  CalendarClock,
} from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
const p = useSettings(),
  s = useCity(),
  q = ref('')
const resources = [
  {
    title: '社保与就业',
    info: '查询个人社保权益、就业服务和电子社保卡',
    icon: WalletCards,
    source: '全国人社政务服务平台',
    url: 'https://www.12333.gov.cn/',
  },
  {
    title: '铁路出行',
    info: '车次查询、正晚点和遗失物品查找',
    icon: TrainFront,
    source: '中国铁路 12306',
    url: 'https://www.12306.cn/index/',
  },
  {
    title: '消费维权',
    info: '提交消费投诉，查询办理进度',
    icon: MessagesSquare,
    source: '全国 12315 平台',
    url: 'https://www.12315.cn/',
  },
  {
    title: '政务服务',
    info: '查找办事指南和线上办理入口',
    icon: Building2,
    source: '国家政务服务平台',
    url: 'https://gjzwfw.www.gov.cn/',
  },
]
const around = [
  { title: '在哪里停车', desc: '按目的地找停车场入口', icon: ParkingCircle, kind: '停车场入口' },
  { title: '去图书馆', desc: '查找附近图书馆与路线', icon: Library, kind: '图书馆' },
  { title: '去办事大厅', desc: '查找街道和政务服务网点', icon: MapPin, kind: '政务服务中心' },
]
const filtered = computed(() =>
  resources.filter((x) => (x.title + x.info + x.source).includes(q.value)),
)
const news = computed(() =>
  s.news.filter((x) => ['政策公告', '民生通知', '交通出行'].includes(x.category)).slice(0, 4),
)
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1>{{ p.city }} · 便民服务</h1>
      <RouterLink class="light" to="/subscriptions">订阅本地快讯 →</RouterLink>
    </div>
    <section class="panel stack" v-if="news.length">
      <h2>出门前留意</h2>
      <RouterLink v-for="x of news" class="between" :to="'/article/' + x.id"
        ><span
          ><b class="badge">{{ x.category }}</b> {{ x.title }}</span
        ><span>查看通知 →</span></RouterLink
      >
    </section>
    <h2>附近办事</h2>
    <div class="tiles">
      <RouterLink
        class="panel list"
        v-for="x of around"
        :to="{ path: '/facilities', query: { kind: x.kind } }"
      >
        <component class="accent" :is="x.icon" :size="25" />
        <h3>{{ x.title }}</h3>
        <p class="muted">{{ x.desc }} →</p>
      </RouterLink>
    </div>
    <div class="between">
      <h2>在线办理</h2>
      <label class="line"
        ><Search :size="17" /><input
          class="input"
          aria-label="搜索办事服务"
          placeholder="搜索社保、车次、投诉"
          v-model.trim="q"
      /></label>
    </div>
    <div class="tiles two">
      <a
        class="panel stack"
        v-for="x of filtered"
        :key="x.title"
        :href="x.url"
        target="_blank"
        rel="noopener noreferrer"
      >
        <div class="line">
          <component class="accent" :is="x.icon" :size="22" />
          <h2>{{ x.title }}</h2>
        </div>
        <p>{{ x.info }}</p>
        <span class="accent">{{ x.source }} <ArrowUpRight :size="16" /></span>
      </a>
    </div>
    <p v-if="!filtered.length" class="empty">
      没有找到这项服务 <button class="accent" @click="q = ''">清空搜索</button>
    </p>
    <RouterLink class="panel between" to="/explore"
      ><h3 class="line"><CalendarClock class="accent" /> 把办事地点附近的行程一起排好</h3>
      安排行程 →</RouterLink
    >
  </div>
</template>
<style scoped>
.input {
  width: min(260px, 75vw);
}
.panel:hover {
  border-color: var(--accent);
}
</style>
