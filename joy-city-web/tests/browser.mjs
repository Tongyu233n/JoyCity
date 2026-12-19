import { test, after, before } from 'node:test'
import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'
import { preview } from 'vite'

let browser, server, base
before(async () => {
  const executablePath = process.env.JOYCITY_BROWSER
  const channel = process.env.JOYCITY_CHANNEL || 'msedge'
  browser = await chromium.launch(executablePath ? { executablePath } : { channel })
  server = await preview({ preview: { host: '127.0.0.1', port: 0, strictPort: false, open: false } })
  base = 'http://127.0.0.1:' + server.httpServer.address().port
})
after(async () => {
  await browser?.close()
  await server?.close()
})

function flow(title, steps) {
  test(title, async () => {
    const context = await browser.newContext({
      viewport: { width: 1240, height: 920 },
      locale: 'zh-CN',
      timezoneId: 'Asia/Shanghai',
    })
    context.setDefaultTimeout(5200)
    const errors = []
    context.on('page', (page) => {
      page.on('pageerror', (err) => errors.push(err.message))
      page.on('dialog', (dialog) => dialog.accept())
    })
    // No test writes to MySQL or depends on public photo services.
    await context.route('**/*', (route) => {
      const url = new URL(route.request().url())
      if (url.origin !== base) return route.abort()
      if (url.pathname === '/api/v1/venue/mine')
        return route.fulfill({
          json: {
            code: 0,
            data: { now: new Date().toISOString(), orders: [], waiting: [], notices: [] },
          },
        })
      if (url.pathname.startsWith('/api/')) {
        errors.push('Unexpected API request ' + url.pathname)
        return route.abort()
      }
      return route.continue()
    })
    const user = await context.newPage()
    const admin = async (path) => {
      const page = await context.newPage()
      await consolePage(page, path)
      return page
    }
    try {
      await steps(user, admin)
      assert.deepEqual(errors, [])
    } catch (e) {
      if (errors.length) console.error('Browser errors:', errors)
      for (const p of context.pages())
        console.error(
          'Route:',
          p.url().split('#')[1],
          (
            await p
              .locator('main')
              .innerText({ timeout: 500 })
              .catch(() => '')
          ).slice(0, 300),
        )
      throw e
    } finally {
      await context.close()
    }
  })
}
const go = (p, path = '/') => p.goto(base + '/#' + path, { waitUntil: 'domcontentloaded' })
const consolePage = (p, path = '/') =>
  p.goto(base + '/admin.html#' + path, { waitUntil: 'domcontentloaded' })
const button = (p, name) => p.getByRole('button', { name, exact: typeof name === 'string' })
const byText = (p, text) => p.getByText(text, { exact: typeof text === 'string' }).first()
const see = async (p, text) => byText(p.locator('main'), text).waitFor()
const heading = (p, name) =>
  p
    .getByRole('heading', { name, exact: typeof name === 'string' })
    .first()
    .waitFor()
const link = (p, name) => p.getByRole('link', { name, exact: typeof name === 'string' }).first()
const field = (p, name) => p.getByLabel(name, { exact: true })
const form = (p) => p.locator('[role=dialog]:visible').last()
const database = (p) => p.evaluate(() => JSON.parse(localStorage.getItem('joycity:v1:demo'))['长春'])
async function fits(p) {
  await p.evaluate(
    () => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))),
  )
  const dimensions = await p.evaluate(() => [document.documentElement.scrollWidth, innerWidth])
  assert.equal(dimensions[0], dimensions[1], p.url() + ' viewport ' + dimensions.join('/'))
}

