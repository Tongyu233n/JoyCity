import test from 'node:test'
import assert from 'node:assert/strict'
import { dayKey, at, weekDay, inDateRange, countdown, money } from '../src/lib/date.ts'
import { eligible, canTransition, billItems, summarize } from '../src/data/trade.ts'

const now = Date.parse('2026-12-31T15:00:00Z')
test('按北京时间切换日、月、年，倒计时不出现负数', () => {
  assert.equal(dayKey(now), '2026-12-31')
  assert.equal(dayKey(now + 3600000), '2027-01-01')
  assert.equal(dayKey(now, 1), '2027-01-01')
  assert.equal(weekDay('2027-01-01'), '五')
  assert.equal(at('2027-01-01', 0), now + 3600000)
  assert.equal(countdown(60001), '01:01')
  assert.equal(countdown(-300), '00:00')
})
test('只接受预约范围内有效且未过去的日期', () => {
  const start = at('2026-02-26', 12)
  assert.equal(inDateRange('2026-02-29', start, 29), false)
  assert.equal(inDateRange('2026-02-31', start, 29), false)
  assert.equal(inDateRange('2026-02-25', start, 29), false)
  assert.equal(inDateRange('2026-03-27', start, 29), true)
  assert.equal(inDateRange('2026-03-28', start, 29), false)
  assert.equal(inDateRange('2026-02-26', start, 0), true)
})
test('优惠券按门槛、门店、到期日和订单占用状态判定', () => {
  const coupon = { id: '1', shop: 'cafe', threshold: 3000, discount: 800, until: '2026-12-31' }
  assert.ok(eligible(coupon, 'cafe', 3000, now))
  assert.ok(!eligible(coupon, 'cafe', 2999, now))
  assert.ok(!eligible(coupon, 'grill', 3000, now))
  assert.ok(!eligible({ ...coupon, order: '1' }, 'cafe', 3000, now))
  assert.ok(!eligible(coupon, 'cafe', 3000, now + 3600000))
  assert.ok(eligible({ ...coupon, shop: undefined }, 'grill', 3000, now))
})
test('订单终态不能重复处理，未付与拼团中不能核销', () => {
  const allowed = [
    '待支付-已取消',
    '待支付-待核销',
    '待支付-拼团中',
    '拼团中-已退款',
    '拼团中-待核销',
    '待核销-已退款',
    '待核销-已完成',
  ]
  const states = ['待支付', '拼团中', '待核销', '已退款', '已取消', '已完成']
  for (const a of states)
    for (const b of states)
      assert.equal(canTransition(a, b), allowed.includes(a + '-' + b), a + ' → ' + b)
})
test('账单按事件发生日归属，跨月退款及节省单独入账', () => {
  const list = [
    { amount: 2400, price: 4800, paid: now, used: now + 3600000 },
    { amount: 10900, price: 19800, paid: now, refund: now + 3600000 },
    { amount: 200, price: 300 },
  ]
  assert.deepEqual(summarize(billItems(list), '2026-12'), {
    paid: 13300,
    refunded: 0,
    saved: 0,
    count: 0,
  })
  assert.deepEqual(summarize(billItems(list), '2027'), {
    paid: 0,
    refunded: 10900,
    saved: 2400,
    count: 1,
  })
  assert.deepEqual(summarize(billItems(list), '2027-02'), {
    paid: 0,
    refunded: 0,
    saved: 0,
    count: 0,
  })
  assert.equal(money(299), '¥2.99')
  assert.equal(money(29900), '¥299')
  assert.equal(money(-55), '¥-0.55')
})
test('合并场馆、门票和拼团流水，核销不重复计算收入或支出', () => {
  const rows = billItems(
    [
      { id: '1', group: '开团', amount: 1500, price: 2000, paid: now, used: now },
      { id: '2', day: '2026-12-31', amount: 2300, price: 2300, paid: now },
    ],
    [
      { orderId: 3, created: new Date(now).toISOString(), kind: 'PAY', amount: 6800 },
      { orderId: 3, created: new Date(now).toISOString(), kind: 'USE', amount: 0 },
      { orderId: 4, created: new Date(now).toISOString(), kind: 'REFUND', amount: 3400 },
    ],
  )
  assert.deepEqual(summarize(rows, '2026-12'), {
    paid: 10600,
    refunded: 3400,
    saved: 500,
    count: 2,
  })
  assert.deepEqual([...new Set(rows.map((x) => x.category))].sort(), ['场馆', '拼团', '门票'])
})
import { defaultRules, member, validateRules } from '../src/data/membership.ts'
test('会员门槛必须从零递增，成长值到达门槛即升级', () => {
  const rules = defaultRules()
  assert.ok(validateRules(rules))
  assert.equal(member(rules.levels, 99).next.min, 100)
  assert.equal(member(rules.levels, 100).level.name, '生活探索者')
  assert.equal(member(rules.levels, 500).next, undefined)
  rules.levels[1].min = 500
  assert.ok(!validateRules(rules))
  rules.levels[1].min = 20
  rules.purchase.points = -1
  assert.ok(!validateRules(rules))
})
