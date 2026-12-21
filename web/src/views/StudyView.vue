<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http, qs } from '../api/http'
import { say, fail } from '../composables/toast'
import Sheet from '../components/Sheet.vue'
import StudyItem from '../components/StudyItem.vue'

const router = useRouter()
const tab = ref('plan')
const plan = ref(null)
const groups = ref([])
const cards = ref([])
const questions = ref([])
const loading = ref(true)

const groupId = ref('')
const cardKw = ref('')
const direction = ref('')
const category = ref('')
const questionKw = ref('')

const active = ref(null)
const sheetKind = ref('card')
const sheetRevealed = ref(false)
const listRef = ref([])
const index = ref(0)

const page = ref(1)
const browseTotal = ref(0)
const PAGE_SIZE = 50
const allCategories = ref([])
const catCache = {}

const expanded = ref({})
const showDone = ref({})

const DIRECTIONS = ['Java', 'AI产品']
const GRADES = [
  { value: 0, label: '忘了', cls: 'f' },
  { value: 1, label: '模糊', cls: 'v' },
  { value: 2, label: '记牢', cls: 'r' }
]

const TAB_TYPE = { cards: 0, 'project-cards': 1, questions: 0, 'project-questions': 1 }

async function loadPlan() {
  plan.value = await http.get('/api/study/plan')
}

async function loadCategories() {
  if (tab.value !== 'questions' && tab.value !== 'project-questions') return
  const t = TAB_TYPE[tab.value]
  if (!catCache[t]) catCache[t] = await http.get(`/api/study/categories?type=${t}`)
  allCategories.value = catCache[t]
}

function applyFilter() {
  loadBrowse().catch(fail)
}

async function loadBrowse(reset = true) {
  if (reset) page.value = 1
  if (tab.value === 'cards' || tab.value === 'project-cards') {
    const res = await http.get(`/api/study/cards${qs({
      groupId: groupId.value || undefined,
      kw: cardKw.value || undefined,
      type: TAB_TYPE[tab.value],
      page: page.value,
      size: PAGE_SIZE
    })}`)
    cards.value = reset ? res.rows : cards.value.concat(res.rows)
    browseTotal.value = res.total
  } else if (tab.value === 'questions' || tab.value === 'project-questions') {
    const res = await http.get(`/api/study/questions${qs({
      direction: direction.value || undefined,
      category: category.value || undefined,
      kw: questionKw.value || undefined,
      type: TAB_TYPE[tab.value],
      page: page.value,
      size: PAGE_SIZE
    })}`)
    questions.value = reset ? res.rows : questions.value.concat(res.rows)
    browseTotal.value = res.total
  }
}

function loadMore() {
  page.value++
  loadBrowse(false).catch(fail)
}

async function loadAll() {
  loading.value = true
  try {
    const [g] = await Promise.all([http.get('/api/study/groups'), loadPlan()])
    groups.value = g
    await Promise.all([loadBrowse(), loadCategories()])
  } catch (e) {
    fail(e)
  } finally {
    loading.value = false
  }
}

onMounted(loadAll)

async function switchTab(next) {
  tab.value = next
  try {
    await Promise.all([loadBrowse(), loadCategories()])
  } catch (e) {
    fail(e)
  }
}

function openCard(item, list, position) {
  sheetKind.value = 'card'
  listRef.value = list
  index.value = position
  active.value = item
  sheetRevealed.value = false
}

function openQuestion(item, list, position) {
  sheetKind.value = 'question'
  listRef.value = list
  index.value = position
  active.value = item
  sheetRevealed.value = false
}

