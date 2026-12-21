<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { http } from '../api/http'
import { say, fail } from '../composables/toast'
import Sheet from '../components/Sheet.vue'
import PasswordModal from '../components/PasswordModal.vue'
import InstallGuide from '../components/InstallGuide.vue'

const router = useRouter()
const auth = useAuthStore()

const stats = ref(null)
const settings = ref(null)
const habits = ref([])
const templates = ref([])
const sheet = ref('')
const showPassword = ref(false)
const draft = ref({ dailyQuestionCount: 2, dailyCardCount: 10, dailyProjectCardCount: 4, dailyProjectQuestionCount: 1, dayResetHour: 4 })
const habitForm = ref({ id: null, name: '', icon: '⭐', required: 1, remindTime: '' })

async function load() {
  try {
    const [s, st, h, t] = await Promise.all([
      http.get('/api/me/stats'),
      http.get('/api/me/settings'),
      http.get('/api/me/habits'),
      http.get('/api/me/templates')
    ])
    stats.value = s
    settings.value = st
    habits.value = h
    templates.value = t
    draft.value = {
      dailyQuestionCount: st.dailyQuestionCount,
      dailyCardCount: st.dailyCardCount,
      dailyProjectCardCount: st.dailyProjectCardCount,
      dailyProjectQuestionCount: st.dailyProjectQuestionCount,
      dayResetHour: st.dayResetHour
    }
  } catch (e) {
    fail(e)
  }
}

onMounted(load)

const currentTemplate = computed(
  () => templates.value.find((t) => t.id === settings.value?.templateId) || null
)

function openSettings() {
  sheet.value = 'settings'
}

async function saveSettings() {
  try {
    settings.value = await http.put('/api/me/settings', draft.value)
    say('学习配置已保存')
    sheet.value = ''
    await load()
  } catch (e) {
    fail(e)
  }
}

function editHabit(habit) {
  habitForm.value = {
    id: habit.id,
    name: habit.name,
    icon: habit.icon || '⭐',
    required: habit.required,
    remindTime: habit.remindTime || ''
  }
  sheet.value = 'habit'
}

function newHabit() {
  habitForm.value = { id: null, name: '', icon: '⭐', required: 1, remindTime: '' }
  sheet.value = 'habit'
}

async function saveHabit() {
  const payload = {
    name: habitForm.value.name.trim(),
    icon: habitForm.value.icon,
    required: habitForm.value.required,
    remindTime: habitForm.value.remindTime || null
  }
  if (!payload.name) return say('请填写习惯名称')
  try {
    if (habitForm.value.id) {
      await http.put(`/api/me/habits/${habitForm.value.id}`, payload)
    } else {
      await http.post('/api/me/habits', payload)
    }
    sheet.value = 'settings'
    habitForm.value.id = null
    await load()
  } catch (e) {
    fail(e)
  }
}

async function removeHabit(habit) {
  try {
    await http.del(`/api/me/habits/${habit.id}`)
    await load()
  } catch (e) {
    fail(e)
  }
}

