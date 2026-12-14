<script setup lang="ts">
import { ref, computed } from 'vue'
import { useCity, toggle } from '../stores/city'
import { useDesk } from './desk'
import { notify } from '../lib/local'
const s = useCity(),
  d = useDesk()
const tab = ref('待处理举报'),
  q = ref('')
const rows = computed(() => s.allNotes.filter((n) => (n.title + n.content + n.author).includes(q.value)))
const comments = computed(() => s.db.comments.filter((x) => (x.content + x.author).includes(q.value)))
const reports = computed(() => s.db.reports.filter((x) => x.closed === (tab.value === '已处理举报')))
function title(id: string) {
  return s.allNotes.find((n) => n.id === id)?.title || '已删除的笔记'
}
function hideNote(id: string) {
  const n = s.allNotes.find((n) => n.id === id)
  if (!n) return
  const hidden = toggle(s.db.moderated, id)
  const verb = hidden ? '隐藏' : '恢复'
  d.log(verb + '笔记 · ' + n.title)
  if (n.owner) s.send('笔记已' + verb, n.title, hidden ? '/circle' : '/note/' + id, n.owner)
}
function hideComment(id: string) {
  const c = s.db.comments.find((x) => x.id === id)
  if (!c) return
  c.hidden = !c.hidden
  d.log((c.hidden ? '隐藏' : '恢复') + '评论 · ' + title(c.note))
  s.send(c.hidden ? '评论已隐藏' : '评论已恢复', title(c.note), '/note/' + c.note, c.owner)
}
function close(id: string, hide: boolean) {
  const report = s.db.reports.find((x) => x.id === id && !x.closed)
  if (!report) return
  if (hide) {
    if (report.comment) {
      const c = s.db.comments.find((x) => x.id === report.comment)
      if (c && !c.hidden) hideComment(c.id)
    } else if (!s.db.moderated.includes(report.note)) hideNote(report.note)
  }
  report.closed = true
  d.log('处理举报 · ' + title(report.note) + (hide ? ' · 隐藏内容' : ' · 结案'))
  notify('已处理举报')
}
</script>
<template>
  <section class="panel stack">
    <div class="toolbar">
      <div class="bar">
        <button
          v-for="x of ['待处理举报', '已处理举报', '笔记', '评论']"
          :key="x"
          class="pill"
          :class="{ active: tab === x }"
          @click="
            tab = x
            q = ''
          "
        >
          {{ x }}
        </button>
      </div>
      <input
        class="input"
        v-if="!tab.endsWith('举报')"
        v-model.trim="q"
        placeholder="搜索作者或内容"
        aria-label="搜索社区内容"
      />
    </div>
    <div v-if="tab === '笔记'">
      <div class="row between" v-for="n of rows" :key="n.id">
        <div class="list">
          <h3>{{ n.title }}</h3>
          <p class="muted">{{ n.author }} · {{ n.topic }} · {{ n.content.slice(0, 100) }}</p>
        </div>
        <div class="actions">
          <a
            v-if="!s.db.moderated.includes(n.id)"
            :href="'./#/note/' + n.id"
            target="_blank"
            rel="noopener"
            >查看笔记</a
          ><button class="accent" @click="hideNote(n.id)">
            {{ s.db.moderated.includes(n.id) ? '恢复笔记' : '隐藏笔记' }}
          </button>
        </div>
      </div>
      <p class="empty" v-if="!rows.length">暂无相关笔记</p>
    </div>
    <div v-else-if="tab === '评论'">
      <div class="row between" v-for="c of comments" :key="c.id">
        <div>
          <p>{{ c.content }}</p>
          <small>{{ c.author }} · {{ title(c.note) }}</small>
        </div>
        <button class="accent" @click="hideComment(c.id)">
          {{ c.hidden ? '恢复评论' : '隐藏评论' }}
        </button>
      </div>
      <p class="empty" v-if="!comments.length">暂无相关评论</p>
    </div>
    <div v-else>
      <div class="row between" v-for="x of reports" :key="x.id">
        <div class="list">
          <h3>{{ title(x.note) }}</h3>
          <p v-if="x.comment">
            评论 · {{ s.db.comments.find((c) => c.id === x.comment)?.content || '已删除' }}
          </p>
          <p class="muted">举报原因 · {{ x.reason }}</p>
        </div>
        <div v-if="!x.closed" class="actions">
          <a :href="'./#/note/' + x.note" target="_blank" rel="noopener">查看原文</a
          ><button class="accent" @click="close(x.id, false)">直接结案</button
          ><button class="danger" @click="close(x.id, true)">隐藏并结案</button>
        </div>
        <span class="status" v-else>已处理</span>
      </div>
      <p class="empty" v-if="!reports.length">暂无{{ tab }}</p>
    </div>
  </section>
</template>
