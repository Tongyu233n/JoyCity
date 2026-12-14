<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Gift, Ticket, AlarmClock, CalendarCheck } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useCity, toggle } from '../stores/city'
import { money, timeLabel, countdown, at, weekDay } from '../lib/date'
import { notify } from '../lib/local'
const s = useCity(),
  p = useSettings(),
  r = useRoute()
const pts = r.path === '/points',
  wallet = r.path === '/wallet'
const coupons = computed(() => s.db.coupons.filter((x) => !x.paused && !!x.cost === pts))
const month = ref(p.today.slice(0, 7))
const calendar = computed(() => {
  const start = month.value + '-01'
  const n = new Date(at(start, 12))
  if (!Number.isFinite(+n)) return []
  const count = new Date(Date.UTC(n.getUTCFullYear(), n.getUTCMonth() + 1, 0)).getUTCDate()
  return Array.from({ length: count }, (_, i) => month.value + '-' + String(i + 1).padStart(2, '0'))
})
const pending = (id: string) => s.claims.some((c) => c.batch === id && c.status === '排队中')
const owned = (id: string) => s.me.wallet.some((c) => c.id === id)
function reminder(id: string) {
  notify(toggle(s.me.reminders, id) ? '已开启本地开抢提醒' : '已取消提醒')
}
</script>
<template>
  <div class="stack">
    <div class="between">
      <h1>{{ r.name }}</h1>
      <div class="line">
        <RouterLink class="pill" v-if="!pts" to="/points">积分 {{ s.points }}</RouterLink
        ><RouterLink class="light" :to="wallet ? '/coupons' : '/wallet'">{{
          wallet ? '去领券' : '我的券包'
        }}</RouterLink>
      </div>
    </div>
    <div class="panel between member" v-if="pts">
      <div class="list">
        <b><Gift :size="20" /> 我的积分</b>
        <h1>{{ s.points }} <small>可用</small></h1>
        <span
          >{{ s.me.signs.length }} 天签到 · {{ s.membership.level.name }} · 成长值 {{ s.growth }}</span
        >
      </div>
      <button class="primary" @click="s.sign" :disabled="s.me.signs.includes(p.today)">
        <CalendarCheck :size="17" />{{
          s.me.signs.includes(p.today) ? '今日已签到' : '每日签到 +' + s.db.rules.sign.points
        }}
      </button>
    </div>
    <div class="panel member stack" v-else-if="!wallet">
      <h2>悦享星期五</h2>
      <p>每周五 20:00 开抢 · 每批限领一次。演示期间可随时领取。</p>
    </div>
    <div class="tiles two" v-if="pts">
      <section class="panel stack">
        <div class="between">
          <h2>签到日历</h2>
          <input
            class="pill"
            aria-label="签到月份"
            type="month"
            :max="p.today.slice(0, 7)"
            v-model="month"
            @change="month ||= p.today.slice(0, 7)"
          />
        </div>
        <div class="calendar">
          <b v-for="d of '一二三四五六日'" :key="d">{{ d }}</b>
          <span
            v-for="(day, i) of calendar"
            :key="day"
            :class="{ marked: s.me.signs.includes(day), today: day === p.today }"
            :aria-label="day + (s.me.signs.includes(day) ? ' 已签到' : '')"
            :style="{
              gridColumnStart: i === 0 ? '一二三四五六日'.indexOf(weekDay(day)) + 1 : undefined,
            }"
            >{{ i + 1 }}</span
          >
        </div>
        <small>本月已签到 {{ calendar.filter((d) => s.me.signs.includes(d)).length }} 天</small>
      </section>
      <section class="panel stack">
        <h2>会员成长</h2>
        <div class="list" v-for="level of s.db.rules.levels" :key="level.min">
          <div class="between">
            <b>{{ level.name }}</b
            ><span :class="{ badge: s.membership.level.min === level.min }">{{
              s.membership.level.min === level.min ? '当前等级' : level.min + ' 成长值'
            }}</span>
          </div>
          <small>{{ level.benefits }}</small>
        </div>
        <div class="muted divider">
          {{
            s.membership.next
              ? '再积累 ' + (s.membership.next.min - s.growth) + ' 成长值即可升级'
              : '已达到最高等级'
          }}。兑换优惠券不会扣减成长值。
        </div>
      </section>
    </div>
    <template v-if="wallet">
      <section class="panel list" v-if="s.claims.length">
        <h2>最近领取记录</h2>
        <div class="between" v-for="c of s.claims.slice(0, 5)" :key="c.id">
          <span
            >{{ s.db.coupons.find((x) => x.id === c.batch)?.title }}
            <small>{{ timeLabel(c.created) }}</small></span
          ><span class="badge">{{ c.status }}{{ c.reason ? ' · ' + c.reason : '' }}</span>
        </div>
      </section>
      <div class="tiles two">
        <div v-for="c of s.me.wallet" :key="c.id" class="panel list">
          <div class="between">
            <h3>{{ c.title }}</h3>
            <b class="price">{{ money(c.discount) }}</b>
          </div>
          <p>满 {{ money(c.threshold) }} 使用 · 有效期至 {{ c.until }}</p>
          <RouterLink v-if="c.order" class="ghost" :to="'/orders/' + c.order">查看关联订单</RouterLink
          ><small v-else-if="c.until < p.today">已过期</small
          ><RouterLink class="primary" v-else :to="c.shop ? '/shop/' + c.shop : '/shops'"
            >去使用</RouterLink
          >
        </div>
      </div>
      <div class="empty" v-if="!s.me.wallet.length">
        <Ticket />券包还是空的<RouterLink class="primary" to="/coupons">去领券</RouterLink>
      </div>
    </template>
    <div class="tiles two" v-else>
      <div class="panel between coupon" v-for="c of coupons" :key="c.id">
        <div class="value">
          <b class="price">{{ money(c.discount) }}</b
          ><small>满 {{ money(c.threshold) }} 可用</small>
        </div>
        <div class="list">
          <h3>{{ c.title }}</h3>
          <small
            >{{ c.cost ? c.cost + ' 积分 · ' : '' }}余 {{ c.stock }} 张 ·
            {{ c.shop ? '门店专享' : '全城通用' }}</small
          >
          <small v-if="c.starts && c.starts > p.now"
            >{{ timeLabel(c.starts) }} 开始 · {{ countdown(c.starts - p.now) }}</small
          >
          <button
            v-if="c.flash && !owned(c.id) && (!c.starts || c.starts > p.now)"
            class="line accent"
            @click="reminder(c.id)"
          >
            <AlarmClock :size="16" />{{ s.me.reminders.includes(c.id) ? '取消提醒' : '开抢提醒' }}
          </button>
        </div>
        <button
          class="primary"
          :disabled="
            owned(c.id) ||
            pending(c.id) ||
            c.stock === 0 ||
            (!!c.starts && c.starts > p.now) ||
            (!!c.cost && c.cost > s.points)
          "
          @click="s.claim(c.id)"
        >
          {{
            owned(c.id)
              ? '已领取'
              : pending(c.id)
                ? '排队中'
                : c.stock === 0
                  ? '已抢光'
                  : c.starts && c.starts > p.now
                    ? '未开始'
                    : c.cost
                      ? c.cost > s.points
                        ? '积分不足'
                        : '兑换'
                      : '立即领取'
          }}
        </button>
      </div>
    </div>
    <p class="empty" v-if="!wallet && !coupons.length">暂无可用的优惠券批次</p>
    <div class="panel stack" v-if="pts">
      <h2>积分明细</h2>
      <div class="between divider" v-for="e of s.me.ledger" :key="e.id">
        <div>
          {{ e.reason }}
          <p class="muted">{{ timeLabel(e.time) }}</p>
        </div>
        <b class="accent">{{ e.delta > 0 ? '+' : '' }}{{ e.delta }}</b>
      </div>
    </div>
  </div>
</template>
<style scoped>
.calendar {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 6px 0;
  text-align: center;
}
.calendar span {
  padding: 5px;
  border-radius: 15px;
  min-width: 28px;
}
.calendar .today {
  outline: 1px solid var(--accent);
}
.calendar .marked {
  background: var(--accent);
  color: white;
}
.member {
  background: linear-gradient(125deg, var(--soft), var(--sky));
  padding: 30px;
}
.coupon {
  gap: 16px;
}
.value {
  display: grid;
  gap: 7px;
  text-align: center;
  padding: 14px 22px 14px 0;
  border-right: 2px dashed var(--line);
}
.value .price {
  font-size: 31px;
}
.coupon .list {
  flex: 1;
  min-width: 116px;
  gap: 7px;
}
.coupon button {
  font-size: 14px;
}
@media (max-width: 1100px) {
  .coupon {
    padding: 17px;
  }
  .value {
    padding-right: 14px;
  }
  .coupon .primary {
    padding: 8px 13px;
  }
}
</style>
