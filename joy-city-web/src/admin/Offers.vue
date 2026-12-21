<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElDialog } from 'element-plus'
import { Plus, Users, RefreshCw } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useDesk, useResource } from './desk'
import { request } from '../api/account'
import { notify } from '../lib/local'
import { money, timeLabel } from '../lib/date'
import type { Coupon } from '../data/trade'
import type { Shop } from '../data/city'
const p = useSettings(),
  d = useDesk()
const { data, refresh, error } = useResource<
  (Coupon & { ends: number; claimed: number; until: string })[]
>('/staff/coupons' + d.query, [])
const visible = ref(false),
  busy = ref(false)
const fresh = () => ({
  title: '',
  mode: '普通券',
  threshold: 50,
  discount: 10,
  stock: 100,
  days: 7,
  cost: 50,
  starts: '',
})
const form = ref(fresh())
const group =
  d.merchant && d.shop?.category !== '景点购票'
    ? useResource<Shop | null>('/merchant/shops/' + d.shopId, null)
    : null
const active = ref(false),
  amount = ref(0),
  minutes = ref(30)
if (group)
  watch(group.data, (s) => {
    if (s) {
      active.value = !!s.groupPrice
      amount.value = (s.groupPrice || Math.round(s.price * 0.8)) / 100
      minutes.value = s.groupMinutes || 30
    }
  })
async function deal() {
  if (!group || busy.value) return
  busy.value = true
  try {
    await request('PUT', '/merchant/shops/' + d.shopId + '/deal', {
      active: active.value,
      price: active.value ? Math.round(amount.value * 100) : null,
      minutes: minutes.value,
    })
    await group.refresh()
    notify('拼团规则已更新')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    busy.value = false
  }
}
async function issue() {
  if (busy.value) return
  const x = form.value
  busy.value = true
  try {
    await request('POST', '/staff/coupons', {
      city: p.city,
      shop: d.merchant ? Number(d.shopId) : null,
      title: x.title,
      threshold: Math.round(x.threshold * 100),
      discount: Math.round(x.discount * 100),
      stock: x.stock,
      cost: x.mode === '积分兑换' ? x.cost : null,
      flash: x.mode === '限时抢券',
      starts: x.starts ? new Date(x.starts + ':00+08:00').toISOString() : null,
      days: x.days,
    })
    visible.value = false
    await refresh()
    notify('优惠券已发布')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    busy.value = false
  }
}
async function toggle(x: Coupon) {
  try {
    await request('PUT', '/staff/coupons/' + x.id + '?paused=' + !x.paused)
    await refresh()
    notify(x.paused ? '已恢复发放' : '已暂停发放')
  } catch (e) {
    notify((e as Error).message)
  }
}
</script>
<template>
  <div class="stack">
    <form class="panel stack" v-if="group?.data.value" @submit.prevent="deal">
      <div class="between">
        <h2><Users :size="18" /> 双人拼团</h2>
        <label class="line"><input type="checkbox" v-model="active" /> 允许开团</label>
      </div>
      <p>
        {{ group.data.value.product || '请先上架套餐' }} · 单人价
        {{ money(group.data.value.price) }}
      </p>
      <div class="actions">
        <label class="field"
          >拼团价（元 / 人）<input
            type="number"
            class="input"
            v-model.number="amount"
            :disabled="!active"
            required
            min="0.01"
            :max="(group.data.value.price - 1) / 100"
            step=".01"
        /></label>
        <label class="field"
          >成团时限（分钟）<input
            class="input"
            type="number"
            min="5"
            max="1440"
            v-model.number="minutes"
            required
        /></label>
        <button class="light" :disabled="busy">保存拼团规则</button>
      </div>
    </form>
    <section class="panel stack">
      <div class="between">
        <h2>{{ d.merchant ? '门店优惠券' : '全城通用券' }}</h2>
        <div class="actions">
          <button class="ghost" @click="refresh"><RefreshCw :size="15" /> 刷新</button
          ><button
            class="primary"
            @click="
              () => {
                form = fresh()
                visible = true
              }
            "
          >
            <Plus :size="16" />新建优惠券
          </button>
        </div>
      </div>
      <div v-for="c of data" :key="c.id" class="row between">
        <div class="list">
          <div class="line">
            <h3>{{ c.title }}</h3>
            <span class="badge">{{
              c.ends <= p.now
                ? '已结束'
                : c.paused
                  ? '已暂停'
                  : c.starts! > p.now
                    ? '待开抢'
                    : '发放中'
            }}</span>
          </div>
          <p>
            满 {{ money(c.threshold) }} 减 {{ money(c.discount) }} · 已领 {{ c.claimed }} 张 · 余
            {{ c.stock }} 张 <span v-if="c.cost"> · {{ c.cost }} 积分</span>
          </p>
          <small
            >{{ timeLabel(c.starts!) }} 至 {{ timeLabel(c.ends) }} · 有效期至 {{ c.until }}</small
          >
        </div>
        <button class="ghost" v-if="c.ends > p.now" @click="toggle(c)">
          {{ c.paused ? '恢复发放' : '暂停发放' }}
        </button>
      </div>
      <div class="empty" v-if="!data.length">{{ error || '还没有发布优惠券' }}</div>
    </section>
    <ElDialog v-model="visible" title="新建优惠券" width="min(566px,94vw)" align-center>
      <form class="stack" @submit.prevent="issue">
        <label class="field"
          >优惠券名称<input class="input" required maxlength="80" v-model.trim="form.title"
        /></label>
        <label class="field"
          >发放方式<select class="input" v-model="form.mode">
            <option>普通券</option>
            <option>限时抢券</option>
            <option v-if="!d.merchant">积分兑换</option>
          </select></label
        >
        <div class="form-grid">
          <label class="field"
            >使用门槛（元）<input
              class="input"
              type="number"
              min=".01"
              step=".01"
              max="100000"
              v-model.number="form.threshold"
              required
          /></label>
          <label class="field"
            >抵扣金额（元）<input
              class="input"
              type="number"
              min=".01"
              step=".01"
              :max="form.threshold"
              v-model.number="form.discount"
              required
          /></label>
          <label class="field"
            >数量（张）<input
              class="input"
              type="number"
              min="1"
              max="1000000"
              v-model.number="form.stock"
              required
          /></label>
          <label class="field"
            >开放领取（天）<input
              class="input"
              type="number"
              min="1"
              max="90"
              v-model.number="form.days"
              required
          /></label>
        </div>
        <label class="field" v-if="form.mode === '积分兑换'"
          >所需积分<input
            type="number"
            min="1"
            max="100000"
            class="input"
            required
            v-model.number="form.cost"
        /></label>
        <label class="field"
          >开始时间（北京时间）<input
            type="datetime-local"
            class="input"
            v-model="form.starts"
            :required="form.mode === '限时抢券'"
        /></label>
        <small
          >{{
            form.mode === '限时抢券' ? '用户可提前订阅开抢提醒。' : '不填开始时间会立即发放。'
          }}每人限领 1 张，领取结束后 7 天内可使用。</small
        >
        <button class="primary" :disabled="busy">发布优惠券</button>
      </form>
    </ElDialog>
  </div>
</template>
<style scoped>
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.form-grid label {
  min-width: 0;
}
</style>
