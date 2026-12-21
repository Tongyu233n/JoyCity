import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import 'element-plus/es/components/base/style/css'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/switch/style/css'
import '../styles/base.css'
import './workspace.css'
import App from './App.vue'
import { sections } from './sections'
import { check, employee, gateError, landing, merchantPortal, pending, reset } from './auth'
import { token } from '../api/account'

const routes = sections.filter((item) => item.path.startsWith('/merchant') === merchantPortal)
const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    {
      path: '/login',
      component: () => import('./SignIn.vue'),
      meta: { guest: true, label: '工作台登录' },
    },
    ...(merchantPortal
      ? [
          {
            path: '/apply',
            component: () => import('./Apply.vue'),
            meta: { guest: true, label: '申请入驻' },
          },
        ]
      : []),
    ...routes.map(({ path, label, load }) => ({ path, component: load, meta: { label } })),
    { path: '/:pathMatch(.*)*', redirect: landing },
  ],
  scrollBehavior: () => ({ top: 0 }),
})
const redirect = () => ({
  path: '/login',
  replace: true,
  query: { next: router.currentRoute.value.path },
})
router.beforeEach(async (to) => {
  if (to.meta.guest) return true
  if (await check()) return true
  return { path: '/login', query: { next: to.path }, replace: true }
})
router.afterEach((to) => {
  document.title = String(to.meta.label) + ' · 悦享同城' + (merchantPortal ? '商家端' : '平台端')
})
window.addEventListener('joycity:expired', () => {
  reset()
  gateError.value = '登录已过期或权限已变更，请重新登录'
  if (!router.currentRoute.value.meta.guest) void router.replace(redirect())
})
async function refresh() {
  if (document.hidden || router.currentRoute.value.meta.guest || !employee.value || pending.value)
    return
  pending.value = true
  try {
    if (!(await check()) && !token()) await router.replace(redirect())
  } finally {
    pending.value = false
  }
}
document.addEventListener('visibilitychange', refresh)
window.addEventListener('pageshow', (ev) => {
  if (ev.persisted) void refresh()
})
setInterval(refresh, 30000)
createApp(App).use(createPinia()).use(router).mount('#app')