flow('城市、主题、轮播、搜索和图床故障时的封面', async (p) => {
  await go(p)
  await heading(p, '悦享星期五')
  await p.waitForFunction(
    () =>
      document.images.length >= 4 &&
      Array.from(document.images)
        .slice(0, 4)
        .every((i) => i.naturalWidth > 0 && i.src.startsWith('data:image/svg+xml')),
  )
  await heading(p, '城市快讯')
  await button(p, '暂停轮播').click()
  await button(p, '周末去哪儿').click()
  await heading(p, '周末去哪儿')
  await link(p, '了解详情').last().click()
  await heading(p, '周末去哪儿')
  await link(p, '查看城市路线').waitFor()
  await go(p)
  await field(p, '横幅切换城市').selectOption('杭州')
  await p.getByRole('img', { name: '杭州 · 雷峰塔' }).waitFor()
  await button(p, '切换冰雪主题').click()
  await p.reload()
  await p.locator('html.ice').waitFor()
  await field(p, '选择城市').selectOption('深圳')
  await p.getByRole('img', { name: '深圳 · 市中心天际线' }).waitFor()
  await field(p, '选择城市').selectOption('哈尔滨')
  await p.getByRole('img', { name: '哈尔滨 · 圣索菲亚教堂' }).waitFor()
  await field(p, '选择城市').selectOption('长春')
  await field(p, '全站搜索').fill('桂林路')
  await field(p, '全站搜索').press('Enter')
  await heading(p, /桂林路散步/)
  await field(p, '全站搜索').fill('火候')
  await field(p, '全站搜索').press('Enter')
  await link(p, /火候炭烤小馆/).waitFor()
  assert.equal(await field(p, '搜索内容').inputValue(), '火候')
})

flow('悦享圈发图文、互动、举报、隐藏与恢复', async (p, admin) => {
  await go(p, '/write')
  await p.getByPlaceholder('给今天的发现起个名字').fill('午后的湖畔')
  await p.getByPlaceholder(/分享你在/).fill('下午四点，终于等来了夕阳。')
  await button(p, '封面 lake').click()
  await button(p, '发布笔记').click()
  await heading(p, '午后的湖畔')
  await field(p, '评论').fill('好天气')
  await button(p, '发送').click()
  await see(p, '好天气')
  await button(p, '收藏').click()
  await go(p, '/saved')
  await link(p, '午后的湖畔').click()
  await button(p, '已收藏').click()
  await go(p, '/note/n0')
  await button(p, '举报').click()
  await p.getByPlaceholder('请输入举报原因').fill('内容举报')
  await button(p, '确认举报').click()
  const a = await admin('/content')
  await see(a, '举报原因 · 内容举报')
  await button(a, '隐藏并结案').click()
  await heading(p, '没找到这个页面')
  await button(a, '笔记').click()
  await button(a, '恢复笔记').click()
  await heading(p, /桂林路散步/)
  await link(p, /小满在长春/).click()
  await heading(p, /共同关注/)
  await go(p, '/circle')
  await button(p, '美食').click()
  await heading(p, /桂林路散步/)
  assert.equal(await p.locator('.masonry section').count(), 5)
})
flow('门店券下单、商户核销、评价回复与账单', async (p, admin) => {
  await go(p, '/coupons')
  const cafe = p.locator('.coupon').filter({ hasText: '木与光' })
  await button(cafe, '立即领取').click()
  assert.ok(await button(cafe, '已领取').isDisabled())
  await go(p, '/shop/cafe')
  await button(p, '收藏门店').click()
  await button(p, '到店打卡 +10').click()
  await link(p, '购买套餐').click()
  await see(p, '¥24')
  await button(p, '提交订单').click()
  await heading(p, '待支付')
  await button(p, /立即支付/).click()
  await heading(p, '待核销')
  const code = (await p.locator('.pass button').innerText()).trim()
  assert.match(code, /^[0-9A-F]{10}$/)
  const a = await admin('/merchant/orders')
  await field(a, '当前门店').selectOption('grill')
  await field(a, '核销码').fill(code)
  await button(a, '查验核销码').click()
  await byText(a, /核销码不匹配/).waitFor()
  await field(a, '当前门店').selectOption('cafe')
  await field(a, '核销码').fill(code)
  await button(a, '查验核销码').click()
  await button(a, '确认核销').click()
  await heading(p, '已完成')
  await p.getByPlaceholder('写下你的真实感受').fill('甜点很好吃')
  await button(p, '发布评价').click()
  await consolePage(a, '/merchant/reviews')
  await button(a, '回复评价').click()
  await a.getByPlaceholder('回复这条评价').fill('欢迎下次光临')
  await button(a, '发布回复').click()
  await see(p, '商家回复 · 欢迎下次光临')
  await link(p, '查看账单').click()
  await see(p, '节省 ¥24')
  const db = await database(p)
  assert.equal(db.orders.length, 1)
  assert.equal(
    db.customers.guest.ledger.reduce((n, e) => n + e.delta, 0),
    154,
  )
  assert.equal(db.reviews[0].reply, '欢迎下次光临')
})

