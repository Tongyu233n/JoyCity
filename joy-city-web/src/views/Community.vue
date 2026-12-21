<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Share2,
  Bookmark,
  Heart,
  Camera,
  Trash2,
  Send,
  Flag,
  MapPin,
  ImagePlus,
  ChevronRight,
  ChevronLeft,
  X,
} from '@lucide/vue'
import { useSettings, cities } from '../stores/settings'
import { useAuth } from '../stores/auth'
import { useCity, listNotes } from '../stores/city'
import { categories, type Topic, type Note } from '../data/city'
import { notify } from '../lib/local'
import { request, ApiError } from '../api/account'
import { upload } from '../api/image'
import Photo from '../components/Photo.vue'
import Missing from './Missing.vue'
const s = useCity(),
  a = useAuth(),
  p = useSettings(),
  r = useRoute(),
  router = useRouter()
const cached = computed(() => s.notes.find((x) => x.id === r.params.id))
const direct = ref<Note>(),
  notFound = ref(false),
  fetching = ref(!!r.params.id && !cached.value)
const note = computed(() => (notFound.value ? undefined : cached.value || direct.value))
const authorId = computed(() => String(r.params.name || note.value?.authorId || ''))
const works = computed(() => s.notes.filter((n) => n.authorId === authorId.value))
const author = computed(() => note.value?.author || works.value[0]?.author || '')
const shop = computed(() => s.shops.find((x) => x.id === note.value?.shop))
const gallery = computed(() => note.value?.images || []),
  index = ref(0)
const comments = ref<{ id: string; author: string; content: string; owner: string }[]>([])
const reply = ref(''),
  flag = ref(''),
  reporting = ref(false),
  commentTarget = ref('')
const title = ref(''),
  topic = ref<Topic>('美食'),
  content = ref(''),
  store = ref(String(r.query.shop || ''))
const processing = ref(false),
  files = ref<{ id: number; preview: string }[]>([]),
  error = ref('')
