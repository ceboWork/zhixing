<script setup>
import { computed, onMounted, ref } from 'vue'
import { http } from '../api/http'
import { fail } from '../composables/toast'
import Sheet from '../components/Sheet.vue'

const ym = ref('')
const month = ref(null)
const stats = ref(null)
const detail = ref(null)
const loading = ref(true)

const WEEK = ['一', '二', '三', '四', '五', '六', '日']
const STATUS_TEXT = { 0: '未打卡', 1: '半打卡', 2: '完整打卡' }

function shift(delta) {
  const [y, m] = ym.value.split('-').map(Number)
  const date = new Date(y, m - 1 + delta, 1)
  ym.value = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
  return load()
}

async function load() {
  loading.value = true
  try {
    month.value = await http.get(`/api/calendar/month?ym=${ym.value}`)
    stats.value = await http.get('/api/me/stats')
  } catch (e) {
    fail(e)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  const now = new Date()
  ym.value = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
  await load()
})

const cells = computed(() => {
  if (!month.value) return []
  const first = new Date(`${month.value.days[0].date}T00:00:00`)
  const lead = (first.getDay() + 6) % 7
  const rows = Array.from({ length: lead }, () => null)
  month.value.days.forEach((day) => rows.push(day))
  while (rows.length % 7 !== 0) rows.push(null)
  return rows
})

const title = computed(() => {
  if (!ym.value) return ''
  const [y, m] = ym.value.split('-')
  return `${y} 年 ${Number(m)} 月`
})

async function open(day) {
  if (!day || day.status === null) return
  try {
    detail.value = await http.get(`/api/calendar/day?date=${day.date}`)
  } catch (e) {
    fail(e)
  }
}

function isToday(date) {
  const now = new Date()
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
  return date === today
}
</script>

<template>
  <div class="page">
    <div class="head">
      <div>
        <h3>日历</h3>
        <p>完整打卡 = 生活 + 学习当天全部达成</p>
      </div>
      <div class="nav">
        <button @click="shift(-1)">‹</button>
        <span>{{ title }}</span>
        <button @click="shift(1)">›</button>
      </div>
    </div>

    <div v-if="loading && !month" class="card empty">加载中…</div>

    <template v-if="month">
      <div class="card">
        <div class="weeklab">
          <span v-for="w in WEEK" :key="w">{{ w }}</span>
        </div>
        <div class="grid">
          <div v-for="(cell, i) in cells" :key="i" class="cell">
            <button
              v-if="cell"
              class="d"
              :class="[cell.status === null ? 'future' : `s${cell.status}`, { today: isToday(cell.date) }]"
              :disabled="cell.status === null"
              @click="open(cell)"
            >
              {{ Number(cell.date.slice(8, 10)) }}
            </button>
          </div>
        </div>
        <div class="legend">
          <span><i class="sw s2"></i>完整 {{ month.fullCount }}</span>
          <span><i class="sw s1"></i>半打卡 {{ month.halfCount }}</span>
          <span><i class="sw s0"></i>未打卡</span>
        </div>
      </div>

      <div class="card">
        <div class="card-t">本月小结</div>
        <div class="grid4">
          <div class="stat"><b>{{ month.fullCount }}</b><span>完整打卡</span></div>
          <div class="stat"><b>{{ month.halfCount }}</b><span>半打卡</span></div>
          <div class="stat"><b>{{ month.streak }}</b><span>当前连击</span></div>
          <div class="stat"><b>{{ stats ? stats.longest : 0 }}</b><span>最长连击</span></div>
        </div>
      </div>
    </template>

    <Sheet
      v-if="detail"
      :title="`${detail.date} · ${STATUS_TEXT[detail.status]}`"
      @close="detail = null"
    >
      <div class="card" style="box-shadow:none;border:1px solid var(--line)">
        <div class="card-t">生活</div>
        <div v-for="habit in detail.habits" :key="habit.habitId" class="row">
          <span class="chk" :class="{ on: habit.done === 1 }"></span>
          <span>{{ habit.icon }} {{ habit.name }}</span>
          <span class="t">{{ habit.doneAt ? habit.doneAt.slice(11, 16) : '' }}</span>
        </div>
        <div v-if="!detail.habits.length" class="empty">当天没有习惯记录</div>
      </div>
      <div class="card" style="box-shadow:none;border:1px solid var(--line)">
        <div class="card-t">学习</div>
        <div class="meter">
          <span>知识卡</span>
          <div class="bar"><i :style="{ width: (detail.cardTotal ? detail.cardDone / detail.cardTotal * 100 : 0) + '%' }"></i></div>
          <b>{{ detail.cardDone }}/{{ detail.cardTotal }}</b>
        </div>
        <div class="meter">
          <span>面试题</span>
          <div class="bar o"><i :style="{ width: (detail.questionTotal ? detail.questionDone / detail.questionTotal * 100 : 0) + '%' }"></i></div>
          <b>{{ detail.questionDone }}/{{ detail.questionTotal }}</b>
        </div>
        <div class="meter">
          <span>项目卡</span>
          <div class="bar g"><i :style="{ width: (detail.projectCardTotal ? detail.projectCardDone / detail.projectCardTotal * 100 : 0) + '%' }"></i></div>
          <b>{{ detail.projectCardDone }}/{{ detail.projectCardTotal }}</b>
        </div>
        <div class="meter" style="margin-bottom:0">
          <span>项目场景题</span>
          <div class="bar p"><i :style="{ width: (detail.projectQuestionTotal ? detail.projectQuestionDone / detail.projectQuestionTotal * 100 : 0) + '%' }"></i></div>
          <b>{{ detail.projectQuestionDone }}/{{ detail.projectQuestionTotal }}</b>
        </div>
      </div>
    </Sheet>
  </div>
</template>

<style scoped>
.nav {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ink2);
}

.bar.g i {
  background: var(--accent);
}

.bar.p i {
  background: #8b5cf6;
}

.nav button {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink2);
  font-size: 16px;
  line-height: 1;
}

.weeklab,
.grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 6px;
}

.weeklab {
  margin-bottom: 8px;
}

.weeklab span {
  text-align: center;
  font-size: 11px;
  color: var(--ink3);
}

.cell {
  display: grid;
  place-items: center;
}

.d {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  border: 0;
  background: #EDEFF3;
  color: var(--ink2);
  font-size: 13px;
}

.d.s1 {
  background: var(--accent-l);
  color: #C4591B;
  font-weight: 600;
}

.d.s2 {
  background: var(--brand);
  color: #fff;
  font-weight: 600;
}

.d.future {
  background: transparent;
  color: var(--ink4);
}

.d.today {
  box-shadow: 0 0 0 2px var(--accent);
}

.legend {
  display: flex;
  gap: 14px;
  margin-top: 12px;
  font-size: 11px;
  color: var(--ink3);
}

.legend span {
  display: flex;
  align-items: center;
  gap: 5px;
}

.sw {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  display: inline-block;
}

.sw.s0 {
  background: #EDEFF3;
}

.sw.s1 {
  background: var(--accent-l);
}

.sw.s2 {
  background: var(--brand);
}
</style>