flow('取消释放优惠券、拼团成团和申请退款', async (p) => {
  await go(p, '/coupons')
  await button(p.locator('.coupon').filter({ hasText: '火候' }), '立即领取').click()
  await go(p, '/checkout/grill')
  await see(p, '¥109')
  await button(p, '提交订单').click()
  await button(p, '取消订单').click()
  await heading(p, '已取消')
  assert.equal((await database(p)).customers.guest.wallet[0].order, undefined)
  await go(p, '/groups')
  await link(p, '我要开团').click()
  await button(p, '提交订单').click()
  await button(p, /立即支付/).click()
  await heading(p, '拼团中')
  const guest = await p.context().newPage()
  await guest.addInitScript(() => sessionStorage.setItem('joycity:session', 'group-member'))
  await guest.route('**/api/v1/me', (route) =>
    route.fulfill({ json: { code: 0, data: { id: 74, phone: '10000000074', nickname: '小林' } } }),
  )
  await go(guest, '/me')
  await heading(guest, '小林')
  await go(guest, '/groups')
  await link(guest, '参与拼团').click()
  await button(guest, '提交订单').click()
  await button(guest, /立即支付/).click()
  await heading(guest, '待核销')
  await heading(p, '待核销')
  await button(p, '申请退款').click()
  await heading(p, '已退款')
  await go(p, '/bills')
  await see(p, '实付 ¥99')
  await see(p, '退款 ¥99')
  await heading(p, '¥0')
})

flow('场馆关场、候补提醒、预约、取消与重复订场保护', async (p, admin) => {
  await go(p, '/venues?preview=1')
  await button(p, /明天/).click()
  const a = await admin('/merchant/slots')
  await button(a, /明天/).click()
  const cell = (page) => button(page, '19点1号场')
  await cell(a).click()
  await p.locator('.timetable button.busy').first().waitFor()
  await cell(p).click()
  await see(p, '候补中')
  await cell(a).click()
  await go(p, '/messages')
  await heading(p, /候补场次已开放/)
  await link(p, /候补场次已开放/).click()
  await heading(p, '待支付')
  await see(p, /候补递补订单/)
  assert.equal((await database(p)).orders.length, 1)
  await a.locator('[aria-label="19点1号场"]:disabled').waitFor()
  await button(p, '取消订单').click()
  await heading(p, '已取消')
  await a.locator('[aria-label="19点1号场"]:enabled').waitFor()
  await go(p, '/checkout/sport?day=xxx&slot=xxx/1/09')
  await see(p, /场次或活动暂不可用/)
})

flow('后台发布资讯、首页轮播、订阅提醒和跨城隔离', async (p, admin) => {
  await go(p)
  await heading(p, '悦享星期五')
  const a = await admin('/articles')
  await button(a, '新建资讯').click()
  await field(form(a), '标题').fill('春城书市')
  await field(form(a), '摘要').fill('周日南湖公园')
  await field(form(a), '正文').fill('来读一本喜欢的书。')
  await button(a, '保存并发布').click()
  await heading(p, '春城书市')
  await p
    .locator('.banner .copy')
    .filter({ hasText: '春城书市' })
    .getByRole('link', { name: '了解详情' })
    .click()
  await see(p, '来读一本喜欢的书。')
  await go(p, '/messages')
  await heading(p, /春城书市/)
  await field(a, '管理城市').selectOption('深圳')
  await p.locator('.city-switch').filter({ hasText: /^深圳/ }).waitFor()
  await heading(p, /欢迎来到悦享同城/)
  assert.equal(await p.getByText(/春城书市/).count(), 0)
  await field(p, '选择城市').selectOption('长春')
  await heading(p, '春城书市')
  await consolePage(a, '/audit')
  await see(a, /新增资讯「春城书市」/)
})

