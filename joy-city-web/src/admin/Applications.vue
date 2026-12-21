<script setup lang="ts">
import { computed, ref, onBeforeUnmount } from 'vue'
import { ElDialog } from 'element-plus'
import { RefreshCw, FileCheck } from '@lucide/vue'
import { useDesk, useResource, stages, type Application } from './desk'
import { request } from '../api/account'
import { previewFile } from '../api/image'
import { notify } from '../lib/local'
import { timeLabel } from '../lib/date'
const d = useDesk()
const { data, loading, error, refresh } = useResource<Application[]>(
  '/admin/merchants' + d.query,
  [],
)
const current = ref<Application>(),
  filter = ref('全部'),
  search = ref(''),
  busy = ref(false),
  proof = ref(''),
  reason = ref(''),
  show = ref(false)
const rows = computed(() =>
  data.value.filter(
    (x) =>
      (filter.value === '全部' || filter.value === stages[x.status]) &&
      (x.shop + x.name + x.contact).includes(search.value),
  ),
)
function release() {
  if (proof.value) URL.revokeObjectURL(proof.value)
  proof.value = ''
}
onBeforeUnmount(release)
async function inspect(x: Application) {
  release()
  current.value = x
  reason.value = ''
  show.value = true
  try {
    const url = await previewFile(x.licenseId)
    if (!show.value || current.value?.id !== x.id) URL.revokeObjectURL(url)
    else proof.value = url
  } catch {
    notify('证照加载失败，请重新查看')
  }
}
async function audit(approved: boolean) {
  if (!current.value || busy.value || (!approved && !reason.value)) return
  if (approved && !confirm('确认将「' + current.value.shop + '」的经营权限授予该申请人？')) return
  busy.value = true
  try {
    await request('POST', '/admin/merchants/' + current.value.id + '/audit', {
      approved,
      reason: reason.value,
    })
    notify(approved ? '已通过入驻审核' : '已退回申请')
    show.value = false
    await refresh()
  } catch (e) {
    notify((e as Error).message)
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <section class="panel stack">
    <div class="between">
      <h2>待审核 · {{ data.filter((x) => x.status === 'PENDING').length }}</h2>
      <button class="ghost" @click="refresh"><RefreshCw :size="15" /> 刷新</button>
    </div>
    <div class="between">
      <div class="bar">
        <button
          class="pill"
          v-for="t in ['全部', ...Object.values(stages)]"
          :class="{ active: t === filter }"
          @click="filter = t"
        >
          {{ t }}
        </button>
      </div>
      <input
        class="input"
        aria-label="查找入驻申请"
        placeholder="门店、企业或联系电话"
        v-model.trim="search"
        style="max-width: 255px"
      />
    </div>
    <div v-for="x of rows" :key="x.id" class="between row">
      <div class="list">
        <div class="line">
          <h3>{{ x.shop }}</h3>
          <span class="badge">{{ x.claimId ? '认领' : '新店' }} · {{ x.category }}</span>
        </div>
        <p>{{ x.name }}</p>
        <small>{{ x.address }} · {{ timeLabel(x.created) }}</small>
      </div>
      <div class="actions">
        <span class="status">{{ stages[x.status] }}</span><button class="light" @click="inspect(x)">
          <FileCheck :size="16" />查看资料
        </button>
      </div>
    </div>
    <p role="alert" v-if="error">{{ error }}</p>
    <div v-else-if="!rows.length" class="empty">
      {{ loading ? '正在读取申请…' : '暂时没有符合条件的入驻申请' }}
    </div>
    <ElDialog
      v-model="show"
      title="入驻资料"
      align-center
      width="min(660px,94vw)"
      @closed="release"
    >
      <div class="stack" v-if="current">
        <div class="between">
          <h2>{{ current.shop }}</h2>
          <span class="badge">{{ stages[current.status] }}</span>
        </div>
        <div class="list">
          <p>营业主体　{{ current.name }}</p>
          <p>门店地址　{{ current.city }} · {{ current.address }}</p>
          <p>联系电话　{{ current.contact }}</p>
        </div>
        <a v-if="proof" :href="proof" target="_blank" rel="noopener"
          ><img :src="proof" alt="营业执照" /><small>点击查看原图</small></a
        >
        <button v-else class="light" @click="inspect(current)">重新加载证照</button>
        <p v-if="current.reason">{{ current.reason }}</p>
        <template v-if="current.status === 'PENDING'">
          <label class="field"
            >退回理由<textarea
              class="input"
              v-model.trim="reason"
              maxlength="180"
              placeholder="退回时请写明需要商家补充的资料"
            />
          </label>
          <div class="actions">
            <button class="ghost" :disabled="!reason || busy" @click="audit(false)">退回补充</button
            ><button class="primary" :disabled="!proof || busy" @click="audit(true)">
              通过审核
            </button>
          </div>
        </template>
      </div>
    </ElDialog>
  </section>
</template>
<style scoped>
img {
  width: 100%;
  max-height: 36vh;
  object-fit: contain;
  border-radius: 10px;
  background: var(--base);
}
</style>
