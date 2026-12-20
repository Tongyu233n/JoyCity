import { ref } from 'vue'
import { portal, request, storeToken, token } from '../api/account'

export interface Employee {
  userId: number
  nickname: string
  scope: 'PLATFORM' | 'MERCHANT'
  shops: { id: number; name: string; city: string; category: string }[]
}

export const merchantPortal = portal === 'MERCHANT'
export const landing = merchantPortal ? '/merchant' : '/'
export const employee = ref<Employee>()
export const pending = ref(false)
export const gateError = ref('')

export function reset() {
  employee.value = undefined
  storeToken()
}

export async function check() {
  const current = token()
  if (!current) {
    employee.value = undefined
    return false
  }
  try {
    const result = await request<Employee>('GET', '/staff/session')
    if (token() !== current) return false
    if (result.scope !== portal) throw Error('该账号没有此工作台的访问权限')
    employee.value = result
    gateError.value = ''
    return true
  } catch (e) {
    if (token() === current) {
      gateError.value = (e as Error).message
      reset()
    }
    return false
  }
}

export async function signIn(
  phone: string,
  password: string,
  setup?: { key: string; nickname: string },
) {
  reset()
  const s = await request<{ token: string }>(
    'POST',
    setup ? '/auth/setup' : '/auth/staff',
    { phone, password, ...(setup || { scope: portal }) },
    false,
  )
  storeToken(s.token)
  if (!(await check())) throw Error(gateError.value || '无法登录工作台')
}

export async function signOut() {
  const current = token()
  reset()
  if (current) await request('POST', '/staff/logout', undefined, current).catch(() => {})
}
