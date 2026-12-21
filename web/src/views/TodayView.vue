<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http } from '../api/http'
import { fail } from '../composables/toast'

const router = useRouter()
const data = ref(null)
const loading = ref(true)

const WEEK = ['一', '二', '三', '四', '五', '六', '日']
const STATUS_TEXT = { 0: '未打卡', 1: '半打卡', 2: '完整打卡' }

async function load() {
  loading.value = true
  try {
    data.value = await http.get('/api/today')
  } catch (e) {
    fail(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)

const dateLabel = computed(() => {
  if (!data.value) return ''
  const d = new Date(`${data.value.bizDate}T00:00:00`)
  return `${d.getMonth() + 1} 月 ${d.getDate()} 日 · 周${WEEK[d.getDay() === 0 ? 6 : d.getDay() - 1]}`
})

function pct(done, total) {
  if (!total) return 0
  return Math.round((done / total) * 100)
}

async function toggle(habit) {
  const next = habit.done === 1 ? 0 : 1
  try {
    data.value = await http.post(`/api/today/habits/${habit.habitId}/toggle?done=${next}`)
  } catch (e) {
    fail(e)
  }
}

const POOLS = [
  { key: 'card', icon: '📚', label: '知识卡' },
  { key: 'question', icon: '🎤', label: '面试题' },
  { key: 'projectCard', icon: '📁', label: '项目卡' },
  { key: 'projectQuestion', icon: '🧩', label: '项目场景题' }
]
const POOL_LABEL = { question: '面试题', card: '知识卡', projectQuestion: '场景题', projectCard: '项目卡' }
const KIND_LABEL = { review: '复习', new: '必做' }

function poolStat(p) {
  return { done: data.value[`${p.key}Done`], total: data.value[`${p.key}Total`] }
}

function goSession(pool) {
  router.push({ path: '/study/session', query: pool ? { pool } : {} })
}

const nextSummary = computed(() => {
  const next = data.value?.nextItem
  if (!next) return ''
  return `${KIND_LABEL[next.kind] || ''} · ${POOL_LABEL[next.pool] || ''} · ${next.title}`
})
</script>

<template>
  <div class="page">
    <div class="head">
      <div>
        <h3>今日</h3>
        <p>{{ dateLabel }}<span v-if="data?.inGrace"> · 凌晨宽限期中</span></p>
      </div>
      <span v-if="data" class="badge" :class="`s${data.checkinStatus}`">{{ STATUS_TEXT[data.checkinStatus] }}</span>
    </div>

    <div v-if="loading && !data" class="card empty">加载中…</div>

    <template v-if="data">
      <div class="card">
        <div class="meter">
          <span>生活</span>
          <div class="bar"><i :style="{ width: pct(data.lifeDone, data.lifeTotal) + '%' }"></i></div>
          <b>{{ data.lifeDone }}/{{ data.lifeTotal }}</b>
        </div>
        <div class="meter" style="margin-bottom:0">
          <span>学习</span>
          <div class="bar o"><i :style="{ width: pct(data.studyDone, data.studyTotal) + '%' }"></i></div>
          <b>{{ data.studyDone }}/{{ data.studyTotal }}</b>
        </div>
      </div>

      <div class="card">
        <div class="card-t">
          生活习惯
          <small>全部必做项完成即达成「生活」</small>
        </div>
        <div v-for="habit in data.habits" :key="habit.habitId" class="row">
          <button class="chk" :class="{ on: habit.done === 1 }" @click="toggle(habit)"></button>
          <span>{{ habit.icon }} {{ habit.name }}</span>
          <span v-if="habit.required === 1" class="pill">必做</span>
          <span v-else class="pill g">选做</span>
          <span class="t">{{ habit.doneAt ? habit.doneAt.slice(11, 16) : '' }}</span>
        </div>
        <div v-if="!data.habits.length" class="empty">还没有习惯项，去「我的 → 习惯与学习」添加</div>
      </div>

      <div class="card">
        <div class="card-t">
          今日学习
          <small>共 {{ data.studyTotal }} 项 · 完成 {{ data.studyDone }}</small>
        </div>
        <template v-if="data.studyTotal > 0">
          <button class="btn" @click="goSession()">
            {{ data.nextItem ? '继续学习' : '必做已完成 · 去加练' }}
          </button>
          <p v-if="nextSummary" class="muted next-line">下一项：{{ nextSummary }}</p>
        </template>
        <div v-for="p in POOLS" :key="p.key" class="row" style="padding:8px 0">
          <span>{{ p.icon }} {{ p.label }}</span>
          <span class="t">{{ poolStat(p).total ? `${poolStat(p).done}/${poolStat(p).total}` : '—' }}</span>
          <button v-if="poolStat(p).total" class="btn sm ghost pool-go" @click="goSession(p.key)">开始</button>
        </div>
      </div>

      <div class="card">
        <div class="card-t">
          本周节奏
          <small>连击 {{ data.streak }} 天</small>
        </div>
        <div class="grid7">
          <div v-for="cell in data.week" :key="cell.date" class="day">
            <span class="lab">{{ WEEK[(new Date(`${cell.date}T00:00:00`).getDay() + 6) % 7] }}</span>
            <span class="dot" :class="cell.status === null ? 'future' : `s${cell.status}`">
              {{ cell.status === 2 ? '✓' : cell.status === 1 ? '半' : cell.status === null ? '' : '·' }}
            </span>
            <span class="num">{{ Number(cell.date.slice(8, 10)) }}</span>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.tap {
  cursor: pointer;
}

.next-line {
  margin: 8px 0 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pool-go {
  flex: none;
  margin-left: 8px;
  height: 30px;
  font-size: 12px;
}

.grid7 {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 6px;
  text-align: center;
}

.day {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
}

.lab,
.num {
  font-size: 10px;
  color: var(--ink3);
}

.dot {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 12px;
  background: #EDEFF3;
  color: var(--ink4);
}

.dot.s1 {
  background: var(--accent-l);
  color: var(--accent);
}

.dot.s2 {
  background: var(--brand);
  color: #fff;
}

.dot.future {
  background: transparent;
  border: 1px dashed var(--line);
}
</style>