let alive = true
async function readImage(ev: Event) {
  const input = ev.target as HTMLInputElement
  const selected = Array.from(input.files || [])
  input.value = ''
  if (!selected.length || processing.value) return
  if (files.value.length + selected.length > 9) return notify('每篇笔记最多 9 张照片')
  processing.value = true
  error.value = ''
  try {
    for (const f of selected) {
      const x = await upload(f)
      if (!alive) {
        URL.revokeObjectURL(x.preview)
        break
      }
      files.value.push({ id: x.id, preview: x.preview })
    }
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    processing.value = false
  }
}
function drop(i: number) {
  URL.revokeObjectURL(files.value.splice(i, 1)[0].preview)
}
function first(i: number) {
  files.value.unshift(files.value.splice(i, 1)[0])
}
onUnmounted(() => {
  alive = false
  files.value.forEach((x) => URL.revokeObjectURL(x.preview))
})
async function publish() {
  if (processing.value || !files.value.length) return
  processing.value = true
  error.value = ''
  try {
    const pic = new Image()
    pic.src = files.value[0].preview
    await pic.decode()
    const result = await request<{ id: string }>('POST', '/notes', {
      title: title.value,
      content: content.value,
      topic: topic.value,
      shop: store.value ? Number(store.value) : null,
      files: files.value.map((x) => x.id),
      city: p.city,
      height: Math.round(Math.min(440, Math.max(190, (306 * pic.height) / pic.width))),
    })
    await s.loadCatalog()
    await router.replace('/note/' + result.id)
    notify('笔记已发布')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    processing.value = false
  }
}
async function remove() {
  if (
    note.value &&
    confirm('删除这篇笔记和评论？') &&
    (await s.act('/notes/' + note.value.id, undefined, 'DELETE', '已删除', true))
  )
    await router.replace('/circle')
}
async function load() {
  if (!r.params.id) return
  try {
    comments.value = await request('GET', '/notes/' + r.params.id + '/comments', undefined, false)
  } catch (e) {
    notify((e as Error).message)
  }
}
async function loadNote() {
  if (!r.params.id) return
  try {
    const n = await request<Note>('GET', '/notes/' + r.params.id, undefined, false)
    if (!alive) return
    if (n.city && cities.includes(n.city) && p.city !== n.city) {
      p.city = n.city
      return
    }
    direct.value = listNotes([n])[0]
    notFound.value = false
    if (cached.value) Object.assign(cached.value, direct.value)
    else if (n.city === p.city) s.notes.unshift(direct.value)
    await load()
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) {
      notFound.value = true
      s.notes = s.notes.filter((x) => x.id !== r.params.id)
    } else notify((e as Error).message)
  } finally {
    fetching.value = false
  }
}
onMounted(loadNote)
const shared = ref('')
async function share() {
  const url =
    location.origin +
    location.pathname +
    '#/note/' +
    note.value?.id +
    '?city=' +
    encodeURIComponent(p.city)
  try {
    await navigator.clipboard.writeText(url)
    notify('笔记链接已复制')
  } catch {
    shared.value = url
  }
}
async function comment() {
  if (
    reply.value &&
    note.value &&
    (await s.act(
      '/notes/' + note.value.id + '/comments',
      { content: reply.value },
      'POST',
      '',
      true,
    ))
  ) {
    reply.value = ''
    await load()
  }
}
async function erase(id: string) {
  if (await s.act('/comments/' + id, undefined, 'DELETE', '已删除', true)) await load()
}
function report(id = '') {
  if (!s.requireLogin()) return
  flag.value = ''
  commentTarget.value = id
  reporting.value = true
}
async function submitReport() {
  if (
    note.value &&
    flag.value &&
    (await s.act(
      '/reports',
      {
        kind: commentTarget.value ? 'COMMENT' : 'NOTE',
        targetId: Number(commentTarget.value || note.value.id),
        reason: flag.value,
      },
      'POST',
      '举报已提交',
    ))
  )
    reporting.value = false
}
</script>
<template>
  <form class="stack" v-if="r.path === '/write'" @submit.prevent="publish">
    <div class="between">
      <h1>发笔记</h1>
      <RouterLink to="/circle" class="ghost">返回悦享圈</RouterLink>
    </div>
    <div class="split">
      <div class="panel stack">
        <label class="field"
          >标题<input
            class="input"
            v-model.trim="title"
            maxlength="48"
            placeholder="给今天的发现起个名字"
            required
        /></label>
        <label class="field"
          >正文<textarea
            class="input"
            rows="9"
            maxlength="1800"
            v-model.trim="content"
            :placeholder="'分享你在' + p.city + '的生活片段…'"
            required
          ></textarea>
        </label>
        <div class="line">
          <label v-for="tag in categories" class="pill" :class="{ active: topic === tag }"
            ><input type="radio" v-model="topic" :value="tag" />{{ tag }}</label
          >
        </div>
        <label class="field"
          >关联商家<select v-model="store" class="input">
            <option value="">不关联</option>
            <option v-for="x in s.shops" :value="x.id">{{ x.name }}</option>
          </select></label
        >
      </div>
      <div class="panel stack">
        <div class="between">
          <h3>照片 · {{ files.length }} / 9</h3>
          <small>第一张作为封面</small>
        </div>
        <div class="gallery-edit" v-if="files.length">
          <div v-for="(x, i) of files" :key="x.id">
            <img :src="x.preview" :alt="'照片 ' + (i + 1)" />
            <button
              type="button"
              class="remove-img"
              :aria-label="'移除第' + (i + 1) + '张'"
              @click="drop(i)"
            >
              <X :size="15" />
            </button>
            <button type="button" @click="first(i)" :disabled="!i">
              {{ i ? '设为封面' : '封面' }}
            </button>
          </div>
        </div>
        <label v-if="files.length < 9" class="upload"
          ><span class="line"
            ><ImagePlus :size="18" />{{ processing ? '正在上传…' : '选择照片' }}</span
          >
          <small>支持多选，最多 9 张</small>
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            :disabled="processing"
            @change="readImage"
          />
        </label>
        <p role="alert" v-if="error" class="err">{{ error }}</p>
        <button class="primary" :disabled="!title || !content || !files.length || processing">
          <Send :size="16" />发布笔记
        </button>
      </div>
    </div>
  </form>
  <div v-else-if="r.params.name && works.length" class="stack">
    <div class="between">
      <h1>
        {{ author }} <small>· {{ works.length }} 篇笔记</small>
      </h1>
      <button
        v-if="works[0]?.owner !== a.owner"
        class="primary"
        @click="s.relate('FOLLOW', authorId)"
      >
        {{ s.me.following.includes(authorId) ? '已关注' : '＋ 关注' }}
      </button>
    </div>
    <div class="tiles">
      <RouterLink v-for="n in works" class="panel list" :to="'/note/' + n.id"
        ><Photo :src="n.image" :alt="n.title" class="preview" />
        <h3>{{ n.title }}</h3>
        <small>{{ n.topic }} · {{ n.likes }} 赞</small></RouterLink
      >
    </div>
  </div>
  <article v-else-if="note" class="note panel">
    <div class="gallery">
      <Photo class="cover" :src="gallery[index] || note.image" :alt="note.title" priority />
      <div v-if="gallery.length > 1" class="gallery-tools">
        <button
          aria-label="上一张照片"
          @click="index = (index + gallery.length - 1) % gallery.length"
        >
          <ChevronLeft />
        </button>
        <span>{{ index + 1 }} / {{ gallery.length }}</span>
        <button aria-label="下一张照片" @click="index = (index + 1) % gallery.length">
          <ChevronRight />
        </button>
      </div>
    </div>
    <div class="body stack">
      <div class="between">
        <RouterLink :to="'/author/' + authorId" class="line"
          ><b class="avatar">{{ author[0] }}</b
          >{{ author }}</RouterLink
        >
        <button v-if="note.owner !== a.owner" class="light" @click="s.relate('FOLLOW', authorId)">
          {{ s.me.following.includes(authorId) ? '已关注' : '＋ 关注' }}
        </button>
        <button v-else @click="remove" class="ghost"><Trash2 :size="15" />删除</button>
      </div>
      <h1>{{ note.title }}</h1>
      <p class="note-text">{{ note.content }}</p>
      <span class="accent">#{{ p.city }}　#{{ note.topic }}</span>
      <RouterLink v-if="shop" class="line place" :to="'/shop/' + shop.id"
        ><MapPin :size="18" />{{ shop.name }} · 查看门店 ›</RouterLink
      >
      <div class="actions">
        <button
          class="ghost"
          :aria-pressed="s.me.liked.includes(note.id)"
          @click="s.relate('LIKE', note.id)"
        >
          <Heart :size="17" />{{ note.likes }}
        </button>
        <button
          class="ghost"
          :aria-pressed="s.me.bookmarks.includes(note.id)"
          @click="s.relate('NOTE', note.id)"
        >
          <Bookmark :size="17" />{{ s.me.bookmarks.includes(note.id) ? '已收藏' : '收藏' }}
        </button>
        <button class="ghost" @click="share"><Share2 :size="16" />分享</button>
        <button class="muted" v-if="!note.owner || note.owner !== a.owner" @click="report()">
          <Flag :size="15" /> 举报
        </button>
      </div>
      <label v-if="shared" class="field"
        >分享链接<input
          readonly
          :value="shared"
          class="input"
          @focus="($event.target as HTMLInputElement).select()"
      /></label>
      <form v-if="reporting" class="line" @submit.prevent="submitReport">
        <strong>举报{{ commentTarget ? '评论' : '笔记' }}</strong
        ><input
          class="input"
          placeholder="请输入举报原因"
          v-model.trim="flag"
          required
          maxlength="150"
        /><button class="light">确认举报</button
        ><button type="button" class="ghost" @click="reporting = false">取消</button>
      </form>
      <h3 class="divider">评论 · {{ comments.length }}</h3>
      <form class="line" @submit.prevent="comment">
        <input
          class="input"
          style="flex: 1"
          aria-label="评论"
          v-model.trim="reply"
          placeholder="说点什么…"
          maxlength="500"
        /><button class="primary" :disabled="!reply">发送</button>
      </form>
      <div class="list" v-for="c in comments" :key="c.id">
        <div class="between">
          <b>{{ c.author }}</b><button
            v-if="c.owner === a.owner"
            class="muted"
            @click="erase(c.id)"
          >
            删除</button
          ><button v-else class="muted" @click="report(c.id)">举报评论</button>
        </div>
        <p>{{ c.content }}</p>
      </div>
      <RouterLink class="accent" to="/write"><Camera :size="16" /> 分享我的城市生活</RouterLink>
    </div>
  </article>
  <div class="empty" v-else-if="fetching">正在读取笔记…</div>
  <Missing v-else />
