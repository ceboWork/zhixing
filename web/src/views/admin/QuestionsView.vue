<script setup>
import { computed, onMounted, ref } from 'vue'
import { http, qs } from '../../api/http'
import { say, fail } from '../../composables/toast'
import Sheet from '../../components/Sheet.vue'

const rows = ref([])
const filters = ref({ direction: '', category: '', status: '', kw: '' })
const editing = ref(null)
const importing = ref(false)
const importText = ref('')
const importDryRun = ref(true)
const importResult = ref(null)

const BLANK = {
  id: null,
  kind: 'question',
  direction: 'Java',
  category: '',
  subCategory: '',
  title: '',
  answer: '',
  difficulty: '基础'
}

const KIND_OPTIONS = [
  { value: 'question', label: '题库（面试题）' },
  { value: 'scenario', label: '场景题' },
  { value: 'card', label: '知识库（记忆卡）' },
  { value: 'projectCard', label: '项目卡' }
]
const KIND_LABEL = { question: '题库', scenario: '场景题', card: '知识库', projectCard: '项目卡' }
const isCardKind = (k) => k === 'card' || k === 'projectCard'

const categories = computed(() => Array.from(new Set(rows.value.map((r) => r.category).filter(Boolean))))

async function load() {
  try {
    rows.value = await http.get(`/api/admin/questions${qs({ ...filters.value, type: 0 })}`)
  } catch (e) {
    fail(e)
  }
}

onMounted(load)

function create() {
  editing.value = { ...BLANK }
}

function edit(row) {
  editing.value = { ...row, kind: 'question' }
}

async function save() {
  const form = editing.value
  const payload = {
    direction: form.direction,
    qType: form.kind === 'scenario' ? 1 : 0,
    category: form.category,
    subCategory: form.subCategory,
    title: form.title,
    answer: form.answer,
    followups: form.followups || '',
    pitfalls: form.pitfalls || '',
    difficulty: form.difficulty
  }
  try {
    if (isCardKind(form.kind)) {
      await http.post('/api/admin/content/convert', {
        sourceKind: 'question', sourceId: form.id, targetKind: form.kind, question: payload
      })
      editing.value = null
      await load()
      say(`已转为${KIND_LABEL[form.kind]}，可到对应页面继续编辑`)
      return
    }
    if (form.id) await http.put(`/api/admin/questions/${form.id}`, payload)
    else await http.post('/api/admin/questions', payload)
    editing.value = null
    await load()
    say(form.kind === 'scenario' ? '已保存，已移至「项目场景题」页' : '已保存')
  } catch (e) {
    fail(e)
  }
}

