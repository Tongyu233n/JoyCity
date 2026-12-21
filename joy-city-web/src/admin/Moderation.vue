<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { RefreshCw } from '@lucide/vue'
import { useDesk, useResource } from './desk'
import { request } from '../api/account'
import { notify } from '../lib/local'
import Photo from '../components/Photo.vue'
const d = useDesk()
type Item = {
  id: string
  title?: string
  author: string
  content: string
  hidden: boolean
  image?: string
  gallery?: string
  note?: string
}
type Report = {
  id: number
  kind: 'NOTE' | 'COMMENT'
  targetId: string
  title: string
  content: string
  reason: string
  status: string
}
const { data, refresh, error } = useResource<{
  notes: Item[]
  comments: Item[]
  reports: Report[]
}>('/admin/community' + d.query, { notes: [], comments: [], reports: [] })
const mode = ref('待处理举报'),
  q = ref(''),
  visible = ref(false),
  reason = ref(''),
  pending = ref(false)
const current = ref<{ item: Item; kind: string; report?: Report }>()
const items = computed(() =>
  (mode.value === '笔记' ? data.value.notes : data.value.comments).filter((x) =>
    (x.author + x.title + x.content).includes(q.value),
  ),
)
const reports = computed(() =>
  data.value.reports.filter(
    (x) =>
      (x.status === 'OPEN') === (mode.value === '待处理举报') &&
      (x.title + x.reason + x.content).includes(q.value),
  ),
)
function open(item: Item, kind: string, report?: Report) {
  current.value = { item, kind, report }
  reason.value = ''
  visible.value = true
}
function inspect(r: Report) {
  const found = (r.kind === 'NOTE' ? data.value.notes : data.value.comments).find(
    (x) => x.id === r.targetId,
  )
  open(found || { id: r.targetId, author: '', content: r.content, hidden: false }, r.kind, r)
}
async function decide(hidden: boolean) {
  if (!current.value || pending.value || !reason.value) return
  const { item, report, kind } = current.value
  pending.value = true
  try {
    await request('POST', '/admin/community', {
      targetId: Number(item.id),
      kind,
      reportId: report?.id,
      reason: reason.value,
      hidden,
    })
    visible.value = false
    await refresh()
    notify('已提交处理结果')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    pending.value = false
  }
}
</script>
<template>
  <section class="panel stack">
    <div class="between">
      <h2>内容审核</h2>
      <button class="ghost" @click="refresh"><RefreshCw :size="16" /> 刷新</button>
    </div>
    <div class="bar">
      <button
        class="pill"
        v-for="n in ['待处理举报', '已处理举报', '笔记', '评论']"
        :class="{ active: n === mode }"
        @click="mode = n"
      >
        {{ n }}
      </button>
    </div>
    <input
      class="input"
      aria-label="搜索内容"
      v-model.trim="q"
      placeholder="搜索标题、正文或举报原因"
    />
    <template v-if="mode.endsWith('举报')">
      <div v-for="r of reports" :key="r.id" class="row between">
        <div class="list">
          <h3>{{ r.title }}</h3>
          <p>{{ r.kind === 'NOTE' ? '笔记' : '评论' }} · {{ r.reason }}</p>
        </div>
        <button class="light" @click="inspect(r)">
          {{ r.status === 'OPEN' ? '查看并处理' : '查看' }}
        </button>
      </div>
      <div v-if="!reports.length" class="empty">{{ error || '暂无相关举报' }}</div>
    </template>
    <template v-else>
      <div class="row between" v-for="i of items" :key="i.id">
        <div class="line">
          <Photo v-if="i.image && !i.hidden" :src="i.image" :alt="i.title || ''" />
          <div class="list">
            <h3>{{ i.title || i.author }}</h3>
            <p class="excerpt">{{ i.content }}</p>
            <small v-if="i.title">{{ i.author }}</small>
          </div>
        </div>
        <div class="line">
          <span class="badge">{{ i.hidden ? '已下架' : '已公开' }}</span><button
            class="light"
            @click="open(i, mode === '评论' ? 'COMMENT' : 'NOTE')"
          >
            查看
          </button>
        </div>
      </div>
      <div v-if="!items.length" class="empty">{{ error || '暂无内容' }}</div>
    </template>
    <ElDialog v-model="visible" title="查看内容" align-center width="min(680px,94vw)">
      <div class="stack" v-if="current">
        <h2>{{ current.item.title || '笔记评论' }}</h2>
        <small>{{ current.item.author }}</small>
        <div class="line" v-if="current.item.gallery && !current.item.hidden">
          <a
            v-for="url of JSON.parse(current.item.gallery)"
            target="_blank"
            rel="noopener"
            :href="url"
            ><Photo :src="url" alt="笔记照片"
          /></a>
        </div>
        <p class="note-text">{{ current.item.content }}</p>
        <p class="danger" v-if="current.report">举报原因　{{ current.report.reason }}</p>
        <template v-if="current.report?.status !== 'CLOSED'">
          <label class="field"
            >处理理由<textarea
              class="input"
              rows="3"
              maxlength="160"
              v-model.trim="reason"
              placeholder="写明处理理由，将通过站内信通知相关用户"
            />
          </label>
          <div class="actions">
            <button
              class="ghost"
              v-if="current.report"
              :disabled="!reason || pending"
              @click="decide(false)"
            >
              不予下架并结案
            </button>
            <button
              class="primary"
              :disabled="!reason || pending"
              @click="decide(!!current.report || !current.item.hidden)"
            >
              {{ current.report ? '下架并结案' : current.item.hidden ? '恢复公开' : '下架内容' }}
            </button>
          </div>
        </template>
      </div>
    </ElDialog>
  </section>
</template>
<style scoped>
img {
  width: 86px;
  height: 76px;
  border-radius: 11px;
}
.excerpt {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: min(54vw, 570px);
}
.note-text {
  max-height: 32vh;
  overflow: auto;
}
</style>
