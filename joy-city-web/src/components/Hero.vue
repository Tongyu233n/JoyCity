<script setup lang="ts">
import { ref, computed, onUnmounted, watch } from 'vue'
import { ArrowRight, Pause, Play, ChevronDown, ChevronRight } from '@lucide/vue'
import { useSettings, cities } from '../stores/settings'
import { useVenue } from '../stores/venue'
import { clock, orderLink } from '../api/venue'
import { useCity } from '../stores/city'
import { dayKey, dayLabel, weekDay } from '../lib/date'
import CityWeather from './CityWeather.vue'
import { clockMinutes } from '../lib/places'
import Landmark from './Landmark.vue'

const p = useSettings(),
  s = useCity(),
  index = ref(0),
  paused = ref(false),
  day = ref(p.today)
const expanded = ref(false)
watch(
  () => p.today,
  (today) => (day.value = today),
)
const slides = computed(() => s.news.filter((x) => x.featured))
const article = computed(() => slides.value[index.value] || slides.value[0])
let x = 0,
  timer: number
function move(n: number) {
  index.value = (n + slides.value.length) % Math.max(slides.value.length, 1)
  reset()
}
function reset() {
  clearInterval(timer)
  timer = window.setInterval(() => {
    if (!document.hidden && !paused.value && !document.activeElement?.closest('.banner .copy'))
      move(index.value + 1)
  }, 5000)
}
reset()
onUnmounted(() => clearInterval(timer))
watch(
  () => slides.value.map((x) => x.id).join(','),
  () => move(0),
)
const days = computed(() =>
  Array.from({ length: 7 }, (_, i) =>
    dayKey(p.now, i - '一二三四五六日'.indexOf(weekDay(p.today))),
  ),
)
const latest = computed(() => s.news.find((n) => n.category !== '限时活动'))
const venue = useVenue()
const reservation = computed(() =>
  venue.data?.orders.find(
    (o) =>
      o.city === p.city &&
      dayKey(Date.parse(o.start)) === day.value &&
      ['READY', 'UNPAID'].includes(o.status),
  ),
)
const booking = computed(() =>
  s.orders.find(
    (o) => o.city === p.city && o.day === day.value && ['待核销', '待支付'].includes(o.status),
  ),
)
const plan = computed(() => s.itinerary.find((x) => x.day === day.value))
</script>
<template>
  <div class="feature">
    <div
      class="banner"
      @touchstart.passive="x = $event.touches[0].clientX"
      @touchend.passive="
        Math.abs(x - $event.changedTouches[0].clientX) > 50 &&
        move(index + Math.sign(x - $event.changedTouches[0].clientX))
      "
    >
      <Transition name="slide"
        ><img
          v-if="article?.cover"
          :key="article.cover"
          class="banner-photo"
          :src="article.cover"
          :alt="article.title + '封面'" /><Landmark
          v-else
          :category="article?.category"
          :key="article?.category"
      /></Transition>
      <label
        >{{ p.city }} <ChevronDown :size="15" /><select aria-label="横幅切换城市" v-model="p.city">
          <option v-for="c of cities">{{ c }}</option>
        </select></label
      >
      <Transition name="slide" mode="out-in"
        ><div class="copy" :key="article?.id">
          <h1 :title="article?.title">{{ article?.title || '悦享同城' }}</h1>
          <p>{{ article?.subtitle || '发现身边的美好' }}</p>
          <RouterLink class="primary" :to="article ? '/article/' + article.id : '/explore'"
            >了解详情 <ArrowRight :size="17"
          /></RouterLink></div
      ></Transition>
      <div class="controls" v-if="slides.length > 1">
        <button
          v-for="(item, i) in slides"
          :aria-label="item.title"
          :aria-pressed="index === i"
          @click="move(i)"
        >
          <i />
        </button>
        <button
          :aria-label="paused ? '继续轮播' : '暂停轮播'"
          @click="
            () => {
              paused = !paused
              reset()
            }
          "
        >
          <component :is="paused ? Play : Pause" :size="14" fill="currentColor" />
        </button>
      </div>
    </div>
    <section class="panel calendar">
      <div class="between">
        <h3>{{ dayLabel(day) }} · {{ p.city }}</h3>
        <small>本周日历</small
        ><button class="expand" :aria-expanded="expanded" @click="expanded = !expanded">
          {{ expanded ? '收起日历' : '本周日历' }} <ChevronDown :size="14" />
        </button>
      </div>
      <div class="week" :class="{ open: expanded }">
        <button v-for="d of days" :class="{ selected: d === day }" @click="day = d">
          <span>{{ weekDay(d) }}</span>{{ d === p.today ? '今' : Number(d.slice(-2)) }}
        </button>
      </div>
      <CityWeather />
      <RouterLink :to="latest ? '/article/' + latest.id : '/news'"
        ><b>快讯</b><span>{{ latest?.subtitle || '暂无新消息' }}</span
        ><ChevronRight :size="15"
      /></RouterLink>
      <RouterLink
        :to="
          reservation
            ? orderLink(reservation.id)
            : booking
              ? '/orders/' + booking.id
              : plan || day >= p.today
                ? '/explore?day=' + day
                : '/bookings'
        "
        ><b>行程</b
        ><span>{{
          reservation
            ? clock(reservation.start) + ' ' + reservation.venue + ' · ' + reservation.court
            : booking
              ? booking.title
              : plan
                ? clockMinutes(plan.minutes) + ' ' + plan.name
                : day >= p.today
                  ? '当天暂无安排，添加行程'
                  : '当天暂无安排'
        }}</span
        ><ChevronRight :size="15"
      /></RouterLink>
    </section>
  </div>
