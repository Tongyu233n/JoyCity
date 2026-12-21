<script setup lang="ts">
import { ref, watch, onUnmounted, computed } from 'vue'

import { useAuth } from '../stores/auth'
import { useRouter } from 'vue-router'
const a = useAuth()
const router = useRouter()
import { account } from '../api/account'

const methods = ref({ registration: false, smsLogin: false })
const modes = computed(() => [
  '密码登录',
  ...(methods.value.smsLogin ? ['验证码登录'] : []),
  ...(methods.value.registration ? ['注册'] : []),
])
account
  .methods()
  .then((result) => (methods.value = result))
  .catch((e) => (error.value = e.message))
const mode = ref('密码登录'),
  phone = ref(''),
  password = ref(''),
  nickname = ref(''),
  code = ref(''),
  busy = ref(false),
  error = ref(''),
  seconds = ref(0),
  dev = ref('')
watch(phone, () => {
  code.value = ''
  dev.value = ''
  seconds.value = 0
})
const timer = setInterval(() => {
  if (seconds.value) seconds.value--
}, 1000)
onUnmounted(() => clearInterval(timer))
async function submit(send = false) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (!/^\d{6,20}$/.test(phone.value)) throw Error('请输入正确的手机号')
    if (send) {
      const number = phone.value
      const res = await account.code(number)
      if (number === phone.value) {
        dev.value = res.devCode || ''
        seconds.value = 60
      }
      return
    }
    if (mode.value !== '密码登录' && !/^\d{6}$/.test(code.value))
      throw Error('请输入六位数字验证码')
    if (mode.value !== '验证码登录' && new TextEncoder().encode(password.value).length > 72)
      throw Error('密码最多 72 个 UTF-8 字节')
    if (mode.value === '注册' && !nickname.value) throw Error('请输入昵称')
    const result =
      mode.value === '注册'
        ? await account.register(phone.value, password.value, nickname.value, code.value)
        : mode.value === '密码登录'
          ? await account.login(phone.value, password.value)
          : await account.sms(phone.value, code.value)
    await a.start(result)
    const { next, day, shop, slot } = router.currentRoute.value.query
    if (next === '/venues') await router.replace({ path: next, query: { day, shop, slot } })
    else {
      const back =
        typeof next === 'string' &&
        /^\/(?!\/)[^\\]*$/.test(next) &&
        router.resolve(next).name !== '页面不存在' &&
        !next.startsWith('/login')
      await router.replace(back ? String(next) : '/me')
    }
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <form class="panel stack login" @submit.prevent="submit()">
    <h1>欢迎来到悦享同城</h1>
    <div class="bar">
      <button
        type="button"
        v-for="m of modes"
        class="pill"
        :class="{ active: mode === m }"
        :disabled="busy"
        @click="
          () => {
            mode = m
            code = ''
            dev = ''
            error = ''
          }
        "
      >
        {{ m }}
      </button>
    </div>
    <label class="field"
      >手机号<input
        class="input"
        v-model.trim="phone"
        autocomplete="tel"
        required
        inputmode="numeric"
        maxlength="20"
    /></label>
    <label v-if="mode === '注册'" class="field"
      >昵称<input class="input" v-model.trim="nickname" maxlength="30" required
    /></label>
    <label v-if="mode !== '验证码登录'" class="field"
      >密码<input
        class="input"
        v-model="password"
        type="password"
        minlength="8"
        required
        maxlength="72"
        :autocomplete="mode === '注册' ? 'new-password' : 'current-password'"
        placeholder="至少 8 位"
    /></label>
    <template v-if="mode !== '密码登录'"
      ><div class="line">
        <input
          style="flex: 1"
          class="input"
          v-model.trim="code"
          placeholder="六位验证码"
          inputmode="numeric"
          autocomplete="one-time-code"
          maxlength="6"
          required
        /><button type="button" class="light" :disabled="busy || seconds > 0" @click="submit(true)">
          {{ seconds ? seconds + 's' : '获取验证码' }}
        </button>
      </div>
      <button v-if="dev" type="button" @click="code = dev">填入验证码 {{ dev }}</button></template
    >
    <div v-if="error" class="err" role="alert">{{ error }}</div>
    <button class="primary" :disabled="busy">{{ busy ? '请稍候…' : mode }}</button><RouterLink
      to="/"
      class="accent"
      >先逛逛 →</RouterLink
    >
  </form>
</template>
<style scoped>
.login {
  max-width: 460px;
  margin: 5vh auto;
  padding: clamp(18px, 4vw, 44px);
}
.login .pill {
  padding: 9px 12px;
}
</style>