flow('商户入驻、审核、开业以及新增门店地图标记', async (p, admin) => {
  await go(p, '/apply')
  await field(p, '商户名称').fill('午后烘焙')
  await field(p, '首家门店').fill('午后小屋')
  await button(p, '提交入驻申请').click()
  await see(p, '待审核')
  const a = await admin('/applications')
  await button(a, '审核通过').click()
  await see(p, '已通过')
  await consolePage(a, '/merchant/shop')
  await field(a, '当前门店').selectOption({ label: '午后小屋（休息中）' })
  await field(a, '详细地址').fill('南湖路 23 号')
  await a.locator('.el-switch').click()
  await button(a, '保存门店').click()
  await link(a, '查看门店').waitFor()
  await go(p, '/shops')
  await heading(p, '午后小屋')
  await p.locator('.shop').filter({ hasText: '午后小屋' }).getByText('查看详情').click()
  await link(p, '查看地图').click()
  await heading(p, '午后小屋')
  await button(p, '午后小屋').waitFor()
  await fits(p)
})
flow('限时券、暂停发放、签到和积分兑换', async (p, admin) => {
  await go(p, '/points')
  await button(p, '每日签到 +5').click()
  await button(p, '兑换').first().click()
  await button(p, '已领取').waitFor()
  assert.equal(
    (await database(p)).customers.guest.ledger.reduce((n, e) => n + e.delta, 0),
    25,
  )
  const a = await admin('/offers')
  await button(a, '新建批次').click()
  await field(form(a), '优惠券名称').fill('南湖漫游券')
  await form(a).locator('select').selectOption({ label: '限时券' })
  await field(form(a), '延迟开抢（分钟）').fill('1')
  await button(a, '发布批次').click()
  await heading(a, '南湖漫游券')
  await go(p, '/coupons')
  const row = p.locator('.coupon').filter({ hasText: '南湖漫游券' })
  await button(row, '开抢提醒').click()
  await button(row, '取消提醒').waitFor()
  assert.ok(await button(row, '未开始').isDisabled())
  await button(a.locator('.row').filter({ hasText: '南湖漫游券' }), '暂停发放').click()
  await row.waitFor({ state: 'hidden' })
  await button(a.locator('.row').filter({ hasText: '南湖漫游券' }), '恢复发放').click()
  await row.waitFor()
})
flow('预约超时释放、未成团退款、跨日签到与恢复', async (p) => {
  await p.clock.install({ time: new Date('2026-12-15T09:30:00+08:00') })
  await go(p, '/venues?preview=1')
  await button(p, '19点1号场').click()
  await button(p, '确认场次').click()
  await button(p, '提交订单').click()
  await heading(p, '待支付')
  await p.clock.fastForward(301000)
  await heading(p, '已取消')
  await go(p, '/venues?preview=1')
  assert.equal(await button(p, '19点1号场').innerText(), '¥48')
  await go(p, '/groups')
  await link(p, '我要开团').click()
  await button(p, '提交订单').click()
  await button(p, /立即支付/).click()
  await heading(p, '拼团中')
  await p.clock.fastForward(1801000)
  await heading(p, '已退款')
  await go(p, '/points')
  await button(p, '每日签到 +5').click()
  await button(p, '今日已签到').waitFor()
  await p.clock.fastForward(86400000)
  await button(p, '每日签到 +5').click()
  await p.reload()
  await button(p, '今日已签到').waitFor()
  assert.equal((await database(p)).customers.guest.signs.length, 2)
})
flow('账号接口契约、恢复会话、个人资料、退出与 401 处理', async (p) => {
  const user = { id: 26, phone: '10000000001', nickname: '账号用户', status: 'ACTIVE', points: 0 }
  const session = { token: 'unit-fixture', userId: user.id, expiresIn: 7200 }
  const calls = []
  let expired = false
  await p.route('**/api/v1/**', async (route) => {
    const req = route.request()
    const path = new URL(req.url()).pathname.slice('/api/v1'.length)
    const method = req.method()
    calls.push(method + ' ' + path)
    const ok = (data) => route.fulfill({ json: { code: 0, message: '成功', data } })
    if (path === '/auth/codes') return ok({ success: true, devCode: '314159' })
    if (['/auth/login', '/auth/sms-login', '/auth/register'].includes(path)) {
      const request = req.postDataJSON()
      assert.equal(request.phone, user.phone)
      if (path !== '/auth/login') assert.equal(request.code, '314159')
      return ok(session)
    }
    assert.equal(req.headers().authorization, 'Bearer ' + session.token)
    if (expired) return route.fulfill({ status: 401, json: { code: 401, message: '登录已过期' } })
    if (path === '/venue/mine')
      return ok({ now: new Date().toISOString(), orders: [], waiting: [], notices: [] })
    if (path === '/me/history')
      return ok({
        items: [{ id: 1, targetId: 38, kind: 'VIEW', createdAt: '2026-10-10T07:15:00Z' }],
        total: 1,
      })
    if (path === '/me') {
      if (method === 'PATCH') user.nickname = req.postDataJSON().nickname
      return ok(user)
    }
    if (path === '/auth/logout') return ok({ success: true })
    return route.abort()
  })
  await go(p, '/login')
  await button(p, '注册').click()
  await field(p, '手机号').fill(user.phone)
  await field(p, '昵称').fill(user.nickname)
  await field(p, '密码').fill('test-only-password')
  await button(p, '获取验证码').click()
  await button(p, /填入验证码/).click()
  await p.locator('form .primary').click()
  await heading(p, user.nickname)
  await p.reload()
  await heading(p, user.nickname)
  await go(p, '/profile')
  await field(p, '昵称').fill('改名后的访客')
  await button(p, '保存修改').click()
  await heading(p, '改名后的访客')
  await go(p, '/history')
  await see(p, /门店 38/)
  await go(p, '/me')
  await button(p, '退出登录').click()
  await heading(p, '城市访客')
  assert.equal(await p.evaluate(() => sessionStorage.getItem('joycity:session')), null)
  for (const mode of ['密码登录', '验证码登录']) {
    await go(p, '/login')
    await p.locator('.bar').getByText(mode, { exact: true }).click()
    await field(p, '手机号').fill(user.phone)
    if (mode === '密码登录') await field(p, '密码').fill('test-only-password')
    else await p.getByPlaceholder('六位验证码').fill('314159')
    await p.locator('form .primary').click()
    await heading(p, user.nickname)
    if (mode === '密码登录') await button(p, '退出登录').click()
  }
  expired = true
  await p.reload()
  await heading(p, '城市访客')
  await p.waitForFunction(() => sessionStorage.getItem('joycity:session') === null)
  const storage = await p.evaluate(() => JSON.stringify(localStorage))
  for (const secret of [session.token, user.nickname, user.phone, 'test-only-password'])
    assert.ok(!storage.includes(secret))
  for (const expected of [
    'POST /auth/login',
    'POST /auth/codes',
    'POST /auth/register',
    'POST /auth/sms-login',
    'POST /auth/logout',
    'GET /me',
    'PATCH /me',
    'GET /me/history',
  ])
    assert.ok(calls.includes(expected), expected)
})
flow('手机、平板和桌面宽度无整页横向滚动', async (p, admin) => {
  await go(p)
  await heading(p, '悦享星期五')
  for (const width of [320, 360, 390, 720, 768, 821, 880, 957, 1024, 1091, 1212, 1341, 1440]) {
    await p.setViewportSize({ width, height: 844 })
    await fits(p)
  }
  await p.setViewportSize({ width: 360, height: 800 })
  await button(p, '快捷服务第2页').click()
  await p.locator('.pages-control button[aria-label="快捷服务第2页"][aria-pressed="true"]').waitFor()
  await link(p, '生活账单').click()
  await heading(p, '生活账单')
  for (const [route, title] of [
    ['/me', '个人中心'],
    ['/coupons', '限时抢券'],
    ['/points', '积分商城'],
    ['/write', '发笔记'],
    ['/map', '生活地图'],
    ['/venues?preview=1', '场馆预约'],
    ['/login', '登录与注册'],
    ['/shops', '附近商家'],
    ['/shop/cafe', '商家详情'],
    ['/checkout/cafe', '确认订单'],
    ['/circle', '悦享圈'],
    ['/note/n0', '笔记详情'],
    ['/news', '城市资讯'],
    ['/services', '便民服务'],
    ['/tickets', '景点购票'],
    ['/facilities', '公共设施'],
    ['/explore', '城市探索'],
    ['/orders', '我的订单'],
    ['/groups', '好友拼团'],
    ['/subscriptions', '生活订阅'],
    ['/messages', '消息中心'],
    ['/does-not-exist', '页面不存在'],
  ]) {
    await go(p, route)
    await p.waitForFunction((t) => document.title.startsWith(t + ' ·'), title)
    await fits(p)
  }
  const a = await admin('/')
  await a.setViewportSize({ width: 360, height: 800 })
  await a.locator('canvas').waitFor()
  await fits(a)
  for (const [path, title] of [
    ['/articles', '轮播与资讯'],
    ['/content', '社区管理'],
    ['/merchant/shop', '门店与套餐'],
    ['/merchant/slots', '场次管理'],
    ['/merchant/orders', '订单核销'],
    ['/merchant/offers', '优惠与拼团'],
  ]) {
    await consolePage(a, path)
    await heading(a, title)
    await fits(a)
  }
})

