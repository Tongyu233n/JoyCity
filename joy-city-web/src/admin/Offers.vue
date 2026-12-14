<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDialog, ElSwitch } from 'element-plus'
import { Plus } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity } from '../stores/city'
import { useDesk } from './desk'
import { key, money, timeLabel } from '../lib/date'
import { notify } from '../lib/local'
import type { Coupon } from '../data/trade'
const d = useDesk(),
  s = useCity(),
  p = useSettings()
const empty = () => ({
  title: '',
  threshold: 50,
  discount: 10,
  stock: 100,
  mode: '普通券',
  cost: 100,
  delay: 0,
})
const form = ref(empty()),
  visible = ref(false)
const rows = computed(() => s.db.coupons.filter((x) => (d.merchant ? d.shop.id === x.shop : !x.shop)))
const groupPrice = ref(
  s.db.groupShop === d.shop.id ? s.db.groupPrice / 100 : Math.round(d.shop.price * 0.8) / 100,
)
const active = ref(s.db.groupShop === d.shop.id && s.db.groupOpen)
const supported = computed(() => d.merchant && !['景点购票', '运动场馆'].includes(d.shop.category))
const other = computed(() =>
  s.db.groupOpen && s.db.groupShop !== d.shop.id
    ? s.db.shops.find((x) => x.id === s.db.groupShop)
    : undefined,
)
function deal() {
  if (other.value && !active.value) return
  const cents = Math.round(groupPrice.value * 100)
  if (cents <= 0 || cents > d.shop.price || !Number.isSafeInteger(cents))
    return notify('请将拼团价设在门店售价以内')
  if (
    other.value &&
    !window.confirm('开团后「' + other.value.name + '」将停止新开团。已提交的订单不受影响。确认切换？')
  )
    return
  s.db.groupPrice = cents
  s.db.groupShop = d.shop.id
  s.db.groupOpen = active.value
  d.log((active.value ? '开启' : '暂停') + '双人团 · ' + money(cents))
  notify('已保存拼团规则')
}
function create() {
  const f = form.value
  const threshold = Math.round(f.threshold * 100),
    discount = Math.round(f.discount * 100)
  if (
    !f.title ||
    threshold < discount ||
    discount <= 0 ||
    !Number.isSafeInteger(threshold) ||
    !Number.isSafeInteger(discount) ||
    !Number.isInteger(f.stock) ||
    f.stock <= 0
  )
    return notify('请核对名称、库存及满减金额')
  const batch: Coupon = {
    id: key(),
    title: f.title,
    threshold,
    discount,
    stock: f.stock,
    shop: d.merchant ? d.shop.id : undefined,
  }
  if (f.mode === '积分券') batch.cost = f.cost
  if (f.mode === '限时券') {
    batch.flash = true
    batch.starts = Date.now() + f.delay * 60000
  }
  s.db.coupons.unshift(batch)
  s.broadcast(
    '新优惠上线',
    f.title + ' · 满 ' + money(threshold) + ' 减 ' + money(discount),
    batch.cost ? '/points' : '/coupons',
    '优惠活动',
  )
  d.log('发布' + f.mode + ' · ' + f.title)
  visible.value = false
  form.value = empty()
  notify('优惠券批次已发布')
}
function toggle(item: Coupon) {
  item.paused = !item.paused
  d.log((item.paused ? '暂停' : '恢复') + '发券 · ' + item.title)
}
function restock(item: Coupon) {
  const input = window.prompt('增加多少张库存？', '20')
  if (input === null) return
  if (!/^\d{1,5}$/.test(input) || Number(input) < 1) return notify('请填写 1 到 99999 的整数')
  item.stock += Number(input)
  d.log('补充库存 ' + input + ' 张 · ' + item.title)
}
</script>
<template>
  <div class="stack">
    <section class="panel stack">
      <div class="toolbar">
        <h2>{{ d.merchant ? '本店专享券' : '全城通用券' }}</h2>
        <button class="primary" @click="visible = true"><Plus :size="16" />新建批次</button>
      </div>
      <p class="muted">每个账号限领一次，七天后到期。暂停批次不影响已经领取的券。</p>
      <div>
        <div class="row between" v-for="c in rows" :key="c.id">
          <div class="list">
            <div class="line">
              <h3>{{ c.title }}</h3>
              <span class="status" :class="{ inactive: c.paused || !c.stock }">{{
                c.paused
                  ? '已暂停'
                  : !c.stock
                    ? '已抢光'
                    : c.starts && c.starts > p.now
                      ? '待开抢'
                      : '可领取'
              }}</span>
            </div>
            <p class="muted">
              满 {{ money(c.threshold) }} 减 {{ money(c.discount) }} · 余 {{ c.stock }} 张 ·
              {{ c.cost ? c.cost + ' 积分' : c.flash ? '限时券' : '普通券' }}
              {{ c.starts ? timeLabel(c.starts) + ' 开始' : '' }}
            </p>
          </div>
          <div class="actions">
            <button @click="restock(c)">补充库存</button
            ><button class="accent" @click="toggle(c)">{{ c.paused ? '恢复发放' : '暂停发放' }}</button>
          </div>
        </div>
        <p class="empty" v-if="!rows.length">暂无批次</p>
      </div>
    </section>
    <form v-if="supported" class="panel stack" @submit.prevent="deal">
      <div class="between">
        <h2>双人拼团</h2>
        <div class="line">开启拼团 <ElSwitch v-model="active" aria-label="开启拼团" /></div>
      </div>
      <p class="muted">
        每座城市同时开放一个拼团套餐。当前{{
          other ? '由「' + other.name + '」提供' : s.db.groupOpen ? '由本店提供' : '暂无拼团'
        }}。开团后 30 分钟内未成团自动模拟退款。
      </p>
      <div class="toolbar">
        <label class="field"
          >拼团价（元）· 门店价 {{ money(d.shop.price)
          }}<input
            type="number"
            class="input"
            v-model.number="groupPrice"
            min="0.01"
            :max="d.shop.price / 100"
            step="0.01"
            required
        /></label>
        <button class="primary" :disabled="!!other && !active">保存拼团规则</button>
      </div>
    </form>
    <ElDialog v-model="visible" title="新建优惠券批次" width="505px" align-center destroy-on-close>
      <form class="stack" @submit.prevent="create">
        <label class="field"
          >优惠券名称<input class="input" v-model.trim="form.title" required maxlength="35"
        /></label>
        <label class="field"
          >发放形式<select class="input" v-model="form.mode">
            <option v-for="x of ['普通券', '限时券', '积分券']" :key="x">{{ x }}</option>
          </select></label
        >
        <div class="pair">
          <label class="field"
            >用券门槛（元）<input
              type="number"
              class="input"
              min="0.01"
              max="99999"
              step="0.01"
              v-model.number="form.threshold"
              required
          /></label>
          <label class="field"
            >减免（元）<input
              type="number"
              class="input"
              min="0.01"
              :max="form.threshold"
              step="0.01"
              v-model.number="form.discount"
              required
          /></label>
        </div>
        <label class="field"
          >库存<input
            type="number"
            class="input"
            min="1"
            max="99999"
            v-model.number="form.stock"
            required
        /></label>
        <label class="field" v-if="form.mode === '积分券'"
          >兑换积分<input
            type="number"
            class="input"
            min="1"
            max="99999"
            v-model.number="form.cost"
            required
        /></label>
        <label class="field" v-if="form.mode === '限时券'"
          >延迟开抢（分钟）<input
            type="number"
            class="input"
            min="0"
            max="43200"
            v-model.number="form.delay"
            required
        /></label>
        <div class="actions">
          <button type="button" class="ghost" @click="visible = false">取消</button
          ><button class="primary">发布批次</button>
        </div>
      </form>
    </ElDialog>
  </div>
</template>
<style scoped>
.pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
</style>