</template>
<style scoped>
.gallery {
  background: #171c20;
  display: grid;
  align-content: center;
  min-width: 0;
  position: relative;
}
.gallery-tools {
  display: flex;
  position: absolute;
  bottom: 15px;
  left: 50%;
  transform: translateX(-50%);
  gap: 16px;
  align-items: center;
  background: #0009;
  color: white;
  border-radius: 24px;
  padding: 6px 12px;
  font-size: 13px;
}
.gallery-edit {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}
.gallery-edit div {
  position: relative;
  text-align: center;
  font-size: 13px;
}
.gallery-edit img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: 12px;
}
.gallery-edit button {
  margin: 4px;
  color: var(--deep);
}
.gallery-edit .remove-img {
  background: #0009;
  color: white;
  padding: 5px;
  position: absolute;
  right: 4px;
  top: 4px;
  border-radius: 50%;
}

.note {
  padding: 0;
  display: grid;
  grid-template-columns: 52% 48%;
  overflow: hidden;
}
.body {
  padding: clamp(18px, 3vw, 44px);
}
.body h1 {
  font-size: 26px;
}
.cover {
  width: 100%;
  height: 100%;
  min-height: 400px;
  max-height: 80vh;
  object-fit: contain;
  background: #171c20;
  align-self: start;
}
.place {
  background: var(--base);
  padding: 14px;
  border-radius: 12px;
}
.avatar {
  display: grid;
  place-items: center;
  background: var(--soft);
  color: var(--deep);
  width: 39px;
  height: 39px;
  border-radius: 50%;
}
[aria-pressed='true'] {
  color: var(--deep);
  background: var(--soft);
}
.upload {
  display: grid;
  place-items: center;
  position: relative;
  min-height: 150px;
  background: var(--soft);
  gap: 8px;
  padding: 12px;
  color: var(--deep);
  border-radius: 16px;
}
.upload input {
  opacity: 0;
  inset: 0;
  position: absolute;
  width: 100%;
  cursor: pointer;
}
.preview {
  width: 100%;
  height: 230px;
  border-radius: 14px;
}
@media (max-width: 800px) {
  .note {
    grid-template-columns: minmax(0, 1fr);
  }
  .cover {
    min-height: 0;
    height: auto;
    max-height: 52vh;
  }
  .body h1 {
    font-size: 22px;
  }
}
</style>
