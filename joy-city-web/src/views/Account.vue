<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ChevronRight,
  ClipboardList,
  CalendarDays,
  WalletCards,
  Ticket,
  Heart,
  History,
  Bell,
  MessageCircle,
  Gift,
  NotebookPen,
  LogOut,
  Settings2,
} from '@lucide/vue'
import ImagePicker from '../components/ImagePicker.vue'
import { useCity } from '../stores/city'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import { useVenue } from '../stores/venue'
import { orderLink, when } from '../api/venue'
import { account } from '../api/account'
import { timeLabel } from '../lib/date'
import { notify } from '../lib/local'
const s = useCity(),
  p = useSettings(),
  a = useAuth(),
  r = useRoute(),
  router = useRouter()
const v = useVenue()
const path = r.path
const menus = [
  ['我的订单', '/orders', ClipboardList],
  ['我的预约', '/bookings', CalendarDays],
  ['我的行程', '/explore', CalendarDays],
  ['我的券包', '/wallet', Ticket],
  ['生活账单', '/bills', WalletCards],
  ['收藏与关注', '/saved', Heart],
  ['浏览历史', '/history', History],
  ['积分商城', '/points', Gift],
  ['生活订阅', '/subscriptions', Bell],
  ['消息中心', '/messages', MessageCircle],
  ['我的笔记', '/circle?mine=1', NotebookPen],
  ['编辑资料', '/profile', Settings2],
] as const
const avatarFailed = ref(false)
const safeAvatar = computed(() => {
  const image = a.profile?.avatar
  return image && /^(https:\/\/|\/(?!\/))/i.test(image) && !image.includes('\\') ? image : ''
})
watch(safeAvatar, () => (avatarFailed.value = false))
const nick = ref(''),
  avatar = ref(''),
  saving = ref(false),
  error = ref('')
const avatarId = ref<number | null>(),
  uploading = ref(false)
