<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { LockKeyhole, Store, ShieldCheck, Eye, EyeOff } from '@lucide/vue'
import Brand from '../components/Brand.vue'
import { request } from '../api/account'
import { signIn, merchantPortal, landing, gateError } from './auth'
import { sections } from './sections'
const router = useRouter(),
  route = useRoute()
const phone = ref(''),
  password = ref(''),
  busy = ref(false),
  show = ref(false)
const key = ref(''),
  nickname = ref(''),
  setup = ref(false)
const title = computed(() =>
  merchantPortal ? '商家登录' : setup.value ? '创建首位管理员' : '平台管理登录',
)
onMounted(async () => {
  if (merchantPortal) return
  try {
    setup.value = (
      await request<{ available: boolean }>('GET', '/auth/setup', undefined, false)
    ).available
  } catch {
    gateError.value = '暂时连不上服务，请检查连接后刷新'
  }
})
async function submit() {
  if (busy.value) return
  gateError.value = ''
  busy.value = true
  try {
    await signIn(
      phone.value,
      password.value,
      setup.value ? { key: key.value, nickname: nickname.value } : undefined,
    )
    const next = sections.find(
      (x) => x.path === route.query.next && x.path.startsWith('/merchant') === merchantPortal,
    )
    await router.replace(next?.path || landing)
  } catch (e) {
    gateError.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <main class="access" :class="{ merchant: merchantPortal }">
    <section class="entry">
      <Brand />
      <div class="door"><component :is="merchantPortal ? Store : ShieldCheck" :size="27" /></div>
      <h1>{{ title }}</h1>
      <p class="muted">
        {{
          setup
            ? '使用部署时生成的初始化密钥设置管理员账号。'
            : merchantPortal
              ? '使用已通过入驻审核的门店账号登录。'
              : '使用平台管理员账号登录。'
        }}
      </p>
      <form class="stack" @submit.prevent="submit">
        <template v-if="setup"
          ><label class="field"
            >初始化密钥<input
              v-model.trim="key"
              type="password"
              required
              class="input"
              autocomplete="off" /></label
          ><label class="field"
            >姓名或昵称<input
              v-model.trim="nickname"
              class="input"
              required
              maxlength="40" /></label
        ></template>
        <label class="field"
          >手机号<input
            v-model.trim="phone"
            class="input"
            autocomplete="username"
            type="tel"
            required
            pattern="[0-9]{6,20}"
            maxlength="20"
            placeholder="请输入账号手机号"
        /></label>
        <label class="field"
          >密码<span class="secure"
            ><input
              :type="show ? 'text' : 'password'"
              v-model="password"
              class="input"
              required
              :minlength="setup ? 12 : 8"
              maxlength="72"
              :autocomplete="setup ? 'new-password' : 'current-password'"
              :placeholder="setup ? '至少 12 个字符' : '请输入登录密码'" /><button
              type="button"
              :aria-label="show ? '隐藏密码' : '显示密码'"
              @click="show = !show"
            >
              <component :is="show ? EyeOff : Eye" :size="18" /></button></span
        ></label>
        <p v-if="gateError" class="err" role="alert">{{ gateError }}</p>
        <button class="primary" :disabled="busy">
          <LockKeyhole :size="16" />{{ busy ? '正在验证…' : setup ? '创建管理员并登录' : '登录' }}
        </button>
      </form>
      <RouterLink class="apply" v-if="merchantPortal" to="/apply">申请入驻或查看进度 →</RouterLink>
    </section>
  </main>
</template>
<style scoped>
.access {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  background:
    radial-gradient(ellipse at 15% 20%, #ffe5cc, transparent 56%),
    linear-gradient(130deg, #fff9ef, #f4f5f8);
  padding: 22px;
}
.merchant {
  background: radial-gradient(ellipse at 12% 24%, #d7ede4, transparent 55%), #f4f6f6;
  --accent: #147969;
  --deep: #0c6757;
  --soft: #e8f5ef;
}
.entry {
  padding: clamp(24px, 4vw, 44px);
  border-radius: 26px;
  width: min(100%, 450px);
  background: #fff;
  box-shadow: 0 20px 64px #22364b0e;
}
.door {
  margin: 32px 0 10px;
  display: grid;
  place-items: center;
  width: 50px;
  height: 50px;
  border-radius: 16px;
  color: var(--deep);
  background: var(--soft);
}
h1 {
  font-size: 26px;
  margin-bottom: 7px;
}
.muted {
  font-size: 14px;
}
form {
  margin-top: 26px;
}
.secure {
  position: relative;
  display: flex;
}
.secure input {
  width: 100%;
  padding-right: 48px;
}
.secure button {
  position: absolute;
  right: 14px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--muted);
}
.primary {
  min-height: 46px;
}
.apply {
  display: block;
  text-align: center;
  color: var(--deep);
  font-weight: 600;
  margin-top: 24px;
}
</style>
