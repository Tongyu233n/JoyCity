import { computed, onUnmounted, ref } from 'vue'
import { client, trial, type Mine, type Report, type Trial } from '../api/venue'
import { ApiError } from '../api/account'
import { money } from './date'

export const names = ['小满', '阿川', '小鹿']
export const steps = ['同时抢场', '加入候补', '支付锁定', '退订递补', '候补支付', '到店核销']
export function useRelay() {
  const step = ref(0),
    busy = ref(false),
    playing = ref(false),
    error = ref('')
  const people = ref<Mine[]>([]),
    report = ref<Report>(),
    log = ref<string[]>([])
  const winner = ref(-1),
    queue = ref<number[]>([])
  let round: Trial | undefined,
    timer: number | undefined,
    disposed = false
  const finished = computed(() => step.value === steps.length)
  const roles = computed(() =>
    names.map((name, i) => {
      const user = people.value[i]
      const order = user?.orders[0]
      const wait = user?.waiting[0]
      function describe() {
        if (wait) return ['候补第 ' + wait.rank + ' 位', '有人退订时按队列顺序递补']
        if (!user) return ['准备就绪', '等待本轮放号']
        switch (order?.status) {
          case 'REFUNDED':
            return ['已退款', '退款已记入个人账单']
          case 'USED':
            return ['已核销', '凭证已使用，场次完成']
          case 'READY':
            return ['待核销', '已获得专属入场凭证']
          case 'UNPAID':
            return [order.offered ? '递补待支付' : '锁场成功', '最多保留 5 分钟，尚未扣款']
          case 'CANCELLED':
            return ['已取消', '场地已释放']
          case 'NO_SHOW':
            return ['未到场', '场次已结束']
          default:
            return finished.value
              ? ['候补结束', '本场已入场，未产生费用']
              : ['未抢到', '可以免费加入候补']
        }
      }
      const [label, description] = describe()
      return { name, label, description, order, wait, notices: user?.notices.length || 0 }
    }),
  )
  function pause() {
    playing.value = false
    clearTimeout(timer)
  }
  onUnmounted(() => {
    disposed = true
    pause()
  })
  async function snapshot(r: Trial) {
    const [users, desk] = await Promise.all([
      Promise.all(r.players.map((p) => client(p).mine())),
      client(r.operator).report(r.shopId, r.day),
    ])
    if (disposed || round !== r) return
    people.value = users
    report.value = desk
  }
  async function advance() {
    if (busy.value || finished.value || disposed) return
    busy.value = true
    try {
      if (!round) round = await trial()
      if (disposed) return
      const r = round
      const players = r.players.map((p) => client(p))
      const w = winner.value,
        [first, second] = queue.value
      const order = (i: number) => people.value[i].orders[0]
      let line = ''
      switch (step.value) {
        case 0: {
          const outcomes = await Promise.allSettled(players.map((p) => p.book(r.slotId, 6800)))
          const failures = outcomes.filter((x) => x.status === 'rejected')
          for (const failed of failures)
            if (!(failed.reason instanceof ApiError && failed.reason.status === 409)) throw failed.reason
          if (failures.length !== 2) throw Error('锁场结果异常，请重新开场')
          winner.value = outcomes.findIndex((x) => x.status === 'fulfilled')
          queue.value = players.map((_, i) => i).filter((i) => i !== winner.value)
          line = names[winner.value] + ' 抢到唯一的场地，另两人收到已占用提示。'
          break
        }
        case 1:
          await players[first].wait(r.slotId)
          if (disposed) return
          await players[second].wait(r.slotId)
          line = names[first] + ' 先加入，' + names[second] + ' 排在第二位。'
          break
        case 2:
          await players[w].order(order(w).id, 'pay')
          line = names[w] + ' 支付 ' + money(order(w).amount) + '，获得入场凭证。'
          break
        case 3:
          await players[w].order(order(w).id, 'refund')
          line = names[w] + ' 退订，场地直接留给 ' + names[first] + '，无需再抢。'
          break
        case 4:
          await players[first].order(order(first).id, 'pay')
          line = names[first] + ' 完成支付，商家收回这场的场地费。'
          break
        case 5: {
          const code = order(first).code
          if (!code) throw Error('没有可用的入场凭证')
          await client(r.operator).verify(r.shopId, code)
          line = names[first] + ' 入场成功，' + names[second] + ' 候补结束，未扣款。'
        }
      }
      await snapshot(r)
      if (disposed) return
      if (step.value === 3 && !order(first)?.offered) throw Error('候补未能递补，请重新开场')
      if (step.value === 5 && report.value?.used !== 1) throw Error('未能确认核销，请检查服务')
      log.value.push(line)
      ++step.value
      if (finished.value) {
        pause()
        // Outbox notifications are asynchronous, not inferred from the click sequence.
        timer = window.setTimeout(() => {
          if (round === r) void snapshot(r).catch(() => {})
        }, 1600)
      } else if (playing.value && !disposed) timer = window.setTimeout(advance, 2350)
    } catch (e) {
      pause()
      error.value = (e as Error).message
    } finally {
      busy.value = false
    }
  }
  function play() {
    if (playing.value) {
      pause()
      return
    }
    if (busy.value) return
    if (finished.value || error.value) {
      pause()
      round = undefined
      step.value = 0
      people.value = []
      report.value = undefined
      log.value = []
      error.value = ''
      winner.value = -1
      queue.value = []
    }
    playing.value = true
    void advance()
  }
  return { step, busy, playing, error, roles, report, log, finished, advance, play }
}