const recent = computed(() =>
  s.me.history.map((k) => s.shops.find((x) => x.id === k)).filter((x) => !!x),
)
const saved = computed(() => s.notes.filter((n) => s.me.bookmarks.includes(n.id)))
const onlyUnread = ref(false)
const notices = computed(() => v.data?.notices.filter((n) => !onlyUnread.value || !n.read) || [])
const messages = computed(() => s.me.inbox.filter((n) => !onlyUnread.value || !n.read))
watch(
  () => a.profile,
  (user) => {
    nick.value = user?.nickname || ''
    avatar.value = user?.avatar || ''
    avatarId.value = undefined
  },
  { immediate: true },
)
async function save() {
  if (!nick.value || saving.value) return
  saving.value = true
  error.value = ''
  try {
    const owner = a.owner
    const user = await account.edit(nick.value, avatarId.value)
    if (owner !== a.owner) return
    a.profile = user
    await s.loadCatalog()
    notify('资料已保存')
    router.replace('/me')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    saving.value = false
  }
}
function markAll() {
  if (v.unread) void v.read()
  void s.readMessage()
}
</script>
<template>
  <div class="stack" v-if="path === '/me'">
    <section class="panel user between">
      <div class="line">
        <img
          class="avatar"
          v-if="safeAvatar && !avatarFailed"
          :src="safeAvatar"
          referrerpolicy="no-referrer"
          alt="头像"
          @error="avatarFailed = true"
        /><b v-else class="avatar">{{ a.profile?.nickname.charAt(0) || '悦' }}</b>
        <div>
          <h1>{{ a.pending ? '读取中…' : a.profile?.nickname || '城市访客' }}</h1>
          <p class="muted">
            {{ p.city
            }}<span v-if="a.profile">
              · {{ a.profile.phone.replace(/^(\d{3}).*(\d{3})$/, '$1****$2') }}</span
            >
          </p>
        </div>
      </div>
      <RouterLink class="primary" to="/login" v-if="!a.profile && !a.pending"
        >登录 / 注册</RouterLink
      ><button v-if="a.profile" @click="a.logout" class="ghost">
        <LogOut :size="16" />退出登录
      </button>
    </section>
    <div v-if="a.error" class="err">{{ a.error }} <button @click="a.restore">重新连接</button></div>
    <div class="account-totals panel">
      <RouterLink to="/wallet"
        ><b>{{ s.me.wallet.filter((c) => !c.order && c.until >= p.today).length }}</b
        >可用券</RouterLink
      >
      <RouterLink to="/points"
        ><b>{{ s.points }}</b
        >积分</RouterLink
      >
      <RouterLink to="/saved"
        ><b>{{ s.me.following.length }}</b
        >关注</RouterLink
      >
      <RouterLink to="/messages"
        ><b>{{ v.unread + s.me.inbox.filter((x) => !x.read).length }}</b
        >未读消息</RouterLink
      >
    </div>
    <div class="menus">
      <RouterLink v-for="[name, url, icon] in menus" class="panel between" :to="url">
        <span class="line"><component :is="icon" :size="20" class="accent" />{{ name }}</span
        ><ChevronRight :size="16"
      /></RouterLink>
    </div>
  </div>
  <div class="narrow stack" v-else-if="path === '/profile'">
    <form v-if="a.profile" class="panel stack" @submit.prevent="save">
      <h1>编辑个人资料</h1>
      <label class="field"
        >昵称<input v-model.trim="nick" required maxlength="180" class="input"
      /></label>
      <ImagePicker
        label="上传头像"
        :src="avatar"
        @change="
          (id, url) => {
            avatarId = id
            avatar = url
          }
        "
        @pending="uploading = $event"
      />
      <p class="err" v-if="error">{{ error }}</p>
      <button class="primary" :disabled="saving || uploading || !nick">保存修改</button>
    </form>
    <div class="empty" v-else>
      登录后可修改资料<RouterLink class="primary" to="/login">前往登录</RouterLink>
    </div>
  </div>
  <div class="narrow stack" v-else-if="path === '/messages'">
    <div class="between">
      <h1>消息中心</h1>
      <div class="actions">
        <button @click="onlyUnread = !onlyUnread" class="light">
          {{ onlyUnread ? '全部消息' : '仅看未读' }}</button><button class="ghost" @click="markAll">
          全部已读
        </button>
      </div>
    </div>
    <p v-if="v.error" class="err">预约消息同步失败 · {{ v.error }}</p>
    <RouterLink
      v-for="n of notices"
      :key="'venue-' + n.id"
      :to="orderLink(n.orderId)"
      @click="!n.read && v.read(n.id)"
      class="panel list"
    >
      <div class="between">
        <h3><span v-if="!n.read" class="accent">● </span>{{ n.title }}</h3>
        <small>场馆预约 · {{ when(n.created) }}</small>
      </div>
      <p class="muted">{{ n.body }}</p>
    </RouterLink>
    <RouterLink
      v-for="msg of messages"
      :key="msg.id"
      :to="msg.path"
      @click="!msg.read && s.readMessage(msg.id)"
      class="panel list"
      ><div class="between">
        <h3><span v-if="!msg.read" class="accent">● </span>{{ msg.title }}</h3>
        <small>{{ timeLabel(msg.time) }}</small>
      </div>
      <p class="muted">{{ msg.body }}</p></RouterLink
    >
    <p class="empty" v-if="!messages.length && !notices.length">没有未读消息</p>
    <RouterLink class="accent" to="/subscriptions">设置提醒 →</RouterLink>
  </div>
  <div class="narrow stack" v-else-if="path === '/subscriptions'">
    <h1>{{ p.city }} · 生活订阅</h1>
    <div class="panel stack">
      <div v-for="item of ['区域快讯', '优惠活动', '关注动态']" class="between">
        <div class="list">
          <h3>{{ item }}</h3>
          <small>{{
            item === '区域快讯'
              ? '城市公告'
              : item === '优惠活动'
                ? '新券与活动上线'
                : '订阅作者的新笔记'
          }}</small>
        </div>
        <button
          type="button"
          role="switch"
          :aria-label="item"
          :aria-checked="s.me.subscriptions.includes(item)"
          @click="s.subscribe(item)"
        >
          <i />
        </button>
      </div>
    </div>
    <section class="panel list">
      <h3>开抢提醒</h3>
      <div
        v-for="item of s.db.coupons.filter((x) => s.me.reminders.includes(x.id))"
        class="between"
      >
        {{ item.title }}<button class="accent" @click="s.remind(item.id)">取消提醒</button>
      </div>
      <RouterLink to="/coupons" class="accent">前往抢券中心 →</RouterLink>
    </section>
    <small>订单状态通知始终开启。</small>
  </div>
  <div class="stack" v-else-if="path === '/saved'">
    <h1>我的收藏与关注</h1>
    <div class="tiles">
      <section class="panel stack">
        <h2>商家 · {{ s.me.favorites.length }}</h2>
        <RouterLink
          v-for="shop in s.shops.filter((x) => s.me.favorites.includes(x.id))"
          :to="'/shop/' + shop.id"
          >{{ shop.name }} ›</RouterLink
        ><RouterLink to="/shops" class="accent">发现附近商家</RouterLink>
      </section>
      <section class="panel stack">
        <h2>笔记 · {{ saved.length }}</h2>
        <RouterLink v-for="n of saved" :to="'/note/' + n.id">{{ n.title }}</RouterLink><RouterLink
          to="/circle"
          class="accent"
          >逛悦享圈</RouterLink
        >
      </section>
      <section class="panel stack">
        <h2>关注 · {{ s.me.following.length }}</h2>
        <div class="between" v-for="author in s.me.authors">
          <RouterLink :to="'/author/' + author.id">{{ author.name }}</RouterLink><button
            @click="s.relate('FOLLOW', author.id)"
            class="muted"
          >
            取消关注
          </button>
        </div>
      </section>
    </div>
  </div>
  <div v-else-if="path === '/history'" class="stack narrow">
    <div class="between">
      <h1>浏览历史</h1>
      <button class="ghost" @click="s.clearHistory()">清空浏览记录</button>
    </div>
    <RouterLink v-for="x in recent" class="panel between" :to="'/shop/' + x.id"
      >{{ x.name }}<ChevronRight
    /></RouterLink>
    <div v-if="!recent.length" class="empty">
      暂无浏览记录<RouterLink class="light" to="/shops">逛逛商家</RouterLink>
    </div>
  </div>
</template>
<style scoped>
.user {
  padding: 32px;
  background: linear-gradient(125deg, var(--soft), var(--sky));
}
.avatar {
  object-fit: cover;
  width: 66px;
  height: 66px;
  background: var(--accent);
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 27px;
  color: white;
}
.account-totals {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  text-align: center;
  font-size: 13px;
}
.account-totals b {
  display: block;
  font-size: 24px;
  color: var(--accent);
}
.menus {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}
[role='switch'] {
  background: #ddd;
  border-radius: 32px;
  padding: 4px;
  width: 48px;
}
[role='switch'] i {
  display: block;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: white;
  transition: 0.2s;
}
[aria-checked='true'] {
  background: var(--accent);
}
[aria-checked='true'] i {
  transform: translateX(20px);
}
@media (max-width: 760px) {
  .menus {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }
  .menus a {
    padding: 14px 10px;
    font-size: 13px;
  }
  .menus .line {
    gap: 6px;
  }
  .user {
    padding: 20px;
  }
  .avatar {
    width: 44px;
    height: 44px;
    font-size: 20px;
  }
}
</style>