</template>
<style scoped>
.expand {
  display: none;
}
.feature {
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(282px, 27vw, 350px);
  gap: 18px;
  margin: 22px 0 16px;
}
.banner {
  min-width: 0;
  background: linear-gradient(110deg, var(--soft), var(--sky));
  position: relative;
  overflow: hidden;
  border-radius: 22px;
  min-height: 280px;
  touch-action: pan-y;
}
.banner-photo {
  position: absolute;
  right: 0;
  top: 0;
  height: 100%;
  width: 66%;
  object-fit: cover;
  mask-image: linear-gradient(to right, transparent, black 37%);
}
.banner > .city-art {
  position: absolute;
  width: 62%;
  right: 0;
  bottom: 0;
  max-height: 100%;
}
label {
  position: absolute;
  left: 5%;
  top: 10%;
  display: flex;
  align-items: center;
  gap: 5px;
  font-weight: 600;
  color: var(--deep);
}
select {
  position: absolute;
  inset: 0;
  opacity: 0;
  width: 100%;
  cursor: pointer;
}
.copy {
  position: absolute;
  left: 5%;
  top: 23%;
  width: 50%;
}
.copy h1 {
  font-size: clamp(28px, 3.5vw, 50px);
  line-height: 1.23;
  letter-spacing: 1px;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-weight: 900;
}
.copy p {
  margin: 12px 0 21px;
  font-size: clamp(14px, 1.2vw, 17px);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  max-width: 90%;
}
.controls {
  position: absolute;
  left: 5%;
  bottom: 12px;
  display: flex;
  gap: 5px;
  align-items: center;
}
.controls button {
  display: grid;
  place-items: center;
  padding: 3px;
  color: var(--deep);
  height: 26px;
}
.controls i {
  display: block;
  width: 8px;
  height: 8px;
  border-radius: 6px;
  background: var(--deep);
  opacity: 0.3;
}
.controls button[aria-pressed='true'] i {
  width: 27px;
  background: var(--accent);
  opacity: 1;
}
.calendar {
  display: grid;
  gap: 11px;
  padding: 19px;
  font-size: 13px;
}
.calendar a:not(.climate) {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.calendar a span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}
.calendar b {
  color: var(--deep);
}
.week {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
}
.week button {
  display: grid;
  gap: 3px;
  justify-items: center;
  font-weight: 600;
  border-radius: 12px;
  padding: 7px 0;
}
.week span {
  font-size: 12px;
  opacity: 0.74;
  font-weight: 400;
}
.week .selected {
  background: var(--accent);
  color: white;
}
.slide-enter-active,
.slide-leave-active {
  transition: 0.36s ease;
}
.slide-leave-to {
  opacity: 0;
  transform: translateX(-30%);
}
.slide-enter-from {
  opacity: 0;
  transform: translateX(30%);
}
@media (max-width: 1000px) {
  .feature {
    gap: 12px;
  }
  .banner > .city-art {
    width: 57%;
  }
  .copy p {
    font-size: 13px;
  }
  .calendar {
    padding: 15px;
  }
}
@media (max-width: 790px) {
  .calendar {
    padding: 12px 16px;
  }
  .feature {
    grid-template-columns: 1fr;
    margin-top: 12px;
  }
  .calendar {
    gap: 7px;
  }
  .calendar .between small {
    display: none;
  }
  .expand {
    display: block;
    color: var(--muted);
    font-size: 12px;
  }
  .week:not(.open) {
    display: none;
  }
  .calendar h3 {
    font-size: 15px;
  }
  .banner {
    min-height: 216px;
  }
  .copy h1 {
    font-size: clamp(21px, 6vw, 34px);
  }
  .copy p {
    font-size: 12px;
    margin: 9px 0 11px;
  }
  .banner > .city-art {
    width: min(62%, 395px);
  }
  .controls {
    max-width: 50%;
    gap: 2px;
  }
  .controls {
    bottom: 7px;
  }
  .copy .primary {
    font-size: 13px;
    padding: 8px 15px;
  }
  .week button {
    padding: 3px 0;
  }
  .calendar {
    font-size: 13px;
  }
}
</style>
