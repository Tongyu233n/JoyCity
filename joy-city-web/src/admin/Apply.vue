<script setup lang="ts">
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { Store, ArrowLeft, RefreshCw, FileCheck } from '@lucide/vue'
import { request, account, type Session } from '../api/account'
import { cities } from '../stores/settings'
import { stages, type Application } from './desk'
import Brand from '../components/Brand.vue'
import ImagePicker from '../components/ImagePicker.vue'

const router = useRouter()
const phone = ref(''),
  password = ref(''),
  code = ref(''),
  register = ref(false)
const credential = ref(''),
  pending = ref(false),
  alert = ref(''),
  files = ref(false),
  writing = ref(false),
  proof = ref(''),
  sent = ref('')
const list = ref<Application[]>([])
const registration = ref(false)
account
  .methods()
  .then((v) => (registration.value = v.registration))
  .catch((e) => (alert.value = e.message))
const city = ref('长春')
const form = ref({
  shop: '',
  address: '',
  contact: '',
  name: '',
  category: '美食',
  licenseId: null as number | null,
})
const choices = ref<{ id: number; name: string; address: string; category: string }[]>([])
const target = ref(0)
const selection = computed(() => choices.value.find((s) => s.id === target.value))
async function load() {
  try {
    list.value = await request<Application[]>('GET', '/merchants', undefined, credential.value)
    writing.value = !list.value.length
  } catch (e) {
    alert.value = (e as Error).message
  }
}
async function options() {
  const current = city.value
  target.value = 0
  choices.value = []
  if (!credential.value) return
  try {
    const data = await request<typeof choices.value>(
      'GET',
      '/merchants/available?city=' + encodeURIComponent(current),
      undefined,
      credential.value,
    )
    if (city.value === current) choices.value = data
  } catch (e) {
    alert.value = (e as Error).message
  }
}
watch(city, options)
async function send() {
  alert.value = ''
  try {
    const result = await account.code(phone.value)
    sent.value = result.devCode ? '验证码 ' + result.devCode : '已发送验证码'
  } catch (e) {
    alert.value = (e as Error).message
  }
}
async function enter() {
  if (pending.value) return
  pending.value = true
  alert.value = ''
  try {
    if (register.value) {
      const user = await account.register(phone.value, password.value, '店主', code.value)
      await request('POST', '/auth/logout', undefined, user.token)
      register.value = false
    }
    const auth = await request<Session>(
      'POST',
      '/auth/staff',
      { phone: phone.value, password: password.value, scope: 'APPLICANT' },
      false,
    )
    credential.value = auth.token
    password.value = ''
    form.value.contact = phone.value
    await Promise.all([load(), options()])
  } catch (e) {
    alert.value = (e as Error).message
  } finally {
    pending.value = false
  }
}
async function revise(x: Application) {
  const changed = city.value !== x.city
  city.value = x.city
  if (changed) await options()
  target.value = choices.value.find((c) => c.id === x.claimId)?.id || 0
  form.value = {
    shop: x.shop,
    address: x.address,
    category: x.category,
    contact: x.contact,
    name: x.name,
    licenseId: null,
  }
  proof.value = ''
  writing.value = true
}
async function apply() {
  if (!form.value.licenseId || pending.value || files.value) return
  pending.value = true
  alert.value = ''
  try {
    const selected = selection.value
    await request(
      'POST',
      '/merchants',
      {
        ...form.value,
        claimId: selected?.id || null,
        shop: selected?.name || form.value.shop,
        address: selected?.address || form.value.address,
        category: selected?.category || form.value.category,
        city: city.value,
      },
      credential.value,
    )
    form.value = {
      shop: '',
      address: '',
      contact: phone.value,
      name: '',
      category: '美食',
      licenseId: null,
    }
    target.value = 0
    proof.value = ''
    await load()
  } catch (e) {
    alert.value = (e as Error).message
  } finally {
    pending.value = false
  }
}
onBeforeUnmount(() => {
  if (credential.value)
    void request('POST', '/staff/logout', undefined, credential.value).catch(() => {})
})
</script>
<template>
  <main class="application stack">
    <div class="between">
      <Brand /><button class="line" @click="router.replace('/login')">
        <ArrowLeft :size="16" />商家登录
      </button>
    </div>
    <form class="panel stack" v-if="!credential" @submit.prevent="enter">
      <h1><Store /> 门店入驻</h1>
      <p class="muted">使用店主手机号提交资料，也可随时回来查看进度。</p>
      <div class="line" v-if="registration">
        <button type="button" class="pill" :class="{ active: !register }" @click="register = false">
          已有账号</button
        ><button type="button" class="pill" :class="{ active: register }" @click="register = true">
          注册新账号
        </button>
      </div>
      <label class="field"
        >手机号<input
          v-model.trim="phone"
          class="input"
          type="tel"
          autocomplete="username"
          pattern="[0-9]{6,20}"
          required
      /></label>
      <label class="field" v-if="register"
        >验证码
        <div class="line">
          <input v-model.trim="code" class="input" required pattern="[0-9]{6}" /><button
            type="button"
            class="ghost"
            @click="send"
          >
            获取验证码
          </button>
        </div>
        <small>{{ sent }}</small></label
      >
      <label class="field"
        >密码<input
          v-model="password"
          type="password"
          class="input"
          required
          minlength="8"
          maxlength="72"
          :autocomplete="register ? 'new-password' : 'current-password'"
      /></label>
      <button class="primary" :disabled="pending">
        {{ register ? '注册并继续' : '查看申请或填写资料' }}
      </button>
    </form>
    <section v-else-if="!writing" class="panel stack">
      <div class="between">
        <h1>入驻进度</h1>
        <button class="ghost" @click="load"><RefreshCw :size="14" />刷新</button>
      </div>
      <article v-for="x of list" class="list divider" :key="x.id">
        <div class="between">
          <h3>{{ x.shop }}</h3>
          <span class="badge">{{ stages[x.status] }}</span>
        </div>
        <p>{{ x.city }} · {{ x.address }}</p>
        <p v-if="x.reason" class="danger">{{ x.reason }}</p>
        <RouterLink v-if="x.status === 'APPROVED'" class="light" to="/login"
          >登录管理这家店 →</RouterLink
        >
        <button v-if="x.status === 'REJECTED'" class="light" @click="revise(x)">
          补充资料并重新提交
        </button>
      </article>
      <button class="primary" @click="writing = true">申请另一家门店</button>
    </section>
    <form class="panel stack" v-else @submit.prevent="apply">
      <div class="between">
        <h1><FileCheck /> 填写入驻资料</h1>
        <button v-if="list.length" type="button" class="ghost" @click="writing = false">
          查看申请
        </button>
      </div>
      <label class="field"
        >所在城市<select class="input" v-model="city">
          <option v-for="n of cities">{{ n }}</option>
        </select></label
      >
      <label class="field"
        >入驻方式<select class="input" v-model="target">
          <option :value="0">新开门店</option>
          <optgroup label="认领已有门店">
            <option v-for="x of choices" :value="x.id">{{ x.name }} · {{ x.address }}</option>
          </optgroup>
        </select></label
      >
      <template v-if="!selection">
        <label class="field"
          >门店名称<input class="input" v-model.trim="form.shop" required maxlength="90"
        /></label>
        <label class="field"
          >主营类目<select class="input" v-model="form.category">
            <option v-for="c of ['美食', '咖啡茶饮', '休闲娱乐', '景点购票', '运动场馆']">
              {{ c }}
            </option>
          </select></label
        >
        <label class="field"
          >详细地址<input class="input" v-model.trim="form.address" required maxlength="180"
        /></label>
      </template>
      <label class="field"
        >营业执照主体名称<input
          class="input"
          required
          v-model.trim="form.name"
          maxlength="90"
          placeholder="与证照上的名称一致"
      /></label>
      <label class="field"
        >门店联系电话<input
          class="input"
          type="tel"
          required
          v-model.trim="form.contact"
          pattern="[0-9 +\(\)\-]{6,32}"
      /></label>
      <ImagePicker
        :src="proof"
        :auth="credential"
        label="上传营业执照"
        hint="仅用于入驻审核，请保持证件文字清晰"
        @change="
          (id, url) => {
            form.licenseId = id
            proof = url
          }
        "
        @pending="files = $event"
      />
      <button class="primary" :disabled="pending || files || !form.licenseId">提交审核</button>
    </form>
    <p class="danger" role="alert" v-if="alert">{{ alert }}</p>
  </main>
</template>
<style scoped>
.application {
  width: min(620px, 94vw);
  margin: 5vh auto;
  --accent: #127568;
  --soft: #e4f6f0;
  --deep: #0c6757;
}
.application .panel {
  padding: clamp(20px, 4vw, 36px);
}
.application h1 {
  font-size: 24px;
}
.application .line input {
  flex: 1;
  min-width: 100px;
}
</style>
