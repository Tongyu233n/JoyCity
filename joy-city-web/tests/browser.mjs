import { test, before, after } from 'node:test'
import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'
import { preview } from 'vite'
import { apiTarget, credentials, call, newAccount, loginStaff, register } from './support.mjs'

let browser, server, base
const issues = []
const staff = (role) => call(null, '/auth/staff', 'POST', credentials(role))
const city = '?city=长春'
const text = (p, s) => p.getByText(s, { exact: true }).first()
const button = (p, name) => p.getByRole('button', { name, exact: typeof name === 'string' })
const open = (p, path = '/') => p.goto(base + '/#' + path, { waitUntil: 'domcontentloaded' })
const dialog = (p) => p.getByRole('dialog')
const field = (p, label) => p.getByLabel(label, { exact: true })
const run = Date.now().toString().slice(-6)
const upload = (p, file) => p.locator('input[type=file]').first().setInputFiles(file)
let picture, user, userAccount
before(async () => {
  for (const role of ['ADMIN', 'STORE']) credentials(role)
  assert.equal((await call(null, '/auth/setup')).available, false, '请在测试实例创建管理员和门店')
  server = await preview({
    preview: { port: 0, host: '127.0.0.1', strictPort: false, open: false },
  })
  base = 'http://127.0.0.1:' + server.httpServer.address().port
  browser = await chromium.launch(
    process.env.JOYCITY_BROWSER
      ? { executablePath: process.env.JOYCITY_BROWSER }
      : { channel: process.env.JOYCITY_CHANNEL || 'msedge' },
  )
  const cover = await page()
  await open(cover)
  await cover.locator('.banner .controls').waitFor()
  picture = {
    name: 'city.png',
    mimeType: 'image/png',
    buffer: await cover.locator('.banner').screenshot(),
  }
  await cover.close()
  userAccount = newAccount()
  user = await register(userAccount)
})
after(async () => {
  await browser?.close()
  await server?.close()
  if (user) await call(user, '/auth/logout', 'POST')
  assert.deepEqual(issues, [])
})
async function page(width = 1340) {
  const p = await browser.newPage({
    viewport: { width, height: 920 },
    timezoneId: 'Asia/Shanghai',
    locale: 'zh-CN',
    reducedMotion: 'reduce',
  })
  p.setDefaultTimeout(12000)
  p.on('dialog', (d) => d.accept())
  p.on('pageerror', (e) => issues.push(e.message))
  p.on('response', (r) => {
    if (r.status() >= 500) issues.push(r.status() + ' ' + new URL(r.url()).pathname)
  })
  await p.route('https://**/*', (route) => route.abort())
  return p
}
async function fit(p, widths = [360, 768, 1024, 1340]) {
  for (const width of widths) {
    await p.setViewportSize({ width, height: 900 })
    await p.evaluate(
      () => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))),
    )
    assert.ok(
      await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1),
      p.url() + ' 宽度 ' + width,
    )
  }
}
async function signed(account = userAccount) {
  const p = await page()
  await open(p, '/login')
  await p.getByLabel('手机号').fill(account.phone)
  await p.locator('input[type=password]').fill(account.password)
  await p.locator('form.login button.primary').click()
  await p.locator('.account-totals').waitFor()
  return p
}
test('三端独立鉴权，普通账号不能进入任一工作台，管理员不能从用户端登录', async () => {
  const p = await signed()
  assert.equal(await p.locator('a[href*="admin.html"],a[href*="merchant.html"]').count(), 0)
  for (const [html, path] of [
    ['admin', 'articles'],
    ['merchant', 'merchant/orders'],
  ]) {
    await p.goto(base + '/' + html + '.html#/' + path)
    await p.locator('input[type=tel]').waitFor()
    assert.equal(await p.locator('.workspace').count(), 0)
    await p.locator('input[type=tel]').fill(userAccount.phone)
    await p.locator('input[type=password]').fill(userAccount.password)
    await p.locator('form button.primary').click()
    await p.locator('[role=alert]').waitFor()
    assert.equal(await p.locator('.workspace').count(), 0)
  }
  await call(null, '/admin/news' + city, 'GET', undefined, 401)
  await call(user, '/admin/news' + city, 'GET', undefined, 403)
  await call(user, '/staff/session', 'GET', undefined, 403)
  await call(null, '/auth/login', 'POST', credentials('ADMIN'), 403)
  await call(null, '/auth/sms-login', 'POST', { phone: userAccount.phone, code: '000000' }, 403)
  // The same number is on its cooldown directly after registering.
  await call(null, '/auth/codes', 'POST', { phone: userAccount.phone }, 429)
  const admin = await staff('ADMIN')
  await call(admin, '/me', 'GET', undefined, 403)
  await call(admin, '/staff/logout', 'POST')
  await call(admin, '/staff/session', 'GET', undefined, 401)
  await p.close()
})
test('新建带封面的轮播，草稿对外不可读，发布后可从首页进入，撤回后图片失效', async () => {
  const p = await page(),
    publicPage = await page(),
    admin = await staff('ADMIN')
  const title = '湖畔读书会 ' + run
  let id
  try {
    const bad = new FormData()
    bad.append('file', new Blob(['broken'], { type: 'image/png' }), 'invalid.png')
    await call(admin, '/files', 'POST', bad, 400)
    await loginStaff(p, base, 'ADMIN', '/articles')
    await button(p, '新建资讯').click()
    const editor = dialog(p)
    await editor.locator('input.input').nth(0).fill(title)
    await editor.locator('input.input').nth(1).fill('周六下午，相约公园的湖边书屋')
    await editor.locator('textarea').fill('带一本喜欢的书，沿着湖边散步。')
    await upload(editor, picture)
    await editor.locator('.picker img').waitFor()
    await editor.locator('.el-switch').last().click()
    await button(editor, '保存草稿').click()
    const row = p.locator('.row').filter({ hasText: title })
    await row.waitFor()
    const item = (await call(admin, '/admin/news' + city)).find((x) => x.title === title)
    id = item.id
    assert.ok(item.coverId)
    const coverStatus = async () => (await fetch(apiTarget + item.cover)).status
    assert.equal(await coverStatus(), 404)
    await call(null, '/news/' + id, 'GET', undefined, 404)
    await button(row, '发布').click()
    await text(row, '已发布').waitFor()
    assert.equal(await coverStatus(), 200)
    await open(publicPage)
    await publicPage.locator('.banner-photo').waitFor()
    await publicPage.locator('.banner a[href="#/article/' + id + '"]').click()
    await publicPage.waitForFunction(
      () => document.querySelector('article.narrow img')?.naturalWidth > 0,
    )
    await button(row, '撤下').click()
    await text(row, '草稿').waitFor()
    assert.equal(await coverStatus(), 404)
    await button(row, '删除').click()
    await row.waitFor({ state: 'detached' })
    id = null
    await button(p, '退出登录').click()
    await p.reload()
    await p.locator('input[type=tel]').waitFor()
  } finally {
    const draft = (await call(admin, '/admin/news' + city)).find(
      (x) => x.id === id || x.title === title,
    )
    if (draft)
      await call(admin, '/admin/news/' + draft.id + city + '&revision=' + draft.revision, 'DELETE')
    await call(admin, '/staff/logout', 'POST')
    await p.close()
    await publicPage.close()
  }
})
test('用户浏览首页和悦享圈、切换城市和主题、安排行程与收藏门店', async () => {
  const p = await signed()
  await open(p)
  await p.locator('.quick-grid').first().waitFor()
  assert.equal(await p.locator('.masonry').count(), 0)
  await button(p, '切换冰雪主题').click()
  await p.locator('html.ice').waitFor()
  await p.getByLabel('选择城市', { exact: true }).selectOption({ label: '杭州' })
  await p.locator('.banner svg[aria-label^="杭州"]').first().waitFor()
  await p.getByLabel('选择城市', { exact: true }).selectOption({ label: '长春' })
  await fit(p)
  await open(p, '/circle')
  await p.locator('.masonry section').first().waitFor()
  assert.equal(await p.locator('.quick-grid').count(), 0)
  await fit(p)
  const store = (await call(null, '/shops' + city)).find((x) => x.category === '美食')
  await open(p, '/shop/' + store.id)
  await button(p, '收藏门店').click()
  await button(p, '已收藏').waitFor()
  await text(p, '加入我的行程').click()
  await p.locator('#plan-editor input[type=time]').fill('13:30')
  await button(p, '加入行程').click()
  await button(p, '13:30').click()
  await p.locator('#plan-editor input[type=time]').fill('14:00')
  await button(p, '保存时间').click()
  await button(p, '14:00').waitFor()
  await p.reload()
  await button(p, '14:00').waitFor()
  await button(p, '移除' + store.name).click()
  await button(p, '14:00').waitFor({ state: 'detached' })
  await p.close()
})
test('发布多图笔记，另一用户收藏、评论、举报，平台查看并处理', async () => {
  const writer = await signed(),
    readerAccount = newAccount(),
    session = await register(readerAccount)
  const reader = await signed(readerAccount),
    admin = await page()
  const title = '街角手记 ' + run,
    reason = '照片与文本不一致 ' + run
  let noteId
  try {
    await open(writer, '/write')
    await field(writer, '标题').fill(title)
    await writer.locator('textarea').fill('公园走到街角，遇见一场傍晚的小雨。')
    await upload(writer, [picture, { ...picture, name: 'park.png' }])
    await button(writer, '设为封面').click()
    await button(writer, '发布笔记').click()
    await writer.locator('article.note').waitFor()
    noteId = writer.url().split('/').at(-1)
    await button(writer, '下一张照片').click()
    await text(writer, '2 / 2').waitFor()
    await reader.goto(writer.url())
    await button(reader, '＋ 关注').click()
    await button(reader, '已关注').waitFor()
    await button(reader, '收藏').click()
    await button(reader, '已收藏').waitFor()
    await field(reader, '评论').fill('配图可以再说说吗？')
    await button(reader, '发送').click()
    await text(reader, '配图可以再说说吗？').waitFor()
    await button(reader, '举报').click()
    await reader.getByPlaceholder('请输入举报原因').fill(reason)
    await button(reader, '确认举报').click()
    await text(reader, '举报已提交').waitFor()
    await loginStaff(admin, base, 'ADMIN', '/content')
    const row = admin.locator('.row').filter({ hasText: reason })
    await button(row, '查看并处理').click()
    await dialog(admin).locator('textarea').fill('核实后移除内容')
    await button(dialog(admin), '下架并结案').click()
    await row.waitFor({ state: 'detached' })
    await call(null, '/notes/' + noteId, 'GET', undefined, 404)
    await button(admin, '笔记').click()
    await button(admin.locator('.row').filter({ hasText: title }), '查看').click()
    await dialog(admin).locator('textarea').fill('复核后恢复公开')
    await button(dialog(admin), '恢复公开').click()
    await text(admin, '已提交处理结果').waitFor()
    await dialog(admin).waitFor({ state: 'hidden' })
    await call(null, '/notes/' + noteId)
  } finally {
    if (noteId) await call(user, '/notes/' + noteId, 'DELETE')
    await call(session, '/auth/logout', 'POST')
    await Promise.all([writer.close(), reader.close(), admin.close()])
  }
})
test('申请开店、上传证照、平台退回补件并批准，商家首次登录', async () => {
  const profile = newAccount(),
    reg = await register(profile),
    applicant = await page(390),
    admin = await page()
  const name = '雨巷书咖 ' + run
  await applicant.goto(base + '/merchant.html#/apply')
  await applicant.locator('input[type=tel]').fill(profile.phone)
  await applicant.locator('input[type=password]').fill(profile.password)
  await button(applicant, '查看申请或填写资料').click()
  await field(applicant, '门店名称').fill(name)
  await field(applicant, '详细地址').fill('桂林路 ' + run + ' 号')
  await field(applicant, '营业执照主体名称').fill(name + '有限公司')
  await upload(applicant, picture)
  await button(applicant, '提交审核').click()
  await text(applicant, '待审核').waitFor()
  await call(null, '/auth/staff', 'POST', { ...profile, scope: 'MERCHANT' }, 403)
  await loginStaff(admin, base, 'ADMIN', '/applications')
  const row = admin.locator('.row').filter({ hasText: name }).filter({ hasText: '待审核' })
  await button(row, '查看资料').click()
  await dialog(admin).locator('img').waitFor()
  await dialog(admin).locator('textarea').fill('请补充清晰的证照')
  await button(dialog(admin), '退回补充').click()
  await row.waitFor({ state: 'detached' })
  await button(applicant, '刷新').click()
  await button(applicant, '补充资料并重新提交').click()
  assert.equal(await field(applicant, '门店名称').inputValue(), name)
  await upload(applicant, picture)
  await button(applicant, '提交审核').click()
  await text(applicant, '待审核').waitFor()
  await button(admin, '刷新').click()
  await button(row, '查看资料').click()
  await button(dialog(admin), '通过审核').click()
  await row.waitFor({ state: 'detached' })
  await button(applicant, '刷新').click()
  await text(applicant, '已通过').waitFor()
  await text(applicant, '登录管理这家店 →').click()
  await applicant.locator('input[type=tel]').fill(profile.phone)
  await applicant.locator('input[type=password]').fill(profile.password)
  await applicant.locator('form button.primary').click()
  await applicant.locator('.workspace').waitFor()
  assert.equal(await field(applicant, '当前门店').locator('option:checked').textContent(), name)
  await call(reg, '/auth/logout', 'POST')
  await admin.close()
  await applicant.close()
})
test('套餐下单、核销、评价回复，账单可筛选并导出', async () => {
  const buyer = await signed(),
    store = await page()
  const m = await staff('STORE'),
    shop = (await call(m, '/staff/session')).shops[0]
  await call(m, '/staff/logout', 'POST')
  await open(buyer, '/shop/' + shop.id)
  await text(buyer, '购买套餐').click()
  await button(buyer, '提交订单').click()
  await button(buyer, /立即支付/).click()
  const code = (await buyer.locator('.pass button').innerText()).trim()
  assert.match(code, /^[0-9A-F]{12}$/)
  await loginStaff(store, base, 'STORE', '/merchant/orders')
  await field(store, '核销码').fill(code)
  await button(store, '确认核销').click()
  await store
    .getByText(/核销成功/)
    .first()
    .waitFor()
  await buyer.reload()
  const content = '午后的座位安静 ' + run
  await buyer.getByPlaceholder('写下你的真实感受').fill(content)
  await button(buyer, '发布评价').click()
  await text(buyer, content).waitFor()
  await store.goto(base + '/merchant.html#/merchant/reviews')
  await button(store, '回复评价').first().click()
  await store.locator('textarea').fill('谢谢分享，欢迎再来！')
  await button(store, '发布回复').click()
  await store.locator('textarea').waitFor({ state: 'hidden' })
  await buyer.reload()
  await buyer.getByText(/商家回复.*欢迎再来/).waitFor()
  await open(buyer, '/bills')
  await button(buyer, '套餐').click()
  await field(buyer, '选取流水').selectOption({ label: '支付' })
  const file = buyer.waitForEvent('download')
  await button(buyer, '导出 CSV').click()
  assert.ok((await file).suggestedFilename().endsWith('.csv'))
  await fit(buyer)
  await buyer.close()
  await store.close()
})
