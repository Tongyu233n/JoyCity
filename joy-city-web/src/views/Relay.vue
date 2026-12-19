<script setup lang="ts">
import {
  ArrowRight,
  Play,
  Pause,
  RotateCcw,
  Check,
  Store,
  ChevronRight,
  Flag,
  Bell,
  StepForward,
} from '@lucide/vue'
import { steps, useRelay } from '../lib/relay'
import { money } from '../lib/date'
import { when, clock } from '../api/venue'
import CourtArt from '../components/CourtArt.vue'
const { step, busy, playing, error, roles, report, log, finished, advance, play } = useRelay()
</script>
<template>
  <div class="relay stack">
    <section class="stage">
      <div>
        <span class="eyebrow"><Flag :size="15" /> 长春　/　羽毛球 · 独立体验场</span>
        <h1>{{ finished ? '退订的场地，有人接上了' : '一块场地，三人同时抢' }}</h1>
        <p>
          {{
            finished
              ? '从退款到重新成交，看看每个人的结果和球馆账单。'
              : '看一次临时退订，如何变成下一位球友的入场券。'
          }}
        </p>
        <div class="actions">
          <button class="primary" :disabled="busy && !playing" @click="play">
            <component
              :is="playing ? Pause : finished || error ? RotateCcw : Play"
              :size="16"
              :fill="finished || error ? 'none' : 'currentColor'"
            />{{
              playing ? '暂停演示' : finished || error ? '再来一轮' : step ? '继续演示' : '一键演示'
            }}
          </button>
          <button v-if="!finished && !error" class="step" :disabled="busy || playing" @click="advance">
            <StepForward :size="16" />{{ step ? '下一步' : '分步体验' }}
          </button>
          <RouterLink v-else class="step" to="/venues">去选场 <ArrowRight :size="16" /></RouterLink>
        </div>
      </div>
      <CourtArt class="art" />
    </section>
    <div v-if="error" class="panel list" role="alert">
      <b class="accent">{{ error }}</b>
      <p>
        请确认 MySQL、Redis 和后端已启动，且本机配置已开启 joycity.venue-demo=true。演示暂停超过 5
        分钟可能导致锁场过期。
      </p>
    </div>
    <ol class="steps">
      <li
        v-for="(name, i) of steps"
        :key="name"
        :class="{ done: i < step, current: i === step }"
        :aria-current="i === step ? 'step' : undefined"
      >
        <span
          ><Check v-if="i < step" :size="15" stroke-width="3" /><template v-else>{{
            i + 1
          }}</template></span
        >{{ name }}<ChevronRight v-if="i < steps.length - 1" :size="16" />
      </li>
    </ol>
    <div class="body">
      <section class="players stack">
        <div class="between">
          <h2>球友进度</h2>
          <small v-if="report"
            >{{ when(report.slots[0].start) }} – {{ clock(report.slots[0].end) }} ·
            {{ report.slots[0].court }}</small
          ><small v-else>新羽运动中心 · 1 号场 · ¥68 / 小时</small>
        </div>
        <div class="cards">
          <article
            v-for="(player, i) of roles"
            :key="player.name"
            class="panel"
            :class="{
              standout: player.order && ['UNPAID', 'READY', 'USED'].includes(player.order.status),
            }"
          >
            <div class="line">
              <svg class="avatar" viewBox="0 0 48 48" aria-hidden="true">
                <rect width="48" height="48" rx="24" :fill="['#ffe3bb', '#c5e9dd', '#d4deff'][i]" />
                <path d="M5 49Q8 34 24 34T43 49" :fill="['#ef6638', '#149778', '#7983d9'][i]" />
                <circle v-if="i === 0" cx="27" cy="10" r="8" fill="#56342b" />
                <circle cx="24" cy="23" r="14" fill="#ffd1a4" />
                <path
                  :d="
                    [
                      'M9 26Q7 9 24 9T39 26Q31 23 28 14Q26 23 9 26',
                      'M10 23Q6 10 13 11Q19 3 25 9Q41 5 38 23L33 17Q20 22 16 17Z',
                      'M7 33Q4 7 24 7T41 33L35 35L33 19L23 20L21 16L19 20L14 20L13 35Z',
                    ][i]
                  "
                  :fill="['#56342b', '#293f42', '#854830'][i]"
                />
                <g fill="#372921">
                  <circle cx="19" cy="24" r="1.6" />
                  <circle cx="29" cy="24" r="1.6" />
                </g>
                <path d="M21 29Q24 32 27 29" stroke="#963f2b" stroke-linecap="round" fill="none" />
              </svg>
              <h3>{{ player.name }}</h3>
            </div>
            <strong>{{ player.label }}</strong>
            <p>{{ player.description }}</p>
            <div class="ticket between">
              <small>{{
                player.order
                  ? (player.order.offered ? '候补单' : '首单') + ' #' + player.order.id
                  : player.wait
                    ? '排队中'
                    : '未持票'
              }}</small>
              <small><Bell :size="14" /> {{ player.notices }}</small>
            </div>
          </article>
        </div>
        <div class="latest" aria-live="polite">
          <b>{{ finished ? '核销完成' : step ? steps[step - 1] : '体验说明' }}</b
          >{{ log.at(-1) || '每次创建三个独立账号，实际发起抢场请求。支付与退款均为模拟。' }}
        </div>
      </section>
      <aside class="panel">
        <div class="between">
          <h3><Store :size="19" /> 球馆账单</h3>
          <small>本轮 · 模拟交易</small>
        </div>
        <div class="gain">
          <span>候补成交额</span><strong>{{ money(report?.recoveredCents || 0) }}</strong>
        </div>
        <div class="between">
          <span>取消 / 退款</span><b>{{ report?.cancellations || 0 }} 笔</b>
        </div>
        <div class="between">
          <span>候补成交</span><b>{{ report?.recovered || 0 }} 场</b>
        </div>
        <div class="between">
          <span>到店核销</span><b>{{ report?.used || 0 }} 场</b>
        </div>
        <div class="between net">
          <b>净收款</b><b>{{ money(report?.netCents || 0) }}</b>
        </div>
      </aside>
    </div>
    <section class="panel list" v-if="log.length">
      <div class="between">
        <h3>本轮记录</h3>
        <RouterLink class="accent" to="/venue-desk">打开场馆工作台 →</RouterLink>
      </div>
      <div v-for="(line, i) in log" :key="i" class="line">
        <small>0{{ i + 1 }}　{{ steps[i] }}</small
        >{{ line }}
      </div>
    </section>
  </div>
