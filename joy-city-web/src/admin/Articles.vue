<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElDialog, ElSwitch } from 'element-plus'
import { ArrowUp, Plus, Search, ArrowRight } from '@lucide/vue'
import { request } from '../api/account'
import { previewFile } from '../api/image'
import { useSettings } from '../stores/settings'
import type { Article } from '../data/city'
import { notify } from '../lib/local'
import ImagePicker from '../components/ImagePicker.vue'
import Landmark from '../components/Landmark.vue'

const p = useSettings(),
  city = p.city
const query = '?city=' + encodeURIComponent(city)
const items = ref<Article[]>([]),
  filter = ref('全部'),
  q = ref(''),
  visible = ref(false),
  busy = ref(false),
  uploading = ref(false)
const failure = ref(''),
  loading = ref(true)
const empty = (): Article => ({
  id: '',
  revision: 0,
  title: '',
  subtitle: '',
  category: '城市热点',
  body: '',
  featured: true,
  published: true,
})
const form = ref<Article>(empty())
const heroCount = computed(() => items.value.filter((n) => n.featured && n.published).length)
const rows = computed(() =>
  items.value.filter(
    (a) =>
      (a.title + a.subtitle + a.category).includes(q.value) &&
      (filter.value === '全部' ||
        (filter.value === '轮播中' && a.featured && a.published) ||
        (filter.value === '草稿' && !a.published)),
  ),
)
const previews = ref<Record<string, string>>({})
function dispose() {
  Object.values(previews.value).forEach((url) => URL.revokeObjectURL(url))
  previews.value = {}
}
let mounted = true
onUnmounted(() => {
  mounted = false
  dispose()
})
async function reload() {
  loading.value = true
  try {
    const data = await request<Article[]>('GET', '/admin/news' + query)
    if (!mounted) return
    items.value = data.map((a) => ({ ...a, featured: !!a.featured, published: !!a.published }))
    dispose()
    for (const a of data) {
      if (!a.published && a.coverId) {
        const url = await previewFile(a.coverId).catch(() => '')
        if (!mounted) {
          URL.revokeObjectURL(url)
          return
        }
        previews.value[a.id] = url
      }
    }
    failure.value = ''
  } catch (e) {
    failure.value = (e as Error).message
  } finally {
    loading.value = false
  }
}
onMounted(reload)
const image = (n: Article) => (n.published ? n.cover : previews.value[n.id])
const cover = ref('')
function open(n?: Article) {
  form.value = n ? { ...n } : empty()
  cover.value = n ? image(n) || '' : ''
  if (!n && heroCount.value >= 5) form.value.featured = false
  visible.value = true
}
function choose(id: number | null, src: string) {
  form.value.coverId = id
  cover.value = src
}
async function action(method: string, path: string, msg: string, body?: Article) {
  if (busy.value || uploading.value) return
  busy.value = true
  try {
    await request(
      method,
      '/admin/news' +
        path +
        query +
        (body ? '' : '&revision=' + items.value.find((n) => n.id === path.split('/')[1])?.revision),
      body,
    )
    visible.value = false
    notify(msg)
    await reload()
  } catch (e) {
    notify((e as Error).message)
  } finally {
    busy.value = false
  }
}
function save(n: Article) {
  if (!n.title || !n.subtitle || !n.body) return notify('请填写标题、摘要和正文')
  return action(
    n.id ? 'PUT' : 'POST',
    n.id ? '/' + n.id : '',
    n.published ? '已发布至' + city : '已存入草稿',
    n,
  )
}
function remove(n: Article) {
  if (confirm('确定删除「' + n.title + '」？')) void action('DELETE', '/' + n.id, '资讯已删除')
}
</script>
<template>
  <div class="stack">
    <section class="panel stack">
      <div class="between">
        <div>
          <h2>首页轮播 · {{ heroCount }} / 5</h2>
          <p class="muted">按顺序每 5 秒切换，点「了解详情」进入资讯正文。</p>
        </div>
        <button class="primary" @click="open()"><Plus :size="16" />新建资讯</button>
      </div>
      <div class="strip" v-if="heroCount">
        <button
          v-for="(n, i) of items.filter((a) => a.featured && a.published)"
          :key="n.id"
          class="mini"
          @click="open(n)"
        >
          <img v-if="n.cover" :src="n.cover" :alt="n.title" /><Landmark
            v-else
            :category="n.category"
          />
          <b>{{ i + 1 }} · {{ n.title }}</b>
        </button>
      </div>
    </section>
    <section class="panel stack">
      <div class="between">
        <div class="bar">
          <button
            class="pill"
            v-for="label in ['全部', '轮播中', '草稿']"
            :class="{ active: filter === label }"
            @click="filter = label"
          >
            {{ label }}
          </button>
        </div>
        <label class="search-line"
          ><Search :size="16" /><input
            v-model.trim="q"
            placeholder="搜索标题、摘要或分类"
            aria-label="搜索资讯"
        /></label>
      </div>
      <div v-if="failure" role="alert">
        {{ failure }} <button class="accent" @click="reload">重新加载</button>
      </div>
      <div v-else>
        <div v-for="n in rows" :key="n.id" class="between row">
          <div class="row-content">
            <img v-if="image(n)" :src="image(n)!" :alt="n.title" />
            <div class="list">
              <div class="line">
                <h3>{{ n.title }}</h3>
                <span class="status" :class="{ inactive: !n.published }">{{
                  n.published ? '已发布' : '草稿'
                }}</span><span class="badge" v-if="n.featured && n.published">首页轮播</span>
              </div>
              <p class="muted">{{ n.category }} · {{ n.subtitle }}</p>
            </div>
          </div>
          <div class="actions">
            <a v-if="n.published" :href="'./#/article/' + n.id" target="_blank" rel="noopener"
              >查看</a
            >
            <button v-if="n !== items[0]" @click="action('PUT', '/' + n.id + '/pin', '已置顶')">
              <ArrowUp :size="14" />置顶
            </button>
            <button class="accent" @click="open(n)">编辑</button>
            <button @click="save({ ...n, published: !n.published })">
              {{ n.published ? '撤下' : '发布' }}
            </button>
            <button class="danger" @click="remove(n)">删除</button>
          </div>
        </div>
        <p v-if="!rows.length" class="empty">
          {{ loading ? '正在加载资讯…' : '没有符合条件的资讯' }}
        </p>
      </div>
    </section>
    <ElDialog
      v-model="visible"
      :title="(form.id ? '编辑资讯' : '新建资讯') + ' · ' + city"
      width="min(960px,95vw)"
      align-center
      destroy-on-close
      :close-on-click-modal="false"
    >
      <form class="editor" @submit.prevent="save(form)">
        <div class="stack">
          <label class="field"
            >标题<input
              class="input"
              v-model.trim="form.title"
              required
              maxlength="56"
              placeholder="一句话说清这次活动"
          /></label>
          <label class="field"
            >分类<select class="input" v-model="form.category">
              <option
                v-for="c of [
                  '城市热点',
                  '民生通知',
                  '交通出行',
                  '政策公告',
                  '街区指南',
                  '周末指南',
                  '限时活动',
                ]"
                :key="c"
              >
                {{ c }}
              </option>
            </select></label
          >
          <label class="field"
            >摘要<input
              class="input"
              v-model.trim="form.subtitle"
              required
              maxlength="90"
              placeholder="时间、地点或参与方式"
          /></label>
          <label class="field"
            >正文<textarea
              rows="8"
              class="input"
              v-model.trim="form.body"
              required
              maxlength="10000"
              placeholder="介绍具体安排与注意事项"
            />
          </label>
        </div>
        <div class="stack">
          <div class="between">
            <b>资讯封面</b
            ><label class="line"
              >首页轮播<ElSwitch aria-label="首页轮播" v-model="form.featured"
            /></label>
          </div>
          <ImagePicker
            :src="cover"
            label="上传封面"
            hint="拖入横图或点击选择，建议使用 16:9 横图"
            @change="choose"
            @pending="uploading = $event"
          />
          <b>{{ form.featured ? '首页轮播预览' : '详情页预览' }}</b>
          <div v-if="form.featured" class="banner-preview">
            <img v-if="cover" :src="cover" alt="轮播预览" /><Landmark
              v-else
              :category="form.category"
            />
            <div>
              <small>{{ city }}</small>
              <h2>{{ form.title || '资讯标题' }}</h2>
              <p>{{ form.subtitle || '活动摘要' }}</p>
              <span class="primary">了解详情 <ArrowRight :size="12" /></span>
            </div>
          </div>
          <div class="article-preview" v-else>
            <img v-if="cover" :src="cover" alt="封面" />
            <h3>{{ form.title || '资讯标题' }}</h3>
            <p>{{ form.subtitle }}</p>
          </div>
          <small class="muted" v-if="!cover && form.featured"
            >未选择图片时，轮播使用{{ city }}地标插画。</small
          >
          <div class="between">
            <label class="line"
              >立即发布<ElSwitch aria-label="立即发布" v-model="form.published"
            /></label>
            <div class="actions">
              <button class="ghost" type="button" @click="visible = false">取消</button>
              <button class="primary" :disabled="uploading || busy">
                {{ busy ? '正在保存…' : form.published ? '保存并发布' : '保存草稿' }}
              </button>
            </div>
          </div>
        </div>
      </form>
    </ElDialog>
  </div>
