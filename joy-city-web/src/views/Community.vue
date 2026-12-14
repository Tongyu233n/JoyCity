<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Bookmark, Heart, Camera, Trash2, Send, Flag, MapPin, ImagePlus } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { useAuth } from '../stores/auth'
import { useCity, toggle } from '../stores/city'
import { categories, photo, type Topic, type PhotoKey } from '../data/city'
import { notify } from '../lib/local'
import { key } from '../lib/date'
import Missing from './Missing.vue'
import Photo from '../components/Photo.vue'
const s = useCity(),
  a = useAuth(),
  p = useSettings(),
  r = useRoute(),
  router = useRouter()
const note = computed(() => s.notes.find((x) => x.id === r.params.id))
const author = computed(() => String(r.params.name || note.value?.author || ''))
const works = computed(() => s.notes.filter((n) => n.author === author.value))
const comments = computed(() => s.db.comments.filter((c) => c.note === r.params.id && !c.hidden))
const shop = computed(() => s.shops.find((x) => x.id === note.value?.shop))
const reply = ref(''),
  flag = ref(''),
  reporting = ref(false),
  commentTarget = ref('')
function report(comment = '') {
  commentTarget.value = comment
  flag.value = ''
  reporting.value = true
}
const mutual = computed(() => {
  const other = works.value.find((n) => n.owner)?.owner
  const follows = other
    ? s.db.customers[other]?.following || []
    : ['小满在' + p.city, '圆圆吃不饱', '阿川的相机'].filter((name) => name !== author.value)
  return s.me.following.filter(
    (name) => follows.includes(name) && s.notes.some((n) => n.author === name),
  )
})
const picture = ref(''),
  title = ref(''),
  topic = ref<Topic>('美食'),
  content = ref(''),
  store = ref(s.shops.find((x) => x.id === r.query.shop)?.id || '')
