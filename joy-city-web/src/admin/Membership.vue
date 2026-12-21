<script setup lang="ts">
import { ref } from 'vue'
import { request } from '../api/account'
import { useResource } from './desk'
import { notify } from '../lib/local'
import { defaultRules, validateRules } from '../data/membership'
const { data: form, loading, error } = useResource('/membership/rules', defaultRules())
const pending = ref(false)
const actions = [
  ['sign', '每日签到'],
  ['checkin', '到店打卡'],
  ['purchase', '核销每满 1 元'],
] as const
async function save() {
  if (!validateRules(form.value)) return notify('请检查各项积分及会员等级')
  if (pending.value) return
  pending.value = true
  try {
    await request('PUT', '/admin/membership', form.value)
    notify('已更新平台会员规则')
  } catch (e) {
    notify((e as Error).message)
  } finally {
    pending.value = false
  }
}
</script>
<template>
  <p v-if="error">{{ error }}</p>
  <form v-else-if="!loading" class="stack" @submit.prevent="save">
    <section class="panel stack">
      <h2>积分规则</h2>
      <p class="muted">
        仅影响保存后的签到、打卡和核销。成长值用于判断等级，消费积分时成长值保持不变。
      </p>
      <div class="tiles">
        <section class="list" v-for="[id, label] of actions" :key="id">
          <h3>{{ label }}</h3>
          <label class="field"
            >获得积分<input
              class="input"
              type="number"
              min="0"
              max="1000"
              v-model.number="form[id].points"
              required
          /></label>
          <label class="field"
            >获得成长值<input
              class="input"
              type="number"
              min="0"
              max="1000"
              v-model.number="form[id].growth"
              required
          /></label>
        </section>
      </div>
    </section>
    <section class="panel stack">
      <h2>会员等级</h2>
      <div class="tiles">
        <section class="list" v-for="(item, i) of form.levels" :key="i">
          <label class="field"
            >等级名称<input class="input" v-model.trim="item.name" maxlength="20" required
          /></label>
          <label class="field"
            >所需成长值<input
              class="input"
              type="number"
              min="0"
              max="1000"
              v-model.number="item.min"
              :readonly="i === 0"
              required
          /></label>
          <label class="field"
            >权益说明<textarea
              class="input"
              v-model.trim="item.benefits"
              maxlength="200"
              required
            ></textarea>
          </label>
        </section>
      </div>
      <div class="actions">
        <button class="primary">保存规则</button
        ><button type="button" class="ghost" @click="form = defaultRules()">填入默认规则</button>
      </div>
    </section>
  </form>
</template>
