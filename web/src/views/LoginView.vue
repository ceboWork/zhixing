<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { homeFor } from '../router'
import { http } from '../api/http'
import { say, fail } from '../composables/toast'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const mode = ref('login')
const username = ref('')
const password = ref('')
const nickname = ref('')
const busy = ref(false)
const openRegister = ref(true)
const showDemoHint = computed(
  () => import.meta.env.DEV || ['localhost', '127.0.0.1'].includes(location.hostname)
)

onMounted(async () => {
  try {
    openRegister.value = (await http.get('/api/meta')).openRegister !== false
  } catch (e) {
    // 拿不到配置时保持默认开放
  }
})

async function submit() {
  if (!username.value.trim() || !password.value) return say('请输入用户名和密码')
  busy.value = true
  try {
    if (mode.value === 'login') {
      await auth.login({ username: username.value.trim(), password: password.value })
    } else {
      await auth.register({
        username: username.value.trim(),
        password: password.value,
        nickname: nickname.value.trim()
      })
    }
    router.replace(route.query.next || homeFor(auth.user))
  } catch (e) {
    fail(e)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="page login">
    <div class="brand">
      <div class="logo">知</div>
      <h1>知行</h1>
      <p>生活自律 × 学习背诵，一天一次完整打卡</p>
    </div>

    <div class="card">
      <div class="segment">
        <button :class="{ on: mode === 'login' }" @click="mode = 'login'">登录</button>
        <button v-if="openRegister" :class="{ on: mode === 'register' }" @click="mode = 'register'">注册</button>
      </div>

      <div class="field">
        <label>用户名</label>
        <input v-model="username" autocapitalize="none" autocomplete="username" placeholder="你的用户名">
      </div>
      <div v-if="mode === 'register'" class="field">
        <label>昵称（可选）</label>
        <input v-model="nickname" placeholder="显示在打卡日历上">
      </div>
      <div class="field">
        <label>密码</label>
        <input v-model="password" type="password" :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
               placeholder="至少 6 位" @keyup.enter="submit">
      </div>

      <button class="btn" :disabled="busy" @click="submit">
        {{ mode === 'login' ? '进入知行' : '创建账号并开始打卡' }}
      </button>
      <p v-if="mode === 'login' && showDemoHint" class="muted center" style="margin:12px 0 0">
        演示账号 demo / demo123456
      </p>
    </div>

    <p class="muted center install">
      iPhone 用户：Safari 打开 → 分享 → 「添加到主屏幕」，即可全屏像 App 一样使用
    </p>
  </div>
</template>

<style scoped>
.login {
  padding-top: calc(48px + env(safe-area-inset-top));
}

.brand {
  text-align: center;
  margin-bottom: 26px;
}

.logo {
  width: 62px;
  height: 62px;
  margin: 0 auto 12px;
  border-radius: 20px;
  background: linear-gradient(150deg, #0F5E4D, #17826B);
  color: #fff;
  font-size: 30px;
  font-weight: 700;
  display: grid;
  place-items: center;
  box-shadow: 0 8px 20px rgba(15, 94, 77, .26);
}

.brand h1 {
  margin: 0;
  font-size: 27px;
  letter-spacing: 4px;
}

.brand p {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--ink3);
}

.install {
  margin-top: 18px;
  line-height: 1.7;
}
</style>