const POOLS = [
  { key: 'cards', poolKey: 'card', statKey: 'cardStat', short: '知识卡', barCls: '', title: '知识卡背诵', hint: '到期复习 · 卡组轮转', kind: 'card', groupKey: 'groupName', empty: '今日没有待复习卡片' },
  { key: 'questions', poolKey: 'question', statKey: 'questionStat', short: '面试题', barCls: 'o', title: '每日面试题', hint: '分类全覆盖 · 弱题次日重现', kind: 'question', groupKey: 'category', empty: '今日没有安排题目' },
  { key: 'projectCards', poolKey: 'projectCard', statKey: 'projectCardStat', short: '项目卡', barCls: 'g', title: '项目卡背诵', hint: '五段结构 · 独立抽卡池', kind: 'card', groupKey: 'groupName', empty: '今日没有安排项目卡，可在管理端「项目卡」页补充内容' },
  { key: 'projectQuestions', poolKey: 'projectQuestion', statKey: 'projectQuestionStat', short: '场景题', barCls: 'p', title: '每日项目场景题', hint: '要点 / 追问 / 踩坑', kind: 'question', groupKey: 'category', empty: '今日没有安排场景题，可在管理端「项目场景题」页补充内容' }
]

const sections = computed(() => {
  if (!plan.value) return []
  return POOLS.map((pool) => {
    const rows = plan.value[pool.key] || []
    const pairs = rows.map((row, i) => ({ row, i }))
    const stat = plan.value[pool.statKey] || { reviewTotal: 0, reviewDone: 0, newTotal: 0, newDone: 0, newNeed: 0 }
    const done = stat.reviewDone + stat.newDone
    const total = stat.reviewTotal + stat.newTotal
    const fresh = pairs.filter((p) => p.row.review !== 1)
    return {
      ...pool,
      rows,
      stat,
      done,
      total,
      pendingReviews: pairs.filter((p) => p.row.review === 1 && p.row.graded !== 1),
      pendingFresh: fresh.filter((p) => p.row.graded !== 1),
      donePairs: pairs.filter((p) => p.row.graded === 1),
      passed: total > 0 && stat.reviewDone >= stat.reviewTotal && stat.newDone >= stat.newNeed,
      tickPct: total ? Math.round(((stat.reviewTotal + stat.newNeed) / total) * 100) : 0,
      cats: Array.from(new Set(fresh.map((p) => p.row[pool.groupKey]).filter(Boolean)))
    }
  })
})

function visibleFresh(sec) {
  return expanded.value[sec.key] ? sec.pendingFresh : sec.pendingFresh.slice(0, 3)
}

function rowText(sec, row) {
  return sec.kind === 'card' ? row.front : row.title
}

function rowMeta(sec, row) {
  const label = row[sec.groupKey] || (sec.kind === 'question' ? row.direction : '')
  if (sec.kind === 'card' && row.round > 0) return `${label} · 第 ${row.round} 轮`
  return label
}

function badgeOf(row) {
  if (row.graded === 1) return { text: '已完成', cls: 'g' }
  if (row.review === 1) return { text: '复习', cls: 'r' }
  if (row.required === 1) return { text: '必做', cls: '' }
  return { text: '加练', cls: 'g' }
}

function openRow(sec, pair) {
  if (sec.kind === 'card') openCard(pair.row, sec.rows, pair.i)
  else openQuestion(pair.row, sec.rows, pair.i)
}

function goSession(poolKey) {
  router.push({ path: '/study/session', query: poolKey ? { pool: poolKey } : {} })
}

const browseTitle = computed(() => {
  if (tab.value === 'cards') return '知识卡'
  if (tab.value === 'project-cards') return '项目卡'
  if (tab.value === 'project-questions') return '项目场景题'
  return '面试题库'
})

const isCardTab = computed(() => tab.value === 'cards' || tab.value === 'project-cards')
const canGrade = computed(() => sheetRevealed.value || active.value?.graded === 1)

function gradeButton(grade) {
  return GRADES.find((g) => g.value === grade)
}