</template>
<style scoped>
.editor {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr);
  gap: 24px;
  align-items: start;
}
.strip {
  display: flex;
  overflow: auto;
  gap: 12px;
}
.mini,
.banner-preview {
  border-radius: 14px;
  position: relative;
  overflow: hidden;
  background: linear-gradient(110deg, var(--soft), var(--sky));
  text-align: left;
}
.mini {
  flex: 0 0 clamp(156px, 21%, 245px);
  height: 104px;
}
.mini :is(img, svg),
.banner-preview > :is(img, svg) {
  position: absolute;
  right: 0;
  bottom: 0;
  object-fit: cover;
  width: 100%;
  height: 100%;
}
.mini b {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  color: white;
  padding: 22px 10px 10px;
  background: linear-gradient(transparent, #14202bd1);
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.row-content,
.search-line {
  display: flex;
  align-items: center;
  gap: 12px;
}
.row-content > img {
  object-fit: cover;
  width: 82px;
  height: 58px;
  border-radius: 9px;
}
.search-line {
  padding: 8px 12px;
  border: 1px solid var(--line);
  border-radius: 12px;
  color: var(--muted);
}
.search-line input {
  border: 0;
  min-width: 0;
  outline: none;
}
.banner-preview {
  min-height: 188px;
  padding: 18px;
  color: var(--ink);
}
.banner-preview > :is(img, svg) {
  width: 65%;
  height: 100%;
  mask-image: linear-gradient(to right, transparent, black 38%);
}
.banner-preview > div {
  position: relative;
  width: 52%;
}
.banner-preview h2,
.banner-preview p {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
  margin: 7px 0;
  line-height: 1.4;
}
.banner-preview .primary {
  font-size: 12px;
  padding: 6px 12px;
}
.article-preview img {
  width: 100%;
  max-height: 190px;
  object-fit: contain;
}
@media (max-width: 770px) {
  .editor {
    grid-template-columns: 1fr;
  }
  .row-content {
    flex-wrap: wrap;
  }
}
</style>
