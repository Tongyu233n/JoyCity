<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDialog, ElSwitch } from 'element-plus'
import { Plus, ArrowUp } from '@lucide/vue'
import { useCity } from '../stores/city'
import { useDesk } from './desk'
import { key } from '../lib/date'
import { notify } from '../lib/local'
import type { Article } from '../data/city'
const s = useCity(),
  d = useDesk()
const visible = ref(false),
  q = ref('')
const empty = (): Article => ({
  id: '',
  title: '',
  subtitle: '',
  category: '城市热点',
  body: '',
  featured: true,
  published: true,
})
const form = ref<Article>(empty())
const rows = computed(() =>
  s.db.articles.filter((x) => (x.title + x.subtitle + x.category).includes(q.value)),
)
function open(item?: Article) {
  form.value = item ? { ...item } : empty()
  visible.value = true
}
function save() {
  const x = { ...form.value }
  if (!x.title || !x.subtitle || !x.body) return notify('请填写完整的资讯')
  const prior = s.db.articles.find((item) => item.id === x.id)
  if (x.id && !prior) return notify('资讯已删除，请重新创建')
  if (x.featured && x.published && s.news.filter((n) => n.featured && n.id !== x.id).length >= 5)
    return notify('轮播最多 5 条，请先调整其他资讯')
  const send = x.published && !prior?.published
  if (prior) Object.assign(prior, x)
  else {
    x.id = key()
    s.db.articles.unshift(x)
  }
  if (send)
    s.broadcast(
      x.title,
      x.subtitle,
      '/article/' + x.id,
      x.category === '限时活动' ? '优惠活动' : '区域快讯',
    )
  d.log((prior ? '更新' : '新增') + '资讯「' + x.title + '」' + (x.published ? ' · 已发布' : ' · 草稿'))
  visible.value = false
  notify(x.published ? '已同步至用户端' : '已保存草稿')
}
function first(item: Article) {
  const rest = s.db.articles.filter((x) => x.id !== item.id)
  s.db.articles = [item, ...rest]
  d.log('置顶资讯「' + item.title + '」')
}
function discard(item: Article) {
  if (!window.confirm('确定删除「' + item.title + '」？已发送的站内信将无法打开此内容。')) return
  s.db.articles = s.db.articles.filter((x) => x.id !== item.id)
  d.log('删除资讯「' + item.title + '」')
}
</script>
<template>
  <div class="stack">
    <section class="panel stack">
      <div class="toolbar">
        <input
          class="input"
          placeholder="搜索标题、摘要或分类"
          aria-label="搜索资讯"
          v-model.trim="q"
        /><button class="primary" @click="open()"><Plus :size="16" />新建资讯</button>
      </div>
      <p class="muted">
        已发布的轮播每 5 秒切换，最多 5 条。首次发布或重新上架时，向对应订阅者发送站内信。
      </p>
      <div>
        <div v-for="n in rows" :key="n.id" class="between row">
          <div class="list">
            <div class="line">
              <h3>{{ n.title }}</h3>
              <span class="status" :class="{ inactive: !n.published }">{{
                n.published ? '已发布' : '草稿'
              }}</span
              ><span class="badge" v-if="n.featured">首页轮播</span>
            </div>
            <p class="muted">{{ n.category }} · {{ n.subtitle }}</p>
          </div>
          <div class="actions">
            <a v-if="n.published" :href="'./#/article/' + n.id" target="_blank" rel="noopener">预览</a
            ><button @click="first(n)" v-if="s.db.articles[0].id !== n.id">
              <ArrowUp :size="14" />置顶</button
            ><button class="accent" @click="open(n)">编辑</button
            ><button class="danger" @click="discard(n)">删除</button>
          </div>
        </div>
        <p v-if="!rows.length" class="empty">没有符合条件的资讯</p>
      </div>
    </section>
    <ElDialog
      v-model="visible"
      :title="form.id ? '编辑资讯' : '新建资讯'"
      width="565px"
      align-center
      destroy-on-close
    >
      <form class="stack" @submit.prevent="save">
        <label class="field"
          >标题<input
            class="input"
            v-model.trim="form.title"
            required
            maxlength="48"
            placeholder="横幅建议 7 字以内"
        /></label>
        <label class="field"
          >分类<select class="input" v-model="form.category">
            <option v-for="c in ['城市热点', '民生公告', '周末指南', '限时活动']" :key="c">
              {{ c }}
            </option>
          </select></label
        >
        <label class="field"
          >摘要<input class="input" v-model.trim="form.subtitle" required maxlength="70"
        /></label>
        <label class="field"
          >正文<textarea rows="5" class="input" v-model.trim="form.body" required maxlength="4000" />
        </label>
        <div class="between">
          <div class="line">首页轮播 <ElSwitch aria-label="首页轮播" v-model="form.featured" /></div>
          <div class="line">立即发布 <ElSwitch aria-label="立即发布" v-model="form.published" /></div>
        </div>
        <div class="actions">
          <button type="button" class="ghost" @click="visible = false">取消</button
          ><button class="primary">{{ form.published ? '保存并发布' : '保存草稿' }}</button>
        </div>
      </form>
    </ElDialog>
  </div>
</template>
