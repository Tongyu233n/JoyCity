// Opt-in. Run only against a local sample database. Creates two synthetic accounts and order history.
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { chromium } from 'playwright-core'
import { preview } from 'vite'
const target = process.env.JOYCITY_API_TARGET
assert.match(
  target || '',
  /^http:\/\/(localhost|127\.0\.0\.1):\d+$/,
  'Set JOYCITY_API_TARGET to your loopback test instance',
)
const server = await preview({ preview: { port: 0, strictPort: false, host: '127.0.0.1', open: false } })
const base = 'http://127.0.0.1:' + server.httpServer.address().port
const executablePath = process.env.JOYCITY_BROWSER
const browser = await chromium.launch(
  executablePath ? { executablePath } : { channel: process.env.JOYCITY_CHANNEL || 'msedge' },
)
const errors = []
async function make(width = 1260) {
  const p = await browser.newPage({ viewport: { width, height: 920 }, timezoneId: 'Asia/Shanghai' })
  p.setDefaultTimeout(12000)
  p.on('dialog', (d) => d.accept())
  p.on('pageerror', (e) => errors.push(e.message))
  p.on('response', (r) => {
    if (r.status() >= 500) errors.push(r.status() + ' ' + new URL(r.url()).pathname)
  })
  await p.route('https://**/*', (route) => route.abort())
  return p
}
const go = (p, path) => p.goto(base + '/#/' + path, { waitUntil: 'domcontentloaded' })
const btn = (p, name) => p.getByRole('button', { name, exact: typeof name === 'string' })
const see = (p, name) => p.locator('main').getByText(name, { exact: true }).first().waitFor()
async function fits(p) {
  for (const width of [320, 390, 768, 1024, 1380]) {
    await p.setViewportSize({ width, height: 900 })
    await p.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))))
    assert.ok(
      await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1),
      p.url() + ' overflow at ' + width,
    )
  }
}
async function select(p, match) {
  await go(p, 'venues')
  await btn(p, /明天/).click()
  await btn(p, match).first().click()
  await btn(p, '登录后继续').click()
  await btn(p, '注册').click()
  await p.getByLabel('手机号').fill('00' + Date.now())
  await p.getByLabel('昵称').fill('验收球友')
  await p.getByLabel('密码', { exact: true }).fill(randomUUID())
  await btn(p, '获取验证码').click()
  await btn(p, /本机模拟验证码/).click()
  await p.locator('form .primary').click()
}
try {
  const a = await make(),
    b = await make(390),
    desk = await make(),
    demo = await make()
  await go(a, 'venues')
  await btn(a, /明天/).click()
  // The sample flag must be present before any changes are made.
  await a.getByText(/示例场馆/).waitFor()
  await btn(a, /18:00 .*¥/)
    .first()
    .waitFor()
  const label = await btn(a, /18:00 .*¥/)
    .first()
    .getAttribute('aria-label')
  const time = label.split(' ¥')[0]
  await go(a, '')
  await select(a, label)
  await btn(a, '确认锁场').click()
  await btn(a, /模拟支付/).click()
  await see(a, '待核销')
  await fits(a)
  await select(b, new RegExp(time + ' 候补'))
  await btn(b, '免费加入候补').click()
  await b.getByText('第 1 位').waitFor()
  await btn(a, '退订并退款').click()
  await see(a, '已退款')
  await btn(b, /模拟支付/).click()
  await see(b, '待核销')
  await go(b, 'messages')
  await b.getByRole('heading', { name: /候补成功，已为你锁场/ }).waitFor()
  await b.getByRole('heading', { name: /预约成功/ }).waitFor()
  await btn(b, '全部已读').click()
  await btn(b, '仅看未读').click()
  await see(b, '没有未读消息')
  await go(a, 'bills')
  await see(a, '退款 ¥68')
  await go(b, 'bookings')
  await btn(b, '退订并退款').click()
  await see(b, '已退款')
  console.log('✓ 两个独立会话完成注册回跳、锁场支付、免费候补、退款顺延、站内消息与跨页账单')
  await go(desk, 'venue-desk')
  await btn(desk, '体验示例场馆').click()
  await desk.getByLabel('营业日期').fill(new Date(Date.now() + 32 * 3600000).toISOString().slice(0, 10))
  await desk.getByText('已退款', { exact: true }).first().waitFor()
  await btn(desk, time + ' ¥68').click()
  const check = desk.getByLabel('开放该场次')
  await check.uncheck()
  await btn(desk, '保存排期').click()
  await btn(desk, time + ' 休场').click()
  await check.check()
  await btn(desk, '保存排期').click()
  await btn(desk, time + ' ¥68').waitFor()
  await fits(desk)
  await go(a, 'venues')
  await btn(a, /明天/).click()
  await btn(a, label).waitFor()
  await fits(a)
  console.log('✓ 示例商家查看退款记录、休场、重新开放与用户端同步')
  await go(demo, 'relay')
  await btn(demo, '分步体验').click()
  await btn(demo, '下一步').click()
  await see(demo, '候补第 1 位')
  await btn(demo, '继续演示').click()
  await btn(demo, '再来一轮').waitFor({ timeout: 25000 })
  await see(demo, '已核销')
  await see(demo, '候补结束')
  assert.equal(await demo.locator('aside').getByText('¥68', { exact: true }).count(), 2)
  assert.equal(await demo.evaluate(() => sessionStorage.getItem('joycity:session')), null)
  await fits(demo)
  console.log('✓ 三人演示独立核销、净收款与候补成交额核对，五档屏宽无整页横向滚动')
  assert.deepEqual(errors, [])
} catch (e) {
  console.error(errors)
  for (const c of browser.contexts())
    for (const p of c.pages()) {
      console.error(
        p.url().split('#').at(-1),
        (
          await p
            .locator('main')
            .innerText({ timeout: 500 })
            .catch(() => '')
        )
          .replace(/[0-9A-F]{6,}/g, '***')
          .slice(0, 200),
      )
    }
  throw e
} finally {
  await browser.close()
  await server.close()
}