async function move(index, delta) {
  const next = index + delta
  if (next < 0 || next >= habits.value.length) return
  const ids = habits.value.map((h) => h.id)
  const tmp = ids[index]
  ids[index] = ids[next]
  ids[next] = tmp
  try {
    await http.post('/api/me/habits/sort', { ids })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function applyTemplate(template) {
  try {
    await http.post(`/api/me/template/${template.id}/apply`)
    say(`已套用「${template.name}」`)
    sheet.value = ''
    await load()
  } catch (e) {
    fail(e)
  }
}

function logout() {
  auth.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="page">
    <div class="head">
      <div>
        <h3>我的</h3>
        <p>习惯、学习量与账号</p>
      </div>
      <span v-if="auth.user" class="pill">{{ auth.user.role === 'ADMIN' ? '管理员' : '用户' }}</span>
    </div>

    <div class="card profile tap" @click="showPassword = true">
      <div class="avatar">{{ (auth.user?.nickname || auth.user?.username || '知').slice(0, 1) }}</div>
      <div class="grow">
        <b>{{ auth.user?.nickname || auth.user?.username }}</b>
        <p class="muted">@{{ auth.user?.username }}</p>
      </div>
      <span class="muted">点击修改密码 ›</span>
    </div>

    <div v-if="stats" class="card">
      <div class="card-t">数据总览</div>
      <div class="grid4">
        <div class="stat"><b>{{ stats.total }}</b><span>累计完整</span></div>
        <div class="stat"><b>{{ stats.streak }}</b><span>当前连击</span></div>
        <div class="stat"><b>{{ stats.longest }}</b><span>最长连击</span></div>
        <div class="stat"><b>{{ stats.monthRate }}%</b><span>本月达成</span></div>
      </div>
      <p class="muted center" style="margin:12px 0 0">
        已背 {{ stats.learnedCards }} / {{ stats.totalCards }} 张知识卡
      </p>
    </div>

    <div class="card">
      <div class="row tap" @click="openSettings">
        <span>⚙️ 习惯与学习</span>
        <span class="t">{{ habits.length }} 个习惯 · 每日 {{ settings?.dailyCardCount }} 卡 {{ settings?.dailyQuestionCount }} 题 ›</span>
      </div>
      <div class="row tap" @click="sheet = 'template'">
        <span>🗓 时间安排模版</span>
        <span class="t">{{ currentTemplate ? currentTemplate.name : '未套用' }} ›</span>
      </div>
      <div class="row tap" @click="sheet = 'install'">
        <span>📲 安装到主屏幕</span>
        <span class="t">PWA ›</span>
      </div>
    </div>

    <button class="btn line" @click="logout">退出登录</button>

    <!-- 习惯与学习 -->
    <Sheet v-if="sheet === 'settings'" title="习惯与学习" subtitle="每日量决定当天完整打卡难度" @close="sheet = ''">
      <div class="card-t" style="margin-top:6px">每日学习量</div>
      <div class="grid2">
        <div class="field">
          <label>面试题数量</label>
          <input v-model.number="draft.dailyQuestionCount" type="number" min="0" max="40">
        </div>
        <div class="field">
          <label>知识卡数量</label>
          <input v-model.number="draft.dailyCardCount" type="number" min="0" max="50">
        </div>
      </div>
      <div class="grid2">
        <div class="field">
          <label>项目卡数量</label>
          <input v-model.number="draft.dailyProjectCardCount" type="number" min="0" max="20">
        </div>
        <div class="field">
          <label>项目场景题数量</label>
          <input v-model.number="draft.dailyProjectQuestionCount" type="number" min="0" max="30">
        </div>
      </div>
      <p class="muted" style="margin:4px 0 0">
        题库按分类全覆盖：面试题 / 场景题的实际题量取「本设置」与「有效分类数」的较大值，设得再小也不会漏掉分类。
      </p>
      <p class="muted" style="margin:4px 0 0">设 0 表示该池不计入当日打卡。</p>
      <div class="field">
        <label>业务日重置时刻（0~5 点，之前算前一天）</label>
        <input v-model.number="draft.dayResetHour" type="number" min="0" max="5">
      </div>
      <button class="btn" @click="saveSettings">保存配置</button>

      <div class="card-t" style="margin:18px 0 6px">
        生活习惯
        <button class="btn sm" @click="newHabit">新增</button>
      </div>
      <div v-for="(habit, i) in habits" :key="habit.id" class="row">
        <span class="handle">{{ habit.icon }}</span>
        <span class="grow">{{ habit.name }}</span>
        <span class="pill" :class="habit.required === 1 ? '' : 'g'">{{ habit.required === 1 ? '必做' : '选做' }}</span>
        <span v-if="habit.remindTime" class="muted">{{ habit.remindTime }}</span>
        <button class="linkbtn" @click="move(i, -1)">↑</button>
        <button class="linkbtn" @click="move(i, 1)">↓</button>
        <button class="linkbtn" @click="editHabit(habit)">编辑</button>
        <button class="linkbtn del" @click="removeHabit(habit)">删除</button>
      </div>
      <div v-if="!habits.length" class="empty">还没有习惯项</div>
    </Sheet>

    <!-- 编辑单个习惯 -->
    <Sheet v-if="sheet === 'habit'" :title="habitForm.id ? '编辑习惯' : '新增习惯'" @close="sheet = 'settings'">
      <div class="field">
        <label>名称</label>
        <input v-model="habitForm.name" placeholder="如：起床">
      </div>
      <div class="grid2">
        <div class="field">
          <label>图标</label>
          <input v-model="habitForm.icon" maxlength="4" placeholder="⭐">
        </div>
        <div class="field">
          <label>提醒时间</label>
          <input v-model="habitForm.remindTime" type="time">
        </div>
      </div>
      <div class="field">
        <label>是否必做（计入完整打卡）</label>
        <select v-model.number="habitForm.required">
          <option :value="1">必做</option>
          <option :value="0">选做</option>
        </select>
      </div>
      <button class="btn" @click="saveHabit">保存</button>
    </Sheet>

    <!-- 模版 -->
    <Sheet v-if="sheet === 'template'" title="时间安排模版" subtitle="套用后会覆盖每日学习量，并补齐缺失的习惯项" @close="sheet = ''">
      <div v-for="template in templates" :key="template.id" class="row">
        <span class="grow">
          {{ template.name }}
          <span v-if="template.isDefault === 1" class="pill" style="margin-left:6px">默认</span>
        </span>
        <span class="muted">{{ template.items.length }} 项 · {{ template.dailyCardCount }} 卡</span>
        <button class="btn sm" @click="applyTemplate(template)">套用</button>
      </div>
      <div v-if="!templates.length" class="empty">管理员还没有配置模版</div>
    </Sheet>

    <Sheet v-if="sheet === 'install'" title="安装到主屏幕" @close="sheet = ''">
      <InstallGuide />
    </Sheet>

    <PasswordModal v-if="showPassword" @close="showPassword = false" />
  </div>
</template>

<style scoped>
.profile {
  display: flex;
  align-items: center;
  gap: 12px;
}

.profile .muted {
  font-size: 12px;
  white-space: nowrap;
}

.profile p {
  margin: 2px 0 0;
}

.avatar {
  width: 46px;
  height: 46px;
  border-radius: 16px;
  background: linear-gradient(150deg, #0F5E4D, #17826B);
  color: #fff;
  font-size: 21px;
  font-weight: 700;
  display: grid;
  place-items: center;
}

.tap {
  cursor: pointer;
}

.grow {
  flex: 1;
  min-width: 0;
}

.handle {
  width: 22px;
  text-align: center;
}
</style>
