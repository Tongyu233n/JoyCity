<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import {
  Bus,
  ParkingCircle,
  BookOpen,
  Building2,
  MapPin,
  Accessibility,
  PlugZap,
  Baby,
  Toilet,
  Search,
  ArrowUpRight,
} from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { amap } from '../lib/places'
const p = useSettings(),
  r = useRoute()
const around = ref(String(r.query.around || p.place.street)),
  custom = ref('')
const services = [
  ['公共厕所', Toilet, '公共卫生间'],
  ['无障碍设施', Accessibility, '无障碍卫生间'],
  ['停车场', ParkingCircle, '停车场入口'],
  ['充电桩', PlugZap, '汽车充电站'],
  ['公交站', Bus, '公交站'],
  ['母婴室', Baby, '母婴室'],
  ['图书馆', BookOpen, '图书馆'],
  ['政务大厅', Building2, '政务服务中心'],
] as const
const type = ref(String(r.query.kind || services[0][2]))
const keyword = computed(() =>
  [around.value, custom.value || type.value].filter(Boolean).join(' 附近 '),
)
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1>{{ p.city }} · 查找公共设施</h1>
      <RouterLink to="/services" class="light">办事服务</RouterLink>
    </div>
    <section class="panel stack">
      <label class="field"
        >查找哪个地点附近的设施？<input
          class="input"
          v-model.trim="around"
          maxlength="100"
          placeholder="输入地址、地铁站或商场名称"
      /></label>
      <div class="actions">
        <button
          class="pill"
          v-for="a of [p.place.street, p.place.mall, p.place.park, p.place.spot, p.place.landmark]"
          :class="{ active: around === a }"
          @click="around = a"
        >
          {{ a }}
        </button>
      </div>
      <div class="facility-grid">
        <button
          v-for="[label, icon, k] of services"
          :key="k"
          @click="
            () => {
              type = k
              custom = ''
            }
          "
          :class="{ selected: type === k && !custom }"
        >
          <component :is="icon" :size="24" />{{ label }}
        </button>
      </div>
      <label class="field"
        >其他设施<input
          class="input"
          v-model.trim="custom"
          maxlength="50"
          placeholder="例如地铁无障碍电梯、快递柜"
      /></label>
      <div class="between divider">
        <h3 class="line"><MapPin :size="18" class="accent" />{{ keyword }}</h3>
        <div class="actions">
          <a
            class="ghost"
            :href="amap(p.city, keyword, 'list')"
            rel="noopener noreferrer"
            target="_blank"
            ><Search :size="16" /> 查看附近列表</a
          >
          <a class="primary" :href="amap(p.city, keyword)" rel="noopener noreferrer" target="_blank"
            >在高德地图查看 <ArrowUpRight :size="16"
          /></a>
        </div>
      </div>
    </section>
  </div>
</template>
<style scoped>
.facility-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.facility-grid button {
  display: grid;
  justify-items: center;
  gap: 10px;
  border: 1px solid var(--line);
  border-radius: 14px;
  padding: 24px 0;
}
.facility-grid .selected {
  background: var(--soft);
  color: var(--deep);
  border-color: var(--accent);
  font-weight: 700;
}
@media (max-width: 620px) {
  .facility-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 8px;
  }
  .facility-grid button {
    padding: 15px;
  }
}
</style>
