import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import Home from './views/Home.vue'
const account = () => import('./views/Account.vue')
const browse = () => import('./views/Browse.vue')
const orders = () => import('./views/Orders.vue')
const wallet = () => import('./views/Wallet.vue')
const city = () => import('./views/CityGuide.vue')
const community = () => import('./views/Community.vue')
const paths: [string, string, RouteRecordRaw['component']][] = [
  ['/', '首页', Home],
  ['/circle', '悦享圈', Home],
  ['/search', '搜索', Home],
  ['/note/:id', '笔记详情', community],
  ['/write', '发笔记', community],
  ['/author/:name', '博主主页', community],
  ['/login', '登录与注册', () => import('./views/Login.vue')],
  ['/me', '个人中心', account],
  ['/profile', '编辑资料', account],
  ['/saved', '我的收藏', account],
  ['/history', '浏览历史', account],
  ['/messages', '消息中心', account],
  ['/subscriptions', '生活订阅', account],
  ['/bills', '生活账单', account],
  ['/apply', '商家入驻', account],
  ['/shops', '附近商家', browse],
  ['/shop/:id', '商家详情', browse],
  ['/packages', '团购套餐', browse],
  ['/tickets', '景点购票', browse],
  ['/groups', '好友拼团', browse],
  ['/checkout/:id', '确认订单', orders],
  ['/orders', '我的订单', orders],
  ['/orders/:id', '订单详情', orders],
  ['/bookings', '我的预约', () => import('./views/VenuePage.vue')],
  ['/venues', '场馆预约', () => import('./views/VenuePage.vue')],
  ['/relay', '三人抢场演示', () => import('./views/Relay.vue')],
  ['/venue-desk', '场馆工作台', () => import('./views/VenueDesk.vue')],
  ['/coupons', '限时抢券', wallet],
  ['/wallet', '我的券包', wallet],
  ['/points', '积分商城', wallet],
  ['/news', '城市资讯', city],
  ['/article/:id', '资讯详情', city],
  ['/services', '便民服务', city],
  ['/explore', '城市探索', city],
  ['/facilities', '公共设施', city],
  ['/map', '生活地图', city],
  ['/:pathMatch(.*)*', '页面不存在', () => import('./views/Missing.vue')],
]
export const router = createRouter({
  history: createWebHashHistory(),
  routes: paths.map(([path, name, component]) => ({ path, name, component }) as RouteRecordRaw),
  scrollBehavior(_to, _from, saved) {
    return saved || { top: 0 }
  },
})
router.afterEach((to) => (document.title = String(to.name) + ' · 悦享同城 JoyCity'))