</template>
<style scoped>
.relay {
  gap: 22px;
}
.stage {
  position: relative;
  overflow: hidden;
  isolation: isolate;
  background: linear-gradient(112deg, #123b36, #1a6256);
  color: white;
  border-radius: 24px;
  padding: 28px 4%;
}
.stage h1 {
  font-size: clamp(28px, 3.1vw, 45px);
  letter-spacing: -0.03em;
  margin: 7px 0;
}
.eyebrow,
.step {
  font-size: 14px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
.eyebrow {
  color: #b0e5cf;
  letter-spacing: 1px;
}
.step {
  color: white;
  padding: 9px 12px;
}
.step:not(:disabled):hover {
  color: #ffcf86;
}
.stage p {
  color: #d0e9df;
}
.stage .actions {
  margin-top: 22px;
}
.art {
  width: 43%;
  height: 96%;
  position: absolute;
  right: 3%;
  bottom: 1%;
  z-index: -1;
}
.steps,
.steps li,
.steps span {
  display: flex;
  align-items: center;
}
.steps {
  list-style: none;
  padding: 0;
  margin: 2px 0 4px;
  justify-content: space-between;
}
.steps li {
  gap: 9px;
  color: var(--muted);
  font-weight: 600;
}
.steps li > svg {
  margin-left: clamp(0px, 2.4vw, 40px);
  color: #c7c6bd;
}
.steps span {
  width: 27px;
  height: 27px;
  justify-content: center;
  border-radius: 100%;
  font-size: 13px;
  background: white;
  border: 1px solid var(--line);
}
.steps .done,
.standout strong {
  color: var(--ok);
}
.steps .done span {
  background: var(--ok);
  color: white;
}
.steps .current {
  color: var(--deep);
}
.steps .current span {
  background: var(--accent);
  color: #fff;
}
.body,
.cards {
  display: grid;
  gap: 18px;
  grid-template-columns: minmax(0, 1fr) 27%;
}
.cards {
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  flex: 1;
}
.avatar {
  width: 43px;
}
article {
  display: flex;
  flex-direction: column;
  padding: 20px;
}
.standout {
  border-color: #83cfb5;
  background: linear-gradient(165deg, #f1fff7, white);
}
article strong {
  font-size: 22px;
  margin: 18px 0 4px;
}
article p,
aside span {
  color: var(--muted);
  font-size: 14px;
}
article p {
  margin-bottom: 18px;
}
.ticket {
  padding-top: 12px;
  margin-top: auto;
  border-top: 1px dashed var(--line);
}
.latest {
  padding: 14px 18px;
  border-radius: 14px;
  background: var(--soft);
  font-size: 14px;
}
.latest b {
  color: var(--deep);
  margin-right: 14px;
}
aside {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 13px;
}
.gain {
  display: flex;
  flex-direction: column;
  margin: 6px 0 0;
}
.gain strong {
  font: bold 42px/1.2 system-ui;
  color: var(--ok);
}
.net {
  border-top: 1px solid var(--line);
  padding-top: 12px;
}
@media (max-width: 980px) {
  .body {
    grid-template-columns: 1fr;
  }
  .steps li > svg {
    display: none;
  }
  aside {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }
  aside .between:first-child,
  .net {
    grid-column: 1/-1;
  }
  .gain {
    grid-row: span 3;
    justify-content: center;
  }
}
@media (max-width: 760px) {
  .art {
    width: 33%;
    right: 1%;
  }
  .stage p {
    max-width: 62%;
  }
  .steps li {
    font-size: 12px;
    gap: 4px;
    flex-direction: column;
  }
  .cards {
    grid-template-columns: 1fr;
    gap: 8px;
  }
  article {
    display: grid;
    align-items: center;
    grid-template-columns: 1fr auto;
    padding: 13px 16px;
    gap: 6px;
  }
  article strong {
    font-size: 17px;
    margin: 0;
  }
  article p {
    margin: 0;
    font-size: 12px;
  }
  .ticket {
    padding: 0;
    border: none;
    gap: 7px;
  }
  .avatar {
    width: 32px;
  }
  .relay,
  .players {
    gap: 14px;
  }
}
@media (max-width: 530px) {
  .stage {
    padding: 20px;
  }
  .art {
    display: none;
  }
  .stage p {
    max-width: 100%;
    font-size: 13px;
  }
  .stage h1 {
    font-size: 24px;
  }
  .stage .actions {
    margin-top: 14px;
  }
  .steps li {
    font-size: 11px;
  }
  .latest {
    padding: 12px;
    font-size: 13px;
  }
  .gain strong {
    font-size: 30px;
  }
  .ticket small:first-child {
    display: none;
  }
}
</style>
