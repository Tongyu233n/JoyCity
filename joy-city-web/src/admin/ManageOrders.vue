<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import { TicketCheck } from '@lucide/vue'
import { useCity } from '../stores/city'
import { useDesk } from './desk'
import { money, timeLabel } from '../lib/date'
import { slotLabel } from '../data/trade'
import { notify } from '../lib/local'
const d = useDesk(),
  s = useCity(),
  r = useRoute()
const q = ref(String(r.query.q || '')),
  filter = ref('全部'),
  code = ref(''),
  current = ref(''),
  show = ref(false)
const list = computed(() =>
  d.orders.filter(
    (o) =>
      (filter.value === '全部' || o.status === filter.value) &&
      (o.title + o.shopName + o.id).toLowerCase().includes(q.value.toLowerCase()),
  ),
)
const active = computed(() => d.orders.find((x) => x.id === current.value))
function inspect(id: string) {
  current.value = id
  show.value = true
}
function verify() {
  const item = d.orders.find((o) => o.code === code.value.toUpperCase())
  if (!item) return notify('核销码不匹配，请核对当前门店和凭证')
  if (item.status !== '待核销') return notify('订单状态为' + item.status + '，无法核销')
  inspect(item.id)
}
function finish(refund: boolean) {
  const order = active.value
  if (!d.merchant || !order) return
  if (refund) {
    if (
      !['待核销', '拼团中'].includes(order.status) ||
      !window.confirm('确认退款 ' + money(order.amount) + '？')
    )
      return
  } else if (order.status !== '待核销' || order.code !== code.value.toUpperCase())
    return notify('请输入该订单的核销码')
  s.update(order, refund ? '已退款' : '已完成')
  d.log((refund ? '订单退款' : '核销订单') + ' · ' + order.title + ' · ' + order.id)
  show.value = false
  code.value = ''
}
</script>
<template>
  <div class="stack">
    <form v-if="d.merchant" class="panel stack" @submit.prevent="verify">
      <div class="line">
        <TicketCheck class="accent" :size="20" />
        <h2>到店核销</h2>
      </div>
      <div class="line">
        <input
          class="input"
          style="max-width: 360px"
          v-model.trim="code"
          placeholder="输入用户出示的 10 位核销码"
          aria-label="核销码"
          maxlength="10"
          required
        /><button class="primary" :disabled="!code">查验核销码</button>
      </div>
    </form>
    <section class="panel stack">
      <div class="toolbar">
        <input
          class="input"
          v-model.trim="q"
          placeholder="按订单号、商品或门店搜索"
          aria-label="搜索订单"
        />
        <div class="actions">
          <small>{{ list.length }} 笔</small>
          <select class="input" aria-label="订单状态" v-model="filter">
            <option
              v-for="x of ['全部', '待支付', '拼团中', '待核销', '已完成', '已退款', '已取消']"
              :key="x"
            >
              {{ x }}
            </option>
          </select>
        </div>
      </div>
      <div v-if="list.length" class="data-box">
        <table>
          <thead>
            <tr>
              <th style="width: 35%">商品 / 门店</th>
              <th>下单时间</th>
              <th>金额</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o of list" :key="o.id">
              <td>
                {{ o.title }}<small>{{ o.shopName }}</small>
              </td>
              <td>{{ timeLabel(o.created) }}</td>
              <td>{{ money(o.amount) }}</td>
              <td>{{ o.status }}</td>
              <td><button class="accent" @click="inspect(o.id)">查看详情</button></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="empty" v-else>
        暂无相关订单<button
          class="light"
          v-if="q || filter !== '全部'"
          @click="
            () => {
              q = ''
              filter = '全部'
            }
          "
        >
          清除筛选
        </button>
      </div>
    </section>
    <ElDialog v-model="show" title="订单详情" width="500px" align-center>
      <div v-if="active" class="stack">
        <div class="between">
          <h3>{{ active.title }}</h3>
          <span class="badge">{{ active.status }}</span>
        </div>
        <p>{{ active.shopName }} · {{ money(active.amount) }} {{ active.group }}</p>
        <p v-if="active.day">{{ active.day }} {{ active.slot ? slotLabel(active.slot) : '' }}</p>
        <small>订单号 {{ active.id }}</small>
        <div
          v-for="[label, t] of [
            ['下单', active.created],
            ['支付', active.paid],
            ['退款', active.refund],
            ['核销', active.used],
          ]"
          :key="String(label)"
        >
          <span v-if="t">{{ label }} · {{ timeLabel(Number(t)) }}</span>
        </div>
        <div class="actions" v-if="d.merchant">
          <button
            v-if="['拼团中', '待核销'].includes(active.status)"
            class="ghost"
            @click="finish(true)"
          >
            退款
          </button>
          <button
            v-if="active.status === '待核销' && active.code === code.toUpperCase()"
            @click="finish(false)"
            class="primary"
          >
            确认核销
          </button>
          <button v-else-if="active.status === '待核销'" class="light" @click="show = false">
            返回输入核销码
          </button>
        </div>
      </div>
      <p v-else>未找到该订单</p>
    </ElDialog>
  </div>
</template>
