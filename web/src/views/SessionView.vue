<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { http, qs } from '../api/http'
import { say, fail } from '../composables/toast'
import StudyItem from '../components/StudyItem.vue'

const route = useRoute()
const router = useRouter()
const pool = ['question', 'card', 'projectQuestion', 'projectCard'].includes(route.query.pool)
  ? route.query.pool
  : ''

const queue = ref(null)
const items = ref([])
const pointer = ref(0)
const revealed = ref(false)
const finished = ref(false)
const loading = ref(true)
const sessionGrades = ref([])
const celebrated = ref(false)

const POOL_LABEL = { question: '面试题', card: '知识卡', projectQuestion: '场景题', projectCard: '项目卡' }
const KIND_LABEL = { review: '复习', new: '必做', extra: '加练' }
const KIND_CLS = { review: 'r', new: '', extra: 'g' }
const GRADES = [
  { value: 0, label: '忘了', cls: 'f' },
  { value: 1, label: '模糊', cls: 'v' },
  { value: 2, label: '记牢', cls: 'r' }
]
const STATUS_TEXT = { 0: '未打卡', 1: '半打卡', 2: '完整打卡' }

const rowOf = (item) => item.card || item.question
const typeOf = (item) => (item.card ? 'card' : 'question')
const isGraded = (item) => rowOf(item).graded === 1

const current = computed(() => items.value[pointer.value] || null)
const checkpoint = computed(() => queue.value?.checkpoint ?? 0)
const requiredLeft = computed(() => items.value.slice(0, checkpoint.value).filter((it) => !isGraded(it)).length)
const doneCount = computed(() => items.value.filter(isGraded).length)
const remaining = computed(() => items.value.filter((it) => !isGraded(it)).length)
const progressPct = computed(() => (items.value.length ? Math.round((doneCount.value / items.value.length) * 100) : 0))
const tickPct = computed(() => (items.value.length ? Math.round((checkpoint.value / items.value.length) * 100) : 0))
const canGrade = computed(() => revealed.value || (current.value && isGraded(current.value)))
const allRequiredDone = computed(() => checkpoint.value > 0 && requiredLeft.value === 0)

const sessionDone = computed(() => sessionGrades.value.length)
const mastery = computed(() => {
  if (!sessionDone.value) return 0
  return Math.round((sessionGrades.value.filter((g) => g === 2).length / sessionDone.value) * 100)
})
const forgotCount = computed(() => sessionGrades.value.filter((g) => g === 0).length)
const vagueCount = computed(() => sessionGrades.value.filter((g) => g === 1).length)

watch(current, () => {
  revealed.value = false
})

function nextUngraded(from) {
  for (let i = from + 1; i < items.value.length; i++) {
    if (!isGraded(items.value[i])) return i
  }
  return -1
}

