import assert from 'node:assert/strict'
import { randomInt, randomUUID } from 'node:crypto'
export const apiTarget = process.env.JOYCITY_API_TARGET || ''
assert.match(
  apiTarget,
  /^http:\/\/(127\.0\.0\.1|localhost):\d+$/,
  'JOYCITY_API_TARGET 须指向独立的本地测试实例',
)
export function credentials(role) {
  const phone = process.env['JOYCITY_TEST_' + role + '_PHONE']
  const password = process.env['JOYCITY_TEST_' + role + '_PASSWORD']
  assert.ok(phone && password, '请设置 ' + role + ' 测试账号的手机号和密码')
  return { phone, password, scope: role === 'ADMIN' ? 'PLATFORM' : 'MERCHANT' }
}
export const newAccount = () => ({
  phone: '18' + randomInt(100000000, 999999999),
  password: randomUUID(),
  nickname: '城市旅人',
})
export async function call(user, path, method = 'GET', data, expected = 200, key = randomUUID()) {
  const file = data instanceof FormData
  const response = await fetch(apiTarget + '/api/v1' + path, {
    method,
    headers: {
      ...(file ? {} : { 'Content-Type': 'application/json' }),
      'Idempotency-Key': key,
      ...(user ? { Authorization: 'Bearer ' + user.token } : {}),
    },
    body: file ? data : data ? JSON.stringify(data) : undefined,
    signal: AbortSignal.timeout(15000),
    redirect: 'error',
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
export async function register(profile = newAccount()) {
  const { devCode } = await call(null, '/auth/codes', 'POST', { phone: profile.phone })
  assert.ok(devCode, '需要在本机测试实例开启注册验证码')
  return call(null, '/auth/register', 'POST', { ...profile, code: devCode })
}
export async function loginStaff(p, base, role, path) {
  const acc = credentials(role)
  const html = role === 'ADMIN' ? 'admin' : 'merchant'
  await p.goto(base + '/' + html + '.html#' + path)
  await p.locator('input[type=tel]').fill(acc.phone)
  await p.locator('input[type=password]').fill(acc.password)
  await p.locator('form button.primary').click()
  await p.locator('.workspace').waitFor()
}
export async function venueShop() {
  const staff = await call(null, '/auth/staff', 'POST', credentials('VENUE'))
  try {
    const { shops } = await call(staff, '/staff/session')
    const venue = shops.find((v) => v.city === '长春' && v.category === '运动场馆')
    assert.ok(venue, '需要一个已认领长春场馆的测试商家')
    return { staff, venue }
  } catch (e) {
    await call(staff, '/staff/logout', 'POST')
    throw e
  }
}