const choices: PhotoKey[] = ['coffee', 'grill', 'lake', 'sky', 'forest', 'bread']
const alias = computed(() => (a.profile ? '城市旅人 ' + a.profile.id : '我'))
const processing = ref(false)
async function readImage(ev: Event) {
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  input.value = ''
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || file.size > 5 * 1024 * 1024)
    return notify('请选择 5 MB 以内的 JPG、PNG 或 WebP')
  processing.value = true
  try {
    const bitmap = await createImageBitmap(file)
    const scale = Math.min(1, 960 / Math.max(bitmap.width, bitmap.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(bitmap.width * scale))
    canvas.height = Math.max(1, Math.round(bitmap.height * scale))
    const ctx = canvas.getContext('2d')!
    ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    bitmap.close()
    picture.value = canvas.toDataURL('image/jpeg', 0.8)
  } catch {
    notify('图片读取失败，请更换文件')
  } finally {
    processing.value = false
  }
}
function publish() {
  if (!picture.value || !content.value || !title.value || processing.value) return
  const id = key()
  s.publish({
    id,
    title: title.value,
    author: alias.value,
    topic: topic.value,
    content: content.value,
    shop: store.value || undefined,
    likes: 0,
    near: true,
    height: 302,
    image: picture.value,
    owner: a.owner,
  })
  router.replace('/note/' + id)
}
function remove() {
  if (!window.confirm('确认删除这篇本地笔记吗？')) return
  s.db.publications = s.db.publications.filter((x) => x.id !== r.params.id || x.owner !== a.owner)
  s.db.comments = s.db.comments.filter((x) => x.note !== r.params.id)
  for (const person of Object.values(s.db.customers)) {
    person.bookmarks = person.bookmarks.filter((id) => id !== r.params.id)
    person.liked = person.liked.filter((id) => id !== r.params.id)
  }
  router.replace('/circle')
}
function comment() {
  if (!reply.value || !note.value) return
  s.db.comments.unshift({
    id: key(),
    owner: a.owner,
    author: alias.value,
    note: note.value.id,
    content: reply.value,
  })
  if (note.value.owner && note.value.owner !== a.owner)
    s.send('笔记收到新评论', reply.value, '/note/' + note.value.id, note.value.owner)
  reply.value = ''
}
function submitReport() {
  if (!flag.value || !note.value) return
  s.db.reports.unshift({
    id: key(),
    note: note.value.id,
    comment: commentTarget.value || undefined,
    reason: flag.value,
    closed: false,
  })
  reporting.value = false
  notify('已提交至本机管理工作台')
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
        <h3>笔记封面</h3>
        <label class="upload"
          ><Photo class="preview" v-if="picture" :src="picture" alt="笔记预览" /><span class="line"
            ><ImagePlus :size="18" />{{ picture ? '更换图片' : '选择照片' }}</span
          >
          <input type="file" accept="image/jpeg,image/png,image/webp" @change="readImage"
        /></label>
        <small>或选用一张示例照片</small>
        <div class="samples">
          <button
            v-for="name of choices"
            :aria-label="'示例封面 ' + name"
            :class="{ picked: picture === photo(name) }"
            type="button"
            @click="picture = photo(name)"
          >
            <Photo :src="photo(name)" :alt="name" />
          </button>
        </div>
        <small
          >内容仅保存在当前浏览器的本地演示区，其他使用本浏览器的人也能看到。请勿填写隐私信息。</small
        >
        <button class="primary" :disabled="!title || !content || !picture || processing">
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
      <button v-if="author !== alias" class="primary" @click="toggle(s.me.following, author)">
        {{ s.me.following.includes(author) ? '已关注' : '＋ 关注' }}
      </button>
    </div>
    <div class="tiles">
      <RouterLink v-for="n in works" class="panel list" :to="'/note/' + n.id"
        ><Photo :src="n.image" :alt="n.title" class="preview" />
        <h3>{{ n.title }}</h3>
        <small>{{ n.topic }} · {{ n.likes + Number(s.me.liked.includes(n.id)) }} 赞</small></RouterLink
      >
    </div>
    <section class="panel list" v-if="author !== alias">
      <h3>共同关注 · {{ mutual.length }}</h3>
      <div class="actions">
        <RouterLink
          v-for="name in mutual"
          :key="name"
          class="light"
          :to="'/author/' + encodeURIComponent(name)"
          >{{ name }}</RouterLink
        >
        <p class="muted" v-if="!mutual.length">暂无共同关注</p>
      </div>
    </section>
  </div>
  <article v-else-if="note" class="note panel">
    <Photo class="cover" :src="note.image" :alt="note.title" priority />
    <div class="body stack">
      <div class="between">
        <RouterLink :to="'/author/' + encodeURIComponent(author)" class="line"
          ><b class="avatar">{{ author[0] }}</b
          >{{ author }}</RouterLink
        >
        <button v-if="note.owner !== a.owner" class="light" @click="toggle(s.me.following, author)">
          {{ s.me.following.includes(author) ? '已关注' : '＋ 关注' }}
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
          @click="toggle(s.me.liked, note.id)"
        >
          <Heart :size="17" />{{ note.likes + Number(s.me.liked.includes(note.id)) }}
        </button>
        <button
          class="ghost"
          :aria-pressed="s.me.bookmarks.includes(note.id)"
          @click="toggle(s.me.bookmarks, note.id)"
        >
          <Bookmark :size="17" />{{ s.me.bookmarks.includes(note.id) ? '已收藏' : '收藏' }}
        </button>
        <button class="muted" v-if="!note.owner || note.owner !== a.owner" @click="report()">
          <Flag :size="15" /> 举报
        </button>
      </div>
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
          <b>{{ c.author }}</b
          ><button
            v-if="c.owner === a.owner"
            class="muted"
            @click="s.db.comments = s.db.comments.filter((v) => v.id !== c.id)"
          >
            删除</button
          ><button v-else class="muted" @click="report(c.id)">举报评论</button>
        </div>
        <p>{{ c.content }}</p>
      </div>
      <RouterLink class="accent" to="/write"><Camera :size="16" /> 分享我的城市生活</RouterLink>
    </div>
  </article>
  <Missing v-else />
</template>
<style scoped>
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
.samples {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.samples button {
  border-radius: 11px;
  overflow: hidden;
}
.samples :deep(img),
.samples :deep(.missing) {
  width: 100%;
  height: 68px;
}
.picked {
  outline: 3px solid var(--accent);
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
