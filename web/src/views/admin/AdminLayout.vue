<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../../stores/auth'
import { http } from '../../api/http'
import { say, fail } from '../../composables/toast'

const router = useRouter()
const auth = useAuthStore()

const menus = [
  { path: '/admin/questions', label: '题库', icon: '🎤' },
  { path: '/admin/project-questions', label: '场景题', icon: '🧩' },
  { path: '/admin/cards', label: '知识库', icon: '🗂' },
  { path: '/admin/project-cards', label: '项目卡', icon: '📁' },
  { path: '/admin/users', label: '用户', icon: '👥' },
  { path: '/admin/templates', label: '默认模版', icon: '🗓' }
]

const lanIps = ref([])

const clientPort = () => location.port || (location.protocol === 'https:' ? '443' : '80')
const accessUrl = computed(() =>
  lanIps.value.length ? `${location.protocol}//${lanIps.value[0]}:${clientPort()}/today` : ''
)
const localUrl = computed(() => `${location.origin}/today`)

onMounted(async () => {
  try {
    lanIps.value = (await http.get('/api/admin/access/info')).lanIps || []
  } catch (e) {
    fail(e)
  }
})

const urlEl = ref(null)

async function copyAccess() {
  const text = accessUrl.value || localUrl.value
  try {
    await navigator.clipboard.writeText(text)
    say('地址已复制')
  } catch (e) {
    // 非安全上下文或缺少剪贴板权限时，选中地址让用户直接按复制
    if (urlEl.value) {
      const range = document.createRange()
      range.selectNodeContents(urlEl.value)
      const sel = window.getSelection()
      sel.removeAllRanges()
      sel.addRange(range)
      say('已选中地址，按 ⌘C 或长按复制')
    } else {
      say('请手动选中地址复制')
    }
  }
}

function logout() {
  auth.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="admin">
    <header class="top">
      <RouterLink to="/admin/questions" class="home">知行 · 管理端</RouterLink>
      <nav>
        <RouterLink v-for="m in menus" :key="m.path" :to="m.path">{{ m.icon }} {{ m.label }}</RouterLink>
      </nav>
      <div class="who">
        <span>{{ auth.user?.nickname || auth.user?.username }}</span>
        <button class="btn sm line" @click="logout">退出</button>
      </div>
    </header>

    <section class="access">
      <span class="lbl">用户端访问</span>
      <a v-if="accessUrl" ref="urlEl" class="url" :href="accessUrl" target="_blank" rel="noreferrer">{{ accessUrl }}</a>
      <span v-else class="url muted">正在获取局域网地址…</span>
      <button v-if="accessUrl" class="btn sm line" @click="copyAccess">复制</button>
      <span class="tip">
        iPhone 与本机连同一 Wi-Fi 后在 Safari 打开；本机可用
        <a :href="localUrl">{{ localUrl }}</a>。管理端账号打开用户端地址会跳回管理端，用户端请用普通账号登录。
        HTTP 地址下 Service Worker 不注册，「添加到主屏幕」只是网页书签，完整 PWA 体验需 HTTPS。
      </span>
    </section>

    <main class="page wide">
      <RouterView />
    </main>
  </div>
</template>

<style scoped>
.top {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
  padding: 12px 20px;
  background: #fff;
  border-bottom: 1px solid var(--line);
  position: sticky;
  top: 0;
  z-index: 25;
}

.access {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding: 10px 20px;
  background: var(--brand-l);
  border-bottom: 1px solid var(--line);
  font-size: 13px;
}

.access .lbl {
  color: var(--brand-d);
  font-weight: 600;
}

.access .url {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  color: var(--brand-d);
  text-decoration: none;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 5px 10px;
}

.access .tip {
  color: var(--ink2);
  font-size: 12px;
  line-height: 1.5;
  flex: 1 1 320px;
}

.access .tip a {
  color: var(--brand-d);
}

.home {
  font-weight: 700;
  text-decoration: none;
  color: var(--brand-d);
}

nav {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

nav a {
  text-decoration: none;
  font-size: 13px;
  color: var(--ink2);
  padding: 7px 12px;
  border-radius: 10px;
}

nav a.router-link-active {
  background: var(--brand-l);
  color: var(--brand-d);
  font-weight: 600;
}

.who {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--ink3);
}
</style>
