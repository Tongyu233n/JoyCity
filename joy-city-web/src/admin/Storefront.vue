<script setup lang="ts">
import { ref, computed } from 'vue'
import { ElSwitch } from 'element-plus'
import { useDesk } from './desk'
import { useCity } from '../stores/city'
import { notify } from '../lib/local'
import { photo } from '../data/city'
import Photo from '../components/Photo.vue'
import { money } from '../lib/date'
const s = useCity(),
  d = useDesk()
const form = ref({ ...d.shop })
const price = ref(form.value.price / 100),
  original = ref(form.value.original / 100)
const fixed = computed(() => ['运动场馆', '景点购票'].includes(d.shop.category))
const covers = {
  coffee: '咖啡',
  lake: '湖畔',
  grill: '烤肉',
  sky: '星空',
  eat: '餐厅',
  forest: '森林',
  bread: '面包',
  live: '演出',
}
function save() {
  const f = form.value
  if (![f.name, f.address, f.hours, f.product, f.description].every((x) => x.trim()))
    return notify('请填写完整门店资料')
  if (f.open && f.address === '待补充') return notify('营业前请补充详细地址')
  if (s.db.shops.some((x) => x.name === f.name && x.id !== f.id)) return notify('该城市已有同名门店')
  const cents = Math.round(price.value * 100),
    base = Math.round(original.value * 100)
  if (cents <= 0 || base < cents || !Number.isSafeInteger(base) || !Number.isSafeInteger(cents))
    return notify('请核对原价和售价')
  if (s.db.groupOpen && s.db.groupShop === f.id && cents < s.db.groupPrice)
    return notify('售价低于拼团价，请先调整拼团规则')
  Object.assign(d.shop, f, { price: cents, original: base })
  d.log('更新门店与套餐 · ' + f.name + (f.open ? ' · 营业中' : ' · 休息中'))
  notify('已保存，用户端同步更新')
}
</script>
<template>
  <form class="stack" @submit.prevent="save">
    <div class="half">
      <section class="panel stack">
        <div class="between">
          <h2>门店资料</h2>
          <div class="line">
            {{ form.open ? '营业中' : '休息中' }}<ElSwitch v-model="form.open" aria-label="门店营业" />
          </div>
        </div>
        <label class="field"
          >门店名称<input class="input" v-model.trim="form.name" required maxlength="50"
        /></label>
        <label class="field"
          >经营分类<select class="input" v-model="form.category" :disabled="fixed">
            <option v-for="c of fixed ? [form.category] : ['美食', '咖啡茶饮', '休闲娱乐']" :key="c">
              {{ c }}
            </option>
          </select></label
        >
        <label class="field"
          >详细地址<input class="input" v-model.trim="form.address" required maxlength="90"
        /></label>
        <label class="field"
          >营业时段<input
            class="input"
            v-model.trim="form.hours"
            required
            maxlength="45"
            :readonly="form.id === 'sport'"
        /></label>
        <label class="field"
          >门店介绍<textarea
            class="input"
            v-model.trim="form.description"
            required
            maxlength="400"
          ></textarea>
        </label>
      </section>
      <section class="panel stack">
        <h2>在售套餐</h2>
        <Photo class="cover" :src="photo(form.picture)" :alt="form.name" />
        <label class="field"
          >门店封面<select class="input" v-model="form.picture">
            <option v-for="(label, id) in covers" :key="id" :value="id">{{ label }}</option>
          </select></label
        >
        <label class="field"
          >商品名称<input class="input" required v-model.trim="form.product" maxlength="50"
        /></label>
        <div class="prices">
          <label class="field"
            >原价（元）<input
              class="input"
              type="number"
              step="0.01"
              required
              min="0.01"
              max="99999"
              v-model.number="original"
          /></label>
          <label class="field"
            >售价（元）<input
              class="input"
              type="number"
              step="0.01"
              required
              min="0.01"
              max="99999"
              v-model.number="price"
          /></label>
        </div>
        <small>每店一个在售套餐。修改价格仅对新订单生效，已下单的金额保持不变。</small>
      </section>
    </div>
    <div class="panel between">
      <span>当前售价 {{ money(d.shop.price) }} · {{ d.shop.open ? '营业中' : '休息中' }}</span>
      <div class="actions">
        <a
          class="ghost"
          v-if="d.shop.open"
          :href="'./#/shop/' + d.shop.id"
          target="_blank"
          rel="noopener"
          >查看门店</a
        ><button class="primary">保存门店</button>
      </div>
    </div>
  </form>
</template>
<style scoped>
.cover {
  object-fit: cover;
  border-radius: 12px;
  width: 100%;
  height: 160px;
}
.prices {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
</style>
