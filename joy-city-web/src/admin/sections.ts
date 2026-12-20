import {
  Medal,
  LayoutDashboard,
  Newspaper,
  MessageSquareWarning,
  ScrollText,
  Store,
  TicketPercent,
  ClipboardList,
  CalendarDays,
  MessagesSquare,
  ClipboardCheck,
  ShoppingBag,
} from '@lucide/vue'

const board = () => import('./Dashboard.vue')
const orders = () => import('./ManageOrders.vue')
const offers = () => import('./Offers.vue')
export const sections = [
  { path: '/', label: '平台概览', icon: LayoutDashboard, load: board },
  { path: '/articles', label: '轮播与资讯', icon: Newspaper, load: () => import('./Articles.vue') },
  {
    path: '/applications',
    label: '入驻审核',
    icon: ClipboardCheck,
    load: () => import('./Applications.vue'),
  },
  {
    path: '/content',
    label: '社区管理',
    icon: MessageSquareWarning,
    load: () => import('./Moderation.vue'),
  },
  { path: '/offers', label: '平台优惠券', icon: TicketPercent, load: offers },
  { path: '/membership', label: '会员与积分', icon: Medal, load: () => import('./Membership.vue') },
  { path: '/orders', label: '平台订单', icon: ClipboardList, load: orders },
  { path: '/audit', label: '操作日志', icon: ScrollText, load: () => import('./Audit.vue') },
  { path: '/merchant', label: '经营概览', icon: LayoutDashboard, load: board },
  {
    path: '/merchant/shop',
    label: '门店与套餐',
    icon: Store,
    load: () => import('./Storefront.vue'),
  },
  { path: '/merchant/offers', label: '优惠与拼团', icon: ShoppingBag, load: offers },
  { path: '/merchant/orders', label: '订单核销', icon: ClipboardList, load: orders },
  {
    path: '/merchant/slots',
    label: '场馆排期与核销',
    icon: CalendarDays,
    load: () => import('./VenueDesk.vue'),
  },
  {
    path: '/merchant/reviews',
    label: '评价回复',
    icon: MessagesSquare,
    load: () => import('./Reviews.vue'),
  },
]