async function grade(grade) {
  const item = active.value
  if (!item) return
  try {
    if (sheetKind.value === 'card') {
      plan.value = await http.post('/api/study/card/grade', { cardId: item.cardId, grade })
      if (isCardTab.value) await loadBrowse()
    } else {
      plan.value = await http.post('/api/study/question/grade', { questionId: item.questionId, grade })
      if (!isCardTab.value) await loadBrowse()
    }
    item.graded = 1
    const label = gradeButton(grade).label
    const n = listRef.value.length
    let next = -1
    for (let k = 1; k < n; k++) {
      const i = (index.value + k) % n
      if (listRef.value[i].graded !== 1) {
        next = i
        break
      }
    }
    if (next >= 0) {
      const target = listRef.value[next]
      if (sheetKind.value === 'card') openCard(target, listRef.value, next)
      else openQuestion(target, listRef.value, next)
      say(`${label} · 继续下一张`)
    } else {
      active.value = null
      say(`${label} · 本组已完成`)
    }
  } catch (e) {
    fail(e)
  }
}

function browseStatus(row) {
  if (row.graded === 1) return { text: '已完成', cls: 'g' }
  if (isCardTab.value) {
    if (row.kind === 'new') return { text: '新卡', cls: 'o' }
    return { text: `第 ${row.round || 1} 轮`, cls: 'g' }
  }
  return { text: row.category || row.direction, cls: 'g' }
}

function pct(done, total) {
  return total ? Math.round((done / total) * 100) : 0
}
</script>