async function toggleStatus(row) {
  try {
    await http.put(`/api/admin/questions/${row.id}/status`, { status: row.status === 1 ? 0 : 1 })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function remove(row) {
  if (!confirm(`删除题目「${row.title.slice(0, 18)}…」？`)) return
  try {
    await http.del(`/api/admin/questions/${row.id}`)
    await load()
    say('已删除')
  } catch (e) {
    fail(e)
  }
}

function openImport() {
  importResult.value = null
  importing.value = true
}

async function runImport() {
  let items
  try {
    const parsed = JSON.parse(importText.value)
    items = Array.isArray(parsed) ? parsed : parsed.items
  } catch (e) {
    return say('JSON 解析失败，请检查格式')
  }
  try {
    importResult.value = await http.post('/api/admin/questions/import', {
      qType: 0,
      dryRun: importDryRun.value,
      items
    })
    if (!importDryRun.value) await load()
  } catch (e) {
    fail(e)
  }
}
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h3>题库</h3>
        <p>Java 面试与 AI 产品知识点题目，共 {{ rows.length }} 条；项目场景题在「项目场景题」页维护</p>
      </div>
      <div class="btn-row">
        <button class="btn sm line" @click="openImport">批量导入</button>
        <button class="btn sm" @click="create">新建题目</button>
      </div>
    </div>

    <div class="card">
      <div class="filters" style="margin-bottom:0">
        <select v-model="filters.direction" @change="load">
          <option value="">全部方向</option>
          <option value="Java">Java</option>
          <option value="AI产品">AI 产品</option>
        </select>
        <select v-model="filters.category" @change="load">
          <option value="">全部分类</option>
          <option v-for="c in categories" :key="c" :value="c">{{ c }}</option>
        </select>
        <select v-model="filters.status" @change="load">
          <option value="">全部状态</option>
          <option value="1">启用</option>
          <option value="0">停用</option>
        </select>
        <input v-model="filters.kw" placeholder="搜索题干" @keyup.enter="load">
        <button class="btn sm" @click="load">查询</button>
      </div>
    </div>

    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>方向</th>
            <th>分类</th>
            <th>题干</th>
            <th>难度</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td>{{ row.id }}</td>
            <td>{{ row.direction }}</td>
            <td>{{ row.category }}</td>
            <td class="wrap">{{ row.title }}</td>
            <td>{{ row.difficulty }}</td>
            <td><span class="pill" :class="row.status === 1 ? '' : 'g'">{{ row.status === 1 ? '启用' : '停用' }}</span></td>
            <td>
              <button class="linkbtn" @click="edit(row)">编辑</button>
              <button class="linkbtn" @click="toggleStatus(row)">{{ row.status === 1 ? '停用' : '启用' }}</button>
              <button class="linkbtn del" @click="remove(row)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="!rows.length" class="empty">没有符合条件的题目</div>
    </div>

    <Sheet v-if="editing" :title="editing.id ? '编辑题目' : '新建题目'" @close="editing = null">
      <div v-if="editing.id" class="field">
        <label>大类</label>
        <select v-model="editing.kind">
          <option v-for="k in KIND_OPTIONS" :key="k.value" :value="k.value">{{ k.label }}</option>
        </select>
        <p v-if="isCardKind(editing.kind)" class="muted" style="margin:6px 0 0">
          保存后转为卡片：题干→正面，答案→背面（项目卡放「方案」），分类→卡组
        </p>
      </div>
      <div class="grid2">
        <div class="field">
          <label>方向</label>
          <select v-model="editing.direction">
            <option value="Java">Java</option>
            <option value="AI产品">AI 产品</option>
          </select>
        </div>
        <div class="field">
          <label>难度</label>
          <select v-model="editing.difficulty">
            <option value="基础">基础</option>
            <option value="中等">中等</option>
            <option value="开放">开放</option>
          </select>
        </div>
      </div>
      <div class="grid2">
        <div class="field">
          <label>分类</label>
          <input v-model="editing.category" placeholder="如：集合">
        </div>
        <div class="field">
          <label>子分类</label>
          <input v-model="editing.subCategory" placeholder="可选">
        </div>
      </div>
      <div class="field">
        <label>题干</label>
        <textarea v-model="editing.title" style="min-height:64px"></textarea>
      </div>
      <div class="field">
        <label>参考答案</label>
        <textarea v-model="editing.answer" style="min-height:160px"></textarea>
      </div>
      <button class="btn" @click="save">保存</button>
    </Sheet>

    <Sheet v-if="importing" title="批量导入题目" subtitle="粘贴 JSON 数组：[{direction, category, title, answer, difficulty}]" @close="importing = false">
      <div class="field">
        <textarea v-model="importText" style="min-height:180px" placeholder='[{"direction":"Java","category":"集合","title":"…","answer":"…","difficulty":"基础"}]'></textarea>
      </div>
      <label class="row" style="border:0">
        <input v-model="importDryRun" type="checkbox" style="width:auto">
        <span>仅预检（不写入数据库）</span>
      </label>
      <button class="btn" @click="runImport">{{ importDryRun ? '开始预检' : '确认导入' }}</button>

      <div v-if="importResult" class="card" style="margin-top:14px;box-shadow:none;border:1px solid var(--line)">
        <div class="card-t">
          结果
          <small>共 {{ importResult.total }} 条 · 成功 {{ importResult.success }} · 失败 {{ importResult.fail }}</small>
        </div>
        <div v-for="item in importResult.fails" :key="item.row" class="muted">第 {{ item.row }} 行：{{ item.reason }}</div>
      </div>
    </Sheet>
  </div>
</template>
