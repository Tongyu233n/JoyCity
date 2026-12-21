import axios from 'axios'

export interface Profile {
  id: number
  nickname: string
  avatar?: string | null
  phone: string
  status: 'ACTIVE' | 'DISABLED'
  points: number
  growth: number
  createdAt: string
  updatedAt: string
}
export interface Visit {
  id: number
  targetId: number
  kind: 'VIEW' | 'CLICK'
  createdAt: string
}
export interface Session {
  token: string
  expiresIn: number
  userId: number
}
interface Envelope<T> {
  code: number
  message: string
  data: T
}

const http = axios.create({ baseURL: '/api/v1', timeout: 10000 })
export const portal = location.pathname.endsWith('/admin.html')
  ? 'PLATFORM'
  : location.pathname.endsWith('/merchant.html')
    ? 'MERCHANT'
    : 'USER'
const tokenKey = portal === 'USER' ? 'joycity:session' : 'joycity:staff:' + portal
export const token = () => sessionStorage.getItem(tokenKey)
export const storeToken = (value?: string) =>
  value ? sessionStorage.setItem(tokenKey, value) : sessionStorage.removeItem(tokenKey)
export class ApiError extends Error {
  constructor(
    message: string,
    public status: number,
  ) {
    super(message)
  }
}
export async function request<T>(
  method: string,
  url: string,
  data?: object,
  authorized: boolean | string = true,
  headers: Record<string, string> = {},
) {
  const current = typeof authorized === 'string' ? authorized : authorized ? token() : null
  try {
    const { data: body } = await http.request<Envelope<T>>({
      method,
      url,
      data,
      headers: current ? { ...headers, Authorization: 'Bearer ' + current } : headers,
    })
    if (typeof body !== 'object' || !body || body.code !== 0)
      throw new ApiError(body?.message || '接口未返回有效数据', 0)
    return body.data
  } catch (e) {
    if (!axios.isAxiosError(e)) throw e
    const status = e.response?.status || 0
    if (
      (status === 401 || (status === 403 && portal !== 'USER')) &&
      current &&
      token() === current
    ) {
      storeToken()
      window.dispatchEvent(new Event('joycity:expired'))
    }
    throw new ApiError(
      e.response?.data?.message ||
        (status === 429 ? '操作频繁，请稍后再试' : '连接失败，请稍后重试'),
      status,
    )
  }
}
export const account = {
  methods: () =>
    request<{ registration: boolean; smsLogin: boolean }>('GET', '/auth/methods', undefined, false),
  code: (phone: string) =>
    request<{ success: boolean; devCode?: string }>('POST', '/auth/codes', { phone }, false),
  register: (phone: string, password: string, nickname: string, code: string) =>
    request<Session>('POST', '/auth/register', { phone, password, nickname, code }, false),
  login: (phone: string, password: string) =>
    request<Session>('POST', '/auth/login', { phone, password }, false),
  sms: (phone: string, code: string) =>
    request<Session>('POST', '/auth/sms-login', { phone, code }, false),
  logout: () => request<{ success: boolean }>('POST', '/auth/logout'),
  me: () => request<Profile>('GET', '/me'),
  edit: (nickname: string, avatarId?: number | null) =>
    request<Profile>('PATCH', '/me', { nickname, avatarId, removeAvatar: avatarId === null }),
  history: (page = 1, size = 20) =>
    request<{ total: number; items: Visit[] }>('GET', '/me/history?page=' + page + '&size=' + size),
  visit: (targetId: number, kind: Visit['kind']) =>
    request<Visit>('POST', '/visits', { targetId, kind }),
}