flow('限时抢券排队去重、刷新后结算与成长规则同步', async (p, admin) => {
  await p.clock.install({ time: new Date('2026-12-15T08:00:00+08:00') })
  await go(p, '/coupons')
  const batch = p.locator('.coupon').filter({ hasText: '悦享星期五' })
  await button(batch, '立即领取').click()
  await button(batch, '排队中').waitFor()
  await p.reload()
  await p.clock.fastForward(2000)
  await button(batch, '已领取').waitFor()
  const db = await database(p)
  assert.equal(db.coupons.find((x) => x.id === 'hundred').stock, 119)
  assert.equal(db.customers.guest.wallet.length, 1)
  assert.equal(db.claims.length, 1)
  const a = await admin('/membership')
  await a.getByLabel('获得积分').first().fill('20')
  await button(a, '保存规则').click()
  await go(p, '/points')
  await button(p, '每日签到 +20').click()
  await button(p, '今日已签到').waitFor()
  assert.equal((await database(p)).customers.guest.ledger[0].delta, 20)
})
flow('多用户按加入顺序递补，退出或释放只影响对应场次', async (p) => {
  await go(p, '/venues?preview=1')
  await button(p, /明天/).click()
  await button(p, '20点2号场').click()
  await button(p, '确认场次').click()
  await button(p, '提交订单').click()
  await heading(p, '待支付')
  const waiters = []
  for (const id of [2, 3]) {
    const user = await p.context().newPage()
    await user.addInitScript(() => sessionStorage.setItem('joycity:session', 'waiter-fixture'))
    await user.route('**/api/v1/me', (route) =>
      route.fulfill({
        json: { code: 0, data: { id, phone: '10000000002', nickname: '候补用户' + id } },
      }),
    )
    await go(user, '/me')
    await heading(user, '候补用户' + id)
    await go(user, '/venues?preview=1')
    await button(user, /明天/).click()
    await button(user, '20点2号场').click()
    await see(user, '候补中')
    await go(user, '/bookings?preview=1')
    await see(user, new RegExp('第 ' + (id - 1) + ' 位'))
    waiters.push(user)
  }
  await button(p, '取消订单').click()
  await link(waiters[0], /待支付/).click()
  await see(waiters[0], /候补递补订单/)
  await see(waiters[1], /第 1 位/)
  await button(waiters[0], '取消订单').click()
  await link(waiters[1], /待支付/).click()
  await see(waiters[1], /候补递补订单/)
  const db = await database(p)
  assert.equal(db.queue.length, 0)
  assert.deepEqual(
    db.orders.map((x) => [x.owner, x.status]),
    [
      ['account-3', '待支付'],
      ['account-2', '已取消'],
      ['guest', '已取消'],
    ],
  )
})
