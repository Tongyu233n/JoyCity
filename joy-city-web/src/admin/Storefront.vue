<script setup lang="ts">
import { ref, watch, computed } from 'vue'
import { Store, CalendarDays } from '@lucide/vue'
import { useDesk, useResource } from './desk'
import { useSettings } from '../stores/settings'
import { request } from '../api/account'
import { check } from './auth'
import { notify } from '../lib/local'
import { dayKey } from '../lib/date'
import { type Shop } from '../data/city'
import ImagePicker from '../components/ImagePicker.vue'
const d = useDesk(),
  p = useSettings()
const path = '/merchant/shops/' + d.shopId
const { data, refresh, error, loading } = useResource<Shop | null>(path, null)
const draft = ref<Shop>(),
  busy = ref(false),
  uploading = ref(false),
  image = ref(''),
  fileId = ref<number | null>()
const from = ref('09:00'),
  to = ref('21:00'),
  price = ref(0),
  original = ref(0)
const day = ref(p.today),
  capacity = ref(0)
const quotas = ref<{ day: string; capacity: number; reserved: number }[]>([])
const fetching = ref(false),
  quotaError = ref('')
const selectedDay = computed(() => quotas.value.find((x) => x.day === day.value))
watch(
  [selectedDay, day, data],
  () => (capacity.value = selectedDay.value?.capacity ?? data.value?.stock ?? 0),
)
async function loadQuotas() {
  if (data.value?.category !== '景点购票') return
  fetching.value = true
  try {
    quotas.value = await request<typeof quotas.value>('GET', path + '/tickets')
    quotaError.value = ''
  } catch (e) {
    quotaError.value = (e as Error).message
  } finally {
    fetching.value = false
  }
}
watch(data, (x) => {
  if (!x) return
  draft.value = { ...x, open: !!x.open, selling: !!x.selling }
  image.value = x.image || ''
  fileId.value = undefined
  ;[from.value, to.value] = x.hours.split(/\s*[–-]\s*/)
  price.value = x.price / 100
  original.value = x.original / 100
  void loadQuotas()
})
const court = computed(() => draft.value?.category === '运动场馆')
const ticket = computed(() => draft.value?.category === '景点购票')
async function save() {
  if (!draft.value || busy.value || uploading.value) return
  busy.value = true
  try {
    const x = draft.value
    await request('PUT', path, {
      name: x.name,
      address: x.address,
      hours: from.value + ' – ' + to.value,
      telephone: x.telephone || '',
      intro: x.intro,
      coverId: fileId.value,
      removeCover: fileId.value === null,
      open: x.open,
      revision: x.revision,
      product: x.product,
      selling: x.selling,
      description: x.description,
      price: Math.round(price.value * 100),
      original: Math.round(original.value * 100),
      stock: x.stock,
      initialStock: data.value?.stock,
    })
    await Promise.all([refresh(), check()])
    notify('门店资料已更新')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    busy.value = false
  }
}
async function quota() {
  if (!draft.value || fetching.value || quotaError.value) return
  fetching.value = true
  try {
    await request('PUT', path + '/tickets', { day: day.value, capacity: capacity.value })
    await loadQuotas()
    notify('已更新 ' + day.value + ' 的接待上限')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    fetching.value = false
  }
}
</script>
<template>
  <div class="stack">
    <div class="panel between" v-if="error">{{ error }} <button @click="refresh">重试</button></div>
    <div class="panel" v-else-if="loading">正在加载门店…</div>
    <div class="between" v-if="draft">
      <p class="muted">
        {{ draft.open ? '门店资料与商品' : '门店尚未公开，勾选对外营业并保存后可在用户端查看。' }}
      </p>
      <button class="ghost" @click="refresh" :disabled="busy || loading || uploading">
        刷新门店
      </button>
    </div>
    <form class="stack" v-if="draft" @submit.prevent="save">
      <div class="columns">
        <section class="panel stack">
          <div class="between">
            <h2><Store :size="19" /> 门店信息</h2>
            <label class="line"><input type="checkbox" v-model="draft.open" /> 对外营业</label>
          </div>
          <ImagePicker
            :src="image"
            label="上传门店照片"
            @pending="uploading = $event"
            @change="
              (id, url) => {
                fileId = id
                image = url
              }
            "
          />
          <label class="field"
            >门店名称<input class="input" required v-model.trim="draft.name" maxlength="90"
          /></label>
          <label class="field"
            >详细地址<input class="input" required v-model.trim="draft.address" maxlength="180"
          /></label>
          <label class="field"
            >门店电话<input class="input" maxlength="32" type="tel" v-model.trim="draft.telephone"
          /></label>
          <div class="line">
            <label class="field"
              >开门时间<input class="input" type="time" v-model="from" required /></label
            ><label class="field"
              >打烊时间<input class="input" type="time" v-model="to" required
            /></label>
          </div>
          <label class="field"
            >门店介绍<textarea class="input" v-model.trim="draft.intro" rows="3" maxlength="600" />
          </label>
        </section>
        <section v-if="!court" class="panel stack">
          <div class="between">
            <h2>{{ ticket ? '门票信息' : '在售套餐' }}</h2>
            <label class="line"><input type="checkbox" v-model="draft.selling" /> 上架销售</label>
          </div>
          <label class="field"
            >商品名称<input class="input" v-model.trim="draft.product" maxlength="90" required
          /></label>
          <label class="field"
            >包含内容与使用须知<textarea
              rows="6"
              maxlength="3000"
              class="input"
              v-model.trim="draft.description"
              required
            />
          </label>
          <label class="field"
            >原价（元）<input
              class="input"
              type="number"
              min="0.01"
              max="100000"
              step="0.01"
              v-model.number="original"
              required
          /></label>
          <label class="field"
            >售价（元）<input
              class="input"
              type="number"
              min="0.01"
              :max="original"
              step="0.01"
              v-model.number="price"
              required
          /></label>
          <label class="field"
            >{{ ticket ? '每日默认接待上限（人）' : '当前可售数量（份）'
            }}<input
              class="input"
              type="number"
              min="0"
              max="1000000"
              v-model.number="draft.stock"
              required
          /></label>
          <p class="muted">
            {{
              ticket
                ? '已有预订的日期可在下方单独调整。'
                : '提交订单后预留库存，取消或退款后自动补回。'
            }}
          </p>
          <button class="primary" :disabled="busy || uploading">保存门店与商品</button>
        </section>
        <section v-else class="panel stack">
          <h2>运动场馆</h2>
          <p>设置营业时间与场馆照片，开场时段和价格在排期中管理。</p>
          <button class="primary" :disabled="busy || uploading">保存门店</button>
          <RouterLink class="light" to="/merchant/slots"
            ><CalendarDays :size="17" />安排场次</RouterLink
          >
        </section>
      </div>
    </form>
    <form v-if="ticket" class="panel stack" @submit.prevent="quota">
      <h2>分日票量</h2>
      <p v-if="quotaError" class="danger">
        {{ quotaError }} <button type="button" @click="loadQuotas">重试</button>
      </p>
      <p v-else-if="fetching" class="muted">正在读取票量…</p>
      <p v-else>
        {{ day }} · 已订 {{ selectedDay?.reserved || 0 }} 人 · 剩余
        {{ Math.max(0, capacity - (selectedDay?.reserved || 0)) }} 张
      </p>
      <div class="actions">
        <label class="field"
          >游玩日期<input
            type="date"
            class="input"
            :min="p.today"
            :max="dayKey(p.now, 29)"
            v-model="day"
            required
        /></label>
        <label class="field"
          >接待上限（含已订）<input
            type="number"
            :min="selectedDay?.reserved || 0"
            max="1000000"
            v-model.number="capacity"
            :disabled="fetching || !!quotaError"
            class="input"
            required
        /></label>
        <button class="light" :disabled="fetching || !!quotaError">保存当日票量</button>
      </div>
    </form>
  </div>
</template>
<style scoped>
.columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: start;
  gap: 16px;
}
.line label {
  flex: 1;
  min-width: 120px;
}
@media (max-width: 820px) {
  .columns {
    grid-template-columns: 1fr;
  }
}
</style>