async function load() {
  loading.value = true
  try {
    queue.value = await http.get(`/api/study/queue${qs({ pool: pool || undefined })}`)
    items.value = queue.value.items
    const next = nextUngraded(-1)
    if (next < 0) finished.value = true
    else pointer.value = next
  } catch (e) {
    fail(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function applyStats(res) {
  if (!queue.value || !res) return
  queue.value.cardStat = res.cardStat
  queue.value.questionStat = res.questionStat
  queue.value.projectCardStat = res.projectCardStat
  queue.value.projectQuestionStat = res.projectQuestionStat
  queue.value.checkinStatus = res.checkinStatus
}

async function grade(g) {
  const item = current.value
  if (!item) return
  const row = rowOf(item)
  const type = typeOf(item)
  try {
    const body = type === 'card'
      ? { cardId: row.cardId, grade: g, slim: true }
      : { questionId: row.questionId, grade: g, slim: true }
    const res = await http.post(`/api/study/${type}/grade`, body)
    row.graded = 1
    sessionGrades.value.push(g)
    applyStats(res)
    const label = GRADES.find((x) => x.value === g).label
    if (allRequiredDone.value && !celebrated.value) {
      celebrated.value = true
      say(`${label} · 打卡必做已完成 🎉`)
    } else {
      say(label)
    }
    advance()
  } catch (e) {
    fail(e)
  }
}

function advance() {
  const next = nextUngraded(pointer.value)
  if (next < 0) finished.value = true
  else pointer.value = next
}

function skip() {
  advance()
}

function prev() {
  if (pointer.value > 0) pointer.value--
}

function resume() {
  finished.value = false
  const next = nextUngraded(-1)
  if (next >= 0) pointer.value = next
}

function exit() {
  router.back()
}
</script>

<template>
  <div class="session">
    <header class="s-head">
      <button class="s-x" @click="exit">✕</button>
      <template v-if="current && !finished">
        <span class="pill" :class="KIND_CLS[current.kind]">{{ POOL_LABEL[current.pool] }} · {{ KIND_LABEL[current.kind] }}</span>
      </template>
      <template v-else><span class="pill g">本次结果</span></template>
      <span class="s-count">{{ doneCount }}/{{ items.length }}</span>
    </header>

    <div class="s-bar">
      <div class="bar"><i :style="{ width: progressPct + '%' }"></i></div>
      <span v-if="items.length" class="s-tick" :style="{ left: tickPct + '%' }" title="打卡达标线"></span>
    </div>

    <div v-if="loading" class="card empty">加载中…</div>

    <template v-if="!loading && !finished && current">
      <div v-if="allRequiredDone" class="s-pass">
        <span>打卡必做已完成 🎉 剩下为可选加练</span>
        <button class="linkbtn" @click="finished = true">结束本次</button>
      </div>

      <main class="s-body">
        <StudyItem :row="rowOf(current)" :type="typeOf(current)" @revealed="revealed = true" />
      </main>

      <footer class="s-foot">
        <template v-if="canGrade">
          <p class="muted center" style="margin:0 0 8px">回忆得怎么样？</p>
          <div class="rate">
            <button v-for="g in GRADES" :key="g.value" :class="g.cls" @click="grade(g.value)">{{ g.label }}</button>
          </div>
        </template>
        <p v-else class="muted center" style="margin:0 0 8px">先自行回忆，再翻开答案</p>
        <div class="s-nav">
          <button class="btn sm line" :disabled="pointer === 0" @click="prev">‹ 上一项</button>
          <button class="btn sm line" @click="skip">跳过 ›</button>
        </div>
      </footer>
    </template>

    <template v-if="!loading && finished">
      <div class="card">
        <div class="card-t">
          {{ sessionDone ? '本次考核完成' : '今日任务已全部完成' }}
          <span v-if="queue" class="badge" :class="`s${queue.checkinStatus}`">{{ STATUS_TEXT[queue.checkinStatus] }}</span>
        </div>
        <div class="grid3" style="margin:14px 0">
          <div class="stat"><b>{{ sessionDone }}</b><span>本次完成</span></div>
          <div class="stat"><b>{{ mastery }}%</b><span>掌握率</span></div>
          <div class="stat"><b>{{ forgotCount + vagueCount }}</b><span>明日复现</span></div>
        </div>
        <p v-if="sessionDone" class="muted center" style="margin:0 0 12px">
          忘了 {{ forgotCount }} · 模糊 {{ vagueCount }} · 记牢 {{ sessionDone - forgotCount - vagueCount }}
        </p>
        <p v-if="queue && queue.checkinStatus !== 2" class="muted center" style="margin:0 0 12px">
          复习位全清 + 新学达标后，别忘了生活习惯也要勾完才算完整打卡
        </p>
        <div class="btn-row">
          <button class="btn ghost" @click="router.push('/today')">回今日</button>
          <button v-if="remaining" class="btn" @click="resume">继续剩余 {{ remaining }} 项</button>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.session {
  max-width: 560px;
  margin: 0 auto;
  min-height: 100vh;
  min-height: 100dvh;
  display: flex;
  flex-direction: column;
  padding: calc(10px + var(--safe-top)) 16px calc(14px + var(--safe-bottom));
}

.s-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.s-x {
  width: 30px;
  height: 30px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink2);
  font-size: 14px;
  flex: none;
}

.s-count {
  margin-left: auto;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink2);
}

.s-bar {
  position: relative;
  margin-bottom: 12px;
}

.s-tick {
  position: absolute;
  top: -3px;
  bottom: -3px;
  width: 2px;
  border-radius: 1px;
  background: var(--ink4);
}

.s-pass {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  background: var(--brand-l);
  color: var(--brand-d);
  border-radius: 12px;
  padding: 9px 12px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 12px;
}

.s-body {
  flex: 1;
}

.s-foot {
  padding-top: 12px;
}

.s-nav {
  display: flex;
  justify-content: space-between;
  margin-top: 10px;
}
</style>