<template>
  <div class="page">
    <div class="head">
      <div>
        <h3>学习</h3>
        <p>Java 面试 × AI 产品基础</p>
      </div>
      <button class="btn sm line" @click="loadAll">刷新</button>
    </div>

    <div class="segment">
      <button :class="{ on: tab === 'plan' }" @click="switchTab('plan')">今日计划</button>
      <button :class="{ on: tab === 'cards' }" @click="switchTab('cards')">知识卡</button>
      <button :class="{ on: tab === 'project-cards' }" @click="switchTab('project-cards')">项目卡</button>
      <button :class="{ on: tab === 'questions' }" @click="switchTab('questions')">面试题</button>
      <button :class="{ on: tab === 'project-questions' }" @click="switchTab('project-questions')">场景题</button>
    </div>

    <div v-if="loading && !plan" class="card empty">加载中…</div>

    <!-- 今日计划 -->
    <template v-if="tab === 'plan' && plan">
      <button class="btn" style="margin-bottom:12px" @click="goSession()">开始今日学习</button>

      <div class="card">
        <div class="card-t">
          今日进度
          <small>{{ plan.bizDate }} · 刻度为打卡达标线</small>
        </div>
        <div v-for="sec in sections" :key="sec.key">
          <div class="meter" :style="{ marginBottom: '4px' }">
            <span>{{ sec.short }}<template v-if="sec.passed"> ✓</template></span>
            <div class="bar-wrap">
              <div class="bar" :class="sec.barCls"><i :style="{ width: pct(sec.done, sec.total) + '%' }"></i></div>
              <span v-if="sec.total" class="tick" :style="{ left: sec.tickPct + '%' }"></span>
            </div>
            <b>{{ sec.done }}/{{ sec.total }}</b>
          </div>
          <div class="sub">
            复习 {{ sec.stat.reviewDone }}/{{ sec.stat.reviewTotal }}<template v-if="sec.stat.reviewTotal">（须全清）</template>
            · 新学 {{ sec.stat.newDone }}/{{ sec.stat.newTotal }}<template v-if="sec.stat.newTotal">（打卡需 {{ sec.stat.newNeed }}）</template>
          </div>
        </div>
        <p v-if="plan.reviewDebt" class="muted" style="margin:10px 0 0">
          另有 {{ plan.reviewDebt }} 张卡已到期待复习，明天会继续排队。
        </p>
        <p v-if="plan.poolShort" class="muted" style="margin:10px 0 0">
          可用知识卡仅 {{ plan.poolSize }} 张，少于每日目标，可在管理端批量导入。
        </p>
        <p v-if="plan.projectPoolShort" class="muted" style="margin:10px 0 0">
          可用项目卡仅 {{ plan.projectPoolSize }} 张，少于每日目标，可在管理端「项目卡」页补充。
        </p>
      </div>

      <div v-for="sec in sections" :key="sec.key" class="card">
        <div class="card-t">
          {{ sec.title }}
          <button v-if="sec.total" class="btn sm ghost" @click="goSession(sec.poolKey)">开始</button>
        </div>
        <p class="muted" style="margin:-6px 0 8px">{{ sec.hint }}</p>

        <template v-if="sec.pendingReviews.length">
          <div class="grp">必做复习 · 须全清</div>
          <div v-for="pair in sec.pendingReviews" :key="pair.i" class="row tap" @click="openRow(sec, pair)">
            <span class="dot"></span>
            <div class="rt">
              <span class="title2">{{ rowText(sec, pair.row) }}</span>
              <span class="meta">{{ rowMeta(sec, pair.row) }}</span>
            </div>
            <span class="pill r">复习</span>
          </div>
        </template>

        <template v-if="sec.pendingFresh.length">
          <div class="grp">
            新学<span v-if="sec.cats.length"> · 覆盖 {{ sec.cats.length }} 类</span>
          </div>
          <div v-for="pair in visibleFresh(sec)" :key="pair.i" class="row tap" @click="openRow(sec, pair)">
            <span class="dot"></span>
            <div class="rt">
              <span class="title2">{{ rowText(sec, pair.row) }}</span>
              <span class="meta">{{ rowMeta(sec, pair.row) }}</span>
            </div>
            <span class="pill" :class="badgeOf(pair.row).cls">{{ badgeOf(pair.row).text }}</span>
          </div>
          <button
            v-if="sec.pendingFresh.length > 3"
            class="linkbtn"
            style="margin-top:6px"
            @click="expanded[sec.key] = !expanded[sec.key]"
          >
            {{ expanded[sec.key] ? '收起' : `展开全部 ${sec.pendingFresh.length} 项` }}
          </button>
        </template>

        <template v-if="sec.donePairs.length">
          <button class="linkbtn done-toggle" @click="showDone[sec.key] = !showDone[sec.key]">
            已完成 {{ sec.donePairs.length }} 项 {{ showDone[sec.key] ? '▾' : '▸' }}
          </button>
          <template v-if="showDone[sec.key]">
            <div v-for="pair in sec.donePairs" :key="pair.i" class="row tap" @click="openRow(sec, pair)">
              <span class="dot done"></span>
              <div class="rt">
                <span class="title2">{{ rowText(sec, pair.row) }}</span>
                <span class="meta">{{ rowMeta(sec, pair.row) }}</span>
              </div>
              <span class="pill g">已完成</span>
            </div>
          </template>
        </template>

        <div v-if="!sec.rows.length" class="empty">{{ sec.empty }}</div>
      </div>
    </template>

    <!-- 卡片浏览（知识卡 / 项目卡） -->
    <template v-if="tab === 'cards' || tab === 'project-cards'">
      <div class="card">
        <div class="filters" style="margin-bottom:0">
          <input v-model="cardKw" placeholder="搜索卡片正面/标签" @keyup.enter="applyFilter">
          <select v-model="groupId" @change="applyFilter">
            <option value="">全部卡组</option>
            <option v-for="g in groups" :key="g.id" :value="g.id">{{ g.name }}（{{ g.cardCount }}）</option>
          </select>
          <button class="btn sm" @click="applyFilter">筛选</button>
        </div>
      </div>
      <div class="card">
        <div class="card-t">
          {{ browseTitle }}
          <small>{{ browseTotal }} 张</small>
        </div>
        <div v-for="(row, i) in cards" :key="row.cardId" class="row tap" @click="openCard(row, cards, i)">
          <span class="dot" :class="{ done: row.graded === 1 }"></span>
          <div class="rt">
            <span class="title2">{{ row.front }}</span>
            <span class="meta">{{ row.groupName }}</span>
          </div>
          <span class="pill" :class="browseStatus(row).cls">{{ browseStatus(row).text }}</span>
        </div>
        <div v-if="!cards.length" class="empty">没有匹配的卡片</div>
        <button v-if="cards.length < browseTotal" class="btn ghost" style="margin-top:10px" @click="loadMore">
          加载更多（{{ cards.length }}/{{ browseTotal }}）
        </button>
      </div>
    </template>

    <!-- 题目浏览（面试题 / 项目场景题） -->
    <template v-if="tab === 'questions' || tab === 'project-questions'">
      <div class="card">
        <div class="filters" style="margin-bottom:0">
          <input v-model="questionKw" placeholder="搜索题干" @keyup.enter="applyFilter">
          <select v-model="direction" @change="applyFilter">
            <option value="">全部方向</option>
            <option v-for="d in DIRECTIONS" :key="d" :value="d">{{ d }}</option>
          </select>
          <select v-model="category" @change="applyFilter">
            <option value="">全部分类</option>
            <option v-for="c in allCategories" :key="c" :value="c">{{ c }}</option>
          </select>
        </div>
      </div>
      <div class="card">
        <div class="card-t">
          {{ browseTitle }}
          <small>{{ browseTotal }} 题</small>
        </div>
        <div v-for="(row, i) in questions" :key="row.questionId" class="row tap" @click="openQuestion(row, questions, i)">
          <span class="dot" :class="{ done: row.graded === 1 }"></span>
          <div class="rt">
            <span class="title2">{{ row.title }}</span>
            <span class="meta">{{ row.category }} · {{ row.direction }}</span>
          </div>
          <span v-if="row.graded === 1" class="pill g">已完成</span>
        </div>
        <div v-if="!questions.length" class="empty">没有匹配的题目</div>
        <button v-if="questions.length < browseTotal" class="btn ghost" style="margin-top:10px" @click="loadMore">
          加载更多（{{ questions.length }}/{{ browseTotal }}）
        </button>
      </div>
    </template>

    <!-- 翻卡 / 题目详情 -->
    <Sheet
      v-if="active"
      :title="sheetKind === 'card' ? (active.groupName || '卡片') : (active.category || '题目')"
      :subtitle="`${index + 1} / ${listRef.length}`"
      @close="active = null"
    >
      <StudyItem
        :row="active"
        :type="sheetKind"
        @revealed="sheetRevealed = true"
      />
      <template v-if="canGrade">
        <p class="muted center" style="margin:4px 0 10px">回忆得怎么样？</p>
        <div class="rate">
          <button v-for="g in GRADES" :key="g.value" :class="g.cls" @click="grade(g.value)">{{ g.label }}</button>
        </div>
      </template>
      <p v-else class="muted center" style="margin:4px 0 10px">先自行回忆，再翻开答案</p>
    </Sheet>
  </div>
</template>

<style scoped>
.tap {
  cursor: pointer;
}

.rt {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.title2 {
  font-size: 14px;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.meta {
  font-size: 11px;
  color: var(--ink3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: var(--ink4);
  flex: none;
}

.dot.done {
  background: var(--brand);
}

.bar-wrap {
  position: relative;
  flex: 1;
}

.tick {
  position: absolute;
  top: -3px;
  bottom: -3px;
  width: 2px;
  border-radius: 1px;
  background: var(--ink4);
}

.bar.g i {
  background: var(--accent);
}

.bar.p i {
  background: #8b5cf6;
}

.sub {
  font-size: 11px;
  color: var(--ink3);
  margin: 0 0 10px 62px;
}

.grp {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink2);
  margin: 12px 0 2px;
}

.done-toggle {
  margin-top: 8px;
  color: var(--ink3);
}
</style>
