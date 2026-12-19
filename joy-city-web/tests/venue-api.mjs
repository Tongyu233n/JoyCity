import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'

const host = process.env.JOYCITY_API_TARGET || ''
assert.match(host, /^http:\/\/(127\.0\.0\.1|localhost):\d+$/)
async function call(user, path, method = 'GET', data, expected = 200, key = randomUUID()) {
  const response = await fetch(host + '/api/v1' + path, {
    method,
    headers: {
      ...(path === '/venue-demo/operator' ? { 'X-JoyCity-Demo': 'local' } : {}),
      'Content-Type': 'application/json',
      'Idempotency-Key': key,
      ...(user ? { Authorization: 'Bearer ' + user.token } : {}),
    },
    body: data ? JSON.stringify(data) : undefined,
    signal: AbortSignal.timeout(15000),
  })
  const body = await response.json()
  assert.equal(
    response.status,
    expected,
    method + ' ' + path + ' ' + response.status + ' ' + body.message,
  )
  if (expected === 200) assert.equal(body.code, 0)
  return body.data
}
// Run against an isolated local database. Only use slots provided by the development fixture.
const catalog = await call(null, '/venue/catalog?city=长春')
assert.ok(catalog.playground && catalog.venues[0]?.sample)
const shopId = catalog.venues[0].id
const day = new Date(Date.parse(catalog.now) + (24 + 8) * 3600000).toISOString().slice(0, 10)
const schedule = await call(null, '/venue/schedule/' + shopId + '?day=' + day)
const slots = schedule.slots.filter((s) => s.state === 'FREE' && s.waiting === 0 && s.price === 6800)
assert.ok(slots.length >= 2, '需要次日两个可预约的 68 元场次')
const [slotId, nextSlotId] = slots.map((s) => s.id)
const operator = await call(null, '/venue-demo/operator', 'POST')
const players = []
for (let i = 0; i < 3; i++) {
  const phone = '00' + Date.now()
  const { devCode } = await call(null, '/auth/codes', 'POST', { phone })
  assert.ok(devCode)
  players.push(
    await call(null, '/auth/register', 'POST', {
      phone,
      code: devCode,
      password: randomUUID(),
      nickname: '接口测试' + i,
    }),
  )
}
const mine = (user) => call(user, '/venue/mine')
const post = (user, path, status = 200, key) => call(user, path, 'POST', undefined, status, key)
const book = '/slots/' + slotId + '/book',
  join = '/slots/' + slotId + '/wait'
const report = '/merchant/venues/' + shopId + '/report?day=' + day
await call(null, '/venue/mine', 'GET', undefined, 401)
await call(players[0], report, 'GET', undefined, 403)
await post(operator, book, 404)
const baseline = await call(operator, report)

const stale = await fetch(host + '/api/v1' + book, {
  method: 'POST',
  headers: {
    Authorization: 'Bearer ' + players[0].token,
    'Idempotency-Key': randomUUID(),
    'X-Expected-Price': '999',
  },
})
assert.equal(stale.status, 409)
const attempts = await Promise.allSettled(players.map((u) => post(u, book)))
const winners = attempts.flatMap((v, i) => (v.status === 'fulfilled' ? [i] : []))
assert.equal(winners.length, 1)
for (const response of attempts)
  if (response.status === 'rejected') assert.equal(response.reason.actual, 409, response.reason.message)
const winner = players[winners[0]]
const [a, b] = players.filter((u) => u !== winner)
const first = (await mine(winner)).orders[0]
assert.equal(first.status, 'UNPAID')
const pay = '/orders/' + first.id + '/pay'
await post(b, pay, 404)
await call(operator, '/merchant/slots/' + slotId, 'PATCH', { open: false }, 409)
const requestId = randomUUID()
const payments = await Promise.all(Array.from({ length: 6 }, () => post(winner, pay, 200, requestId)))
assert.equal(payments.filter((v) => !v.replayed).length, 1)
await post(winner, pay, 409)
await post(winner, '/orders/' + first.id + '/refund', 409, requestId)
await post(a, join)
await post(a, join, 409)
await post(b, join)
assert.equal((await mine(b)).waiting[0].rank, 2)
await post(winner, '/orders/' + first.id + '/refund')
const offer = (await mine(a)).orders[0]
assert.ok(offer.offered)
assert.equal(offer.status, 'UNPAID')
assert.equal((await mine(b)).waiting[0].rank, 1)
assert.equal((await mine(winner)).orders[0].status, 'REFUNDED')
assert.equal((await call(operator, report)).netCents, baseline.netCents)
await post(a, '/orders/' + offer.id + '/pay')
const code = (await mine(a)).orders[0].code
assert.match(code, /^[A-F0-9]{12}$/)
const verify = (u, status, key) => call(u, '/merchant/verify', 'POST', { shopId, code }, status, key)
await verify(b, 403)
await verify(operator, 409)
const result = await call(operator, report)
assert.equal(result.netCents - baseline.netCents, 6800)
assert.equal(result.recoveredCents - baseline.recoveredCents, 6800)
assert.equal(result.recovered - baseline.recovered, 1)
assert.equal(result.cancellations - baseline.cancellations, 1)
await post(a, '/orders/' + offer.id + '/refund')
const last = (await mine(b)).orders[0]
assert.ok(last.offered && last.status === 'UNPAID')
await post(b, '/orders/' + last.id + '/cancel')
assert.equal((await mine(b)).waiting.length, 0)
assert.equal((await call(operator, report)).netCents, baseline.netCents)
console.log('✓ 并发锁场、价格校验、支付幂等、核销时间限制与退款对账')

const year = new Date(Date.parse(result.now) + 8 * 3600000).getUTCFullYear()
const ledger = '/venue/ledger?year=' + year
assert.deepEqual((await call(winner, ledger)).map((x) => x.kind).sort(), ['PAY', 'REFUND'])
assert.deepEqual((await call(a, ledger)).map((x) => x.kind).sort(), ['PAY', 'REFUND'])
let inbox = []
for (let i = 0; i < 20; i++) {
  inbox = (await mine(a)).notices
  if (inbox.length === 4) break
  await delay(500)
}
assert.equal(inbox.length, 4)
const notice = inbox.find((v) => v.title.includes('候补成功'))
assert.equal(notice.orderId, offer.id)
await post(b, '/messages/' + notice.id + '/read', 404)
await post(a, '/messages/' + notice.id + '/read')
assert.ok((await mine(a)).notices.find((v) => v.id === notice.id).read)
await post(a, '/venue/notices/read')
assert.ok((await mine(a)).notices.every((n) => n.read))
console.log('✓ Redis Stream 消息到达，已读状态按账号隔离')

const [x, y, z] = players
const wait = '/slots/' + nextSlotId + '/wait'
const hold = await post(x, '/slots/' + nextSlotId + '/book')
const position = await post(y, wait)
await post(z, wait)
await call(y, '/waiting/' + position.id, 'DELETE')
await post(y, wait)
assert.equal((await mine(y)).waiting[0].rank, 2)
await post(x, '/orders/' + hold.id + '/cancel')
const next = (await mine(z)).orders[0]
assert.ok(next.offered)
await post(z, '/orders/' + next.id + '/cancel')
assert.ok((await mine(y)).orders[0].offered)
await post(y, '/orders/' + (await mine(y)).orders[0].id + '/cancel')
const final = await call(operator, report)
for (const id of [slotId, nextSlotId]) assert.equal(final.slots.find((s) => s.id === id).state, 'FREE')
console.log('✓ 退出重排回到队尾，连续取消后顺延，队空后重新放号')
