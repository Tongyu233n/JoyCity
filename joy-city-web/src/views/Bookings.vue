<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { Copy, Bell, Ticket, Hourglass, RefreshCw } from '@lucide/vue'
import { useVenue } from '../stores/venue'
import { useAuth } from '../stores/auth'
import { useSettings } from '../stores/settings'
import { venueApi, when, clock, statusText, orderLink, type Booking } from '../api/venue'
import { money, countdown } from '../lib/date'
import { notify } from '../lib/local'
const v = useVenue(),
  p = useSettings(),
  a = useAuth(),
  route = useRoute()
const target = Number(route.query.order)
const busy = ref(false),
  filter = ref('全部'),
  error = ref('')
const now = computed(() => p.now + v.offset)
const remaining = (o: Booking) => Date.parse(o.expires) - now.value
const items = computed(() =>
  (v.data?.orders || [])
    .filter(
      (o) =>
        filter.value === '全部' ||
        (filter.value === '历史'
          ? !['READY', 'UNPAID'].includes(o.status)
          : statusText[o.status] === filter.value),
    )
    .sort((x, y) => Number(y.id === target) - Number(x.id === target)),
)
onMounted(() => v.refresh())
async function act(id: number, op: 'pay' | 'refund' | 'cancel' | 'leave') {
  if (busy.value) return
  if (
    op !== 'pay' &&
    !confirm(
      {
        refund: '退订后场地会立即释放，确认模拟退款？',
        cancel: '确认释放场地？',
        leave: '确认退出候补？重新加入将排在队尾。',
      }[op],
    )
  )
    return
  busy.value = true
  error.value = ''
  try {
    if (op === 'leave') await venueApi.leave(id)
    else await venueApi.order(id, op)
    notify(
      {
        pay: '支付成功，请到店出示核销码',
        refund: '已退订，退款已记账',
        cancel: '场地已释放',
        leave: '已退出候补',
      }[op],
    )
    filter.value = '全部'
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    await v.refresh()
    busy.value = false
  }
}
async function copy(code: string) {
  try {
    await navigator.clipboard.writeText(code)
    notify('已复制核销码')
  } catch {
    notify('请选中核销码手动复制')
  }
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1>我的预约</h1>
      <div class="actions">
        <button class="ghost" @click="v.refresh"><RefreshCw :size="15" /> 刷新</button
        ><RouterLink class="primary" to="/venues">继续订场</RouterLink>
      </div>
    </div>
    <p class="err" role="alert" v-if="error || v.error">{{ error || v.error }}</p>
    <p class="muted" v-if="target && v.data && !v.data.orders.some((o) => o.id === target)">
      当前列表中没有这笔预约，请通过生活账单核对历史流水。
    </p>
    <div v-if="!a.profile && !a.pending" class="empty">
      登录后查看你的预约、候补位置与入场凭证。<RouterLink to="/login?next=/bookings" class="primary"
        >登录 / 注册</RouterLink
      ><RouterLink to="/relay" class="accent">免登录体验三人抢场 →</RouterLink>
    </div>
    <div v-else-if="v.data" class="split">
      <section class="stack">
        <div class="panel stack" v-if="v.data.waiting.length">
          <h2><Hourglass :size="20" /> 候补中</h2>
          <div class="between divider" v-for="w of v.data.waiting" :key="w.id">
            <div>
              <b>{{ w.venue }} · {{ w.court }}</b>
              <p class="muted">
                {{ when(w.start) }}　<span class="accent">第 {{ w.rank }} 位</span>
              </p>
            </div>
            <button class="ghost" :disabled="busy" @click="act(w.id, 'leave')">退出候补</button>
          </div>
          <small
            >队首获得场地后会生成一笔待支付订单。开场或核销后排队结束，已有同时段预约将自动跳过。</small
          >
        </div>
        <div class="bar">
          <button
            v-for="name in ['全部', '待支付', '待核销', '历史']"
            class="pill"
            :class="{ active: name === filter }"
            @click="filter = name"
          >
            {{ name }}
          </button>
        </div>
        <article v-for="o of items" :key="o.id" class="panel stack" :class="{ focus: o.id === target }">
          <div class="between">
            <small
              >{{ o.city }} · 预约单 #{{ o.id }}　<span v-if="o.offered" class="badge"
                >候补递补</span
              ></small
            ><b class="accent">{{ statusText[o.status] }}</b>
          </div>
          <div class="between">
            <div>
              <h2>{{ o.venue }} · {{ o.court }}</h2>
              <p class="time">{{ when(o.start) }} – {{ clock(o.end) }}</p>
            </div>
            <b class="price">{{ money(o.amount) }}</b>
          </div>
          <div v-if="o.code" class="code between">
            <div>
              <small><Ticket :size="15" /> 仅向场馆工作人员出示</small><b>{{ o.code }}</b>
            </div>
            <button class="ghost" @click="copy(o.code)"><Copy :size="15" />复制核销码</button>
          </div>
          <div class="between divider" v-if="o.status === 'UNPAID'">
            <b class="accent">{{
              remaining(o) > 0 ? '剩余 ' + countdown(remaining(o)) : '已到期，等待释放'
            }}</b>
            <div class="actions">
              <button class="ghost" :disabled="busy || remaining(o) <= 0" @click="act(o.id, 'cancel')">
                取消预约
              </button>
              <button class="primary" :disabled="busy || remaining(o) <= 0" @click="act(o.id, 'pay')">
                模拟支付 {{ money(o.amount) }}
              </button>
            </div>
          </div>
          <div class="between" v-if="o.status === 'READY'">
            <small>开场前 30 分钟至本场结束可核销</small>
            <button
              v-if="now < Date.parse(o.start)"
              class="ghost"
              :disabled="busy"
              @click="act(o.id, 'refund')"
            >
              退订并退款
            </button>
          </div>
        </article>
        <div v-if="!items.length" class="empty">
          暂无{{ filter === '全部' ? '' : filter }}预约<RouterLink class="light" to="/venues"
            >选择场次</RouterLink
          >
        </div>
        <small>显示最近 100 笔场馆订单，待支付与待核销置顶。支付与退款为模拟交易。</small>
      </section>
      <aside class="stack">
        <div class="panel stack">
          <div class="between">
            <h3><Bell :size="18" /> 预约消息</h3>
            <button class="accent" v-if="v.unread" @click="v.read()">全部已读</button>
          </div>
          <RouterLink
            v-for="n of v.data.notices.slice(0, 5)"
            :key="n.id"
            :to="orderLink(n.orderId)"
            @click="!n.read && v.read(n.id)"
            class="divider"
          >
            <b><span v-if="!n.read" class="accent">● </span>{{ n.title }}</b>
            <p class="muted">{{ n.body }}</p>
            <small>{{ when(n.created) }}</small>
          </RouterLink>
          <small v-if="!v.data.notices.length">排队进度及核销通知将在这里显示。</small>
          <RouterLink class="accent" to="/messages">全部消息 →</RouterLink>
        </div>
        <RouterLink class="panel between" to="/bills">查看生活账单 <span>→</span></RouterLink>
      </aside>
    </div>
    <p v-else-if="!v.error" class="empty">正在读取预约…</p>
    <RouterLink class="muted" to="/bookings?preview=1">查看浏览器离线预约 →</RouterLink>
  </div>
</template>
<style scoped>
.focus {
  border-color: var(--accent);
}
.code {
  padding: 16px 20px;
  background: var(--soft);
  border-radius: 14px;
}
.code b {
  display: block;
  letter-spacing: 2px;
  font: 700 clamp(19px, 2vw, 26px) monospace;
  user-select: all;
  margin-top: 5px;
}
.time {
  margin-top: 7px;
  font-size: 16px;
}
aside .muted {
  margin: 6px 0;
}
</style>
